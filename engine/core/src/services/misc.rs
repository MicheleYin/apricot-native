//! small services that need only a handful of commands to keep a title moving.

use crate::kernel::ipc::{CommandBuffer, Descriptor, Header};
use crate::System;

/// what am answers for a title that is not installed.
const TITLE_NOT_FOUND: u32 = 0xD8A0_83FA;
/// invalid title id in a GetPatchTitleInfos list.
const INVALID_TID_IN_LIST: u32 = 0xE0E0_8002;

/// AM TitleInfo size (title id, size, version, type).
const TITLE_INFO_SIZE: usize = 0x18;

pub fn handle(
    system: &mut System,
    buffer: &CommandBuffer,
    header: Header,
    service: &str,
) -> bool {
    let command = header.command_id();
    match service {
        // -- Power and shell state ------------------------------------------
        "ptm:u" | "ptm:s" | "ptm:sysm" | "ptm:play" => match command {
            // GetAdapterState, 1 = plugged in / GetShellState, 1 = open.
            0x0005 | 0x0006 => {
                buffer.reply(&mut system.memory, command, &[1]);
                true
            }
            // GetBatteryLevel, 5 = full.
            0x0007 => {
                buffer.reply(&mut system.memory, command, &[5]);
                true
            }
            // GetBatteryChargeState, not charging.
            0x0008 => {
                buffer.reply(&mut system.memory, command, &[0]);
                true
            }
            // GetPedometerState / GetTotalStepCount
            0x0009 | 0x000C => {
                buffer.reply(&mut system.memory, command, &[0]);
                true
            }
            // GetStepHistory(hours, start time, buffer), no steps in any of
            // those hours
            0x000B => {
                let hours = buffer.get(&mut system.memory, 1).min(0x8000);
                let pointer = buffer.get(&mut system.memory, 5);
                system.memory.write_bytes(pointer, &vec![0; hours as usize * 2]);
                buffer.reply(&mut system.memory, command, &[]);
                true
            }
            _ => false,
        },

        // -- Network daemons ------------------------------------------------
        "ndm:u" => match command {
            // EnterExclusiveState / LeaveExclusiveState / SuspendDaemons /
            // ResumeDaemons / OverrideDefaultDaemons, all no-ops offline.
            0x0001 | 0x0002 | 0x0006 | 0x0007 | 0x0008 | 0x0009 | 0x000A | 0x000E | 0x0014 => {
                buffer.reply(&mut system.memory, command, &[]);
                true
            }
            _ => false,
        },

        // -- Installed titles -----------------------------------------------
        // Baked updates and DLC are reported as installed for this title.
        "am:app" => match command {
            // GetDLCContentInfoCount(media type, title id)
            0x1001 => {
                let title_id = read_u64(system, buffer, 2);
                match system.dlc.iter().find(|dlc| dlc.title_id == title_id) {
                    Some(dlc) => buffer.reply(
                        &mut system.memory,
                        command,
                        &[dlc.contents.len() as u32],
                    ),
                    None => buffer.reply_error(&mut system.memory, command, TITLE_NOT_FOUND),
                }
                true
            }
            // FindDLCContentInfos(media type, title id, count, indices, output)
            0x1002 => {
                let title_id = read_u64(system, buffer, 2);
                let count = buffer.get(&mut system.memory, 4);
                let (indices, out) = (
                    buffer.get(&mut system.memory, 6),
                    buffer.get(&mut system.memory, 8),
                );
                let Some(contents) = system
                    .dlc
                    .iter()
                    .find(|dlc| dlc.title_id == title_id)
                    .map(|dlc| dlc.contents.clone())
                else {
                    buffer.reply_error(&mut system.memory, command, TITLE_NOT_FOUND);
                    return true;
                };
                for i in 0..count {
                    use zakuro_cpu::Bus;
                    let index = system.memory.read16(indices + i * 2);
                    if let Some(content) = contents.iter().find(|content| content.index == index) {
                        write_content_info(system, out + i * CONTENT_INFO_SIZE, content);
                    }
                }
                buffer.reply(&mut system.memory, command, &[]);
                true
            }
            // ListDLCContentInfos(count, media type, title id, first, output)
            0x1003 => {
                let count = buffer.get(&mut system.memory, 1) as usize;
                let title_id = read_u64(system, buffer, 3);
                let first = buffer.get(&mut system.memory, 5) as usize;
                let out = buffer.get(&mut system.memory, 7);
                let Some(dlc) = system.dlc.iter().find(|dlc| dlc.title_id == title_id) else {
                    buffer.reply_error(&mut system.memory, command, TITLE_NOT_FOUND);
                    return true;
                };
                let contents: Vec<_> = dlc.contents.iter().skip(first).take(count).copied().collect();
                for (i, content) in contents.iter().enumerate() {
                    write_content_info(system, out + i as u32 * CONTENT_INFO_SIZE, content);
                }
                buffer.reply(&mut system.memory, command, &[contents.len() as u32]);
                true
            }
            // GetDLCTitleInfos(media type, count, title ids, output)
            0x1005 => {
                let count = buffer.get(&mut system.memory, 2);
                let (ids, out) = (buffer.get(&mut system.memory, 4), buffer.get(&mut system.memory, 6));
                for i in 0..count {
                    use zakuro_cpu::Bus;
                    let title_id = system.memory.read32(ids + i * 8) as u64
                        | (system.memory.read32(ids + i * 8 + 4) as u64) << 32;
                    if !zakuro_fs::title_id::is_dlc(title_id) {
                        reply_with_mapped(system, buffer, header, INVALID_TID_IN_LIST);
                        return true;
                    }
                    let Some(dlc) = system.dlc.iter().find(|dlc| dlc.title_id == title_id) else {
                        reply_with_mapped(system, buffer, header, TITLE_NOT_FOUND);
                        return true;
                    };
                    let mut info = [0u8; TITLE_INFO_SIZE];
                    info[0..8].copy_from_slice(&title_id.to_le_bytes());
                    info[16..18].copy_from_slice(&dlc.version.to_le_bytes());
                    info[20..24].copy_from_slice(&0x40u32.to_le_bytes());
                    system.memory.write_bytes(out + i * TITLE_INFO_SIZE as u32, &info);
                }
                buffer.reply(&mut system.memory, command, &[]);
                true
            }
            // GetDLCOrLicenseNumTickets is not backed by a real ticket store.
            0x1006 => {
                buffer.reply_error(&mut system.memory, command, TITLE_NOT_FOUND);
                true
            }
            // ListDataTitleTicketInfos(count, title id, first, output)
            0x1007 => {
                let count = buffer.get(&mut system.memory, 1);
                let title_id = read_u64(system, buffer, 2);
                let first = buffer.get(&mut system.memory, 4);
                let out = buffer.get(&mut system.memory, 6);
                match system.dlc.iter().find(|dlc| dlc.title_id == title_id) {
                    Some(dlc) if first == 0 && count > 0 => {
                        use zakuro_cpu::Bus;
                        for (offset, word) in [
                            (0, title_id as u32),
                            (4, (title_id >> 32) as u32),
                            (8, 0),
                            (12, 0),
                            (16, dlc.version as u32),
                            (20, 0),
                        ] {
                            system.memory.write32(out + offset, word);
                        }
                        buffer.reply(&mut system.memory, command, &[1]);
                    }
                    _ => buffer.reply(&mut system.memory, command, &[0]),
                }
                true
            }
            // IsDLCTitleInUse is not modeled as a ticket-backed install state.
            0x1009 => {
                buffer.reply_error(&mut system.memory, command, TITLE_NOT_FOUND);
                true
            }
            // GetPatchTitleInfos
            0x100D => {
                reply_patch_title_infos(system, buffer, header);
                true
            }
            _ => false,
        },

        // -- Wifi connection ------------------------------------------------
        "ac:u" | "ac:i" => match command {
            // GetWifiStatus, 0 = not connected, which is the truth.
            0x000D => {
                buffer.reply(&mut system.memory, command, &[0]);
                true
            }
            // GetLastErrorCode / GetStatus
            0x000A | 0x000E => {
                buffer.reply(&mut system.memory, command, &[0]);
                true
            }
            // CloseAsync and friends still have to signal their event.
            0x0005 | 0x0008 => {
                buffer.reply(&mut system.memory, command, &[]);
                true
            }
            // RegisterDisconnectEvent and SetClientVersion
            0x0030 | 0x0040 => {
                buffer.reply(&mut system.memory, command, &[]);
                true
            }
            // IsConnected, no
            0x003E => {
                buffer.reply(&mut system.memory, command, &[0]);
                true
            }
            _ => false,
        },

        // -- Accounts, background downloads and http ------------------------
        // setting a session up works offline, only its requests need the
        // network
        "act:u" | "act:a" | "boss:U" | "boss:P" | "http:C" => match command {
            0x0001 => {
                buffer.reply(&mut system.memory, command, &[]);
                true
            }
            // GetUuid(slot, unique id), the account's UUID, which works
            // offline: Minecraft panics without one
            0x000E if service.starts_with("act") => {
                buffer.reply(&mut system.memory, command, &ACCOUNT_UUID);
                true
            }
            _ => false,
        },

        _ => false,
    }
}

