//! New+ Custom Templates from `%AppData%\Crate\Templates`: supports both single files and nested folder trees.

use std::path::{Path, PathBuf};

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct TemplateItem {
    pub label: String,
    pub path: PathBuf,
    pub is_dir: bool,
}

pub fn templates_dir() -> Option<PathBuf> {
    crate::settings::app_dir().map(|d| d.join("Templates"))
}

pub fn ensure_dir() -> Option<PathBuf> {
    let dir = templates_dir()?;
    let _ = std::fs::create_dir_all(&dir);
    Some(dir)
}

/// Lists custom files and directory trees placed in `%AppData%\Crate\Templates`.
pub fn list() -> Vec<TemplateItem> {
    let Some(dir) = templates_dir() else { return Vec::new() };
    list_in(&dir)
}

pub fn list_in(dir: &Path) -> Vec<TemplateItem> {
    let Ok(rd) = std::fs::read_dir(dir) else { return Vec::new() };
    let mut items: Vec<TemplateItem> = rd
        .flatten()
        .filter_map(|e| {
            let ft = e.file_type().ok()?;
            if ft.is_symlink() {
                return None;
            }
            let path = e.path();
            let is_dir = ft.is_dir();
            let raw_name = e.file_name().to_string_lossy().into_owned();
            if raw_name.starts_with('.') {
                return None;
            }
            let label = if is_dir {
                raw_name
            } else {
                path.file_stem().map(|s| s.to_string_lossy().into_owned()).filter(|s| !s.is_empty()).unwrap_or(raw_name)
            };
            Some(TemplateItem { label, path, is_dir })
        })
        .collect();
    items.sort_by(|a, b| b.is_dir.cmp(&a.is_dir).then_with(|| a.label.to_lowercase().cmp(&b.label.to_lowercase())));
    items
}

/// Instantiates `template` inside `dest_dir`, preserving folder structure recursively and picking a collision-free name.
pub fn apply_template(template: &TemplateItem, dest_dir: &Path) -> anyhow::Result<PathBuf> {
    let base_name = template
        .path
        .file_name()
        .map(|n| n.to_string_lossy().into_owned())
        .ok_or_else(|| anyhow::anyhow!("Invalid template path"))?;
    let (stem, ext) = if template.is_dir {
        (base_name.as_str(), "")
    } else {
        rf_core::rename::split_ext(&base_name, false)
    };
    let target = rf_win::fileops::unique_name(dest_dir, stem, ext);
    if template.is_dir {
        copy_dir_recursive(&template.path, &target)?;
    } else {
        std::fs::copy(&template.path, &target)?;
    }
    Ok(target)
}

fn copy_dir_recursive(src: &Path, dst: &Path) -> anyhow::Result<()> {
    std::fs::create_dir_all(dst)?;
    for entry in std::fs::read_dir(src)?.flatten() {
        let ft = entry.file_type()?;
        if ft.is_symlink() {
            continue;
        }
        let target = dst.join(entry.file_name());
        if ft.is_dir() {
            copy_dir_recursive(&entry.path(), &target)?;
        } else {
            std::fs::copy(entry.path(), target)?;
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn lists_and_applies_file_and_directory_templates_uniquely() {
        let root = std::env::temp_dir().join(format!("crate-tpl-test-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&root);
        let tpl = root.join("Templates");
        let dst = root.join("Work");
        std::fs::create_dir_all(tpl.join("Rust Starter/src")).unwrap();
        std::fs::write(tpl.join("Rust Starter/src/main.rs"), b"fn main() {}").unwrap();
        std::fs::write(tpl.join("Meeting Note.md"), b"# Notes").unwrap();
        std::fs::create_dir_all(&dst).unwrap();

        let listed = list_in(&tpl);
        assert_eq!(listed.len(), 2);
        assert!(listed[0].is_dir);

        let created_dir = apply_template(&listed[0], &dst).unwrap();
        assert!(created_dir.join("src/main.rs").is_file());

        let first = apply_template(&listed[1], &dst).unwrap();
        let second = apply_template(&listed[1], &dst).unwrap();
        assert_ne!(first, second);
        assert_eq!(std::fs::read_to_string(&first).unwrap(), "# Notes");
        let _ = std::fs::remove_dir_all(&root);
    }
}
