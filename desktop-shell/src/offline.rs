use super::{Project,push,route,schedule,webpush};
use serde_json::{json,Value};
use sha2::{Digest,Sha256};
use std::error::Error;
use std::fs::{self,File};
use std::io::Write;
use std::path::{Path,PathBuf};
use std::process::Command;
use std::sync::atomic::{AtomicBool,Ordering};
use tauri::{Manager,Url,WebviewUrl,WebviewWindowBuilder};

type Result<T> = std::result::Result<T,Box<dyn Error>>;

pub fn hash(value:&str) -> String {
    hex::encode(Sha256::digest(value.as_bytes()))
}

pub fn folder(id:&str) -> Result<PathBuf> {
    let path=dirs::data_local_dir().ok_or("Missing notification directory")?.join(id).join("notifications");
    fs::create_dir_all(&path)?;
    Ok(path)
}

pub fn write(path:&Path, value:&Value) -> Result<()> {
    let mut pending=tempfile::NamedTempFile::new_in(path.parent().ok_or("Missing notification directory")?)?;
    pending.write_all(&serde_json::to_vec(value)?)?;
    pending.persist(path)?;
    Ok(())
}

fn decision(path:&Path) -> Result<Value> {
    if !path.try_exists()? {return Ok(Value::Null);}
    Ok(serde_json::from_slice(&fs::read(path)?)?)
}

fn binding(project:&Project) -> Result<String> {
    Ok(hash(&format!("{}|{}|{}",std::env::current_exe()?.display(),
        project.url.as_deref().unwrap_or_default(),project.push.as_ref().map(push::identity).unwrap_or_default())))
}

fn lock(path:&Path) -> Result<Option<File>> {
    let file=File::options().read(true).write(true).create(true).truncate(false).open(path)?;
    match file.try_lock() {
        Ok(())=>Ok(Some(file)),
        Err(std::fs::TryLockError::WouldBlock)=>Ok(None),
        Err(error)=>Err(error.into()),
    }
}

fn available(project:&Project) -> bool {
    let options=&project.page["desktop"]["smart"];
    options["native"]==true && options["background"]==true && options["schedule"].is_array()
}

#[cfg(target_os="linux")]
pub fn subscribed(id:&str,target:&Value)->Result<bool> {
    let saved=decision(&folder(id)?.join("schedule.json"))?;
    Ok(saved["enabled"]==true && &saved["subscription"]==target)
}

#[cfg(target_os="linux")]
pub fn receive(project:Project)->Result<()> {
    let saved=decision(&folder(&project.identifier)?.join("schedule.json"))?;
    if !available(&project) || saved["binding"]!=binding(&project)? || saved["enabled"]!=true ||
        !saved["subscription"].is_object() {return Ok(());}
    super::distributor::receive(project,&saved["subscription"])
}

fn disable(id:&str,value:&Value)->Result<()> {
    if value["pushOnly"]!=true {schedule::update(id,15,false)?;}
    #[cfg(target_os="linux")]
    if value["subscription"].is_object() {super::distributor::remove(id)?;}
    Ok(())
}

pub fn session(project:&mut Project, protected:bool) -> Result<Option<File>> {
    if protected {return Ok(None);}
    if !available(project) {
        if let Some(path)=dirs::data_local_dir().map(|base|base.join(&project.identifier).join("notifications/schedule.json")) {
            if path.is_file() && decision(&path)?["enabled"]==true {
                disable(&project.identifier,&decision(&path)?)?;
                fs::remove_file(path)?;
            }
        }
        return Ok(None);
    }
    let dir=folder(&project.identifier)?;
    let file=dir.join("schedule.json");
    let prior=decision(&file)?;
    #[cfg(target_os="linux")]
    if prior["enabled"]==true && prior["binding"]==binding(project)? && prior["subscription"].is_object() {
        let id=project.identifier.clone();
        let subscription=prior["subscription"].clone();
        std::thread::spawn(move||{
            if subscribed(&id,&subscription).unwrap_or(false) &&
                super::distributor::subscribe(&id,&subscription).is_err() {eprintln!("Push distributor unavailable");}
        });
    }
    if prior["enabled"]==true && prior["web"].is_string() && webpush::target(project,"",&prior).is_some() {
        project.delegated_stream=true;
        return Ok(None);
    }
    if !prior.is_null() && prior["binding"]!=binding(project)? {
        if prior["enabled"]==true {disable(&project.identifier,&prior)?;}
        fs::remove_file(file)?;
    } else if prior["enabled"]==true && prior["live"]==true {
        let receiver=lock(&dir.join("task"))?;
        if let Some(handle)=receiver {
            drop(handle);
            schedule::start(&project.identifier)?;
        }
        project.delegated_stream=true;
        return Ok(None);
    }
    if project.push.is_some() {lock(&dir.join("foreground"))} else {Ok(None)}
}

