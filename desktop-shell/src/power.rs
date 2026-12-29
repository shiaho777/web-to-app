use std::sync::mpsc::{channel,Receiver,Sender};
use std::thread::{self,JoinHandle};

pub struct Power {
    worker: Option<(Sender<()>,JoinHandle<()>)>,
}

impl Power {
    pub fn new(enabled: bool) -> Self {
        let mut instance = Self {worker:None};
        instance.set(enabled);
        instance
    }

    pub fn set(&mut self, enabled: bool) {
        if !enabled {
            if let Some((stop,handle)) = self.worker.take() {
                let _ = stop.send(());
                let _ = handle.join();
            }
        } else if self.worker.as_ref().is_none_or(|(_,worker)| worker.is_finished()) {
            let (send,receive) = channel();
            let task = thread::spawn(move || {
                if let Err(error) = prevent_idle(receive) { eprintln!("Background activity: {error}"); }
            });
            self.worker = Some((send,task));
        }
    }
}

impl Drop for Power {
    fn drop(&mut self) {
        self.set(false);
    }
}

#[cfg(target_os = "windows")]
fn prevent_idle(stop: Receiver<()>) -> Result<(),Box<dyn std::error::Error>> {
    #[link(name="kernel32")]
    extern "system" {
        fn SetThreadExecutionState(flags:u32) -> u32;
    }
    const CONTINUOUS:u32 = 0x80000000;
    const SYSTEM_REQUIRED:u32 = 1;
    if unsafe { SetThreadExecutionState(CONTINUOUS | SYSTEM_REQUIRED) } == 0 {
        return Err(std::io::Error::last_os_error().into());
    }
    let _ = stop.recv();
    unsafe { SetThreadExecutionState(CONTINUOUS); }
    Ok(())
}

#[cfg(target_os = "macos")]
fn prevent_idle(stop: Receiver<()>) -> Result<(),Box<dyn std::error::Error>> {
    let mut helper = std::process::Command::new("/usr/bin/caffeinate")
        .args(["-i","-w",&std::process::id().to_string()]).spawn()?;
    let _ = stop.recv();
    if helper.try_wait()?.is_none() {
        helper.kill()?;
        helper.wait()?;
    }
    Ok(())
}

#[cfg(target_os = "linux")]
fn prevent_idle(stop: Receiver<()>) -> Result<(),Box<dyn std::error::Error>> {
    use gtk::{gio,glib};
    use glib::variant::ToVariant;
    let bus = gio::bus_get_sync(gio::BusType::Session,None::<&gio::Cancellable>)?;
    let endpoint = Some("org.freedesktop.portal.Desktop");
    let options = std::collections::HashMap::from([("reason","WebToApp".to_variant())]);
    let request = ("",4u32,options).to_variant();
    let result = bus.call_sync(endpoint,"/org/freedesktop/portal/desktop",
        "org.freedesktop.portal.Inhibit","Inhibit",Some(&request),None,
        gio::DBusCallFlags::NONE,3000,None::<&gio::Cancellable>)?;
    let handle = result.child_value(0);
    let path = handle.str().ok_or("Missing inhibit handle")?;
    let _ = stop.recv();
    bus.call_sync(endpoint,path,"org.freedesktop.portal.Request","Close",None,None,
        gio::DBusCallFlags::NONE,2000,None::<&gio::Cancellable>)?;
    Ok(())
}
