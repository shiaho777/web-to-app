#![cfg_attr(target_os = "windows", windows_subsystem = "windows")]

mod downloads;
mod access;
mod actions;
mod engine;
mod game;
mod google;
mod integration;
mod gecko;
mod media;
mod native;
mod power;
mod policy;
mod static_pack;
#[cfg(target_os="macos")]
mod mac_network;
mod remote;
mod push;
mod offline;
mod webpush;
mod schedule;
#[cfg(target_os="linux")]
mod distributor;
mod feed;
mod resolver;
mod route;
mod web_transport;
mod client_identity;
mod system_identity;
mod http3;
mod server;
mod storage;

use serde::Deserialize;
use std::borrow::Cow;
use std::error::Error;
use std::fs;
use std::path::{Component, Path, PathBuf};
use tauri::utils::assets::{AssetKey, AssetsIter, CspHash};
use tauri::webview::{DownloadEvent, NewWindowResponse};
use tauri::{Assets, Manager, Runtime, WebviewUrl, WebviewWindowBuilder};

#[derive(Deserialize)]
#[serde(deny_unknown_fields, rename_all = "camelCase")]
struct Project {
    schema: u32,
    gecko: bool,
    #[serde(skip)]
    mac_network: bool,
    fullscreen: bool,
    zoom_enabled: bool,
    private_downloads: bool,
    cache_enabled: bool,
    dom_storage: bool,
    autoplay: bool,
    third_party_cookies: bool,
    proxy: Option<tauri::Url>,
    push: Option<push::Settings>,
    #[serde(skip)]
    delegated_stream: bool,
    google: Option<google::Client>,
    #[serde(default)]
    diagnostics: bool,
    documents: Option<storage::Documents>,
    link_hosts: Option<Vec<String>>,
    #[serde(skip)]
    site_origin: Option<String>,
    routing: Option<route::Settings>,
    cleartext_hosts: Option<Vec<String>>,
    bootstrap: Option<String>,
    page: serde_json::Value,
    identifier: String,
    name: String,
    version: String,
    java_script: bool,
    zoom: u32,
    user_agent: Option<String>,
    entry: Option<String>,
    url: Option<String>,
    block_popups: bool,
    downloads: bool,
    fresh_session: bool,
    persist_cookies: bool,
    resume_last_page: bool,
    floating_back: bool,
    overscroll: bool,
    background: Option<[u8; 3]>,
    refresh_seconds: Option<u32>,
    show_countdown: bool,
    scripts: Vec<UserScript>,
}

#[derive(Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
enum RunAt {
    DocumentStart,
    DocumentEnd,
    DocumentIdle,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields, rename_all = "camelCase")]
struct UserScript {
    run_at: RunAt,
    code: String,
}

fn viewport_width(project: &Project) -> Option<u32> {
    if project.zoom != 10000 {
        return None;
    }
    project.page["viewportWidth"].as_u64()
        .filter(|width| (320..=3840).contains(width))
        .map(|width| width as u32)
}

fn install_page_layout(window: &tauri::WebviewWindow, project: &Project) -> Result<(), tauri::Error> {
    let Some(target) = viewport_width(project) else {
        if project.zoom != 10000 {
            window.set_zoom(f64::from(project.zoom) / 10000.0)?;
        }
        return Ok(());
    };
    let fit = move |width: u32, scale: f64| {
        (f64::from(width) / scale / f64::from(target)).clamp(0.25, 5.0)
    };
    let initial = window.inner_size()?.width;
    if initial > 0 {
        window.set_zoom(fit(initial, window.scale_factor()?))?;
    }
    let app = window.app_handle().clone();
    let previous = std::sync::Mutex::new((initial, window.scale_factor()?));
    window.on_window_event(move |event| {
        if !matches!(event, tauri::WindowEvent::Resized(_) | tauri::WindowEvent::ScaleFactorChanged { .. }) {
            return;
        }
        let Some(window) = app.get_webview_window("main") else { return };
        let (width, scale) = match event {
            tauri::WindowEvent::Resized(size) => match window.scale_factor() {
                Ok(scale) => (size.width, scale),
                Err(error) => {
                    eprintln!("Window scale: {error}");
                    return;
                }
            },
            tauri::WindowEvent::ScaleFactorChanged { scale_factor, new_inner_size, .. } => {
                (new_inner_size.width, *scale_factor)
            }
            _ => return,
        };
        let mut last = previous.lock().unwrap_or_else(|e| e.into_inner());
        if width == 0 || *last == (width, scale) {
            return;
        }
        *last = (width, scale);
        drop(last);
        if let Err(error) = window.set_zoom(fit(width, scale)) {
            eprintln!("Viewport width: {error}");
        }
    });
    Ok(())
}

