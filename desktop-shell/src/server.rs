use super::access::{self, Key};
use super::Project;
use super::engine::{Engine, Pack};
use serde::Deserialize;
use sha2::{Digest, Sha256};
use std::collections::HashMap;
use std::error::Error;
use std::fs;
use std::net::{Ipv4Addr, TcpListener, TcpStream};
use std::path::{Component, Path, PathBuf};
use std::process::{Child, Command};
use std::time::{Duration, Instant};
use tauri::Url;

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct Config {
    kind: String,
    entry: String,
    root: String,
    module: String,
    #[serde(default)]
    factory: bool,
    framework: String,
    env: HashMap<String,String>,
    port: u16,
    #[serde(default)]
    reassign: bool,
    revision: String,
    engine: Pack,
    #[serde(default)]
    native: super::native::Native,
}

pub struct Service {
    child: Child,
    _workspace: tempfile::TempDir,
}

impl Drop for Service {
    fn drop(&mut self) {
        if self.child.try_wait().ok().flatten().is_none() {
            if let Err(error) = self.child.kill() {
                eprintln!("Server shutdown: {error}");
            }
            if let Err(error) = self.child.wait() {
                eprintln!("Server cleanup: {error}");
            }
        }
    }
}

fn files(root: &Path, directory: &Path, paths: &mut Vec<String>) -> Result<(),Box<dyn Error>> {
    for item in fs::read_dir(directory)? {
        let item = item?;
        let kind = item.file_type()?;
        if kind.is_dir() {
            files(root,&item.path(),paths)?;
        } else if kind.is_file() {
            let path = item.path();
            let relative = path.strip_prefix(root)?.to_str().ok_or("Invalid file name")?.replace('\\',"/");
            paths.push(relative);
        } else {
            return Err("Unexpected server file".into());
        }
    }
    Ok(())
}

fn path_in(root: &Path, relative: &str) -> Result<PathBuf,Box<dyn Error>> {
    let path = Path::new(relative);
    if relative.contains([':', '\\']) || !path.components().all(|part| matches!(part,Component::Normal(_))) {
        return Err("Invalid project path".into());
    }
    Ok(root.join(path))
}

fn extract(source: &Path, target: &Path, key: Option<&Key>, revision: &str) -> Result<(),Box<dyn Error>> {
    if source.is_symlink() {
        return Err("Invalid server directory".into());
    }
    let mut paths = Vec::new();
    files(source,source,&mut paths)?;
    paths.sort_by(|a,b| a.encode_utf16().cmp(b.encode_utf16()));
    let mut digest = Sha256::new();
    for name in paths {
        let dest = path_in(target,&name)?;
        fs::create_dir_all(dest.parent().ok_or("Invalid file name")?)?;
        let data = fs::read(path_in(source,&name)?)?;
        let data = match key {
            Some(key) => access::open(key,&format!("server/{name}"),&data).ok_or("Cannot open server file")?,
            None => data,
        };
        digest.update(name.as_bytes());
        digest.update([0u8]);
        digest.update(Sha256::digest(&data));
        fs::write(&dest,data)?;
        #[cfg(unix)]
        if name.starts_with("node_modules/") && (name.ends_with("/bin/esbuild") ||
            name.ends_with("/bin/ffmpeg") || name.ends_with("/bin/ffprobe")) {
            use std::os::unix::fs::PermissionsExt;
            fs::set_permissions(dest,fs::Permissions::from_mode(0o700))?;
        }
    }
    if hex::encode(digest.finalize()) != revision {
        return Err("Incomplete server package".into());
    }
    Ok(())
}

