//! nfc:u and nfc:m, the 3DS NFC reader and Amiibo application-area service.

use serde::{Deserialize, Serialize};

use std::collections::HashMap;
use std::fs;
use std::path::PathBuf;

use crate::kernel::ipc::{CommandBuffer, Descriptor, Header};
use crate::kernel::object::{KObject, ObjectId};
use crate::kernel::sync::ResetType;
use crate::System;
use zakuro_common::result::{Level, Module, ResultCode, Summary};

const NOT_INITIALIZED: u32 = 0;
const INITIALIZED: u32 = 1;
const SEARCHING_FOR_TAG: u32 = 2;
const TAG_FOUND: u32 = 3;
const TAG_REMOVED: u32 = 4;
const TAG_MOUNTED: u32 = 5;
const TAG_PARTIALLY_MOUNTED: u32 = 6;

const COMMUNICATION_IDLE: u32 = 0;
const COMMUNICATION_INITIALIZED: u32 = 2;
const COMMUNICATION_ACTIVE: u32 = 3;
const APPLICATION_AREA_SIZE: usize = 0xD8;

const INVALID_ARGUMENT: u32 =
    ResultCode::new(Level::Status, Summary::InvalidArgument, Module::Nfc, 81).0;
const INVALID_OPERATION: u32 =
    ResultCode::new(Level::Status, Summary::InvalidState, Module::Nfc, 512).0;
const NEED_CREATE: u32 =
    ResultCode::new(Level::Status, Summary::InvalidState, Module::Nfc, 544).0;
const OPERATION_FAILED: u32 =
    ResultCode::new(Level::Status, Summary::InvalidState, Module::Nfc, 328).0;

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
struct AmiiboTag {
    uid: [u8; 7],
    id: [u8; 8],
}

#[derive(Default, Serialize, Deserialize)]
pub struct NfcState {
    tag_state: u32,
    initialized: bool,
    connected: bool,
    scanning: bool,
    tag: Option<AmiiboTag>,
    open_application_area: Option<u32>,
    application_areas: HashMap<u32, Vec<u8>>,
    events: Option<[ObjectId; 2]>,
}

/// Whether bytes contain the public UID and Amiibo ID fields needed by the
/// keyless reader. Accepts common dumps and catalog-generated identity buffers.
pub fn validate_amiibo(bytes: &[u8]) -> bool {
    parse_amiibo(bytes).is_some()
}

/// Applies a host tag update on the emulation thread. The source bytes are
/// intentionally not retained or modified; only the public tag identity is
/// exposed by the keyless reader.
pub fn set_tag(system: &mut System, bytes: Option<Vec<u8>>) -> Result<(), &'static str> {
    let tag = bytes
        .as_deref()
        .map(|bytes| parse_amiibo(bytes).ok_or("the supplied data has no supported Amiibo identity"))
        .transpose()?;

    let changed = match (&system.services.nfc.tag, &tag) {
        (None, None) => false,
        (Some(old), Some(new)) => old != new,
        _ => true,
    };
    if !changed {
        return Ok(());
    }

    let (was_present, inserted, scanning, initialized) = {
        let nfc = &mut system.services.nfc;
        let was_present = nfc.tag.is_some();
        nfc.tag = tag;
        nfc.open_application_area = None;
        nfc.application_areas.clear();
        (was_present, nfc.tag.is_some(), nfc.scanning, nfc.initialized)
    };

    if initialized && scanning {
        if was_present && inserted {
            signal_event(system, 1);
            signal_event(system, 0);
            system.services.nfc.tag_state = TAG_FOUND;
        } else if inserted {
            clear_event(system, 1);
            signal_event(system, 0);
            system.services.nfc.tag_state = TAG_FOUND;
        } else {
            clear_event(system, 0);
            signal_event(system, 1);
            system.services.nfc.tag_state = TAG_REMOVED;
        }
    }
    Ok(())
}

