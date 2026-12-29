use super::Project;
use ring::rand::{SecureRandom, SystemRandom};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};
use tauri::Url;

#[derive(Clone, Copy)]
enum BackMode {
    Exit,
    ExitAtRoot,
    ConfirmAtRoot,
}

#[derive(Clone)]
struct BackNavigation {
    mode: BackMode,
    prompted: Arc<Mutex<Option<Instant>>>,
}

impl BackNavigation {
    fn new(value: &str) -> Option<Self> {
        let mode = match value {
            "EXIT" => BackMode::Exit,
            "GO_BACK_EXIT" => BackMode::ExitAtRoot,
            "GO_BACK" | "JS" => BackMode::ConfirmAtRoot,
            _ => return None,
        };
        Some(Self { mode, prompted: Arc::default() })
    }

    fn handle(self, window: tauri::WebviewWindow) -> Result<(), ()> {
        if matches!(self.mode, BackMode::Exit) {
            return window.close().map_err(|_| ());
        }
        let host = window.clone();
        window.with_webview(move |view| {
            let navigated = match navigate_back(view) {
                Ok(done) => done,
                Err(error) => {
                    eprintln!("Back navigation: {error}");
                    return;
                }
            };
            let mut prompted = self.prompted.lock().unwrap_or_else(|e| e.into_inner());
            let confirmed = prompted.take().is_some_and(|at| at.elapsed() <= Duration::from_millis(2500));
            if navigated {
                return;
            }
            if matches!(self.mode, BackMode::ConfirmAtRoot) && !confirmed {
                *prompted = Some(Instant::now());
                if let Err(error) = host.eval("document.dispatchEvent(new Event('wta:confirm-back'))") {
                    *prompted = None;
                    eprintln!("Back prompt: {error}");
                }
            } else {
                drop(prompted);
                if let Err(error) = host.close() {
                    eprintln!("Close window: {error}");
                }
            }
        }).map_err(|_| ())
    }
}

fn navigate_back(platform: tauri::webview::PlatformWebview) -> Result<bool, Box<dyn std::error::Error>> {
    #[cfg(windows)]
    unsafe {
        let view = platform.controller().CoreWebView2()?;
        let mut available = Default::default();
        view.CanGoBack(&mut available)?;
        if available.as_bool() {
            view.GoBack()?;
        }
        Ok(available.as_bool())
    }
    #[cfg(target_os = "macos")]
    unsafe {
        let view = &*platform.inner().cast::<objc2_web_kit::WKWebView>();
        if !view.canGoBack() {
            return Ok(false);
        }
        view.goBack().ok_or("WKWebView declined navigation")?;
        Ok(true)
    }
    #[cfg(target_os = "linux")]
    {
        use webkit2gtk::WebViewExt;
        let view = platform.inner();
        let available = view.can_go_back();
        if available {
            view.go_back();
        }
        Ok(available)
    }
}

pub struct DesktopAccess {
    key: Option<String>,
    hosts: Option<Vec<String>>,
    back: Option<BackNavigation>,
    background: bool,
    orientation: bool,
    original: std::sync::Mutex<Option<tauri::PhysicalSize<u32>>>,
}

impl DesktopAccess {
    pub fn prepare(project: &mut Project) -> Result<Self, &'static str> {
        let options = &project.page["desktop"];
        let back = options["back"].as_str().and_then(BackNavigation::new);
        let orientation = options["bridge"]["orientation"] == true;
        let background = options["bridge"]["notificationPersistent"] == true && project.page["power"].is_object();
        let enabled = project.java_script && options.is_object() && (project.page["staticPack"].is_object() || project.google.is_some() || options["smart"]["native"]==true || options["inbox"]["system"]==true || back.is_some() || background || orientation
            || options["openExternal"] == true
            || options["openTapped"] == true
            || options["popup"] == "EXTERNAL_BROWSER"
            || options["bridge"]["openExternal"] == true
            || options["menu"].as_str().is_some_and(|v| v != "DISABLED")
            || project.page["modules"].as_array().is_some_and(|m| !m.is_empty()));
        let key = if enabled {
            let mut bytes = [0u8; 32];
            SystemRandom::new().fill(&mut bytes).map_err(|_| "Missing randomness")?;
            Some(hex::encode(bytes))
        } else {
            None
        };
        if enabled && back.is_some() {
            project.page["desktop"]["nativeBack"] = serde_json::json!(true);
        }
        project.page["desktopKey"] = serde_json::json!(key);
        Ok(Self { key, hosts: project.cleartext_hosts.clone(), back, background, orientation, original:std::sync::Mutex::new(None) })
    }

    pub fn enabled(&self) -> bool {
        self.key.is_some()
    }

    fn address(&self, raw: &str) -> Result<Url, ()> {
        if raw.len() > 16384 || raw.chars().any(char::is_control) {
            return Err(());
        }
        let url = Url::parse(raw).map_err(|_| ())?;
        let host = url.host_str().ok_or(())?.trim_matches(['[', ']']).trim_end_matches('.');
        if !url.username().is_empty() || url.password().is_some() ||
            !(url.scheme() == "https" || url.scheme() == "http" &&
                self.hosts.as_ref().is_none_or(|hosts| hosts.iter().any(|h| h == host))) {
            return Err(());
        }
        Ok(url)
    }
}

