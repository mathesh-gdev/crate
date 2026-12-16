use std::io::Read;
use std::path::Path;

use sha2::{Digest as _, Sha256};

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct DigestResult {
    pub sha256_hex: String,
    pub blake3_hex: String,
}

/// Computes SHA-256 and BLAKE3 digests of `path` in a single streaming pass.
pub fn compute_digests(path: &Path) -> anyhow::Result<DigestResult> {
    let mut file = std::fs::File::open(path)?;
    let mut sha = Sha256::new();
    let mut b3 = blake3::Hasher::new();
    let mut buf = vec![0u8; 256 * 1024];
    loop {
        let n = file.read(&mut buf)?;
        if n == 0 {
            break;
        }
        sha.update(&buf[..n]);
        b3.update(&buf[..n]);
    }
    Ok(DigestResult {
        sha256_hex: to_lower_hex(&sha.finalize()),
        blake3_hex: b3.finalize().to_hex().to_string(),
    })
}

pub fn verify_file(path: &Path, expected_sha256: Option<&str>, expected_blake3: Option<&str>) -> anyhow::Result<DigestResult> {
    let digests = compute_digests(path)?;
    if let Some(exp) = expected_sha256.map(str::trim).filter(|s| !s.is_empty()) {
        if !digests.sha256_hex.eq_ignore_ascii_case(exp) {
            anyhow::bail!("SHA-256 mismatch: expected {exp}, got {}", digests.sha256_hex);
        }
    }
    if let Some(exp) = expected_blake3.map(str::trim).filter(|s| !s.is_empty()) {
        if !digests.blake3_hex.eq_ignore_ascii_case(exp) {
            anyhow::bail!("BLAKE3 mismatch: expected {exp}, got {}", digests.blake3_hex);
        }
    }
    Ok(digests)
}

fn to_lower_hex(bytes: &[u8]) -> String {
    let mut s = String::with_capacity(bytes.len() * 2);
    for b in bytes {
        use std::fmt::Write;
        let _ = write!(&mut s, "{b:02x}");
    }
    s
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn verifies_sha256_and_blake3_streaming() {
        let dir = tempfile::tempdir().unwrap();
        let file = dir.path().join("payload.bin");
        std::fs::write(&file, b"crate download payload").unwrap();
        let digests = compute_digests(&file).unwrap();
        assert_eq!(digests.sha256_hex.len(), 64);
        assert_eq!(digests.blake3_hex.len(), 64);
        assert!(verify_file(&file, Some(&digests.sha256_hex), Some(&digests.blake3_hex)).is_ok());
        assert!(verify_file(&file, Some("0000"), None).is_err());
    }
}
