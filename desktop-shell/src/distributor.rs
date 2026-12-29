use super::{google, offline, push, Project};
use base64::{engine::general_purpose::URL_SAFE_NO_PAD as B64, Engine};
use dbus::{arg::{PropMap, Variant},blocking::Connection,channel::Sender,MessageType};
use serde_json::{json,Value};
use std::{error::Error,fs,io::Write,path::PathBuf,time::{Duration,Instant}};
use tauri::Url;

type Result<T> = std::result::Result<T,Box<dyn Error>>;
const BUS:&str="org.freedesktop.DBus";
const DISTRIBUTOR:&str="org.unifiedpush.Distributor2";
const CONNECTOR:&str="org.unifiedpush.Connector2";
const TIMEOUT:Duration=Duration::from_secs(5);

fn name(id:&str)->String {
    format!("org.webtoapp.Notifications.n{}", &offline::hash(id)[..32])
}

fn activation(id:&str)->Result<PathBuf> {
    Ok(dirs::data_dir().ok_or("Missing data directory")?.join("dbus-1/services").join(format!("{}.service",name(id))))
}

pub fn available()->bool {provider().is_ok()}

fn provider()->Result<String> {
    let bus=Connection::new_session()?;
    let proxy=bus.with_proxy(BUS,"/org/freedesktop/DBus",TIMEOUT);
    let (mut names,):(Vec<String>,)=proxy.method_call(BUS,"ListNames",())?;
    let (activatable,):(Vec<String>,)=proxy.method_call(BUS,"ListActivatableNames",())?;
    names.extend(activatable);
    names.retain(|s|s.starts_with("org.unifiedpush.Distributor."));
    names.sort();
    names.dedup();
    if names.len()!=1 {return Err("Expected a single UnifiedPush distributor".into());}
    Ok(names.remove(0))
}

fn registration(project:&Project, data:&Value)->Option<Url> {
    if project.fresh_session {return None;}
    let base=Url::parse(project.url.as_deref()?).ok()?;
    let url=Url::parse(data["url"].as_str()?).ok()?;
    let key=data["vapid"].as_str()?;
    if !key.is_empty() && (key.len()!=87 || B64.decode(key).ok()?.len()!=65) {return None;}
    if url.scheme()!="https" || url.origin()!=base.origin() || !url.username().is_empty() || url.password().is_some()
        || url.query().is_some() || url.fragment().is_some() || url.as_str().len()>1700 {return None;}
    Some(url)
}

pub fn discover(project:&Project,raw:&str)->Option<Value> {
    let mut data:Value=serde_json::from_str(raw).ok()?;
    registration(project,&data)?;
    data["distributor"]=json!(provider().ok()?);
    Some(data)
}

fn request(data:&Value, action:&str, fields:PropMap)->Result<PropMap> {
    let service=data["distributor"].as_str().ok_or("Missing distributor")?;
    if !service.starts_with("org.unifiedpush.Distributor.") {return Err("Invalid distributor".into());}
    let bus=Connection::new_session()?;
    let proxy=bus.with_proxy(service,"/org/unifiedpush/Distributor",TIMEOUT);
    let (reply,):(PropMap,)=proxy.method_call(DISTRIBUTOR,action,(fields,))?;
    Ok(reply)
}

fn key_path(id:&str)->Result<PathBuf> {Ok(offline::folder(id)?.join("subscription.json"))}

fn credentials(id:&str)->Result<Value> {
    Ok(serde_json::from_slice(&fs::read(key_path(id)?)?)?)
}

pub fn remove(id:&str)->Result<()> {
    let path=activation(id)?;
    if path.try_exists()? {fs::remove_file(path)?;}
    let key=key_path(id)?;
    if key.try_exists()? {
        let state=credentials(id)?;
        fs::remove_file(key)?;
        let mut fields=PropMap::new();
        fields.insert("token".into(),Variant(Box::new(state["token"].as_str().ok_or("Missing token")?.to_owned())));
        if request(&state["target"],"Unregister",fields).is_err() {eprintln!("Could not unregister notification endpoint");}
    }
    Ok(())
}

