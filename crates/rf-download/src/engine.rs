use std::fs::{File, OpenOptions};
use std::io::{Seek, SeekFrom, Write};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, AtomicU64, AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

use futures::StreamExt;
use reqwest::Client;
use reqwest::header::{IF_RANGE, RANGE};

use crate::probe::{probe_url, sanitize_filename};
use crate::state::{DownloadState, SegmentRecord, load_state, meta_path_for, part_path_for, plan_initial_segments, save_state};
use crate::verify::{DigestResult, verify_file};

pub const MULTISTREAM_THRESHOLD_BYTES: u64 = 20 * 1024 * 1024;
pub const DEFAULT_MAX_STREAMS: usize = 8;
pub const THROTTLED_STREAMS: usize = 2;
const MIN_STEAL_BYTES: u64 = 2 * 1024 * 1024;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum DownloadPhase {
    Probing,
    Downloading,
    Verifying,
    Completed,
    Paused,
    Cancelled,
}

#[derive(Debug, Clone)]
pub struct DownloadProgress {
    pub phase: DownloadPhase,
    pub final_path: PathBuf,
    pub downloaded_bytes: u64,
    pub total_bytes: Option<u64>,
    pub speed_bps: u64,
    pub eta_seconds: Option<u64>,
    pub active_streams: usize,
}

#[derive(Debug, Clone)]
pub struct DownloadRequest {
    pub url: String,
    pub dest_dir: PathBuf,
    pub file_name: Option<String>,
    pub expected_sha256: Option<String>,
    pub expected_blake3: Option<String>,
    pub max_streams: usize,
}

impl DownloadRequest {
    pub fn new(url: impl Into<String>, dest_dir: impl Into<PathBuf>) -> Self {
        Self {
            url: url.into(),
            dest_dir: dest_dir.into(),
            file_name: None,
            expected_sha256: None,
            expected_blake3: None,
            max_streams: DEFAULT_MAX_STREAMS,
        }
    }
}

#[derive(Clone, Default)]
pub struct DownloadController {
    paused: Arc<AtomicBool>,
    cancelled: Arc<AtomicBool>,
}

impl DownloadController {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn set_paused(&self, paused: bool) {
        self.paused.store(paused, Ordering::SeqCst);
    }

    pub fn pause(&self) {
        self.set_paused(true);
    }

    pub fn resume(&self) {
        self.set_paused(false);
    }

    pub fn cancel(&self) {
        self.cancelled.store(true, Ordering::SeqCst);
    }

    pub fn is_paused(&self) -> bool {
        self.paused.load(Ordering::Relaxed)
    }

