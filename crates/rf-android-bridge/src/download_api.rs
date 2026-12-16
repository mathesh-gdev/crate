use std::path::PathBuf;
use std::sync::Arc;

use rf_download::{DownloadController, DownloadOutcome, DownloadPhase, DownloadRequest, download_blocking};

use crate::types::{BridgeError, DownloadCallback, DownloadStatusInfo};

#[derive(uniffi::Object)]
pub struct DownloadHandle {
    ctrl: DownloadController,
}

#[uniffi::export]
pub fn new_download_handle() -> Arc<DownloadHandle> {
    Arc::new(DownloadHandle {
        ctrl: DownloadController::new(),
    })
}

#[uniffi::export]
impl DownloadHandle {
    pub fn pause(&self) {
        self.ctrl.pause();
    }

    pub fn resume(&self) {
        self.ctrl.resume();
    }

    pub fn cancel(&self) {
        self.ctrl.cancel();
    }
}

#[uniffi::export]
pub fn run_download(
    url: String,
    dest_dir: String,
    file_name: Option<String>,
    expected_sha256: Option<String>,
    expected_blake3: Option<String>,
    handle: Arc<DownloadHandle>,
    cb: Box<dyn DownloadCallback>,
) -> Result<String, BridgeError> {
    let cb: Arc<dyn DownloadCallback> = Arc::from(cb);
    let req = DownloadRequest {
        url,
        dest_dir: PathBuf::from(dest_dir),
        file_name: file_name.filter(|s| !s.trim().is_empty()),
        expected_sha256: expected_sha256.filter(|s| !s.trim().is_empty()),
        expected_blake3: expected_blake3.filter(|s| !s.trim().is_empty()),
        max_streams: rf_download::engine::DEFAULT_MAX_STREAMS,
    };
    let outcome = download_blocking(req, handle.ctrl.clone(), move |p| {
        let phase = match p.phase {
            DownloadPhase::Probing => "probing",
            DownloadPhase::Downloading => "downloading",
            DownloadPhase::Verifying => "verifying",
            DownloadPhase::Completed => "completed",
            DownloadPhase::Paused => "paused",
            DownloadPhase::Cancelled => "cancelled",
        };
        cb.on_progress(DownloadStatusInfo {
            phase: phase.to_string(),
            final_path: p.final_path.display().to_string(),
            downloaded_bytes: p.downloaded_bytes,
            total_bytes: p.total_bytes.unwrap_or(0),
            speed_bps: p.speed_bps,
            eta_seconds: p.eta_seconds.unwrap_or(0),
            active_streams: p.active_streams as u32,
        });
    })?;
    Ok(match outcome {
        DownloadOutcome::Completed { path, .. } => path.display().to_string(),
        DownloadOutcome::Paused { .. } => "PAUSED".to_string(),
        DownloadOutcome::Cancelled => "CANCELLED".to_string(),
    })
}
