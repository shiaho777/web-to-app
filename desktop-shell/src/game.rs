use super::access::{self, Key};
use super::engine::Pack;
use super::Project;
use serde::Deserialize;
use sha2::{Digest, Sha256};
use std::error::Error;
use std::fs::{self, File};
use std::path::Path;

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct Game {
    engine: Pack,
    digest: String,
}

pub fn launch(root: &Path, project: &mut Project, key: Option<&Key>) -> Result<(),Box<dyn Error>> {
    let value = project.page.as_object_mut().and_then(|page|page.remove("game")).ok_or("Missing game")?;
    let game: Game = serde_json::from_value(value)?;
    if project.gecko || project.entry.is_some() || project.url.is_some() || project.page.get("server").is_some() {
        return Err("Invalid game configuration".into());
    }
    let data = dirs::data_local_dir().ok_or("Missing data folder")?.join(&project.identifier);
    let engine = game.engine.install(root,&data,"GODOT")?;
    let source = root.join("game.pck");
    if source.is_symlink() || !source.is_file() { return Err("Missing game data".into()); }
    let workspace = tempfile::Builder::new().prefix("game-").tempdir_in(&data)?;
    let pack = if let Some(key) = key {
        let plaintext = access::open(key,"godot/game.pck",&fs::read(source)?).ok_or("Cannot open game data")?;
        let file = workspace.path().join("game.pck");
        fs::write(&file,plaintext)?;
        file
    } else { source };
    let mut hash = Sha256::new();
    std::io::copy(&mut File::open(&pack)?,&mut hash)?;
    if hex::encode(hash.finalize()) != game.digest { return Err("Invalid game data".into()); }
    let mut command = engine.command()?;
    command.current_dir(workspace.path())
        .arg("--main-pack").arg(pack)
        .arg(if project.fullscreen { "--fullscreen" } else { "--windowed" });
    if !super::storage::spawn(&mut command,project,"godot",&data)?.wait()?.success() { return Err("Game process stopped".into()); }
    Ok(())
}
