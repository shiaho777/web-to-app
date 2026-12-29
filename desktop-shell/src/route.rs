use base64::{engine::general_purpose::STANDARD, Engine};
use serde::Deserialize;
use std::{
    collections::{HashMap, HashSet},
    io::{self, Read, Write},
    net::{IpAddr, TcpListener, TcpStream, ToSocketAddrs},
    sync::{
        atomic::{AtomicUsize, Ordering},
        Arc,
    },
    thread,
    time::{Duration, Instant},
};
use tauri::Url;
use tokio::{
    io::{AsyncRead, AsyncWrite},
    net::TcpStream as Socket,
    time::timeout,
};
use tokio_rustls::TlsConnector;

pub(crate) trait Connection: AsyncRead + AsyncWrite + Send + Unpin {}
impl<T: AsyncRead + AsyncWrite + Send + Unpin> Connection for T {}
pub(crate) type Stream = Box<dyn Connection>;

#[derive(Deserialize, Default)]
#[serde(deny_unknown_fields)]
pub struct Settings {
    pub pac: Option<String>,
    pub user: Option<String>,
    pub secret: Option<String>,
    pub bypass: Vec<String>,
}

pub(crate) struct Router {
    transport: Option<Arc<super::web_transport::Transport>>,
    resolver: Arc<super::resolver::Resolver>,
    proxy: Option<Url>,
    proxy_tls: Option<TlsConnector>,
    settings: Settings,
    script: Option<String>,
    deny: HashSet<String>,
    allow: HashSet<String>,
}

fn invalid() -> io::Error {
    io::ErrorKind::InvalidData.into()
}

fn domain_match(host: &str, pattern: &str) -> bool {
    if pattern == "<local>" {
        return !host.contains('.') && !host.contains(':');
    }
    if pattern == "*" {
        return true;
    }
    if let Some(suffix) = pattern.strip_prefix("*.") {
        return host.ends_with(&format!(".{suffix}"));
    }
    host == pattern
        || (pattern.starts_with('.') && (host.ends_with(pattern) || host == &pattern[1..]))
}

fn resolve(name: String, timeout: Duration) -> String {
    static ACTIVE: AtomicUsize = AtomicUsize::new(0);
    if name.len() > 254 || timeout.is_zero() {
        return String::new();
    }
    if let Ok(address) = name.parse::<IpAddr>() {
        return address.to_string();
    }
    if name.trim_end_matches('.').split('.').any(|label| {
        label.is_empty()
            || label.len() > 63
            || !label
                .bytes()
                .all(|c| c.is_ascii_alphanumeric() || matches!(c, b'-' | b'_'))
    }) {
        return String::new();
    }
    if ACTIVE
        .fetch_update(Ordering::Relaxed, Ordering::Relaxed, |n| {
            (n < 16).then_some(n + 1)
        })
        .is_err()
    {
        return String::new();
    }
    let (tx, rx) = std::sync::mpsc::sync_channel(1);
    if thread::Builder::new()
        .spawn(move || {
            let mut addresses = Vec::new();
            if let Ok(items) = (name.as_str(), 0).to_socket_addrs() {
                for address in items.take(64) {
                    let address = address.ip().to_string();
                    if !addresses.contains(&address) {
                        addresses.push(address);
                    }
                }
            }
            ACTIVE.fetch_sub(1, Ordering::Relaxed);
            let _ = tx.send(addresses.join(";"));
        })
        .is_err()
    {
        ACTIVE.fetch_sub(1, Ordering::Relaxed);
        return String::new();
    }
    rx.recv_timeout(timeout).unwrap_or_default()
}

