//! The public half of the kit signing key. The private half stays off the
//! repository. Replace this hex if the signing key is rotated, and ship that
//! change in an app release.

/// Ed25519 public key, lowercase hex. The private key is not in this repository.
pub const ROOT_PUBLIC_HEX: &str =
    "860be86c35b17e1902dcc4466d532e5e8884f061f0e9328e58f702c61c632ca9";

pub fn root_public_key() -> [u8; 32] {
    let mut key = [0u8; 32];
    let bytes = hex::decode(ROOT_PUBLIC_HEX).unwrap_or_default();
    if bytes.len() == 32 {
        key.copy_from_slice(&bytes);
    }
    key
}
