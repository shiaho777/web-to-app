use super::{access, Project};
use base64::{engine::general_purpose::STANDARD, Engine};
use serde_json::{json, Value};
use sha2::{Digest, Sha256};
use std::{
    collections::HashMap,
    error::Error,
    fs,
    path::{Path, PathBuf},
    sync::{Arc, Mutex},
    time::{SystemTime, UNIX_EPOCH},
};

pub struct Pack {
    folder: PathBuf,
    resources: HashMap<String, (String, String)>,
    sizes: HashMap<String, usize>,
    policies: HashMap<String, hyper::HeaderMap>,
    expires: u64,
    key: Option<access::Key>,
    slot: Mutex<Option<(String, Arc<Vec<u8>>)>>,
}

fn now() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(u64::MAX)
}

impl Pack {
    pub fn load(
        root: &Path,
        key: Option<&access::Key>,
        project: &mut Project,
    ) -> Result<Option<Arc<Self>>, Box<dyn Error>> {
        let meta = &project.page["staticPack"];
        if meta.is_null() {
            return Ok(None);
        }
        let expires = meta["expires"].as_u64().ok_or("Missing asset expiry")?;
        if expires != 0 && expires <= now() {
            project.page.as_object_mut().unwrap().remove("staticPack");
            return Ok(None);
        }
        let entries = meta["entries"].as_array().ok_or("Missing asset index")?;
        if entries.len() > 300 {
            return Err("Too many assets".into());
        }
        let mut sizes = HashMap::new();
        let mut resources = HashMap::new();
        let mut policies = HashMap::new();
        for item in entries {
            let digest = item["hash"].as_str().ok_or("Missing digest")?;
            let size = item["size"].as_u64().ok_or("Missing asset length")?;
            if digest.len() != 64
                || !digest.bytes().all(|b| b.is_ascii_hexdigit())
                || !(1..=10485760).contains(&size)
            {
                return Err("Invalid static asset".into());
            }
            sizes.insert(digest.to_owned(), size as usize);
            if let (Some(url), Some(mime)) = (item["url"].as_str(), item["type"].as_str()) {
                if mime
                    .bytes()
                    .all(|b| b.is_ascii_alphanumeric() || b"/.+-".contains(&b))
                {
                    if resources
                        .insert(url.into(), (digest.into(), mime.into()))
                        .is_some()
                    {
                        return Err("Duplicate asset address".into());
                    }
                    if let Some(values) = item.get("policies") {
                        let values = values
                            .as_array()
                            .filter(|v| v.len() <= 64)
                            .ok_or("Invalid resource policies")?;
                        let mut headers = hyper::HeaderMap::new();
                        let mut size = 0;
                        for pair in values {
                            let name = pair[0].as_str().ok_or("Invalid resource header")?;
                            let value = pair[1].as_str().ok_or("Invalid resource policy")?;
                            size += name.len() + value.len();
                            if size > 32768
                                || !matches!(
                                    name,
                                    "content-security-policy"
                                        | "content-security-policy-report-only"
                                        | "cross-origin-resource-policy"
                                        | "cross-origin-embedder-policy"
                                        | "cross-origin-opener-policy"
                                        | "referrer-policy"
                                        | "permissions-policy"
                                )
                            {
                                return Err("Unsupported resource header".into());
                            }
                            headers.append(
                                hyper::header::HeaderName::from_bytes(name.as_bytes())?,
                                hyper::header::HeaderValue::from_str(value)?,
                            );
                        }
                        policies.insert(url.to_owned(), headers);
                    }
                }
            }
        }
        let folder = root.join("static");
        if folder.is_symlink() || !folder.is_dir() {
            return Err("Invalid static path".into());
        }
        Ok(Some(Arc::new(Self {
            folder,
            sizes,
            expires,
            key: key.cloned(),
            slot: Mutex::new(None),
            resources,
            policies,
        })))
    }

    pub fn urls(&self) -> impl Iterator<Item = &String> {
        self.resources.keys()
    }

    pub fn policies(&self, url: &str) -> Option<&hyper::HeaderMap> {
        self.policies.get(url)
    }

    pub fn resource(&self, url: &str) -> Option<(String, Arc<Vec<u8>>)> {
        let (id, mime) = self.resources.get(url)?;
        Some((mime.clone(), self.bytes(id).ok()?))
    }