fn node_packages(engine: &Engine, parent: &Path) -> Result<(),Box<dyn Error>> {
    let source = engine.root.join("node_modules");
    if !source.is_dir() { return Ok(()); }
    let packages = parent.join("node_modules");
    if packages.exists() {
        if packages.is_symlink() || !packages.is_dir() { return Err("Invalid Node package cache".into()); }
        return Ok(());
    }
    let stage = tempfile::Builder::new().prefix("modules-").tempdir_in(parent)?;
    let mut entries = Vec::new();
    files(&source,&source,&mut entries)?;
    for name in entries {
        let dest = path_in(stage.path(),&name)?;
        fs::create_dir_all(dest.parent().ok_or("Invalid package path")?)?;
        fs::copy(path_in(&source,&name)?,dest)?;
    }
    if let Err(error) = fs::rename(stage.path(),&packages) {
        if packages.is_symlink() || !packages.is_dir() { return Err(error.into()); }
    }
    Ok(())
}

fn start_command(config: &Config, engine: &Engine, directory: &Path, work: &Path, cache: &Path, port: u16) -> Result<Command,Box<dyn Error>> {
    let address = format!("127.0.0.1:{port}");
    let port = port.to_string();
    let entry = path_in(directory,&config.entry)?;
    if config.kind != "GO_APP" && !entry.is_file() {
        return Err("Server entry not found".into());
    }
    let mut cmd = match config.kind.as_str() {
        "NODEJS_APP" => {
            node_packages(engine,directory.parent().ok_or("Invalid Node project")?)?;
            let mut node = engine.command()?;
            config.native.node(&mut node,directory,work,engine)?;
            node.env("NODE_ENV","production");
            let preload = work.join("webtoapp.cjs");
            fs::write(&preload,include_bytes!("server-node.cjs"))?;
            node.arg("--require").arg(preload).arg("--").arg(entry);
            node
        }
        "PYTHON_APP" => {
            let mut python = engine.command()?;
            config.native.python(&mut python,directory,work,engine)?;
            python.env("PYTHONHOME",&engine.root)
                .env("PYTHONNOUSERSITE","1")
                .env("PYTHONDONTWRITEBYTECODE","1")
                .env("PYTHONUTF8","1")
                .env("PYTHONUNBUFFERED","1");
            if matches!(config.framework.as_str(),"fastapi"|"starlette"|"asgi"|"flask"|"quart"|"litestar"|"waitress"|"wsgi") {
                let module = if config.module.is_empty() {
                    config.entry.trim_end_matches(".py").replace('/',".")
                } else { config.module.clone() };
                if module.starts_with('-') || !module.bytes().all(|c| c.is_ascii_alphanumeric() || b":._".contains(&c)) {
                    return Err("Invalid Python module".into());
                }
                let app = if module.contains(':') { module } else { format!("{module}:app") };
                if config.framework == "flask" {
                    python.args(["-m","flask","--app",&app,"run","--no-reload","--host","127.0.0.1","--port",&port]);
                } else if matches!(config.framework.as_str(),"waitress"|"wsgi") {
                    python.args(["-m","waitress","--host=127.0.0.1",&format!("--port={port}"),&app]);
                } else {
                    python.args(["-m","uvicorn",&app,"--host","127.0.0.1","--port",&port]);
                    if config.factory { python.arg("--factory"); }
                }
            } else if config.framework == "django" {
                python.arg(entry).args(["runserver",&address,"--noreload"]);
            } else {
                let bootstrap = work.join("webtoapp.py");
                fs::write(&bootstrap,include_bytes!("server-python.py"))?;
                python.arg(bootstrap).arg(entry);
            }
            python
        }
        "WORDPRESS" | "PHP_APP" => {
            let doc = path_in(directory,&config.root)?;
            if !doc.is_dir() || !entry.starts_with(&doc) {
                return Err("Invalid PHP document root".into());
            }
            if config.kind == "WORDPRESS" {
                fs::create_dir_all(directory.join("wp-content/database"))?;
                fs::create_dir_all(directory.join("wp-content/uploads"))?;
            }
            let router = work.join("router.php");
            fs::write(&router,include_str!("router.php"))?;
            let mut php = engine.command()?;
            config.native.php(&mut php,directory,work,engine)?;
            php.arg("-d").arg(format!("session.save_path={}",work.display()));
            php.args(["-S",&address,"-t"]).arg(&doc).arg(router)
                .env("WTA_DOCUMENT_ROOT",doc).env("WTA_FRONT_CONTROLLER",entry);
            php
        }
        "GO_APP" => {
            let name = if cfg!(windows) { "service.exe" } else { "service" };
            let compiled = directory.join(".wta/bin").join(name);
            let output = if compiled.is_file() {
                if compiled.is_symlink() { return Err("Invalid service executable".into()); }
                compiled
            } else {
                let output = work.join(name);
                fs::create_dir_all(cache)?;
                let mut go = engine.command()?;
                go.current_dir(directory)
                    .env("GOROOT",&engine.root).env("GOTOOLCHAIN","local").env("GOPROXY","off")
                    .env("GOCACHE",cache).env("GOPATH",work.join("go"))
                    .env("GOENV","off").env("GOWORK","off").env("CGO_ENABLED","0")
                    .env_remove("GOOS").env_remove("GOARCH").env_remove("GOEXPERIMENT");
                if directory.join("vendor/modules.txt").is_file() {
                    go.env("GOFLAGS","-mod=vendor");
                } else if directory.join(".wta/gomod").is_dir() {
                    let mirror = Url::from_directory_path(directory.join(".wta/gomod"))
                        .map_err(|_| "Invalid Go module directory")?;
                    go.env("GOPROXY",mirror.as_str()).env("GOFLAGS","-mod=readonly")
                        .env("GOMODCACHE",work.join("modules")).env("GOSUMDB","off")
                        .env("GONOPROXY","none").env("GOPRIVATE","").env("GOVCS","*:off");
                }
                if !directory.join("go.mod").is_file() {
                    go.env("GO111MODULE","off");
                }
                let status = go.args(["build","-buildvcs=false","-trimpath","-o"]).arg(&output).arg(".").status()?;
                if !status.success() {
                    return Err("Bundled Go build failed".into());
                }
                output
            };
            let mut service = Command::new(output);
            service.env_remove("LD_PRELOAD").env_remove("DYLD_INSERT_LIBRARIES");
            #[cfg(windows)]
            let service = {
                use std::os::windows::process::CommandExt;
                let mut process = service;
                process.creation_flags(0x08000000);
                process
            };
            service
        }
        _ => return Err("Unknown server type".into()),
    };
    for (key,value) in &config.env {
        let upper = key.to_ascii_uppercase();
        if key.is_empty() || !key.bytes().all(|c| c.is_ascii_alphanumeric() || c == b'_') ||
            matches!(upper.as_str(),"PATH"|"PATHEXT"|"SYSTEMROOT"|"COMSPEC"|"HOME"|"PHPRC"|"PHP_INI_SCAN_DIR"|"PYTHONHOME"|"PYTHONPATH"|"NODE_OPTIONS") ||
            upper.starts_with("DYLD_") || upper.starts_with("LD_") || upper.starts_with("WTA_") || upper == "NODE_PATH" || upper == "PYTHONUSERBASE" {
            return Err("Invalid runtime environment".into());
        }
        cmd.env(key,value);
    }
    super::native::environment(&mut cmd,directory,engine)?;
    cmd.current_dir(directory)
        .env("PORT",&port).env("HOST","127.0.0.1")
        .env("HOSTNAME","127.0.0.1").env("SERVER_PORT",&port).env("ADDR",&address)
        .env("WEBTOAPP_PORT",&port).env("WEBTOAPP_HOST","127.0.0.1");
    Ok(cmd)
}

