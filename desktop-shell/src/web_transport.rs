use super::{client_identity::Identity, http3};
use super::{route::Router, static_pack::Pack, Project};
use base64::{engine::general_purpose::STANDARD, Engine};
use http_body_util::{combinators::UnsyncBoxBody, BodyExt, Full};
use hyper::{
    body::{Bytes, Incoming},
    header::{HeaderMap, HeaderValue, HOST},
    Method, Request, Response,
};
use hyper_util::rt::{TokioExecutor, TokioIo};
use rustls::{
    pki_types::{CertificateDer, PrivatePkcs8KeyDer, ServerName},
    ClientConfig, RootCertStore, ServerConfig,
};
use std::{
    collections::{HashMap, HashSet},
    error::Error,
    io::{self, Write},
    net::TcpStream,
    sync::{Arc, LazyLock, Mutex},
    time::{Duration, Instant},
};
use tokio::{net::TcpStream as Socket, time::timeout};
use tokio_rustls::{TlsAcceptor, TlsConnector};
use url::{Position, Url};

pub(crate) type Body = UnsyncBoxBody<Bytes, Failure>;
pub(crate) type Failure = Box<dyn Error + Send + Sync>;

struct Asset(Arc<Vec<u8>>);

impl AsRef<[u8]> for Asset {
    fn as_ref(&self) -> &[u8] {
        self.0.as_slice()
    }
}

struct LocalIdentity {
    der: CertificateDer<'static>,
    config: Arc<ServerConfig>,
    created: Instant,
}

static IDENTITIES: LazyLock<Mutex<HashMap<String, LocalIdentity>>> =
    LazyLock::new(Default::default);

fn invalid() -> io::Error {
    io::ErrorKind::InvalidData.into()
}

fn host(url: &Url) -> io::Result<&str> {
    url.host_str()
        .map(|s| s.trim_matches(['[', ']']))
        .ok_or_else(invalid)
}

#[cfg(not(target_os = "linux"))]
pub fn session_certificate(name: &str, der: &[u8]) -> bool {
    let name = name.trim_matches(['[', ']']).to_ascii_lowercase();
    IDENTITIES.lock().is_ok_and(|items| {
        items
            .get(&name)
            .is_some_and(|item| item.der.as_ref() == der)
    })
}

#[cfg(target_os = "macos")]
#[no_mangle]
unsafe extern "C" fn wta_session_certificate(
    name: *const std::ffi::c_char,
    der: *const u8,
    len: usize,
) -> bool {
    if name.is_null() || der.is_null() || len > 65536 {
        return false;
    }
    std::ffi::CStr::from_ptr(name)
        .to_str()
        .is_ok_and(|name| session_certificate(name, std::slice::from_raw_parts(der, len)))
}

#[cfg(target_os = "linux")]
thread_local! {
    static CONTEXTS:std::cell::RefCell<Vec<gtk::glib::WeakRef<webkit2gtk::WebContext>>>=Default::default();
}

#[cfg(target_os = "linux")]
pub fn register(context: webkit2gtk::WebContext) {
    use gtk::prelude::ObjectExt;
    CONTEXTS.with(|list| {
        let mut list = list.borrow_mut();
        list.retain(|item| item.upgrade().is_some());
        if !list
            .iter()
            .any(|item| item.upgrade().as_ref() == Some(&context))
        {
            list.push(context.downgrade());
        }
    })
}

#[cfg(target_os = "linux")]
fn prepare_webkit(name: String, der: &[u8]) -> io::Result<()> {
    use webkit2gtk::{gio::TlsCertificate, WebContextExt};
    let pem = format!(
        "-----BEGIN CERTIFICATE-----\n{}\n-----END CERTIFICATE-----\n",
        STANDARD.encode(der)
    );
    let (sender, receiver) = std::sync::mpsc::sync_channel(1);
    gtk::glib::idle_add_once(move || {
        let mut ready = false;
        if let Ok(cert) = TlsCertificate::from_pem(&pem) {
            CONTEXTS.with(|list| {
                for context in list.borrow().iter().filter_map(|r| r.upgrade()) {
                    context.allow_tls_certificate_for_host(&cert, &name);
                    ready = true;
                }
            });
        }
        let _ = sender.send(ready);
    });
    if receiver.recv_timeout(Duration::from_secs(8)) == Ok(true) {
        Ok(())
    } else {
        Err(invalid())
    }
}

