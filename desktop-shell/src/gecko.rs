use super::{initialization, Project, Site};
use serde_json::{json, Value};
use std::error::Error;
use std::fs;
use std::io::{Cursor, Read, Seek, SeekFrom};
use std::path::{Path, PathBuf};
use std::process::Command;
use tauri::{Url, WebviewUrl};
use tiny_http::{Header, Method, Response, Server};

pub fn executable() -> Option<PathBuf> {
    let mut paths = Vec::new();
    if let Some(path) = std::env::var_os("WTA_FIREFOX_BIN") {
        paths.push(PathBuf::from(path));
    }
    #[cfg(target_os = "macos")]
    {
        let binary = "Applications/Firefox.app/Contents/MacOS/firefox";
        paths.push(Path::new("/").join(binary));
        if let Some(home) = dirs::home_dir() {
            paths.push(home.join(binary));
        }
    }
    #[cfg(target_os = "windows")]
    for key in ["ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA"] {
        if let Some(root) = std::env::var_os(key) {
            paths.push(PathBuf::from(root).join("Mozilla Firefox/firefox.exe"));
        }
    }
    #[cfg(target_os = "linux")]
    for path in [
        "/usr/bin/firefox",
        "/usr/bin/firefox-esr",
        "/opt/firefox/firefox",
    ] {
        paths.push(PathBuf::from(path));
    }
    paths.into_iter().find(|p| p.is_absolute() && p.is_file())
}

trait ReadSeek: Read + Seek + Send {}
impl<T: Read + Seek + Send> ReadSeek for T {}

fn local_site(
    root: &Path,
    entry: &str,
    key: Option<super::access::Key>,
    isolate: bool,
) -> Result<Url, Box<dyn Error>> {
    let site = Site(root.join("www").canonicalize()?, key);
    site.file(entry).ok_or("Missing web entry")?;
    let server = Server::http("127.0.0.1:0").map_err(std::io::Error::other)?;
    let host = server.server_addr().to_string();
    let mut url = Url::parse(&format!("http://{host}/"))?;
    url.set_path(entry);
    let origin = url.origin().ascii_serialization();
    std::thread::spawn(move || {
        for request in server.incoming_requests() {
            let allowed = matches!(request.method(), Method::Get | Method::Head)
                && request
                    .headers()
                    .iter()
                    .any(|h| h.field.equiv("Host") && h.value.as_str() == host)
                && request.headers().iter().all(|h| {
                    (!h.field.equiv("Origin") || h.value.as_str() == origin)
                        && (!h.field.equiv("Sec-Fetch-Site")
                            || matches!(h.value.as_str(), "same-origin" | "none"))
                });
            let path = request.url().split('?').next().unwrap_or_default();
            let name = percent_encoding::percent_decode_str(path.trim_start_matches('/'))
                .decode_utf8()
                .ok();
            let Some(name) = name.filter(|_| allowed) else {
                let _ = request.respond(Response::empty(403));
                continue;
            };
            let mut file: Box<dyn ReadSeek> = if site.1.is_some() {
                let Some(bytes) = site.read(&name) else {
                    let _ = request.respond(Response::empty(404));
                    continue;
                };
                Box::new(Cursor::new(bytes))
            } else {
                let Some(file) = site.file(&name).and_then(|path| fs::File::open(path).ok()) else {
                    let _ = request.respond(Response::empty(404));
                    continue;
                };
                Box::new(file)
            };
            let Ok(length) = file.seek(SeekFrom::End(0)) else {
                let _ = request.respond(Response::empty(500));
                continue;
            };
            let length = length as usize;
            let mime = mime_guess::from_path(name.as_ref()).first_or_octet_stream();
            let mut headers = vec![
                Header::from_bytes("Content-Type", mime.as_ref()).unwrap(),
                Header::from_bytes("Accept-Ranges", "bytes").unwrap(),
                Header::from_bytes("Cross-Origin-Resource-Policy", "same-origin").unwrap(),
                Header::from_bytes("X-Content-Type-Options", "nosniff").unwrap(),
            ];
            if site.1.is_some() {
                headers.push(Header::from_bytes("Cache-Control", "no-store").unwrap());
            }
            if isolate {
                headers.push(Header::from_bytes("Cross-Origin-Opener-Policy", "same-origin").unwrap());
                headers.push(Header::from_bytes("Cross-Origin-Embedder-Policy", "require-corp").unwrap());
            }
            let range = request.headers().iter().find(|h| h.field.equiv("Range"));
            let (status, selection) = if let Some(header) = range {
                let Some(part) = super::media::selection(header.value.as_str(), length) else {
                    let _ = request.respond(Response::empty(416).with_header(
                        Header::from_bytes("Content-Range", format!("bytes */{length}")).unwrap()));
                    continue;
                };
                headers.push(Header::from_bytes("Content-Range",
                    format!("bytes {}-{}/{length}", part.start, part.end - 1)).unwrap());
                (206, part)
            } else {
                (200, 0..length)
            };
            if file.seek(SeekFrom::Start(selection.start as u64)).is_err() {
                let _ = request.respond(Response::empty(500));
                continue;
            }
            let count = selection.len();
            let response = Response::new(tiny_http::StatusCode(status), headers, file.take(count as u64), Some(count), None);
            let _ = request.respond(response);
        }
    });
    Ok(url)
}

