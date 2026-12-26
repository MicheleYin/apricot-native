//! Installed kits live beside the bundled titles. Play and Build read the
//! materialized `titles` folder, which is the bundled files with each kit
//! laid over its game.

use std::collections::BTreeMap;
use std::path::{Path, PathBuf};

use sha2::{Digest, Sha256};

use crate::format::{verify, Kit, KitError};
use crate::title_id_ok;
use crate::trust::root_public_key;

#[derive(Debug, Clone)]
pub struct Installed {
    pub title: String,
    pub version: u32,
    pub name: String,
    pub signed: bool,
    pub notes: String,
}

/// Install a kit under `kits_dir`. The kit it replaces stays as `<title>.prev`.
/// `trusted` must be true for an unsigned kit.
pub fn install(kits_dir: &Path, bytes: &[u8], trusted: bool) -> Result<Installed, KitError> {
    install_with(kits_dir, bytes, trusted, &root_public_key())
}

pub fn install_with(kits_dir: &Path, bytes: &[u8], trusted: bool, public: &[u8; 32]) -> Result<Installed, KitError> {
    let kit = verify(bytes, public)?;
    if !kit.signed && !trusted {
        return Err("trust this file before installing an unsigned kit".into());
    }
    std::fs::create_dir_all(kits_dir).map_err(|e| e.to_string())?;
    let current = kits_dir.join(&kit.title);
    let previous = kits_dir.join(format!("{}.prev", kit.title));
    let staging = kits_dir.join(format!("{}.new", kit.title));
    let _ = std::fs::remove_dir_all(&staging);
    write_kit(&staging, &kit, bytes)?;
    if current.is_dir() {
        let _ = std::fs::remove_dir_all(&previous);
        std::fs::rename(&current, &previous).map_err(|e| e.to_string())?;
    }
    if let Err(error) = std::fs::rename(&staging, &current) {
        if previous.is_dir() && !current.is_dir() {
            let _ = std::fs::rename(&previous, &current);
        }
        return Err(error.to_string().into());
    }
    Ok(record(&kit))
}

pub fn go_back(kits_dir: &Path, title: &str) -> Result<(), KitError> {
    let title = title.to_ascii_uppercase();
    if !title_id_ok(&title) {
        return Err("that is not a title id".into());
    }
    let current = kits_dir.join(&title);
    let previous = kits_dir.join(format!("{title}.prev"));
    if !previous.is_dir() {
        return Err("there is no earlier kit for this game".into());
    }
    let swap = kits_dir.join(format!("{title}.swap"));
    let _ = std::fs::remove_dir_all(&swap);
    if current.is_dir() {
        std::fs::rename(&current, &swap).map_err(|e| e.to_string())?;
    }
    std::fs::rename(&previous, &current).map_err(|e| e.to_string())?;
    if swap.is_dir() {
        std::fs::rename(&swap, &previous).map_err(|e| e.to_string())?;
    }
    Ok(())
}

pub fn remove(kits_dir: &Path, title: &str) -> Result<(), KitError> {
    let title = title.to_ascii_uppercase();
    if !title_id_ok(&title) {
        return Err("that is not a title id".into());
    }
    let _ = std::fs::remove_dir_all(kits_dir.join(&title));
    let _ = std::fs::remove_dir_all(kits_dir.join(format!("{title}.prev")));
    Ok(())
}

pub fn installed(kits_dir: &Path) -> Vec<Installed> {
    let mut found = Vec::new();
    let Ok(entries) = std::fs::read_dir(kits_dir) else {
        return found;
    };
    for entry in entries.flatten() {
        let name = entry.file_name().to_string_lossy().to_ascii_uppercase();
        if !title_id_ok(&name) || !entry.path().is_dir() {
            continue;
        }
        if let Some(kit) = read_record(&entry.path()) {
            found.push(kit);
        }
    }
    found.sort_by(|a, b| a.title.cmp(&b.title));
    found
}

/// Copy `bundled` to `live`, then lay each installed kit over its title folder.
pub fn materialize(bundled: &Path, kits_dir: &Path, live: &Path) -> Result<(), KitError> {
    if live.exists() {
        std::fs::remove_dir_all(live).map_err(|e| e.to_string())?;
    }
    if bundled.is_dir() {
        copy_tree(bundled, live)?;
    } else {
        std::fs::create_dir_all(live).map_err(|e| e.to_string())?;
    }
    for kit in installed(kits_dir) {
        let from = kits_dir.join(&kit.title);
        let into = live.join(&kit.title);
        overlay_payload(&from, &into)?;
    }
    Ok(())
}