fn local_identity(name: &str) -> Result<LocalIdentity, Failure> {
    use rcgen::{CertificateParams, DnType, ExtendedKeyUsagePurpose, KeyPair};
    if name.contains('*') || name.len() > 253 {
        return Err(invalid().into());
    }
    ServerName::try_from(name)?;
    let key = KeyPair::generate()?;
    let mut params = CertificateParams::new(vec![name.to_owned()])?;
    params.distinguished_name = rcgen::DistinguishedName::new();
    params
        .distinguished_name
        .push(DnType::CommonName, "WebToApp local session");
    let now = time::OffsetDateTime::now_utc();
    params.not_before = now - time::Duration::minutes(5);
    params.not_after = now + time::Duration::days(1);
    params.extended_key_usages = vec![ExtendedKeyUsagePurpose::ServerAuth];
    #[cfg(target_os = "macos")]
    let der = super::mac_network::issue(params, &key)?.der().clone();
    #[cfg(not(target_os = "macos"))]
    let der = params.self_signed(&key)?.der().clone();
    let mut config =
        ServerConfig::builder_with_provider(Arc::new(rustls::crypto::ring::default_provider()))
            .with_safe_default_protocol_versions()?
            .with_no_client_auth()
            .with_single_cert(
                vec![der.clone()],
                PrivatePkcs8KeyDer::from(key.serialize_der()).into(),
            )?;
    config.alpn_protocols = vec![b"h2".to_vec(), b"http/1.1".to_vec()];
    Ok(LocalIdentity {
        der,
        config: Arc::new(config),
        created: Instant::now(),
    })
}

fn acceptor(name: &str) -> io::Result<TlsAcceptor> {
    let mut items = IDENTITIES.lock().map_err(|_| invalid())?;
    items.retain(|_, value| value.created.elapsed() < Duration::from_secs(82800));
    if !items.contains_key(name) {
        if items.len() >= 1024 {
            return Err(invalid());
        }
        items.insert(
            name.to_owned(),
            local_identity(name).map_err(|_| invalid())?,
        );
    }
    let item = items.get(name).ok_or_else(invalid)?;
    let config = item.config.clone();
    #[cfg(target_os = "linux")]
    let der = item.der.clone();
    drop(items);
    #[cfg(target_os = "linux")]
    prepare_webkit(name.to_owned(), der.as_ref())?;
    Ok(TlsAcceptor::from(config))
}

pub fn native_assets() -> bool {
    !cfg!(windows)
}

#[cfg(target_os = "macos")]
pub fn public_proxy() -> bool {
    extern "C" {
        fn wta_public_proxy() -> bool;
    }
    unsafe { wta_public_proxy() }
}

pub struct Transport {
    runtime: tokio::runtime::Runtime,
    client: Arc<ClientConfig>,
    all_https: bool,
    quic: bool,
    auth: bool,
    hints: http3::Hints,
    origins: HashSet<String>,
    entry: String,
    pack: Option<Arc<Pack>>,
}

fn restricted(name: &str) -> bool {
    matches!(
        name,
        "authorization"
            | "proxy-authorization"
            | "range"
            | "cache-control"
            | "pragma"
            | "upgrade"
            | "transfer-encoding"
            | "content-length"
    ) || name.starts_with("if-")
}

fn allowed_destination(dest: &str, mime: &str) -> bool {
    match dest {
        "script" | "worker" | "sharedworker" => mime.ends_with("javascript"),
        "image" => mime.starts_with("image/"),
        "style" => mime == "text/css",
        "font" => mime.starts_with("font/") || mime.starts_with("application/font-"),
        "empty" | "" => true,
        _ => false,
    }
}

pub(crate) fn client_tls(network: &serde_json::Value) -> Result<ClientConfig, Box<dyn Error>> {
    let system = network["systemTrust"] != false;
    let mut roots = Vec::new();
    for value in network["anchors"].as_array().into_iter().flatten() {
        let bytes = STANDARD.decode(value.as_str().ok_or("Invalid CA")?)?;
        if bytes.len() > 262144 || roots.len() >= 128 {
            return Err("Invalid trust store".into());
        }
        roots.push(CertificateDer::from(bytes));
    }
    if !system && roots.is_empty() {
        return Err("Missing custom CA".into());
    }
    let provider = Arc::new(rustls::crypto::ring::default_provider());
    let builder = ClientConfig::builder_with_provider(provider.clone())
        .with_safe_default_protocol_versions()?;
    let client = if system {
        let verifier = rustls_platform_verifier::Verifier::new_with_extra_roots(roots, provider)?;
        builder
            .dangerous()
            .with_custom_certificate_verifier(Arc::new(verifier))
            .with_no_client_auth()
    } else {
        let mut only = RootCertStore::empty();
        for der in roots {
            only.add(der)?;
        }
        builder.with_root_certificates(only).with_no_client_auth()
    };
    Ok(client)
}