fn initialization(target: &WebviewUrl, project: &Project) -> Result<Vec<String>, Box<dyn Error>> {
    let mut scripts = Vec::new();
    if !project.java_script {
        return Ok(scripts);
    }
    let scope = match target {
        WebviewUrl::External(url) => format!(
            "location.origin === {}",
            serde_json::to_string(&project.site_origin.clone().unwrap_or_else(||url.origin().ascii_serialization()))?
        ),
        WebviewUrl::App(_) if cfg!(windows) => {
            "location.origin === 'http://tauri.localhost'".into()
        }
        WebviewUrl::App(_) => {
            "location.protocol === 'tauri:' && location.hostname === 'localhost'".into()
        }
        _ => return Err("Unexpected webview origin".into()),
    };
    #[cfg(target_os = "macos")]
    let scope = format!("!window.opener && ({scope})");
    let scoped =
        |body: &str| format!("(() => {{ if (window !== top || !({scope})) return;\n{body}\n}})();");
    if let Some(source) = &project.bootstrap {
        let mut page = project.page.clone();
        if let Some(data) = page.as_object_mut() {
            data.remove("network");
            if viewport_width(project).is_some() {
                data.insert("nativeViewport".into(), serde_json::json!(true));
            }
            if project.gecko {
                if let Some(recovery) = data.get_mut("recovery").and_then(|v| v.as_object_mut()) {
                    recovery.insert("nativeNavigation".into(), serde_json::json!(true));
                }
            }
        }
        scripts.push(scoped(&format!("({source})({page});")));
    }
    if !project.gecko {
        let recovery = &project.page["recovery"];
        if let Some(mirrors) = recovery["urls"].as_array() {
            for pair in mirrors.windows(2) {
                let current = serde_json::to_string(&pair[0])?;
                let next = serde_json::to_string(&pair[1])?;
                let client = recovery["client"] == true;
                let server = recovery["server"] == true;
                scripts.push(format!(r#"(() => {{
                    if (window !== top || location.href !== {current}) return;
                    document.addEventListener("DOMContentLoaded", () => {{
                        const code = performance.getEntriesByType("navigation")[0]?.responseStatus;
                        if (({client} && code >= 400 && code < 500) || ({server} && code >= 500 && code < 600))
                            location.replace({next});
                    }}, {{once:true}});
                }})();"#));
            }
        }
    }
    if project.resume_last_page {
        let WebviewUrl::External(entry) = target else {
            return Err("Reading history requires a website".into());
        };
        let entry = serde_json::to_string(entry.as_str())?;
        scripts.push(scoped(&format!(r#"
const entry = {entry};
const key = 'webtoapp:reading:' + new URL(entry).pathname;
const eligible = url => url.origin === location.origin && !url.username && !url.password &&
  !url.search && !url.hash && !url.pathname.startsWith('//');
const state = sessionStorage.getItem(key);
const first = !state;
sessionStorage.setItem(key, 'active');
let previous;
try {{
  previous = JSON.parse(localStorage.getItem(key));
}} catch (error) {{
  if (!(error instanceof SyntaxError)) throw error;
  localStorage.removeItem(key);
}}
if (previous && typeof previous.path === 'string' && previous.path.startsWith('/')) {{
  const saved = new URL(previous.path, location.origin);
  if (eligible(saved)) {{
    if (first && location.href === entry && saved.href !== entry) {{
      sessionStorage.setItem(key, 'opening:' + saved.pathname);
      location.replace(saved.href);
      return;
    }}
    const opening = (first && location.href === entry) || state === 'opening:' + saved.pathname;
    if (opening && location.href === saved.href && Number.isFinite(previous.y) && previous.y > 0) {{
      window.addEventListener('load', () => window.scrollTo(0, previous.y), {{once:true}});
    }}
  }}
}}
const save = () => {{
  if (eligible(new URL(location.href))) localStorage.setItem(key, JSON.stringify({{path:location.pathname,y:window.scrollY}}));
}};
let pending;
window.addEventListener('scroll', () => {{
  clearTimeout(pending);
  pending = setTimeout(save, 150);
}}, {{passive:true}});
window.addEventListener('load', save, {{once:true}});
window.addEventListener('pagehide', save);"#)));
    }
    if !project.overscroll {
        scripts.push(scoped(
            r#"document.addEventListener('DOMContentLoaded', () => {
  document.documentElement.style.setProperty('overscroll-behavior', 'none', 'important');
}, {once:true});"#,
        ));
    }
    if project.floating_back {
        scripts.push(scoped(
            r#"const entries = [location.href];
let position = 0;
const nav = window.navigation;
const button = document.createElement('button');
button.type = 'button';
button.textContent = '←';
const language = navigator.language.split('-')[0];
button.setAttribute('aria-label', ({zh:'返回',ar:'رجوع',pt:'Voltar',es:'Atrás',fr:'Retour',de:'Zurück',ru:'Назад',ja:'戻る',ko:'뒤로'})[language] || 'Back');
button.style.cssText = 'all:initial;position:fixed;top:16px;left:16px;z-index:2147483647;cursor:pointer;background:rgba(0,0,0,.78);color:white;border-radius:50%;font:22px/40px system-ui;text-align:center;width:40px;height:40px;transition:opacity .25s';
let fade;
const show = () => {
  clearTimeout(fade);
  button.style.opacity = '1';
};
const dim = () => {
  clearTimeout(fade);
  fade = setTimeout(() => {
    if (!button.matches(':hover,:focus-visible')) button.style.opacity = '.35';
  }, 3000);
};
const previousDocument = history.length > 1 && typeof nav?.canGoBack !== 'boolean';
const canReturn = () => nav?.canGoBack || previousDocument || position > 0 || document.documentElement?.hasAttribute('data-wta-back-at-root');
const update = () => {
  if (!canReturn()) {
    button.remove();
    clearTimeout(fade);
  } else if (!button.isConnected && document.documentElement) {
    document.documentElement.append(button);
    show();
    dim();
  }
};
button.addEventListener('click', event => {
  event.stopPropagation();
  if (canReturn() && document.dispatchEvent(new CustomEvent('wta:navigate-back',{cancelable:true}))) history.back();
});
button.addEventListener('pointerenter', show);
button.addEventListener('pointerleave', dim);
button.addEventListener('focus', () => { show(); button.style.outline = '2px solid Highlight'; });
button.addEventListener('blur', () => { dim(); button.style.outline = 'none'; });
for (const method of ['pushState','replaceState']) {
  const original = history[method];
  history[method] = function(...args) {
    const result = Reflect.apply(original, this, args);
    if (method === 'pushState') {
      entries.splice(position + 1);
      if (entries.length >= history.length) entries.shift();
      position = entries.length;
    }
    entries[position] = location.href;
    update();
    return result;
  };
}
const traverse = () => {
  const url = location.href;
  if (position > 0 && entries[position - 1] === url) position--;
  else if (entries[position + 1] === url) position++;
  else if (entries.includes(url)) position = entries.lastIndexOf(url);
  else {
    entries.splice(position + 1);
    entries.push(url);
    position++;
  }
  update();
};
nav?.addEventListener('currententrychange', update);
document.addEventListener('DOMContentLoaded', update, {once:true});
window.addEventListener('pageshow', update);
window.addEventListener('popstate', traverse);
window.addEventListener('hashchange', () => {
  if (entries[position] !== location.href) traverse();
});"#,
        ));
    }
    for script in &project.scripts {
        let function = format!("function() {{\n{}\n}}", script.code);
        let body = match script.run_at {
            RunAt::DocumentStart => format!("({function}).call(window);"),
            RunAt::DocumentEnd => format!("document.addEventListener('DOMContentLoaded', {function}, {{once:true}});"),
            RunAt::DocumentIdle => format!("window.addEventListener('load', () => setTimeout({function}, 200), {{once:true}});"),
        };
        scripts.push(scoped(&body));
    }
    if let Some(seconds) = project.refresh_seconds {
        if !(5..=600).contains(&seconds) {
            return Err("Invalid refresh interval".into());
        }
        let countdown = project.show_countdown;
        scripts.push(scoped(&format!(r#"
window.addEventListener('load', () => {{
  const delay = {seconds} * 1000;
  if (!{countdown}) {{
    setTimeout(() => location.reload(), delay);
    return;
  }}
  const badge = document.createElement('button');
  badge.type = 'button';
  badge.style.cssText = 'all:initial;position:fixed;top:16px;right:16px;z-index:2147483647;cursor:pointer;background:rgba(0,0,0,.78);color:white;border-radius:18px;font:14px/36px system-ui;text-align:center;min-width:76px;padding:0 10px;box-shadow:0 1px 4px #0003';
  let remaining = delay;
  let deadline = performance.now() + remaining;
  let paused = false;
  let timer;
  const tick = () => {{
    clearTimeout(timer);
    if (!paused) remaining = Math.max(0, deadline - performance.now());
    if (!remaining) {{
      location.reload();
      return;
    }}
    const seconds = Math.ceil(remaining / 1000);
    badge.textContent = (paused ? '▶ ' : 'Ⅱ ') + seconds + 's';
    badge.setAttribute('aria-pressed', String(paused));
    if (!paused) timer = setTimeout(tick, remaining - (seconds - 1) * 1000);
  }};
  badge.addEventListener('click', event => {{
    event.stopPropagation();
    if (paused) deadline = performance.now() + remaining;
    else remaining = Math.max(0, deadline - performance.now());
    paused = !paused;
    tick();
  }});
  badge.addEventListener('focus', () => badge.style.outline = '2px solid Highlight');
  badge.addEventListener('blur', () => badge.style.outline = 'none');
  document.documentElement.append(badge);
  tick();
}}, {{once:true}});"#)));
    }
    Ok(scripts)
}

struct Site(PathBuf, Option<access::Key>);

impl Site {
    fn read(&self, name: &str) -> Option<Vec<u8>> {
        let bytes = fs::read(self.file(name)?).ok()?;
        match &self.1 {
            Some(key) => access::open(key, &format!("www/{name}"), &bytes),
            None => Some(bytes),
        }
    }
    fn file(&self, key: &str) -> Option<PathBuf> {
        let path = Path::new(key);
        if key.contains([':', '\\'])
            || !path.components().all(|p| matches!(p, Component::Normal(_)))
        {
            return None;
        }
        let file = self.0.join(path).canonicalize().ok()?;
        (file.starts_with(&self.0) && file.is_file()).then_some(file)
    }
}

impl<R: Runtime> Assets<R> for Site {
    fn get(&self, key: &AssetKey) -> Option<Cow<'_, [u8]>> {
        let path=key.as_ref().trim_start_matches('/');
        if path==client_identity::PATH {return Some(Cow::Owned(Vec::new()));}
        self.read(path).map(Cow::Owned)
    }

    fn iter(&self) -> Box<AssetsIter<'_>> {
        Box::new(std::iter::empty())
    }

    fn csp_hashes(&self, _: &AssetKey) -> Box<dyn Iterator<Item = CspHash<'_>> + '_> {
        Box::new(std::iter::empty())
    }
}

fn valid_download_name(name: &str) -> bool {
    !name.is_empty() && !name.starts_with('.') && !name.contains(['/', '\\', ':'])
        && !name.chars().any(char::is_control)
}

fn save_target(destination: &mut PathBuf, directory: &Path) -> bool {
    let Some(name) = destination.file_name() else {
        return false;
    };
    let name = name.to_string_lossy();
    if !valid_download_name(&name) {
        return false;
    }
    if !directory.is_absolute() || fs::create_dir_all(directory).is_err() {
        return false;
    }
    let (stem, extension) = name
        .rfind('.')
        .map_or((name.as_ref(), ""), |i| name.split_at(i));
    for n in 0..1000 {
        let path = if n == 0 {
            directory.join(name.as_ref())
        } else {
            directory.join(format!("{stem} ({n}){extension}"))
        };
        match path.symlink_metadata() {
            Ok(_) => continue,
            Err(err) if err.kind() == std::io::ErrorKind::NotFound => {
                *destination = path;
                return true;
            }
            Err(_) => return false,
        }
    }
    false
}

fn permits(project: &Project, url: &tauri::Url) -> bool {
    match url.scheme() {
        "http" => {
            let Some(host) = url.host_str() else {
                return false;
            };
            (cfg!(windows) && project.entry.is_some() && host == "tauri.localhost")
                || project.cleartext_hosts.as_ref().is_none_or(|hosts| {
                    hosts
                        .iter()
                        .any(|h| h == host.trim_matches(['[', ']']).trim_end_matches('.'))
                })
        }
        "https" | "blob" | "about" => true,
        "tauri" => project.entry.is_some() && url.host_str() == Some("localhost"),
        _ => false,
    }
}

fn configure_window<'a, M: Manager<tauri::Wry>>(
    builder: WebviewWindowBuilder<'a, tauri::Wry, M>,
    app: tauri::AppHandle,
    project: std::sync::Arc<Project>,
    policy: policy::Policy,
) -> Result<WebviewWindowBuilder<'a, tauri::Wry, M>,Box<dyn Error>> {
    let mut builder = builder.incognito(project.fresh_session || !project.persist_cookies);
    if project.java_script && project.page["desktop"]["inbox"].is_object() {
        builder = builder.disable_drag_drop_handler();
    }
    if project.java_script {
        builder = builder.initialization_script_for_all_frames(policy.script(&project));
    }
    #[cfg(not(target_os="macos"))]
    if project.page["network"]["systemTrust"]==false {
        use sha2::{Digest,Sha256};
        let digest=hex::encode(Sha256::digest(project.page["network"]["anchors"].to_string()));
        if let Ok(dir)=app.path().app_local_data_dir() {
            builder=builder.data_directory(dir.join("webview-ca").join(digest));
        } else {
            builder=builder.incognito(true);
        }
    }
    let nav = project.clone();
    builder = builder
        .zoom_hotkeys_enabled(project.zoom_enabled)
        .on_navigation(move |url| permits(&nav, url));
    if project.entry.is_some() {
        let isolate = project.page["network"]["isolate"] == true;
        builder = builder.on_web_resource_request(move |request, response| {
            media::serve(&request, response, isolate);
        });
    }
    #[cfg(target_os = "linux")]
    if let Some(proxy) = &project.proxy {
        builder = builder.proxy_url(proxy.clone());
    }
    #[cfg(windows)]
    {
        let mut args = String::from("--disable-features=msWebOOUI,msPdfOOUI");
        args.push_str(if project.autoplay {
            " --autoplay-policy=no-user-gesture-required"
        } else {
            " --autoplay-policy=document-user-activation-required"
        });
        if let Some(proxy) = &project.proxy {
            args.push_str(" --proxy-server=");
            args.push_str(proxy.as_str().trim_end_matches('/'));
            let network = &project.page["network"];
            if network["systemTrust"] == false || network["clientIdentity"].is_array() || network["http3"] == true {
                args.push_str(" --proxy-bypass-list=<-loopback> --disable-quic");
            }
        }
        builder = builder.additional_browser_args(&args);
    }
    if let Some(ua) = &project.user_agent {
        builder = builder.user_agent(ua);
    }
    if !project.java_script {
        builder = builder.disable_javascript();
    }
    if let Some([r, g, b]) = project.background {
        builder = builder.background_color(tauri::webview::Color(r, g, b, 255));
    }
    let downloads = project.downloads;
    let child_policy=policy.child();
    let policy = project.clone();
    Ok(builder
        .on_download(move |view, event| match event {
            DownloadEvent::Requested {
                url, destination, ..
            } => {
                if !downloads || (!permits(&policy, &url) && url.scheme() != "data") {
                    return false;
                }
                downloads::target(&view.window(), &policy, destination)
            }
            _ => true,
        })
        .on_new_window(move |url, features| {
            if project.block_popups || !permits(&project, &url) {
                return NewWindowResponse::Deny;
            }
            static NEXT: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(1);
            let number = NEXT.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
            let child = WebviewWindowBuilder::new(
                &app,
                format!("popup-{number}"),
                WebviewUrl::External("about:blank".parse().unwrap()),
            )
            .title(&project.name)
            .window_features(features);
            match configure_window(child, app.clone(), project.clone(),child_policy.clone()).and_then(|b|Ok(b.build()?)) {
                Ok(window) => {
                    if let Err(error)=child_policy.install(&window) {
                        eprintln!("Popup policy: {error}");
                        let _=window.close();
                        return NewWindowResponse::Deny;
                    }
                    NewWindowResponse::Create { window }
                }
                Err(error) => {
                    eprintln!("Cannot open window: {error}");
                    NewWindowResponse::Deny
                }
            }
        }))
}