/// Digest of the files a build compiles or precaches for one title.
pub fn build_digest(titles: &Path, title: &str) -> String {
    let title = title.to_ascii_uppercase();
    let dir = titles.join(&title);
    let mut hasher = Sha256::new();
    hash_file(&mut hasher, &dir.join("shaders.txt"), "shaders.txt");
    let overrides = dir.join("overrides");
    if let Ok(entries) = std::fs::read_dir(&overrides) {
        let mut names: Vec<PathBuf> = entries.flatten().map(|entry| entry.path()).collect();
        names.sort();
        for path in names {
            if path.extension().and_then(|ext| ext.to_str()) == Some("c") {
                let name = format!("overrides/{}", path.file_name().unwrap_or_default().to_string_lossy());
                hash_file(&mut hasher, &path, &name);
            }
        }
    }
    hex::encode(hasher.finalize())
}

fn write_kit(dir: &Path, kit: &Kit, archive: &[u8]) -> Result<(), KitError> {
    std::fs::create_dir_all(dir).map_err(|e| e.to_string())?;
    for (name, data) in &kit.files {
        if name == "kit.sig" {
            continue;
        }
        let path = dir.join(name);
        if let Some(parent) = path.parent() {
            std::fs::create_dir_all(parent).map_err(|e| e.to_string())?;
        }
        std::fs::write(path, data).map_err(|e| e.to_string())?;
    }
    std::fs::write(dir.join("kit.ank"), archive).map_err(|e| e.to_string())?;
    let record = format!(
        "title={}\nversion={}\nname={}\nsigned={}\nnotes={}\n",
        kit.title,
        kit.version,
        kit.name.replace('\n', " "),
        kit.signed,
        kit.notes.replace('\n', " ")
    );
    std::fs::write(dir.join("installed.txt"), record).map_err(|e| e.to_string())?;
    Ok(())
}

fn read_record(dir: &Path) -> Option<Installed> {
    let text = std::fs::read_to_string(dir.join("installed.txt")).ok()?;
    let mut map = BTreeMap::new();
    for line in text.lines() {
        if let Some((key, value)) = line.split_once('=') {
            map.insert(key, value);
        }
    }
    Some(Installed {
        title: map.get("title")?.to_string(),
        version: map.get("version")?.parse().ok()?,
        name: map.get("name").unwrap_or(&"").to_string(),
        signed: map.get("signed") == Some(&"true"),
        notes: map.get("notes").unwrap_or(&"").to_string(),
    })
}

fn overlay_payload(from: &Path, into: &Path) -> Result<(), KitError> {
    std::fs::create_dir_all(into).map_err(|e| e.to_string())?;
    for name in ["profile.toml", "patches.txt", "shaders.txt"] {
        let source = from.join(name);
        if source.is_file() {
            std::fs::copy(&source, into.join(name)).map_err(|e| e.to_string())?;
        }
    }
    let overrides = from.join("overrides");
    if overrides.is_dir() {
        let target = into.join("overrides");
        let _ = std::fs::remove_dir_all(&target);
        copy_tree(&overrides, &target)?;
    }
    Ok(())
}

fn copy_tree(from: &Path, to: &Path) -> Result<(), KitError> {
    std::fs::create_dir_all(to).map_err(|e| e.to_string())?;
    for entry in std::fs::read_dir(from).map_err(|e| e.to_string())? {
        let entry = entry.map_err(|e| e.to_string())?;
        let target = to.join(entry.file_name());
        if entry.path().is_dir() {
            copy_tree(&entry.path(), &target)?;
        } else {
            std::fs::copy(entry.path(), target).map_err(|e| e.to_string())?;
        }
    }
    Ok(())
}

fn hash_file(hasher: &mut Sha256, path: &Path, name: &str) {
    hasher.update(name.as_bytes());
    hasher.update([0]);
    if let Ok(bytes) = std::fs::read(path) {
        hasher.update(&bytes);
    }
    hasher.update([0]);
}

fn record(kit: &Kit) -> Installed {
    Installed {
        title: kit.title.clone(),
        version: kit.version,
        name: kit.name.clone(),
        signed: kit.signed,
        notes: kit.notes.clone(),
    }
}
