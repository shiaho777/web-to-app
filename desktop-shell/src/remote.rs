use base64::{engine::general_purpose::STANDARD, Engine};
use ring::{
    rand::{SecureRandom, SystemRandom},
    signature,
};
use rustls::{
    client::{
        danger::{HandshakeSignatureValid, ServerCertVerified, ServerCertVerifier},
        WebPkiServerVerifier,
    },
    pki_types::{CertificateDer, ServerName, UnixTime},
    DigitallySignedStruct, SignatureScheme,
};
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::{
    io::{Read, Write},
    path::Path,
    sync::Arc,
    time::{Duration, SystemTime, UNIX_EPOCH},
};

#[derive(Debug)]
struct Pinned([u8; 32]);

impl ServerCertVerifier for Pinned {
    fn verify_server_cert(
        &self,
        end: &CertificateDer<'_>,
        intermediates: &[CertificateDer<'_>],
        server: &ServerName<'_>,
        ocsp: &[u8],
        now: UnixTime,
    ) -> Result<ServerCertVerified, rustls::Error> {
        if Sha256::digest(end.as_ref())[..] != self.0 {
            return Err(rustls::Error::General(
                "Unexpected verifier certificate".into(),
            ));
        }
        let mut roots = rustls::RootCertStore::empty();
        roots.add(end.clone().into_owned())?;
        for cert in intermediates {
            roots.add(cert.clone().into_owned())?
        }
        WebPkiServerVerifier::builder(Arc::new(roots))
            .build()
            .map_err(|_| rustls::Error::General("Invalid verifier chain".into()))?
            .verify_server_cert(end, intermediates, server, ocsp, now)
    }
    fn verify_tls12_signature(
        &self,
        msg: &[u8],
        cert: &CertificateDer<'_>,
        signature: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, rustls::Error> {
        rustls::crypto::verify_tls12_signature(
            msg,
            cert,
            signature,
            &rustls::crypto::ring::default_provider().signature_verification_algorithms,
        )
    }
    fn verify_tls13_signature(
        &self,
        msg: &[u8],
        cert: &CertificateDer<'_>,
        signature: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, rustls::Error> {
        rustls::crypto::verify_tls13_signature(
            msg,
            cert,
            signature,
            &rustls::crypto::ring::default_provider().signature_verification_algorithms,
        )
    }
    fn supported_verify_schemes(&self) -> Vec<SignatureScheme> {
        rustls::crypto::ring::default_provider()
            .signature_verification_algorithms
            .supported_schemes()
    }
}

pub fn client(pin: Option<&str>) -> Result<reqwest::blocking::Client, Box<dyn std::error::Error>> {
    if rustls::crypto::CryptoProvider::get_default().is_none() {
        let _ = rustls::crypto::ring::default_provider().install_default();
    }
    let mut builder = reqwest::blocking::Client::builder()
        .no_proxy()
        .timeout(Duration::from_secs(15))
        .connect_timeout(Duration::from_secs(8))
        .redirect(reqwest::redirect::Policy::none());
    if let Some(digest) = pin {
        let mut fingerprint = [0u8; 32];
        hex::decode_to_slice(digest, &mut fingerprint)?;
        let tls = rustls::ClientConfig::builder()
            .dangerous()
            .with_custom_certificate_verifier(Arc::new(Pinned(fingerprint)))
            .with_no_client_auth();
        builder = builder.tls_backend_preconfigured(tls)
    }
    Ok(builder.build()?)
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct Remote {
    verify_url: String,
    public_key: String,
    pin: Option<String>,
    device_bound: bool,
    deliver_url: bool,
    aes_key: Option<String>,
    package_name: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Reply {
    ok: bool,
    expires_at: Option<u64>,
    remaining_uses: Option<i32>,
    nonce: String,
    sig: String,
    url: Option<String>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct Signed<'a> {
    ok: bool,
    expires_at: u64,
    remaining_uses: i32,
    nonce: &'a str,
    #[serde(skip_serializing_if = "Option::is_none")]
    url: Option<&'a str>,
}

pub(crate) fn device_id(dir: &Path) -> Option<String> {
    std::fs::create_dir_all(dir).ok()?;
    let file = dir.join("device-id");
    if !file.exists() {
        let mut bytes = [0u8; 24];
        SystemRandom::new().fill(&mut bytes).ok()?;
        let mut temp = tempfile::NamedTempFile::new_in(dir).ok()?;
        temp.write_all(&bytes).ok()?;
        if let Err(e) = temp.persist_noclobber(&file) {
            if e.error.kind() != std::io::ErrorKind::AlreadyExists {
                return None;
            }
        }
    }
    let bytes = std::fs::read(file).ok()?;
    (bytes.len() == 24).then(|| hex::encode(bytes))
}

impl Remote {
    pub fn verify(&self, dir: &Path, code: &str) -> Option<Option<String>> {
        let endpoint = tauri::Url::parse(&self.verify_url).ok()?;
        if endpoint.scheme() != "https"
            || !endpoint.username().is_empty()
            || endpoint.password().is_some()
            || endpoint.fragment().is_some()
        {
            return None;
        }
        let mut bytes = [0u8; 24];
        SystemRandom::new().fill(&mut bytes).ok()?;
        let nonce = STANDARD.encode(bytes);
        let now = || {
            SystemTime::now()
                .duration_since(UNIX_EPOCH)
                .ok()
                .and_then(|v| u64::try_from(v.as_millis()).ok())
        };
        let body = serde_json::json!({"code":code,"deviceId":device_id(dir)?,"packageName":self.package_name,"nonce":nonce,"ts":now()?,"deviceBound":self.device_bound});
        let response = client(self.pin.as_deref())
            .ok()?
            .post(endpoint)
            .header("Content-Type", "application/json; charset=utf-8")
            .body(body.to_string())
            .send()
            .ok()?;
        if !response.status().is_success() {
            return None;
        }
        let mut data = Vec::new();
        response.take(65537).read_to_end(&mut data).ok()?;
        if data.len() > 65536 {
            return None;
        }
        let reply: Reply = serde_json::from_slice(&data).ok()?;
        if reply.nonce != nonce
            || !reply.ok
            || reply
                .expires_at
                .is_some_and(|value| now().is_none_or(|t| value <= t))
        {
            return None;
        }
        let signed = Signed {
            ok: reply.ok,
            expires_at: reply.expires_at.unwrap_or(0),
            remaining_uses: reply.remaining_uses.unwrap_or(-1),
            nonce: &nonce,
            url: if self.deliver_url {
                Some(reply.url.as_deref()?)
            } else {
                None
            },
        };
        let message = serde_json::to_string(&signed)
            .ok()?
            .replace('\u{2028}', "\\u2028")
            .replace('\u{2029}', "\\u2029");
        let der = STANDARD.decode(&self.public_key).ok()?;
        let prefix = hex::decode("3059301306072a8648ce3d020106082a8648ce3d030107034200").ok()?;
        let point = der.strip_prefix(&prefix[..])?;
        signature::UnparsedPublicKey::new(&signature::ECDSA_P256_SHA256_ASN1, point)
            .verify(message.as_bytes(), &STANDARD.decode(reply.sig).ok()?)
            .ok()?;
        if !self.deliver_url {
            return Some(None);
        }
        let mut address = reply.url?;
        if let Some(encoded) = &self.aes_key {
            let key = super::access::Key::new(STANDARD.decode(encoded).ok()?.try_into().ok()?);
            address = String::from_utf8(super::access::open(
                &key,
                "",
                &STANDARD.decode(address).ok()?,
            )?)
            .ok()?;
        }
        let url = tauri::Url::parse(&address).ok()?;
        if url.scheme() != "https" || !url.username().is_empty() || url.password().is_some() {
            return None;
        }
        Some(Some(address))
    }
}
