//! Signed per-game kits. A kit is a zip of the files `titles/<id>/` already
//! uses: profile, patches, shader list, and C overrides. The app keeps the
//! bundled titles as the baseline and lays an installed kit over them.

mod feed;
mod format;
mod store;
mod trust;

pub use feed::{offers, parse as parse_feed, Feed, FeedKit};
pub use format::{
    inspect, keygen, pack_title, sign, verify, Features, Kit, KitError, FEATURES, MAX_ARCHIVE,
};
pub use store::{
    build_digest, go_back, install, install_with, installed, materialize, remove, Installed,
};
pub use trust::{root_public_key, ROOT_PUBLIC_HEX};

/// Title folders use 16 uppercase hex digits.
pub fn title_id_ok(id: &str) -> bool {
    id.len() == 16 && id.bytes().all(|b| b.is_ascii_hexdigit())
}
