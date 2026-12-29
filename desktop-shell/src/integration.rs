use super::{google,Project};
use base64::{engine::general_purpose::STANDARD,Engine};
use serde_json::{json,Value};
use std::collections::VecDeque;
use std::io::{Read,Seek,SeekFrom};
use std::path::PathBuf;
use std::sync::{Arc,Mutex};
use std::error::Error;

struct Document {
    id:String,
    file:std::fs::File,
    info:Value,
}

pub struct Exchange {
    token:String,
    pack:Option<Arc<super::static_pack::Pack>>,
    google:Option<google::Client>,
    pub notifications:Arc<super::push::Hub>,
    extensions:Vec<String>,
    queue:Mutex<VecDeque<Document>>,
}

impl Exchange {
    pub fn prepare(project:&mut Project,pack:Option<Arc<super::static_pack::Pack>>) -> Result<Arc<Self>,Box<dyn Error>> {
        let extensions:Vec<String> = project.page["desktop"]["inbox"]["extensions"].as_array()
            .into_iter().flatten().filter_map(Value::as_str)
            .filter(|s| !s.is_empty() && s.len()<=24 && s.bytes().all(|c|c.is_ascii_alphanumeric())).map(str::to_owned).collect();
        let token = project.page["desktopKey"].as_str().unwrap_or_default().to_string();
        let exchange = Arc::new(Self { token,pack,extensions,notifications:Arc::new(super::push::Hub::new(project)),google:project.google.take(),queue:Mutex::default() });
        if !exchange.extensions.is_empty() {
            if let Err(e) = register(project,&exchange.extensions) { eprintln!("File association: {e}"); }
            for path in std::env::args_os().skip(1).take(10) {
                let path = PathBuf::from(path);
                if path.is_absolute() { exchange.insert(path); }
            }
        }
        Ok(exchange)
    }

    pub fn enabled(&self) -> bool { self.pack.is_some() || self.google.is_some() || self.notifications.enabled || !self.extensions.is_empty() }

    pub fn insert(&self,path:PathBuf) {
        let Some(ext) = path.extension().and_then(|s|s.to_str()) else {return};
        if !self.extensions.iter().any(|s|s.eq_ignore_ascii_case(ext)) || path.is_symlink() || !path.is_file() {return;}
        let Some(name) = path.file_name().and_then(|s|s.to_str()) else {return};
        let Ok(file) = std::fs::File::open(&path) else {return};
        let Ok(meta) = file.metadata() else {return};
        if !meta.is_file() || meta.len()>64*1024*1024 {return;}
        let Ok(id) = google::random() else {return};
        let mime = mime_guess::from_path(&path).first_raw().unwrap_or("text/plain").to_owned();
        let info = json!({"id":id,"name":name,"size":meta.len(),"type":mime});
        if let Ok(mut queue) = self.queue.lock() {
            if queue.len()<10 { queue.push_back(Document{id,file,info}); }
        }
    }

    fn request(&self,data:Value) -> Result<Value,()> {
        if self.token.is_empty() || data["token"]!=self.token {return Err(());}
        if data["op"]=="asset" {return self.pack.as_ref().ok_or(())?.read(&data);}
        if self.notifications.enabled {
            if data["op"]=="notificationSettings" {
                return self.notifications.settings.request(data["source"].as_str().unwrap_or_default(),data["manual"]==true,data["subscription"].as_str().unwrap_or_default())
                    .map(Value::Bool).map_err(|_|());
            }
            if data["op"]=="notify" {
                return Ok(json!(self.notifications.page(&data["item"])));
            }
            if data["op"]=="notificationClick" {return Ok(self.notifications.click());}
        }
        if data["op"]=="google" {return Ok(self.google.as_ref().ok_or(())?.sign_in());}
        let mut queue = self.queue.lock().map_err(|_|())?;
        if data["op"]=="next" {return Ok(queue.front().map(|d|d.info.clone()).unwrap_or(Value::Null));}
        let entry = queue.front_mut().ok_or(())?;
        if data["id"]!=entry.id {return Err(());}
        if data["op"]=="done" {queue.pop_front();return Ok(Value::Null);}
        if data["op"]!="read" {return Err(());}
        let offset = data["offset"].as_u64().ok_or(())?;
        let left = entry.info["size"].as_u64().ok_or(())?.checked_sub(offset).ok_or(())?;
        let mut bytes = vec![0;left.min(256*1024) as usize];
        entry.file.seek(SeekFrom::Start(offset)).map_err(|_|())?;
        entry.file.read_exact(&mut bytes).map_err(|_|())?;
        Ok(Value::String(STANDARD.encode(bytes)))
    }

