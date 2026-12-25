//! the filters over the screens: the ones built in, and the player's own in
//! a filters folder beside the pack or in the configuration folder.

use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};

use zakuro_gpu::preset::{Preset, EXTENSIONS};

const BUILT_IN: [(&str, &str); 2] = [
    ("LCD grid", include_str!("filters/LCD grid.glsl")),
    ("Scanlines", include_str!("filters/Scanlines.glsl")),
];

#[derive(Default)]
struct Shelf {
    roots: Vec<PathBuf>,
    on: String,
    trying: u32,
}

static SHELF: Mutex<Shelf> = Mutex::new(Shelf {
    roots: Vec::new(),
    on: String::new(),
    trying: 0,
});

fn shelf() -> MutexGuard<'static, Shelf> {
    SHELF.lock().unwrap_or_else(PoisonError::into_inner)
}

/// the ones built in, none first.
pub fn built_in() -> impl Iterator<Item = &'static str> {
    std::iter::once("").chain(BUILT_IN.map(|(name, _)| name))
}

/// a filter's name as the menu shows it.
pub fn title(filter: &str) -> String {
    let name = filter.rsplit('/').next().unwrap_or_default();
    match name.rsplit_once('.') {
        Some((name, end)) if EXTENSIONS.contains(&end.to_ascii_lowercase().as_str()) => name.to_owned(),
        _ if name.is_empty() => "Off".to_owned(),
        _ => name.to_owned(),
    }
}

fn is_filter(path: &Path) -> bool {
    path.extension()
        .and_then(|end| end.to_str())
        .is_some_and(|end| EXTENSIONS.contains(&end.to_ascii_lowercase().as_str()))
}

fn marker() -> PathBuf {
    crate::settings::config_dir().join("filter.starting")
}

/// folders own filters are in: the pack's, the configuration's, and a shared
/// filters folder under the storage root when one is set.
pub fn look(data: &Path) {
    let mut roots = vec![crate::settings::config_dir().join("filters")];
    if let Some(pack) = data.parent() {
        roots.push(pack.join("filters"));
    }
    if let Some(shared) = std::env::var_os("APRICOT_FILTERS") {
        roots.push(shared.into());
    }
    roots.dedup();
    shelf().roots = roots;
}

/// the same, and the filter the last start ended under before it was up for
/// long.
pub fn load(data: &Path) -> Option<String> {
    look(data);
    let left = std::fs::read_to_string(marker()).ok()?;
    let _ = std::fs::remove_file(marker());
    Some(left)
}

/// filters the settings row can pick, built-in first, then files found.
pub fn choices() -> Vec<(String, String)> {
    let mut choices = vec![("Off".into(), "off".into())];
    for name in BUILT_IN.map(|(name, _)| name) {
        choices.push((name.into(), name.into()));
    }
    let mut found = Vec::new();
    let mut roots = shelf().roots.clone();
    if roots.is_empty() {
        roots.push(crate::settings::config_dir().join("filters"));
    }
    for root in &roots {
        collect(root, "", &mut found);
    }
    found.sort();
    found.dedup();
    for path in found {
        choices.push((title(&path), path));
    }
    choices
}

fn collect(root: &Path, at: &str, found: &mut Vec<String>) {
    let here = if at.is_empty() { root.to_path_buf() } else { root.join(at) };
    let Ok(entries) = std::fs::read_dir(&here) else {
        return;
    };
    for entry in entries.flatten() {
        let Ok(name) = entry.file_name().into_string() else {
            continue;
        };
        if name.starts_with('.') {
            continue;
        }
        let path = if at.is_empty() { name.clone() } else { format!("{at}/{name}") };
        if entry.path().is_dir() {
            collect(root, &path, found);
        } else if is_filter(&entry.path()) {
            found.push(path);
        }
    }
}

/// the filter over the screens from now on. One of the player's own is
/// noted first, for a start after one that takes the game or the GPU down.
pub fn apply(filter: &str) {
    if shelf().on == filter {
        return;
    }
    let own = !filter.is_empty() && BUILT_IN.iter().all(|(name, _)| *name != filter);
    let preset = match BUILT_IN.iter().find(|(name, _)| *name == filter) {
        Some((_, source)) => Ok(Preset::of_source(source)),
        None => {
            let path = shelf()
                .roots
                .iter()
                .map(|root| root.join(filter))
                .find(|path| path.is_file());
            path.ok_or_else(|| "it is not there any more".to_owned())
                .and_then(|path| Preset::load(&path))
        }
    };
    let mut shelf = shelf();
    shelf.on = filter.to_owned();
    if filter.is_empty() {
        zakuro_gpu::set_filter(None);
    } else {
        match preset {
            Ok(preset) => {
                if own {
                    if let Err(error) = crate::settings::write_safely(&marker(), filter.as_bytes()) {
                        log::warn!("could not note the filter, {error}");
                    }
                    shelf.trying = 120;
                }
                zakuro_gpu::set_filter(Some((filter.to_owned(), Arc::new(preset))));
                return;
            }
            Err(error) => {
                zakuro_gpu::set_filter_failed(filter, Some(&error));
                zakuro_gpu::set_filter(None);
            }
        }
    }
    drop(shelf);
    ended();
}

/// the game ending as it should, the filter not what ended it.
pub fn ended() {
    let trying = std::mem::take(&mut shelf().trying);
    if trying > 0 {
        let _ = std::fs::remove_file(marker());
    }
}

/// a picture shown, after enough of which the filter is one that works.
pub fn lasted() {
    let mut shelf = shelf();
    match shelf.trying {
        0 => {}
        1 => {
            drop(shelf);
            ended();
        }
        _ => shelf.trying -= 1,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn built_in_filters_are_listed_and_titled() {
        let names: Vec<_> = built_in().collect();
        assert_eq!(names, ["", "LCD grid", "Scanlines"]);
        assert_eq!(title(""), "Off");
        assert_eq!(title("LCD grid"), "LCD grid");
        assert_eq!(title("crt/Easy.slangp"), "Easy");
    }
}
