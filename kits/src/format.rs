//! The `.ank` kit: a zip whose `kit.toml` names the game, and whose other
//! files are the same names a `titles/<id>/` folder already uses.

use std::collections::BTreeMap;
use std::io::{Cursor, Read, Write};
use std::path::Path;

use ed25519_dalek::{Signature, Signer, SigningKey, Verifier, VerifyingKey};
use serde::Deserialize;
use sha2::{Digest, Sha256};
use zip::write::SimpleFileOptions;
use zip::{CompressionMethod, ZipArchive, ZipWriter};

use crate::title_id_ok;

pub const MAX_ARCHIVE: usize = 16 * 1024 * 1024;
const MAX_UNPACKED: usize = 32 * 1024 * 1024;
const MAX_FILE: usize = 4 * 1024 * 1024;
const MAX_ENTRIES: usize = 256;
const MAX_PATH: usize = 200;

/// Features this app understands. A kit that names another feature waits
/// for an app that lists it.
pub const FEATURES: &[&str] = &["override.c", "patch.found", "profile", "shader.list"];

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Features;

impl Features {
    pub fn current() -> &'static [&'static str] {
        FEATURES
    }

    pub fn missing(needs: &[String]) -> Option<String> {
        needs.iter().find(|need| !FEATURES.contains(&need.as_str())).cloned()
    }
}

#[derive(Debug, Clone)]
pub struct Kit {
    pub title: String,
    pub version: u32,
    pub name: String,
    pub notes: String,
    pub needs: Vec<String>,
    pub signed: bool,
    pub files: BTreeMap<String, Vec<u8>>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct KitError(pub String);

impl std::fmt::Display for KitError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.write_str(&self.0)
    }
}

impl std::error::Error for KitError {}

impl From<String> for KitError {
    fn from(value: String) -> Self {
        Self(value)
    }
}

impl From<&str> for KitError {
    fn from(value: &str) -> Self {
        Self(value.to_owned())
    }
}

#[derive(Deserialize)]
struct Manifest {
    format: u32,
    title: String,
    version: u32,
    #[serde(default)]
    name: String,
    #[serde(default)]
    notes: String,
    #[serde(default)]
    needs: Vec<String>,
}

/// Read a kit and check its shape. `public` is the key a signature must match.
/// A kit with no `kit.sig` is unsigned. A bad signature is an error.
pub fn inspect(bytes: &[u8], public: &[u8; 32]) -> Result<Kit, KitError> {
    if bytes.len() > MAX_ARCHIVE {
        return Err("the kit is larger than 16 MiB".into());
    }
    let mut archive = ZipArchive::new(Cursor::new(bytes)).map_err(|_| "the kit is not a zip".to_string())?;
    if archive.len() > MAX_ENTRIES {
        return Err("the kit has too many files".into());
    }
    let mut files = BTreeMap::new();
    let mut unpacked = 0usize;
    for index in 0..archive.len() {
        let mut entry = archive.by_index(index).map_err(|e| e.to_string())?;
        let name = entry.name().map_err(|e| e.to_string())?.replace('\\', "/");
        if name.ends_with('/') {
            continue;
        }
        check_path(&name)?;
        if entry.size() as usize > MAX_FILE {
            return Err(format!("{name} is larger than 4 MiB").into());
        }
        unpacked = unpacked.saturating_add(entry.size() as usize);
        if unpacked > MAX_UNPACKED {
            return Err("the kit unpacks to more than 32 MiB".into());
        }
        let mut data = Vec::new();
        entry.read_to_end(&mut data).map_err(|e| e.to_string())?;
        if data.len() > MAX_FILE {
            return Err(format!("{name} is larger than 4 MiB").into());
        }
        if files.insert(name.clone(), data).is_some() {
            return Err(format!("{name} is in the kit twice").into());
        }
    }
    let manifest_bytes = files.get("kit.toml").ok_or_else(|| "the kit has no kit.toml".to_string())?;
    let manifest: Manifest = toml::from_str(std::str::from_utf8(manifest_bytes).map_err(|_| "kit.toml is not text".to_string())?)
        .map_err(|e| format!("kit.toml: {e}"))?;
    if manifest.format != 1 {
        return Err(format!("kit format {} needs a newer app", manifest.format).into());
    }
    let title = manifest.title.to_ascii_uppercase();
    if !title_id_ok(&title) {
        return Err("kit.toml title is not a 16-digit title id".into());
    }
    if manifest.version == 0 {
        return Err("kit version starts at 1".into());
    }
    for need in &manifest.needs {
        if need.is_empty() || need.len() > 40 || !need.bytes().all(|b| b.is_ascii_lowercase() || b.is_ascii_digit() || b == b'.' || b == b'-' || b == b'_') {
            return Err(format!("feature name {need} is not allowed").into());
        }
    }
    for name in files.keys() {
        if name == "kit.toml" || name == "kit.sig" || name == "notes.txt" {
            continue;
        }
        if !allowed_payload(name) {
            return Err(format!("{name} is not a kit file").into());
        }
        refuse_game_data(name, &files[name])?;
    }
    let signature = files.get("kit.sig").cloned();
    let signed = match signature {
        Some(sig) => {
            verify_signature(&files, &sig, public)?;
            true
        }
        None => false,
    };
    if !signed && carries_code(&files) {
        return Err("an unsigned kit cannot change patches or overrides".into());
    }
    Ok(Kit {
        title,
        version: manifest.version,
        name: manifest.name,
        notes: manifest.notes,
        needs: manifest.needs,
        signed,
        files,
    })
}

