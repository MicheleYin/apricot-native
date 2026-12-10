use std::collections::VecDeque;
use std::error::Error;
use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

use cpal::traits::{DeviceTrait, HostTrait, StreamTrait};
use winit::application::ApplicationHandler;
use winit::dpi::PhysicalSize;
use winit::event::{ElementState, WindowEvent};
use winit::event_loop::{ActiveEventLoop, EventLoop};
use winit::keyboard::{KeyCode, PhysicalKey};
use winit::platform::pump_events::EventLoopExtPumpEvents;
use winit::window::{Window, WindowId};
use zakuro_core::services::hid::PadState;
use zakuro_gpu_standard::backend::vulkan::VulkanPresenter;
use zakuro_gpu_standard::{
    Overlay, PresentError, Presenter, ScreenFilter, ScreenImage, ScreenLayout,
};

const AUDIO_RATE: f64 = 32_768.0;
const FRAME_TIME: Duration = Duration::from_nanos(16_666_667);

struct AudioOutput {
    frames: VecDeque<[i16; 2]>,
    last: [i16; 2],
    fraction: f64,
}

impl AudioOutput {
    fn next(&mut self, output_rate: u32) -> [f32; 2] {
        self.fraction += AUDIO_RATE / f64::from(output_rate);
        while self.fraction >= 1.0 {
            self.last = self.frames.pop_front().unwrap_or([0, 0]);
            self.fraction -= 1.0;
        }
        [
            f32::from(self.last[0]) / 32768.0,
            f32::from(self.last[1]) / 32768.0,
        ]
    }

    fn queue(&mut self, frames: &[[i16; 2]]) {
        self.frames.extend(frames.iter().copied());
        while self.frames.len() > 65_536 {
            self.frames.pop_front();
        }
    }
}

fn audio_stream() -> Result<(cpal::Stream, Arc<Mutex<AudioOutput>>), Box<dyn Error>> {
    let device = cpal::default_host()
        .default_output_device()
        .ok_or("no macOS audio output device is available")?;
    let supported = device.default_output_config()?;
    let config = supported.config();
    let output = Arc::new(Mutex::new(AudioOutput {
        frames: VecDeque::new(),
        last: [0; 2],
        fraction: 0.0,
    }));
    let channels = usize::from(config.channels);
    let rate = config.sample_rate.0;
    let on_error = |error| log::error!("CoreAudio stream failed: {error}");

    let stream = match supported.sample_format() {
        cpal::SampleFormat::F32 => {
            let output = output.clone();
            device.build_output_stream(
                &config,
                move |data: &mut [f32], _| {
                    if let Ok(mut state) = output.lock() {
                        for sample in data.chunks_mut(channels) {
                            let frame = state.next(rate);
                            if !sample.is_empty() {
                                sample[0] = frame[0];
                            }
                            if sample.len() > 1 {
                                sample[1] = frame[1];
                            }
                            sample.iter_mut().skip(2).for_each(|channel| *channel = 0.0);
                        }
                    } else {
                        data.fill(0.0);
                    }
                },
                on_error,
                None,
            )?
        }
        cpal::SampleFormat::I16 => {
            let output = output.clone();
            device.build_output_stream(
                &config,
                move |data: &mut [i16], _| {
                    if let Ok(mut state) = output.lock() {
                        for sample in data.chunks_mut(channels) {
                            let frame = state.next(rate);
                            if !sample.is_empty() {
                                sample[0] = (frame[0] * 32767.0) as i16;
                            }
                            if sample.len() > 1 {
                                sample[1] = (frame[1] * 32767.0) as i16;
                            }
                            sample.iter_mut().skip(2).for_each(|channel| *channel = 0);
                        }
                    } else {
                        data.fill(0);
                    }
                },
                on_error,
                None,
            )?
        }
        cpal::SampleFormat::U16 => {
            let output = output.clone();
            device.build_output_stream(
                &config,
                move |data: &mut [u16], _| {
                    if let Ok(mut state) = output.lock() {
                        for sample in data.chunks_mut(channels) {
                            let frame = state.next(rate);
                            if !sample.is_empty() {
                                sample[0] = ((frame[0] + 1.0) * 32767.5) as u16;
                            }
                            if sample.len() > 1 {
                                sample[1] = ((frame[1] + 1.0) * 32767.5) as u16;
                            }
                            sample
                                .iter_mut()
                                .skip(2)
                                .for_each(|channel| *channel = u16::MAX / 2);
                        }
                    } else {
                        data.fill(u16::MAX / 2);
                    }
                },
                on_error,
                None,
            )?
        }
        format => return Err(format!("unsupported CoreAudio sample format: {format:?}").into()),
    };
    stream.play()?;
    Ok((stream, output))
}