pub fn handle(system: &mut System, buffer: &CommandBuffer, header: Header, management: bool) -> bool {
    let command = header.command_id();
    let reply = |system: &mut System, values: &[u32]| buffer.reply(&mut system.memory, command, values);
    match command {
        0x0001 => {
            let nfc = &mut system.services.nfc;
            nfc.initialized = true;
            nfc.connected = false;
            nfc.scanning = false;
            nfc.tag_state = INITIALIZED;
            nfc.open_application_area = None;
            reply(system, &[]);
        }
        0x0002 => {
            let nfc = &mut system.services.nfc;
            nfc.initialized = false;
            nfc.connected = false;
            nfc.scanning = false;
            nfc.tag_state = NOT_INITIALIZED;
            nfc.open_application_area = None;
            reply(system, &[]);
        }
        0x0003 => {
            if system.services.nfc.initialized {
                system.services.nfc.connected = true;
                reply(system, &[]);
            } else {
                buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
            }
        }
        0x0004 => {
            let nfc = &mut system.services.nfc;
            nfc.connected = false;
            nfc.scanning = false;
            nfc.open_application_area = None;
            nfc.tag_state = if nfc.initialized { INITIALIZED } else { NOT_INITIALIZED };
            reply(system, &[]);
        }
        0x0005 => {
            if !system.services.nfc.initialized {
                buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
                return true;
            }
            let has_tag = system.services.nfc.tag.is_some();
            let nfc = &mut system.services.nfc;
            nfc.scanning = true;
            nfc.tag_state = if has_tag { TAG_FOUND } else { SEARCHING_FOR_TAG };
            reply(system, &[]);
            if has_tag {
                clear_event(system, 1);
                signal_event(system, 0);
            }
        }
        0x0006 => {
            let nfc = &mut system.services.nfc;
            nfc.scanning = false;
            nfc.open_application_area = None;
            nfc.tag_state = if nfc.initialized { INITIALIZED } else { NOT_INITIALIZED };
            reply(system, &[]);
        }
        0x0007 => {
            if tag_available(system) {
                system.services.nfc.tag_state = TAG_MOUNTED;
                reply(system, &[]);
            } else {
                buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
            }
        }
        0x0008 => {
            let nfc = &mut system.services.nfc;
            nfc.open_application_area = None;
            nfc.tag_state = if nfc.scanning && nfc.tag.is_some() {
                TAG_FOUND
            } else if nfc.initialized {
                INITIALIZED
            } else {
                NOT_INITIALIZED
            };
            reply(system, &[]);
        }
        0x0009 => {
            let result = flush_application_area(system);
            if result == 0 {
                reply(system, &[]);
            } else {
                buffer.reply_error(&mut system.memory, command, result);
            }
        }
        0x000A => reply(system, &[]),
        0x000B | 0x000C => {
            let object = events(system)[command as usize - 0x000B];
            let handle = system.kernel.handles.create(&mut system.kernel.objects, object, "nfc event");
            buffer.set(&mut system.memory, 0, Header::new(command, 1, 2).0);
            buffer.set(&mut system.memory, 1, 0);
            buffer.set(&mut system.memory, 2, Descriptor::handles(1));
            buffer.set(&mut system.memory, 3, handle);
        }
        0x000D => {
            let state = system.services.nfc.tag_state;
            if state == TAG_REMOVED && system.services.nfc.scanning {
                system.services.nfc.tag_state = SEARCHING_FOR_TAG;
            }
            reply(system, &[state]);
        }
        0x000F => {
            let state = if system.services.nfc.connected {
                COMMUNICATION_ACTIVE
            } else if system.services.nfc.initialized {
                COMMUNICATION_INITIALIZED
            } else {
                COMMUNICATION_IDLE
            };
            reply(system, &[state]);
        }
        0x0010 => {
            let payload = tag_info2(system.services.nfc.tag.as_ref());
            reply_payload(system, buffer, command, 0, &payload);
        }
        0x0011 => {
            let result = if tag_available(system) { 0 } else { INVALID_OPERATION };
            let payload = tag_info(system.services.nfc.tag.as_ref());
            reply_payload(system, buffer, command, result, &payload);
        }
        0x0012 => reply(system, &[0]),
        0x0013 => open_application_area(system, buffer, command),
        0x0014 => create_application_area(system, buffer, command),
        0x0015 => read_application_area(system, buffer, command),
        0x0016 => write_application_area(system, buffer, command),
        0x0017 => {
            let result = if tag_mounted(system) { 0 } else { INVALID_OPERATION };
            reply_payload(system, buffer, command, result, &[0; 0xA8]);
        }
        0x0018 => {
            let result = if tag_mounted(system) { 0 } else { INVALID_OPERATION };
            let mut payload = [0; 0x40];
            payload[0..4].copy_from_slice(&[0xD0, 0x07, 1, 1]);
            payload[14..16].copy_from_slice(&(APPLICATION_AREA_SIZE as u16).to_le_bytes());
            if let Some(tag) = system.services.nfc.tag.as_ref() {
                let model = decode_model(&tag.id);
                payload[6..8].copy_from_slice(&model.character_id.to_le_bytes());
                payload[8] = model.character_variant;
                payload[9] = model.series;
                payload[10..12].copy_from_slice(&model.model_number.to_le_bytes());
                payload[12] = model.amiibo_type;
                payload[13] = tag.id[7];
            }
            reply_payload(system, buffer, command, result, &payload);
        }
        0x0019 => reply_payload(system, buffer, command, 0, &[0; 0x3C]),
        0x001A => {
            if tag_available(system) {
                system.services.nfc.tag_state = TAG_PARTIALLY_MOUNTED;
                reply(system, &[]);
            } else {
                buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
            }
        }
        0x001B => {
            let result = if tag_mounted(system) || system.services.nfc.tag_state == TAG_PARTIALLY_MOUNTED {
                0
            } else {
                INVALID_OPERATION
            };
            let payload = model_info(system.services.nfc.tag.as_ref());
            reply_payload(system, buffer, command, result, &payload);
        }
        0x0401 if management => {
            buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
        }
        0x0402 if management => {
            let result = if tag_mounted(system) { 0 } else { INVALID_OPERATION };
            reply_payload(system, buffer, command, result, &[0; 0x40]);
        }
        0x0403 if management => {
            reply_payload(system, buffer, command, 0, &[0; 0xA8]);
        }
        0x0404 | 0x0405 if management => {
            buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
        }
        0x0406 if management => delete_application_area(system, buffer, command),
        0x0407 if management => {
            match has_application_area(system) {
                Ok(exists) => reply(system, &[exists as u32]),
                Err(result) => buffer.reply_error(&mut system.memory, command, result),
            }
        }
        _ => return false,
    }
    true
}