pub fn verify(bytes: &[u8], public: &[u8; 32]) -> Result<Kit, KitError> {
    let kit = inspect(bytes, public)?;
    if let Some(missing) = Features::missing(&kit.needs) {
        return Err(format!("this kit needs {missing}, which this app does not have").into());
    }
    Ok(kit)
}

/// Pack one `titles/<id>` folder. The result is unsigned until `sign`.
pub fn pack_title(title_dir: &Path, version: u32, notes: &str) -> Result<Vec<u8>, KitError> {
    let title = title_dir
        .file_name()
        .and_then(|name| name.to_str())
        .ok_or_else(|| "the title folder has no name".to_string())?
        .to_ascii_uppercase();
    if !title_id_ok(&title) {
        return Err("the folder name is not a title id".into());
    }
    let mut files = BTreeMap::new();
    collect(title_dir, title_dir, &mut files)?;
    let name = files
        .get("profile.toml")
        .and_then(|text| std::str::from_utf8(text).ok())
        .and_then(|text| text.lines().find_map(|line| line.strip_prefix("name = \"")?.strip_suffix('"').map(str::to_owned)))
        .unwrap_or_default();
    let needs = needs_for(&files);
    let manifest = format!(
        "format = 1\ntitle = \"{title}\"\nversion = {version}\nname = \"{}\"\nnotes = \"{}\"\nneeds = [{}]\n",
        escape(&name),
        escape(notes),
        needs.iter().map(|need| format!("\"{need}\"")).collect::<Vec<_>>().join(", ")
    );
    files.insert("kit.toml".into(), manifest.into_bytes());
    if !notes.is_empty() {
        files.insert("notes.txt".into(), notes.as_bytes().to_vec());
    }
    write_zip(&files)
}

/// Make a signing key. The secret is written by the caller, never printed.
pub fn keygen() -> Result<([u8; 32], [u8; 32]), KitError> {
    let mut secret = [0u8; 32];
    getrandom::getrandom(&mut secret).map_err(|e| e.to_string())?;
    let public = *SigningKey::from_bytes(&secret).verifying_key().as_bytes();
    Ok((secret, public))
}

pub fn sign(bytes: &[u8], secret: &[u8; 32]) -> Result<Vec<u8>, KitError> {
    let mut files = read_zip(bytes)?;
    files.remove("kit.sig");
    let message = signed_message(&files);
    let key = SigningKey::from_bytes(secret);
    let signature = key.sign(&message);
    files.insert("kit.sig".into(), signature.to_bytes().to_vec());
    write_zip(&files)
}

fn verify_signature(files: &BTreeMap<String, Vec<u8>>, signature: &[u8], public: &[u8; 32]) -> Result<(), KitError> {
    if public.iter().all(|byte| *byte == 0) {
        return Err("this app has no kit signing key yet".into());
    }
    let key = VerifyingKey::from_bytes(public).map_err(|_| "the kit signing key is not usable".to_string())?;
    let signature = Signature::from_slice(signature).map_err(|_| "kit.sig is not a signature".to_string())?;
    let mut payload = files.clone();
    payload.remove("kit.sig");
    key.verify(&signed_message(&payload), &signature)
        .map_err(|_| "the kit signature does not match".to_string())?;
    Ok(())
}

