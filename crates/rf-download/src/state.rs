use std::path::{Path, PathBuf};

use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct SegmentRecord {
    pub id: usize,
    pub start: u64,
    /// Inclusive end byte offset. `None` only for unknown-length single streams.
    pub end: Option<u64>,
    pub downloaded: u64,
    pub completed: bool,
}

impl SegmentRecord {
    pub fn cursor(&self) -> u64 {
        self.start.saturating_add(self.downloaded)
    }

    pub fn remaining(&self) -> u64 {
        match self.end {
            Some(end) if !self.completed && self.cursor() <= end => end - self.cursor() + 1,
            _ => 0,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct DownloadState {
    pub url: String,
    pub final_path: PathBuf,
    pub total_bytes: Option<u64>,
    pub accept_ranges: bool,
    pub if_range: Option<String>,
    pub segments: Vec<SegmentRecord>,
    pub expected_sha256: Option<String>,
    pub expected_blake3: Option<String>,
}

pub fn part_path_for(final_path: &Path) -> PathBuf {
    let mut os = final_path.as_os_str().to_os_string();
    os.push(".cratepart");
    PathBuf::from(os)
}

pub fn meta_path_for(final_path: &Path) -> PathBuf {
    let mut os = final_path.as_os_str().to_os_string();
    os.push(".cratepart.json");
    PathBuf::from(os)
}

pub fn load_state(meta_path: &Path) -> Option<DownloadState> {
    let bytes = std::fs::read(meta_path).ok()?;
    serde_json::from_slice(&bytes).ok()
}

pub fn save_state(meta_path: &Path, state: &DownloadState) -> anyhow::Result<()> {
    if let Some(parent) = meta_path.parent() {
        std::fs::create_dir_all(parent)?;
    }
    let tmp = meta_path.with_extension("json.tmp");
    let json = serde_json::to_vec_pretty(state)?;
    std::fs::write(&tmp, json)?;
    std::fs::rename(tmp, meta_path)?;
    Ok(())
}

pub fn plan_initial_segments(total_bytes: Option<u64>, accept_ranges: bool, max_streams: usize, threshold_bytes: u64) -> Vec<SegmentRecord> {
    let Some(total) = total_bytes else {
        return vec![SegmentRecord { id: 0, start: 0, end: None, downloaded: 0, completed: false }];
    };
    if total == 0 {
        return vec![SegmentRecord { id: 0, start: 0, end: Some(0), downloaded: 0, completed: true }];
    }
    if !accept_ranges || total < threshold_bytes || max_streams <= 1 {
        return vec![SegmentRecord { id: 0, start: 0, end: Some(total - 1), downloaded: 0, completed: false }];
    }
    let count = max_streams.min(total as usize).max(1);
    let chunk = total / count as u64;
    let rem = total % count as u64;
    let mut start = 0u64;
    let mut out = Vec::with_capacity(count);
    for id in 0..count {
        let len = chunk + u64::from((id as u64) < rem);
        let end = start + len - 1;
        out.push(SegmentRecord { id, start, end: Some(end), downloaded: 0, completed: false });
        start = end + 1;
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn splits_above_threshold_into_eight_contiguous_segments() {
        let total = 32 * 1024 * 1024 + 5;
        let segs = plan_initial_segments(Some(total), true, 8, 20 * 1024 * 1024);
        assert_eq!(segs.len(), 8);
        assert_eq!(segs.first().unwrap().start, 0);
        assert_eq!(segs.last().unwrap().end, Some(total - 1));
        let sum: u64 = segs.iter().map(SegmentRecord::remaining).sum();
        assert_eq!(sum, total);
        for w in segs.windows(2) {
            assert_eq!(w[0].end.unwrap() + 1, w[1].start);
        }
    }

    #[test]
    fn falls_back_to_single_stream_under_threshold_or_non_range() {
        let small = plan_initial_segments(Some(5 * 1024 * 1024), true, 8, 20 * 1024 * 1024);
        assert_eq!(small.len(), 1);
        let no_range = plan_initial_segments(Some(50 * 1024 * 1024), false, 8, 20 * 1024 * 1024);
        assert_eq!(no_range.len(), 1);
    }

    #[test]
    fn persists_and_reloads_cratepart_json() {
        let dir = tempfile::tempdir().unwrap();
        let target = dir.path().join("ubuntu.iso");
        let meta = meta_path_for(&target);
        let st = DownloadState {
            url: "https://example.com/ubuntu.iso".into(),
            final_path: target.clone(),
            total_bytes: Some(1000),
            accept_ranges: true,
            if_range: Some("\"abc\"".into()),
            segments: vec![SegmentRecord { id: 0, start: 0, end: Some(999), downloaded: 250, completed: false }],
            expected_sha256: None,
            expected_blake3: None,
        };
        save_state(&meta, &st).unwrap();
        assert_eq!(load_state(&meta), Some(st));
    }
}
