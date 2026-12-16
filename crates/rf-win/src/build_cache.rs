//! Parallel scanner for regenerable developer build & package caches (`target`, `node_modules`, `.venv`, `__pycache__`).
//! Blocking: always run off the GPUI UI thread.

use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};

use rayon::prelude::*;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum CacheKind {
    RustTarget,
    NodeModules,
    PythonVenv,
    PyCache,
}

impl CacheKind {
    pub fn from_dir_name(name: &str) -> Option<Self> {
        if name.eq_ignore_ascii_case("target") {
            Some(Self::RustTarget)
        } else if name.eq_ignore_ascii_case("node_modules") {
            Some(Self::NodeModules)
        } else if name.eq_ignore_ascii_case(".venv") {
            Some(Self::PythonVenv)
        } else if name.eq_ignore_ascii_case("__pycache__") {
            Some(Self::PyCache)
        } else {
            None
        }
    }

    pub fn label(self) -> &'static str {
        match self {
            Self::RustTarget => "Rust target",
            Self::NodeModules => "Node modules",
            Self::PythonVenv => "Python venv",
            Self::PyCache => "Python cache",
        }
    }
}

#[derive(Debug, Clone)]
pub struct BuildCacheEntry {
    pub path: PathBuf,
    pub kind: CacheKind,
    pub bytes: u64,
    pub files: u64,
}

#[derive(Debug, Clone, Default)]
pub struct CleanSummary {
    pub deleted: usize,
    pub reclaimed_bytes: u64,
    pub errors: Vec<String>,
}

/// Scans `root` recursively (skipping symlinks/junctions) for regenerable build cache directories and measures each in parallel.
pub fn scan(root: &Path, cancel: &AtomicBool) -> Vec<BuildCacheEntry> {
    let mut found: Vec<(PathBuf, CacheKind)> = Vec::new();
    collect_cache_dirs(root, 0, cancel, &mut found);
    let mut entries: Vec<BuildCacheEntry> = found
        .into_par_iter()
        .filter_map(|(path, kind)| {
            if cancel.load(Ordering::Relaxed) {
                return None;
            }
            let (bytes, files) = measure_dir(&path, cancel);
            if files == 0 && bytes == 0 {
                return None;
            }
            Some(BuildCacheEntry { path, kind, bytes, files })
        })
        .collect();
    entries.sort_by(|a, b| b.bytes.cmp(&a.bytes).then_with(|| a.path.cmp(&b.path)));
    entries
}

/// Deletes the selected cache folders permanently.
pub fn clean(entries: &[BuildCacheEntry]) -> CleanSummary {
    let mut summary = CleanSummary::default();
    for entry in entries {
        match std::fs::remove_dir_all(&entry.path) {
            Ok(()) => {
                summary.deleted += 1;
                summary.reclaimed_bytes = summary.reclaimed_bytes.saturating_add(entry.bytes);
            }
            Err(e) => summary.errors.push(format!("{}: {e}", entry.path.display())),
        }
    }
    summary
}

const MAX_SCAN_DEPTH: usize = 8;

fn collect_cache_dirs(dir: &Path, depth: usize, cancel: &AtomicBool, out: &mut Vec<(PathBuf, CacheKind)>) {
    if depth > MAX_SCAN_DEPTH || cancel.load(Ordering::Relaxed) {
        return;
    }
    let Ok(rd) = std::fs::read_dir(dir) else { return };
    for entry in rd.flatten() {
        if cancel.load(Ordering::Relaxed) {
            return;
        }
        let Ok(ft) = entry.file_type() else { continue };
        if !ft.is_dir() || ft.is_symlink() {
            continue;
        }
        let name = entry.file_name();
        let name_str = name.to_string_lossy();
        let path = entry.path();
        if let Some(kind) = CacheKind::from_dir_name(&name_str) {
            if kind == CacheKind::RustTarget && !is_cargo_target(&path) {
                collect_cache_dirs(&path, depth + 1, cancel, out);
                continue;
            }
            out.push((path, kind));
        } else if !name_str.eq_ignore_ascii_case(".git") {
            collect_cache_dirs(&path, depth + 1, cancel, out);
        }
    }
}

fn is_cargo_target(target_dir: &Path) -> bool {
    let Some(parent) = target_dir.parent() else { return false };
    parent.join("Cargo.toml").is_file() || target_dir.join(".rustc_info.json").is_file() || target_dir.join("CACHEDIR.TAG").is_file()
}

fn measure_dir(dir: &Path, cancel: &AtomicBool) -> (u64, u64) {
    if cancel.load(Ordering::Relaxed) {
        return (0, 0);
    }
    let Ok(rd) = std::fs::read_dir(dir) else { return (0, 0) };
    let mut bytes = 0u64;
    let mut files = 0u64;
    for entry in rd.flatten() {
        if cancel.load(Ordering::Relaxed) {
            break;
        }
        let Ok(ft) = entry.file_type() else { continue };
        if ft.is_symlink() {
            continue;
        }
        if ft.is_dir() {
            let (b, f) = measure_dir(&entry.path(), cancel);
            bytes = bytes.saturating_add(b);
            files = files.saturating_add(f);
        } else if let Ok(meta) = entry.metadata() {
            bytes = bytes.saturating_add(meta.len());
            files += 1;
        }
    }
    (bytes, files)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn detects_cargo_target_and_node_modules() {
        let dir = std::env::temp_dir().join(format!("crate-cache-test-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(dir.join("proj/target/debug")).unwrap();
        std::fs::write(dir.join("proj/Cargo.toml"), "[package]\nname = \"x\"\n").unwrap();
        std::fs::write(dir.join("proj/target/debug/bin.pdb"), vec![1u8; 256]).unwrap();
        std::fs::create_dir_all(dir.join("web/node_modules/pkg")).unwrap();
        std::fs::write(dir.join("web/node_modules/pkg/index.js"), vec![2u8; 128]).unwrap();
        // Plain "target" without Cargo.toml should not match blindly
        std::fs::create_dir_all(dir.join("notes/target")).unwrap();
        std::fs::write(dir.join("notes/target/readme.txt"), b"keep").unwrap();

        let found = scan(&dir, &AtomicBool::new(false));
        assert_eq!(found.len(), 2);
        assert_eq!(found[0].kind, CacheKind::RustTarget);
        assert_eq!(found[0].bytes, 256);
        assert_eq!(found[1].kind, CacheKind::NodeModules);
        assert_eq!(found[1].bytes, 128);

        let cleaned = clean(&found);
        assert_eq!(cleaned.deleted, 2);
        assert!(dir.join("notes/target/readme.txt").exists());
        let _ = std::fs::remove_dir_all(&dir);
    }
}