pub fn subscribe(id:&str,target:&Value)->Result<()> {
    if !target.is_object() {return Ok(());}
    let guard=fs::File::options().create(true).truncate(false).read(true).write(true)
        .open(offline::folder(id)?.join("subscription.lock"))?;
    guard.lock()?;
    if !offline::subscribed(id,target)? {return Ok(());}
    let path=activation(id)?;
    let dir=path.parent().ok_or("Missing service directory")?;
    fs::create_dir_all(dir)?;
    let exe=std::env::current_exe()?;
    let raw=exe.to_str().ok_or("Invalid application path")?;
    if raw.chars().any(char::is_control) {return Err("Invalid application path".into());}
    let quoted=raw.replace('\\',"\\\\").replace('"',"\\\"").replace('$',"\\$").replace('`',"\\`");
    let mut service=tempfile::NamedTempFile::new_in(dir)?;
    writeln!(service,"[D-BUS Service]\nName={}\nExec=\"{quoted}\" --webtoapp-unifiedpush",name(id))?;
    let key=key_path(id)?;
    if key.try_exists()? && &credentials(id)?["target"]!=target {remove(id)?;}
    if !key.try_exists()? {
        let (local,auth)=ece::generate_keypair_and_auth_secret()?;
        offline::write(&key,&json!({"token":google::random()?,"target":target,
            "key":local.raw_components()?,"auth":B64.encode(auth)}))?;
    }
    service.persist(path)?;
    let state=credentials(id)?;
    let mut fields=PropMap::new();
    fields.insert("service".into(),Variant(Box::new(name(id))));
    fields.insert("token".into(),Variant(Box::new(state["token"].as_str().ok_or("Missing token")?.to_owned())));
    if let Some(vapid)=target["vapid"].as_str().filter(|key|!key.is_empty()) {
        fields.insert("vapid".into(),Variant(Box::new(vapid.to_owned())));
    }
    let reply=request(target,"Register",fields)?;
    if reply.get("success").and_then(|v|v.0.as_str())!=Some("REGISTRATION_SUCCEEDED") {
        return Err("Push registration refused".into());
    }
    Ok(())
}

pub fn receive(mut project:Project,target:&Value)->Result<()> {
    let id=project.identifier.clone();
    let url=registration(&project,target).ok_or("Invalid subscription")?;
    let state=credentials(&id)?;
    if &state["target"]!=target {return Err("Subscription changed".into());}
    let token=state["token"].as_str().ok_or("Missing token")?;
    let keys:ece::EcKeyComponents=serde_json::from_value(state["key"].clone())?;
    let auth=B64.decode(state["auth"].as_str().ok_or("Missing auth")?)?;
    let bus=Connection::new_session()?;
    let acquired=bus.request_name(name(&id),false,false,true)?;
    if acquired!=dbus::blocking::stdintf::org_freedesktop_dbus::RequestNameReply::PrimaryOwner {return Ok(());}
    let hub=push::receiver(&project);
    let mut routed=false;
    let mut until=Instant::now()+Duration::from_secs(6);
    while Instant::now()<until {
        let Some(msg)=bus.channel().blocking_pop_message(Duration::from_secs(1))? else {continue};
        if msg.msg_type()!=MessageType::MethodCall || msg.path().as_deref()!=Some("/org/unifiedpush/Connector") ||
            msg.interface().as_deref()!=Some(CONNECTOR) {continue;}
        let Ok(fields)=msg.read1::<PropMap>() else {continue};
        if fields.get("token").and_then(|v|v.0.as_str())!=Some(token) {continue;}
        if !offline::subscribed(&id,target)? {break;}
        let mut reply=PropMap::new();
        if let Some(value)=fields.get("id").and_then(|v|v.0.as_str()) {
            reply.insert("id".into(),Variant(Box::new(value.to_owned())));
        }
        let _=bus.send(msg.method_return().append1(reply));
        match msg.member().as_deref() {
            Some("NewEndpoint")=>{
                let Some(endpoint)=fields.get("endpoint").and_then(|v|v.0.as_str()) else {continue};
                let Ok(address)=Url::parse(endpoint) else {continue};
                if address.scheme()!="https" || endpoint.len()>1000 || !address.username().is_empty()
                    || address.password().is_some() || address.fragment().is_some() {continue;}
                if !routed {super::route::start(&mut project)?;routed=true;}
                let payload=json!({"endpoint":endpoint,"keys":{"p256dh":B64.encode(keys.public_key()),"auth":B64.encode(&auth)}});
                push::subscribe(&project,&url,payload)?;
            }
            Some("Message")=>{
                let Some(items)=fields.get("message").and_then(|v|v.0.as_iter()) else {continue};
                let Some(bytes)=items.take(4097).map(|b|u8::try_from(b.as_u64()?).ok()).collect::<Option<Vec<u8>>>() else {continue};
                if bytes.is_empty() || bytes.len()>4096 {continue;}
                let Ok(plain)=ece::decrypt(&keys,&auth,&bytes) else {continue};
                if let Ok(row)=serde_json::from_slice::<Value>(&plain) {
                    hub.deliver(row,false);
                    until=Instant::now()+Duration::from_secs(12);
                }
            }
            Some("Unregistered")=>{
                fs::remove_file(key_path(&id)?)?;
                break;
            }
            _=>()
        }
    }
    Ok(())
}