fn parse_amiibo(bytes: &[u8]) -> Option<AmiiboTag> {
    if !matches!(bytes.len(), 532 | 540 | 572)
        || bytes.first() != Some(&0x04)
        || !matches!(bytes[0x5B], 0x02 | 0x03)
    {
        return None;
    }
    Some(AmiiboTag {
        uid: [bytes[0], bytes[1], bytes[2], bytes[4], bytes[5], bytes[6], bytes[7]],
        id: bytes[0x54..0x5C].try_into().ok()?,
    })
}

fn tag_available(system: &System) -> bool {
    system.services.nfc.tag.is_some()
        && matches!(
            system.services.nfc.tag_state,
            TAG_FOUND | TAG_MOUNTED | TAG_PARTIALLY_MOUNTED
        )
}

fn tag_mounted(system: &System) -> bool {
    tag_available(system) && system.services.nfc.tag_state == TAG_MOUNTED
}

fn tag_info(tag: Option<&AmiiboTag>) -> [u8; 0x2C] {
    let mut payload = [0; 0x2C];
    if let Some(tag) = tag {
        payload[0..2].copy_from_slice(&7u16.to_le_bytes());
        payload[3] = 2;
        payload[4..11].copy_from_slice(&tag.uid);
    }
    payload
}

fn tag_info2(tag: Option<&AmiiboTag>) -> [u8; 0x60] {
    let mut payload = [0; 0x60];
    if let Some(tag) = tag {
        payload[0..2].copy_from_slice(&7u16.to_le_bytes());
        payload[3] = 2;
        payload[4..11].copy_from_slice(&tag.uid);
    }
    payload
}

#[derive(Clone, Copy)]
struct AmiiboModel {
    character_id: u16,
    character_variant: u8,
    amiibo_type: u8,
    model_number: u16,
    series: u8,
}

fn decode_model(id: &[u8; 8]) -> AmiiboModel {
    AmiiboModel {
        character_id: u16::from_le_bytes([id[0], id[1]]),
        character_variant: id[2],
        amiibo_type: id[3],
        model_number: u16::from_be_bytes([id[4], id[5]]),
        series: id[6],
    }
}