fn runtime_path() -> Result<PathBuf, Box<dyn Error>> {
    let exe = std::env::current_exe()?;
    let folder = exe.parent().ok_or("Missing executable directory")?;
    #[cfg(target_os = "macos")]
    let folder = folder.parent().ok_or("Missing Contents")?.join("Resources");
    Ok(folder.join("runtime"))
}

#[cfg(target_os = "linux")]
mod network_cache {
    use std::cell::RefCell;
    use std::time::{Duration, Instant};
    use webkit2gtk::{
        URIRequestExt, URIResponseExt, WebContext, WebResourceExt, WebView, WebViewExt,
    };

    thread_local! {
        static PENDING: RefCell<Option<(WebContext, Instant)>> = const { RefCell::new(None) };
    }

    pub fn watch(view: &WebView) {
        if view.is_ephemeral() {
            return;
        }
        view.connect_resource_load_started(|view, resource, request| {
            if request.http_method().as_deref() != Some("GET") {
                return;
            }
            let Some(context) = view.context() else {
                return;
            };
            resource.connect_finished(move |resource| {
                let Some(response) = resource.response() else {
                    return;
                };
                if response.status_code() != 200 {
                    return;
                }
                let Some(headers) = response.http_headers() else {
                    return;
                };
                let policy = headers.list("Cache-Control").unwrap_or_default();
                if policy
                    .split(',')
                    .any(|value| value.trim().eq_ignore_ascii_case("no-store"))
                {
                    return;
                }
                PENDING.with(|pending| {
                    pending.replace(Some((context.clone(), Instant::now())));
                });
            });
        });
    }

