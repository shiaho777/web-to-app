use super::{feed,offline,remote,route,Project};
use std::sync::{Arc,Mutex};
use std::time::Instant;
use notify_rust::{Notification, NotificationResponse};
use reqwest::blocking::Client;
use reqwest::header::{HeaderMap, HeaderName, HeaderValue};
use serde::Deserialize;
use serde_json::{json,Value};
use std::collections::{BTreeMap,VecDeque};
use std::error::Error;
use std::io::{Read, Write};
use std::net::TcpStream;
use std::sync::atomic::{AtomicBool,AtomicUsize,Ordering};
use std::thread;
use std::time::{Duration, SystemTime, UNIX_EPOCH};
use tauri::Url;
use tungstenite::{client::IntoClientRequest, protocol::WebSocketConfig, Message};

type Result<T> = std::result::Result<T,Box<dyn Error>>;

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub struct Settings {
    #[serde(skip)]
    public:bool,
    socket: bool,
    url: Url,
    headers: BTreeMap<String,String>,
    fallback: Option<Url>,
    #[serde(default,rename="fallbackHeaders")]
    fallback_headers: BTreeMap<String,String>,
    post: bool,
    minutes: u64,
    click: String,
    #[serde(default)]
    token: String,
    register: Option<Url>,
    #[serde(default)]
    registration: BTreeMap<String,String>,
}

struct Channel {
    config: Settings,
    client: Client,
    proxy: Option<Url>,
    name: String,
    device: String,
    hub: Arc<Hub>,
}

pub(crate) fn permitted(url: &Url, hosts: &Option<Vec<String>>, socket: bool) -> bool {
    let Some(host) = url.host_str() else { return false };
    let allowed = hosts.as_ref().is_none_or(|list| list.iter().any(|h| h == host.trim_matches(['[',']']).trim_end_matches('.')));
    url.username().is_empty() && url.password().is_none() && match url.scheme() {
        "https" => !socket,
        "http" => !socket && allowed,
        "wss" => socket,
        "ws" => socket && allowed,
        _ => false,
    }
}

pub(crate) fn headers(values: &BTreeMap<String,String>, token: &str) -> Result<HeaderMap> {
    let mut result = HeaderMap::new();
    for (key,value) in values {
        let name = HeaderName::from_bytes(key.as_bytes())?;
        if matches!(name.as_str(),"host"|"content-length"|"transfer-encoding"|"proxy-authorization"|"connection"|"upgrade")
            || name.as_str().starts_with("sec-websocket-") {
            return Err("Invalid notification header".into());
        }
        result.insert(name,HeaderValue::from_str(value)?);
    }
    if !token.is_empty() && !result.contains_key("authorization") {
        result.insert("authorization",HeaderValue::from_str(&format!("Bearer {token}"))?);
    }
    Ok(result)
}

pub fn realtime(item:&Settings)->bool {item.socket}

pub fn public_stream(url:Url)->Settings {
    Settings {public:true,socket:true,url,headers:BTreeMap::new(),fallback:None,
        fallback_headers:BTreeMap::new(),post:false,minutes:15,click:String::new(),token:String::new(),
        register:None,registration:BTreeMap::new()}
}

pub fn identity(item:&Settings) -> String {
    offline::hash(&format!("{}|{}|{}",item.url,item.fallback.as_ref().map(Url::as_str).unwrap_or_default(),
        item.register.as_ref().map(Url::as_str).unwrap_or_default()))
}

pub fn origin(item:&Settings) -> String {
    item.url.origin().ascii_serialization()
}

pub fn interval(item:&Settings) -> u64 {item.minutes}

fn validate(project:&Project, config:&Settings) -> Result<()> {
    if !permitted(&config.url,&project.cleartext_hosts,config.socket && config.url.scheme()!="https")
        || config.fallback.as_ref().is_some_and(|url| !permitted(url,&project.cleartext_hosts,false))
        || config.register.as_ref().is_some_and(|url| !permitted(url,&project.cleartext_hosts,false)) {
        return Err("Invalid notification endpoint".into());
    }
    Ok(())
}

