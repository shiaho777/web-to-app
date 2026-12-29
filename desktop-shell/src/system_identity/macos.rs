use super::*;
use base64::{engine::general_purpose::STANDARD, Engine};
use std::ffi::{c_char, c_void, CStr};

pub struct Provider;

extern "C" {
    fn wta_identities() -> *mut c_char;
    fn wta_identities_free(p: *mut c_char);
    fn wta_identity_open(der: *const u8, len: usize) -> *mut c_void;
    fn wta_identity_close(key: *mut c_void);
    fn wta_identity_supports(key: *mut c_void, scheme: u16) -> bool;
    fn wta_identity_sign(
        key: *mut c_void,
        scheme: u16,
        message: *const u8,
        len: usize,
        output: *mut u8,
        capacity: usize,
    ) -> usize;
}

pub fn available() -> Result<Vec<Candidate>, ()> {
    let json = unsafe { wta_identities() };
    if json.is_null() {
        return Err(());
    }
    let chains =
        unsafe { serde_json::from_slice::<Vec<Vec<String>>>(CStr::from_ptr(json).to_bytes()) };
    unsafe { wta_identities_free(json) };
    let mut items = Vec::new();
    for encoded in chains.map_err(|_| ())? {
        let chain = encoded
            .iter()
            .map(|item| STANDARD.decode(item))
            .collect::<Result<_, _>>()
            .map_err(|_| ())?;
        if let Some(item) = Candidate::new(chain, Provider, "macOS", false) {
            items.push(item);
        }
    }
    Ok(items)
}

struct Keychain(usize);

impl Drop for Keychain {
    fn drop(&mut self) {
        unsafe { wta_identity_close(self.0 as _) }
    }
}

pub fn acquire(
    _: Provider,
    der: &[u8],
    _: zeroize::Zeroizing<String>,
    schemes: &[SignatureScheme],
) -> Result<Arc<dyn rustls::sign::SigningKey>, ()> {
    let key = unsafe { wta_identity_open(der.as_ptr(), der.len()) };
    if key.is_null() {
        return Err(());
    }
    let device = Arc::new(Keychain(key as usize));
    let schemes = schemes
        .iter()
        .copied()
        .filter(|s| unsafe { wta_identity_supports(key, u16::from(*s)) })
        .collect::<Vec<_>>();
    if schemes.is_empty() {
        return Err(());
    }
    Ok(Arc::new(external::Key { device, schemes }))
}

impl external::Device for Keychain {
    fn sign(&self, scheme: SignatureScheme, message: &[u8]) -> Result<Vec<u8>, ()> {
        let mut output = vec![0; 8192];
        let len = unsafe {
            wta_identity_sign(
                self.0 as _,
                scheme.into(),
                message.as_ptr(),
                message.len(),
                output.as_mut_ptr(),
                output.len(),
            )
        };
        if len == 0 || len > output.len() {
            return Err(());
        }
        output.truncate(len);
        Ok(output)
    }
}