    pub fn handle(app: &tauri::AppHandle, event: tauri::RunEvent) {
        if let tauri::RunEvent::ExitRequested {
            code: None, api, ..
        } = event
        {
            if let Some((context, finished)) = PENDING.with(RefCell::take) {
                let remaining = Duration::from_millis(1250).saturating_sub(finished.elapsed());
                if !remaining.is_zero() {
                    api.prevent_exit();
                    let app = app.clone();
                    webkit2gtk::glib::timeout_add_local_once(remaining, move || {
                        drop(context);
                        app.exit(0);
                    });
                }
            }
        }
    }
}

struct MenuKey(Option<String>);

#[tauri::command]
fn page_action(
    window: tauri::WebviewWindow,
    key: tauri::State<'_, MenuKey>,
    token: String,
    action: String,
) -> Result<(), ()> {
    if window.label() != "main" || key.0.as_deref() != Some(token.as_str()) {
        return Err(());
    }
    match action.as_str() {
        "clear" => window.clear_all_browsing_data().map_err(|_| ()),
        "exit" => window.close().map_err(|_| ()),
        _ => Err(()),
    }
}

fn incoming_url(project: &mut Project) {
    let Some(hosts) = project.link_hosts.take() else { return };
    let Some(entry) = project.url.as_deref().and_then(|s|tauri::Url::parse(s).ok()) else { return };
    let Some(arg) = std::env::args_os().nth(1).and_then(|s|s.into_string().ok()) else { return };
    if arg.len()>16384 || arg.chars().any(char::is_control) { return; }
    let Ok(link) = tauri::Url::parse(&arg) else { return };
    let Some(host) = link.host_str() else { return };
    if !matches!(link.scheme(),"https"|"http") || !permits(project,&link) ||
        !link.username().is_empty() || link.password().is_some() { return; }
    let custom = link.scheme()=="https" && link.port().is_none() && hosts.iter().any(|h|h==host);
    if link.origin()!=entry.origin() && !custom { return; }
    project.site_origin = Some(entry.origin().ascii_serialization());
    project.url = Some(link.to_string());
    project.resume_last_page = false;
}

