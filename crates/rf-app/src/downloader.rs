//! Segmented HTTP download accelerator UI & Status Center integration (`crates/rf-download`).

use std::cell::Cell;
use std::path::PathBuf;
use std::rc::Rc;
use std::sync::Arc;
use std::sync::atomic::Ordering;
use std::time::Duration;

use gpui_kit::{App, Window};
use rf_download::{DownloadController, DownloadOutcome, DownloadPhase, DownloadRequest, download_blocking};

pub fn is_http_url(text: &str) -> bool {
    let t = text.trim();
    let lower = t.to_ascii_lowercase();
    (lower.starts_with("http://") || lower.starts_with("https://")) && !t.contains(char::is_whitespace)
}

pub fn ask_url_dialog(dir: PathBuf, window: &mut Window, cx: &mut App) {
    let (tx, rx) = futures::channel::oneshot::channel::<Option<String>>();
    rf_win::sta::run_clipboard(move |owner| {
        let clip = rf_win::clipboard::get_content(owner)
            .ok()
            .flatten()
            .and_then(|c| match c {
                rf_win::clipboard::Content::Text(t) if is_http_url(t.trim()) => Some(t.trim().to_string()),
                _ => None,
            });
        let _ = tx.send(clip);
    });
    let handle = window.window_handle();
    cx.spawn(async move |cx| {
        let prefill = rx.await.ok().flatten().unwrap_or_default();
        let _ = handle.update(cx, |_, window, cx| show_url_dialog(dir, prefill, window, cx));
    })
    .detach();
}

fn show_url_dialog(dir: PathBuf, prefill: String, window: &mut Window, cx: &mut App) {
    use crate::prompt::{Button, Check, Kind};
    let auto_extract = Rc::new(Cell::new(false));
    let extract_check = Check {
        label: "Auto-extract archive when finished".into(),
        note: "ZIP, 7z, RAR, TAR, ISO".into(),
        on: auto_extract.clone(),
    };
    let go = Button::new("Download", Kind::Primary, move |typed, _, cx| {
        let url = typed.unwrap_or_default().trim().to_string();
        if !is_http_url(&url) {
            return Err("Enter a valid http:// or https:// link.".into());
        }
        start_download(url, dir.clone(), auto_extract.get(), None, cx);
        Ok(())
    });
    crate::prompt::show_input_with_checks(
        "Accelerated Download",
        Some(format!("Save to {}", dir.display())),
        ("https://example.com/archive.zip".into(), prefill),
        vec![extract_check],
        vec![go, Button::cancel()],
        window,
        cx,
    );
}

pub fn start_download(
    url: String,
    dest_dir: PathBuf,
    auto_extract: bool,
    expected_sha256: Option<String>,
    cx: &mut App,
) {
    let label = crate::hyperdownload::label_of(&url);
    let title = format!("Downloading: {label}");
    let card_id = Arc::new(std::sync::atomic::AtomicU64::new(0));
    let id_for_worker = card_id.clone();

    let id = crate::status_center::start_with_id(
        cx,
        title,
        move |t: Arc<rf_win::fileops::Tracker>| {
            let mut completed_outcome = None;
            loop {
                if t.cancel.load(Ordering::Relaxed) {
                    return Ok(false);
                }
                while t.paused.load(Ordering::Relaxed) {
                    if t.cancel.load(Ordering::Relaxed) {
                        return Ok(false);
                    }
                    std::thread::sleep(Duration::from_millis(120));
                }

                let ctrl = DownloadController::new();
                let ctrl_watch = ctrl.clone();
                let watch_done = Arc::new(std::sync::atomic::AtomicBool::new(false));
                let watch_stop = watch_done.clone();
                let cancel_flag = t.cancel.clone();
                let pause_flag = t.paused.clone();
                std::thread::spawn(move || {
                    while !watch_stop.load(Ordering::Relaxed) {
                        if cancel_flag.load(Ordering::Relaxed) {
                            ctrl_watch.cancel();
                            break;
                        }
                        if pause_flag.load(Ordering::Relaxed) {
                            ctrl_watch.pause();
                            break;
                        }
                        std::thread::sleep(Duration::from_millis(80));
                    }
                });

                let req = DownloadRequest {
                    url: url.clone(),
                    dest_dir: dest_dir.clone(),
                    file_name: None,
                    expected_sha256: expected_sha256.clone(),
                    expected_blake3: None,
                    max_streams: rf_download::engine::DEFAULT_MAX_STREAMS,
                };
                let t_prog = t.clone();
                let outcome = download_blocking(req, ctrl, move |p| {
                    let total = p.total_bytes.unwrap_or(0);
                    t_prog.bytes.set(p.downloaded_bytes, total.max(p.downloaded_bytes));
                    let total_units = total.min(u64::from(u32::MAX)).max(1) as u32;
                    let done_units = p.downloaded_bytes.min(u64::from(total_units)) as u32;
                    let status_note = match p.phase {
                        DownloadPhase::Probing => "Probing server ranges...".to_string(),
                        DownloadPhase::Verifying => "Verifying SHA-256 / BLAKE3...".to_string(),
                        DownloadPhase::Paused => "Paused (resumable)".to_string(),
                        DownloadPhase::Cancelled => "Cancelled".to_string(),
                        DownloadPhase::Completed => "Verified".to_string(),
                        DownloadPhase::Downloading => {
                            let speed = rf_core::format::size(p.speed_bps);
                            let eta = p.eta_seconds.map(|s| format!(" · ETA {s}s")).unwrap_or_default();
                            let streams = p.active_streams.max(1);
                            format!("{streams} streams · {speed}/s{eta}")
                        }
                    };
                    (t_prog.on_progress)(total_units, done_units, Some(status_note));
                });
                watch_done.store(true, Ordering::Relaxed);

                match outcome? {
                    DownloadOutcome::Cancelled => return Ok(false),
                    DownloadOutcome::Paused { .. } => {
                        t.paused.store(true, Ordering::Relaxed);
                        continue;
                    }
                    DownloadOutcome::Completed { path, digests } => {
                        completed_outcome = Some((path, digests));
                        break;
                    }
                }
            }

            let Some((path, digests)) = completed_outcome else {
                return Ok(false);
            };
            let _op_id = id_for_worker.load(Ordering::Relaxed);
            log::info!(
                "rf-download completed {} (sha256={}, blake3={})",
                path.display(),
                &digests.sha256_hex[..12],
                &digests.blake3_hex[..12]
            );

            if auto_extract && rf_archive::is_supported(&path) {
                let stem = path.file_stem().map(|s| s.to_string_lossy().into_owned()).unwrap_or_else(|| "extracted".into());
                let extract_dir = dest_dir.join(stem);
                let _ = std::fs::create_dir_all(&extract_dir);
                let mut prog = |p: rf_archive::Progress| {
                    let tot = p.total_bytes.max(1);
                    let pct = (p.done_bytes * 100 / tot).min(100) as u32;
                    (t.on_progress)(100, pct, Some(format!("Extracting: {}", p.current)));
                };
                rf_archive::extract(&path, &extract_dir, &mut prog, &|| t.cancel.load(Ordering::Relaxed))?;
            }
            Ok(true)
        },
        None,
    );
    card_id.store(id, Ordering::Relaxed);
}
