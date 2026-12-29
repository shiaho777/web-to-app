use rustls::{pki_types::CertificateDer, sign::CertifiedKey, SignatureScheme};
use sha2::{Digest, Sha256};
use std::sync::Arc;
use x509_parser::prelude::*;

#[cfg(target_os = "linux")]
#[path = "system_identity/linux.rs"]
mod platform;
#[cfg(target_os = "macos")]
#[path = "system_identity/macos.rs"]
mod platform;
#[cfg(windows)]
#[path = "system_identity/windows.rs"]
mod platform;

pub struct Candidate {
    pub label: String,
    pub pin: bool,
    chain: Vec<Vec<u8>>,
    provider: platform::Provider,
    schemes: Vec<SignatureScheme>,
}

impl Candidate {
    fn new(
        chain: Vec<Vec<u8>>,
        provider: platform::Provider,
        source: &str,
        pin: bool,
    ) -> Option<Self> {
        use SignatureScheme::*;
        if chain.len() > 16 {
            return None;
        }
        let der = chain.first()?;
        let (_, cert) = parse_x509_certificate(der).ok()?;
        if !cert.validity().is_valid()
            || cert.basic_constraints().ok()?.is_some_and(|c| c.value.ca)
            || cert
                .key_usage()
                .ok()?
                .is_some_and(|c| !c.value.digital_signature())
            || cert
                .extended_key_usage()
                .ok()?
                .is_some_and(|c| !c.value.any && !c.value.client_auth)
        {
            return None;
        }
        let alg = &cert.public_key().algorithm;
        let schemes = match alg.algorithm.to_id_string().as_str() {
            "1.2.840.113549.1.1.1" => vec![
                RSA_PSS_SHA256,
                RSA_PSS_SHA384,
                RSA_PSS_SHA512,
                RSA_PKCS1_SHA256,
                RSA_PKCS1_SHA384,
                RSA_PKCS1_SHA512,
            ],
            "1.2.840.10045.2.1" => match alg
                .parameters
                .as_ref()?
                .as_oid()
                .ok()?
                .to_id_string()
                .as_str()
            {
                "1.2.840.10045.3.1.7" => vec![ECDSA_NISTP256_SHA256],
                "1.3.132.0.34" => vec![ECDSA_NISTP384_SHA384],
                "1.3.132.0.35" => vec![ECDSA_NISTP521_SHA512],
                _ => return None,
            },
            _ => return None,
        };
        let fingerprint = hex::encode(Sha256::digest(der));
        let label = format!("{} · {} · {}", cert.subject(), source, &fingerprint[..16]);
        Some(Self {
            label,
            pin,
            chain,
            provider,
            schemes,
        })
    }

    pub fn acquire(self, pin: zeroize::Zeroizing<String>) -> Result<Arc<CertifiedKey>, ()> {
        let signer = platform::acquire(self.provider, &self.chain[0], pin, &self.schemes)?;
        if signer.choose_scheme(&self.schemes).is_none() {
            return Err(());
        }
        let certs = self.chain.into_iter().map(CertificateDer::from).collect();
        let key = CertifiedKey::new(certs, signer);
        if key.key.public_key().is_some() {
            key.keys_match().map_err(|_| ())?;
        }
        Ok(Arc::new(key))
    }
}

pub fn available(issuers: &[Vec<u8>], offered: &[SignatureScheme]) -> Result<Vec<Candidate>, ()> {
    let mut items = platform::available()?;
    items.retain_mut(|item| {
        item.schemes.retain(|scheme| offered.contains(scheme));
        !item.schemes.is_empty()
            && (issuers.is_empty()
                || item.chain.iter().any(|der| {
                    parse_x509_certificate(der).is_ok_and(|(_, c)| {
                        issuers
                            .iter()
                            .any(|dn| dn.as_slice() == c.issuer().as_raw())
                    })
                }))
    });
    items.sort_by(|a, b| a.label.cmp(&b.label));
    items.truncate(128);
    Ok(items)
}

#[cfg(not(windows))]
mod external {
    use super::*;
    use rustls::{
        sign::{Signer, SigningKey},
        SignatureAlgorithm,
    };

    pub trait Device: Send + Sync {
        fn sign(&self, scheme: SignatureScheme, message: &[u8]) -> Result<Vec<u8>, ()>;
    }

    #[derive(Clone)]
    pub struct Key {
        pub device: Arc<dyn Device>,
        pub schemes: Vec<SignatureScheme>,
    }
    impl std::fmt::Debug for Key {
        fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
            f.write_str("SystemIdentity")
        }
    }
    impl SigningKey for Key {
        fn choose_scheme(&self, offered: &[SignatureScheme]) -> Option<Box<dyn Signer>> {
            let scheme = self.schemes.iter().find(|s| offered.contains(s))?;
            Some(Box::new(Operation(self.clone(), *scheme)))
        }
        fn algorithm(&self) -> SignatureAlgorithm {
            match self.schemes[0] {
                SignatureScheme::ECDSA_NISTP256_SHA256
                | SignatureScheme::ECDSA_NISTP384_SHA384
                | SignatureScheme::ECDSA_NISTP521_SHA512 => SignatureAlgorithm::ECDSA,
                _ => SignatureAlgorithm::RSA,
            }
        }
    }
    #[derive(Debug)]
    struct Operation(Key, SignatureScheme);
    impl Signer for Operation {
        fn scheme(&self) -> SignatureScheme {
            self.1
        }
        fn sign(&self, message: &[u8]) -> Result<Vec<u8>, rustls::Error> {
            self.0
                .device
                .sign(self.1, message)
                .map_err(|_| rustls::Error::General("Client identity signing failed".into()))
        }
    }
}
