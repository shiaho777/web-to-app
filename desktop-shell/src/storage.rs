use super::Project;
use serde::Deserialize;
use std::error::Error;
use std::fs::{self,File,OpenOptions};
use std::io::{self,Read,Write};
use std::path::{Path,PathBuf};
use std::process::{Child,Command,Stdio};

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub struct Documents {
    shared: bool,
    downloads: bool,
    data: bool,
    logs: bool,
    writable: bool,
}

fn folder(root: &Path, name: &str) -> io::Result<PathBuf> {
    let path = root.join(name);
    fs::create_dir_all(&path)?;
    if path.is_symlink() || !path.is_dir() {
        return Err(io::Error::new(io::ErrorKind::InvalidInput,"Invalid application directory"));
    }
    Ok(path)
}

pub fn shared_downloads(project: &Project) -> bool {
    !project.private_downloads && project.documents.as_ref().is_some_and(|d| d.writable && d.downloads)
}

pub fn downloads(project: &Project) -> io::Result<PathBuf> {
    folder(&public(project)?,"Downloads")
}

fn public(project: &Project) -> io::Result<PathBuf> {
    let root = dirs::document_dir().ok_or(io::ErrorKind::NotFound)?;
    folder(&folder(&root,"WebToApp")?,&project.identifier)
}

fn destination(project: &Project, storage: &Path, command: &mut Command) -> io::Result<()> {
    let Some(config) = &project.documents else { return Ok(()) };
    command.env("WTA_DOCUMENTS_WRITABLE",if config.writable { "1" } else { "0" });
    if config.shared || config.data {
        let base = if config.writable { public(project)? } else { storage.to_path_buf() };
        if config.shared { command.env("WTA_SHARED_DIR",folder(&base,"Shared")?); }
        if config.data { command.env("WTA_RUNTIME_DATA",folder(&base,"Data")?); }
    }
    if config.downloads {
        let path = if shared_downloads(project) { downloads(project)? } else { folder(storage,"Downloads")? };
        command.env("WTA_DOWNLOAD_DIR",path);
    }
    if config.logs { command.env("WTA_LOG_DIR",folder(storage,"Logs")?); }
    Ok(())
}

fn log_file(path: &Path) -> io::Result<File> {
    let mut options = OpenOptions::new();
    options.create_new(true).write(true);
    #[cfg(unix)]
    {
        use std::os::unix::fs::OpenOptionsExt;
        options.mode(0o600);
    }
    options.open(path)
}

fn drain(mut stream: impl Read + Send + 'static, mut log: File) {
    std::thread::spawn(move || {
        let mut buffer = [0u8;16384];
        let mut size = 0;
        let mut writing = true;
        loop {
            let count = match stream.read(&mut buffer) {
                Ok(0) => break,
                Ok(n) => n,
                Err(error) if error.kind()==io::ErrorKind::Interrupted => continue,
                Err(error) => { eprintln!("Runtime output: {error}"); break; }
            };
            if !writing { continue; }
            if size + count > 4 * 1024 * 1024 {
                use std::io::Seek;
                if log.rewind().and_then(|_| log.set_len(0)).is_err() {
                    writing = false;
                    eprintln!("Cannot rotate runtime log");
                    continue;
                }
                size = 0;
            }
            if let Err(error) = log.write_all(&buffer[..count]) {
                writing = false;
                eprintln!("Runtime log: {error}");
            }
            size += count;
        }
    });
}

pub fn spawn(command:&mut Command,project:&Project,label:&str,storage:&Path) -> Result<Child,Box<dyn Error>> {
    if label=="server" { destination(project,storage,command)?; }
    if !project.diagnostics { return Ok(command.spawn()?); }
    let root = folder(storage,"Logs")?;
    let mut previous = fs::read_dir(&root)?.collect::<io::Result<Vec<_>>>()?;
    let prefix = format!("{label}-");
    previous.retain(|entry| {
        let name = entry.file_name();
        let name = name.to_string_lossy();
        let stamp = name.strip_prefix(&prefix).and_then(|s|s.strip_suffix(".out.log").or_else(||s.strip_suffix(".err.log")));
        stamp.is_some_and(|s|s.parse::<u128>().is_ok()) && entry.path().is_file() && !entry.path().is_symlink()
    });
    previous.sort_by_key(|file|file.file_name());
    for old in previous.iter().rev().skip(4) {
        if let Err(error) = fs::remove_file(old.path()) { eprintln!("Log cleanup: {error}"); }
    }
    let stamp = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH)?.as_nanos();
    let stdout = log_file(&root.join(format!("{prefix}{stamp}.out.log")))?;
    let stderr = log_file(&root.join(format!("{prefix}{stamp}.err.log")))?;
    let mut child = command.stdout(Stdio::piped()).stderr(Stdio::piped()).spawn()?;
    if let Some(pipe) = child.stdout.take() { drain(pipe,stdout); }
    if let Some(pipe) = child.stderr.take() { drain(pipe,stderr); }
    Ok(child)
}