fn valid_source(project:&Project, raw:&str) -> Result<Option<Url>> {
    if project.push.is_some() {return Ok(None);}
    let base=Url::parse(project.url.as_deref().ok_or("Missing site")?)?;
    let page=raw.starts_with("page:");
    let raw_url=raw.strip_prefix("sse:").or_else(||raw.strip_prefix("page:")).unwrap_or(raw);
    let source=if raw_url.is_empty() {base.join("/.well-known/webtoapp-notifications.json")?} else {Url::parse(raw_url)?};
    if page && (source.scheme()!="https" || source.path()!=base.path() || base.query().is_some()) {
        return Err("Invalid public page".into());
    }
    if base.scheme()!="https" || !matches!(source.scheme(),"https"|"wss") ||
        source.host_str()!=base.host_str() || source.port_or_known_default()!=base.port_or_known_default() ||
        !source.username().is_empty() ||
        source.password().is_some() || source.query().is_some() || source.fragment().is_some() || raw.len()>2048 {
        return Err("Invalid notification source".into());
    }
    Ok(Some(source))
}

pub struct Settings {
    enabled: bool,
    id: String,
    prompt: AtomicBool,
    live_prompt: AtomicBool,
    socket:bool,
}

impl Settings {
    pub fn new(project:&Project) -> Self {
        Self {enabled:available(project), id:project.identifier.clone(),prompt:AtomicBool::new(false),live_prompt:AtomicBool::new(false),socket:project.push.as_ref().is_some_and(push::realtime)}
    }

    pub fn request(&self, source:&str, manual:bool, subscription:&str) -> Result<bool> {
        if !self.enabled || subscription.len()>2048 || subscription.chars().any(char::is_control) || source.len()>2048 || source.chars().any(char::is_control) {return Ok(false);}
        if !manual {
            let prior=decision(&folder(&self.id)?.join("schedule.json"))?;
            let live=self.socket || source.starts_with("wss://") || source.starts_with("sse:https://");
            #[cfg(target_os="linux")]
            let upgrade=!subscription.is_empty() && !prior["subscription"].is_object() &&
                super::distributor::available();
            #[cfg(not(target_os="linux"))]
            let upgrade=false;
            if prior["enabled"]==true && prior["web"].is_string() {return Ok(false);}
            if !prior.is_null() && !(prior["enabled"]==true && (upgrade || live && prior["live"]!=true)) {return Ok(false);}
            let prompted=if live {&self.live_prompt} else {&self.prompt};
            if prompted.swap(true,Ordering::AcqRel) {return Ok(false);}
        }
        let mut child=Command::new(std::env::current_exe()?).arg("--webtoapp-notice-settings").arg(source)
            .arg(if manual {"manual"} else {"discover"}).arg(subscription).spawn()?;
        std::thread::spawn(move||{let _=child.wait();});
        Ok(true)
    }
}

#[derive(Clone)]
struct Choice {
    web:Option<Url>,
    sound:bool,
    links:bool,
    prior:Value,
    id:String,
    minutes:u64,
    path:PathBuf,
    value:Value,
    enabled:bool,
}

#[tauri::command]
async fn notification_schedule(app:tauri::AppHandle, state:tauri::State<'_,Choice>, enable:bool, browser:bool, dismiss:bool) -> std::result::Result<(),()> {
    if dismiss {app.exit(0);return Ok(());}
    let choice=state.inner().clone();
    tauri::async_runtime::spawn_blocking(move || apply_schedule(app,choice,enable,browser)).await.map_err(|_|())?
}