fn model_info(tag: Option<&AmiiboTag>) -> [u8; 0x38] {
    let mut payload = [0; 0x38];
    if let Some(tag) = tag {
        let model = decode_model(&tag.id);
        payload[0..2].copy_from_slice(&model.character_id.to_le_bytes());
        payload[2] = model.character_variant;
        payload[3] = model.series;
        payload[4..6].copy_from_slice(&model.model_number.to_le_bytes());
        payload[6] = model.amiibo_type;
    }
    payload
}

fn reply_payload(system: &mut System, buffer: &CommandBuffer, command: u16, result: u32, payload: &[u8]) {
    let mut padded = payload.to_vec();
    padded.resize(payload.len().div_ceil(4) * 4, 0);
    buffer.set(
        &mut system.memory,
        0,
        Header::new(command, 1 + (padded.len() / 4) as u32, 0).0,
    );
    buffer.set(&mut system.memory, 1, result);
    system.memory.write_bytes(buffer.address() + 8, &padded);
}

fn read_static_buffer(
    system: &mut System,
    buffer: &CommandBuffer,
    index: u32,
) -> Option<(u32, Vec<u8>)> {
    let header = buffer.header(&mut system.memory);
    let mut at = 1 + header.normal_params();
    let end = at + header.translate_params();
    let mut static_buffer_index = 0;
    while at < end {
        let descriptor = buffer.get(&mut system.memory, at);
        match Descriptor::parse(descriptor) {
            Descriptor::StaticBuffer { size, .. } => {
                if at + 1 >= end {
                    log::warn!("NFC request has a truncated static-buffer descriptor");
                    return None;
                }
                let address = buffer.get(&mut system.memory, at + 1);
                if static_buffer_index == index {
                    let mut bytes = vec![0; size as usize];
                    system.memory.read_bytes(address, &mut bytes);
                    return Some((address, bytes));
                }
                static_buffer_index += 1;
                at += 2;
            }
            Descriptor::Handles { count, .. } => at += 1 + count,
            Descriptor::MappedBuffer { .. } => at += 2,
            Descriptor::CurrentProcessId => at += 2,
            Descriptor::Unknown(_) => at += 1,
        }
    }
    let request_prefix = (1..=4)
        .map(|word| format!("{:08X}", buffer.get(&mut system.memory, word)))
        .collect::<Vec<_>>()
        .join(" ");
    let translate_words = (1 + header.normal_params()..end)
        .map(|word| format!("{:08X}", buffer.get(&mut system.memory, word)))
        .collect::<Vec<_>>()
        .join(" ");
    log::warn!(
        "NFC command 0x{:04X} static-buffer argument {index} is unavailable ({} normal words, {} translate words, {static_buffer_index} static buffers); request prefix [{}], translate [{}]",
        header.command_id(),
        header.normal_params(),
        header.translate_params(),
        request_prefix,
        translate_words
    );
    None
}

fn reply_static_buffer(
    system: &mut System,
    buffer: &CommandBuffer,
    command: u16,
    result: u32,
    bytes: &[u8],
) -> bool {
    let Some(tls) = system.kernel.current().map(|thread| thread.tls) else {
        log::warn!("Amiibo application-area reply rejected: no current thread TLS");
        buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
        return false;
    };
    let (address, capacity) = buffer.static_buffer(&mut system.memory, tls, 0);
    if bytes.len() > capacity as usize {
        log::warn!(
            "Amiibo application-area reply rejected: {} bytes do not fit the {}-byte output buffer",
            bytes.len(),
            capacity
        );
        buffer.reply_error(&mut system.memory, command, INVALID_ARGUMENT);
        return false;
    }
    system.memory.write_bytes(address, bytes);
    buffer.set(&mut system.memory, 0, Header::new(command, 1, 2).0);
    buffer.set(&mut system.memory, 1, result);
    buffer.set(
        &mut system.memory,
        2,
        Descriptor::static_buffer(bytes.len() as u32, 0),
    );
    buffer.set(&mut system.memory, 3, address);
    log::info!(
        "returned {} bytes through the Amiibo application-area output buffer",
        bytes.len()
    );
    true
}

