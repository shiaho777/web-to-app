use base64::{engine::general_purpose::STANDARD, Engine};
use p12_keystore::{KeyStore, KeyStoreEntry, Pkcs12ImportPolicy};
use rustls::{
    client::ResolvesClientCert,
    pki_types::{CertificateDer, PrivatePkcs8KeyDer},
    sign::CertifiedKey,
    SignatureScheme,
};
use std::{
    sync::{
        atomic::{AtomicBool, AtomicU64, Ordering},
        Arc, Mutex, OnceLock,
    },
    time::Duration,
};
use tauri::{Manager, WebviewUrl, WebviewWindow, WebviewWindowBuilder};

pub const PATH: &str = "__webtoapp_client_identity.html";

pub struct Blank;
impl<R: tauri::Runtime> tauri::Assets<R> for Blank {
    fn get(&self, key: &tauri::utils::assets::AssetKey) -> Option<std::borrow::Cow<'_, [u8]>> {
        (key.as_ref().trim_start_matches('/') == PATH).then(|| std::borrow::Cow::Owned(Vec::new()))
    }
    fn iter(&self) -> Box<tauri::utils::assets::AssetsIter<'_>> {
        Box::new(std::iter::empty())
    }
    fn csp_hashes(
        &self,
        _: &tauri::utils::assets::AssetKey,
    ) -> Box<dyn Iterator<Item = tauri::utils::assets::CspHash<'_>> + '_> {
        Box::new(std::iter::empty())
    }
}
use tokio::sync::oneshot;
use zeroize::Zeroizing;

type Key = Arc<CertifiedKey>;
#[derive(Clone, Default)]
struct Challenge {
    issuers: Vec<Vec<u8>>,
    schemes: Vec<SignatureScheme>,
}

struct Pending {
    challenge: Challenge,
    candidates: Vec<crate::system_identity::Candidate>,
    label: String,
    response: oneshot::Sender<Option<Key>>,
}

static NEXT: AtomicU64 = AtomicU64::new(1);
static PENDING: Mutex<Option<Pending>> = Mutex::new(None);
static APP: OnceLock<(tauri::AppHandle, Vec<String>)> = OnceLock::new();

pub fn register(
    app: &tauri::App,
    labels: &serde_json::Value,
) -> Result<(), Box<dyn std::error::Error>> {
    if labels.is_null() {
        return Ok(());
    }
    let labels: Vec<String> = serde_json::from_value(labels.clone())?;
    if !matches!(labels.len(), 5 | 9) {
        return Err("Invalid client certificate labels".into());
    }
    app.add_capability(
        tauri::ipc::CapabilityBuilder::new("desktop-certificate")
            .window("client-identity-*")
            .permission("allow-client-identity"),
    )?;
    APP.set((app.handle().clone(), labels))
        .map_err(|_| "Duplicate client certificate handler")?;
    Ok(())
}

fn parse(data: String, password: String) -> Result<Key, ()> {
    let data = Zeroizing::new(data);
    let password = Zeroizing::new(password);
    if data.len() > 2796204 || password.len() > 4096 {
        return Err(());
    }
    let bytes = Zeroizing::new(STANDARD.decode(data.as_bytes()).map_err(|_| ())?);
    let store =
        KeyStore::from_pkcs12(&bytes, &password, Pkcs12ImportPolicy::Strict).map_err(|_| ())?;
    if store
        .entries()
        .filter(|(_, value)| matches!(value, KeyStoreEntry::PrivateKeyChain(_)))
        .count()
        != 1
    {
        return Err(());
    }
    let (_, chain) = store.private_key_chain().ok_or(())?;
    let certs = chain
        .certs()
        .iter()
        .map(|c| CertificateDer::from(c.as_der().to_vec()))
        .collect();
    let private = PrivatePkcs8KeyDer::from(chain.key().as_der().to_vec());
    let key = CertifiedKey::from_der(
        certs,
        private.into(),
        &rustls::crypto::ring::default_provider(),
    )
    .map_err(|_| ())?;
    key.keys_match().map_err(|_| ())?;
    Ok(Arc::new(key))
}

fn finish(label: &str, key: Option<Key>) {
    if let Ok(mut slot) = PENDING.lock() {
        if let Some(item) = slot.take_if(|item| item.label == label) {
            let _ = item.response.send(key);
        }
    }
}

#[tauri::command]
pub async fn choose_client_identity(
    window: WebviewWindow,
    data: Option<String>,
    password: String,
) -> Result<(), ()> {
    if !PENDING
        .lock()
        .map_err(|_| ())?
        .as_ref()
        .is_some_and(|item| item.label == window.label())
    {
        return Err(());
    }
    let key = match data {
        Some(data) => Some(
            tauri::async_runtime::spawn_blocking(move || parse(data, password))
                .await
                .map_err(|_| ())??,
        ),
        None => None,
    };
    finish(window.label(), key);
    Ok(())
}

fn with_pending<T>(label: &str, f: impl FnOnce(&mut Pending) -> T) -> Result<T, ()> {
    PENDING
        .lock()
        .map_err(|_| ())?
        .as_mut()
        .filter(|p| p.label == label)
        .map(f)
        .ok_or(())
}

