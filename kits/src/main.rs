//! Pack, sign, and check Apricot game kits.
//!
//! apricot-kits keygen <secret-file>
//! apricot-kits pack <titles/ID> <out.ank> <version> [notes]
//! apricot-kits sign <kit.ank> <secret-file>
//! apricot-kits check <kit.ank> <public-hex>
//!
//! The secret stays in a file. It is not read from the command line.

use std::path::PathBuf;

fn main() {
    let mut words = std::env::args_os().skip(1).map(|word| word.to_string_lossy().into_owned());
    let command = words.next().unwrap_or_default();
    let result = match command.as_str() {
        "keygen" => keygen(words.next()),
        "pack" => pack(words.next(), words.next(), words.next(), words.next()),
        "sign" => sign(words.next(), words.next()),
        "check" => check(words.next(), words.next()),
        _ => Err("usage: apricot-kits keygen|pack|sign|check".into()),
    };
    if let Err(error) = result {
        eprintln!("{error}");
        std::process::exit(1);
    }
}

fn keygen(path: Option<String>) -> Result<(), String> {
    let path = path.ok_or("keygen needs a secret file")?;
    let mut secret = [0u8; 32];
    getrandom(&mut secret)?;
    std::fs::write(&path, hex::encode(secret)).map_err(|e| e.to_string())?;
    let public = ed25519_dalek::SigningKey::from_bytes(&secret).verifying_key();
    println!("{}", hex::encode(public.as_bytes()));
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

fn getrandom(out: &mut [u8; 32]) -> Result<(), String> {
    use std::io::Read;
    std::fs::File::open("/dev/urandom")
        .and_then(|mut file| file.read_exact(out))
        .map_err(|e| e.to_string())
}