pub(crate) fn client(proxy:Option<&Url>)->Result<Client> {
    if rustls::crypto::CryptoProvider::get_default().is_none() {
        let _ = rustls::crypto::ring::default_provider().install_default();
    }
    let mut builder = Client::builder().no_proxy().redirect(reqwest::redirect::Policy::none())
        .connect_timeout(Duration::from_secs(10)).timeout(Duration::from_secs(20));
    if let Some(url) = proxy {
        builder = builder.proxy(reqwest::Proxy::all(url.as_str())?);
    }
    Ok(builder.build()?)
}

pub fn start(project: &mut Project, hub: Arc<Hub>) -> Result<()> {
    if project.delegated_stream || project.push.is_none() {return Ok(());}
    run_channel(project,hub).map(|_|())
}

#[cfg(target_os="linux")]
pub fn receiver(project:&Project)->Hub {
    let mut hub=Hub::new(project);
    hub.companion=true;
    hub
}

#[cfg(target_os="linux")]
pub fn subscribe(project:&Project,url:&Url,body:Value)->Result<()> {
    client(project.proxy.as_ref())?.post(url.clone()).header("content-type","application/json")
        .body(body.to_string()).send()?.error_for_status()?;
    Ok(())
}

pub fn background(project:&mut Project)->Result<Arc<AtomicBool>> {
    let mut hub=Hub::new(project);
    hub.companion=true;
    run_channel(project,Arc::new(hub))
}

fn run_channel(project:&mut Project,hub:Arc<Hub>)->Result<Arc<AtomicBool>> {
    let config=project.push.take().ok_or("Missing notification source")?;
    let alive=Arc::new(AtomicBool::new(true));
    let active=alive.clone();
    validate(project,&config)?;
    let proxy = project.proxy.clone();
    let name = project.name.clone();
    let identifier = project.identifier.clone();
    thread::Builder::new().name("desktop-notifications".into()).spawn(move || {
        let run = || -> Result<()> {
            let device = if config.socket && !config.public {
                let path = dirs::data_local_dir().ok_or("Missing data folder")?.join(identifier).join("push");
                remote::device_id(&path).ok_or("Missing notification identity")?
            } else { String::new() };
            let mut channel = Channel { config,client:client(proxy.as_ref())?,proxy,name,device,hub };
            let mut delay = 2;
            let mut recovered = None::<Instant>;
            loop {
                if channel.config.socket {
                    let since=Instant::now();
                    if channel.listen().is_err() {eprintln!("Notification stream disconnected");}
                    if since.elapsed().as_secs()>=30 {delay=2;}
                    if channel.config.fallback.is_some() && recovered.is_none_or(|t| t.elapsed().as_secs() >= 60*channel.config.minutes.clamp(5,1440)) {
                        recovered = Some(Instant::now());
                        if channel.poll().is_err() { eprintln!("Notification recovery unavailable"); }
                    }
                    thread::sleep(Duration::from_secs(delay));
                    delay = (delay*2).min(90);
                } else {
                    if channel.poll().is_err() { eprintln!("Notification polling failed"); }
                    thread::sleep(Duration::from_secs(60*channel.config.minutes.clamp(1,1440)));
                }
            }
        };
        if run().is_err() { eprintln!("Notification service unavailable"); }
        active.store(false,Ordering::Release);
    })?;
    Ok(alive)
}

impl Channel {
    fn poll(&self) -> Result<()> {
        let config = &self.config;
        let (url, extra) = match &config.fallback {
            Some(url) => (url, &config.fallback_headers),
            None => (&config.url, &config.headers),
        };
        let request = if config.post { self.client.post(url.clone()) } else { self.client.get(url.clone()) };
        let response = request.header("accept","application/json").headers(headers(extra,"")?).send()?;
        if !response.status().is_success() { return Err("Notification response failed".into()); }
        let mut data = String::new();
        response.take(1048577).read_to_string(&mut data)?;
        if data.len()>1048576 { return Err("Notification response too large".into()); }
        if !data.trim().is_empty() { self.hub.deliver(serde_json::from_str(&data)?,true); }
        Ok(())
    }