fn pac(
    script: &str,
    url: &str,
    host: &str,
    resolver: Arc<super::resolver::Resolver>,
) -> io::Result<String> {
    let runtime = rquickjs::Runtime::new().map_err(|_| invalid())?;
    runtime.set_memory_limit(16 * 1024 * 1024);
    runtime.set_max_stack_size(384 * 1024);
    let start = Instant::now();
    let waited = Arc::new(std::sync::atomic::AtomicU64::new(0));
    let elapsed = waited.clone();
    runtime.set_interrupt_handler(Some(Box::new(move || {
        start
            .elapsed()
            .saturating_sub(Duration::from_micros(elapsed.load(Ordering::Relaxed)))
            > Duration::from_millis(120)
    })));
    let ctx = rquickjs::Context::full(&runtime).map_err(|_| invalid())?;
    ctx.with(|ctx| {
        let mut answers = HashMap::<String, String>::new();
        let lookup = rquickjs::function::MutFn::new(move |query: String| {
            let name = query.to_ascii_lowercase();
            if let Some(answer) = answers.get(&name) {
                return answer.clone();
            }
            if name.len() > 254 || answers.len() >= 12 {
                return String::new();
            }
            let before = Instant::now();
            let remaining = Duration::from_secs(3).saturating_sub(start.elapsed());
            let budget = remaining.min(Duration::from_secs(2));
            let result = match resolver.lookup(&name, budget) {
                Ok(Some(items)) => items
                    .iter()
                    .map(ToString::to_string)
                    .collect::<Vec<_>>()
                    .join(";"),
                Ok(None) => resolve(name.clone(), budget.saturating_sub(before.elapsed())),
                Err(_) => String::new(),
            };
            waited.fetch_add(before.elapsed().as_micros() as u64, Ordering::Relaxed);
            answers.insert(name, result.clone());
            result
        });
        ctx.globals()
            .set("__pacLookup", rquickjs::Function::new(ctx.clone(), lookup)?)?;
        ctx.eval::<(), _>(include_str!("pac.js"))?;
        ctx.eval::<(), _>(script)?;
        let func: rquickjs::Function = ctx.globals().get("FindProxyForURL")?;
        func.call::<_, String>((url, host))
    })
    .map_err(|_| invalid())
}

fn endpoint(method: &str, address: &str) -> io::Result<Url> {
    let scheme = match method {
        "PROXY" | "HTTP" => "http",
        "HTTPS" => "https",
        "SOCKS5" => "socks5",
        _ => return Err(invalid()),
    };
    let url = Url::parse(&format!("{scheme}://{address}")).map_err(|_| invalid())?;
    if !valid_proxy(&url) {
        return Err(invalid());
    }
    Ok(url)
}

pub(crate) fn valid_proxy(url: &Url) -> bool {
    matches!(url.scheme(), "http" | "https" | "socks5")
        && url.host().is_some()
        && url.port_or_known_default().is_some_and(|port| port != 0)
        && url.username().is_empty()
        && url.password().is_none()
        && matches!(url.path(), "" | "/")
        && url.query().is_none()
        && url.fragment().is_none()
}

impl Router {
    fn blocked(&self, host: &str) -> bool {
        let mut suffix = host.trim_end_matches('.');
        let mut blocked = false;
        loop {
            if self.allow.contains(suffix) {
                return false;
            }
            blocked |= self.deny.contains(suffix);
            match suffix.split_once('.') {
                Some((_, rest)) => suffix = rest,
                None => return blocked,
            }
        }
    }

    fn choices(&self, url: &Url, host: &str) -> io::Result<Vec<Option<Url>>> {
        if self
            .settings
            .bypass
            .iter()
            .any(|rule| domain_match(host, rule))
        {
            return Ok(vec![None]);
        }
        let Some(script) = &self.script else {
            return Ok(vec![self.proxy.clone()]);
        };
        let result = pac(script, url.as_str(), host, self.resolver.clone())?;
        let mut routes = Vec::new();
        for value in result
            .split(';')
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .take(8)
        {
            let mut parts = value.split_whitespace();
            let method = parts.next().ok_or_else(invalid)?.to_ascii_uppercase();
            match (method.as_str(), parts.next(), parts.next()) {
                ("DIRECT", None, None) => routes.push(None),
                (kind, Some(address), None) => routes.push(Some(endpoint(kind, address)?)),
                _ => return Err(invalid()),
            }
        }
        if routes.is_empty() {
            return Err(invalid());
        }
        Ok(routes)
    }

