use std::fs;

use apricot_kits::{build_digest, go_back, install_with, materialize, pack_title, sign, verify};
use ed25519_dalek::SigningKey;
use sha2::{Digest, Sha256};

fn keys() -> ([u8; 32], [u8; 32]) {
    let secret = [7u8; 32];
    let public = *SigningKey::from_bytes(&secret).verifying_key().as_bytes();
    (secret, public)
}

fn title_dir(root: &std::path::Path) -> std::path::PathBuf {
    let dir = root.join("000400000011C400");
    fs::create_dir_all(dir.join("overrides")).unwrap();
    fs::write(dir.join("profile.toml"), "name = \"Omega Ruby\"\n").unwrap();
    fs::write(dir.join("patches.txt"), "No outlines = 24:802da955a63d2eb9\n").unwrap();
    fs::write(dir.join("shaders.txt"), "shader\n").unwrap();
    fs::write(dir.join("overrides").join("fix.c"), "void fix(void) {}\n").unwrap();
    dir
}

#[test]
fn signed_kit_round_trip_and_overlay() {
    let (secret, public) = keys();
    let root = tempfile::tempdir().unwrap();
    let dir = title_dir(root.path());
    let packed = pack_title(&dir, 2, "Outlines stay off.").unwrap();
    let signed = sign(&packed, &secret).unwrap();
    let kit = verify(&signed, &public).unwrap();
    assert!(kit.signed);
    assert_eq!(kit.title, "000400000011C400");
    assert_eq!(kit.version, 2);

    let bundled = root.path().join("bundled");
    fs::create_dir_all(bundled.join("000400000011C400")).unwrap();
    fs::write(bundled.join("000400000011C400").join("profile.toml"), "name = \"Bundled\"\n").unwrap();
    fs::write(bundled.join("patches.txt"), "shared\n").unwrap();
    let kits = root.path().join("kits");
    install_with(&kits, &signed, false, &public).unwrap();
    let live = root.path().join("live");
    materialize(&bundled, &kits, &live).unwrap();
    let profile = fs::read_to_string(live.join("000400000011C400").join("profile.toml")).unwrap();
    assert!(profile.contains("Omega Ruby"));
    assert_eq!(fs::read_to_string(live.join("patches.txt")).unwrap(), "shared\n");
    assert!(live.join("000400000011C400").join("overrides").join("fix.c").is_file());
}

#[test]
fn unsigned_kit_cannot_carry_patches() {
    let (_secret, public) = keys();
    let root = tempfile::tempdir().unwrap();
    let dir = title_dir(root.path());
    let packed = pack_title(&dir, 1, "").unwrap();
    let error = verify(&packed, &public).unwrap_err();
    assert!(error.to_string().contains("unsigned"));
}

#[test]
fn unsigned_profile_needs_trust() {
    let (_secret, public) = keys();
    let root = tempfile::tempdir().unwrap();
    let dir = root.path().join("0004000000055D00");
    fs::create_dir_all(&dir).unwrap();
    fs::write(dir.join("profile.toml"), "name = \"Pokemon X\"\n").unwrap();
    let packed = pack_title(&dir, 1, "").unwrap();
    let kits = root.path().join("kits");
    assert!(install_with(&kits, &packed, false, &public).is_err());
    install_with(&kits, &packed, true, &public).unwrap();
}

#[test]
fn go_back_restores_the_previous_kit() {
    let (secret, public) = keys();
    let root = tempfile::tempdir().unwrap();
    let dir = title_dir(root.path());
    let first = sign(&pack_title(&dir, 1, "one").unwrap(), &secret).unwrap();
    let second = sign(&pack_title(&dir, 2, "two").unwrap(), &secret).unwrap();
    let kits = root.path().join("kits");
    install_with(&kits, &first, false, &public).unwrap();
    install_with(&kits, &second, false, &public).unwrap();
    go_back(&kits, "000400000011C400").unwrap();
    let text = fs::read_to_string(kits.join("000400000011C400").join("installed.txt")).unwrap();
    assert!(text.contains("version=1"));
}

#[test]
fn build_digest_changes_with_shaders() {
    let root = tempfile::tempdir().unwrap();
    let titles = root.path().join("titles");
    let dir = titles.join("000400000011C400");
    fs::create_dir_all(&dir).unwrap();
    let before = build_digest(&titles, "000400000011C400");
    fs::write(dir.join("shaders.txt"), "one\n").unwrap();
    let after = build_digest(&titles, "000400000011C400");
    assert_ne!(before, after);
    let _ = Sha256::digest(b"x");
}

#[test]
fn feed_skips_a_kit_the_app_cannot_read() {
    let feed = apricot_kits::parse_feed(
        r#"{"kits":[
            {"title":"000400000011C400","version":3,"url":"https://example.com/a.ank","sha256":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","needs":["profile"]},
            {"title":"0004000000055D00","version":1,"url":"https://example.com/b.ank","sha256":"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb","needs":["future.feature"]}
        ]}"#,
    )
    .unwrap();
    let offers = apricot_kits::offers(&feed, &[]);
    assert_eq!(offers.len(), 1);
    assert_eq!(offers[0].title, "000400000011C400");
}

#[test]
fn tampered_kit_fails_the_signature() {
    let (secret, public) = keys();
    let root = tempfile::tempdir().unwrap();
    let dir = title_dir(root.path());
    let mut signed = sign(&pack_title(&dir, 1, "").unwrap(), &secret).unwrap();
    let last = signed.len() - 1;
    signed[last] ^= 1;
    assert!(verify(&signed, &public).is_err());
}
