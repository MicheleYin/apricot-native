//! mic:u, the microphone service and its guest shared-memory sample buffer.

use serde::{Deserialize, Serialize};

use crate::kernel::ipc::{CommandBuffer, Descriptor, Header};
use crate::kernel::object::{KObject, ObjectId, SharedMemory};
use crate::kernel::sync::{Event, ResetType};
use crate::kernel::thread::CPU_CLOCK_HZ;
use crate::System;
use zakuro_common::result::errors;

const PCM8: u8 = 0;
const PCM16: u8 = 1;
const PCM8_SIGNED: u8 = 2;
const PCM16_SIGNED: u8 = 3;

fn sample_ticks(rate: u8) -> u64 {
    8192 * (rate.min(3) as u64 + 1)
}

fn sample_rate(rate: u8) -> f64 {
    CPU_CLOCK_HZ as f64 / sample_ticks(rate) as f64
}

fn sample_bytes(encoding: u8) -> u32 {
    if encoding & 1 == 0 { 1 } else { 2 }
}

#[derive(Default, Serialize, Deserialize)]
pub struct MicState {
    block: Option<ObjectId>,
    block_size: u32,
    sampling: Option<Sampling>,
    gain: u8,
    power: bool,
    clamp: bool,
    event: Option<ObjectId>,
}

#[derive(Clone, Copy, Serialize, Deserialize)]
struct Sampling {
    encoding: u8,
    rate: u8,
    offset: u32,
    size: u32,
    looping: bool,
    position: u32,
    next: u64,
}

pub fn handle(system: &mut System, buffer: &CommandBuffer, header: Header) -> bool {
    let command = header.command_id();
    let word = |system: &mut System, index: u32| buffer.get(&mut system.memory, index);
    match command {
        0x0001 => {
            let size = word(system, 1);
            let handle = word(system, 3);
            let Some(object) = system.kernel.resolve(handle) else {
                buffer.reply_error(&mut system.memory, command, errors::INVALID_HANDLE.0);
                return true;
            };
            if !matches!(system.kernel.objects.get(object), Some(KObject::SharedMemory(_))) {
                buffer.reply_error(&mut system.memory, command, errors::INVALID_HANDLE.0);
                return true;
            }
            stop(system);
            unmap(system);
            system.kernel.objects.add_ref(object);
            system.services.mic.block = Some(object);
            system.services.mic.block_size = size;
            buffer.reply(&mut system.memory, command, &[]);
        }
        0x0002 => {
            stop(system);
            unmap(system);
            buffer.reply(&mut system.memory, command, &[]);
        }
        0x0003 => {
            let (encoding, rate, offset, size, looping) = (
                word(system, 1) as u8 & 3,
                word(system, 2) as u8 & 3,
                word(system, 3),
                word(system, 4),
                word(system, 5) & 0xFF != 0,
            );
            let Some((_, block_size)) = block(system) else {
                buffer.reply_error(&mut system.memory, command, errors::OUT_OF_RANGE.0);
                return true;
            };
            let end = offset as u64 + size as u64;
            if end > block_size.saturating_sub(4) as u64 || size < sample_bytes(encoding) {
                buffer.reply_error(&mut system.memory, command, errors::OUT_OF_RANGE.0);
                return true;
            }
            let next = system.cpu.cycles.saturating_add(sample_ticks(rate));
            system.services.mic.sampling = Some(Sampling {
                encoding,
                rate,
                offset,
                size,
                looping,
                position: 0,
                next,
            });
            let event = event(system);
            system.kernel.clear_event(event);
            write_position(system);
            sampling(system);
            buffer.reply(&mut system.memory, command, &[]);
        }
        0x0004 => {
            let rate = word(system, 1) as u8 & 3;
            let now = system.cpu.cycles;
            if let Some(state) = &mut system.services.mic.sampling {
                state.rate = rate;
                state.next = now.saturating_add(sample_ticks(rate));
            }
            buffer.reply(&mut system.memory, command, &[]);
        }
        0x0005 => {
            stop(system);
            buffer.reply(&mut system.memory, command, &[]);
        }
        0x0006 => {
            let on = system.services.mic.sampling.is_some();
            buffer.reply(&mut system.memory, command, &[on as u32]);
        }
        0x0007 => {
            let object = event(system);
            let handle = system.kernel.handles.create(&mut system.kernel.objects, object, "mic:u buffer full");
            buffer.set(&mut system.memory, 0, Header::new(command, 1, 2).0);
            buffer.set(&mut system.memory, 1, 0);
            buffer.set(&mut system.memory, 2, Descriptor::handles(1));
            buffer.set(&mut system.memory, 3, handle);
        }
        0x0008 => {
            system.services.mic.gain = word(system, 1) as u8;
            buffer.reply(&mut system.memory, command, &[]);
        }
        0x0009 => {
            let gain = system.services.mic.gain;
            buffer.reply(&mut system.memory, command, &[gain as u32]);
        }
        0x000A => {
            system.services.mic.power = word(system, 1) & 0xFF != 0;
            sampling(system);
            buffer.reply(&mut system.memory, command, &[]);
        }
        0x000B => {
            let power = system.services.mic.power;
            buffer.reply(&mut system.memory, command, &[power as u32]);
        }
        0x000C => {
            let translate_count = header.translate_params();
            let first = 1 + header.normal_params();
            let descriptors: Vec<u32> = (0..translate_count)
                .map(|index| buffer.get(&mut system.memory, first + index))
                .collect();
            buffer.set(&mut system.memory, 0, Header::new(command, 1, translate_count).0);
            buffer.set(&mut system.memory, 1, 0);
            for (index, descriptor) in descriptors.into_iter().enumerate() {
                buffer.set(&mut system.memory, 2 + index as u32, descriptor);
            }
        }
        0x000D => {
            system.services.mic.clamp = word(system, 1) & 0xFF != 0;
            buffer.reply(&mut system.memory, command, &[]);
        }
        0x000E => {
            let clamp = system.services.mic.clamp;
            buffer.reply(&mut system.memory, command, &[clamp as u32]);
        }
        // SetAllowShellClosed and SetClientVersion do not affect host capture.
        0x000F | 0x0010 => buffer.reply(&mut system.memory, command, &[]),
        _ => return false,
    }
    true
}