fn tag_directory(system: &System) -> Option<PathBuf> {
    let tag = system.services.nfc.tag.as_ref()?;
    let data_dir = system.config.data_dir.as_ref()?;
    let id = tag.id.iter().map(|byte| format!("{byte:02x}")).collect::<String>();
    let uid = tag.uid.iter().map(|byte| format!("{byte:02x}")).collect::<String>();
    Some(data_dir.join("amiibo").join(format!("{id}-{uid}")))
}

fn area_path(system: &System, access_id: u32) -> Option<PathBuf> {
    Some(tag_directory(system)?.join(format!("area-{access_id:08X}.bin")))
}

fn has_application_area(system: &System) -> Result<bool, u32> {
    if system.services.nfc.application_areas.values().any(|area| !area.is_empty()) {
        return Ok(true);
    }
    let Some(directory) = tag_directory(system) else {
        return Ok(false);
    };
    match fs::read_dir(&directory) {
        Ok(entries) => {
            for entry in entries {
                let entry = entry.map_err(|error| {
                    log::error!("Could not inspect Amiibo application areas in {}: {error}", directory.display());
                    OPERATION_FAILED
                })?;
                let name = entry.file_name();
                let name = name.to_string_lossy();
                if name.starts_with("area-") && name.ends_with(".bin") {
                    return Ok(true);
                }
            }
            Ok(false)
        }
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => Ok(false),
        Err(error) => {
            log::error!("Could not inspect Amiibo application areas in {}: {error}", directory.display());
            Err(OPERATION_FAILED)
        }
    }
}

fn load_application_area(system: &mut System, access_id: u32) -> Result<Option<Vec<u8>>, u32> {
    if let Some(bytes) = system.services.nfc.application_areas.get(&access_id) {
        return Ok(Some(bytes.clone()));
    }
    let Some(path) = area_path(system, access_id) else {
        return Ok(None);
    };
    match fs::read(&path) {
        Ok(mut bytes) if bytes.len() <= APPLICATION_AREA_SIZE => {
            bytes.resize(APPLICATION_AREA_SIZE, 0);
            system.services.nfc.application_areas.insert(access_id, bytes.clone());
            Ok(Some(bytes))
        }
        Ok(_) => {
            log::error!("Amiibo application-area file has an invalid size: {}", path.display());
            Err(OPERATION_FAILED)
        }
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => Ok(None),
        Err(error) => {
            log::error!("Could not read Amiibo application-area file {}: {error}", path.display());
            Err(OPERATION_FAILED)
        }
    }
}

fn save_application_area(system: &System, access_id: u32, bytes: &[u8]) -> Result<(), u32> {
    let Some(path) = area_path(system, access_id) else {
        log::error!(
            "Could not save Amiibo application area {access_id:08X}: active tag or game data directory is unavailable"
        );
        return Err(OPERATION_FAILED);
    };
    let Some(parent) = path.parent() else {
        log::error!("Could not save Amiibo application-area file {}: no parent directory", path.display());
        return Err(OPERATION_FAILED);
    };
    if let Err(error) = fs::create_dir_all(parent).and_then(|()| fs::write(&path, bytes)) {
        log::error!("Could not save Amiibo application-area file {}: {error}", path.display());
        return Err(OPERATION_FAILED);
    }
    log::info!(
        "saved Amiibo application area {access_id:08X} ({} bytes) to {}",
        bytes.len(),
        path.display()
    );
    Ok(())
}

fn open_application_area(system: &mut System, buffer: &CommandBuffer, command: u16) {
    let access_id = buffer.get(&mut system.memory, 1);
    log::info!("opening Amiibo application area {access_id:08X}");
    if !tag_mounted(system) {
        log::warn!("Amiibo application-area open rejected: no mounted tag");
        buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
        return;
    }
    match load_application_area(system, access_id) {
        Ok(Some(_)) => {
            log::info!("opened existing Amiibo application area {access_id:08X}");
            system.services.nfc.open_application_area = Some(access_id);
            buffer.reply(&mut system.memory, command, &[]);
        }
        Ok(None) => {
            log::info!("Amiibo application area {access_id:08X} does not exist yet");
            buffer.reply_error(&mut system.memory, command, NEED_CREATE);
        }
        Err(result) => buffer.reply_error(&mut system.memory, command, result),
    }
}