fn apply_schedule(app:tauri::AppHandle, state:Choice, enable:bool, browser:bool) -> std::result::Result<(),()> {
    if decision(&state.path).map_err(|_|())?!=state.prior {return Err(());}
    let mut value=state.value.clone();
    let active=state.enabled && state.prior["web"].is_string();
    let switch=if active && enable && !browser {
        if value["live"]!=true {return Err(());}
        Some((state.web.as_ref().ok_or(())?,state.prior["owner"].as_str().ok_or(())?))
    } else {None};
    if (active && !enable) || (enable && browser) {
        let root=state.web.as_ref().ok_or(())?;
        let owner=if active {state.prior["owner"].as_str().ok_or(())?.to_owned()}
            else {super::google::random().map_err(|_|())?};
        webpush::manage(root,enable,&owner,state.sound,state.links)?;
        if decision(&state.path).map_err(|_|())?!=state.prior {return Err(());}
        if enable {
            value["owner"]=json!(owner);
            value["web"]=json!(root.as_str());
            value["pushOnly"]=json!(true);
            value["live"]=json!(false);
        }
    }
    value["enabled"]=json!(false);
    if !enable {
        if state.enabled {disable(&state.id,&decision(&state.path).map_err(|_|())?).map_err(|_|())?;}
        write(&state.path,&value).map_err(|_|())?;
    } else {
        if state.enabled {
            let prior=decision(&state.path).map_err(|_|())?;
            if prior["subscription"]!=value["subscription"] || prior["pushOnly"]!=value["pushOnly"] {
                disable(&state.id,&prior).map_err(|_|())?;
            }
        }
        if value["pushOnly"]!=true {
            schedule::configure(&state.id,state.minutes,true,value["live"]==true).map_err(|_|())?;
        }
        value["enabled"]=json!(true);
        if write(&state.path,&value).is_err() {
            let _=schedule::update(&state.id,state.minutes,false);
            return Err(());
        }
        #[cfg(target_os="linux")]
        if value["subscription"].is_object() && super::distributor::subscribe(&state.id,&value["subscription"]).is_err() {
            if value["pushOnly"]==true {
                let _=super::distributor::remove(&state.id);
                value["enabled"]=json!(false);
                write(&state.path,&value).map_err(|_|())?;
                return Err(());
            }
            eprintln!("Push distributor unavailable");
        }
        let started=value["pushOnly"]==true || schedule::start(&state.id).is_ok();
        if !started || switch.is_some_and(|(root,owner)|webpush::revoke(root,owner).is_err()) {
            value["enabled"]=json!(false);
            write(&state.path,if active {&state.prior} else {&value}).map_err(|_|())?;
            disable(&state.id,&value).map_err(|_|())?;
            return Err(());
        }
    }
    app.exit(0);
    Ok(())
}

