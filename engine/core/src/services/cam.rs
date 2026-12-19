//! cam:u, the cameras. Each capturing port transfers its latest host frame,
//! falling back to black when no usable frame is available.

use serde::{Deserialize, Serialize};

use crate::kernel::ipc::{CommandBuffer, Descriptor, Header};
use crate::kernel::object::{KObject, ObjectId};
use crate::kernel::sync::ResetType;
use crate::System;
use zakuro_common::result::errors;

/// the smallest and largest piece a port moves a picture in, in bytes.
const MIN_TRANSFER: u32 = 256;
const MAX_TRANSFER: u32 = 2560;
const MAX_IMAGE_BYTES: u32 = 640 * 480 * 2;

#[derive(Clone, Serialize, Deserialize)]
struct Port {
    capturing: bool,
    /// where the next picture goes and its size, until it came.
    receiving: Option<(u32, u32)>,
    transfer_bytes: u32,
    width: u32,
    height: u32,
    trimming: bool,
    frame_bytes: Vec<u8>,
    frame_position: usize,
    /// the receive end, buffer error and vsync events.
    events: Option<[ObjectId; 3]>,
}

impl Default for Port {
    fn default() -> Self {
        Self {
            capturing: false,
            receiving: None,
            transfer_bytes: MIN_TRANSFER,
            width: 640,
            height: 480,
            trimming: false,
            frame_bytes: Vec::new(),
            frame_position: 0,
            events: None,
        }
    }
}

#[derive(Default, Serialize, Deserialize)]
pub struct CamState {
    ports: [Port; 2],
    /// pictures come as RGB565 rather than YUV422.
    rgb: bool,
}