fn key_button(key: KeyCode) -> Option<PadState> {
    Some(match key {
        KeyCode::KeyX => PadState::A,
        KeyCode::KeyZ => PadState::B,
        KeyCode::KeyA => PadState::X,
        KeyCode::KeyS => PadState::Y,
        KeyCode::Enter => PadState::START,
        KeyCode::Backspace => PadState::SELECT,
        KeyCode::KeyQ => PadState::L,
        KeyCode::KeyW => PadState::R,
        KeyCode::Digit1 => PadState::ZL,
        KeyCode::Digit2 => PadState::ZR,
        KeyCode::ArrowRight => PadState::RIGHT,
        KeyCode::ArrowLeft => PadState::LEFT,
        KeyCode::ArrowUp => PadState::UP,
        KeyCode::ArrowDown => PadState::DOWN,
        _ => return None,
    })
}

#[derive(Default)]
struct MacWindow {
    window: Option<Window>,
    presenter: Option<VulkanPresenter>,
    buttons: PadState,
    running: bool,
    error: Option<String>,
}

impl ApplicationHandler for MacWindow {
    fn resumed(&mut self, event_loop: &ActiveEventLoop) {
        if self.window.is_some() || self.error.is_some() {
            return;
        }
        let window = match event_loop.create_window(
            Window::default_attributes()
                .with_title("Apricot Native")
                .with_inner_size(PhysicalSize::new(800, 720))
                .with_min_inner_size(PhysicalSize::new(400, 360)),
        ) {
            Ok(window) => window,
            Err(error) => {
                self.error = Some(format!("could not create the macOS window: {error}"));
                event_loop.exit();
                return;
            }
        };
        let size = window.inner_size();
        let mut presenter =
            match VulkanPresenter::new(&window, (size.width.max(1), size.height.max(1))) {
                Ok(presenter) => presenter,
                Err(error) => {
                    self.error = Some(format!(
                        "could not create the macOS Vulkan presenter: {error}"
                    ));
                    event_loop.exit();
                    return;
                }
            };
        presenter.set_layout(ScreenLayout::Stacked);
        presenter.set_scaling(ScreenFilter::Pixels, false);
        self.presenter = Some(presenter);
        self.window = Some(window);
        self.running = true;
    }

    fn window_event(&mut self, event_loop: &ActiveEventLoop, _: WindowId, event: WindowEvent) {
        match event {
            WindowEvent::CloseRequested => {
                self.running = false;
                event_loop.exit();
            }
            WindowEvent::Resized(size) => {
                if let Some(presenter) = &mut self.presenter {
                    presenter.resize(size.width, size.height);
                }
            }
            WindowEvent::KeyboardInput { event, .. } => {
                if let PhysicalKey::Code(key) = event.physical_key {
                    if key == KeyCode::Escape && event.state == ElementState::Pressed {
                        self.running = false;
                        event_loop.exit();
                    } else if let Some(button) = key_button(key) {
                        match event.state {
                            ElementState::Pressed => self.buttons.insert(button),
                            ElementState::Released => self.buttons.remove(button),
                        };
                    }
                }
            }
            _ => {}
        }
    }
}

fn data_dir() -> PathBuf {
    std::env::var_os("ZAKURO_DATA")
        .map(PathBuf::from)
        .or_else(|| {
            std::env::var_os("HOME")
                .map(|home| PathBuf::from(home).join("Library/Application Support/Apricot Native"))
        })
        .unwrap_or_else(|| PathBuf::from("."))
}

pub fn run(args: Vec<String>) {
    if let Err(error) = run_inner(args) {
        eprintln!("Apricot Native could not start: {error}");
        std::process::exit(1);
    }
}

