use reqwest::header::{ACCEPT_RANGES, CONTENT_DISPOSITION, CONTENT_LENGTH, CONTENT_RANGE, ETAG, LAST_MODIFIED, RANGE};
use reqwest::Client;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ProbeInfo {
    pub total_bytes: Option<u64>,
    pub accept_ranges: bool,
    pub etag: Option<String>,
    pub last_modified: Option<String>,
    pub suggested_name: String,
    pub status_code: u16,
}

impl ProbeInfo {
    pub fn if_range_token(&self) -> Option<&str> {
        self.etag.as_deref().or(self.last_modified.as_deref())
    }
}

/// Probes the URL using `HEAD` and falls back to `Range: bytes=0-0` GET when `Content-Length` or `Accept-Ranges` is absent.
pub async fn probe_url(client: &Client, url: &str) -> anyhow::Result<ProbeInfo> {
    let head = client.head(url).send().await;
    if let Ok(resp) = head {
        let code = resp.status().as_u16();
        if resp.status().is_success() {
            let headers = resp.headers();
            let total_bytes = headers
                .get(CONTENT_LENGTH)
                .and_then(|v| v.to_str().ok())
                .and_then(|s| s.trim().parse::<u64>().ok());
            let accept_ranges = headers
                .get(ACCEPT_RANGES)
                .and_then(|v| v.to_str().ok())
                .is_some_and(|s| s.to_ascii_lowercase().contains("bytes"));
            let etag = header_str(headers, ETAG);
            let last_modified = header_str(headers, LAST_MODIFIED);
            let suggested_name = filename_from_headers_or_url(headers.get(CONTENT_DISPOSITION).and_then(|v| v.to_str().ok()), url);
            if total_bytes.is_some() && accept_ranges {
                return Ok(ProbeInfo { total_bytes, accept_ranges, etag, last_modified, suggested_name, status_code: code });
            }
        }
    }

    // Fallback probe with single-byte range request
    let resp = client.get(url).header(RANGE, "bytes=0-0").send().await?;
    let status = resp.status();
    let code = status.as_u16();
    if !status.is_success() && code != 206 {
        anyhow::bail!("HTTP probe failed with status {code}");
    }
    let headers = resp.headers();
    let mut accept_ranges = code == 206
        || headers
            .get(ACCEPT_RANGES)
            .and_then(|v| v.to_str().ok())
            .is_some_and(|s| s.to_ascii_lowercase().contains("bytes"));
    let range_total = headers
        .get(CONTENT_RANGE)
        .and_then(|v| v.to_str().ok())
        .and_then(parse_content_range_total);
    let content_len = headers
        .get(CONTENT_LENGTH)
        .and_then(|v| v.to_str().ok())
        .and_then(|s| s.trim().parse::<u64>().ok());
    let total_bytes = if code == 206 {
        accept_ranges = true;
        range_total
    } else {
        range_total.or(content_len)
    };
    let etag = header_str(headers, ETAG);
    let last_modified = header_str(headers, LAST_MODIFIED);
    let suggested_name = filename_from_headers_or_url(headers.get(CONTENT_DISPOSITION).and_then(|v| v.to_str().ok()), url);
    Ok(ProbeInfo { total_bytes, accept_ranges, etag, last_modified, suggested_name, status_code: code })
}

fn header_str(headers: &reqwest::header::HeaderMap, name: reqwest::header::HeaderName) -> Option<String> {
    headers
        .get(name)
        .and_then(|v| v.to_str().ok())
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
}

pub fn parse_content_range_total(header_val: &str) -> Option<u64> {
    let (_, total_part) = header_val.rsplit_once('/')?;
    let total = total_part.trim();
    if total == "*" {
        return None;
    }
    total.parse::<u64>().ok()
}

pub fn filename_from_headers_or_url(content_disposition: Option<&str>, url: &str) -> String {
    if let Some(cd) = content_disposition
        && let Some(parsed) = parse_content_disposition_filename(cd)
    {
        return sanitize_filename(&parsed);
    }
    if let Ok(parsed_url) = reqwest::Url::parse(url)
        && let Some(mut segs) = parsed_url.path_segments()
        && let Some(last) = segs.rfind(|s| !s.is_empty())
    {
        let decoded = percent_decode(last);
        let clean = sanitize_filename(&decoded);
        if !clean.is_empty() {
            return clean;
        }
    }
    "download.bin".to_string()
}

fn parse_content_disposition_filename(cd: &str) -> Option<String> {
    for part in cd.split(';').map(str::trim) {
        if let Some(rest) = part.strip_prefix("filename*=").or_else(|| part.strip_prefix("FILENAME*=")) {
            let value = rest.trim().trim_matches('"');
            let raw = value.split("''").nth(1).unwrap_or(value);
            let decoded = percent_decode(raw);
            if !decoded.trim().is_empty() {
                return Some(decoded);
            }
        }
    }
    for part in cd.split(';').map(str::trim) {
        if let Some(rest) = part.strip_prefix("filename=").or_else(|| part.strip_prefix("FILENAME=")) {
            let value = rest.trim().trim_matches('"');
            if !value.is_empty() {
                return Some(percent_decode(value));
            }
        }
    }
    None
}

fn percent_decode(input: &str) -> String {
    let bytes = input.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'%' && i + 2 < bytes.len()
            && let (Some(hi), Some(lo)) = (hex_nibble(bytes[i + 1]), hex_nibble(bytes[i + 2]))
        {
            out.push((hi << 4) | lo);
            i += 3;
            continue;
        }
        out.push(bytes[i]);
        i += 1;
    }
    String::from_utf8_lossy(&out).into_owned()
}

fn hex_nibble(b: u8) -> Option<u8> {
    match b {
        b'0'..=b'9' => Some(b - b'0'),
        b'a'..=b'f' => Some(b - b'a' + 10),
        b'A'..=b'F' => Some(b - b'A' + 10),
        _ => None,
    }
}

pub fn sanitize_filename(raw: &str) -> String {
    let name: String = raw
        .trim()
        .chars()
        .map(|c| match c {
            '<' | '>' | ':' | '"' | '/' | '\\' | '|' | '?' | '*' | '\0'..='\x1f' => '_',
            other => other,
        })
        .collect();
    let trimmed = name.trim_matches(|c| c == '.' || c == ' ');
    if trimmed.is_empty() { "download.bin".to_string() } else { trimmed.to_string() }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_content_range_and_disposition_filenames() {
        assert_eq!(parse_content_range_total("bytes 0-0/104857600"), Some(104_857_600));
        assert_eq!(parse_content_range_total("bytes 0-0/*"), None);
        assert_eq!(
            filename_from_headers_or_url(Some("attachment; filename=\"Crate-Setup-0.1.exe\""), "https://example.com/file"),
            "Crate-Setup-0.1.exe"
        );
        assert_eq!(
            filename_from_headers_or_url(Some("attachment; filename*=UTF-8''release%20notes.zip"), "https://example.com/a"),
            "release notes.zip"
        );
        assert_eq!(
            filename_from_headers_or_url(None, "https://example.com/builds/crate.apk?download=1"),
            "crate.apk"
        );
    }
}
