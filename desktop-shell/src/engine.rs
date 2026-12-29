use flate2::read::GzDecoder;
use serde::Deserialize;
use sha2::{Digest, Sha256};
use std::error::Error;
use std::fs::{self, File};
use std::io::{self, BufReader, Read};
use std::path::{Component, Path, PathBuf};
use std::process::Command;

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub struct Pack {
    pub kind: String,
    target: String,
    pub digest: String,
    bytes: u64,
    expanded: u64,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct Manifest {
    format: u32,
    kind: String,
    target: String,
    binary: String,
    entries: Vec<(String,u64,bool,String)>,
}

pub struct Engine {
    pub root: PathBuf,
    pub binary: PathBuf,
}

fn sha256(file: &mut File) -> io::Result<String> {
    let mut hash = Sha256::new();
    io::copy(file, &mut hash)?;
    Ok(hex::encode(hash.finalize()))
}

fn private_path(root: &Path, name: &str) -> Result<PathBuf,Box<dyn Error>> {
    if name.is_empty() || name.contains([':', '\\', '\0']) || name.split('/').any(|p| p.is_empty() || p == "." || p == "..") {
        return Err("Invalid runtime path".into());
    }
    let mut path = root.to_owned();
    for component in Path::new(name).components() {
        let Component::Normal(part) = component else { return Err("Absolute runtime path".into()) };
        path.push(part);
        if path.is_symlink() {
            return Err("Unexpected runtime link".into());
        }
    }
    Ok(path)
}

fn populate(src: &mut impl Read, target: &Path, meta: &Manifest) -> Result<(),Box<dyn Error>> {
    for (name,size,executable,digest) in &meta.entries {
        let file = private_path(target,name)?;
        fs::create_dir_all(file.parent().ok_or("Missing parent")?)?;
        let mut writer = File::create_new(&file)?;
        if io::copy(&mut (&mut *src).take(*size),&mut writer)? != *size {
            return Err("Truncated runtime entry".into());
        }
        drop(writer);
        if sha256(&mut File::open(&file)?)? != *digest {
            return Err("Runtime entry digest mismatch".into());
        }
        #[cfg(unix)]
        {
            use std::os::unix::fs::PermissionsExt;
            fs::set_permissions(&file,fs::Permissions::from_mode(if *executable {0o700} else {0o600}))?;
        }
        #[cfg(windows)]
        let _ = executable;
    }
    if src.read(&mut [0u8])? != 0 {
        return Err("Trailing runtime data".into());
    }
    Ok(())
}

fn intact(root: &Path, manifest: &Manifest) -> bool {
    if !root.is_dir() || root.is_symlink() { return false; }
    for (name,size,_,digest) in &manifest.entries {
        let Ok(path) = private_path(root,name) else { return false };
        let Ok(mut file) = File::open(&path) else { return false };
        if !file.metadata().is_ok_and(|meta| meta.is_file() && meta.len() == *size) ||
            !sha256(&mut file).is_ok_and(|actual| actual == *digest) {
            return false;
        }
    }
    true
}

impl Pack {
    pub fn install(&self, runtime: &Path, data: &Path, project: &str) -> Result<Engine, Box<dyn Error>> {
        let target = match (std::env::consts::OS,std::env::consts::ARCH) {
            ("windows","x86_64") => "WINDOWS_X64",
            ("macos","aarch64") => "MACOS_ARM64",
            ("linux","x86_64") => "LINUX_X64",
            _ => return Err("Unknown runtime platform".into()),
        };
        let kind = match project {
            "NODEJS_APP" => "node",
            "PYTHON_APP" => "python",
            "WORDPRESS" | "PHP_APP" => "php",
            "GO_APP" => "go",
            "GECKO" => "gecko",
            "GODOT" => "godot",
            _ => return Err("Unknown server type".into()),
        };
        if self.kind != kind || self.target != target || self.expanded > 2_147_483_648 || self.bytes > 2_147_483_648 {
            return Err("Incompatible runtime".into());
        }
        let archive = runtime.join(if kind == "gecko" { "gecko.wtr" } else { "engine.wtr" });
        if archive.is_symlink() || !archive.is_file() {
            return Err("Missing runtime".into());
        }
        let mut file = File::open(archive)?;
        if file.metadata()?.len() != self.bytes || sha256(&mut file)? != self.digest {
            return Err("Runtime digest mismatch".into());
        }
        std::io::Seek::rewind(&mut file)?;
        let mut stream = BufReader::new(GzDecoder::new(BufReader::new(file)));
        let mut header = [0u8;8];
        stream.read_exact(&mut header)?;
        let size = u32::from_be_bytes(header[4..].try_into()?) as usize;
        if &header[..4] != b"WTR1" || size > 16_777_216 {
            return Err("Invalid runtime header".into());
        }
        let mut bytes = vec![0;size];
        stream.read_exact(&mut bytes)?;
        let manifest: Manifest = serde_json::from_slice(&bytes)?;
        if manifest.format != 1 || manifest.kind != kind || manifest.target != target ||
            manifest.entries.len() > 100000 ||
            !manifest.entries.iter().any(|entry| entry.0 == manifest.binary && entry.2) ||
            manifest.entries.iter().try_fold(0u64,|n,e| n.checked_add(e.1)) != Some(self.expanded) {
            return Err("Invalid runtime inventory".into());
        }
        let directory = data.join("webtoapp-engine-pack-v1");
        fs::create_dir_all(&directory)?;
        if directory.is_symlink() { return Err("Invalid runtime directory".into()); }
        let root = directory.join(&self.digest);
        if !intact(&root,&manifest) {
            let stage = tempfile::Builder::new().prefix("install-").tempdir_in(&directory)?;
            populate(&mut stream,stage.path(),&manifest)?;
            if root.exists() && !intact(&root,&manifest) {
                let old = tempfile::Builder::new().prefix("corrupt-").tempdir_in(&directory)?;
                fs::rename(&root,old.path().join("engine"))?;
            }
            if let Err(error) = fs::rename(stage.path(),&root) {
                if !intact(&root,&manifest) { return Err(error.into()); }
            }
        }
        let binary = private_path(&root,&manifest.binary)?;
        Ok(Engine {root,binary})
    }
}

impl Engine {
    pub fn command(&self) -> Result<Command,Box<dyn Error>> {
        let mut cmd = Command::new(&self.binary);
        #[cfg(windows)]
        {
            use std::os::windows::process::CommandExt;
            cmd.creation_flags(0x08000000);
        }
        let mut path = vec![self.root.join("bin"), self.root.clone()];
        #[cfg(windows)]
        if let Some(windows) = std::env::var_os("SystemRoot") {
            path.push(PathBuf::from(windows).join("System32"));
        }
        #[cfg(unix)]
        path.extend([PathBuf::from("/usr/bin"), PathBuf::from("/bin")]);
        cmd.env("PATH",std::env::join_paths(path)?);
        for key in ["NODE_OPTIONS","NODE_PATH","PYTHONPATH","PYTHONHOME","PYTHONUSERBASE","PHP_INI_SCAN_DIR",
            "PHPRC","GOFLAGS","GOENV","GOWORK","GOROOT","GOPATH","GOTOOLCHAIN","LD_PRELOAD","DYLD_INSERT_LIBRARIES"] {
            cmd.env_remove(key);
        }
        #[cfg(target_os = "linux")]
        cmd.env("LD_LIBRARY_PATH",self.root.join("lib"));
        Ok(cmd)
    }
}