fn run_inner(args: Vec<String>) -> Result<(), Box<dyn Error>> {
    env_logger::Builder::from_env(env_logger::Env::default().default_filter_or("info")).init();
    let Some(rom) = args.first() else {
        return Err("usage: apricot-native <game.3ds>".into());
    };
    let data = data_dir();
    std::fs::create_dir_all(&data)?;

    let mut event_loop = EventLoop::new()?;
    let mut app = MacWindow::default();
    event_loop.pump_app_events(Some(Duration::ZERO), &mut app);
    if let Some(error) = app.error.take() {
        return Err(error.into());
    }
    if app.presenter.is_none() {
        return Err("the macOS window was not initialized".into());
    }

    let gpu_device = app.presenter.as_ref().and_then(VulkanPresenter::shared_device);
    let mut config = zakuro_core::Config {
        hardware_renderer: true,
        gpu_device,
        data_dir: Some(data),
        find_recompiled: true,
        ..zakuro_core::Config::default()
    };
    config.resolution = 1.0;
    let mut system = zakuro_core::loader::load(rom, config)?;
    let (audio, audio_output) = audio_stream()?;
    let _audio = audio;
    let mut next_frame = Instant::now();

    while app.running {
        event_loop.pump_app_events(Some(Duration::ZERO), &mut app);
        if let Some(error) = app.error.take() {
            return Err(error.into());
        }
        if !app.running {
            break;
        }

        system.services.hid.input.buttons = app.buttons;
        match system.run_frame() {
            zakuro_core::FrameOutcome::Completed => {}
            zakuro_core::FrameOutcome::Exited => break,
            zakuro_core::FrameOutcome::Faulted => {
                return Err("the game stopped after a CPU fault; see the log for details".into());
            }
        }
        if let Ok(mut output) = audio_output.lock() {
            output.queue(&system.take_audio());
        }

        let presenter_device = app.presenter.as_ref().and_then(VulkanPresenter::shared_device);
        let renderer_matches = presenter_device
            .as_ref()
            .zip(system.config.gpu_device.as_ref())
            .is_some_and(|(presenter, renderer)| std::sync::Arc::ptr_eq(presenter, renderer));
        let top_gpu = renderer_matches.then(|| system.direct_screen_image(zakuro_common::Screen::Top)).flatten();
        let bottom_gpu = renderer_matches.then(|| system.direct_screen_image(zakuro_common::Screen::Bottom)).flatten();
        let top = top_gpu.is_none().then(|| system.read_screen_scaled(zakuro_common::Screen::Top));
        let bottom = bottom_gpu.is_none().then(|| system.read_screen_scaled(zakuro_common::Screen::Bottom));
        let presentation = app
            .presenter
            .as_mut()
            .expect("presenter remains alive with its window")
            .present(
                ScreenImage {
                    width: top_gpu.map_or_else(|| top.as_ref().map_or(0, |image| image.1), |image| image.1),
                    height: top_gpu.map_or_else(|| top.as_ref().map_or(0, |image| image.2), |image| image.2),
                    pixels: top.as_ref().map_or(&[], |image| image.0.as_slice()),
                    gpu: top_gpu.map(|image| image.0),
                },
                ScreenImage {
                    width: bottom_gpu.map_or_else(|| bottom.as_ref().map_or(0, |image| image.1), |image| image.1),
                    height: bottom_gpu.map_or_else(|| bottom.as_ref().map_or(0, |image| image.2), |image| image.2),
                    pixels: bottom.as_ref().map_or(&[], |image| image.0.as_slice()),
                    gpu: bottom_gpu.map(|image| image.0),
                },
                ScreenImage {
                    width: 0,
                    height: 0,
                    pixels: &[],
                    gpu: None,
                },
                &Overlay::default(),
            );
        match presentation {
            Ok(()) | Err(PresentError::OutOfDate) => {}
            Err(error) => return Err(format!("Vulkan presentation failed: {error}").into()),
        }

        next_frame += FRAME_TIME;
        if let Some(wait) = next_frame.checked_duration_since(Instant::now()) {
            std::thread::sleep(wait);
        } else {
            next_frame = Instant::now();
        }
    }

    system.stop_gpu();
    Ok(())
}