    fn stream(&self) -> Result<TcpStream> {
        let address = &self.config.url;
        let host = address.host_str().ok_or("Missing host")?;
        let port = address.port_or_known_default().ok_or("Missing port")?;
        let stream = if let Some(proxy) = &self.proxy {
            let mut socket = route::connect(proxy.host_str().ok_or("Missing proxy")?,proxy.port_or_known_default().ok_or("Missing port")?)?;
            write!(socket,"CONNECT {host}:{port} HTTP/1.1\r\nHost: {host}:{port}\r\n\r\n")?;
            let mut response = Vec::new();
            while !response.ends_with(b"\r\n\r\n") {
                if response.len()>=16384 { return Err("Proxy headers too long".into()); }
                let mut byte = [0];
                socket.read_exact(&mut byte)?;
                response.push(byte[0]);
            }
            if response.split(|c| *c == b' ').nth(1) != Some(&b"200"[..]) { return Err("Notification proxy failed".into()); }
            socket
        } else {
            route::connect(host.trim_matches(['[',']']),port)?
        };
        stream.set_read_timeout(Some(Duration::from_secs(40)))?;
        Ok(stream)
    }

    fn listen(&mut self) -> Result<()> {
        let config = &self.config;
        let mut hello = json!({"deviceId":self.device,"platform":std::env::consts::OS,"appName":self.name,
            "ts":SystemTime::now().duration_since(UNIX_EPOCH)?.as_millis() as u64});
        if !config.token.is_empty() { hello["token"] = json!(config.token); }
        if let Some(url) = &config.register {
            let response = self.client.post(url.clone()).header("content-type","application/json")
                .headers(headers(&config.registration,&config.token)?).body(hello.to_string()).send()?;
            if !response.status().is_success() { return Err("Notification registration failed".into()); }
        }
        if config.url.scheme()=="https" {return self.events();}
        let mut request = config.url.as_str().into_client_request()?;
        request.headers_mut().extend(headers(&config.headers,&config.token)?);
        let limits = WebSocketConfig::default().max_frame_size(Some(1048576)).max_message_size(Some(1048576));
        let (mut socket,_) = tungstenite::client_tls_with_config(request,self.stream()?,Some(limits),None)?;
        hello["type"] = json!("hello");
        let checkpoint=self.hub.receipts.as_ref().filter(|_|!config.public)
            .map(|path|path.with_file_name("socket.json"));
        let source=offline::hash(config.url.as_str());
        if let Some(path)=&checkpoint {
            if path.try_exists()? {
                let saved:Value=serde_json::from_slice(&std::fs::read(path)?)?;
                if saved["source"]==source && saved["id"].is_string() {
                    hello["lastMessageId"]=saved["id"].clone();
                }
            }
        }
        if !config.public {socket.send(Message::Text(hello.to_string().into()))?;}
        let receive=|value:Value|->Result<()> {
            let batch=value.get("notifications").unwrap_or(&value);
            let rows=batch.as_array().map(Vec::as_slice).unwrap_or_else(||std::slice::from_ref(batch));
            for row in rows.iter().take(32) {
                if !row.is_object() || matches!(row["type"].as_str(),Some("ping"|"pong"|"hello"|"ack")) {continue;}
                let objects=[&row["notification"],row,&row["data"]];
                if !objects.iter().any(|item|["title","subject","body","message","content"].iter()
                    .any(|key|item[*key].is_number() || item[*key].as_str().is_some_and(|s|!s.trim().is_empty()))) {continue;}
                if !self.hub.send(row,false,false) {return Err("Notification not accepted".into());}
                if let Some(path)=&checkpoint {
                    let id=["messageId","message_id","id"].iter().find_map(|key|objects.iter().find_map(|item|match &item[*key] {
                        Value::Number(n)=>Some(n.to_string()),
                        Value::String(s) if !s.trim().is_empty() && s.len()<=256=>Some(s.trim().to_owned()),
                        _=>None,
                    }));
                    if let Some(id)=id {offline::write(path,&json!({"source":source,"id":id}))?;}
                }
            }
            Ok(())
        };
        if self.config.fallback.is_some() && self.hub.should_recover() && self.poll().is_err() {
            eprintln!("Notification catch-up failed");
        }
        let started=Instant::now();
        if self.hub.scheduled {
            match socket.get_ref() {
                tungstenite::stream::MaybeTlsStream::Plain(socket)=>socket.set_read_timeout(Some(Duration::from_secs(12)))?,
                tungstenite::stream::MaybeTlsStream::Rustls(stream)=>stream.sock.set_read_timeout(Some(Duration::from_secs(12)))?,
                _=>return Err("Unsupported notification connection".into()),
            }
        }
        let mut waiting = false;
        loop {
            if self.hub.scheduled && started.elapsed().as_secs()>=20 {return Ok(());}
            let frame = match socket.read() {
                Err(tungstenite::Error::Io(e)) if self.hub.scheduled && matches!(e.kind(),std::io::ErrorKind::TimedOut|std::io::ErrorKind::WouldBlock) =>return Ok(()),
                Ok(frame) => frame,
                Err(tungstenite::Error::Io(e)) if !waiting && matches!(e.kind(),std::io::ErrorKind::TimedOut|std::io::ErrorKind::WouldBlock) => {
                    socket.send(Message::Ping(Default::default()))?;
                    waiting = true;
                    continue;
                }
                Err(error) => return Err(error.into()),
            };
            waiting = false;
            match frame {
                Message::Close(_) => return Ok(()),
                Message::Text(text) => {
                    let text = text.trim();
                    if text.starts_with(['[','{']) {
                        if let Ok(data) = serde_json::from_str(text) { receive(data)?; }
                    } else if !text.is_empty() {
                        if !matches!(text,"ping"|"pong"|"ack"|"hello") { self.hub.deliver(json!({"body":text}),false); }
                    }
                }
                Message::Binary(data) => if let Ok(data) = serde_json::from_slice(&data) { receive(data)?; },
                Message::Ping(_) => socket.flush()?,
                _ => (),
            }
        }
    }

}

