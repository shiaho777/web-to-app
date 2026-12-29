use super::engine::Engine;
use serde::Deserialize;
use std::collections::BTreeMap;
use std::error::Error;
use std::fs;
use std::path::{Path,PathBuf};
use std::process::Command;

#[derive(Default,Deserialize)]
#[serde(deny_unknown_fields)]
pub struct Native {
    modules: Vec<Module>,
    php: BTreeMap<String,bool>,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct Module {
    name: String,
    path: String,
    zend: bool,
}

fn module_path(directory: &Path, engine: &Engine, folder: &str, module: &Module) -> Result<PathBuf,Box<dyn Error>> {
    let runtime = module.path.strip_prefix("@engine/");
    let relative = runtime.unwrap_or(&module.path);
    let parent = relative.split('/').next().ok_or("Missing native directory")?;
    let allowed = match (folder,runtime.is_some()) {
        ("nodejs_exts",_) => parent == "node_modules",
        ("python_exts",true) => parent == "packages",
        ("python_exts",false) => matches!(parent, ".pypackages" | "vendor"),
        ("php_exts",true) => parent == "ext",
        _ => false,
    };
    if !(allowed || (runtime.is_none() && parent == folder)) || module.name.is_empty() ||
        !module.name.bytes().all(|c|c.is_ascii_alphanumeric() || b"_.+-".contains(&c)) {
        return Err("Invalid native module".into());
    }
    let mut path = if runtime.is_some() { engine.root.clone() } else { directory.to_owned() };
    for part in relative.split('/') {
        if matches!(part, "" | "." | "..") || part.contains(['\\', ':','\0']) {
            return Err("Invalid native path".into());
        }
        path.push(part);
        if path.is_symlink() { return Err("Unexpected native link".into()); }
    }
    if !path.is_file() { return Err("Missing native module".into()); }
    Ok(path)
}

pub fn environment(cmd: &mut Command, directory: &Path, engine: &Engine) -> Result<(),Box<dyn Error>> {
    let native = directory.join(".wta");
    let lib = native.join("lib");
    let bin = native.join("bin");
    if native.is_symlink() || lib.is_symlink() || bin.is_symlink() { return Err("Unexpected dependency link".into()); }
    #[cfg(unix)]
    if bin.is_dir() {
        use std::os::unix::fs::PermissionsExt;
        for file in fs::read_dir(&bin)? {
            let file = file?;
            if !file.file_type()?.is_file() { return Err("Invalid helper file".into()); }
            fs::set_permissions(file.path(),fs::Permissions::from_mode(0o700))?;
        }
    }
    let mut paths = vec![engine.root.join("bin"),engine.root.clone(),bin.clone(),lib.clone()];
    #[cfg(windows)]
    if let Some(root) = std::env::var_os("SystemRoot") {
        paths.push(PathBuf::from(root).join("System32"));
    }
    #[cfg(unix)]
    paths.extend([PathBuf::from("/usr/bin"), PathBuf::from("/bin")]);
    cmd.env("PATH",std::env::join_paths(paths)?)
        .env("WTA_NATIVE_BIN",bin).env("WTA_NATIVE_LIB",&lib);
    #[cfg(target_os="linux")]
    cmd.env("LD_LIBRARY_PATH",std::env::join_paths([lib,engine.root.join("lib")])?);
    #[cfg(target_os="macos")]
    if lib.is_dir() {
        cmd.env("DYLD_LIBRARY_PATH",std::env::join_paths([lib,engine.root.join("lib")])?);
    }
    Ok(())
}

impl Native {
    pub fn node(&self, cmd: &mut Command, root: &Path, work: &Path, engine: &Engine) -> Result<(),Box<dyn Error>> {
        let aliases = work.join("bindings");
        fs::create_dir_all(&aliases)?;
        for module in &self.modules {
            let path = module_path(root,engine,"nodejs_exts",module)?;
            let source = format!("module.exports = require({})\n",serde_json::to_string(&path)?);
            fs::write(aliases.join(format!("{}.js",module.name)),source)?;
        }
        cmd.env("NODE_PATH",std::env::join_paths([root.join("node_modules"), aliases,root.join("nodejs_exts"),
            engine.root.join("node_modules")])?);
        Ok(())
    }

    pub fn python(&self, cmd: &mut Command, root: &Path, work: &Path, engine: &Engine) -> Result<(),Box<dyn Error>> {
        let bindings = work.join("bindings");
        fs::create_dir_all(&bindings)?;
        let mut modules = Vec::new();
        for module in &self.modules {
            modules.push((&module.name,module_path(root,engine,"python_exts",module)?));
        }
        fs::write(bindings.join("modules.json"),serde_json::to_vec(&modules)?)?;
        fs::write(bindings.join("sitecustomize.py"),include_str!("python-bindings.py"))?;
        let libs = [bindings,root.to_owned(),root.join("python_exts"),root.join("vendor"),
            root.join(".pypackages"),engine.root.join("packages")];
        cmd.env("PYTHONPATH",std::env::join_paths(libs)?);
        Ok(())
    }

    pub fn php(&self, cmd: &mut Command, root: &Path, work: &Path, engine: &Engine) -> Result<(),Box<dyn Error>> {
        let ini = engine.root.join("php.ini");
        let mut options = String::new();
        let mut remaining = self.php.clone();
        if ini.is_file() {
            for line in fs::read_to_string(ini)?.lines() {
                if let Some((key,value)) = line.split_once('=') {
                    if matches!(key.trim(),"extension"|"zend_extension") {
                        let file = value.trim().trim_matches('"');
                        let id = file.trim_start_matches("php_").trim_end_matches(".dll").trim_end_matches(".so");
                        if remaining.remove(id) == Some(false) || self.modules.iter().any(|m| m.name == id) { continue; }
                    }
                }
                options.push_str(line);
                options.push('\n');
            }
        }
        let file = work.join("php.ini");
        fs::write(&file,options)?;
        let ext = engine.root.join("ext");
        cmd.arg("-c").arg(file).env("PHP_INI_SCAN_DIR",work.join("conf.d")).env("WTA_PHP_EXT",&ext);
        for (name,enabled) in remaining {
            if !enabled { continue; }
            if !name.bytes().all(|c| c.is_ascii_alphanumeric() || c == b'_') {return Err("Invalid PHP extension".into());}
            let file = ext.join(if cfg!(windows) { format!("php_{name}.dll") } else { format!("{name}.so") });
            if file.is_file() {
                let option = if matches!(name.as_str(),"opcache"|"xdebug") { "zend_extension" } else { "extension" };
                cmd.arg("-d").arg(format!("{option}={}",file.display()));
            }
        }
        for module in &self.modules {
            let file = module_path(root,engine,"php_exts",module)?;
            let key = if module.zend { "zend_extension" } else { "extension" };
            cmd.arg("-d").arg(format!("{key}={}",file.display()));
        }
        Ok(())
    }
}
