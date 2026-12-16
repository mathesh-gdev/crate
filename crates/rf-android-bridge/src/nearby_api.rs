use std::sync::Arc;

use rf_nearby::{Config, Nearby, NearbyListener, NetStatus, Offer, Peer, SpeedResult, TransferResult, Visibility};

use crate::types::{BridgeError, NearbyEventCallback, OfferInfo, PeerInfo, VisibilityMode};

struct ListenerAdapter(Arc<dyn NearbyEventCallback>);

fn to_peer(p: Peer) -> PeerInfo {
    PeerInfo {
        id: p.id,
        name: p.name,
        os: p.os,
        trusted: p.trusted,
        link_mbps: p.link_mbps,
        estimate_bps: p.estimate_bps,
    }
}

fn to_offer(o: Offer) -> OfferInfo {
    OfferInfo {
        id: o.id,
        transfer_id: o.transfer,
        peer_id: o.from_id,
        peer_name: o.from_name,
        trusted: o.trusted,
        item_names: o.names,
        total_bytes: o.total_bytes,
    }
}

impl NearbyListener for ListenerAdapter {
    fn peers_changed(&self, peers: Vec<Peer>) {
        self.0.on_peers_changed(peers.into_iter().map(to_peer).collect());
    }

    fn offer(&self, offer: Offer) {
        self.0.on_offer(to_offer(offer));
    }

    fn receiving(&self, offer: Offer) {
        self.0.on_receiving(to_offer(offer));
    }

    fn progress(&self, transfer: u64, done: u64, total: u64) {
        self.0.on_progress(transfer, done, total);
    }

    fn finished(&self, transfer: u64, result: TransferResult) {
        self.0.on_finished(
            transfer,
            result.ok,
            result.error.unwrap_or_default(),
            result.paths,
        );
    }

    fn pairing_code(&self, peer: String, code: String) {
        self.0.on_pairing_code(peer, code);
    }

    fn paired(&self, peer: String, ok: bool) {
        self.0.on_paired(peer, ok);
    }

    fn visibility_changed(&self, _visibility: Visibility) {}

    fn speed_measured(&self, _peer: String, _result: SpeedResult) {}

    fn status(&self, status: NetStatus) {
        match status {
            NetStatus::Ready => self.0.on_status(true, String::new()),
            NetStatus::DiscoveryUnavailable { reason } => self.0.on_status(false, reason),
        }
    }
}

#[derive(uniffi::Object)]
pub struct NearbyBridge {
    inner: Arc<Nearby>,
}

#[uniffi::export]
pub fn start_nearby(
    name: String,
    state_dir: String,
    inbox_dir: String,
    auto_accept_trusted: bool,
    listener: Box<dyn NearbyEventCallback>,
) -> Result<Arc<NearbyBridge>, BridgeError> {
    let cfg = Config {
        name,
        os: "android".to_string(),
        state_dir,
        inbox: inbox_dir,
        auto_accept_trusted,
        port: 0,
        discovery: true,
        everyone_minutes: 15,
        local_only: false,
    };
    let cb: Arc<dyn NearbyEventCallback> = Arc::from(listener);
    let inner = Nearby::start(cfg, Arc::new(ListenerAdapter(cb)))?;
    Ok(Arc::new(NearbyBridge { inner }))
}

#[uniffi::export]
impl NearbyBridge {
    pub fn device_id(&self) -> String {
        self.inner.id()
    }

    pub fn fingerprint(&self) -> String {
        self.inner.fingerprint()
    }

    pub fn port(&self) -> u32 {
        u32::from(self.inner.port())
    }

    pub fn set_visibility(&self, mode: VisibilityMode) {
        let vis = match mode {
            VisibilityMode::Off => Visibility::Off,
            VisibilityMode::Trusted => Visibility::Trusted,
            VisibilityMode::Everyone => Visibility::Everyone,
        };
        self.inner.set_visibility(vis);
    }

    pub fn refresh(&self) {
        self.inner.refresh();
    }

    pub fn peers(&self) -> Vec<PeerInfo> {
        self.inner.peers().into_iter().map(to_peer).collect()
    }

    pub fn pair(&self, peer_id: String) -> Result<(), BridgeError> {
        Ok(self.inner.pair(peer_id)?)
    }

    pub fn confirm_pairing(&self, peer_id: String, ok: bool) {
        self.inner.confirm_pairing(peer_id, ok);
    }

    pub fn send_paths(&self, peer_id: String, paths: Vec<String>) -> Result<u64, BridgeError> {
        Ok(self.inner.send(peer_id, paths)?)
    }

    pub fn send_to_address(&self, address: String, paths: Vec<String>) -> Result<u64, BridgeError> {
        Ok(self.inner.send_to_address(address, paths)?)
    }

    pub fn accept_offer(&self, offer_id: u64, dest_dir: String) {
        self.inner.accept(offer_id, dest_dir);
    }

    pub fn reject_offer(&self, offer_id: u64) {
        self.inner.reject(offer_id);
    }

    pub fn cancel_transfer(&self, transfer_id: u64) {
        self.inner.cancel(transfer_id);
    }

    pub fn shutdown(&self) {
        self.inner.stop();
    }
}