#[derive(Default)]
struct Receipts {
    entries: VecDeque<(String, String, Instant)>,
    detail: Option<Instant>,
    recovered: Option<Instant>,
}

pub struct Hub {
    pub enabled: bool,
    pub settings: offline::Settings,
    scheduled: bool,
    companion: bool,
    sent: AtomicUsize,
    receipts: Option<std::path::PathBuf>,
    name: String,
    sound: bool,
    links: bool,
    default_link: String,
    seen: Mutex<Receipts>,
    clicks: Arc<Mutex<VecDeque<Value>>>,
    pub window: Arc<std::sync::OnceLock<tauri::WebviewWindow>>,
}

impl Hub {
    pub fn new(project:&Project) -> Self {
        let options = &project.page["desktop"]["smart"];
        Self {
            enabled:options["native"]==true && project.java_script,
            settings:offline::Settings::new(project),
            scheduled:false,
            companion:false,
            sent:AtomicUsize::new(0),
            receipts:if options["schedule"].is_array() {
                offline::folder(&project.identifier).ok().map(|dir|dir.join("receipts.json"))
            } else {None},
            name:project.name.clone(),
            sound:options["sound"]!=false,
            links:options["openLinks"]!=false,
            default_link:project.push.as_ref().map(|v|v.click.clone())
                .unwrap_or_else(||options["click"].as_str().unwrap_or_default().to_owned()),
            seen:Mutex::default(),
            clicks:Arc::default(),
            window:Arc::default(),
        }
    }

    fn should_recover(&self) -> bool {
        let Ok(mut seen) = self.seen.lock() else {return false};
        if seen.recovered.is_some_and(|time| time.elapsed().as_secs()<60) {return false}
        seen.recovered=Some(Instant::now());
        true
    }

    pub fn click(&self) -> Value {
        self.clicks.lock().ok().and_then(|mut q|q.pop_front()).unwrap_or(Value::Null)
    }

    pub fn page(&self, item:&Value) -> bool {
        self.send(item,false,item["unread"]==true)
    }

    pub(crate) fn deliver(&self, value:Value, polling:bool) -> bool {
        let batch = value.get("notifications").unwrap_or(&value);
        let rows = batch.as_array().map(Vec::as_slice).unwrap_or_else(|| std::slice::from_ref(batch));
        let mut accepted=true;
        for row in rows.iter().take(32) {
            if row.is_object() && !matches!(row["type"].as_str(),Some("ping"|"pong"|"hello"|"ack")) {
                accepted &= self.send(row,polling,false);
            }
        }
        accepted
    }