pub fn launch(root: &Path, project: &mut Project, key: Option<&Key>) -> Result<Option<Service>,Box<dyn Error>> {
    let Some(value) = project.page.as_object_mut().and_then(|page| page.remove("server")) else {
        return Ok(None);
    };
    let config: Config = serde_json::from_value(value)?;
    if project.url.is_some() || project.entry.is_some() || project.resume_last_page ||
        config.revision.len() != 64 || !config.revision.bytes().all(|b| b.is_ascii_hexdigit()) {
        return Err("Invalid server project".into());
    }
    let storage = dirs::data_local_dir().ok_or("Missing data folder")?.join(&project.identifier);
    fs::create_dir_all(&storage)?;
    let engine = config.engine.install(root,&storage,&config.kind)?;
    let workspace = tempfile::Builder::new().prefix("server-").tempdir_in(&storage)?;
    let ephemeral = key.is_some() || project.fresh_session;
    let directory = if ephemeral {
        let path = workspace.path().join("project");
        extract(&root.join("server"),&path,key,&config.revision)?;
        path
    } else {
        let data = if config.kind == "NODEJS_APP" {
            storage.join("projects").join("node").join(&config.engine.digest)
        } else { storage.join("projects") };
        fs::create_dir_all(&data)?;
        let path = data.join(&config.revision);
        if !path.exists() {
            let temp = tempfile::Builder::new().prefix("install-").tempdir_in(&data)?;
            extract(&root.join("server"),temp.path(),None,&config.revision)?;
            if let Err(error) = fs::rename(temp.path(),&path) {
                if !path.is_dir() { return Err(error.into()); }
            }
        }
        if path.is_symlink() || !path.is_dir() {
            return Err("Invalid project data".into());
        }
        path
    };
    let port_file = storage.join("server-port");
    let preferred = if config.port == 0 && !ephemeral && !port_file.is_symlink() {
        fs::read_to_string(&port_file).ok().and_then(|text|text.trim().parse::<u16>().ok())
            .filter(|port| *port >= 1024).unwrap_or(0)
    } else { config.port };
    let listener = match TcpListener::bind((Ipv4Addr::LOCALHOST,preferred)) {
        Ok(listener) => listener,
        Err(error) if preferred != 0 && (config.port == 0 || config.reassign) &&
            matches!(error.kind(),std::io::ErrorKind::AddrInUse | std::io::ErrorKind::PermissionDenied) =>
                TcpListener::bind((Ipv4Addr::LOCALHOST,0))?,
        Err(error) => return Err(error.into()),
    };
    let target = listener.local_addr()?;
    let cache = if ephemeral { workspace.path().join("build-cache") } else {
        storage.join("go-cache").join(&config.engine.digest)
    };
    let mut command = start_command(&config,&engine,&directory,workspace.path(),&cache,target.port())?;
    drop(listener);
    let child = super::storage::spawn(&mut command,project,"server",&storage)?;
    let mut service = Service { child, _workspace:workspace };
    let start = Instant::now();
    loop {
        if let Some(status) = service.child.try_wait()? {
            return Err(format!("Server exited: {status}").into());
        }
        if let Ok(socket) = TcpStream::connect_timeout(&target,Duration::from_millis(150)) {
            drop(socket);
            break;
        }
        if start.elapsed() >= Duration::from_secs(30) {
            return Err("Server did not start on the configured port".into());
        }
        std::thread::sleep(Duration::from_millis(100));
    }
    if config.port == 0 && !ephemeral && preferred != target.port() {
        let note = tempfile::NamedTempFile::new_in(&storage)?;
        fs::write(note.path(),target.port().to_string())?;
        note.persist(port_file)?;
    }
    let url = Url::parse(&format!("http://{target}/"))?;
    if let Some(hosts) = project.page["desktop"]["cleartext"].as_array_mut() {
        hosts.push(serde_json::json!("127.0.0.1"));
    }
    if let Some(hosts) = project.cleartext_hosts.as_mut() {
        hosts.push("127.0.0.1".into());
    }
    if let Some(settings) = project.routing.as_mut() {
        settings.bypass.push("127.0.0.1".into());
    }
    if let Some(hosts) = project.page["network"]["hosts"].as_object_mut() {
        hosts.remove("127.0.0.1");
    }
    project.url = Some(url.to_string());
    Ok(Some(service))
}
