use super::{save_target, storage, Project};
use std::fs;
use std::path::{Path, PathBuf};
use tauri::{Manager, Window};

pub fn mode(project: &Project) -> &str {
    project.page["network"]["downloadLocation"].as_str().unwrap_or(if project.private_downloads {
        "APP_PRIVATE"
    } else {
        "LEGACY"
    })
}

pub fn preference(project: &Project) -> Option<PathBuf> {
    Some(dirs::data_local_dir()?.join(&project.identifier).join("download-folder.json"))
}

fn writable(path: &Path) -> bool {
    path.is_absolute() && path.is_dir() && tempfile::Builder::new().prefix(".wta-").tempfile_in(path).is_ok()
}

fn custom(window: &Window, project: &Project, change: bool) -> Option<PathBuf> {
    let file = preference(project)?;
    if !change {
        if let Some(path) = fs::read(&file).ok().and_then(|data| serde_json::from_slice::<PathBuf>(&data).ok()) {
            if writable(&path) {
                return Some(path);
            }
        }
    }
    let selected = choose(window, None)?;
    if !writable(&selected) {
        return None;
    }
    let dir = file.parent()?;
    fs::create_dir_all(dir).ok()?;
    let mut pending = tempfile::NamedTempFile::new_in(dir).ok()?;
    serde_json::to_writer(&mut pending, &selected).ok()?;
    pending.persist(file).ok()?;
    Some(selected)
}

pub fn menu(app: &tauri::App, project: std::sync::Arc<Project>) -> tauri::Result<()> {
    if !project.downloads || mode(&project) != "CUSTOM" {
        return Ok(());
    }
    use tauri::menu::{Menu, MenuItem, Submenu};
    let labels = &project.page["network"]["downloadLabels"];
    let item = MenuItem::with_id(app, "download-folder", labels[1].as_str().unwrap_or(&project.name),
        true, Some("CmdOrCtrl+Shift+J"))?;
    let menu = match app.menu() {
        Some(menu) => menu,
        None => Menu::new(app)?,
    };
    menu.append(&Submenu::with_items(app, labels[0].as_str().unwrap_or(&project.name), true, &[&item])?)?;
    if app.menu().is_none() {
        app.set_menu(menu)?;
    }
    app.on_menu_event(move |app, event| {
        if event.id().as_ref() == "download-folder" {
            if let Some(window) = app.get_webview_window("main") {
                custom(&window.as_ref().window(), &project, true);
            }
        }
    });
    Ok(())
}

pub fn target(window: &Window, project: &Project, destination: &mut PathBuf) -> bool {
    let directory = match mode(project) {
        "ASK" => {
            let Some(name) = destination.file_name().and_then(|s| s.to_str()) else { return false };
            if !super::valid_download_name(name) {
                return false;
            }
            let Some(file) = choose(window, Some(name)) else { return false };
            let Some(parent) = file.parent().filter(|p| p.is_absolute() && p.is_dir()) else { return false };
            *destination = file.clone();
            return save_target(destination, parent);
        }
        "CUSTOM" => custom(window, project, false),
        "APP_PRIVATE" => window.path().app_local_data_dir().ok().map(|base| base.join("Downloads")),
        "LEGACY" if storage::shared_downloads(project) => storage::downloads(project).ok(),
        "LEGACY" | "SYSTEM_DOWNLOAD" => window.path().download_dir()
            .or_else(|_| window.path().home_dir().map(|base| base.join("Downloads"))).ok(),
        _ => None,
    };
    directory.is_some_and(|dir| save_target(destination, &dir))
}

#[cfg(target_os = "linux")]
fn choose(window: &Window, name: Option<&str>) -> Option<PathBuf> {
    use gtk::prelude::*;
    use gtk::{FileChooserAction, FileChooserNative, ResponseType};
    let parent = window.gtk_window().ok()?;
    let action = if name.is_some() { FileChooserAction::Save } else { FileChooserAction::SelectFolder };
    let dialog = FileChooserNative::new(None, Some(&parent), action, None, None);
    dialog.set_modal(true);
    if let Some(name) = name {
        dialog.set_current_name(name);
    }
    if dialog.run() == ResponseType::Accept { dialog.filename() } else { None }
}

#[cfg(target_os = "macos")]
fn choose(_: &Window, name: Option<&str>) -> Option<PathBuf> {
    use std::ffi::{CStr, CString, c_char};
    use std::os::unix::ffi::OsStrExt;
    extern "C" {
        fn wta_download_panel(name: *const c_char) -> *mut c_char;
        fn free(ptr: *mut c_char);
    }
    let name = name.map(CString::new).transpose().ok()?;
    unsafe {
        let ptr = wta_download_panel(name.as_ref().map_or(std::ptr::null(), |s| s.as_ptr()));
        if ptr.is_null() { return None; }
        let path = PathBuf::from(std::ffi::OsStr::from_bytes(CStr::from_ptr(ptr).to_bytes()));
        free(ptr);
        Some(path)
    }
}

#[cfg(windows)]
fn choose(window: &Window, name: Option<&str>) -> Option<PathBuf> {
    use windows::core::HSTRING;
    use windows::Win32::System::Com::{CoCreateInstance, CoTaskMemFree, CLSCTX_INPROC_SERVER};
    use windows::Win32::UI::Shell::*;
    unsafe {
        let class = if name.is_some() { &FileSaveDialog } else { &FileOpenDialog };
        let dialog: IFileDialog = CoCreateInstance(class, None, CLSCTX_INPROC_SERVER).ok()?;
        let mut options = dialog.GetOptions().ok()? | FOS_FORCEFILESYSTEM | FOS_PATHMUSTEXIST;
        if let Some(name) = name {
            dialog.SetFileName(&HSTRING::from(name)).ok()?;
        } else {
            options |= FOS_PICKFOLDERS;
        }
        dialog.SetOptions(options).ok()?;
        dialog.Show(Some(window.hwnd().ok()?)).ok()?;
        let raw = dialog.GetResult().ok()?.GetDisplayName(SIGDN_FILESYSPATH).ok()?;
        let path = raw.to_string().ok().map(PathBuf::from);
        CoTaskMemFree(Some(raw.0.cast()));
        path
    }
}