    fn send(&self,row:&Value,polling:bool,unread:bool)->bool {
        if !row.is_object() || matches!(row["type"].as_str(),Some("ping"|"pong"|"hello"|"ack")) {return false}
        let field = |keys:&[&str]| keys.iter().find_map(|key| [&row["notification"],row,&row["data"]].into_iter()
            .find_map(|item| match &item[*key] {
                Value::String(text) if !text.trim().is_empty() => Some(text.trim().to_owned()),
                Value::Number(num) => Some(num.to_string()),
                _=>None,
            }));
        let subject = field(&["title","subject"]);
        let body:String = field(&["body","message","content"]).unwrap_or_default().chars().take(2048).collect();
        if subject.is_none() && body.is_empty() {return false}
        let title:String = subject.unwrap_or_else(||self.name.clone()).chars().take(200).collect();
        let link:String = if self.links {
            field(&["notification_click_url","url","clickUrl","link","openUrl","open_url","click_url","deepLink","deep_link"])
                .unwrap_or_else(||self.default_link.clone()).chars().take(4096).collect()
        } else {String::new()};
        let id = field(&["messageId","message_id","id"]).map(|s|s.chars().take(256).collect::<String>());
        let content = format!("{title}\0{body}");
        let key = id.as_ref().map(|id|format!("id/{id}")).unwrap_or_else(||format!("{content}\0{link}"));
        let Ok(mut seen) = self.seen.lock() else {return false};
        if unread && seen.detail.is_some_and(|time|time.elapsed().as_secs()<5) {return true}
        if seen.entries.iter().any(|(k,text,when)| {
            k==&key && (polling || id.is_some() || when.elapsed().as_secs()<30)
                || id.is_none() && text==&content && when.elapsed().as_secs()<4
        }) {return true}
        let digest=offline::hash(&key);
        let durable=polling || id.is_some();
        let mut history=VecDeque::<String>::new();
        let mut recent=json!({});
        let now=SystemTime::now().duration_since(UNIX_EPOCH).unwrap_or_default().as_secs();
        let fingerprint=offline::hash(&content);
        let mut guard=None;
        if let Some(path)=&self.receipts {
            let file=std::fs::File::options().read(true).write(true).create(true).truncate(false)
                .open(path.with_file_name("delivery.lock"));
            let Ok(handle)=file else {return false;};
            if handle.lock().is_err() {return false;}
            guard=Some(handle);
            if let Ok(bytes)=std::fs::read(path.with_file_name("recent.json")) {
                if let Ok(Value::Object(mut entries))=serde_json::from_slice::<Value>(&bytes) {
                    entries.retain(|_,v|v.as_u64().is_some_and(|time|now.saturating_sub(time)<5));
                    if unread && entries.contains_key("detail") || id.is_none() && entries.contains_key(&fingerprint) {return true;}
                    if entries.len()<256 {recent=Value::Object(entries);}
                }
            }
            if let Ok(bytes)=std::fs::read(path) {
                history=serde_json::from_slice(&bytes).unwrap_or_default();
            }
            if history.contains(&digest) {return true;}
        }
        let click = json!({"url":link,"event":field(&["event"])});
        if !self.display(title,body,click) {return false}
        self.sent.fetch_add(1,Ordering::Relaxed);
        if let Some(path)=&self.receipts {
            recent[&fingerprint]=json!(now);
            if !unread {recent["detail"]=json!(now);}
            if offline::write(&path.with_file_name("recent.json"),&recent).is_err() {eprintln!("Notification receipt unavailable");}
            if durable {
                history.push_back(digest);
                while history.len()>256 {history.pop_front();}
                if offline::write(path,&json!(history)).is_err() {eprintln!("Notification history unavailable");}
            }
        }
        drop(guard);
        if !unread {seen.detail=Some(Instant::now());}
        if seen.entries.len()>=256 {seen.entries.pop_front();}
        seen.entries.push_back((key,content,Instant::now()));
        true
    }

