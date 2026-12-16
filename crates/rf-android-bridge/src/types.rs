#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum BridgeError {
    #[error("{msg}")]
    Message { msg: String },
}

impl From<anyhow::Error> for BridgeError {
    fn from(e: anyhow::Error) -> Self {
        Self::Message { msg: format!("{e:#}") }
    }
}

impl From<std::io::Error> for BridgeError {
    fn from(e: std::io::Error) -> Self {
        Self::Message { msg: e.to_string() }
    }
}

impl From<rf_nearby::NearbyError> for BridgeError {
    fn from(e: rf_nearby::NearbyError) -> Self {
        Self::Message { msg: e.to_string() }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct ArchiveItem {
    pub path: String,
    pub is_dir: bool,
    pub size: u64,
    pub packed_size: u64,
    pub modified_ms: i64,
    pub encrypted: bool,
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum ArchiveFormat {
    Zip,
    SevenZ,
    TarZst,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct ExtractResult {
    pub files: u64,
    pub dirs: u64,
    pub bytes: u64,
    pub dest_dir: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct DirScanStats {
    pub total_bytes: u64,
    pub file_count: u64,
    pub dir_count: u64,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct HashResult {
    pub sha256_hex: String,
    pub blake3_hex: String,
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum VisibilityMode {
    Off,
    Trusted,
    Everyone,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct PeerInfo {
    pub id: String,
    pub name: String,
    pub os: String,
    pub trusted: bool,
    pub link_mbps: u32,
    pub estimate_bps: u64,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct OfferInfo {
    pub id: u64,
    pub transfer_id: u64,
    pub peer_id: String,
    pub peer_name: String,
    pub trusted: bool,
    pub item_names: Vec<String>,
    pub total_bytes: u64,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct DownloadStatusInfo {
    pub phase: String,
    pub final_path: String,
    pub downloaded_bytes: u64,
    pub total_bytes: u64,
    pub speed_bps: u64,
    pub eta_seconds: u64,
    pub active_streams: u32,
}

#[uniffi::export(callback_interface)]
pub trait ProgressListener: Send + Sync {
    fn on_progress(&self, done: u64, total: u64, current: String);
}

#[uniffi::export(callback_interface)]
pub trait NearbyEventCallback: Send + Sync {
    fn on_peers_changed(&self, peers: Vec<PeerInfo>);
    fn on_offer(&self, offer: OfferInfo);
    fn on_receiving(&self, offer: OfferInfo);
    fn on_progress(&self, transfer_id: u64, done: u64, total: u64);
    fn on_finished(&self, transfer_id: u64, ok: bool, error: String, paths: Vec<String>);
    fn on_pairing_code(&self, peer_id: String, code: String);
    fn on_paired(&self, peer_id: String, ok: bool);
    fn on_status(&self, ready: bool, reason: String);
}

#[uniffi::export(callback_interface)]
pub trait DownloadCallback: Send + Sync {
    fn on_progress(&self, status: DownloadStatusInfo);
}