impl Transport {
    pub fn new(
        project: &Project,
        pack: Option<Arc<Pack>>,
    ) -> Result<Option<Arc<Self>>, Box<dyn Error>> {
        if project.gecko && !project.mac_network {
            return Ok(None);
        }
        let network = &project.page["network"];
        let system = network["systemTrust"] != false;
        let custom = network["anchors"]
            .as_array()
            .is_some_and(|values| !values.is_empty());
        let auth = network["clientIdentity"].is_array();
        let quic = network["http3"] == true;
        let all_https = auth
            || quic
            || (cfg!(target_os = "linux") || project.mac_network) && custom
            || cfg!(windows) && !system;
        let pack = if native_assets() { pack } else { None };
        if !all_https && pack.is_none() {
            return Ok(None);
        }
        let entry = project
            .url
            .as_deref()
            .map(Url::parse)
            .transpose()?
            .map(|u| u.origin().ascii_serialization())
            .unwrap_or_default();
        let mut origins = HashSet::new();
        for raw in pack.iter().flat_map(|p| p.urls()) {
            let url = Url::parse(raw)?;
            if !matches!(url.scheme(), "http" | "https")
                || !url.username().is_empty()
                || url.password().is_some()
            {
                return Err("Invalid static address".into());
            }
            origins.insert(url.origin().ascii_serialization());
        }
        let mut client = client_tls(network)?;
        client.alpn_protocols = vec![b"h2".to_vec(), b"http/1.1".to_vec()];
        let runtime = tokio::runtime::Builder::new_multi_thread()
            .worker_threads(2)
            .enable_all()
            .build()?;
        Ok(Some(Arc::new(Self {
            runtime,
            client: Arc::new(client),
            origins,
            all_https,
            auth,
            quic,
            hints: Default::default(),
            entry,
            pack,
        })))
    }

    fn plain_origin(&self, url: &Url) -> Option<Url> {
        let port = url.port_or_known_default()?;
        let mut plain = url.clone();
        plain.set_scheme("http").ok()?;
        plain.set_port(Some(port)).ok()?;
        self.origins
            .contains(&plain.origin().ascii_serialization())
            .then_some(plain)
    }

    pub fn handles(&self, url: &Url) -> bool {
        self.all_https
            || self.origins.contains(&url.origin().ascii_serialization())
            || self.plain_origin(url).is_some()
    }