    fn display(&self,title:String,body:String,click:Value)->bool {
        static ACTIVE:AtomicUsize = AtomicUsize::new(0);
        if ACTIVE.fetch_add(1,Ordering::Relaxed)>=12 {
            ACTIVE.fetch_sub(1,Ordering::Relaxed);
            return false
        }
        let name = self.name.clone();
        let sound = self.sound;
        let queue = self.clicks.clone();
        let window = self.window.clone();
        let scheduled=self.scheduled || self.companion;
        let mut note = Notification::new();
        note.appname(&name).summary(&title).body(&body).timeout(10000);
        #[cfg(target_os="linux")]
        {
            note.action("default","").hint(notify_rust::Hint::SuppressSound(!sound));
        }
        #[cfg(target_os="macos")]
        if sound {note.sound_name("default");}
        #[cfg(target_os="windows")]
        if sound {note.sound_name("Default");}
        let Ok(handle)=note.show() else {
            ACTIVE.fetch_sub(1,Ordering::Relaxed);
            return false
        };
        thread::spawn(move || {
            let response=handle.wait_for_response(move |event:&NotificationResponse| {
                if event.is_default_action() {
                    if scheduled {
                        if let Ok(exe)=std::env::current_exe() {
                            let mut command=std::process::Command::new(exe);
                            command.arg("--webtoapp-notification-click");
                            if let Some(link)=click["url"].as_str() {command.arg(link);}
                            if command.spawn().is_err() {eprintln!("Notification launch failed");}
                        }
                        return;
                    }
                    if let Ok(mut entries)=queue.lock() {
                        if entries.len()>=16 {entries.pop_front();}
                        entries.push_back(click.clone());
                    }
                    if let Some(main) = window.get() {
                        let _ = main.show();
                        let _ = main.unminimize();
                        let _ = main.set_focus();
                        let _ = main.eval("window.dispatchEvent(new Event('wta-notification-click'))");
                    }
                }
            });
            if response.is_err() {eprintln!("Notification action failed");}
            ACTIVE.fetch_sub(1,Ordering::Relaxed);
        });
        true
    }
}

struct PublicFeed {
    rows:Vec<Value>,
    bundled:bool,
    validators:Value,
}

fn feed_rows(client:&Client, url:&Url, page:bool, validators:&Value) -> Result<Option<PublicFeed>> {
    let accept=if page {"text/html"} else {"application/json, application/feed+json, application/atom+xml, application/rss+xml"};
    let mut request=client.get(url.clone()).header("accept",accept);
    if let Some(tag)=validators["etag"].as_str() {request=request.header("If-None-Match",tag);}
    if let Some(time)=validators["modified"].as_str() {request=request.header("If-Modified-Since",time);}
    let response=request.send()?.error_for_status()?;
    if response.status().as_u16()==304 && validators.is_object() {return Ok(None);}
    if !response.status().is_success() {return Err("Invalid subscription response".into());}
    let header=|name:&str|response.headers().get(name).and_then(|v|v.to_str().ok())
        .filter(|v|v.len()<=512).map(str::to_owned);
    let validators=json!({"etag":header("etag"),"modified":header("last-modified")});
    let bundled=!page && url.path()=="/.well-known/webtoapp-notifications.json" &&
        response.headers().get("x-webtoapp-push").and_then(|v|v.to_str().ok())==Some("webtoapp-push/1");
    let mut raw=String::new();
    response.take(1048577).read_to_string(&mut raw)?;
    if raw.len()>1048576 {return Err("Notification feed too large".into());}
    let rows=if page {feed::articles(url,&raw)?} else {feed::parse(url,&raw)?};
    Ok(Some(PublicFeed{rows,bundled,validators}))
}

pub fn probe_feed(project:&Project,url:&Url,page:bool)->Result<bool> {
    let client=client(project.proxy.as_ref())?;
    Ok(feed_rows(&client,url,page,&Value::Null)?.ok_or("Missing subscription")?.bundled)
}

pub fn once(project:&mut Project, source:Option<Url>,page:bool) -> Result<()> {
    let mut hub=Hub::new(project);
    hub.scheduled=true;
    let hub=Arc::new(hub);
    let proxy=project.proxy.clone();
    let client=client(proxy.as_ref())?;
    if let Some(url)=source {
        let path=offline::folder(&project.identifier)?.join("snapshot.json");
        let source_id=if page {offline::hash(&format!("page:{url}"))} else {offline::hash(url.as_str())};
        let snapshot:Value=if path.try_exists()? {serde_json::from_slice(&std::fs::read(&path)?)?} else {Value::Null};
        let known=snapshot["source"]==source_id;
        let cached=if known {&snapshot["validators"]} else {&Value::Null};
        let Some(PublicFeed{rows,mut validators,..})=feed_rows(&client,&url,page,cached)? else {return Ok(())};
        let mut history:VecDeque<String>=if known {serde_json::from_value(snapshot["seen"].clone())?} else {VecDeque::new()};
        for (index,row) in rows.iter().enumerate().rev() {
            let id=offline::hash(row["id"].as_str().unwrap_or_default());
            if history.contains(&id) {continue;}
            if known && index<5 && !hub.send(row,true,false) {validators=Value::Null;continue;}
            history.push_back(id);
        }
        while history.len()>256 {history.pop_front();}
        offline::write(&path,&json!({"source":source_id,"seen":history,"validators":validators}))?;
    } else {
        let config=project.push.take().ok_or("Missing notification endpoint")?;
        validate(project,&config)?;
        let realtime=config.socket && config.fallback.is_none();
        let device=if realtime {
            let path=dirs::data_local_dir().ok_or("Missing data folder")?.join(&project.identifier).join("push");
            remote::device_id(&path).ok_or("Missing notification identity")?
        } else {String::new()};
        let mut channel=Channel{config,client,proxy,name:project.name.clone(),device,hub:hub.clone()};
        if realtime {channel.listen()?;} else {channel.poll()?;}
    }
    if hub.sent.load(Ordering::Relaxed)>0 {thread::sleep(Duration::from_secs(12));}
    Ok(())
}

