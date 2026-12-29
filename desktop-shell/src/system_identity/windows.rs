use super::*;
use rustls_cng::{
    signer::CngSigningKey,
    store::{CertStore, CertStoreType},
};

pub struct Provider(CertStoreType);

pub fn available() -> Result<Vec<Candidate>, ()> {
    let mut items = Vec::new();
    let mut seen = std::collections::HashSet::new();
    for (kind, name) in [
        (CertStoreType::CurrentUser, "Windows · CurrentUser"),
        (CertStoreType::LocalMachine, "Windows · LocalMachine"),
    ] {
        let Ok(store) = CertStore::open(kind, "MY") else {
            continue;
        };
        let Ok(certs) = store.find_all() else {
            continue;
        };
        for cert in certs {
            let mut size = 0;
            if unsafe {
                CertGetCertificateContextProperty(
                    cert.inner() as *const _ as _,
                    2,
                    std::ptr::null_mut(),
                    &mut size,
                )
            } == 0
            {
                continue;
            }
            let Ok(chain) = cert.as_chain_der() else {
                continue;
            };
            if chain.first().map(Vec::as_slice) != Some(cert.as_der())
                || !seen.insert(Sha256::digest(cert.as_der()))
            {
                continue;
            }
            if let Some(item) = Candidate::new(chain, Provider(kind), name, false) {
                items.push(item);
            }
        }
    }
    Ok(items)
}

#[link(name = "crypt32")]
extern "system" {
    fn CertGetCertificateContextProperty(
        cert: *const std::ffi::c_void,
        id: u32,
        data: *mut std::ffi::c_void,
        size: *mut u32,
    ) -> i32;
}

pub fn acquire(
    provider: Provider,
    der: &[u8],
    _: zeroize::Zeroizing<String>,
    _: &[SignatureScheme],
) -> Result<Arc<dyn rustls::sign::SigningKey>, ()> {
    let store = CertStore::open(provider.0, "MY").map_err(|_| ())?;
    let certs = store.find_by_sha256(Sha256::digest(der)).map_err(|_| ())?;
    let cert = certs.iter().find(|cert| cert.as_der() == der).ok_or(())?;
    let key = cert.acquire_key(false).map_err(|_| ())?;
    Ok(Arc::new(CngSigningKey::new(key).map_err(|_| ())?))
}