    fn resource<'a>(
        &self,
        url: &Url,
        headers: impl Iterator<Item = (&'a str, &'a [u8])>,
    ) -> Option<(String, Arc<Vec<u8>>, bool)> {
        let pack = self.pack.as_ref()?;
        let mut destination = "";
        for (key, value) in headers {
            let key = key.to_ascii_lowercase();
            if key == "content-length" && value == b"0" {
                continue;
            }
            if restricted(&key) {
                return None;
            }
            match key.as_str() {
                "sec-fetch-dest" => destination = std::str::from_utf8(value).ok()?,
                "origin" | "referer" => {
                    let caller = Url::parse(std::str::from_utf8(value).ok()?)
                        .ok()?
                        .origin()
                        .ascii_serialization();
                    if caller != self.entry && !self.origins.contains(&caller) {
                        return None;
                    }
                }
                _ => (),
            }
        }
        let (mime, data) = pack.resource(url.as_str())?;
        if !allowed_destination(destination, &mime) {
            return None;
        }
        Some((mime, data, url.origin().ascii_serialization() != self.entry))
    }

    pub fn plain(&self, url: &Url, headers: &[httparse::Header<'_>]) -> Option<Vec<u8>> {
        let authority = std::str::from_utf8(
            headers
                .iter()
                .find(|h| h.name.eq_ignore_ascii_case("host"))?
                .value,
        )
        .ok()?;
        let declared = Url::parse(&format!("http://{authority}/")).ok()?;
        if declared.origin() != url.origin() {
            return None;
        }
        let (mime, data, foreign) =
            self.resource(url, headers.iter().map(|h| (h.name, h.value)))?;
        if foreign {
            return None;
        }
        let mut response=format!("HTTP/1.1 200 OK\r\nContent-Type: {mime}\r\nContent-Length: {}\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n",data.len()).into_bytes();
        if let Some(headers) = self.pack.as_ref()?.policies(url.as_str()) {
            for (name, value) in headers {
                response.extend_from_slice(name.as_str().as_bytes());
                response.extend_from_slice(b": ");
                response.extend_from_slice(value.as_bytes());
                response.extend_from_slice(b"\r\n");
            }
        }
        response.extend_from_slice(b"\r\n");
        response.extend_from_slice(&data);
        Some(response)
    }

    pub fn serve(
        self: &Arc<Self>,
        router: Arc<Router>,
        mut socket: TcpStream,
        origin: Url,
    ) -> io::Result<()> {
        if !socket.peer_addr()?.ip().is_loopback() {
            return Err(invalid());
        }
        socket.set_write_timeout(Some(Duration::from_secs(15)))?;
        socket.write_all(b"HTTP/1.1 200 Connection Established\r\n\r\n")?;
        let mut prefix = [0u8];
        if socket.peek(&mut prefix)? != 1 {
            return Err(invalid());
        }
        let secure = prefix[0] == 22;
        if secure
            && !self.all_https
            && !self
                .origins
                .contains(&origin.origin().ascii_serialization())
        {
            return Err(invalid());
        }
        let origin = if secure {
            origin
        } else {
            self.plain_origin(&origin).ok_or_else(invalid)?
        };
        let tls = if secure {
            Some(acceptor(host(&origin)?)?)
        } else {
            None
        };
        socket.set_nonblocking(true)?;
        let expected = host(&origin)?.to_string();
        let transport = self.clone();
        self.runtime.block_on(async move {
            let socket = Socket::from_std(socket)?;
            let session = Arc::new(tokio::sync::Mutex::new(Session::new(&transport)));
            let endpoint = hyper::service::service_fn(move |request| {
                let transport = transport.clone();
                let router = router.clone();
                let origin = origin.clone();
                let session = session.clone();
                async move { transport.request(router, origin, request, session).await }
            });
            let mut server = hyper_util::server::conn::auto::Builder::new(TokioExecutor::new());
            server
                .http1()
                .timer(hyper_util::rt::TokioTimer::new())
                .header_read_timeout(Duration::from_secs(35));
            let result = if let Some(acceptor) = tls {
                let channel = timeout(Duration::from_secs(15), acceptor.accept(socket)).await??;
                if channel.get_ref().1.server_name().is_some_and(|name| {
                    !name
                        .trim_end_matches('.')
                        .eq_ignore_ascii_case(expected.trim_end_matches('.'))
                }) {
                    return Err(invalid());
                }
                server
                    .serve_connection_with_upgrades(TokioIo::new(channel), endpoint)
                    .await
            } else {
                server
                    .serve_connection_with_upgrades(TokioIo::new(socket), endpoint)
                    .await
            };
            result.map_err(|_| invalid())
        })
    }

    async fn request(
        self: Arc<Self>,
        router: Arc<Router>,
        origin: Url,
        mut req: Request<Incoming>,
        session: Arc<tokio::sync::Mutex<Session>>,
    ) -> Result<Response<Body>, Failure> {
        if req.method() == Method::CONNECT
            || req.uri().scheme_str().is_some_and(|s| s != origin.scheme())
        {
            return Err(invalid().into());
        }
        let path = req
            .uri()
            .path_and_query()
            .ok_or_else(invalid)?
            .as_str()
            .to_owned();
        let host_header = req
            .headers()
            .get(HOST)
            .map(HeaderValue::to_str)
            .transpose()?;
        let authority = req
            .uri()
            .authority()
            .map(|v| v.as_str())
            .or(host_header)
            .ok_or_else(invalid)?;
        if host_header.is_some_and(|v| !v.eq_ignore_ascii_case(authority)) {
            return Err(invalid().into());
        }
        if !path.starts_with('/') || authority.contains(['@', '/', '?', '#', '\\']) {
            return Err(invalid().into());
        }
        let url = Url::parse(&format!("{}://{authority}{path}", origin.scheme()))?;
        if url.origin() != origin.origin()
            || url.username() != ""
            || url.password().is_some()
            || url.fragment().is_some()
        {
            return Err(invalid().into());
        }
        if req.method() == Method::GET {
            if let Some((mime, data, foreign)) = self.resource(
                &url,
                req.headers()
                    .iter()
                    .map(|(k, v)| (k.as_str(), v.as_bytes())),
            ) {
                let mut result = Response::builder()
                    .header("Content-Type", mime)
                    .header("Content-Length", data.len())
                    .header("Cache-Control", "no-store")
                    .header("X-Content-Type-Options", "nosniff");
                if let Some(headers) = self.pack.as_ref().and_then(|p| p.policies(url.as_str())) {
                    for (name, value) in headers {
                        result = result.header(name, value);
                    }
                }
                if foreign {
                    result = result.header("Access-Control-Allow-Origin", "*");
                }
                return Ok(result.body(
                    Full::new(Bytes::from_owner(Asset(data)))
                        .map_err(|never| match never {})
                        .boxed_unsync(),
                )?);
            }
        }
        let websocket = req
            .headers()
            .get("upgrade")
            .is_some_and(|value| value.as_bytes().eq_ignore_ascii_case(b"websocket"));
        let upgrade = websocket.then(|| hyper::upgrade::on(&mut req));
        clean(req.headers_mut(), websocket);
        req.headers_mut().insert(
            HOST,
            HeaderValue::from_str(&origin[Position::BeforeHost..Position::AfterPort])?,
        );
        let endpoint = session
            .lock()
            .await
            .endpoint(self.as_ref(), router, &origin, websocket)
            .await?;
        let mut response = endpoint.send(req, &origin, &path).await?;
        self.hints.learn(&origin, response.headers());
        let switching = response.status() == 101;
        if switching {
            let browser = upgrade.ok_or_else(invalid)?;
            let server = hyper::upgrade::on(&mut response);
            tokio::spawn(async move {
                if let (Ok(browser), Ok(server)) = (browser.await, server.await) {
                    let _ = tokio::io::copy_bidirectional(
                        &mut TokioIo::new(browser),
                        &mut TokioIo::new(server),
                    )
                    .await;
                }
            });
        }
        clean(response.headers_mut(), switching);
        response.headers_mut().remove("alt-svc");
        Ok(response)
    }
}

