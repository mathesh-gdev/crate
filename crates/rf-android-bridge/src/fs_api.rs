use std::path::Path;

use crate::types::{BridgeError, DirScanStats, HashResult};

#[uniffi::export]
pub fn scan_dir_stats(path: String) -> Result<DirScanStats, BridgeError> {
    let root = Path::new(&path);
    if !root.exists() {
        return Err(BridgeError::Message {
            msg: format!("Path does not exist: {path}"),
        });
    }
    let mut stack = vec![root.to_path_buf()];
    let mut stats = DirScanStats {
        total_bytes: 0,
        file_count: 0,
        dir_count: 0,
    };
    while let Some(dir) = stack.pop() {
        let Ok(rd) = std::fs::read_dir(&dir) else { continue };
        for entry in rd.flatten() {
            let Ok(ft) = entry.file_type() else { continue };
            if ft.is_symlink() {
                continue;
            }
            if ft.is_dir() {
                stats.dir_count += 1;
                stack.push(entry.path());
            } else if let Ok(meta) = entry.metadata() {
                stats.file_count += 1;
                stats.total_bytes = stats.total_bytes.saturating_add(meta.len());
            }
        }
    }
    Ok(stats)
}

#[uniffi::export]
pub fn hash_file(path: String) -> Result<HashResult, BridgeError> {
    let d = rf_download::verify::compute_digests(Path::new(&path))?;
    Ok(HashResult {
        sha256_hex: d.sha256_hex,
        blake3_hex: d.blake3_hex,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn scans_dir_and_computes_hashes() {
        let dir = std::env::temp_dir().join(format!("crate-bridge-fs-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(dir.join("sub")).unwrap();
        let file = dir.join("sub/hello.txt");
        std::fs::write(&file, b"crate").unwrap();
        let stats = scan_dir_stats(dir.display().to_string()).unwrap();
        assert_eq!(stats.file_count, 1);
        assert_eq!(stats.dir_count, 1);
        assert_eq!(stats.total_bytes, 5);
        let digests = hash_file(file.display().to_string()).unwrap();
        assert_eq!(digests.sha256_hex.len(), 64);
        assert_eq!(digests.blake3_hex.len(), 64);
        let _ = std::fs::remove_dir_all(&dir);
    }
}