fn create_application_area(system: &mut System, buffer: &CommandBuffer, command: u16) {
    let access_id = buffer.get(&mut system.memory, 1);
    let size = buffer.get(&mut system.memory, 2) as usize;
    log::info!("creating Amiibo application area {access_id:08X} ({size} bytes)");
    if !tag_mounted(system) {
        log::warn!("Amiibo application-area create rejected: no mounted tag");
        buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
        return;
    }
    if size > APPLICATION_AREA_SIZE {
        log::warn!("Amiibo application-area create rejected: invalid size {size}");
        buffer.reply_error(&mut system.memory, command, INVALID_ARGUMENT);
        return;
    }
    let Some((_, source)) = read_static_buffer(system, buffer, 0) else {
        log::warn!("Amiibo application-area create rejected: static buffer is unavailable");
        buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
        return;
    };
    if size > source.len() {
        log::warn!(
            "Amiibo application-area create rejected: requested {size} bytes from a {}-byte buffer",
            source.len()
        );
        buffer.reply_error(&mut system.memory, command, INVALID_ARGUMENT);
        return;
    }
    let mut area = vec![0; APPLICATION_AREA_SIZE];
    area[..size].copy_from_slice(&source[..size]);
    match save_application_area(system, access_id, &area) {
        Ok(()) => {
            let nfc = &mut system.services.nfc;
            nfc.application_areas.insert(access_id, area);
            nfc.open_application_area = Some(access_id);
            buffer.reply(&mut system.memory, command, &[]);
        }
        Err(result) => buffer.reply_error(&mut system.memory, command, result),
    }
}

fn read_application_area(system: &mut System, buffer: &CommandBuffer, command: u16) {
    let size = buffer.get(&mut system.memory, 1) as usize;
    let access_id = system.services.nfc.open_application_area;
    log::info!(
        "reading Amiibo application area {} ({size} bytes)",
        access_id.map_or_else(|| "not open".to_string(), |id| format!("{id:08X}"))
    );
    let Some(access_id) = access_id else {
        log::warn!("Amiibo application-area read rejected: no area is open");
        buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
        return;
    };
    if !tag_mounted(system) {
        log::warn!("Amiibo application-area read rejected: no mounted tag");
        buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
        return;
    }
    if size > APPLICATION_AREA_SIZE {
        log::warn!("Amiibo application-area read rejected: invalid size {size}");
        buffer.reply_error(&mut system.memory, command, INVALID_ARGUMENT);
        return;
    }
    match load_application_area(system, access_id) {
        Ok(Some(area)) => {
            log::info!("loaded Amiibo application area {access_id:08X} for reading");
            reply_static_buffer(system, buffer, command, 0, &area[..size]);
        }
        Ok(None) => {
            log::warn!("Amiibo application area {access_id:08X} disappeared before reading");
            buffer.reply_error(&mut system.memory, command, NEED_CREATE);
        }
        Err(result) => buffer.reply_error(&mut system.memory, command, result),
    }
}

fn write_application_area(system: &mut System, buffer: &CommandBuffer, command: u16) {
    let size = buffer.get(&mut system.memory, 1) as usize;
    let access_id = system.services.nfc.open_application_area;
    log::info!(
        "writing Amiibo application area {} ({size} bytes)",
        access_id.map_or_else(|| "not open".to_string(), |id| format!("{id:08X}"))
    );
    let Some(access_id) = access_id else {
        log::warn!("Amiibo application-area write rejected: no area is open");
        buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
        return;
    };
    if !tag_mounted(system) {
        log::warn!("Amiibo application-area write rejected: no mounted tag");
        buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
        return;
    }
    if size == 0 || size > APPLICATION_AREA_SIZE {
        log::warn!("Amiibo application-area write rejected: invalid size {size}");
        buffer.reply_error(&mut system.memory, command, INVALID_ARGUMENT);
        return;
    }
    let Some((_, source)) = read_static_buffer(system, buffer, 0) else {
        log::warn!("Amiibo application-area write rejected: static buffer is unavailable");
        buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
        return;
    };
    if size > source.len() {
        log::warn!(
            "Amiibo application-area write rejected: requested {size} bytes from a {}-byte buffer",
            source.len()
        );
        buffer.reply_error(&mut system.memory, command, INVALID_ARGUMENT);
        return;
    }
    let Some(mut area) = system.services.nfc.application_areas.get(&access_id).cloned() else {
        log::warn!("Amiibo application-area write rejected: area {access_id:08X} was not created");
        buffer.reply_error(&mut system.memory, command, NEED_CREATE);
        return;
    };
    area[..size].copy_from_slice(&source[..size]);
    match save_application_area(system, access_id, &area) {
        Ok(()) => {
            system.services.nfc.application_areas.insert(access_id, area);
            buffer.reply(&mut system.memory, command, &[]);
        }
        Err(result) => buffer.reply_error(&mut system.memory, command, result),
    }
}