#[tauri::command]
pub fn desktop_action(
    window: tauri::WebviewWindow,
    access: tauri::State<'_, DesktopAccess>,
    power: tauri::State<'_, std::sync::Mutex<super::power::Power>>,
    token: String,
    action: String,
    url: Option<String>,
) -> Result<(), ()> {
    if window.label() != "main" || access.key.as_deref() != Some(token.as_str()) ||
        !window.is_focused().unwrap_or(false) {
        return Err(());
    }
    match action.as_str() {
        "portrait" | "landscape" | "auto" if access.orientation => {
            let mut saved = access.original.lock().map_err(|_|())?;
            if action == "auto" {
                if let Some(previous) = saved.take() {
                    window.set_size(previous).map_err(|_|())?;
                }
                return Ok(());
            }
            if window.is_fullscreen().map_err(|_|())? || window.is_maximized().map_err(|_|())? {
                return Err(());
            }
            let size = window.inner_size().map_err(|_|())?;
            if (size.width > size.height) == (action == "landscape") && size.width != size.height { return Ok(()); }
            let limit = window.current_monitor().map_err(|_|())?.ok_or(())?;
            let long = size.width.max(size.height);
            let short = size.width.min(size.height).min(long * 4 / 5);
            let (w,h) = if action == "portrait" { (short,long) } else { (long,short) };
            let factor = (limit.size().width as f64 * 0.9 / w as f64)
                .min(limit.size().height as f64 * 0.85 / h as f64).min(1.0);
            let next = tauri::PhysicalSize::new((w as f64 * factor) as u32,(h as f64 * factor) as u32);
            window.set_size(next).map_err(|_|())?;
            saved.get_or_insert(size);
            window.center().map_err(|_|())
        }
        "background-start" | "background-stop" if access.background => {
            power.lock().map_err(|_|())?.set(action == "background-start");
            Ok(())
        }
        "open" => launch(&access.address(url.as_deref().ok_or(())?)?),
        "back" => access.back.clone().ok_or(())?.handle(window),
        "exit" if access.back.as_ref().is_some_and(|b| !matches!(b.mode, BackMode::ConfirmAtRoot)) => {
            window.close().map_err(|_| ())
        }
        _ => Err(()),
    }
}

#[cfg(target_os = "windows")]
pub(crate) fn launch(url: &Url) -> Result<(), ()> {
    #[link(name = "shell32")]
    extern "system" {
        fn ShellExecuteW(
            window: isize,
            operation: *const u16,
            file: *const u16,
            parameters: *const u16,
            directory: *const u16,
            show: i32,
        ) -> isize;
    }
    let address: Vec<u16> = url.as_str().encode_utf16().chain(Some(0)).collect();
    let empty = std::ptr::null();
    let result = unsafe { ShellExecuteW(0, empty, address.as_ptr(), empty, empty, 1) };
    if result > 32 { Ok(()) } else { Err(()) }
}

#[cfg(not(target_os = "windows"))]
pub(crate) fn launch(url: &Url) -> Result<(), ()> {
    let tool = if cfg!(target_os = "macos") { "/usr/bin/open" } else { "xdg-open" };
    let mut child = std::process::Command::new(tool).arg(url.as_str()).spawn().map_err(|_| ())?;
    std::thread::spawn(move || {
        if let Err(error) = child.wait() {
            eprintln!("Browser: {error}");
        }
    });
    Ok(())
}
