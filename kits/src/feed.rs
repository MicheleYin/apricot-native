//! The kit feed lists the newest kit for each game. The app downloads a kit
//! only after the player allows it, and only when the kit's digest matches.

use serde::Deserialize;

use crate::format::Features;
use crate::store::Installed;

#[derive(Debug, Deserialize)]
pub struct Feed {
    #[serde(default)]
    pub kits: Vec<FeedKit>,
}

#[derive(Debug, Clone, Deserialize)]
pub struct FeedKit {
    pub title: String,
    pub version: u32,
    #[serde(default)]
    pub name: String,
    #[serde(default)]
    pub notes: String,
    #[serde(default)]
    pub needs: Vec<String>,
    pub url: String,
    pub sha256: String,
}

/// Kits the installed app can use and that are newer than the kit already
/// installed for that game. A game with no kit is offered any usable kit.
pub fn offers(feed: &Feed, installed: &[Installed]) -> Vec<FeedKit> {
    feed.kits
        .iter()
        .filter(|kit| usable(kit))
        .filter(|kit| {
            let title = kit.title.to_ascii_uppercase();
            installed
                .iter()
                .find(|have| have.title == title)
                .is_none_or(|have| kit.version > have.version)
        })
        .cloned()
        .collect()
}

pub fn parse(text: &str) -> Result<Feed, String> {
    serde_json::from_str(text).map_err(|e| format!("feed: {e}"))
}

fn usable(kit: &FeedKit) -> bool {
    crate::title_id_ok(&kit.title.to_ascii_uppercase())
        && kit.version > 0
        && kit.url.starts_with("https://")
        && kit.sha256.len() == 64
        && kit.sha256.bytes().all(|b| b.is_ascii_hexdigit())
        && Features::missing(&kit.needs).is_none()
}