const CONTENT_INFO_SIZE: u32 = 0x18;

fn read_u64(system: &mut System, buffer: &CommandBuffer, index: u32) -> u64 {
    buffer.get(&mut system.memory, index) as u64
        | (buffer.get(&mut system.memory, index + 1) as u64) << 32
}

fn write_content_info(system: &mut System, at: u32, content: &zakuro_fs::CiaContent) {
    use zakuro_cpu::Bus;
    const OWNED: u32 = 0x02;
    const DOWNLOADED: u32 = 0x01;
    let ownership = OWNED | if content.offset.is_some() { DOWNLOADED } else { 0 };
    for (offset, word) in [
        (0, content.index as u32 | (content.flags as u32) << 16),
        (4, content.id),
        (8, content.size as u32),
        (12, (content.size >> 32) as u32),
        (16, ownership),
        (20, 0),
    ] {
        system.memory.write32(at + offset, word);
    }
}

/// the one account's UUID, the same on every run.
const ACCOUNT_UUID: [u32; 4] = [0x5A61_6B75, 0x726F_4000, 0x8000_0000, 0x0000_0001];

fn reply_patch_title_infos(system: &mut System, buffer: &CommandBuffer, header: Header) {
    let title_count = buffer.get(&mut system.memory, 2) as usize;
    let mapped = mapped_buffers(system, buffer, header);
    let Some(&(_, ids_addr)) = mapped.first() else {
        buffer.reply_error(&mut system.memory, header.command_id(), TITLE_NOT_FOUND);
        return;
    };
    let Some(&(_, infos_addr)) = mapped.get(1) else {
        buffer.reply_error(&mut system.memory, header.command_id(), TITLE_NOT_FOUND);
        return;
    };

    let Some(update) = system.title_update.as_ref() else {
        reply_with_mapped(system, buffer, header, TITLE_NOT_FOUND);
        return;
    };
    let update_id = update.update_title_id();
    let size = update.ncch.content_size;
    let version = update.version();

    for i in 0..title_count {
        let mut id_bytes = [0u8; 8];
        system
            .memory
            .read_bytes(ids_addr + (i as u32) * 8, &mut id_bytes);
        let id = u64::from_le_bytes(id_bytes);
        if !zakuro_fs::is_update(id) {
            reply_with_mapped(system, buffer, header, INVALID_TID_IN_LIST);
            return;
        }
        if id != update_id {
            reply_with_mapped(system, buffer, header, TITLE_NOT_FOUND);
            return;
        }
        let mut info = [0u8; TITLE_INFO_SIZE];
        info[0..8].copy_from_slice(&id.to_le_bytes());
        info[8..16].copy_from_slice(&size.to_le_bytes());
        info[16..18].copy_from_slice(&version.to_le_bytes());
        // type 0 = CTR
        system.memory.write_bytes(infos_addr + (i as u32) * TITLE_INFO_SIZE as u32, &info);
    }
    reply_with_mapped(system, buffer, header, 0);
}

fn mapped_buffers(system: &mut System, buffer: &CommandBuffer, header: Header) -> Vec<(u32, u32)> {
    let mut found = Vec::new();
    let mut at = 1 + header.normal_params();
    let end = at + header.translate_params();
    while at < end {
        let descriptor = buffer.get(&mut system.memory, at);
        at += match Descriptor::parse(descriptor) {
            Descriptor::Handles { count, .. } => 1 + count,
            Descriptor::MappedBuffer { .. } => {
                found.push((descriptor, buffer.get(&mut system.memory, at + 1)));
                2
            }
            _ => 2,
        };
    }
    found
}

fn reply_with_mapped(system: &mut System, buffer: &CommandBuffer, header: Header, result: u32) {
    let buffers = mapped_buffers(system, buffer, header);
    let normal = 1u32;
    buffer.set(
        &mut system.memory,
        0,
        Header::new(header.command_id(), normal, 2 * buffers.len() as u32).0,
    );
    buffer.set(&mut system.memory, 1, result);
    for (i, &(descriptor, address)) in buffers.iter().enumerate() {
        buffer.set(&mut system.memory, 1 + normal + 2 * i as u32, descriptor);
        buffer.set(&mut system.memory, 2 + normal + 2 * i as u32, address);
    }
}
