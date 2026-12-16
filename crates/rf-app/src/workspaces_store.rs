//! Saved named multi-tab / dual-pane workspace presets in `%LocalAppData%\Crate\workspaces.json`.

use std::path::PathBuf;

use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct SavedPaneTab {
    pub left: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub right: Option<String>,
    #[serde(default)]
    pub right_active: bool,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub title: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct WorkspacePreset {
    pub name: String,
    pub tabs: Vec<SavedPaneTab>,
    #[serde(default)]
    pub active: usize,
    #[serde(default)]
    pub updated_unix_ms: i64,
}

pub fn store_path() -> Option<PathBuf> {
    crate::settings::local_data_dir().map(|d| d.join("workspaces.json"))
}

pub fn load_all() -> Vec<WorkspacePreset> {
    let Some(path) = store_path() else { return Vec::new() };
    let Ok(bytes) = std::fs::read(path) else { return Vec::new() };
    serde_json::from_slice(&bytes).unwrap_or_default()
}

pub fn save_all(presets: &[WorkspacePreset]) -> anyhow::Result<()> {
    let path = store_path().ok_or_else(|| anyhow::anyhow!("LocalAppData path unavailable"))?;
    if let Some(parent) = path.parent() {
        std::fs::create_dir_all(parent)?;
    }
    let json = serde_json::to_vec_pretty(presets)?;
    std::fs::write(path, json)?;
    Ok(())
}

pub fn upsert(preset: WorkspacePreset) -> anyhow::Result<Vec<WorkspacePreset>> {
    let mut list = load_all();
    if let Some(existing) = list.iter_mut().find(|p| p.name.eq_ignore_ascii_case(&preset.name)) {
        *existing = preset;
    } else {
        list.push(preset);
    }
    list.sort_by(|a, b| a.name.to_lowercase().cmp(&b.name.to_lowercase()));
    save_all(&list)?;
    Ok(list)
}

pub fn delete(name: &str) -> anyhow::Result<Vec<WorkspacePreset>> {
    let mut list = load_all();
    list.retain(|p| !p.name.eq_ignore_ascii_case(name));
    save_all(&list)?;
    Ok(list)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn roundtrip_serialization_preserves_tabs_and_dual_pane() {
        let presets = vec![WorkspacePreset {
            name: "Dev".into(),
            tabs: vec![SavedPaneTab {
                left: r"C:\Projects\Crate".into(),
                right: Some(r"C:\Downloads".into()),
                right_active: true,
                title: Some("Workspace".into()),
            }],
            active: 0,
            updated_unix_ms: 1_700_000_000_000,
        }];
        let json = serde_json::to_vec(&presets).unwrap();
        let back: Vec<WorkspacePreset> = serde_json::from_slice(&json).unwrap();
        assert_eq!(back, presets);
    }
}