pub fn dispatch(mut project:Project, scheduled:bool) -> Result<()> {
    let dir=folder(&project.identifier)?;
    let path=dir.join("schedule.json");
    let prior=decision(&path)?;
    let enabled=prior["enabled"]==true;
    if !available(&project) {
        if enabled {
            disable(&project.identifier,&prior)?;
            fs::remove_file(path)?;
        }
        return Ok(());
    }
    let binding=binding(&project)?;
    if scheduled {
        if !enabled || prior["pushOnly"]==true || prior["binding"]!=binding {return Ok(());}
        let Some(_guard)=lock(&dir.join("task"))? else {return Ok(())};
        let raw=prior["source"].as_str().unwrap_or_default();
        let source=valid_source(&project,raw)?;
        if prior["live"]==true {
            if let Some(url)=source {
                if url.scheme()!="wss" && !raw.starts_with("sse:https://") {return Ok(());}
                project.push=Some(push::public_stream(url));
            }
            if !project.push.as_ref().is_some_and(push::realtime) {return Ok(());}
            let valid=||decision(&path).is_ok_and(|value| value==prior);
            let _foreground=loop {
                if !valid() {return Ok(());}
                if let Some(file)=lock(&dir.join("foreground"))? {break file;}
                std::thread::sleep(std::time::Duration::from_millis(500));
            };
            route::start(&mut project)?;
            let alive=push::background(&mut project)?;
            while valid() {
                if !alive.load(Ordering::Acquire) {return Err("Notification receiver stopped".into());}
                std::thread::sleep(std::time::Duration::from_secs(1));
            }
            return Ok(());
        }
        let Some(_foreground)=lock(&dir.join("foreground"))? else {return Ok(())};
        route::start(&mut project)?;
        return push::once(&mut project,source,raw.starts_with("page:"));
    }
    let mut input=std::env::args_os().nth(2).and_then(|s|s.into_string().ok()).unwrap_or_default();
    if enabled && (prior["web"].is_string() || (input.is_empty() && prior["live"]==true)) {
        input=prior["source"].as_str().unwrap_or_default().to_owned();
    }
    let mut source=valid_source(&project,&input)?;
    #[cfg(target_os="linux")]
    let subscription=std::env::args_os().nth(4).and_then(|s|s.into_string().ok())
        .and_then(|raw|super::distributor::discover(&project,&raw)).unwrap_or(Value::Null);
    #[cfg(not(target_os="linux"))]
    let subscription=Value::Null;
    let mut web=webpush::target(&project,&input,&prior);
    let candidate=source.as_ref().filter(|url|url.path()=="/.well-known/webtoapp-notifications.json")
        .map(|url|url.join("/.well-known/webtoapp-push/events")).transpose()?;
    let push_only=subscription.is_object() && project.push.is_none() && !input.starts_with("sse:") && !input.starts_with("wss:") && source.as_ref().is_some_and(|s|s.path()=="/.well-known/webtoapp-notifications.json");
    let mut live=project.push.as_ref().is_some_and(push::realtime) ||
        source.as_ref().is_some_and(|url|url.scheme()=="wss" || input.starts_with("sse:https://"));
    if let Some(url)=source.as_ref().filter(|_|!live && subscription.is_null() && web.is_none()) {
        if std::env::args_os().nth(3).is_some_and(|arg|arg=="discover") {
            let negative=dir.join("unavailable.json");
            let now=std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH)?.as_secs();
            let previous=decision(&negative)?;
            let target=hash(url.as_str());
            if previous["source"]==target && previous["checked"].as_u64().is_some_and(|checked|now.saturating_sub(checked)<86400) {
                return Ok(());
            }
            let possible=candidate.as_ref().and_then(|stream|webpush::target(&project,&format!("sse:{stream}"),&prior));
            route::start(&mut project)?;
            match push::probe_feed(&project,url,input.starts_with("page:")) {
                Ok(true)=>{
                    let events=candidate.ok_or("Missing notification stream")?;
                    input=format!("sse:{events}");
                    source=Some(events);
                    live=true;
                    web=possible;
                }
                Ok(false)=>{}
                Err(_)=>{
                    write(&negative,&json!({"source":target,"checked":now}))?;
                    return Ok(());
                }
            }
            if negative.try_exists()? {fs::remove_file(negative)?;}
        }
    }
    let Some(_guard)=lock(&dir.join("dialog"))? else {return Ok(())};
    if std::env::args_os().nth(3).is_some_and(|arg|arg=="discover") && decision(&path)?!=prior {return Ok(());}
    let mode=&project.page["desktop"]["smart"];
    let minutes=project.push.as_ref().map(push::interval).unwrap_or(15).clamp(15,1440);
    let address=source.as_ref().map(Url::as_str).map(str::to_owned)
        .or_else(||project.push.as_ref().map(push::origin)).unwrap_or_default();
    let model=json!({"web":web.as_ref().map(Url::as_str),"browser":web.as_ref().and_then(|_|webpush::browser()),
        "enrolled":enabled && prior["web"].is_string(),"subscription":subscription,"pushOnly":push_only,"live":live,"labels":mode["schedule"],"host":address,"enabled":enabled,"minutes":minutes});
    let html=include_str!("notifications.html").replace("__MODEL__",&model.to_string().replace('<',"\\u003c"));
    let title=project.name.clone();
    let mut ctx=tauri::generate_context!();
    ctx.config_mut().identifier=project.identifier.clone();
    ctx.package_info_mut().name=project.name;
    ctx.set_assets(Box::new(super::access::Page(html)));
    let choice=Choice{web,prior,sound:mode["sound"]!=false,links:mode["openLinks"]!=false,id:project.identifier,minutes,path,enabled,
        value:json!({"subscription":subscription,"pushOnly":push_only,"binding":binding,"live":live,"source":source.map(|url|if input.starts_with("sse:") {format!("sse:{url}")} else if input.starts_with("page:") {format!("page:{url}")} else {url.to_string()})})};
    tauri::Builder::default().manage(choice)
        .invoke_handler(tauri::generate_handler![notification_schedule])
        .setup(move|app|{
            app.add_capability(tauri::ipc::CapabilityBuilder::new("notice-schedule")
                .window("notification-settings").permission("allow-notification-schedule"))?;
            WebviewWindowBuilder::new(app,"notification-settings",WebviewUrl::App("index.html".into()))
                .title(title).inner_size(510.,480.).center().incognito(true).build()?;
            Ok(())
        }).run(ctx)?;
    Ok(())
}