fn flush_application_area(system: &System) -> u32 {
    let Some(access_id) = system.services.nfc.open_application_area else {
        return 0;
    };
    log::info!("flushing Amiibo application area {access_id:08X}");
    let Some(area) = system.services.nfc.application_areas.get(&access_id) else {
        log::warn!("Amiibo application-area flush rejected: area {access_id:08X} was not created");
        return NEED_CREATE;
    };
    save_application_area(system, access_id, area).map_or_else(|result| result, |_| 0)
}

fn delete_application_area(system: &mut System, buffer: &CommandBuffer, command: u16) {
    let Some(access_id) = system.services.nfc.open_application_area else {
        buffer.reply_error(&mut system.memory, command, INVALID_OPERATION);
        return;
    };
    if let Some(path) = area_path(system, access_id) {
        if let Err(error) = fs::remove_file(&path) {
            if error.kind() != std::io::ErrorKind::NotFound {
                log::error!("Could not delete Amiibo application-area file {}: {error}", path.display());
                buffer.reply_error(&mut system.memory, command, OPERATION_FAILED);
                return;
            }
        }
    }
    system.services.nfc.application_areas.remove(&access_id);
    system.services.nfc.open_application_area = None;
    buffer.reply(&mut system.memory, command, &[]);
}

fn signal_event(system: &mut System, index: usize) {
    let object = system.services.nfc.events.and_then(|events| events.get(index).copied());
    if let Some(KObject::Event(event)) = object.and_then(|object| system.kernel.objects.get_mut(object)) {
        event.signaled = true;
    }
}

fn clear_event(system: &mut System, index: usize) {
    let object = system.services.nfc.events.and_then(|events| events.get(index).copied());
    if let Some(KObject::Event(event)) = object.and_then(|object| system.kernel.objects.get_mut(object)) {
        event.signaled = false;
    }
}

fn events(system: &mut System) -> [ObjectId; 2] {
    if let Some(events) = system.services.nfc.events {
        return events;
    }
    let events = ["nfc:TagInRange", "nfc:TagOutOfRange"].map(|name| {
        let object = system
            .kernel
            .objects
            .insert(KObject::Event(crate::kernel::sync::Event::new(ResetType::OneShot, name)));
        system.kernel.objects.add_ref(object);
        object
    });
    system.services.nfc.events = Some(events);
    events
}

#[cfg(test)]
mod tests {
    use super::*;

    fn dump(size: usize) -> Vec<u8> {
        let mut bytes = vec![0; size];
        bytes[0] = 0x04;
        bytes[0x5B] = 0x02;
        bytes
    }

    #[test]
    fn accepts_common_dump_sizes_and_rejects_non_amiibo_data() {
        for size in [532, 540, 572] {
            assert!(validate_amiibo(&dump(size)));
        }
        let mut wrong_manufacturer = dump(540);
        wrong_manufacturer[0] = 0x05;
        assert!(!validate_amiibo(&wrong_manufacturer));
        let mut wrong_id = dump(540);
        wrong_id[0x5B] = 0x01;
        assert!(!validate_amiibo(&wrong_id));
        assert!(!validate_amiibo(&dump(539)));
    }

    #[test]
    fn extracts_the_public_uid_and_amiibo_id() {
        let mut bytes = dump(540);
        bytes[..8].copy_from_slice(&[4, 1, 2, 0x07, 3, 4, 5, 6]);
        bytes[0x54..0x5C].copy_from_slice(&[1, 2, 3, 4, 5, 6, 7, 2]);
        let tag = parse_amiibo(&bytes).expect("valid Amiibo identity data");
        assert_eq!(tag.uid, [4, 1, 2, 3, 4, 5, 6]);
        assert_eq!(tag.id, [1, 2, 3, 4, 5, 6, 7, 2]);
    }

