//! Stage 4 play extras: save-state files, the fast-forward shortcut, and the
//! wireless snapshot the pause sheet reads.

use std::collections::HashSet;
use std::path::{Path, PathBuf};
use std::sync::{Mutex, MutexGuard, PoisonError};
use std::time::Instant;

use zakuro_core::services::uds::{self, Activity};
use zakuro_core::System;

use crate::input::{FN, L1, L2, L3, R1, R2, R3, SELECT, START};
use crate::settings::{Player, RoomMode, Settings};

pub const STATE_SLOTS: usize = 3;

static NOTE: Mutex<String> = Mutex::new(String::new());
static WIRELESS: Mutex<String> = Mutex::new(String::new());

fn note_lock() -> MutexGuard<'static, String> {
    NOTE.lock().unwrap_or_else(PoisonError::into_inner)
}

fn wireless_lock() -> MutexGuard<'static, String> {
    WIRELESS.lock().unwrap_or_else(PoisonError::into_inner)
}

pub fn set_note(text: impl Into<String>) {
    *note_lock() = text.into();
}

pub fn take_note() -> String {
    std::mem::take(&mut *note_lock())
}

pub fn note() -> String {
    note_lock().clone()
}

/// a save state slot's file beside the game's saves, slots from 1.
pub fn state_path(data: &Path, slot: usize) -> PathBuf {
    data.join(format!("state-{slot}.bin"))
}

pub fn saved_slots(data: &Path) -> [bool; STATE_SLOTS] {
    std::array::from_fn(|index| state_path(data, index + 1).is_file())
}

pub fn save_state(system: &mut System, path: &Path) -> Result<(), String> {
    use std::io::Write;
    let began = Instant::now();
    let state = match system.save_state() {
        Ok(state) => state,
        Err(error) => {
            log::warn!("state: {error}");
            return Err(error);
        }
    };
    let written = path.with_extension("bin.new");
    let wrote = std::fs::File::create(&written)
        .and_then(|mut file| file.write_all(&state).and_then(|()| file.sync_all()))
        .and_then(|()| std::fs::rename(&written, path));
    if let Err(error) = wrote {
        log::warn!("state: {} could not be written, {error}", path.display());
        let _ = std::fs::remove_file(&written);
        return Err("The state could not be written".into());
    }
    log::info!(
        "state: saved at frame {}, {} KiB, {} ms",
        system.frames,
        state.len() / 1024,
        began.elapsed().as_millis()
    );
    Ok(())
}

pub fn load_state(system: &mut System, path: &Path) -> Result<(), String> {
    let began = Instant::now();
    let state = std::fs::read(path).map_err(|_| "No saved state".to_owned())?;
    if let Err(error) = system.load_state(&state) {
        log::warn!("state: {error}");
        return Err(error);
    }
    log::info!(
        "state: loaded frame {}, {} KiB, {} ms",
        system.frames,
        state.len() / 1024,
        began.elapsed().as_millis()
    );
    Ok(())
}

/// the keys a shortcut holds. Off is empty. Combos the settings rows offer.
pub fn shortcut_keys(name: &str) -> Option<&'static [u16]> {
    match name {
        "" | "off" => Some(&[]),
        "FN+R2" => Some(&[FN, R2]),
        "Select+R2" => Some(&[SELECT, R2]),
        "FN+Start" => Some(&[FN, START]),
        "L3+Start" => Some(&[L3, START]),
        "Select+Start" => Some(&[SELECT, START]),
        "FN+L1" => Some(&[FN, L1]),
        "L3+L1" => Some(&[L3, L1]),
        "FN+L2" => Some(&[FN, L2]),
        "FN+R1" => Some(&[FN, R1]),
        "L3+R1" => Some(&[L3, R1]),
        "FN+Select" => Some(&[FN, SELECT]),
        "L3+Select" => Some(&[L3, SELECT]),
        "R3" => Some(&[R3]),
        "FN+R3" => Some(&[FN, R3]),
        "L3+R2" => Some(&[L3, R2]),
        _ => None,
    }
}

/// the combo a shortcut uses, the built-in one when the setting is empty.
pub fn shortcut_or<'a>(chosen: &'a str, fallback: &'a str) -> &'a str {
    if chosen.is_empty() { fallback } else { chosen }
}

/// whether the combo just became held.
pub fn shortcut_fired(keys: &HashSet<u16>, held: &HashSet<u16>, name: &str) -> bool {
    shortcut_keys(name).is_some_and(|combo| {
        !combo.is_empty() && combo.iter().all(|key| keys.contains(key)) && combo.iter().any(|key| !held.contains(key))
    })
}

pub fn shortcut_down(keys: &HashSet<u16>, name: &str) -> bool {
    shortcut_keys(name).is_some_and(|combo| !combo.is_empty() && combo.iter().all(|key| keys.contains(key)))
}

