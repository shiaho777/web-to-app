use super::Project;
use ring::rand::{SecureRandom, SystemRandom};
use tauri::Url;

pub struct DesktopAccess {
    key: Option<String>,
    hosts: Option<Vec<String>>,
    exit: bool,
    background: bool,
    orientation: bool,
    original: std::sync::Mutex<Option<tauri::PhysicalSize<u32>>>,
}

impl DesktopAccess {
    pub fn prepare(project: &mut Project) -> Result<Self, &'static str> {
        let options = &project.page["desktop"];
        let exit = matches!(options["back"].as_str(), Some("EXIT" | "GO_BACK_EXIT"));
        let orientation = options["bridge"]["orientation"] == true;
        let background = options["bridge"]["notificationPersistent"] == true && project.page["power"].is_object();
        let enabled = project.java_script && options.is_object() && (project.page["staticPack"].is_object() || project.google.is_some() || options["smart"]["native"]==true || options["inbox"]["system"]==true || exit || background || orientation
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
        project.page["desktopKey"] = serde_json::json!(key);
        Ok(Self { key, hosts: project.cleartext_hosts.clone(), exit, background, orientation, original:std::sync::Mutex::new(None) })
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
        "exit" if access.exit => window.close().map_err(|_| ()),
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