fn event(system: &mut System) -> ObjectId {
    if let Some(event) = system.services.mic.event {
        return event;
    }
    let object = system.kernel.objects.insert(KObject::Event(Event::new(ResetType::OneShot, "MIC:BufferFull")));
    system.kernel.objects.add_ref(object);
    system.services.mic.event = Some(object);
    object
}

fn block(system: &System) -> Option<(u32, u32)> {
    let object = system.services.mic.block?;
    let KObject::SharedMemory(SharedMemory { size, paddr, .. }) = system.kernel.objects.get(object)? else {
        return None;
    };
    Some((*paddr, (*size).min(system.services.mic.block_size)))
}

fn stop(system: &mut System) {
    if system.services.mic.sampling.take().is_some() {
        sampling(system);
    }
}

fn unmap(system: &mut System) {
    if let Some(object) = system.services.mic.block.take() {
        system.kernel.objects.release(object);
    }
    system.services.mic.block_size = 0;
}

fn sampling(system: &mut System) {
    if let Some(source) = &mut system.microphone {
        source.sampling(system.services.mic.sampling.is_some() && system.services.mic.power);
    }
}

fn write(system: &mut System, offset: u32, bytes: &[u8]) {
    let Some((paddr, size)) = block(system) else { return };
    if offset as u64 + bytes.len() as u64 <= size as u64 {
        system.memory.write_physical(paddr + offset, bytes);
    }
}

fn write_position(system: &mut System) {
    let Some(state) = system.services.mic.sampling else { return };
    let Some((_, size)) = block(system) else { return };
    if size >= 4 {
        write(system, size - 4, &state.position.to_le_bytes());
    }
}

fn encode(samples: &[f32], encoding: u8) -> Vec<u8> {
    let mut bytes = Vec::with_capacity(samples.len() * sample_bytes(encoding) as usize);
    for &sample in samples {
        let sample = sample.clamp(-1.0, 1.0);
        match encoding {
            PCM8 => bytes.push((sample * 127.0 + 128.0).round() as u8),
            PCM8_SIGNED => bytes.push((sample * 127.0).round() as i8 as u8),
            PCM16 => {
                let unsigned = ((sample + 1.0) * 32767.5).round().clamp(0.0, 65535.0) as u16;
                bytes.extend_from_slice(&unsigned.to_le_bytes());
            }
            _ => {
                let signed = if sample < 0.0 { sample * 32768.0 } else { sample * 32767.0 };
                bytes.extend_from_slice(&(signed.round() as i16).to_le_bytes());
            }
        }
    }
    bytes
}