/// local wireless from the settings. Off stays off. The device address is
/// made once and kept with the settings.
pub fn wireless(settings: &mut Settings, path: &Path, game: &str, title: u64) -> Option<zakuro_core::wireless::Settings> {
    let on = crate::DOWNLOAD_PLAY.load(std::sync::atomic::Ordering::Relaxed)
        || std::env::var("ZAKURO_WIRELESS").map_or(settings.local_wireless, |value| value != "0");
    if let Some(wireless) = crate::WIRELESS.get() {
        wireless(on);
    }
    if !on {
        return None;
    }
    let mut wireless = zakuro_core::wireless::Settings::default();
    let mac = settings
        .wireless_mac
        .as_deref()
        .and_then(zakuro_core::wireless::parse_mac)
        .unwrap_or_else(|| {
            let mac = zakuro_core::wireless::new_mac();
            let text = zakuro_core::wireless::mac_string(&mac);
            settings.wireless_mac = Some(text.clone());
            // the running settings may hold this game's overrides; the
            // address belongs on the global file alone.
            let mut stored: Settings = crate::settings::load(path);
            stored.wireless_mac = Some(text);
            crate::settings::save(path, &stored);
            mac
        });
    wireless.mac = Some(mac);
    wireless.port = settings.wireless_port;
    wireless.name = settings.name.clone();
    wireless.game = game.to_owned();
    wireless.blocked = settings.blocked.iter().filter_map(|player| zakuro_core::wireless::parse_mac(&player.id)).collect();
    wireless.parse_peers(&settings.wireless_peers.join(","));
    wireless.parse_peers(&settings.favorites.iter().map(|player| player.address.as_str()).collect::<Vec<_>>().join(","));
    wireless.title = title;
    wireless.room = match settings.room {
        RoomMode::Join if !settings.room_address.trim().is_empty() => Some(zakuro_core::wireless::Room::Join {
            address: settings.room_address.trim().to_owned(),
            password: settings.room_password.clone(),
        }),
        RoomMode::Host => Some(zakuro_core::wireless::Room::Host {
            port: zakuro_core::room::PORT,
            password: settings.room_password.clone(),
        }),
        _ => None,
    };
    Some(wireless)
}

pub fn publish(system: &System, settings: &Settings, data: &Path) {
    let status = match uds::activity(system) {
        Activity::Off => "Off",
        Activity::Idle => "On, idle",
        Activity::Searching => "Searching",
        Activity::Hosting(_) => "Hosting",
        Activity::Connected(_) => "Connected",
    };
    let nearby: Vec<serde_json::Value> = uds::found(system)
        .into_iter()
        .map(|player| {
            serde_json::json!({
                "id": zakuro_core::wireless::mac_string(&player.mac),
                "name": player.name,
                "game": player.game,
                "address": player.address.to_string(),
                "favorite": settings.favorites.iter().any(|kept| kept.id == zakuro_core::wireless::mac_string(&player.mac)),
            })
        })
        .collect();
    let room: Vec<String> = uds::room(system).iter().map(zakuro_core::wireless::mac_string).collect();
    let snapshot = serde_json::json!({
        "on": settings.local_wireless,
        "status": status,
        "nearby": nearby,
        "room": room,
        "roomStatus": uds::room_status(system).unwrap_or_default(),
        "hosting": matches!(uds::activity(system), Activity::Hosting(_)),
        "favorites": settings.favorites,
        "blocked": settings.blocked,
        "peers": settings.wireless_peers,
        "port": settings.wireless_port,
        "roomMode": match settings.room { RoomMode::Off => "off", RoomMode::Join => "join", RoomMode::Host => "host" },
        "roomAddress": settings.room_address,
        "roomPassword": !settings.room_password.is_empty(),
        "localPort": uds::port(system).unwrap_or_default(),
        "consoleId": settings.wireless_mac.as_deref().unwrap_or_default(),
        "slots": saved_slots(data),
        "saveStates": settings.save_states,
        "note": note(),
    });
    *wireless_lock() = snapshot.to_string();
}

pub fn snapshot() -> String {
    let text = wireless_lock().clone();
    if text.is_empty() {
        "{\"on\":false,\"status\":\"Off\",\"nearby\":[],\"room\":[],\"favorites\":[],\"blocked\":[],\"peers\":[],\"saveStates\":false,\"note\":\"\"}".into()
    } else {
        text
    }
}

pub fn keep_player(list: &mut Vec<Player>, id: &str, name: &str, address: &str, keep: bool) {
    list.retain(|player| player.id != id);
    if keep {
        list.push(Player { id: id.to_owned(), name: name.to_owned(), address: address.to_owned() });
    }
}

/// a pause action the game thread carries out after the sheet closes.
pub enum PauseAction<'a> {
    Save(usize),
    Load(usize),
    Invite(&'a str),
    Kick(&'a str),
}

pub fn pause_action(result: &str) -> Option<PauseAction<'_>> {
    if let Some(slot) = result.strip_prefix("save:").and_then(|slot| slot.parse().ok()) {
        return (1..=STATE_SLOTS).contains(&slot).then_some(PauseAction::Save(slot));
    }
    if let Some(slot) = result.strip_prefix("load:").and_then(|slot| slot.parse().ok()) {
        return (1..=STATE_SLOTS).contains(&slot).then_some(PauseAction::Load(slot));
    }
    if let Some(mac) = result.strip_prefix("invite:") {
        return Some(PauseAction::Invite(mac));
    }
    result.strip_prefix("kick:").map(PauseAction::Kick)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn fast_forward_shortcut_starts_off_and_matches_a_chosen_combo() {
        assert!(!shortcut_down(&HashSet::from([FN, R2]), ""));
        assert!(shortcut_down(&HashSet::from([FN, R2]), "FN+R2"));
        assert!(!shortcut_down(&HashSet::from([FN]), "FN+R2"));
        assert!(shortcut_keys("nope").is_none());
    }

    #[test]
    fn save_state_slots_sit_beside_the_game_saves() {
        let data = Path::new("/pack/data");
        assert_eq!(state_path(data, 2), PathBuf::from("/pack/data/state-2.bin"));
    }

    #[test]
    fn pause_actions_name_a_slot_or_a_device() {
        assert!(matches!(pause_action("save:2"), Some(PauseAction::Save(2))));
        assert!(pause_action("save:4").is_none());
        assert!(matches!(pause_action("invite:02:00:00:00:00:01"), Some(PauseAction::Invite(_))));
    }
}
