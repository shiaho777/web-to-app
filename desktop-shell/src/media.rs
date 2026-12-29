use std::ops::Range;
use tauri::http::{HeaderValue, Request, Response, StatusCode};

pub fn selection(header: &str, length: usize) -> Option<Range<usize>> {
    let (start, end) = header.trim().strip_prefix("bytes=")?.split_once('-')?;
    if length == 0 {
        return None;
    }
    if start.is_empty() {
        let count = end.parse::<usize>().ok()?;
        return (count > 0).then_some(length.saturating_sub(count)..length);
    }
    let start = start.parse::<usize>().ok()?;
    let limit = if end.is_empty() {
        length
    } else {
        end.parse::<usize>().ok()?.saturating_add(1).min(length)
    };
    (start < limit).then_some(start..limit)
}

pub fn serve(
    request: &Request<Vec<u8>>,
    response: &mut Response<std::borrow::Cow<'static, [u8]>>,
    isolate: bool,
) {
    let uri = request.uri();
    if !matches!(uri.host(), Some("tauri.localhost" | "localhost")) {
        return;
    }
    if isolate {
        let headers = response.headers_mut();
        headers.insert("cross-origin-opener-policy", HeaderValue::from_static("same-origin"));
        headers.insert("cross-origin-embedder-policy", HeaderValue::from_static("require-corp"));
    }
    if response.status() != StatusCode::OK || !uri.path().starts_with("/_wta/media/") {
        return;
    }
    response.headers_mut().insert("accept-ranges", HeaderValue::from_static("bytes"));
    if let Some(mime) = mime_guess::from_path(uri.path()).first() {
        if let Ok(value) = HeaderValue::from_str(mime.as_ref()) {
            response.headers_mut().insert("content-type", value);
        }
    }
    let Some(header) = request.headers().get("range").and_then(|h| h.to_str().ok()) else {
        return;
    };
    let length = response.body().len();
    let description = if let Some(part) = selection(header, length) {
        *response.status_mut() = StatusCode::PARTIAL_CONTENT;
        let description = format!("bytes {}-{}/{length}", part.start, part.end - 1);
        let bytes = response.body_mut().to_mut();
        bytes.truncate(part.end);
        bytes.drain(..part.start);
        description
    } else {
        *response.status_mut() = StatusCode::RANGE_NOT_SATISFIABLE;
        *response.body_mut() = std::borrow::Cow::Borrowed(&[]);
        format!("bytes */{length}")
    };
    let count = response.body().len();
    let headers = response.headers_mut();
    headers.insert("content-length", HeaderValue::from(count as u64));
    headers.insert("content-range", HeaderValue::from_str(&description).unwrap());
}