/// writes due samples into the mapped buffer; called at each emulated audio boundary.
pub fn tick(system: &mut System) {
    let Some(mut state) = system.services.mic.sampling else { return };
    let now = system.cpu.cycles;
    if state.next > now {
        return;
    }
    let ticks = sample_ticks(state.rate);
    let width = sample_bytes(state.encoding);
    let capacity = state.size / width;
    if capacity == 0 {
        stop(system);
        return;
    }
    let due = (now - state.next) / ticks + 1;
    state.next = state.next.saturating_add(due.saturating_mul(ticks));
    let count = due.min(capacity as u64) as usize;
    let mut samples = vec![0.0; count];
    if system.services.mic.power {
        if let Some(source) = &mut system.microphone {
            source.read(sample_rate(state.rate), &mut samples);
        }
    }
    let bytes = encode(&samples, state.encoding);
    let mut written = 0usize;
    let mut full = false;
    let mut finished = false;
    while written < bytes.len() {
        let end = capacity * width;
        let available = (end - state.position) as usize;
        let amount = available.min(bytes.len() - written);
        write(system, state.offset + state.position, &bytes[written..written + amount]);
        written += amount;
        state.position += amount as u32;
        if state.position >= end {
            full = true;
            if state.looping {
                state.position = 0;
            } else {
                finished = true;
                break;
            }
        }
    }
    system.services.mic.sampling = Some(state);
    write_position(system);
    if full {
        let object = event(system);
        system.kernel.signal_event(object);
    }
    if finished {
        stop(system);
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::kernel::object::SharedMemory;
    use crate::microphone::Microphone;
    use crate::services::tests::system_with_thread;
    use std::sync::{Arc, Mutex};

    #[test]
    fn encodes_all_pcm_formats() {
        assert_eq!(encode(&[-1.0, 0.0, 1.0], PCM8), [1, 128, 255]);
        assert_eq!(encode(&[-1.0, 0.0, 1.0], PCM8_SIGNED), [129, 0, 127]);
        assert_eq!(encode(&[-1.0, 0.0, 1.0], PCM16), [0, 0, 0, 128, 255, 255]);
        assert_eq!(encode(&[-1.0, 0.0, 1.0], PCM16_SIGNED), [0, 128, 0, 0, 255, 127]);
    }

    struct Sequence {
        next: f32,
        sampling: Arc<Mutex<bool>>,
    }

    impl Microphone for Sequence {
        fn sampling(&mut self, on: bool) {
            *self.sampling.lock().unwrap() = on;
        }

        fn read(&mut self, _rate: f64, out: &mut [f32]) {
            for sample in out {
                self.next += 0.1;
                *sample = self.next;
            }
        }
    }

    fn system_with_mic(size: u32) -> (System, u32, Arc<Mutex<bool>>) {
        let (mut system, _) = system_with_thread();
        let block = system.memory.phys.allocate(crate::memory::MemoryRegion::Base, size.next_multiple_of(0x1000)).unwrap();
        let paddr = block.addr;
        let object = system.kernel.objects.insert(KObject::SharedMemory(SharedMemory {
            name: "mic test".into(),
            address: 0,
            size,
            paddr,
            mapped_at: None,
        }));
        system.kernel.objects.add_ref(object);
        system.services.mic.block = Some(object);
        system.services.mic.block_size = size;
        system.services.mic.power = true;
        let sampling = Arc::new(Mutex::new(false));
        system.microphone = Some(Box::new(Sequence { next: 0.0, sampling: sampling.clone() }));
        (system, paddr, sampling)
    }

    #[test]
    fn fills_and_signals_a_looping_guest_buffer() {
        let (mut system, paddr, mic_on) = system_with_mic(0x1000);
        system.services.mic.sampling = Some(Sampling {
            encoding: PCM16_SIGNED,
            rate: 0,
            offset: 0,
            size: 4,
            looping: true,
            position: 0,
            next: sample_ticks(0),
        });
        sampling(&mut system);
        let event = event(&mut system);
        system.cpu.cycles = sample_ticks(0) * 2;
        tick(&mut system);

        let mut bytes = [0; 4];
        system.memory.read_physical(paddr, &mut bytes);
        assert_eq!(&bytes, encode(&[0.1, 0.2], PCM16_SIGNED).as_slice());
        assert!(matches!(system.kernel.objects.get(event), Some(KObject::Event(event)) if event.signaled));
        assert!(*mic_on.lock().unwrap());
    }

    #[test]
    fn non_looping_capture_stops_at_the_buffer_end() {
        let (mut system, paddr, mic_on) = system_with_mic(0x1000);
        system.services.mic.sampling = Some(Sampling {
            encoding: PCM8,
            rate: 0,
            offset: 0,
            size: 2,
            looping: false,
            position: 0,
            next: sample_ticks(0),
        });
        sampling(&mut system);
        system.cpu.cycles = sample_ticks(0) * 3;
        tick(&mut system);

        let mut bytes = [0; 2];
        system.memory.read_physical(paddr, &mut bytes);
        assert_eq!(&bytes, encode(&[0.1, 0.2], PCM8).as_slice());
        assert!(system.services.mic.sampling.is_none());
        assert!(!*mic_on.lock().unwrap());
    }

    #[test]
    fn shared_position_is_relative_to_the_sample_buffer() {
        let (mut system, paddr, _) = system_with_mic(0x1000);
        system.services.mic.sampling = Some(Sampling {
            encoding: PCM8,
            rate: 0,
            offset: 64,
            size: 128,
            looping: true,
            position: 7,
            next: 0,
        });
        write_position(&mut system);

        let mut bytes = [0; 4];
        system.memory.read_physical(paddr + 0x1000 - 4, &mut bytes);
        assert_eq!(u32::from_le_bytes(bytes), 7);
    }
}