pub fn launch(
    exe: &Path,
    root: &Path,
    project: &Project,
    key: Option<super::access::Key>,
    mut power: super::power::Power,
    exchange: std::sync::Arc<super::integration::Exchange>,
) -> Result<(), Box<dyn Error>> {
    let data = dirs::data_local_dir()
        .ok_or("Missing data folder")?
        .join(&project.identifier);
    let routed=project.mac_network;
    let ephemeral = project.fresh_session || !project.persist_cookies;
    let temp = ephemeral
        .then(|| tempfile::Builder::new().prefix("wta-").tempdir())
        .transpose()?;
    let profile = temp
        .as_ref()
        .map(|t| t.path().to_owned())
        .unwrap_or_else(|| {
            if routed {
                let network=&project.page["network"];
                let scope=json!([network["systemTrust"],network["anchors"],network["clientIdentity"].is_array()]);
                use sha2::{Digest,Sha256};
                data.join("mac-network").join(hex::encode(Sha256::digest(scope.to_string().as_bytes())))
            } else {data.join("gecko")}
        });
    fs::create_dir_all(&profile)?;
    #[cfg(target_os="macos")]
    let _trust=if routed {Some(super::mac_network::Trust::open(exe,&profile)?)}else{None};
    let target = match (&project.entry, &project.url) {
        (Some(entry), None) => local_site(root, entry, key, project.page["network"]["isolate"] == true)?,
        (None, Some(address)) => Url::parse(address)?,
        _ => return Err("Invalid Gecko entry".into()),
    };
    let scripts = initialization(&WebviewUrl::External(target.clone()), project)?;
    let launch_dir = tempfile::Builder::new().prefix("wta-launch-").tempdir()?;
    let background = project.page["desktop"]["bridge"]["notificationPersistent"] == true && project.page["power"].is_object();
    let flag = launch_dir.path().join("power");
    let options = json!({
        "powerFile":background.then_some(&flag),
        "exchange":exchange.gecko()?,
        "trusted":project.site_origin.clone().unwrap_or_else(||target.origin().ascii_serialization()),
        "orientation":project.page["desktop"]["bridge"]["orientation"] == true,
        "url": target.as_str(), "name": project.name, "scripts": scripts,
        "zoom": project.zoom, "viewportWidth": super::viewport_width(project), "fullscreen": project.fullscreen,
        "zoomEnabled": project.zoom_enabled, "blockPopups": project.block_popups,
        "downloads": project.downloads, "cleartextHosts": project.cleartext_hosts,
        "privateDownloads":project.private_downloads,
        "downloadLocation":super::downloads::mode(project),
        "downloadPreference":super::downloads::preference(project),
        "downloadLabels":project.page["network"]["downloadLabels"],
        "menuKey": project.page["menuKey"],
        "desktopKey": project.page["desktopKey"],
        "recovery": project.page["recovery"],
        "back": project.page["desktop"]["back"],
        "local": project.entry.is_some(), "background": project.background
    });
    let shared = super::downloads::mode(project) == "LEGACY" && super::storage::shared_downloads(project);
    let download_dir = if shared { super::storage::downloads(project)? } else { data.join("Downloads") };
    let mut prefs = json!({
        "toolkit.defaultChromeURI": "chrome://webtoapp/content/main.xhtml",
        "browser.chromeURL": "chrome://webtoapp/content/main.xhtml",
        "browser.cache.disk.enable": project.cache_enabled && !ephemeral,
        "browser.cache.memory.enable": project.cache_enabled,
        "browser.cache.check_doc_frequency": if project.cache_enabled {3} else {1},
        "dom.disable_open_during_load": project.block_popups,
        "dom.storage.enabled": project.dom_storage,
        "javascript.enabled": project.java_script,
        "browser.download.useDownloadDir": !matches!(super::downloads::mode(project), "ASK" | "CUSTOM"),
        "browser.download.folderList": if project.private_downloads || shared {2} else {1},
        "browser.download.dir": download_dir,
        "browser.shell.checkDefaultBrowser": false,
        "media.autoplay.default": if project.autoplay {0} else {5},
        "network.proxy.type": 5,
        "network.proxy.no_proxies_on": "localhost, 127.0.0.1, ::1",
        "browser.sessionstore.resume_from_crash": false,
        "browser.formfill.enable": !ephemeral && project.page["network"]["autofill"] == true,
        "signon.rememberSignons": !ephemeral && project.page["network"]["logins"] == true,
        "signon.autofillForms": !ephemeral && project.page["network"]["logins"] == true,
        "browser.cache.offline.enable": project.cache_enabled && !ephemeral,
        "network.dns.disablePrefetch": project.proxy.is_some(),
        "network.prefetch-next": project.proxy.is_none(),
        "network.http.speculative-parallel-limit": if project.proxy.is_some() {0} else {6},
        "network.cookie.cookieBehavior": if project.third_party_cookies {0} else {1},
        "dom.security.https_only_mode": false,
        "general.useragent.override": project.user_agent
    });
    let network = &project.page["network"];
    if let Some(raw) = network["doh"].as_str() {
        let address = Url::parse(raw)?;
        if address.scheme() != "https" || address.host().is_none() ||
            !address.username().is_empty() || address.password().is_some() || address.fragment().is_some() {
            return Err("Invalid DNS endpoint".into());
        }
        prefs["network.trr.mode"] = json!(if network["strict"] == true { 3 } else { 2 });
        prefs["network.trr.uri"] = json!(address.as_str());
        prefs["network.trr.custom_uri"] = json!(address.as_str());
        prefs["network.trr.confirmationNS"] = json!("skip");
        prefs["network.dns.echconfig.enabled"] = json!(network["ech"] == true);
        prefs["network.dns.http3_echconfig.enabled"] = json!(network["ech"] == true);
    } else {
        prefs["network.trr.mode"] = json!(5);
        prefs["network.trr.uri"] = json!("");
        prefs["network.trr.custom_uri"] = json!("");
    }
    prefs["dom.indexedDB.enabled"] = json!(network["database"] != false);
    prefs["geo.enabled"] = json!(network["geo"] != false);
    prefs["dom.webnotifications.enabled"] = json!(network["notifications"] != false);
    prefs["network.http.http3.enable"] = json!(project.proxy.is_none() || network["http3"] == true);
    prefs["dom.ipc.processPrelaunch.enabled"] = json!(network["optimize"] == true);
    if let Some(proxy) = &project.proxy {
        let host = proxy.host_str().ok_or("Missing proxy host")?;
        let port = proxy.port_or_known_default().ok_or("Missing proxy port")?;
        prefs["network.proxy.type"] = json!(1);
        let protocols: &[&str] = if proxy.scheme() == "socks5" {
            &["socks"]
        } else {
            &["http", "ssl"]
        };
        for protocol in protocols {
            prefs[format!("network.proxy.{protocol}")] = json!(host);
            prefs[format!("network.proxy.{protocol}_port")] = json!(port);
        }
    }
    if routed {
        let proxy=project.proxy.as_ref().ok_or("Missing project proxy")?;
        if proxy.scheme()!="http" || proxy.host_str()!=Some("127.0.0.1") || proxy.port().is_none() {
            return Err("Invalid project proxy".into());
        }
        prefs["network.proxy.failover_direct"]=json!(false);
        prefs["network.proxy.share_proxy_settings"]=json!(false);
        prefs["network.http.http3.enable"]=json!(false);
        prefs["network.http.altsvc.enabled"]=json!(false);
        prefs["network.trr.mode"]=json!(5);
        prefs["network.dns.disablePrefetchFromHTTPS"]=json!(true);
        prefs["network.predictor.enabled"]=json!(false);
        prefs["network.predictor.enable-prefetch"]=json!(false);
        prefs["network.http.http2.websockets"]=json!(false);
        prefs["media.peerconnection.ice.proxy_only_if_behind_proxy"]=json!(true);
        prefs["security.default_personal_cert"]=json!("Ask Every Time");
    }
    let mut source = String::new();
    for (key, value) in prefs.as_object().unwrap() {
        if *value != Value::Null {
            source.push_str(&format!("user_pref(\"{key}\", {value});\n"));
        }
    }
    fs::write(profile.join("user.js"), source)?;
    let config = launch_dir.path().join("webtoapp.json");
    fs::write(&config, serde_json::to_vec(&options)?)?;
    let mut command = Command::new(exe);
    command
        .env("WEBTOAPP_LAUNCH", &config)
        .arg("-app")
        .arg(root.join("gecko/application.ini"))
        .arg("-no-remote")
        .arg("-profile")
        .arg(&profile);
    #[cfg(target_os = "windows")]
    command.arg("-wait-for-browser");
    let dialog=routed && network["clientIdentity"].is_array();
    #[cfg(target_os="macos")]
    let mut events = if exchange.enabled() || dialog {
        use super::client_identity;
        let mut ctx = tauri::generate_context!();
        ctx.config_mut().identifier = project.identifier.clone();
        ctx.config_mut().product_name = Some(project.name.clone());
        ctx.set_assets(Box::new(client_identity::Blank));
        let labels=network["clientIdentity"].clone();
        let app=tauri::Builder::default()
            .invoke_handler(tauri::generate_handler![client_identity::choose_client_identity,client_identity::list_client_identities,client_identity::choose_system_identity])
            .setup(move |app| {
                if dialog { client_identity::register(app,&labels)?; }
                Ok(())
            }).build(ctx)?;
        Some(app)
    } else { None };
    let mut child = super::storage::spawn(&mut command,project,"gecko",&data)?;
    let monitor = background || cfg!(target_os="macos") && (exchange.enabled() || dialog);
    let status = if monitor {
        let mut previous = None;
        loop {
            if let Some(code) = child.try_wait()? { break Ok(code); }
            #[cfg(target_os="macos")]
            if let Some(app) = events.as_mut() {
                let receiver = exchange.clone();
                app.run_iteration(move |_,event| {
                    if let tauri::RunEvent::Opened { urls } = event {
                        for url in urls {
                            if let Ok(path) = url.to_file_path() { receiver.insert(path); }
                        }
                    }
                });
            }
            if !background {
                std::thread::sleep(std::time::Duration::from_millis(120));
                continue;
            }
            match fs::read(&flag) {
                Ok(bytes) if bytes == b"1" || bytes == b"0" => {
                    let current = bytes == b"1";
                    if previous != Some(current) {
                        power.set(current);
                        previous = Some(current);
                    }
                }
                Err(e) if e.kind() == std::io::ErrorKind::NotFound => (),
                _ => (),
            }
            std::thread::sleep(std::time::Duration::from_millis(300));
        }
    } else { child.wait() };
    launch_dir.close()?;
    if !status?.success() {
        return Err("Firefox failed to run the project".into());
    }
    Ok(())
}