fn main() -> Result<(), Box<dyn Error>> {
    let root = runtime_path()?;
    let mode = std::env::args_os().nth(1);
    let scheduled = mode.as_deref()==Some(std::ffi::OsStr::new("--webtoapp-notifications"));
    let preferences = mode.as_deref()==Some(std::ffi::OsStr::new("--webtoapp-notice-settings"));
    let distribution=cfg!(target_os="linux") && mode.as_deref()==Some(std::ffi::OsStr::new("--webtoapp-unifiedpush"));
    if (scheduled || preferences || distribution) && root.join("access.json").try_exists()? {return Ok(());}
    let Some((config, key)) = access::read(&root)? else {
        return Ok(());
    };
    let mut project: Project = serde_json::from_slice(&config)?;
    drop(config);
    if project.schema != 9
        || project.proxy.as_ref().is_some_and(|url| !route::valid_proxy(url))
        || (!project.java_script && (project.floating_back || !project.overscroll))
        || (project.resume_last_page
            && (!project.java_script || !project.persist_cookies || project.fresh_session))
        || !(2500..=50000).contains(&project.zoom)
        || project.name.trim().is_empty()
        || project.identifier.split('.').count() < 2
        || !project.identifier.split('.').all(|part| {
            !part.is_empty() && part.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'-')
        })
    {
        return Err("Invalid desktop project identity or schema".into());
    }
    #[cfg(target_os="linux")]
    if distribution {return offline::receive(project);}
    if scheduled || preferences {
        return offline::dispatch(project, scheduled);
    }
    let _notification_session = match offline::session(&mut project, key.is_some()) {
        Ok(session)=>session,
        Err(error)=>{eprintln!("Notification session unavailable: {error}");None}
    };
    if mode.as_deref()==Some(std::ffi::OsStr::new("--webtoapp-notification-click")) {
        if let (Some(base),Some(raw))=(project.url.as_deref().and_then(|url|tauri::Url::parse(url).ok()),std::env::args_os().nth(2)) {
            if let Some(link)=raw.to_str().and_then(|s|base.join(s).ok()) {
                if matches!(link.scheme(),"https"|"http") && link.origin()==base.origin() &&
                    link.username().is_empty() && link.password().is_none() && permits(&project,&link) {
                    project.url=Some(link.to_string());
                    project.resume_last_page=false;
                }
            }
        }
    } else {
        incoming_url(&mut project);
    }
    let failure = project.page.as_object_mut().and_then(|page| page.remove("serverError"));
    let power = power::Power::new(project.page["power"]["enabled"] == true && project.page["power"]["cpu"] == true);
    let game = project.page.get("game").is_some();
    let startup = if game {
        game::launch(&root,&mut project,key.as_ref()).map(|()| None)
    } else {
        server::launch(&root,&mut project,key.as_ref())
    };
    let mut service = match startup {
        Ok(_) if game => return Ok(()),
        Ok(service) => service,
        Err(error) => {
            let Some(message) = failure.as_ref().and_then(|value| value.as_str()) else {
                return Err(error);
            };
            eprintln!("Project startup: {error}");
            let message = serde_json::to_string(message)?;
            let script = format!(r#"document.addEventListener("DOMContentLoaded",()=>{{
                document.body.style.cssText="margin:0;display:grid;place-items:center;height:100vh;color-scheme:light dark;font:16px/1.8 system-ui";
                const text=document.createElement("div");
                text.style.cssText="white-space:pre-wrap;max-width:80vw";
                text.textContent={message};
                document.body.append(text);
            }},{{once:true}});"#);
            let mut context = tauri::generate_context!();
            context.config_mut().identifier = project.identifier;
            let name = project.name;
            tauri::Builder::default().setup(move |app| {
                WebviewWindowBuilder::new(app, "startup", WebviewUrl::External("about:blank".parse()?))
                    .title(name).inner_size(540., 240.).initialization_script(&script).build()?;
                Ok(())
            }).run(context)?;
            return Ok(());
        }
    };
    let page=project.page.as_object_mut().ok_or("Missing project options")?;
    let _network_runtime=page.remove("macNetworkRuntime")==Some(serde_json::Value::Bool(true));
    #[cfg(target_os="macos")]
    if !web_transport::public_proxy() && (_network_runtime || project.gecko && page.contains_key("staticPack")) {
        if !page.get("browserPack").is_some_and(serde_json::Value::is_object) {
            return Err("Missing macOS network runtime".into());
        }
        project.mac_network=true;
    }
    let pack=static_pack::Pack::load(&root,key.as_ref(),&mut project)?;
    let transport=web_transport::Transport::new(&project,pack.clone())?;
    #[cfg(target_os="macos")]
    if project.mac_network && transport.is_some() {
        mac_network::prepare()?;
    }
    route::start_browser(&mut project,transport)?;
    if project.mac_network {
        if project.proxy.is_none() {return Err("Missing macOS project proxy".into());}
        project.gecko=true;
    }
    let bridge_pack=if (project.gecko && !project.mac_network) || !web_transport::native_assets() {
        pack.clone()
    } else {
        if let Some(page)=project.page.as_object_mut() {page.remove("staticPack");}
        None
    };
    let desktop_access = actions::DesktopAccess::prepare(&mut project)?;
    let mut menu_key = None;
    if project.page["modules"]
        .as_array()
        .is_some_and(|modules| modules.iter().any(|m| m["id"] == "builtin-page-menu"))
    {
        use ring::rand::SecureRandom;
        let mut bytes = [0u8; 32];
        ring::rand::SystemRandom::new()
            .fill(&mut bytes)
            .map_err(|_| "Missing randomness")?;
        menu_key = Some(hex::encode(bytes));
        project.page["menuKey"] = serde_json::json!(menu_key);
    }
    let mut context = tauri::generate_context!();
    context.package_info_mut().name = project.name.clone();
    context.config_mut().identifier = project.identifier.clone();
    context.config_mut().product_name = Some(project.name.clone());
    if project.page["network"]["clientIdentity"].is_array() {
        context.set_assets(Box::new(client_identity::Blank));
    }
    let target = match (project.entry.clone(), project.url.clone()) {
        (Some(entry), None) => {
            let site = Site(root.join("www").canonicalize()?, key.clone());
            site.file(&entry).ok_or("Invalid website entry")?;
            context.set_assets(Box::new(site));
            WebviewUrl::App(entry.into())
        }
        (None, Some(address)) => {
            let url = tauri::Url::parse(&address)?;
            if !matches!(url.scheme(), "http" | "https")
                || url.host().is_none()
                || !permits(&project, &url)
                || !url.username().is_empty()
                || url.password().is_some()
            {
                return Err("Unsupported website URL".into());
            }
            WebviewUrl::External(url)
        }
        _ => return Err("Expected a single website source".into()),
    };
    let exchange = integration::Exchange::prepare(&mut project,bridge_pack)?;
    push::start(&mut project,exchange.notifications.clone())?;
    if project.gecko {
        if let Some(pack) = project.page.as_object_mut().and_then(|page| page.remove("browserPack")) {
            let pack: engine::Pack = serde_json::from_value(pack)?;
            let data = dirs::data_local_dir().ok_or("Missing data folder")?.join(&project.identifier);
            let browser = pack.install(&root,&data,"GECKO")?;
            return gecko::launch(&browser.binary, &root, &project, key, power, exchange);
        }
        if let Some(exe) = gecko::executable() {
            return gecko::launch(&exe, &root, &project, key, power, exchange);
        }
        let name = project.name;
        tauri::Builder::default().setup(move |app| {
            WebviewWindowBuilder::new(app, "missing", WebviewUrl::External("about:blank".parse()?))
                .title(name).inner_size(520., 200.)
                .initialization_script(r#"document.addEventListener('DOMContentLoaded', () => {
                  document.body.style.cssText = 'font:17px/1.6 system-ui;padding:26px;color-scheme:light dark';
                  document.body.textContent = (navigator.language.startsWith('zh') ?
                    '此应用使用 Gecko。请安装桌面版 Firefox 后重新启动应用。' :
                    'This app uses Gecko. Install Firefox for desktop and reopen the app.') + '  https://www.mozilla.org/firefox/';
                });"#).build()?;
            Ok(())
        }).run(context)?;
        return Ok(());
    }
    project.page.as_object_mut().unwrap().remove("browserPack");
    let policy=policy::Policy::new(&project,pack)?;
    let builder=tauri::Builder::default();
    let scripts = initialization(&target, &project)?;
    let icon = tauri::image::Image::from_path(root.join("icon.png"))?;
    let builder = builder
        .manage(MenuKey(menu_key))
        .manage(desktop_access)
        .manage(exchange.clone())
        .manage(std::sync::Mutex::new(power))
        .invoke_handler(tauri::generate_handler![page_action, actions::desktop_action, integration::desktop_exchange,client_identity::choose_client_identity,client_identity::list_client_identities,client_identity::choose_system_identity])
        .setup(move |app| {
            client_identity::register(app,&project.page["network"]["clientIdentity"])?;
            let menu = app.state::<MenuKey>().0.is_some();
            let desktop = app.state::<actions::DesktopAccess>().enabled();
            if menu || desktop {
                let mut capability = tauri::ipc::CapabilityBuilder::new("desktop-page-menu").window("main");
                if menu {
                    capability = capability.permission("allow-page-action");
                }
                if desktop {
                    capability = capability.permission("allow-desktop-action");
                }
                let capability = if let WebviewUrl::External(url) = &target {
                    capability
                        .local(false)
                        .remote(format!("{}/*", url.origin().ascii_serialization()))
                } else {
                    capability
                };
                app.add_capability(capability)?;
            }
            let name = project.name.clone();
            if project
                .user_agent
                .as_ref()
                .is_some_and(|ua| ua.chars().any(char::is_control))
            {
                return Err("Invalid user agent".into());
            }
            let project = std::sync::Arc::new(project);
            downloads::menu(app, project.clone())?;
            let first=match &target {
                WebviewUrl::External(address)=>Some(address.clone()),
                #[cfg(target_os = "linux")]
                WebviewUrl::App(entry) => {
                    let mut address = tauri::Url::parse("tauri://localhost/")?;
                    address.set_path(entry.to_str().ok_or("Invalid website entry")?);
                    Some(address)
                }
                _=>None
            };
            let start=if first.is_some() {WebviewUrl::External("about:blank".parse()?)} else {target};
            let mut builder = configure_window(
                WebviewWindowBuilder::new(app, "main", start),
                app.handle().clone(),
                project.clone(),
                policy.clone(),
            )?;
            #[cfg(target_os = "macos")]
            if !project.autoplay {
                extern "C" {
                    fn wta_gesture_configuration(ephemeral: bool) -> *mut objc2_web_kit::WKWebViewConfiguration;
                }
                let config = unsafe {
                    objc2::rc::Retained::from_raw(wta_gesture_configuration(
                        project.fresh_session || !project.persist_cookies
                    ))
                }.ok_or("Cannot configure media playback")?;
                builder = builder.with_webview_configuration(config);
            }
            let recovery = &project.page["recovery"];
            let timeout = recovery["timeout"].as_u64().unwrap_or(0).min(300);
            if timeout > 0 && project.url.is_some() {
                let mut chain = Vec::new();
                for raw in project.url.iter().map(String::as_str).chain(
                    recovery["urls"].as_array().into_iter().flatten().filter_map(|v| v.as_str())
                ) {
                    let url = tauri::Url::parse(raw)?;
                    if !matches!(url.scheme(),"https" | "http") || !permits(&project,&url)
                        || !url.username().is_empty() || url.password().is_some() {
                        return Err("Invalid failover URL".into());
                    }
                    chain.push(url);
                }
                let generation = std::sync::Arc::new(std::sync::atomic::AtomicU64::new(0));
                builder = builder.on_page_load(move |window, payload| {
                    use std::sync::atomic::Ordering;
                    let serial = generation.fetch_add(1,Ordering::SeqCst) + 1;
                    if !matches!(payload.event(), tauri::webview::PageLoadEvent::Started) {
                        return;
                    }
                    let Some(pair) = chain.windows(2).find(|pair| &pair[0] == payload.url()) else {
                        return;
                    };
                    let window = window.clone();
                    let next = pair[1].clone();
                    let generation = generation.clone();
                    std::thread::spawn(move || {
                        std::thread::sleep(std::time::Duration::from_secs(timeout));
                        if generation.load(Ordering::SeqCst) == serial {
                            if let Err(error) = window.navigate(next) {
                                eprintln!("Failover: {error}");
                            }
                        }
                    });
                });
            }
            for script in scripts {
                builder = builder.initialization_script(script);
            }
            let window = builder
                .title(name.clone())
                .inner_size(1060.0, 720.0)
                .fullscreen(project.fullscreen)
                .icon(icon)?
                .on_document_title_changed(move |window, title| {
                    if !title.is_empty() {
                        if let Err(error) = window.set_title(&format!("{name} — {title}")) {
                            eprintln!("Window title: {error}");
                        }
                    }
                })
                .build()?;
            policy.install(&window)?;
            let notices = app.state::<std::sync::Arc<integration::Exchange>>().notifications.clone();
            if notices.enabled { let _ = notices.window.set(window.clone()); }
            #[cfg(any(target_os = "macos", target_os = "linux"))]
            {
                #[cfg(target_os = "linux")]
                let storage = project.dom_storage;
                let allowed = !project.block_popups && project.java_script;
                #[cfg(target_os = "linux")]
                let persistent =
                    project.persist_cookies && !project.fresh_session && project.url.is_some();
                window.with_webview(move |platform| {
                    #[cfg(target_os = "macos")]
                    unsafe {
                        let view = &*platform.inner().cast::<objc2_web_kit::WKWebView>();
                        view.configuration()
                            .preferences()
                            .setJavaScriptCanOpenWindowsAutomatically(allowed);
                    }
                    #[cfg(target_os = "linux")]
                    {
                        use webkit2gtk::{SettingsExt, WebViewExt};
                        if persistent {
                            network_cache::watch(&platform.inner());
                        }
                        if let Some(settings) = platform.inner().settings() {
                            settings.set_javascript_can_open_windows_automatically(allowed);
                            settings.set_enable_html5_local_storage(storage);
                        }
                    }
                })?;
            }
            if let Some(address)=first {window.navigate(address)?;}
            install_page_layout(&window, &project)?;
            Ok(())
        });
    builder.build(context)?.run(move |_app,event| {
        #[cfg(target_os="macos")]
        if let tauri::RunEvent::Opened { urls } = &event {
            for url in urls {
                if let Ok(path) = url.to_file_path() { exchange.insert(path); }
            }
        }
        if matches!(&event,tauri::RunEvent::Exit) {
            _app.state::<std::sync::Mutex<power::Power>>().lock().unwrap_or_else(|e|e.into_inner()).set(false);
            drop(service.take());
        }
        #[cfg(target_os = "linux")]
        network_cache::handle(_app,event);
    });
    Ok(())
}