    pub(crate) fn udp_targets(
        &self,
        url: &Url,
        port: u16,
    ) -> io::Result<Vec<std::net::SocketAddr>> {
        let host = url.host_str().ok_or_else(invalid)?.trim_matches(['[', ']']);
        if self.blocked(host) || !matches!(self.choices(url, host)?.first(), Some(None)) {
            return Ok(Vec::new());
        }
        Ok(match self.resolver.lookup(host, Duration::from_secs(4))? {
            Some(ips) => ips
                .into_iter()
                .take(4)
                .map(|ip| std::net::SocketAddr::new(ip, port))
                .collect(),
            None => (host, port).to_socket_addrs()?.take(4).collect(),
        })
    }

    fn connect_route(&self, host: &str, port: u16, proxy: Option<&Url>) -> io::Result<TcpStream> {
        if let Some(p) = proxy {
            let mut stream = connect(
                p.host_str().ok_or_else(invalid)?.trim_matches(['[', ']']),
                p.port_or_known_default().ok_or_else(invalid)?,
            )?;
            if p.scheme() == "socks5" {
                let mapped = self.resolver.mapped(host).map(|ip| ip.to_string());
                socks(
                    &mut stream,
                    mapped.as_deref().unwrap_or(host),
                    port,
                    &self.settings,
                )?;
            }
            return Ok(stream);
        }
        match self.resolver.lookup(host, Duration::from_secs(4))? {
            Some(ips) => ips
                .into_iter()
                .take(4)
                .find_map(|ip| connect(&ip.to_string(), port).ok())
                .ok_or_else(|| io::ErrorKind::NotConnected.into()),
            None => connect(host, port),
        }
    }

    async fn dial(self: &Arc<Self>, url: &Url) -> io::Result<Option<(Stream, bool)>> {
        let host = url.host_str().ok_or_else(invalid)?.trim_matches(['[', ']']);
        let port = url.port_or_known_default().ok_or_else(invalid)?;
        let routes = if self.script.is_some() {
            let router = self.clone();
            let url = url.clone();
            let name = host.to_owned();
            tokio::task::spawn_blocking(move || router.choices(&url, &name)).await??
        } else {
            self.choices(url, host)?
        };
        for proxy in routes {
            let router = self.clone();
            let name = host.to_owned();
            let route = proxy.clone();
            let connected = tokio::task::spawn_blocking(move || {
                router.connect_route(&name, port, route.as_ref())
            })
            .await?;
            let Ok(stream) = connected else { continue };
            stream.set_nonblocking(true)?;
            let socket = Socket::from_std(stream)?;
            socket.set_nodelay(true)?;
            if let Some(p) = proxy.as_ref().filter(|p| p.scheme() == "https") {
                let connector = self.proxy_tls.as_ref().ok_or_else(invalid)?;
                let host = p.host_str().ok_or_else(invalid)?.trim_matches(['[', ']']);
                let name = rustls::pki_types::ServerName::try_from(host.to_owned())
                    .map_err(|_| invalid())?;
                match timeout(Duration::from_secs(15), connector.connect(name, socket)).await {
                    Ok(Ok(tls)) => return Ok(Some((Box::new(tls), true))),
                    _ => continue,
                }
            }
            return Ok(Some((
                Box::new(socket),
                proxy.is_some_and(|p| p.scheme() == "http"),
            )));
        }
        Ok(None)
    }

    fn authorization(&self, headers: &mut Vec<u8>) -> io::Result<()> {
        if let (Some(user), Some(secret)) = (&self.settings.user, &self.settings.secret) {
            let value = STANDARD.encode(format!("{user}:{secret}"));
            write!(headers, "Proxy-Authorization: Basic {value}\r\n")?;
        }
        Ok(())
    }

