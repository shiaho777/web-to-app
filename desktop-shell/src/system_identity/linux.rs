use super::*;
use cryptoki::{
    context::{CInitializeArgs, CInitializeFlags, Pkcs11},
    error::{Error, RvError},
    mechanism::{
        rsa::{PkcsMgfType, PkcsPssParams},
        Mechanism, MechanismType,
    },
    object::{Attribute, AttributeType, CertificateType, ObjectClass, ObjectHandle},
    session::{Session, UserType},
    slot::Slot,
    types::AuthPin,
};
use openssl::{bn::BigNum, ecdsa::EcdsaSig};
use std::sync::{Mutex, OnceLock};

pub struct Provider {
    slot: Slot,
    serial: String,
    id: Vec<u8>,
}

static MODULE_PATH: OnceLock<String> = OnceLock::new();

fn module() -> Result<&'static Pkcs11, ()> {
    static LIB: OnceLock<Pkcs11> = OnceLock::new();
    static INIT: Mutex<()> = Mutex::new(());
    let _guard = INIT.lock().map_err(|_| ())?;
    if let Some(lib) = LIB.get() {
        return Ok(lib);
    }
    for name in [
        "p11-kit-proxy.so",
        "pkcs11/p11-kit-proxy.so",
        "opensc-pkcs11.so",
        "pkcs11/opensc-pkcs11.so",
    ] {
        for dir in ["/usr/lib/x86_64-linux-gnu", "/usr/lib64", "/usr/lib"] {
            let path = format!("{dir}/{name}");
            let Ok(lib) = Pkcs11::new(&path) else {
                continue;
            };
            match lib.initialize(CInitializeArgs::new(CInitializeFlags::OS_LOCKING_OK)) {
                Ok(()) | Err(Error::Pkcs11(RvError::CryptokiAlreadyInitialized, _)) => {
                    MODULE_PATH.set(path).map_err(|_| ())?;
                    LIB.set(lib).map_err(|_| ())?;
                    return LIB.get().ok_or(());
                }
                Err(_) => continue,
            }
        }
    }
    Err(())
}

fn certificates(session: &Session) -> Result<Vec<(Vec<u8>, Vec<u8>)>, ()> {
    let handles = session
        .find_objects(&[
            Attribute::Class(ObjectClass::CERTIFICATE),
            Attribute::CertificateType(CertificateType::X_509),
        ])
        .map_err(|_| ())?;
    let mut entries = Vec::new();
    for handle in handles.into_iter().take(512) {
        let Ok(attrs) = session.get_attributes(handle, &[AttributeType::Id, AttributeType::Value])
        else {
            continue;
        };
        let mut id = Vec::new();
        let mut der = Vec::new();
        for attr in attrs {
            match attr {
                Attribute::Id(bytes) => id = bytes,
                Attribute::Value(bytes) => der = bytes,
                _ => (),
            }
        }
        if !der.is_empty() {
            entries.push((id, der));
        }
    }
    Ok(entries)
}

fn chain(leaf: &[u8], certs: &[(Vec<u8>, Vec<u8>)]) -> Vec<Vec<u8>> {
    let mut items = vec![leaf.to_vec()];
    while items.len() < 16 {
        let Ok((_, cert)) = parse_x509_certificate(items.last().unwrap()) else {
            break;
        };
        let Some((_, der)) = certs.iter().find(|(_, der)| {
            !items.contains(der)
                && parse_x509_certificate(der).is_ok_and(|(_, parent)| {
                    parent.is_ca()
                        && parent.subject() == cert.issuer()
                        && parent.subject() != parent.issuer()
                })
        }) else {
            break;
        };
        items.push(der.clone());
    }
    items
}

pub fn available() -> Result<Vec<Candidate>, ()> {
    let mut items = Vec::new();
    let Ok(lib) = module() else {
        return Ok(items);
    };
    for slot in lib.get_slots_with_token().map_err(|_| ())? {
        let Ok(info) = lib.get_token_info(slot) else {
            continue;
        };
        if info.user_pin_locked() {
            continue;
        }
        let Ok(methods) = lib.get_mechanism_list(slot) else {
            continue;
        };
        let Ok(session) = lib.open_ro_session(slot) else {
            continue;
        };
        let Ok(entries) = certificates(&session) else {
            continue;
        };
        for (id, leaf) in &entries {
            if id.is_empty() {
                continue;
            }
            let provider = Provider {
                slot,
                serial: info.serial_number().into(),
                id: id.clone(),
            };
            let pin = info.login_required() && !info.protected_authentication_path();
            if let Some(mut item) =
                Candidate::new(chain(leaf, &entries), provider, info.label(), pin)
            {
                item.schemes.retain(|s| mechanism(*s, &methods).is_some());
                if !item.schemes.is_empty() {
                    items.push(item);
                }
            }
        }
    }
    Ok(items)
}

