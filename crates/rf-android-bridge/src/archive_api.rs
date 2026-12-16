use std::path::{Path, PathBuf};

use crate::types::{ArchiveFormat, ArchiveItem, BridgeError, ExtractResult, ProgressListener};

#[uniffi::export]
pub fn archive_is_supported(path: String) -> bool {
    rf_archive::is_supported(Path::new(&path))
}

#[uniffi::export]
pub fn archive_is_editable(path: String) -> bool {
    rf_archive::edit::is_editable(Path::new(&path))
}

#[uniffi::export]
pub fn archive_needs_password(path: String) -> Result<bool, BridgeError> {
    Ok(rf_archive::needs_password(Path::new(&path))?)
}

#[uniffi::export]
pub fn archive_list(path: String, password: Option<String>) -> Result<Vec<ArchiveItem>, BridgeError> {
    let opts = rf_archive::Options {
        password: password.filter(|p| !p.is_empty()),
        ..Default::default()
    };
    let entries = rf_archive::list_with(Path::new(&path), &opts)?;
    Ok(entries
        .into_iter()
        .map(|e| ArchiveItem {
            path: e.path,
            is_dir: e.is_dir,
            size: e.size,
            packed_size: e.packed,
            modified_ms: e.modified_ms,
            encrypted: e.encrypted,
        })
        .collect())
}

#[uniffi::export]
pub fn archive_extract(
    archive_path: String,
    dest_dir: String,
    only_entries: Vec<String>,
    password: Option<String>,
    cb: Box<dyn ProgressListener>,
) -> Result<ExtractResult, BridgeError> {
    let opts = rf_archive::Options {
        password: password.filter(|p| !p.is_empty()),
        only: only_entries,
        ..Default::default()
    };
    let mut prog = |p: rf_archive::Progress| {
        cb.on_progress(p.done_bytes, p.total_bytes, p.current);
    };
    let stats = rf_archive::extract_with(Path::new(&archive_path), Path::new(&dest_dir), &opts, &mut prog, &|| false)?;
    Ok(ExtractResult {
        files: stats.files,
        dirs: stats.dirs,
        bytes: stats.bytes,
        dest_dir,
    })
}

#[uniffi::export]
pub fn archive_create(
    source_paths: Vec<String>,
    dest_archive: String,
    format: ArchiveFormat,
    level: u32,
    password: Option<String>,
    cb: Box<dyn ProgressListener>,
) -> Result<String, BridgeError> {
    let sources: Vec<PathBuf> = source_paths.into_iter().map(PathBuf::from).collect();
    let fmt = match format {
        ArchiveFormat::Zip => rf_archive::Format::Zip,
        ArchiveFormat::SevenZ => rf_archive::Format::SevenZ,
        ArchiveFormat::TarZst => rf_archive::Format::TarZst,
    };
    let opts = rf_archive::CompressOptions {
        password: password.filter(|p| !p.is_empty()),
        ..Default::default()
    };
    let mut prog = |p: rf_archive::Progress| {
        cb.on_progress(p.done_bytes, p.total_bytes, p.current);
    };
    let stats = rf_archive::compress_with(&sources, Path::new(&dest_archive), fmt, level, &opts, &mut prog, &|| false)?;
    Ok(stats.path.display().to_string())
}

#[uniffi::export]
pub fn archive_add(
    archive_path: String,
    source_paths: Vec<String>,
    inner_dir: String,
    password: Option<String>,
    cb: Box<dyn ProgressListener>,
) -> Result<(), BridgeError> {
    let sources: Vec<PathBuf> = source_paths.into_iter().map(PathBuf::from).collect();
    let opts = rf_archive::Options {
        password: password.filter(|p| !p.is_empty()),
        ..Default::default()
    };
    let mut prog = |p: rf_archive::Progress| {
        cb.on_progress(p.done_bytes, p.total_bytes, p.current);
    };
    rf_archive::edit::add(Path::new(&archive_path), &sources, &inner_dir, &opts, &mut prog, &|| false)?;
    Ok(())
}

#[uniffi::export]
pub fn archive_delete(
    archive_path: String,
    inner_paths: Vec<String>,
    password: Option<String>,
    cb: Box<dyn ProgressListener>,
) -> Result<(), BridgeError> {
    let opts = rf_archive::Options {
        password: password.filter(|p| !p.is_empty()),
        ..Default::default()
    };
    let mut prog = |p: rf_archive::Progress| {
        cb.on_progress(p.done_bytes, p.total_bytes, p.current);
    };
    rf_archive::edit::delete(Path::new(&archive_path), &inner_paths, &opts, &mut prog, &|| false)?;
    Ok(())
}