    pub(crate) async fn open_origin(self: &Arc<Self>, url: &Url) -> io::Result<Stream> {
        let host = url.host_str().ok_or_else(invalid)?;
        let port = url.port_or_known_default().ok_or_else(invalid)?;
        use tokio::io::{AsyncReadExt, AsyncWriteExt};
        let (mut socket, http) = self.dial(url).await?.ok_or_else(invalid)?;
        if http {
            let target = self
                .resolver
                .mapped(host.trim_matches(['[', ']']))
                .map(|ip| std::net::SocketAddr::new(ip, port).to_string())
                .unwrap_or_else(|| format!("{host}:{port}"));
            let mut request =
                format!("CONNECT {target} HTTP/1.1\r\nHost: {target}\r\n").into_bytes();
            self.authorization(&mut request)?;
            request.extend_from_slice(b"\r\n");
            let data = timeout(Duration::from_secs(20), async {
                socket.write_all(&request).await?;
                socket.flush().await?;
                let mut data = Vec::new();
                while data.len() < 32768 && !data.ends_with(b"\r\n\r\n") {
                    data.push(socket.read_u8().await?);
                }
                Ok::<_, io::Error>(data)
            })
            .await??;
            let mut headers = [httparse::EMPTY_HEADER; 128];
            let mut response = httparse::Response::new(&mut headers);
            if !response.parse(&data).map_err(|_| invalid())?.is_complete()
                || response.code != Some(200)
            {
                return Err(invalid());
            }
        }
        Ok(socket)
    }

    fn handle(
        self: &Arc<Self>,
        mut browser: TcpStream,
        runtime: &tokio::runtime::Runtime,
    ) -> io::Result<()> {
        browser.set_read_timeout(Some(Duration::from_secs(30)))?;
        let mut buf = [0u8; 65536];
        let mut used = 0;
        let mut headers = [httparse::EMPTY_HEADER; 128];
        let mut request = httparse::Request::new(&mut headers);
        let size = loop {
            let count = browser.read(&mut buf[used..])?;
            if count == 0 {
                return Ok(());
            }
            used += count;
            if buf[..used].windows(4).any(|x| x == b"\r\n\r\n") {
                break match request.parse(&buf[..used]).map_err(|_| invalid())? {
                    httparse::Status::Complete(len) => len,
                    _ => return Err(invalid()),
                };
            }
        };
        let method = request.method.ok_or_else(invalid)?;
        let target = request.path.ok_or_else(invalid)?;
        let tunnel = method == "CONNECT";
        let url = if tunnel {
            Url::parse(&format!("https://{target}/"))
        } else {
            Url::parse(target)
        }
        .map_err(|_| invalid())?;
        if !(tunnel && url.scheme() == "https" || !tunnel && matches!(url.scheme(), "http" | "ws"))
            || !url.username().is_empty()
            || url.password().is_some()
            || url.fragment().is_some()
            || (tunnel && (url.path() != "/" || url.query().is_some()))
        {
            return Err(invalid());
        }
        let host = url.host_str().ok_or_else(invalid)?.trim_matches(['[', ']']);
        let port = url.port_or_known_default().ok_or_else(invalid)?;
        if self.blocked(host) {
            return browser.write_all(
                b"HTTP/1.1 403 Blocked\r\nContent-Length: 0\r\nConnection: close\r\n\r\n",
            );
        }
        if let Some(transport) = &self.transport {
            if tunnel && transport.handles(&url) {
                if size != used {
                    return Err(invalid());
                }
                return transport.serve(self.clone(), browser, url);
            }
            if !tunnel && method == "GET" && url.scheme() == "http" && size == used {
                if let Some(response) = transport.plain(&url, request.headers) {
                    browser.write_all(&response)?;
                    return Ok(());
                }
            }
        }
        let mapped = self.resolver.mapped(host);
        let selected = runtime.block_on(self.dial(&url))?;
        let Some((mut upstream, http)) = selected else {
            return browser.write_all(
                b"HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n",
            );
        };
        let mut outbound = Vec::new();
        if tunnel && !http {
            browser.write_all(b"HTTP/1.1 200 Connection Established\r\n\r\n")?;
        } else {
            let routed;
            let path = if http && mapped.is_some() {
                let ip = mapped.ok_or_else(invalid)?;
                routed = if tunnel {
                    std::net::SocketAddr::new(ip, port).to_string()
                } else {
                    let mut direct = url.clone();
                    direct.set_ip_host(ip).map_err(|_| invalid())?;
                    direct.to_string()
                };
                routed.as_str()
            } else if http {
                target
            } else {
                &url[url::Position::BeforePath..]
            };
            write!(outbound, "{method} {path} HTTP/1.1\r\n")?;
            let mut upgrade = false;
            for header in request.headers.iter() {
                match header.name.to_ascii_lowercase().as_str() {
                    "proxy-authorization" | "proxy-connection" | "connection" | "keep-alive" => {
                        continue
                    }
                    "upgrade" => upgrade = true,
                    _ => (),
                }
                write!(outbound, "{}: ", header.name)?;
                outbound.write_all(header.value)?;
                outbound.write_all(b"\r\n")?;
            }
            if http {
                self.authorization(&mut outbound)?;
            }
            if upgrade {
                outbound.write_all(b"Connection: Upgrade\r\n")?
            } else if !tunnel {
                outbound.write_all(b"Connection: close\r\n")?
            }
            outbound.write_all(b"\r\n")?;
        }
        outbound.extend_from_slice(&buf[size..used]);
        browser.set_read_timeout(None)?;
        browser.set_nonblocking(true)?;
        runtime.block_on(async {
            use tokio::io::AsyncWriteExt;
            let mut client = Socket::from_std(browser)?;
            timeout(Duration::from_secs(30), async {
                upstream.write_all(&outbound).await?;
                upstream.flush().await
            })
            .await??;
            tokio::io::copy_bidirectional(&mut client, &mut upstream).await?;
            Ok(())
        })
    }
}