pub fn acquire(
    provider: Provider,
    der: &[u8],
    mut pin: zeroize::Zeroizing<String>,
    schemes: &[SignatureScheme],
) -> Result<Arc<dyn rustls::sign::SigningKey>, ()> {
    let lib = module()?;
    let session = lib.open_ro_session(provider.slot).map_err(|_| ())?;
    let info = lib.get_token_info(provider.slot).map_err(|_| ())?;
    if info.serial_number() != provider.serial
        || !certificates(&session)?
            .iter()
            .any(|(id, value)| *id == provider.id && value == der)
    {
        return Err(());
    }
    if info.user_pin_locked() {
        return Err(());
    }
    let secret = if info.protected_authentication_path() || !info.login_required() {
        None
    } else {
        if pin.is_empty() {
            return Err(());
        }
        Some(AuthPin::new(std::mem::take(&mut *pin).into_boxed_str()))
    };
    if info.login_required() {
        match session.login(UserType::User, secret.as_ref()) {
            Ok(()) | Err(Error::Pkcs11(RvError::UserAlreadyLoggedIn, _)) => (),
            Err(_) => return Err(()),
        }
    }
    let keys = session
        .find_objects(&[
            Attribute::Class(ObjectClass::PRIVATE_KEY),
            Attribute::Id(provider.id),
            Attribute::Sign(true),
        ])
        .map_err(|_| ())?;
    let [key] = keys.as_slice() else {
        return Err(());
    };
    let mut methods = lib.get_mechanism_list(provider.slot).map_err(|_| ())?;
    let mut authenticate = false;
    if let Ok(attributes) = session.get_attributes(
        *key,
        &[
            AttributeType::AlwaysAuthenticate,
            AttributeType::AllowedMechanisms,
        ],
    ) {
        for attribute in attributes {
            match attribute {
                Attribute::AlwaysAuthenticate(required) => authenticate = required,
                Attribute::AllowedMechanisms(allowed) if !allowed.is_empty() => {
                    methods.retain(|m| allowed.contains(m))
                }
                _ => (),
            }
        }
    }
    let schemes = schemes
        .iter()
        .copied()
        .filter(|s| mechanism(*s, &methods).is_some())
        .collect::<Vec<_>>();
    if schemes.is_empty() {
        return Err(());
    }
    let auth = authenticate.then(|| Mutex::new(Some(secret)));
    let device = Arc::new(Token {
        session: Mutex::new(session),
        key: *key,
        methods,
        auth,
    });
    Ok(Arc::new(external::Key { device, schemes }))
}

struct Token {
    session: Mutex<Session>,
    key: ObjectHandle,
    methods: Vec<MechanismType>,
    auth: Option<Mutex<Option<Option<AuthPin>>>>,
}

fn sign_authenticated(
    session: &Session,
    key: ObjectHandle,
    method: &Mechanism<'_>,
    data: &[u8],
    pin: Option<AuthPin>,
) -> Result<Vec<u8>, ()> {
    use cryptoki_sys::{CKR_OK, CK_FUNCTION_LIST};
    let provider =
        unsafe { cryptoki_sys::Pkcs11::new(MODULE_PATH.get().ok_or(())?) }.map_err(|_| ())?;
    let mut functions: *mut CK_FUNCTION_LIST = std::ptr::null_mut();
    let sign = unsafe {
        if let Ok(interface) = &provider.C_GetInterface {
            let mut ptr = std::ptr::null_mut();
            if interface(std::ptr::null_mut(), std::ptr::null_mut(), &mut ptr, 0) != CKR_OK
                || ptr.is_null()
            {
                return Err(());
            }
            functions = (*ptr).pFunctionList.cast();
        } else {
            let get = provider.C_GetFunctionList.as_ref().map_err(|_| ())?;
            if get(&mut functions) != CKR_OK {
                return Err(());
            }
        }
        functions.as_ref().and_then(|f| f.C_Sign).ok_or(())?
    };
    session.sign_init(method, key).map_err(|_| ())?;
    session
        .login(UserType::ContextSpecific, pin.as_ref())
        .map_err(|_| ())?;
    drop(pin);
    let mut signature = vec![0u8; 8192];
    let mut size = signature.len() as u64;
    let mut input = data.to_vec();
    let status = unsafe {
        sign(
            session.handle(),
            input.as_mut_ptr(),
            input.len() as u64,
            signature.as_mut_ptr(),
            &mut size,
        )
    };
    if status != CKR_OK || size == 0 || size > signature.len() as u64 {
        return Err(());
    }
    signature.truncate(size as usize);
    Ok(signature)
}

