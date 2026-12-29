use rcgen::{
    BasicConstraints, CertificateParams, CertifiedIssuer, DistinguishedName, DnType, IsCa, KeyPair,
    KeyUsagePurpose,
};
use std::{
    error::Error,
    ffi::CString,
    fs::{self, File},
    os::unix::ffi::OsStrExt,
    path::Path,
    sync::OnceLock,
};

static ISSUER: OnceLock<CertifiedIssuer<'static, KeyPair>> = OnceLock::new();

pub fn prepare() -> Result<(), Box<dyn Error>> {
    let mut params = CertificateParams::default();
    params.is_ca = IsCa::Ca(BasicConstraints::Constrained(0));
    params.key_usages = vec![KeyUsagePurpose::KeyCertSign, KeyUsagePurpose::CrlSign];
    params.distinguished_name = DistinguishedName::new();
    params
        .distinguished_name
        .push(DnType::CommonName, "WebToApp temporary project authority");
    params.not_before = time::OffsetDateTime::now_utc() - time::Duration::minutes(5);
    params.not_after = params.not_before + time::Duration::days(60);
    let issuer = CertifiedIssuer::self_signed(params, KeyPair::generate()?)?;
    ISSUER
        .set(issuer)
        .map_err(|_| "Duplicate browser network session")?;
    Ok(())
}

pub fn issue(params: CertificateParams, key: &KeyPair) -> Result<rcgen::Certificate, rcgen::Error> {
    match ISSUER.get() {
        Some(issuer) => params.signed_by(key, issuer),
        None => params.self_signed(key),
    }
}

extern "C" {
    fn wta_nss_trust(
        home: *const std::ffi::c_char,
        db: *const std::ffi::c_char,
        der: *const u8,
        length: u32,
    ) -> i32;
}

pub struct Trust {
    _lock: File,
    home: CString,
    db: CString,
}

impl Trust {
    pub fn open(exe: &Path, profile: &Path) -> Result<Self, Box<dyn Error>> {
        if profile.is_symlink() {
            return Err("Invalid browser profile".into());
        }
        let lock = fs::OpenOptions::new()
            .read(true)
            .write(true)
            .create(true)
            .truncate(false)
            .open(profile.join(".network-lock"))?;
        lock.try_lock()
            .map_err(|_| "The browser profile is in use")?;
        let home = exe.parent().ok_or("Missing browser directory")?;
        let db = format!(
            "sql:{}",
            profile.to_str().ok_or("Invalid browser directory")?
        );
        let trust = Self {
            _lock: lock,
            home: CString::new(home.as_os_str().as_bytes())?,
            db: CString::new(db)?,
        };
        if let Some(issuer) = ISSUER.get() {
            let der = issuer.der();
            let result = unsafe {
                wta_nss_trust(
                    trust.home.as_ptr(),
                    trust.db.as_ptr(),
                    der.as_ptr(),
                    der.len().try_into()?,
                )
            };
            if result != 0 {
                return Err(format!(
                    "Unable to initialize the project certificate store ({result})"
                )
                .into());
            }
        }
        Ok(trust)
    }
}

impl Drop for Trust {
    fn drop(&mut self) {
        if ISSUER.get().is_some()
            && unsafe { wta_nss_trust(self.home.as_ptr(), self.db.as_ptr(), std::ptr::null(), 0) }
                != 0
        {
            eprintln!("Could not remove the expired project trust entry");
        }
    }
}