    pub fn gecko(self:&Arc<Self>) -> Result<Value,Box<dyn Error>> {
        if !self.enabled() {return Ok(Value::Null);}
        let server = tiny_http::Server::http("127.0.0.1:0").map_err(|_|"Desktop channel unavailable")?;
        let secret = google::random()?;
        let address = format!("http://{}/exchange",server.server_addr().to_ip().ok_or("Missing loopback")?);
        let settings = json!({"address":address,"secret":secret});
        let state = self.clone();
        std::thread::spawn(move || {
            for mut req in server.incoming_requests() {
                if req.method()!=&tiny_http::Method::Post || req.url()!="/exchange" ||
                    !req.headers().iter().any(|h| h.field.equiv("Authorization") && h.value.as_str()==secret) {
                    let _ = req.respond(tiny_http::Response::empty(403));
                    continue;
                }
                let state = state.clone();
                std::thread::spawn(move || {
                    let input = serde_json::from_reader::<_,Value>(req.as_reader().take(16384));
                    if let Some(result) = input.ok().and_then(|data|state.request(data).ok()) {
                        let _ = req.respond(tiny_http::Response::from_string(result.to_string()));
                    } else { let _ = req.respond(tiny_http::Response::empty(400)); }
                });
            }
        });
        Ok(settings)
    }
}

#[tauri::command]
pub async fn desktop_exchange(window:tauri::WebviewWindow, state:tauri::State<'_,Arc<Exchange>>, data:Value) -> Result<Value,()> {
    if window.label()!="main" || (matches!(data["op"].as_str(),Some("google")) && !window.is_focused().unwrap_or(false)) {return Err(());}
    let state = state.inner().clone();
    tauri::async_runtime::spawn_blocking(move ||state.request(data)).await.map_err(|_|())?
}

#[cfg(target_os="macos")]
fn register(_: &Project,_:&[String]) -> Result<(),Box<dyn Error>> {Ok(())}

#[cfg(target_os="windows")]
fn register(project:&Project, extensions:&[String]) -> Result<(),Box<dyn Error>> {
    use std::os::windows::process::CommandExt;
    let exe = std::env::current_exe()?;
    let tool = PathBuf::from(std::env::var_os("SystemRoot").ok_or("Missing Windows directory")?).join("System32/reg.exe");
    let id = format!("WebToApp.{}.Document",project.identifier);
    let add = |key:&str, name:Option<&str>,value:&str| -> std::io::Result<()> {
        let mut cmd = std::process::Command::new(&tool);
        cmd.args(["add",&format!(r"HKCU\Software\Classes\{key}")]);
        match name { Some(n)=>cmd.args(["/v",n]),None=>cmd.arg("/ve") };
        let result = cmd.args(["/t","REG_SZ","/d",value,"/f"]).creation_flags(0x08000000).output()?;
        if !result.status.success() {return Err(std::io::Error::other("Cannot register file handler"));}
        Ok(())
    };
    add(&id,None,&project.name)?;
    add(&format!(r"{id}\shell\open\command"),None,&format!("\"{}\" \"%1\"",exe.display()))?;
    add(&format!(r"{id}\DefaultIcon"),None,&format!("\"{}\",0",exe.display()))?;
    for ext in extensions {add(&format!(r".{ext}\OpenWithProgids"),Some(&id),"")?;}
    #[link(name="shell32")]
    extern "system" {fn SHChangeNotify(event:i32,flags:u32,one:usize,two:usize);}
    unsafe {SHChangeNotify(0x08000000,0,0,0);}
    Ok(())
}

#[cfg(target_os="linux")]
fn register(project:&Project,extensions:&[String]) -> Result<(),Box<dyn Error>> {
    use std::io::Write;
    let folder = dirs::data_dir().ok_or("Missing application directory")?.join("applications");
    std::fs::create_dir_all(&folder)?;
    let exe = std::env::current_exe()?;
    let raw = exe.to_str().ok_or("Invalid executable")?;
    if raw.chars().any(char::is_control) {return Err("Invalid executable".into());}
    let cmd = raw.replace('\\',"\\\\").replace('"',"\\\"").replace('$',"\\$").replace('`',"\\`")
        .replace('%',"%%").replace('\\',"\\\\");
    let name = project.name.replace('\\',"\\\\").replace(['\n','\r']," ");
    let mut types = std::collections::BTreeSet::from(["text/plain".to_owned()]);
    for ext in extensions {
        if let Some(mime) = mime_guess::from_ext(ext).first() {types.insert(mime.to_string());}
    }
    let mime = types.into_iter().collect::<Vec<_>>().join(";");
    let text = format!("[Desktop Entry]\nType=Application\nName={name}\nNoDisplay=true\nTerminal=false\nExec=\"{cmd}\" %F\nMimeType={mime};\n");
    let dest = folder.join(format!("webtoapp-{}.desktop",project.identifier));
    if std::fs::read_to_string(&dest).ok().as_deref()==Some(text.as_str()) {return Ok(());}
    let mut file = tempfile::NamedTempFile::new_in(&folder)?;
    file.write_all(text.as_bytes())?;
    file.persist(dest)?;
    let status = std::process::Command::new("update-desktop-database").arg(folder).status()?;
    if !status.success() {return Err("Desktop database update failed".into());}
    Ok(())
}