fn signed_message(files: &BTreeMap<String, Vec<u8>>) -> Vec<u8> {
    let mut message = String::from("apricot-kit-v1\n");
    for (name, data) in files {
        if name == "kit.sig" {
            continue;
        }
        let digest = hex::encode(Sha256::digest(data));
        message.push_str(&digest);
        message.push(' ');
        message.push_str(name);
        message.push('\n');
    }
    message.into_bytes()
}

fn allowed_payload(name: &str) -> bool {
    matches!(name, "profile.toml" | "patches.txt" | "shaders.txt")
        || name.strip_prefix("overrides/").is_some_and(|rest| {
            !rest.is_empty() && !rest.contains('/') && rest.ends_with(".c") && rest.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'.')
        })
}

fn carries_code(files: &BTreeMap<String, Vec<u8>>) -> bool {
    files.keys().any(|name| name == "patches.txt" || name.starts_with("overrides/"))
}

fn needs_for(files: &BTreeMap<String, Vec<u8>>) -> Vec<&'static str> {
    let mut needs = Vec::new();
    if files.contains_key("profile.toml") {
        needs.push("profile");
    }
    if files.contains_key("patches.txt") {
        needs.push("patch.found");
    }
    if files.contains_key("shaders.txt") {
        needs.push("shader.list");
    }
    if files.keys().any(|name| name.starts_with("overrides/")) {
        needs.push("override.c");
    }
    needs
}

fn check_path(name: &str) -> Result<(), KitError> {
    if name.is_empty() || name.len() > MAX_PATH || name.starts_with('/') || name.contains("..") || name.contains('\0') {
        return Err(format!("{name} is not a kit path").into());
    }
    Ok(())
}

fn refuse_game_data(name: &str, data: &[u8]) -> Result<(), KitError> {
    let lower = name.to_ascii_lowercase();
    if [".3ds", ".cci", ".cia", ".cxi", ".apk"].iter().any(|ext| lower.ends_with(ext)) || lower.contains("aes_keys") {
        return Err(format!("{name} looks like game data or a key").into());
    }
    if data.starts_with(b"NCSD") || data.starts_with(b"NCCH") {
        return Err(format!("{name} looks like a game dump").into());
    }
    Ok(())
}

fn collect(root: &Path, dir: &Path, files: &mut BTreeMap<String, Vec<u8>>) -> Result<(), KitError> {
    let entries = std::fs::read_dir(dir).map_err(|e| format!("{}: {e}", dir.display()))?;
    for entry in entries {
        let entry = entry.map_err(|e| e.to_string())?;
        let path = entry.path();
        let rel = path.strip_prefix(root).map_err(|e| e.to_string())?.to_string_lossy().replace('\\', "/");
        if path.is_dir() {
            if rel == "overrides" {
                collect(root, &path, files)?;
            }
            continue;
        }
        if allowed_payload(&rel) {
            let data = std::fs::read(&path).map_err(|e| format!("{}: {e}", path.display()))?;
            files.insert(rel, data);
        }
    }
    Ok(())
}

fn read_zip(bytes: &[u8]) -> Result<BTreeMap<String, Vec<u8>>, KitError> {
    let mut archive = ZipArchive::new(Cursor::new(bytes)).map_err(|_| "the kit is not a zip".to_string())?;
    let mut files = BTreeMap::new();
    for index in 0..archive.len() {
        let mut entry = archive.by_index(index).map_err(|e| e.to_string())?;
        let name = entry.name().map_err(|e| e.to_string())?.replace('\\', "/");
        if name.ends_with('/') {
            continue;
        }
        let mut data = Vec::new();
        entry.read_to_end(&mut data).map_err(|e| e.to_string())?;
        files.insert(name, data);
    }
    Ok(files)
}

fn write_zip(files: &BTreeMap<String, Vec<u8>>) -> Result<Vec<u8>, KitError> {
    let mut cursor = Cursor::new(Vec::new());
    {
        let mut zip = ZipWriter::new(&mut cursor);
        let options = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);
        for (name, data) in files {
            zip.start_file(name, options).map_err(|e| e.to_string())?;
            zip.write_all(data).map_err(|e| e.to_string())?;
        }
        zip.finish().map_err(|e| e.to_string())?;
    }
    Ok(cursor.into_inner())
}

fn escape(text: &str) -> String {
    text.replace('\\', "\\\\").replace('"', "\\\"").replace('\n', " ")
}