#[tauri::command]
pub async fn list_client_identities(window: WebviewWindow) -> Result<Vec<(String, bool)>, ()> {
    let challenge = with_pending(window.label(), |p| p.challenge.clone())?;
    let candidates = tauri::async_runtime::spawn_blocking(move || {
        crate::system_identity::available(&challenge.issuers, &challenge.schemes)
    })
    .await
    .map_err(|_| ())??;
    with_pending(window.label(), |p| {
        p.candidates = candidates;
        p.candidates
            .iter()
            .map(|item| (item.label.clone(), item.pin))
            .collect()
    })
}

#[tauri::command]
pub async fn choose_system_identity(
    window: WebviewWindow,
    index: usize,
    pin: String,
) -> Result<(), ()> {
    let pin = Zeroizing::new(pin);
    if pin.len() > 1024 {
        return Err(());
    }
    let item = with_pending(window.label(), |p| {
        std::mem::take(&mut p.candidates).into_iter().nth(index)
    })?
    .ok_or(())?;
    let key = tauri::async_runtime::spawn_blocking(move || item.acquire(pin))
        .await
        .map_err(|_| ())??;
    finish(window.label(), Some(key));
    Ok(())
}

struct Dialog(String);

impl Drop for Dialog {
    fn drop(&mut self) {
        finish(&self.0, None);
        if let Some((app, _)) = APP.get() {
            if let Some(window) = app.get_webview_window(&self.0) {
                let _ = window.destroy();
            }
        }
    }
}

async fn prompt(origin: &str, challenge: Challenge) -> Option<Key> {
    static DIALOG: tokio::sync::Mutex<()> = tokio::sync::Mutex::const_new(());
    let _guard = DIALOG.lock().await;
    let (app, labels) = APP.get()?;
    let label = format!("client-identity-{}", NEXT.fetch_add(1, Ordering::Relaxed));
    let mut model = labels.clone();
    model.insert(0, origin.into());
    let html = include_str!("client-identity.html").replace(
        "__MODEL__",
        &serde_json::to_string(&model).ok()?.replace('<', "\\u003c"),
    );
    let (tx, rx) = oneshot::channel();
    *PENDING.lock().ok()? = Some(Pending {
        label: label.clone(),
        response: tx,
        challenge,
        candidates: Vec::new(),
    });
    let _dialog = Dialog(label.clone());
    let id = label;
    let show = app.run_on_main_thread(move || {
        if !PENDING
            .lock()
            .is_ok_and(|slot| slot.as_ref().is_some_and(|item| item.label == id))
        {
            return;
        }
        let builder = WebviewWindowBuilder::new(app, &id, WebviewUrl::App(PATH.into()))
            .title(format!("WebToApp · {}", labels[0]))
            .inner_size(560., 490.)
            .center()
            .incognito(true)
            .disable_drag_drop_handler()
            .on_navigation(|url| {
                matches!(
                    (url.scheme(), url.host_str()),
                    ("tauri", Some("localhost")) | ("http", Some("tauri.localhost"))
                ) && url.path().trim_start_matches('/') == PATH
            })
            .on_new_window(|_, _| tauri::webview::NewWindowResponse::Deny)
            .on_web_resource_request(move |_, response| {
                *response.body_mut() = std::borrow::Cow::Owned(html.as_bytes().to_vec());
                response
                    .headers_mut()
                    .insert("content-type", "text/html; charset=utf-8".parse().unwrap());
                response
                    .headers_mut()
                    .insert("cache-control", "no-store".parse().unwrap());
            });
        #[cfg(windows)]
        let Ok(profile) = tempfile::Builder::new().prefix("webtoapp-cert-").tempdir() else {
            finish(&id, None);
            return;
        };
        #[cfg(windows)]
        let builder = builder.data_directory(profile.path().to_owned());
        match builder.build() {
            Ok(window) => window.on_window_event(move |event| {
                #[cfg(windows)]
                let _retain = &profile;
                if matches!(event, tauri::WindowEvent::Destroyed) {
                    finish(&id, None);
                }
            }),
            Err(_) => finish(&id, None),
        }
    });
    if show.is_err() {
        return None;
    }
    tokio::time::timeout(Duration::from_secs(180), rx)
        .await
        .ok()
        .and_then(Result::ok)
        .flatten()
}

#[derive(Default)]
pub struct Identity {
    requested: AtomicBool,
    challenge: Mutex<Challenge>,
    selected: OnceLock<Option<Key>>,
}

impl std::fmt::Debug for Identity {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.write_str("ClientIdentity")
    }
}

impl Identity {
    pub fn chosen(&self) -> bool {
        self.selected.get().is_some_and(Option::is_some)
    }
    pub async fn retry(&self, origin: &str) -> bool {
        if self.selected.get().is_some() || !self.requested.load(Ordering::Acquire) {
            return false;
        }
        let Ok(challenge) = self.challenge.lock().map(|c| c.clone()) else {
            return false;
        };
        let choice = prompt(origin, challenge).await;
        let present = choice.is_some();
        let _ = self.selected.set(choice);
        present
    }
}

impl ResolvesClientCert for Identity {
    fn resolve(&self, hints: &[&[u8]], schemes: &[SignatureScheme]) -> Option<Key> {
        if self.selected.get().is_none() {
            *self.challenge.lock().ok()? = Challenge {
                issuers: hints.iter().take(256).map(|h| h.to_vec()).collect(),
                schemes: schemes.to_vec(),
            };
            self.requested.store(true, Ordering::Release);
        }
        let key = self.selected.get()?.as_ref()?;
        key.key.choose_scheme(schemes)?;
        Some(key.clone())
    }
    fn has_certs(&self) -> bool {
        self.selected.get().is_none_or(Option::is_some)
    }
}
