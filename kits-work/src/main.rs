//! Kit commands. Each word is one line on stdin. The signing secret stays in a file.

use std::io::Read;
use std::path::PathBuf;

fn main() {
    if let Err(error) = dispatch() {
        eprintln!("{error}");
        std::process::exit(1);
    }
}

fn dispatch() -> Result<(), String> {
    let mut body = String::new();
    std::io::stdin().read_to_string(&mut body).map_err(|e| e.to_string())?;
    let words: Vec<String> = body.lines().map(str::to_owned).collect();
    let command = words.first().map(String::as_str).unwrap_or("");
    match command {
        "keygen" => keygen(words.get(1).cloned()),
        "pack" => pack(words.get(1).cloned(), words.get(2).cloned(), words.get(3).cloned(), words.get(4).cloned()),
        "sign" => sign(words.get(1).cloned(), words.get(2).cloned()),
        "check" => check(words.get(1).cloned(), words.get(2).cloned()),
        _ => Err("usage: one word per line on stdin: keygen|pack|sign|check".into()),
    }
}

fn keygen(path: Option<String>) -> Result<(), String> {
    let path = path.ok_or("keygen needs a secret file")?;
    let (secret, public) = apricot_kits::keygen().map_err(|e| e.to_string())?;
    std::fs::write(&path, hex::encode(secret)).map_err(|e| e.to_string())?;
    println!("{}", hex::encode(public));
    Ok(())
}

fn pack(dir: Option<String>, out: Option<String>, version: Option<String>, notes: Option<String>) -> Result<(), String> {
    let dir = PathBuf::from(dir.ok_or("pack needs a title folder")?);
    let out = out.ok_or("pack needs an output file")?;
    let version: u32 = version.ok_or("pack needs a version")?.parse().map_err(|_| "version must be a number")?;
    let bytes = apricot_kits::pack_title(&dir, version, notes.as_deref().unwrap_or("")).map_err(|e| e.to_string())?;
    std::fs::write(out, bytes).map_err(|e| e.to_string())
}

fn sign(kit: Option<String>, secret: Option<String>) -> Result<(), String> {
    let kit = kit.ok_or("sign needs a kit")?;
    let secret = read_secret(&secret.ok_or("sign needs a secret file")?)?;
    let bytes = std::fs::read(&kit).map_err(|e| e.to_string())?;
    let signed = apricot_kits::sign(&bytes, &secret).map_err(|e| e.to_string())?;
    std::fs::write(kit, signed).map_err(|e| e.to_string())
}

fn check(kit: Option<String>, public: Option<String>) -> Result<(), String> {
    let kit = kit.ok_or("check needs a kit")?;
    let public = public.unwrap_or_else(|| apricot_kits::ROOT_PUBLIC_HEX.to_owned());
    let public = decode32(&public)?;
    let bytes = std::fs::read(kit).map_err(|e| e.to_string())?;
    let kit = apricot_kits::verify(&bytes, &public).map_err(|e| e.to_string())?;
    println!("{} version {} signed {}", kit.title, kit.version, kit.signed);
    Ok(())
}

fn read_secret(path: &str) -> Result<[u8; 32], String> {
    let text = std::fs::read_to_string(path).map_err(|e| e.to_string())?;
    decode32(text.trim())
}

fn decode32(hex_text: &str) -> Result<[u8; 32], String> {
    let bytes = hex::decode(hex_text).map_err(|e| e.to_string())?;
    bytes.try_into().map_err(|_| "expected 32 bytes of hex".to_string())
}