fn clean(headers: &mut HeaderMap, upgrade: bool) {
    let options: Vec<String> = headers
        .get_all("connection")
        .iter()
        .filter_map(|h| h.to_str().ok())
        .flat_map(|h| h.split(','))
        .map(|v| v.trim().to_ascii_lowercase())
        .collect();
    for key in options {
        if !matches!(key.as_str(), "content-length" | "host" | "upgrade") {
            headers.remove(key);
        }
    }
    for key in [
        "proxy-authorization",
        "proxy-authenticate",
        "proxy-connection",
        "keep-alive",
        "te",
        "trailer",
        "transfer-encoding",
        "connection",
    ] {
        headers.remove(key);
    }
    if upgrade {
        headers.insert("connection", HeaderValue::from_static("Upgrade"));
    } else {
        headers.remove("upgrade");
    }
}

async fn forward<T>(stream: T, req: Request<Incoming>) -> Result<Response<Incoming>, Failure>
where
    T: tokio::io::AsyncRead + tokio::io::AsyncWrite + Unpin + Send + 'static,
{
    let (mut sender, connection) =
        hyper::client::conn::http1::handshake(TokioIo::new(stream)).await?;
    tokio::spawn(async move {
        if let Err(error) = connection.with_upgrades().await {
            if !error.is_closed() {
                eprintln!("WebView origin connection closed");
            }
        }
    });
    Ok(sender.send_request(req).await?)
}

type H2Sender = hyper::client::conn::http2::SendRequest<Incoming>;
enum Endpoint {
    Tcp(super::route::Stream),
    Tls(tokio_rustls::client::TlsStream<super::route::Stream>),
    Http2(H2Sender),
    Http3(Arc<http3::Connection>),
}

