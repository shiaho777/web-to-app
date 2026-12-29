use aes_gcm::{
    aead::{Aead, Payload},
    Aes256Gcm, KeyInit, Nonce,
};
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::{
    borrow::Cow,
    error::Error,
    fs,
    io::Write,
    path::Path,
    process::{Command, Stdio},
    time::{SystemTime, UNIX_EPOCH},
};
use tauri::{
    utils::assets::{AssetKey, AssetsIter, CspHash},
    Assets, Manager, Runtime, WebviewUrl, WebviewWindowBuilder,
};
use zeroize::Zeroizing;

pub type Key = Zeroizing<[u8; 32]>;

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct Envelope {
    id: String,
    name: String,
    password: bool,
    activation: bool,
    remember: bool,
    remote: bool,
    salt: String,
    slots: Vec<String>,
    labels: Vec<String>,
}

#[derive(Deserialize)]
struct Grant {
    key: String,
    token: String,
    expires: Option<u64>,
    duration: Option<u64>,
    limit: Option<u64>,
    remote: Option<super::remote::Remote>,
}

#[derive(Deserialize, Serialize)]
struct Usage {
    first: u64,
    count: u64,
}

pub fn open(key: &Key, name: &str, bytes: &[u8]) -> Option<Vec<u8>> {
    if bytes.len() < 28 {
        return None;
    }
    let cipher = Aes256Gcm::new_from_slice(&key[..]).ok()?;
    cipher
        .decrypt(
            Nonce::from_slice(&bytes[..12]),
            Payload {
                msg: &bytes[12..],
                aad: name.as_bytes(),
            },
        )
        .ok()
}

fn key(value: &str) -> Option<Key> {
    let mut secret = Key::default();
    hex::decode_to_slice(value, &mut secret[..]).ok()?;
    Some(secret)
}

fn store(dir: &Path, name: &str, contents: &[u8]) -> std::io::Result<()> {
    let mut file = tempfile::NamedTempFile::new_in(dir)?;
    file.write_all(contents)?;
    file.as_file().sync_all()?;
    file.persist(dir.join(name))?;
    Ok(())
}

impl Envelope {
    fn identity(&self) -> String {
        format!(
            "WTA9|{}|{}|{}|{}|{}|{}",
            self.id, self.salt, self.password, self.activation, self.remember, self.remote
        )
    }

    fn folder(&self) -> Option<std::path::PathBuf> {
        Some(dirs::data_local_dir()?.join(&self.id).join("licenses"))
    }

    fn grant(&self, pass: &Key, save: bool, code: &str) -> Option<(Key, Option<String>)> {
        let name = self.identity();
        let grant: Grant = self.slots.iter().find_map(|slot| {
            let decoded = hex::decode(slot).ok()?;
            let data = Zeroizing::new(open(pass, &name, &decoded)?);
            serde_json::from_slice(&data).ok()
        })?;
        let content = key(&grant.key)?;
        if self.remote {
            if !self.activation || self.remember || code.is_empty() {
                return None;
            }
            let delivered = grant.remote?.verify(&self.folder()?, code)?;
            return Some((content, delivered));
        }
        if grant.remote.is_some() {
            return None;
        }
        if !self.activation {
            return Some((content, None));
        }
        let dir = self.folder()?;
        fs::create_dir_all(&dir).ok()?;
        let token = hex::encode(Sha256::digest(grant.token.as_bytes()));
        let lock = fs::File::options()
            .create(true)
            .truncate(false)
            .write(true)
            .open(dir.join("state.lock"))
            .ok()?;
        lock.lock().ok()?;
        let now: u64 = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .ok()?
            .as_millis()
            .try_into()
            .ok()?;
        let mut usage: Usage = match fs::read(dir.join(&token)) {
            Ok(bytes) => serde_json::from_slice(&bytes).ok()?,
            Err(e) if e.kind() == std::io::ErrorKind::NotFound => Usage {
                first: now,
                count: 0,
            },
            Err(_) => return None,
        };
        if now < usage.first
            || grant.expires.is_some_and(|t| now > t)
            || grant.duration.is_some_and(|t| now - usage.first >= t)
            || grant.limit.is_some_and(|n| usage.count >= n)
        {
            return None;
        }
        usage.count = usage.count.checked_add(1)?;
        store(&dir, &token, &serde_json::to_vec(&usage).ok()?).ok()?;
        if save && self.remember && !self.password {
            store(&dir, &self.salt, &pass[..]).ok()?;
        }
        Some((content, None))
    }
}

pub(crate) struct Page(pub(crate) String);
impl<R: Runtime> Assets<R> for Page {
    fn get(&self, key: &AssetKey) -> Option<Cow<'_, [u8]>> {
        (key.as_ref().trim_start_matches('/') == "index.html")
            .then(|| Cow::Borrowed(self.0.as_bytes()))
    }
    fn iter(&self) -> Box<AssetsIter<'_>> {
        Box::new(std::iter::empty())
    }
    fn csp_hashes(&self, _: &AssetKey) -> Box<dyn Iterator<Item = CspHash<'_>> + '_> {
        Box::new(std::iter::empty())
    }
}