pub(crate) fn connect(host: &str, port: u16) -> io::Result<TcpStream> {
    for addr in (host, port).to_socket_addrs()?.take(4) {
        if let Ok(socket) = TcpStream::connect_timeout(&addr, Duration::from_secs(6)) {
            socket.set_read_timeout(Some(Duration::from_secs(12)))?;
            socket.set_write_timeout(Some(Duration::from_secs(30)))?;
            return Ok(socket);
        }
    }
    Err(io::ErrorKind::NotConnected.into())
}

fn field(buf: &mut Vec<u8>, text: &str) -> io::Result<()> {
    buf.push(text.len().try_into().map_err(|_| invalid())?);
    buf.extend_from_slice(text.as_bytes());
    Ok(())
}

fn socks(socket: &mut TcpStream, host: &str, port: u16, config: &Settings) -> io::Result<()> {
    let auth = if config.user.is_some() { 2 } else { 0 };
    socket.write_all(&[5, 1, auth])?;
    let mut reply = [0; 2];
    socket.read_exact(&mut reply)?;
    if reply != [5, auth] {
        return Err(invalid());
    }
    if let (Some(user), Some(password)) = (&config.user, &config.secret) {
        let mut credentials = vec![1];
        field(&mut credentials, user)?;
        field(&mut credentials, password)?;
        socket.write_all(&credentials)?;
        socket.read_exact(&mut reply)?;
        if reply != [1, 0] {
            return Err(invalid());
        }
    }
    let mut message = vec![5, 1, 0];
    match host.parse::<IpAddr>() {
        Ok(IpAddr::V4(ip)) => {
            message.push(1);
            message.extend(ip.octets())
        }
        Ok(IpAddr::V6(ip)) => {
            message.push(4);
            message.extend(ip.octets())
        }
        Err(_) => {
            message.push(3);
            field(&mut message, host)?
        }
    }
    message.extend(port.to_be_bytes());
    socket.write_all(&message)?;
    let mut header = [0; 4];
    socket.read_exact(&mut header)?;
    if header[..3] != [5, 0, 0] {
        return Err(invalid());
    }
    let len = match header[3] {
        1 => 4,
        4 => 16,
        3 => {
            let mut byte = [0];
            socket.read_exact(&mut byte)?;
            byte[0] as usize
        }
        _ => return Err(invalid()),
    };
    socket.read_exact(&mut vec![0; len + 2])
}