impl Endpoint {
    async fn send(
        self,
        mut req: Request<Incoming>,
        origin: &Url,
        path: &str,
    ) -> Result<Response<Body>, Failure> {
        if matches!(self, Self::Http2(_) | Self::Http3(_)) {
            *req.uri_mut() = format!("{}{path}", origin.origin().ascii_serialization()).parse()?;
            *req.version_mut() = hyper::Version::HTTP_2;
            req.headers_mut().remove(HOST);
        } else {
            *req.uri_mut() = path.parse()?;
            *req.version_mut() = hyper::Version::HTTP_11;
        }
        let response = match self {
            Self::Http3(conn) => return conn.send(req).await,
            Self::Http2(mut sender) => {
                sender.ready().await?;
                sender.send_request(req).await?
            }
            Self::Tcp(socket) => forward(socket, req).await?,
            Self::Tls(tls) => forward(tls, req).await?,
        };
        Ok(response.map(|b| b.map_err(|e| -> Failure { e.into() }).boxed_unsync()))
    }
}

struct Session {
    identity: Option<Arc<Identity>>,
    tls: Arc<ClientConfig>,
    h2: Option<H2Sender>,
    h3: Option<Arc<http3::Connection>>,
}

impl Session {
    fn new(transport: &Transport) -> Self {
        let mut tls = transport.client.clone();
        let identity = transport.auth.then(|| {
            let id = Arc::new(Identity::default());
            let config = Arc::make_mut(&mut tls);
            config.resumption = rustls::client::Resumption::disabled();
            config.client_auth_cert_resolver = id.clone();
            id
        });
        Self {
            identity,
            tls,
            h2: None,
            h3: None,
        }
    }

    fn chosen(&self) -> bool {
        self.identity.as_ref().is_some_and(|id| id.chosen())
    }

    async fn retry(&self, origin: &Url) -> bool {
        match &self.identity {
            Some(id) => id.retry(&origin.origin().ascii_serialization()).await,
            None => false,
        }
    }

    async fn endpoint(
        &mut self,
        transport: &Transport,
        router: Arc<Router>,
        origin: &Url,
        ws: bool,
    ) -> Result<Endpoint, Failure> {
        if origin.scheme() == "https" && !ws {
            if let Some(port) = transport.hints.port(origin, transport.quic) {
                if let Some(conn) = self.h3.as_ref().filter(|c| c.live(port)) {
                    return Ok(Endpoint::Http3(conn.clone()));
                }
                let mut conn = http3::Connection::connect(
                    router.clone(),
                    origin,
                    port,
                    &self.tls,
                    self.chosen(),
                )
                .await?;
                if self.retry(origin).await {
                    conn = http3::Connection::connect(
                        router.clone(),
                        origin,
                        port,
                        &self.tls,
                        self.chosen(),
                    )
                    .await?;
                }
                if let Some(conn) = conn {
                    let conn = Arc::new(conn);
                    self.h3 = Some(conn.clone());
                    return Ok(Endpoint::Http3(conn));
                }
                transport.hints.failed(origin);
            }
            if let Some(h2) = self.h2.as_ref().filter(|s| !s.is_closed()) {
                return Ok(Endpoint::Http2(h2.clone()));
            }
        }
        loop {
            let socket = router.open_origin(origin).await?;
            if origin.scheme() != "https" {
                return Ok(Endpoint::Tcp(socket));
            }
            let mut config = self.tls.clone();
            if ws {
                Arc::make_mut(&mut config).alpn_protocols = vec![b"http/1.1".to_vec()];
            }
            let name = ServerName::try_from(host(origin)?.to_owned())?;
            let result = timeout(
                Duration::from_secs(if self.chosen() { 120 } else { 20 }),
                TlsConnector::from(config).connect(name, socket),
            )
            .await;
            if let Ok(Err(error)) = &result {
                if matches!(
                    error
                        .get_ref()
                        .and_then(|cause| cause.downcast_ref::<rustls::Error>()),
                    Some(rustls::Error::InvalidCertificate(_))
                ) {
                    return Err(invalid().into());
                }
            }
            if self.retry(origin).await {
                continue;
            }
            let tls = result??;
            if tls.get_ref().1.alpn_protocol() != Some(b"h2") {
                return Ok(Endpoint::Tls(tls));
            }
            let (sender, connection) =
                hyper::client::conn::http2::handshake(TokioExecutor::new(), TokioIo::new(tls))
                    .await?;
            tokio::spawn(async move {
                if let Err(error) = connection.await {
                    if !error.is_closed() {
                        eprintln!("HTTP/2 origin connection closed");
                    }
                }
            });
            self.h2 = Some(sender.clone());
            return Ok(Endpoint::Http2(sender));
        }
    }
}