impl Channel {
    fn events(&self) -> Result<()> {
        use std::io::{BufReader,BufRead};
        let url=&self.config.url;
        let key=offline::hash(url.as_str());
        let checkpoint=self.hub.receipts.as_ref().map(|path|path.with_file_name("events.json"));
        let mut request=self.client.get(url.clone())
            .headers(headers(&self.config.headers,&self.config.token)?)
            .header("Accept","text/event-stream")
            .header("Cache-Control","no-cache")
            .timeout(Duration::from_secs(if self.hub.scheduled {20} else {95}));
        if let Some(path)=&checkpoint {
            if path.try_exists()? {
                let state:Value=serde_json::from_slice(&std::fs::read(path)?)?;
                if state["source"]==key {
                    if let Some(cursor)=state["id"].as_str().filter(|id|!id.is_empty()) {
                        request=request.header("Last-Event-ID",cursor);
                    }
                }
            }
        }
        let response=request.send()?.error_for_status()?;
        let kind=response.headers().get("content-type").and_then(|h|h.to_str().ok()).unwrap_or_default();
        if !kind.split(';').next().unwrap_or("").trim().eq_ignore_ascii_case("text/event-stream") {
            return Err("Expected an event stream".into());
        }
        if self.config.fallback.is_some() && self.hub.should_recover() && self.poll().is_err() {
            eprintln!("Notification catch-up failed");
        }
        let began=Instant::now();
        let mut input=BufReader::new(response);
        let mut data=String::new();
        let mut event=String::new();
        let mut id=None::<String>;
        let mut line=String::new();
        loop {
            if self.hub.scheduled && began.elapsed().as_secs()>=20 {return Ok(());}
            line.clear();
            let length=input.by_ref().take(65538).read_line(&mut line)?;
            if length==0 {return Ok(());}
            if length>65537 {return Err("Event line too long".into());}
            let text=line.trim_end_matches(['\n','\r']).trim_start_matches('\u{feff}');
            if text.is_empty() {
                if !data.is_empty() && !matches!(event.as_str(),"ping"|"heartbeat"|"keepalive") {
                    data.pop();
                    let mut row=if data.trim_start().starts_with(['{','[']) {
                        serde_json::from_str(&data)?
                    } else {json!({"body":data})};
                    if let Some(cursor)=&id {
                        if row.is_object() && row["id"].is_null() {row["id"]=json!(cursor);}
                    }
                    if !self.hub.deliver(row,false) {return Err("Notification not accepted".into());}
                }
                if let (Some(path),Some(cursor))=(&checkpoint,id.take()) {
                    offline::write(path,&json!({"source":key,"id":cursor}))?;
                }
                event.clear();
                data.clear();
                continue;
            }
            let (field,raw)=text.split_once(':').unwrap_or((text,""));
            let value=raw.strip_prefix(' ').unwrap_or(raw);
            match field {
                "id" if value.len()<=512 && value.bytes().all(|b|(32..=126).contains(&b))=>id=Some(value.to_owned()),
                "event"=>event=value.to_ascii_lowercase(),
                "data"=>{
                    if data.len()+value.len()>=1048576 {return Err("Event too large".into());}
                    data.push_str(value);
                    data.push('\n');
                }
                _=>()
            }
        }
    }
}