fn mechanism(s: SignatureScheme, methods: &[MechanismType]) -> Option<(Mechanism<'static>, bool)> {
    use Mechanism::*;
    use SignatureScheme::*;
    let pss = || match s {
        RSA_PSS_SHA384 => PkcsPssParams {
            hash_alg: MechanismType::SHA384,
            mgf: PkcsMgfType::MGF1_SHA384,
            s_len: 48u64.into(),
        },
        RSA_PSS_SHA512 => PkcsPssParams {
            hash_alg: MechanismType::SHA512,
            mgf: PkcsMgfType::MGF1_SHA512,
            s_len: 64u64.into(),
        },
        _ => PkcsPssParams {
            hash_alg: MechanismType::SHA256,
            mgf: PkcsMgfType::MGF1_SHA256,
            s_len: 32u64.into(),
        },
    };
    let (combined, raw) = match s {
        RSA_PSS_SHA256 => (Sha256RsaPkcsPss(pss()), RsaPkcsPss(pss())),
        RSA_PSS_SHA384 => (Sha384RsaPkcsPss(pss()), RsaPkcsPss(pss())),
        RSA_PSS_SHA512 => (Sha512RsaPkcsPss(pss()), RsaPkcsPss(pss())),
        RSA_PKCS1_SHA256 => (Sha256RsaPkcs, RsaPkcs),
        RSA_PKCS1_SHA384 => (Sha384RsaPkcs, RsaPkcs),
        RSA_PKCS1_SHA512 => (Sha512RsaPkcs, RsaPkcs),
        ECDSA_NISTP256_SHA256 => (EcdsaSha256, Ecdsa),
        ECDSA_NISTP384_SHA384 => (EcdsaSha384, Ecdsa),
        ECDSA_NISTP521_SHA512 => (EcdsaSha512, Ecdsa),
        _ => return None,
    };
    if methods.contains(&combined.mechanism_type()) {
        Some((combined, false))
    } else if methods.contains(&raw.mechanism_type()) {
        Some((raw, true))
    } else {
        None
    }
}

impl external::Device for Token {
    fn sign(&self, s: SignatureScheme, message: &[u8]) -> Result<Vec<u8>, ()> {
        use SignatureScheme::*;
        let (method, prehash) = mechanism(s, &self.methods).ok_or(())?;
        let mut input = Vec::new();
        let data = if prehash {
            let (prefix, digest) = match s {
                RSA_PSS_SHA384 | RSA_PKCS1_SHA384 | ECDSA_NISTP384_SHA384 => (
                    "3041300d060960864801650304020205000430",
                    sha2::Sha384::digest(message).to_vec(),
                ),
                RSA_PSS_SHA512 | RSA_PKCS1_SHA512 | ECDSA_NISTP521_SHA512 => (
                    "3051300d060960864801650304020305000440",
                    sha2::Sha512::digest(message).to_vec(),
                ),
                _ => (
                    "3031300d060960864801650304020105000420",
                    Sha256::digest(message).to_vec(),
                ),
            };
            if matches!(method, Mechanism::RsaPkcs) {
                input = hex::decode(prefix).map_err(|_| ())?;
            }
            input.extend(digest);
            &input[..]
        } else {
            message
        };
        let session = self.session.lock().map_err(|_| ())?;
        let signature = if let Some(auth) = &self.auth {
            let pin = auth.lock().map_err(|_| ())?.take().ok_or(())?;
            sign_authenticated(&session, self.key, &method, data, pin)?
        } else {
            session.sign(&method, self.key, data).map_err(|_| ())?
        };
        if matches!(
            s,
            ECDSA_NISTP256_SHA256 | ECDSA_NISTP384_SHA384 | ECDSA_NISTP521_SHA512
        ) {
            if !matches!(signature.len(), 64 | 96 | 132) {
                return Err(());
            }
            let (r, s) = signature.split_at(signature.len() / 2);
            return EcdsaSig::from_private_components(
                BigNum::from_slice(r).map_err(|_| ())?,
                BigNum::from_slice(s).map_err(|_| ())?,
            )
            .and_then(|sig| sig.to_der())
            .map_err(|_| ());
        }
        Ok(signature)
    }
}