#[tauri::command]
async fn unlock(app: tauri::AppHandle, password: String, code: String) -> Result<(), ()> {
    tauri::async_runtime::spawn_blocking(move || unlock_sync(app, password, code))
        .await
        .map_err(|_| ())?
}

fn unlock_sync(app: tauri::AppHandle, password: String, code: String) -> Result<(), ()> {
    let lock = app.state::<Envelope>();
    if password.len() > 2048
        || code.len() > 1024
        || lock.activation == code.trim().is_empty()
        || lock.password == password.is_empty()
    {
        return Err(());
    }
    let secret = Zeroizing::new(format!(
        "{}\0{}",
        password,
        if lock.remote { "" } else { code.trim() }
    ));
    let mut pass = Key::default();
    pbkdf2::pbkdf2_hmac::<Sha256>(
        secret.as_bytes(),
        &hex::decode(&lock.salt).map_err(|_| ())?,
        600000,
        &mut pass[..],
    );
    let (content, delivered) = lock.grant(&pass, true, code.trim()).ok_or(())?;
    let mut out = std::io::stdout().lock();
    out.write_all(&content[..]).map_err(|_| ())?;
    if let Some(url) = delivered {
        out.write_all(url.as_bytes()).map_err(|_| ())?;
    }
    out.flush().map_err(|_| ())?;
    app.exit(0);
    Ok(())
}

fn prompt(lock: Envelope) -> Result<(), Box<dyn Error>> {
    let mut ctx = tauri::generate_context!();
    ctx.config_mut().identifier = lock.id.clone();
    ctx.package_info_mut().name = lock.name.clone();
    let display = serde_json::json!({"labels":lock.labels,"name":lock.name,"password":lock.password,"activation":lock.activation});
    let html = include_str!("access.html")
        .replace("__MODEL__", &display.to_string().replace('<', "\\u003c"));
    ctx.set_assets(Box::new(Page(html)));
    let title = lock.name.clone();
    tauri::Builder::default()
        .manage(lock)
        .invoke_handler(tauri::generate_handler![unlock])
        .setup(move |app| {
            app.add_capability(
                tauri::ipc::CapabilityBuilder::new("desktop-unlock")
                    .window("access")
                    .permission("allow-unlock"),
            )?;
            let _window =
                WebviewWindowBuilder::new(app, "access", WebviewUrl::App("index.html".into()))
                    .inner_size(456., 480.)
                    .center()
                    .title(format!("{title} — WebToApp"))
                    .incognito(true)
                    .resizable(false)
                    .build()?;
            Ok(())
        })
        .run(ctx)?;
    Ok(())
}

pub fn read(root: &Path) -> Result<Option<(Vec<u8>, Option<Key>)>, Box<dyn Error>> {
    let gate = root.join("access.json");
    let child = std::env::args_os()
        .nth(1)
        .is_some_and(|s| s == "--webtoapp-access");
    if !gate.try_exists()? {
        if child {
            return Err("Missing protected project".into());
        }
        return Ok(Some((fs::read(root.join("config.json"))?, None)));
    }
    let lock: Envelope = serde_json::from_slice(&fs::read(gate)?)?;
    if !lock
        .id
        .split('.')
        .all(|p| !p.is_empty() && p.bytes().all(|c| c.is_ascii_alphanumeric() || c == b'-'))
        || !lock.id.contains('.')
        || hex::decode(&lock.salt)?.len() != 16
        || (!lock.activation && !lock.password)
        || lock.slots.is_empty()
    {
        return Err("Invalid project envelope".into());
    }
    if child {
        prompt(lock)?;
        return Ok(None);
    }
    let saved = if lock.remember && lock.activation && !lock.password {
        lock.folder()
            .and_then(|dir| fs::read(dir.join(&lock.salt)).ok())
            .and_then(|v| v.try_into().ok())
            .and_then(|v| lock.grant(&Zeroizing::new(v), false, ""))
    } else {
        None
    };
    let (secret, delivered) = if let Some(v) = saved {
        v
    } else {
        let result = Command::new(std::env::current_exe()?)
            .arg("--webtoapp-access")
            .stdin(Stdio::null())
            .stderr(Stdio::inherit())
            .output()?;
        if !result.status.success() {
            return Err("Access prompt failed".into());
        }
        if result.stdout.is_empty() {
            return Ok(None);
        }
        let buf = Zeroizing::new(result.stdout);
        if buf.len() < 32 || (buf.len() > 32 && !lock.remote) {
            return Err("Invalid unlock response".into());
        }
        let key = Key::new(buf[..32].try_into()?);
        let delivered = if buf.len() == 32 {
            None
        } else {
            Some(std::str::from_utf8(&buf[32..])?.to_owned())
        };
        (key, delivered)
    };
    let config = open(&secret, "config.json", &fs::read(root.join("project.wta"))?)
        .ok_or("Protected configuration is damaged")?;
    if let Some(url) = delivered {
        let mut value: serde_json::Value = serde_json::from_slice(&config)?;
        value["url"] = serde_json::Value::String(url);
        return Ok(Some((serde_json::to_vec(&value)?, Some(secret))));
    }
    Ok(Some((config, Some(secret))))
}