    pub fn bytes(&self, id: &str) -> Result<Arc<Vec<u8>>, ()> {
        if self.expires != 0 && self.expires <= now() {
            return Err(());
        }
        let size = *self.sizes.get(id).ok_or(())?;
        let mut slot = self.slot.lock().map_err(|_| ())?;
        if let Some((cached, bytes)) = &*slot {
            if cached == id {
                return Ok(bytes.clone());
            }
        }
        let file = self.folder.join(id);
        let metadata = fs::symlink_metadata(&file).map_err(|_| ())?;
        if !metadata.is_file()
            || metadata.len() != size as u64 + if self.key.is_some() { 28 } else { 0 }
        {
            return Err(());
        }
        let contents = fs::read(file).map_err(|_| ())?;
        let bytes = Arc::new(match &self.key {
            Some(key) => access::open(key, &format!("static/{id}"), &contents).ok_or(())?,
            None => contents,
        });
        if bytes.len() != size || hex::encode(Sha256::digest(bytes.as_slice())) != id {
            return Err(());
        }
        *slot = Some((id.to_owned(), bytes.clone()));
        Ok(bytes)
    }

    pub fn read(&self, data: &Value) -> Result<Value, ()> {
        let bytes = self.bytes(data["id"].as_str().ok_or(())?)?;
        let offset = data["offset"].as_u64().ok_or(())? as usize;
        if offset >= bytes.len() {
            return Err(());
        }
        Ok(json!(
            STANDARD.encode(&bytes[offset..bytes.len().min(offset + 262144)])
        ))
    }
}

#[cfg(windows)]
impl Pack {
    pub fn register(
        self: &Arc<Self>,
        web: &webview2_com::Microsoft::Web::WebView2::Win32::ICoreWebView2,
        env: webview2_com::Microsoft::Web::WebView2::Win32::ICoreWebView2Environment,
        origin: &str,
    ) -> windows::core::Result<()> {
        use webview2_com::{
            take_pwstr, Microsoft::Web::WebView2::Win32::*, WebResourceRequestedEventHandler,
        };
        use windows::{
            core::{BOOL, HSTRING, PWSTR},
            Win32::UI::Shell::SHCreateMemStream,
        };
        let cache = self.clone();
        let origin = origin.to_string();
        unsafe {
            for kind in [
                COREWEBVIEW2_WEB_RESOURCE_CONTEXT_SCRIPT,
                COREWEBVIEW2_WEB_RESOURCE_CONTEXT_STYLESHEET,
                COREWEBVIEW2_WEB_RESOURCE_CONTEXT_FONT,
                COREWEBVIEW2_WEB_RESOURCE_CONTEXT_IMAGE,
            ] {
                web.AddWebResourceRequestedFilter(&HSTRING::from("*"), kind)?;
            }
            let mut token = 0;
            web.add_WebResourceRequested(&WebResourceRequestedEventHandler::create(Box::new(move |sender,event|{
                let (Some(sender),Some(event))=(sender,event) else {return Ok(())};
                let request=event.Request()?;
                let mut value=PWSTR::null();
                request.Uri(&mut value)?;
                let address=take_pwstr(value);
                let Some((id,mime))=cache.resources.get(&address) else {return Ok(())};
                sender.Source(&mut value)?;
                if !url::Url::parse(&take_pwstr(value)).is_ok_and(|url|url.origin().ascii_serialization()==origin) {return Ok(());}
                request.Method(&mut value)?;
                if take_pwstr(value)!="GET" {return Ok(());}
                let headers=request.Headers()?;
                for key in ["Authorization","Range","If-None-Match","If-Modified-Since","Cache-Control"] {
                    let mut present=BOOL::default();
                    headers.Contains(&HSTRING::from(key),&mut present)?;
                    if present.as_bool() {return Ok(());}
                }
                let Ok(data)=cache.bytes(id) else {return Ok(())};
                let Some(stream)=SHCreateMemStream(Some(data.as_slice())) else {return Ok(())};
                let mut headers=format!("Content-Type: {mime}\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\n");
                if url::Url::parse(&address).is_ok_and(|url|url.origin().ascii_serialization()!=origin) {
                    headers.push_str("Access-Control-Allow-Origin: *\r\n");
                }
                let response=env.CreateWebResourceResponse(&stream,200,&HSTRING::from("OK"),&HSTRING::from(headers))?;
                event.SetResponse(&response)
            })),&mut token)
        }
    }
}