pub fn start(project: &mut super::Project) -> Result<(), Box<dyn std::error::Error>> {
    start_browser(project, None)
}

pub fn start_browser(
    project: &mut super::Project,
    transport: Option<Arc<super::web_transport::Transport>>,
) -> Result<(), Box<dyn std::error::Error>> {
    let settings = project.routing.take().unwrap_or_default();
    if project.proxy.as_ref().is_some_and(|url| !valid_proxy(url)) {
        return Err("Invalid project proxy".into());
    }
    let proxy_tls = if settings.pac.is_some()
        || project
            .proxy
            .as_ref()
            .is_some_and(|p| p.scheme() == "https")
    {
        let mut config = super::web_transport::client_tls(&project.page["network"])?;
        config.alpn_protocols = vec![b"http/1.1".to_vec()];
        Some(TlsConnector::from(Arc::new(config)))
    } else {
        None
    };
    let mut router = Router {
        proxy_tls,
        transport,
        resolver: Arc::new(super::resolver::Resolver::new(project)?),
        settings,
        proxy: project.proxy.take(),
        script: None,
        deny: HashSet::new(),
        allow: HashSet::new(),
    };
    if router.settings.user.is_some() != router.settings.secret.is_some()
        || (router.settings.user.is_some() && router.proxy.is_none())
    {
        return Err(invalid().into());
    }
    if let Some(source) = &router.settings.pac {
        if router.proxy.is_some() {
            return Err(invalid().into());
        }
        let url = Url::parse(source)?;
        if !(url.scheme() == "https"
            || (url.scheme() == "http"
                && matches!(url.host_str(), Some("127.0.0.1" | "[::1]" | "localhost"))))
            || !url.username().is_empty()
            || url.password().is_some()
        {
            return Err(invalid().into());
        }
        let client = super::remote::client(None)?;
        let response = client.get(url).send()?.error_for_status()?;
        let mut script = String::new();
        response.take(524289).read_to_string(&mut script)?;
        if script.is_empty() || script.len() > 524288 {
            return Err(invalid().into());
        }
        router.script = Some(script);
    }
    if let Some(rules) = project.page.get("filters").and_then(|v| v.as_array()) {
        for rule in rules.iter().filter_map(|v| v.as_str()) {
            let value = rule.trim();
            let target = value.strip_prefix("@@").unwrap_or(value);
            let host = target
                .strip_prefix("||")
                .and_then(|x| x.strip_suffix('^'))
                .unwrap_or(target);
            if host.contains('.')
                && host
                    .bytes()
                    .all(|b| b.is_ascii_alphanumeric() || b".-".contains(&b))
            {
                let list = if value.starts_with("@@") {
                    &mut router.allow
                } else {
                    &mut router.deny
                };
                list.insert(host.to_ascii_lowercase());
            }
        }
    }
    if !project.mac_network
        && router.transport.is_none()
        && router.proxy.is_none()
        && router.script.is_none()
        && router.deny.is_empty()
        && !router.resolver.required(project.gecko)
    {
        return Ok(());
    }
    let listener = TcpListener::bind(("127.0.0.1", 0))?;
    project.proxy = Some(Url::parse(&format!("http://{}", listener.local_addr()?))?);
    let runtime = Arc::new(
        tokio::runtime::Builder::new_multi_thread()
            .worker_threads(2)
            .enable_all()
            .build()?,
    );
    let router = Arc::new(router);
    let count = Arc::new(AtomicUsize::new(0));
    thread::spawn(move || {
        for stream in listener.incoming().flatten() {
            if count.fetch_add(1, Ordering::Relaxed) >= 64 {
                count.fetch_sub(1, Ordering::Relaxed);
                continue;
            }
            let runtime = runtime.clone();
            let live = count.clone();
            let router = router.clone();
            thread::spawn(move || {
                if let Err(e) = router.handle(stream, &runtime) {
                    eprintln!("Proxy request failed: {:?}", e.kind())
                }
                live.fetch_sub(1, Ordering::Relaxed);
            });
        }
    });
    Ok(())
}