pub fn handle(system: &mut System, buffer: &CommandBuffer, header: Header) -> bool {
    let command = header.command_id();
    let word = |system: &mut System, index: u32| buffer.get(&mut system.memory, index);
    let reply = |system: &mut System, values: &[u32]| buffer.reply(&mut system.memory, command, values);
    // a command's port, one bit each, the first word
    let ports = |system: &mut System| {
        let mask = word(system, 1);
        (0..2).filter(move |port| mask >> *port & 1 != 0).collect::<Vec<usize>>()
    };
    let port = |system: &mut System, index: u32| match word(system, index) {
        1 => Some(0),
        2 => Some(1),
        _ => None,
    };
    match command {
        // StartCapture, StopCapture
        0x0001 | 0x0002 => {
            for port in ports(system) {
                capture_port(system, port, command == 0x0001);
            }
            reply(system, &[]);
        }
        // IsBusy
        0x0003 => {
            let busy = ports(system).into_iter().all(|port| system.services.cam.ports[port].capturing);
            reply(system, &[busy as u32]);
        }
        // GetVsyncInterruptEvent, GetBufferErrorInterruptEvent
        0x0005 | 0x0006 => {
            let Some(port) = port(system, 1) else {
                buffer.reply_error(&mut system.memory, command, errors::INVALID_ENUM_VALUE.0);
                return true;
            };
            let object = events(system, port)[if command == 0x0005 { 2 } else { 1 }];
            reply_handle(system, buffer, command, object);
        }
        // SetReceiving(destination, port, size, transfer unit, process)
        0x0007 => {
            let destination = word(system, 1);
            let Some(port) = port(system, 2) else {
                buffer.reply_error(&mut system.memory, command, errors::INVALID_ENUM_VALUE.0);
                return true;
            };
            let size = word(system, 3);
            if size == 0 || size > MAX_IMAGE_BYTES {
                buffer.reply_error(&mut system.memory, command, errors::OUT_OF_RANGE.0);
                return true;
            }
            system.services.cam.ports[port].receiving = Some((destination, size));
            let object = events(system, port)[0];
            system.kernel.clear_event(object);
            reply_handle(system, buffer, command, object);
        }
        // IsFinishedReceiving
        0x0008 => {
            let Some(port) = port(system, 1) else {
                buffer.reply_error(&mut system.memory, command, errors::INVALID_ENUM_VALUE.0);
                return true;
            };
            let finished = system.services.cam.ports[port].receiving.is_none();
            reply(system, &[finished as u32]);
        }
        // SetTransferLines(port, lines, width, height), SetTransferBytes(port,
        // bytes, width, height)
        0x0009 | 0x000B => {
            let (bytes, width, height) = if command == 0x0009 {
                (word(system, 2).saturating_mul(word(system, 3)).saturating_mul(2), word(system, 3), word(system, 4))
            } else {
                (word(system, 2), word(system, 3), word(system, 4))
            };
            for port in ports(system) {
                system.services.cam.ports[port].transfer_bytes = bytes;
                if width != 0 && height != 0 {
                    system.services.cam.ports[port].width = width;
                    system.services.cam.ports[port].height = height;
                }
            }
            reply(system, &[]);
        }
        // GetMaxLines(width, height)
        0x000A => {
            let (width, height) = (word(system, 1), word(system, 2));
            if let Some(lines) = max_lines(width, height) {
                reply(system, &[lines]);
            } else {
                buffer.reply_error(&mut system.memory, command, errors::OUT_OF_RANGE.0);
            }
        }
        // GetTransferBytes
        0x000C => {
            let Some(port) = port(system, 1) else {
                buffer.reply_error(&mut system.memory, command, errors::INVALID_ENUM_VALUE.0);
                return true;
            };
            let bytes = system.services.cam.ports[port].transfer_bytes;
            reply(system, &[bytes]);
        }
        // GetMaxBytes(width, height)
        0x000D => {
            let (width, height) = (word(system, 1), word(system, 2));
            if let Some(bytes) = max_bytes(width, height) {
                reply(system, &[bytes]);
            } else {
                buffer.reply_error(&mut system.memory, command, errors::OUT_OF_RANGE.0);
            }
        }
        // SetTrimming, IsTrimming
        0x000E => {
            let trimming = word(system, 2) & 0xFF != 0;
            for port in ports(system) {
                system.services.cam.ports[port].trimming = trimming;
            }
            reply(system, &[]);
        }
        0x000F => {
            let Some(port) = port(system, 1) else {
                buffer.reply_error(&mut system.memory, command, errors::INVALID_ENUM_VALUE.0);
                return true;
            };
            let trimming = system.services.cam.ports[port].trimming;
            reply(system, &[trimming as u32]);
        }
        // SetOutputFormat(cameras, format, context)
        0x0025 => {
            system.services.cam.rgb = word(system, 2) & 0xFF == 1;
            reply(system, &[]);
        }
        // Activate
        0x0013 => {
            let selection = word(system, 1);
            if selection > 7 || selection & 3 == 3 {
                buffer.reply_error(&mut system.memory, command, errors::INVALID_ENUM_VALUE.0);
                return true;
            }
            if selection == 0 {
                for port in 0..2 {
                    capture_port(system, port, false);
                }
            }
            reply(system, &[]);
        }
        // GetStereoCameraCalibrationData, what Citra gives: scale 1, both
        // views 64.6875 degrees wide, a chart 250 mm off, the cameras 35 mm
        // apart, 640x480
        0x002B => {
            let float = |value: f32| value.to_bits();
            let mut data = [0u32; 16];
            data[1] = float(1.0);
            data[7] = float(64.6875);
            data[8] = float(64.6875);
            data[9] = float(250.0);
            data[10] = float(35.0);
            data[11] = 640 | 480 << 16;
            reply(system, &data);
        }
        // ClearBuffer, the trimming and picture settings, SwitchContext,
        // Activate, SynchronizeVsyncTiming, DriverInitialize and
        // DriverFinalize, which a black picture takes no notice of
        0x0004 | 0x0010 | 0x0012 | 0x0014..=0x0024 | 0x0026..=0x0029 | 0x0033..=0x003A | 0x003D | 0x003E => {
            if matches!(command, 0x0039 | 0x003A) {
                reset(system);
            }
            reply(system, &[]);
        }
        _ => return false,
    }
    true
}

fn reset(system: &mut System) {
    for port in 0..2 {
        capture_port(system, port, false);
    }
    let old = std::mem::replace(&mut system.services.cam, CamState::default());
    for port in old.ports {
        if let Some(events) = port.events {
            for event in events {
                system.kernel.objects.release(event);
            }
        }
    }
}

