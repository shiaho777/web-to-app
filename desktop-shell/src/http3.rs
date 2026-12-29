use super::{
    route::Router,
    web_transport::{Body, Failure},
};
use http_body_util::{BodyExt, StreamBody};
use hyper::{
    body::{Buf, Bytes, Frame, Incoming},
    HeaderMap, Request, Response, Version,
};
use quinn::{crypto::rustls::QuicClientConfig, Endpoint};
use std::{
    collections::HashMap,
    net::SocketAddr,
    sync::{Arc, Mutex},
    time::{Duration, Instant},
};
use tokio::{sync::mpsc, time::timeout};
use tokio_stream::wrappers::ReceiverStream;
use url::Url;

type Sender = h3::client::SendRequest<h3_quinn::OpenStreams, Bytes>;

#[derive(Default)]
pub struct Hints {
    advertised: Mutex<HashMap<String, (u16, Instant)>>,
    unavailable: Mutex<HashMap<String, Instant>>,
}

impl Hints {
    pub fn learn(&self, origin: &Url, headers: &HeaderMap) {
        if origin.scheme() != "https" {
            return;
        }
        let Ok(mut entries) = self.advertised.lock() else {
            return;
        };
        let key = origin.origin().ascii_serialization();
        for value in headers.get_all("alt-svc") {
            let Ok(text) = value.to_str() else { continue };
            if text.trim() == "clear" {
                entries.remove(&key);
                return;
            }
            for item in text.split(',') {
                let mut fields = item.trim().split(';');
                let Some(port) = fields
                    .next()
                    .and_then(|s| s.trim().strip_prefix("h3=\":"))
                    .and_then(|s| s.strip_suffix('"'))
                    .and_then(|s| s.parse::<u16>().ok())
                    .filter(|p| *p != 0)
                else {
                    continue;
                };
                let age = fields
                    .find_map(|s| s.trim().strip_prefix("ma="))
                    .unwrap_or("86400")
                    .parse::<u64>()
                    .unwrap_or(0)
                    .min(86400);
                if age == 0 {
                    entries.remove(&key);
                    return;
                }
                if entries.len() >= 512 {
                    entries.retain(|_, (_, expiry)| *expiry > Instant::now());
                }
                if entries.len() < 512 {
                    entries.insert(key, (port, Instant::now() + Duration::from_secs(age)));
                }
                return;
            }
        }
    }

    pub fn port(&self, origin: &Url, force: bool) -> Option<u16> {
        let key = origin.origin().ascii_serialization();
        if self
            .unavailable
            .lock()
            .ok()?
            .get(&key)
            .is_some_and(|until| *until > Instant::now())
        {
            return None;
        }
        self.advertised
            .lock()
            .ok()?
            .get(&key)
            .filter(|(_, expiry)| *expiry > Instant::now())
            .map(|(port, _)| *port)
            .or_else(|| {
                if force {
                    origin.port_or_known_default()
                } else {
                    None
                }
            })
    }

    pub fn failed(&self, origin: &Url) {
        if let Ok(mut map) = self.unavailable.lock() {
            map.retain(|_, until| *until > Instant::now());
            if map.len() < 512 {
                map.insert(
                    origin.origin().ascii_serialization(),
                    Instant::now() + Duration::from_secs(30),
                );
            }
        }
    }
}

pub struct Connection {
    _endpoint: Endpoint,
    sender: Sender,
    connection: quinn::Connection,
    port: u16,
}

impl Connection {
    pub fn live(&self, port: u16) -> bool {
        self.port == port && self.connection.close_reason().is_none()
    }

    async fn dial(
        address: SocketAddr,
        name: &str,
        tls: &rustls::ClientConfig,
    ) -> Result<Self, Failure> {
        let mut tls = tls.clone();
        tls.alpn_protocols = vec![b"h3".to_vec()];
        let config = quinn::ClientConfig::new(Arc::new(QuicClientConfig::try_from(tls)?));
        let bind = if address.is_ipv6() {
            "[::]:0"
        } else {
            "0.0.0.0:0"
        };
        let endpoint = Endpoint::client(bind.parse()?)?;
        let connection = endpoint.connect_with(config, address, name)?.await?;
        let (mut driver, sender) =
            h3::client::new(h3_quinn::Connection::new(connection.clone())).await?;
        tokio::spawn(async move {
            std::future::poll_fn(|cx| driver.poll_close(cx)).await;
        });
        Ok(Self {
            _endpoint: endpoint,
            sender,
            connection,
            port: address.port(),
        })
    }

    pub async fn connect(
        router: Arc<Router>,
        origin: &Url,
        port: u16,
        tls: &rustls::ClientConfig,
        interactive: bool,
    ) -> Result<Option<Self>, Failure> {
        let target = origin.clone();
        let addresses =
            tokio::task::spawn_blocking(move || router.udp_targets(&target, port)).await??;
        let name = origin
            .host_str()
            .ok_or("No HTTP/3 host")?
            .trim_matches(['[', ']']);
        let Some(first) = addresses.first() else {
            return Ok(None);
        };
        let other = addresses
            .iter()
            .find(|addr| addr.is_ipv6() != first.is_ipv6());
        for addr in std::iter::once(first).chain(other) {
            if let Ok(Ok(conn)) = timeout(
                Duration::from_millis(if interactive { 120000 } else { 1750 }),
                Self::dial(*addr, name, tls),
            )
            .await
            {
                return Ok(Some(conn));
            }
        }
        Ok(None)
    }

    pub async fn send(&self, req: Request<Incoming>) -> Result<Response<Body>, Failure> {
        let (mut parts, mut body) = req.into_parts();
        parts.version = Version::HTTP_3;
        parts.headers.remove("host");
        let mut sender = self.sender.clone();
        let stream = sender.send_request(Request::from_parts(parts, ())).await?;
        let (mut upload, mut download) = stream.split();
        let sending = tokio::spawn(async move {
            while let Some(frame) = body.frame().await {
                match frame?.into_data() {
                    Ok(bytes) => upload.send_data(bytes).await?,
                    Err(frame) => {
                        if let Ok(trailers) = frame.into_trailers() {
                            upload.send_trailers(trailers).await?;
                            return Ok::<(), Failure>(());
                        }
                    }
                }
            }
            upload.finish().await?;
            Ok(())
        });
        let response = download.recv_response().await?;
        let (tx, rx) = mpsc::channel::<Result<Frame<Bytes>, Failure>>(8);
        tokio::spawn(async move {
            let result: Result<(), Failure> = async {
                while let Some(mut chunk) = download.recv_data().await? {
                    let bytes = chunk.copy_to_bytes(chunk.remaining());
                    if tx.send(Ok(Frame::data(bytes))).await.is_err() {
                        sending.abort();
                        return Ok(());
                    }
                }
                if let Some(trailers) = download.recv_trailers().await? {
                    let _ = tx.send(Ok(Frame::trailers(trailers))).await;
                }
                sending.await??;
                Ok(())
            }
            .await;
            if let Err(error) = result {
                let _ = tx.send(Err(error)).await;
            }
        });
        Ok(response.map(|_| StreamBody::new(ReceiverStream::new(rx)).boxed_unsync()))
    }
}