    #[test]
    fn decodes_public_model_fields_for_the_nfp_info_responses() {
        let model = decode_model(&[0x23, 0x01, 0x0A, 2, 0x34, 0x56, 0x78, 2]);
        assert_eq!(model.character_id, 0x123);
        assert_eq!(model.character_variant, 0xA);
        assert_eq!(model.amiibo_type, 2);
        assert_eq!(model.model_number, 0x3456);
        assert_eq!(model.series, 0x78);
    }

    #[test]
    fn decodes_the_catalog_link_amiibo_as_link() {
        let model = decode_model(&[0x01, 0x00, 0x00, 0x00, 0x00, 0x04, 0x00, 0x02]);
        assert_eq!(model.character_id, 1);
        assert_eq!(model.model_number, 4);
    }

    #[test]
    fn reads_application_area_inputs_from_request_static_buffers() {
        let (mut system, buffer) = crate::services::tests::system_with_thread();
        let tag_info_address = buffer.address() + 0x200;
        let area_address = buffer.address() + 0x300;
        let tag_info = [0x12, 0x34, 0x56];
        let area = [0xAB; APPLICATION_AREA_SIZE];

        system.memory.write_bytes(tag_info_address, &tag_info);
        system.memory.write_bytes(area_address, &area);
        buffer.set(&mut system.memory, 0, Header::new(0x0016, 1, 6).0);
        buffer.set(&mut system.memory, 1, APPLICATION_AREA_SIZE as u32);
        buffer.set(
            &mut system.memory,
            2,
            0x20,
        );
        buffer.set(&mut system.memory, 3, 0);
        buffer.set(
            &mut system.memory,
            4,
            Descriptor::static_buffer(tag_info.len() as u32, 3),
        );
        buffer.set(&mut system.memory, 5, tag_info_address);
        buffer.set(
            &mut system.memory,
            6,
            Descriptor::static_buffer(area.len() as u32, 7),
        );
        buffer.set(&mut system.memory, 7, area_address);

        assert_eq!(
            read_static_buffer(&mut system, &buffer, 0).unwrap(),
            (tag_info_address, tag_info.to_vec())
        );
        assert_eq!(
            read_static_buffer(&mut system, &buffer, 1).unwrap(),
            (area_address, area.to_vec())
        );
    }

    #[test]
    fn writes_application_area_from_the_single_request_static_buffer() {
        let (mut system, buffer) = crate::services::tests::system_with_thread();
        let data_dir = std::env::temp_dir().join(format!(
            "apricot-nfc-write-{}-{}",
            std::process::id(),
            std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .unwrap()
                .as_nanos()
        ));
        system.config.data_dir = Some(data_dir.clone());
        let mut tag = dump(540);
        tag[..8].copy_from_slice(&[4, 1, 2, 0x07, 3, 4, 5, 6]);
        tag[0x54..0x5C].copy_from_slice(&[1, 2, 3, 4, 5, 6, 7, 2]);
        set_tag(&mut system, Some(tag)).unwrap();

        let access_id = 0x1011_0E00;
        system.services.nfc.tag_state = TAG_MOUNTED;
        system.services.nfc.open_application_area = Some(access_id);
        system
            .services
            .nfc
            .application_areas
            .insert(access_id, vec![0; APPLICATION_AREA_SIZE]);

        let address = buffer.address() + 0x300;
        let area = [0xA5; APPLICATION_AREA_SIZE];
        system.memory.write_bytes(address, &area);
        buffer.set(&mut system.memory, 0, Header::new(0x0016, 1, 2).0);
        buffer.set(&mut system.memory, 1, APPLICATION_AREA_SIZE as u32);
        buffer.set(
            &mut system.memory,
            2,
            Descriptor::static_buffer(area.len() as u32, 7),
        );
        buffer.set(&mut system.memory, 3, address);

        write_application_area(&mut system, &buffer, 0x0016);

        assert_eq!(buffer.get(&mut system.memory, 1), 0);
        assert_eq!(
            fs::read(area_path(&system, access_id).unwrap()).unwrap(),
            area.to_vec()
        );
        fs::remove_dir_all(data_dir).unwrap();
    }
}