fn capture_port(system: &mut System, port: usize, capturing: bool) {
    let state = &mut system.services.cam.ports[port];
    let changed = state.capturing != capturing;
    state.capturing = capturing;
    if !capturing || changed {
        state.frame_bytes.clear();
        state.frame_position = 0;
    }
    if !capturing {
        state.receiving = None;
    }
    if changed {
        if let Some(camera) = &mut system.camera {
            camera.capturing(port, capturing);
        }
    }
}

fn max_lines(width: u32, height: u32) -> Option<u32> {
    let image_bytes = (width as u64).checked_mul(height as u64)?.checked_mul(2)?;
    if width == 0 || height == 0 || image_bytes % MIN_TRANSFER as u64 != 0 {
        return None;
    }
    let mut lines = (MAX_TRANSFER / width).min(height);
    while lines > 0
        && (height % lines != 0 || (lines as u64 * width as u64 * 2) % MIN_TRANSFER as u64 != 0)
    {
        lines -= 1;
    }
    (lines != 0).then_some(lines)
}

fn max_bytes(width: u32, height: u32) -> Option<u32> {
    let image_bytes = (width as u64).checked_mul(height as u64)?.checked_mul(2)?;
    if width == 0 || height == 0 || image_bytes % MIN_TRANSFER as u64 != 0 {
        return None;
    }
    let mut bytes = MAX_TRANSFER;
    while bytes > MIN_TRANSFER && image_bytes % bytes as u64 != 0 {
        bytes -= MIN_TRANSFER;
    }
    (image_bytes % bytes as u64 == 0).then_some(bytes)
}

/// a frame went by: every port capturing sees its vsync and its next picture.
pub fn frame(system: &mut System) {
    for port in 0..2 {
        let state = &system.services.cam.ports[port];
        let (capturing, receiving, events, width, height, position) =
            (state.capturing, state.receiving, state.events, state.width, state.height, state.frame_position);
        let Some(events) = events.filter(|_| capturing) else { continue };
        if let Some((destination, size)) = receiving {
            let rgb = system.services.cam.rgb;
            if system.services.cam.ports[port].frame_bytes.is_empty()
                || position >= system.services.cam.ports[port].frame_bytes.len()
            {
                let source = system.camera.as_mut().and_then(|camera| camera.frame(port)).filter(valid_frame);
                let bytes = source
                    .as_ref()
                    .map(|frame| convert_frame(frame, width, height, rgb))
                    .unwrap_or_else(|| black_frame(rgb, (width.clamp(2, 640) & !1) as usize, height.clamp(1, 480) as usize));
                system.services.cam.ports[port].frame_bytes = bytes;
                system.services.cam.ports[port].frame_position = 0;
            }
            let frame = &system.services.cam.ports[port].frame_bytes;
            let start = system.services.cam.ports[port].frame_position;
            let end = start.saturating_add(size as usize).min(frame.len());
            let mut picture = frame[start..end].to_vec();
            if picture.len() < size as usize {
                picture.extend(black_frame(rgb, 1, (size as usize - picture.len() + 1) / 2));
                picture.truncate(size as usize);
            }
            system.services.cam.ports[port].frame_position = end;
            system.memory.write_bytes(destination, &picture);
            system.services.cam.ports[port].receiving = None;
            system.kernel.signal_event(events[0]);
        }
        system.kernel.signal_event(events[2]);
    }
}

fn valid_frame(frame: &crate::camera::Frame) -> bool {
    let expected = (frame.width as u64)
        .checked_mul(frame.height as u64)
        .and_then(|pixels| pixels.checked_mul(3));
    expected.is_some_and(|expected| frame.width != 0 && frame.height != 0 && expected <= frame.rgb.len() as u64)
}

fn black_frame(rgb: bool, width: usize, height: usize) -> Vec<u8> {
    let size = width.saturating_mul(height).saturating_mul(2);
    let pair: &[u8] = if rgb { &[0, 0] } else { &[0x10, 0x80] };
    pair.iter().copied().cycle().take(size).collect()
}

