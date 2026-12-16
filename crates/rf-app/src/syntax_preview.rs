//! Syntax-highlighted code rendering via `syntect` for the preview pane and Quick Look.

use std::sync::OnceLock;

use gpui_kit::{FontWeight, HighlightStyle, StyledText, rgb};
use syntect::easy::HighlightLines;
use syntect::highlighting::{FontStyle, ThemeSet};
use syntect::parsing::SyntaxSet;

static SS: OnceLock<SyntaxSet> = OnceLock::new();
static TS: OnceLock<ThemeSet> = OnceLock::new();

pub fn is_code_ext(ext: &str) -> bool {
    matches!(
        ext.to_ascii_lowercase().as_str(),
        "rs" | "ts" | "tsx" | "js" | "jsx" | "mjs" | "cjs" | "py" | "kt" | "java" | "c" | "h" | "cpp" | "hpp" | "cc" | "cs"
            | "go" | "rb" | "php" | "swift" | "dart" | "toml" | "yaml" | "yml" | "json" | "jsonc" | "xml" | "html" | "htm"
            | "css" | "scss" | "sql" | "sh" | "bash" | "ps1" | "bat" | "cmd" | "gradle" | "kts" | "diff" | "patch"
    )
}

/// Renders `text` with syntax highlighting runs suitable for GPUI `StyledText`. Returns `None` if syntax is plain/unsupported.
pub fn highlighted_styled_text(ext: &str, text: &str, dark: bool) -> Option<StyledText> {
    if text.is_empty() || text.len() > 64 * 1024 {
        return None;
    }
    let ss = SS.get_or_init(SyntaxSet::load_defaults_newlines);
    let ts = TS.get_or_init(ThemeSet::load_defaults);
    let lower_ext = ext.to_ascii_lowercase();
    let syntax = ss
        .find_syntax_by_extension(ext)
        .or_else(|| {
            let fallback = match lower_ext.as_str() {
                "kt" | "kts" => Some("scala"),
                "ts" | "tsx" | "jsx" | "mjs" | "cjs" => Some("js"),
                "toml" | "ps1" => Some("yaml"),
                _ => None,
            }?;
            ss.find_syntax_by_extension(fallback).or_else(|| match lower_ext.as_str() {
                "kt" | "kts" => ss.find_syntax_by_extension("java"),
                _ => None,
            })
        })
        .or_else(|| ss.find_syntax_by_first_line(text.lines().next().unwrap_or("")))?;
    if syntax.name == "Plain Text" {
        return None;
    }
    let theme_name = if dark { "base16-ocean.dark" } else { "InspiredGitHub" };
    let theme = ts.themes.get(theme_name)?;
    let mut highlighter = HighlightLines::new(syntax, theme);
    let mut highlights: Vec<(std::ops::Range<usize>, HighlightStyle)> = Vec::new();
    let mut offset = 0usize;
    for line in syntect::util::LinesWithEndings::from(text) {
        let Ok(regions) = highlighter.highlight_line(line, ss) else {
            offset += line.len();
            continue;
        };
        for (style, piece) in regions {
            let len = piece.len();
            if len > 0 {
                let c = style.foreground;
                let color = rgb(((c.r as u32) << 16) | ((c.g as u32) << 8) | (c.b as u32));
                let font_weight = style.font_style.contains(FontStyle::BOLD).then_some(FontWeight::SEMIBOLD);
                let hs = HighlightStyle { color: Some(color.into()), font_weight, ..Default::default() };
                highlights.push((offset..offset + len, hs));
            }
            offset += len;
        }
    }
    Some(StyledText::new(text.to_string()).with_highlights(highlights))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn highlights_rust_and_kotlin_code() {
        assert!(highlighted_styled_text("rs", "pub fn main() { let x = 42; }\n", true).is_some());
        assert!(highlighted_styled_text("kt", "fun main() { println(\"Crate\") }\n", false).is_some());
        assert!(highlighted_styled_text("txt", "hello world\n", true).is_none());
    }
}