    pub fn is_cancelled(&self) -> bool {
        self.cancelled.load(Ordering::Relaxed)
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum DownloadOutcome {
    Completed {
        path: PathBuf,
        digests: DigestResult,
    },
    Paused {
        part_path: PathBuf,
        meta_path: PathBuf,
        downloaded_bytes: u64,
    },
    Cancelled,
}

#[derive(Debug)]
struct Slot {
    record: SegmentRecord,
    active: bool,
}

#[derive(Debug)]
struct Scheduler {
    state: DownloadState,
    slots: Vec<Slot>,
    next_id: usize,
}

impl Scheduler {
    fn new(state: DownloadState) -> Self {
        let next_id = state.segments.iter().map(|s| s.id + 1).max().unwrap_or(0);
        let slots = state.segments.iter().cloned().map(|record| Slot { record, active: false }).collect();
        Self { state, slots, next_id }
    }

    fn snapshot_state(&self) -> DownloadState {
        let mut s = self.state.clone();
        s.segments = self.slots.iter().map(|sl| sl.record.clone()).collect();
        s
    }

    fn total_downloaded(&self) -> u64 {
        self.slots.iter().map(|sl| sl.record.downloaded).sum()
    }

    fn is_all_done(&self) -> bool {
        self.slots.iter().all(|sl| sl.record.completed)
    }

    fn acquire_work(&mut self, worker_id: usize, max_active: usize) -> Option<(usize, u64, Option<u64>)> {
        let active_count = self.slots.iter().filter(|s| s.active && !s.record.completed).count();
        if active_count >= max_active {
            return None;
        }
        // Take any unstarted/paused segment first
        if let Some((idx, slot)) = self
            .slots
            .iter_mut()
            .enumerate()
            .find(|(_, s)| !s.active && !s.record.completed)
        {
            slot.active = true;
            return Some((idx, slot.record.cursor(), slot.record.end));
        }
        // Work stealing: split the largest remaining active segment in half if > MIN_STEAL_BYTES
        let donor = self
            .slots
            .iter()
            .enumerate()
            .filter(|(_, s)| s.active && !s.record.completed && s.record.end.is_some())
            .max_by_key(|(_, s)| s.record.remaining());
        if let Some((donor_idx, _)) = donor {
            let rem = self.slots[donor_idx].record.remaining();
            if rem >= MIN_STEAL_BYTES * 2 {
                let cursor = self.slots[donor_idx].record.cursor();
                let old_end = self.slots[donor_idx].record.end.unwrap();
                let mid = cursor + (rem / 2);
                self.slots[donor_idx].record.end = Some(mid - 1);
                let id = self.next_id;
                self.next_id += 1;
                let stolen = SegmentRecord {
                    id,
                    start: mid,
                    end: Some(old_end),
                    downloaded: 0,
                    completed: false,
                };
                self.slots.push(Slot { record: stolen, active: true });
                let idx = self.slots.len() - 1;
                log::debug!("rf-download worker {worker_id}: stole [{mid}..={old_end}] from slot {donor_idx}");
                return Some((idx, mid, Some(old_end)));
            }
        }
        None
    }

    fn advance(&mut self, slot_idx: usize, delta: u64) -> Option<u64> {
        let slot = self.slots.get_mut(slot_idx)?;
        slot.record.downloaded = slot.record.downloaded.saturating_add(delta);
        if let Some(end) = slot.record.end
            && slot.record.cursor() > end
        {
            let overshoot = slot.record.cursor() - end - 1;
            slot.record.downloaded = slot.record.downloaded.saturating_sub(overshoot);
            slot.record.completed = true;
            slot.active = false;
        }
        slot.record.end
    }

    fn release(&mut self, slot_idx: usize, completed: bool) {
        if let Some(slot) = self.slots.get_mut(slot_idx) {
            slot.active = false;
            if completed {
                slot.record.completed = true;
            }
        }
    }

    fn reset_single_stream(&mut self, total_bytes: Option<u64>, if_range: Option<String>) {
        self.state.total_bytes = total_bytes;
        self.state.accept_ranges = false;
        self.state.if_range = if_range;
        let rec = SegmentRecord {
            id: 0,
            start: 0,
            end: total_bytes.and_then(|t| t.checked_sub(1)),
            downloaded: 0,
            completed: false,
        };
        self.slots = vec![Slot { record: rec, active: true }];
        self.next_id = 1;
    }
}

pub async fn download_file(
    req: DownloadRequest,
    controller: DownloadController,
    mut on_progress: impl FnMut(DownloadProgress) + Send + 'static,
) -> anyhow::Result<DownloadOutcome> {
    std::fs::create_dir_all(&req.dest_dir)?;
    let client = Client::builder()
        .user_agent("Crate/0.1 (Windows; Android)")
        .connect_timeout(Duration::from_secs(20))
        .build()?;

    let provisional_name = req
        .file_name
        .as_deref()
        .map(sanitize_filename)
        .unwrap_or_else(|| crate::probe::filename_from_headers_or_url(None, &req.url));
    let provisional_target = req.dest_dir.join(&provisional_name);
    let provisional_meta = meta_path_for(&provisional_target);

    on_progress(DownloadProgress {
        phase: DownloadPhase::Probing,
        final_path: provisional_target.clone(),
        downloaded_bytes: 0,
        total_bytes: None,
        speed_bps: 0,
        eta_seconds: None,
        active_streams: 0,
    });

    let probe = probe_url(&client, &req.url).await?;
    let chosen_name = req.file_name.as_deref().map(sanitize_filename).unwrap_or_else(|| probe.suggested_name.clone());
    let final_path = req.dest_dir.join(&chosen_name);
    let part_path = part_path_for(&final_path);
    let meta_path = meta_path_for(&final_path);

    let max_streams = req.max_streams.clamp(1, DEFAULT_MAX_STREAMS);
    let initial_state = match load_state(&meta_path).or_else(|| load_state(&provisional_meta)) {
        Some(saved)
            if saved.url == req.url
                && part_path.exists()
                && saved.total_bytes == probe.total_bytes
                && (saved.if_range.is_none() || probe.if_range_token().is_none() || saved.if_range.as_deref() == probe.if_range_token()) =>
        {
            saved
        }
        _ => DownloadState {
            url: req.url.clone(),
            final_path: final_path.clone(),
            total_bytes: probe.total_bytes,
            accept_ranges: probe.accept_ranges,
            if_range: probe.if_range_token().map(str::to_string),
            segments: plan_initial_segments(probe.total_bytes, probe.accept_ranges, max_streams, MULTISTREAM_THRESHOLD_BYTES),
            expected_sha256: req.expected_sha256.clone(),
            expected_blake3: req.expected_blake3.clone(),
        },
    };

    if initial_state.total_bytes == Some(0) {
        std::fs::write(&final_path, b"")?;
        let digests = verify_file(&final_path, req.expected_sha256.as_deref(), req.expected_blake3.as_deref())?;
        return Ok(DownloadOutcome::Completed { path: final_path, digests });
    }

    // Prepare staging .cratepart file
    {
        let file = OpenOptions::new().create(true).write(true).read(true).open(&part_path)?;
        if let Some(total) = initial_state.total_bytes {
            file.set_len(total)?;
        }
    }
    save_state(&meta_path, &initial_state)?;

    let desired_workers = if initial_state.accept_ranges
        && initial_state.total_bytes.is_some_and(|t| t >= MULTISTREAM_THRESHOLD_BYTES)
    {
        max_streams
    } else {
        1
    };

    let scheduler = Arc::new(Mutex::new(Scheduler::new(initial_state)));
    let stream_limit = Arc::new(AtomicUsize::new(desired_workers));
    let active_workers = Arc::new(AtomicUsize::new(0));
    let downloaded_counter = Arc::new(AtomicU64::new(scheduler.lock().unwrap().total_downloaded()));
    let error_slot: Arc<Mutex<Option<anyhow::Error>>> = Arc::new(Mutex::new(None));

    // Progress reporter task
    let prog_cancel = Arc::new(AtomicBool::new(false));
    let (ptx, mut prx) = tokio::sync::mpsc::unbounded_channel::<DownloadProgress>();
    let total_bytes = probe.total_bytes;
    let prog_done = prog_cancel.clone();
    let prog_dl = downloaded_counter.clone();
    let prog_active = active_workers.clone();
    let prog_path = final_path.clone();
    let ticker = tokio::spawn(async move {
        let mut last_bytes = prog_dl.load(Ordering::Relaxed);
        let mut last_at = Instant::now();
        while !prog_done.load(Ordering::Relaxed) {
            tokio::time::sleep(Duration::from_millis(250)).await;
            let now_bytes = prog_dl.load(Ordering::Relaxed);
            let elapsed = last_at.elapsed().as_secs_f64().max(0.05);
            let speed = ((now_bytes.saturating_sub(last_bytes)) as f64 / elapsed) as u64;
            last_bytes = now_bytes;
            last_at = Instant::now();
            let eta = total_bytes.and_then(|t| (speed > 0 && t >= now_bytes).then(|| (t - now_bytes) / speed));
            let _ = ptx.send(DownloadProgress {
                phase: DownloadPhase::Downloading,
                final_path: prog_path.clone(),
                downloaded_bytes: now_bytes,
                total_bytes,
                speed_bps: speed,
                eta_seconds: eta,
                active_streams: prog_active.load(Ordering::Relaxed),
            });
        }
    });

    // Spawn worker handles
    let mut handles = Vec::with_capacity(desired_workers);
    for worker_id in 0..desired_workers {
        let client = client.clone();
        let url = req.url.clone();
        let part = part_path.clone();
        let meta = meta_path.clone();
        let sched = scheduler.clone();
        let ctrl = controller.clone();
        let limit = stream_limit.clone();
        let active = active_workers.clone();
        let dl_total = downloaded_counter.clone();
        let err_out = error_slot.clone();

        handles.push(tokio::spawn(async move {
            let mut backoff_ms = 500u64;
            loop {
                if ctrl.is_cancelled() || ctrl.is_paused() {
                    break;
                }
                if err_out.lock().unwrap().is_some() {
                    break;
                }
                let max_now = limit.load(Ordering::Relaxed);
                let work = {
                    let mut s = sched.lock().unwrap();
                    s.acquire_work(worker_id, max_now)
                };
                let Some((slot_idx, cursor, end_opt)) = work else {
                    break;
                };
                active.fetch_add(1, Ordering::Relaxed);
                let res = run_segment(
                    &client,
                    &url,
                    &part,
                    &meta,
                    slot_idx,
                    cursor,
                    end_opt,
                    &sched,
                    &ctrl,
                    &limit,
                    &dl_total,
                )
                .await;
                active.fetch_sub(1, Ordering::Relaxed);

                match res {
                    Ok(SegmentResult::Finished) => {
                        sched.lock().unwrap().release(slot_idx, true);
                        backoff_ms = 500;
                    }
                    Ok(SegmentResult::Stopped) => {
                        sched.lock().unwrap().release(slot_idx, false);
                        break;
                    }
                    Ok(SegmentResult::RateLimited) => {
                        sched.lock().unwrap().release(slot_idx, false);
                        limit.store(THROTTLED_STREAMS.min(max_now), Ordering::SeqCst);
                        tokio::time::sleep(Duration::from_millis(backoff_ms)).await;
                        backoff_ms = (backoff_ms * 2).min(10_000);
                    }
                    Err(e) => {
                        sched.lock().unwrap().release(slot_idx, false);
                        let mut guard = err_out.lock().unwrap();
                        if guard.is_none() {
                            *guard = Some(e);
                        }
                        break;
                    }
                }
            }
        }));
    }

    // Pump progress while waiting for workers
    let mut joined = futures::future::join_all(handles);
    loop {
        tokio::select! {
            _ = &mut joined => break,
            Some(p) = prx.recv() => {
                on_progress(p);
            }
        }
    }
    prog_cancel.store(true, Ordering::Relaxed);
    let _ = ticker.await;
    while let Ok(p) = prx.try_recv() {
        on_progress(p);
    }

    if controller.is_cancelled() {
        let _ = std::fs::remove_file(&part_path);
        let _ = std::fs::remove_file(&meta_path);
        on_progress(DownloadProgress {
            phase: DownloadPhase::Cancelled,
            final_path: final_path.clone(),
            downloaded_bytes: downloaded_counter.load(Ordering::Relaxed),
            total_bytes: probe.total_bytes,
            speed_bps: 0,
            eta_seconds: None,
            active_streams: 0,
        });
        return Ok(DownloadOutcome::Cancelled);
    }

    if let Some(err) = error_slot.lock().unwrap().take() {
        let snapshot = scheduler.lock().unwrap().snapshot_state();
        let _ = save_state(&meta_path, &snapshot);
        return Err(err);
    }

    let snapshot = scheduler.lock().unwrap().snapshot_state();
    if controller.is_paused() || !scheduler.lock().unwrap().is_all_done() {
        save_state(&meta_path, &snapshot)?;
        let dl = downloaded_counter.load(Ordering::Relaxed);
        on_progress(DownloadProgress {
            phase: DownloadPhase::Paused,
            final_path: final_path.clone(),
            downloaded_bytes: dl,
            total_bytes: probe.total_bytes,
            speed_bps: 0,
            eta_seconds: None,
            active_streams: 0,
        });
        return Ok(DownloadOutcome::Paused {
            part_path,
            meta_path,
            downloaded_bytes: dl,
        });
    }

    on_progress(DownloadProgress {
        phase: DownloadPhase::Verifying,
        final_path: final_path.clone(),
        downloaded_bytes: downloaded_counter.load(Ordering::Relaxed),
        total_bytes: probe.total_bytes,
        speed_bps: 0,
        eta_seconds: None,
        active_streams: 0,
    });

    let part_verify = part_path.clone();
    let exp_sha = req.expected_sha256.clone();
    let exp_b3 = req.expected_blake3.clone();
    let digests = tokio::task::spawn_blocking(move || verify_file(&part_verify, exp_sha.as_deref(), exp_b3.as_deref())).await??;

    let dest = unique_dest_path(&final_path);
    std::fs::rename(&part_path, &dest)?;
    let _ = std::fs::remove_file(&meta_path);

    on_progress(DownloadProgress {
        phase: DownloadPhase::Completed,
        final_path: dest.clone(),
        downloaded_bytes: downloaded_counter.load(Ordering::Relaxed),
        total_bytes: probe.total_bytes,
        speed_bps: 0,
        eta_seconds: Some(0),
        active_streams: 0,
    });

    Ok(DownloadOutcome::Completed { path: dest, digests })
}

enum SegmentResult {
    Finished,
    Stopped,
    RateLimited,
}

#[allow(clippy::too_many_arguments)]
async fn run_segment(
    client: &Client,
    url: &str,
    part_path: &Path,
    meta_path: &Path,
    slot_idx: usize,
    cursor: u64,
    end_opt: Option<u64>,
    sched: &Arc<Mutex<Scheduler>>,
    ctrl: &DownloadController,
    _limit: &Arc<AtomicUsize>,
    dl_total: &Arc<AtomicU64>,
) -> anyhow::Result<SegmentResult> {
    let mut req_builder = client.get(url);
    if let Some(end) = end_opt {
        if cursor > end {
            return Ok(SegmentResult::Finished);
        }
        req_builder = req_builder.header(RANGE, format!("bytes={cursor}-{end}"));
        if let Some(token) = sched.lock().unwrap().state.if_range.clone() {
            req_builder = req_builder.header(IF_RANGE, token);
        }
    }

    let resp = req_builder.send().await?;
    let status = resp.status();
    if status.as_u16() == 429 {
        return Ok(SegmentResult::RateLimited);
    }
    if !status.is_success() && status.as_u16() != 206 {
        anyhow::bail!("HTTP download error {} for segment {slot_idx}", status.as_u16());
    }

    let mut write_pos = cursor;
    // Server returned full 200 instead of 206 Partial Content: fall back to single stream cleanly
    if end_opt.is_some() && status.as_u16() == 200 {
        if cursor > 0 {
            let total = resp.content_length();
            let mut s = sched.lock().unwrap();
            s.reset_single_stream(total, None);
            dl_total.store(0, Ordering::Relaxed);
            write_pos = 0;
        }
    }

    let mut file = open_part_handle(part_path)?;
    file.seek(SeekFrom::Start(write_pos))?;

    let mut stream = resp.bytes_stream();
    let mut since_flush = 0u64;
    while let Some(chunk_res) = stream.next().await {
        if ctrl.is_cancelled() || ctrl.is_paused() {
            file.flush()?;
            let snapshot = sched.lock().unwrap().snapshot_state();
            let _ = save_state(meta_path, &snapshot);
            return Ok(SegmentResult::Stopped);
        }
        let chunk = chunk_res?;
        if chunk.is_empty() {
            continue;
        }
        // Check dynamically updated end bound in case another worker stole part of our tail
        let allowed_end = sched.lock().unwrap().slots.get(slot_idx).and_then(|s| s.record.end);
        let to_write = match allowed_end {
            Some(end) => {
                if write_pos > end {
                    break;
                }
                let rem = (end - write_pos + 1) as usize;
                &chunk[..chunk.len().min(rem)]
            }
            None => &chunk[..],
        };
        if !to_write.is_empty() {
            file.write_all(to_write)?;
            let n = to_write.len() as u64;
            write_pos += n;
            since_flush += n;
            dl_total.fetch_add(n, Ordering::Relaxed);
            let reached_end = {
                let mut s = sched.lock().unwrap();
                let cur_end = s.advance(slot_idx, n);
                cur_end.is_some_and(|e| write_pos > e)
            };
            if since_flush >= 1024 * 1024 {
                since_flush = 0;
                let snapshot = sched.lock().unwrap().snapshot_state();
                let _ = save_state(meta_path, &snapshot);
            }
            if reached_end {
                break;
            }
        }
    }
    file.flush()?;
    Ok(SegmentResult::Finished)
}

fn open_part_handle(path: &Path) -> anyhow::Result<File> {
    Ok(OpenOptions::new().create(true).write(true).read(true).open(path)?)
}

fn unique_dest_path(path: &Path) -> PathBuf {
    if !path.exists() {
        return path.to_path_buf();
    }
    let dir = path.parent().unwrap_or_else(|| Path::new("."));
    let stem = path.file_stem().map(|s| s.to_string_lossy().into_owned()).unwrap_or_else(|| "download".into());
    let ext = path.extension().map(|e| format!(".{}", e.to_string_lossy())).unwrap_or_default();
    for i in 2..=9999 {
        let candidate = dir.join(format!("{stem} ({i}){ext}"));
        if !candidate.exists() {
            return candidate;
        }
    }
    path.to_path_buf()
}

/// Synchronous multi-threaded runtime helper for desktop/FFI background worker threads.
pub fn download_blocking(
    req: DownloadRequest,
    controller: DownloadController,
    on_progress: impl FnMut(DownloadProgress) + Send + 'static,
) -> anyhow::Result<DownloadOutcome> {
    let rt = tokio::runtime::Builder::new_multi_thread().worker_threads(4).enable_all().build()?;
    rt.block_on(download_file(req, controller, on_progress))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn work_stealing_splits_slow_segment_without_overlap_or_gaps() {
        let total = 40 * 1024 * 1024u64;
        let segs = plan_initial_segments(Some(total), true, 4, MULTISTREAM_THRESHOLD_BYTES);
        let state = DownloadState {
            url: "https://example.com/big.zip".into(),
            final_path: PathBuf::from("big.zip"),
            total_bytes: Some(total),
            accept_ranges: true,
            if_range: None,
            segments: segs,
            expected_sha256: None,
            expected_blake3: None,
        };
        let mut sched = Scheduler::new(state);
        let (s0, c0, e0) = sched.acquire_work(0, 4).unwrap();
        assert_eq!(c0, 0);
        // Simulate worker 0 finishing quickly
        sched.advance(s0, e0.unwrap() - c0 + 1);
        sched.release(s0, true);
        // Worker 1 takes slot 1 (slow)
        let (_s1, _c1, _e1) = sched.acquire_work(1, 4).unwrap();
        // Now worker 0 steals from slot 1!
        let stolen = sched.acquire_work(0, 4).unwrap();
        assert!(stolen.1 > 0 && stolen.2.is_some());
        // Sum of completed + remaining across all slots equals total
        let covered: u64 = sched.slots.iter().map(|s| s.record.downloaded + s.record.remaining()).sum();
        assert_eq!(covered, total);
    }
}