fn convert_frame(frame: &crate::camera::Frame, width: u32, height: u32, rgb: bool) -> Vec<u8> {
    let width = width.clamp(2, 640) & !1;
    let height = height.clamp(1, 480);
    let pixels = (width as u64 * height as u64) as usize;
    let mut output = Vec::with_capacity(pixels * 2);
    let source_pixel = |x: u32, y: u32| {
        let sx = (x as u64 * frame.width as u64 / width as u64).min(frame.width as u64 - 1) as usize;
        let sy = (y as u64 * frame.height as u64 / height as u64).min(frame.height as u64 - 1) as usize;
        let at = (sy * frame.width as usize + sx) * 3;
        [frame.rgb[at], frame.rgb[at + 1], frame.rgb[at + 2]]
    };
    if rgb {
        for index in 0..pixels {
            let color = source_pixel(index as u32 % width, index as u32 / width);
            let packed = ((color[0] as u16 >> 3) << 11) | ((color[1] as u16 >> 2) << 5) | (color[2] as u16 >> 3);
            output.extend_from_slice(&packed.to_le_bytes());
        }
    } else {
        for y in 0..height {
            for x in (0..width).step_by(2) {
                let first = source_pixel(x, y);
                let second = source_pixel((x + 1).min(width - 1), y);
                let yuv = |[r, g, b]: [u8; 3]| {
                    let r = r as f32;
                    let g = g as f32;
                    let b = b as f32;
                    [
                        (16.0 + 0.257 * r + 0.504 * g + 0.098 * b).round().clamp(16.0, 235.0) as u8,
                        (128.0 - 0.148 * r - 0.291 * g + 0.439 * b).round().clamp(16.0, 240.0) as u8,
                        (128.0 + 0.439 * r - 0.368 * g - 0.071 * b).round().clamp(16.0, 240.0) as u8,
                    ]
                };
                let a = yuv(first);
                let b = yuv(second);
                output.extend_from_slice(&[a[0], ((a[1] as u16 + b[1] as u16) / 2) as u8, b[0], ((a[2] as u16 + b[2] as u16) / 2) as u8]);
            }
        }
    }
    output
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn scales_and_packs_rgb565_frames() {
        let frame = crate::camera::Frame { width: 1, height: 1, rgb: vec![255, 0, 0] };
        assert_eq!(convert_frame(&frame, 2, 1, true), [0x00, 0xF8, 0x00, 0xF8]);
    }

    #[test]
    fn rejects_incomplete_camera_frames() {
        let frame = crate::camera::Frame { width: 2, height: 2, rgb: vec![0; 11] };
        assert!(!valid_frame(&frame));
    }

    #[test]
    fn computes_camera_transfer_limits() {
        assert_eq!(max_lines(640, 480), Some(4));
        assert_eq!(max_bytes(640, 480), Some(2560));
        assert_eq!(max_lines(0, 480), None);
        assert_eq!(max_bytes(321, 240), None);
    }
}

fn reply_handle(system: &mut System, buffer: &CommandBuffer, command: u16, object: ObjectId) {
    let handle = system.kernel.handles.create(&mut system.kernel.objects, object, "cam:u event");
    buffer.set(&mut system.memory, 0, Header::new(command, 1, 2).0);
    buffer.set(&mut system.memory, 1, 0);
    buffer.set(&mut system.memory, 2, Descriptor::handles(1));
    buffer.set(&mut system.memory, 3, handle);
}

/// a port's events, made the first time a title asks for one.
fn events(system: &mut System, port: usize) -> [ObjectId; 3] {
    if let Some(events) = system.services.cam.ports[port].events {
        return events;
    }
    let events = ["cam:u:Receive", "cam:u:BufferError", "cam:u:Vsync"].map(|name| {
        let object = system.kernel.objects.insert(KObject::Event(crate::kernel::sync::Event::new(ResetType::OneShot, name)));
        // the service keeps them, a title closing its handles must not take
        // them away
        system.kernel.objects.add_ref(object);
        object
    });
    system.services.cam.ports[port].events = Some(events);
    events
}
