use super::{google, push, Project};
use serde_json::{json, Value};
use std::time::{Duration, Instant};
use tauri::Url;

const ROOT: &str = "/.well-known/webtoapp-push/";

pub fn browser() -> Option<&'static str> {
    if cfg!(target_os="windows") { Some("Edge") }
    else if cfg!(target_os="macos") { Some("Safari") }
    else { None }
}

pub fn target(project:&Project, input:&str, prior:&Value) -> Option<Url> {
    browser()?;
    if project.fresh_session || !project.persist_cookies || project.proxy.is_some() ||
        project.routing.is_some() || project.push.is_some() {return None;}
    let site=Url::parse(project.url.as_deref()?).ok()?;
    if site.scheme()!="https" || !site.username().is_empty() || site.password().is_some() {return None;}
    let root=site.join(ROOT).ok()?;
    if input==format!("sse:{}",root.join("events").ok()?) ||
        (prior["enabled"]==true && prior["web"]==root.as_str()) {
        Some(root)
    } else {None}
}

fn open(page:&Url)->Result<(),()> {
    #[cfg(target_os="windows")]
    return super::actions::launch(&Url::parse(&format!("microsoft-edge:{page}")).map_err(|_|())?);
    #[cfg(target_os="macos")]
    return std::process::Command::new("/usr/bin/open")
        .args(["-b","com.apple.Safari",page.as_str()]).status()
        .map_err(|_|()).and_then(|status|if status.success(){Ok(())}else{Err(())});
    #[cfg(not(any(target_os="macos",target_os="windows")))]
    {let _=page; Err(())}
}

pub fn revoke(root:&Url, owner:&str)->Result<(),()> {
    let ticket=google::random().map_err(|_|())?;
    let response=push::client(None).map_err(|_|())?.post(root.join("revoke").map_err(|_|())?)
        .header("Content-Type","application/json")
        .body(json!({"ticket":ticket,"owner":owner}).to_string())
        .send().map_err(|_|())?;
    if response.status().as_u16()==204 &&
        response.headers().get("x-webtoapp-receipt").and_then(|value|value.to_str().ok())==Some(ticket.as_str()) {
        Ok(())
    } else {Err(())}
}

pub fn manage(root:&Url, enable:bool, owner:&str, sound:bool, links:bool)->Result<(),()> {
    let ticket=google::random().map_err(|_|())?;
    let action=if enable {"subscribe"} else {"unsubscribe"};
    let browser=browser().ok_or(())?;
    let client=push::client(None).map_err(|_|())?;
    let mut page=root.clone();
    let fragment=url::form_urlencoded::Serializer::new(String::new())
        .append_pair("ticket",&ticket).append_pair("action",action).append_pair("browser",browser).finish();
    page.set_fragment(Some(&fragment));
    let receipt=root.join("receipt").map_err(|_|())?;
    let body=json!({"ticket":ticket,"action":action,"browser":browser}).to_string();
    let begin=client.post(root.join("begin").map_err(|_|())?)
        .header("Content-Type","application/json")
        .body(json!({"ticket":ticket,"action":action,"browser":browser,"owner":owner,
            "sound":sound,"links":links}).to_string()).send().map_err(|_|())?;
    if begin.status().as_u16()!=201 ||
        begin.headers().get("x-webtoapp-receipt").and_then(|v|v.to_str().ok())!=Some(ticket.as_str()) {
        return Err(());
    }
    open(&page)?;
    let deadline=Instant::now()+Duration::from_secs(150);
    while Instant::now()<deadline {
        std::thread::sleep(Duration::from_millis(1800));
        let result=client.post(receipt.clone()).header("Content-Type","application/json")
            .body(body.clone()).timeout(Duration::from_secs(5)).send();
        if let Ok(response)=&result {
            if response.status().as_u16()==204 &&
                response.headers().get("x-webtoapp-receipt").and_then(|v|v.to_str().ok())==Some(ticket.as_str()) {
                return Ok(());
            }
        }
        match result.map(|response|response.status().as_u16()) {
            Ok(202|500..=599) | Err(_)=>continue,
            _=>return Err(()),
        }
    }
    Err(())
}
