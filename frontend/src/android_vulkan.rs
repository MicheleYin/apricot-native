use std::ffi::c_void;
use std::ptr::NonNull;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Mutex, OnceLock};
use std::time::Instant;

use raw_window_handle::{
    AndroidNdkWindowHandle, DisplayHandle, HasDisplayHandle, HasWindowHandle, RawWindowHandle,
    WindowHandle,
};
use zakuro_gpu_standard::backend::vulkan::VulkanPresenter;
use zakuro_gpu_standard::{
    GpuScreen, Overlay, OverlayMesh, OverlayTexture, OverlayVertex, PresentError, Presenter,
    ScreenFilter, ScreenImage, ScreenLayout, Viewport,
};

struct SharedPresenter(VulkanPresenter);

// SAFETY: presenter access, including resize and drop, is serialized by the
// mutex below. Vulkan handles and the mapped staging pointer remain valid
// when moved between the Android event and game threads.
unsafe impl Send for SharedPresenter {}

struct AndroidWindow(NonNull<c_void>);

impl HasDisplayHandle for AndroidWindow {
    fn display_handle(&self) -> Result<DisplayHandle<'_>, raw_window_handle::HandleError> {
        Ok(DisplayHandle::android())
    }
}

impl HasWindowHandle for AndroidWindow {
    fn window_handle(&self) -> Result<WindowHandle<'_>, raw_window_handle::HandleError> {
        let handle = RawWindowHandle::AndroidNdk(AndroidNdkWindowHandle::new(self.0));
        // SAFETY: the NativeActivity retains its ANativeWindow until this presenter is dropped.
        Ok(unsafe { WindowHandle::borrow_raw(handle) })
    }
}

#[derive(Default)]
struct Surface {
    window: Option<usize>,
    size: (u32, u32),
    presenter: Option<SharedPresenter>,
}

#[derive(Default)]
struct PresenterState {
    primary: Surface,
    companion: Surface,
}

static PRESENTER: OnceLock<Mutex<PresenterState>> = OnceLock::new();
static PRESENTATION_COUNT: AtomicU64 = AtomicU64::new(0);

fn presenter_state() -> &'static Mutex<PresenterState> {
    PRESENTER.get_or_init(|| Mutex::new(PresenterState::default()))
}

pub fn set_window(window: *mut c_void, width: i32, height: i32) -> Result<(), String> {
    let mut state = presenter_state()
        .lock()
        .map_err(|_| "Android Vulkan presenter lock is poisoned".to_owned())?;
    set_surface(&mut state.primary, window, width, height, None)?;
    share_companion_device(&mut state)
}

pub fn set_companion_window(
    window: *mut c_void,
    width: i32,
    height: i32,
) -> Result<(), String> {
    let mut state = presenter_state()
        .lock()
        .map_err(|_| "Android Vulkan presenter lock is poisoned".to_owned())?;
    let shared = state
        .primary
        .presenter
        .as_ref()
        .and_then(|presenter| presenter.0.shared_device());
    set_surface(&mut state.companion, window, width, height, shared)
}

fn share_companion_device(state: &mut PresenterState) -> Result<(), String> {
    let Some(shared) = state
        .primary
        .presenter
        .as_ref()
        .and_then(|presenter| presenter.0.shared_device())
    else {
        return Ok(());
    };
    let already = state
        .companion
        .presenter
        .as_ref()
        .and_then(|presenter| presenter.0.shared_device())
        .is_some_and(|device| std::sync::Arc::ptr_eq(&device, &shared));
    if already {
        return Ok(());
    }
    let Some(window) = state.companion.window else {
        return Ok(());
    };
    let (width, height) = state.companion.size;
    state.companion.presenter = None;
    state.companion.window = None;
    set_surface(
        &mut state.companion,
        window as *mut c_void,
        width as i32,
        height as i32,
        Some(shared),
    )
}

fn set_surface(
    surface: &mut Surface,
    window: *mut c_void,
    width: i32,
    height: i32,
    shared: Option<std::sync::Arc<zakuro_gpu_standard::SharedDevice>>,
) -> Result<(), String> {
    if window.is_null() {
        surface.presenter = None;
        surface.window = None;
        surface.size = (0, 0);
        return Ok(());
    }

    let size = (
        u32::try_from(width).map_err(|_| format!("invalid Android surface width: {width}"))?,
        u32::try_from(height).map_err(|_| format!("invalid Android surface height: {height}"))?,
    );
    if size.0 == 0 || size.1 == 0 {
        return Err("Android Vulkan surface has an empty size".into());
    }

    if surface.window == Some(window as usize) {
        if surface.size != size {
            if let Some(presenter) = &mut surface.presenter {
                presenter.0.resize(size.0, size.1);
            }
            surface.size = size;
        }
        return Ok(());
    }

    let native = AndroidWindow(NonNull::new(window).ok_or("Android window pointer is null")?);
    let mut presenter = match shared {
        Some(device) => match VulkanPresenter::with_shared(&native, size, device) {
            Ok(presenter) => presenter,
            Err(error) => {
                log::warn!(
                    "companion Vulkan surface could not share the renderer device ({error}); using a separate device"
                );
                VulkanPresenter::new(&native, size).map_err(|error| error.to_string())?
            }
        },
        None => VulkanPresenter::new(&native, size).map_err(|error| error.to_string())?,
    };
    presenter.set_layout(ScreenLayout::Stacked);
    presenter.set_scaling(ScreenFilter::Pixels, false);
    surface.presenter = Some(SharedPresenter(presenter));
    surface.window = Some(window as usize);
    surface.size = size;
    Ok(())
}

fn screen_viewports(
    areas: [Option<[i32; 4]>; 2],
    dual_screen: bool,
    primary_bottom: bool,
) -> [Option<Viewport>; 2] {
    let convert = |area: Option<[i32; 4]>| {
        area.and_then(|[x, y, width, height]| {
            (width > 0 && height > 0).then_some(Viewport {
                x: x as f32,
                y: y as f32,
                width: width as f32,
                height: height as f32,
            })
        })
    };
    if dual_screen {
        let index = usize::from(primary_bottom);
        let mut viewports = [None, None];
        viewports[index] = convert(areas[index]);
        viewports
    } else {
        areas.map(convert)
    }
}

pub fn layout_size() -> Option<(u32, u32)> {
    presenter_state()
        .lock()
        .ok()
        .and_then(|state| {
            let size = state
                .primary
                .presenter
                .as_ref()
                .map_or(state.primary.size, |presenter| presenter.0.display_size());
            (size != (0, 0)).then_some(size)
        })
}

pub fn shared_device() -> Result<Option<std::sync::Arc<zakuro_gpu_standard::SharedDevice>>, String> {
    let state = presenter_state()
        .lock()
        .map_err(|_| "Android Vulkan presenter lock is poisoned".to_owned())?;
    Ok(state.primary.presenter.as_ref().and_then(|presenter| presenter.0.shared_device()))
}

pub fn present(
    system: &mut zakuro_core::System,
    areas: [Option<[i32; 4]>; 2],
    _cursor: Option<(i32, i32)>,
    smooth: bool,
    dual_screen: bool,
    companion_shows_top: bool,
    companion_stretched: bool,
    top_crop: f32,
    overlays: &[std::sync::Arc<zakuro_gpu::Overlay>],
) -> Result<(), String> {
    let started = Instant::now();
    let mut state = presenter_state()
        .lock()
        .map_err(|_| "Android Vulkan presenter lock is poisoned".to_owned())?;
    let dual_screen = dual_screen && state.companion.presenter.is_some();
    let primary_size = state
        .primary
        .presenter
        .as_ref()
        .map_or(state.primary.size, |presenter| presenter.0.display_size());
    let companion_size = state
        .companion
        .presenter
        .as_ref()
        .map_or(state.companion.size, |presenter| presenter.0.display_size());
    let presenter_device = state
        .primary
        .presenter
        .as_ref()
        .and_then(|presenter| presenter.0.shared_device());
    let renderer_matches = presenter_device
        .as_ref()
        .zip(system.config.gpu_device.as_ref())
        .is_some_and(|(presenter, renderer)| std::sync::Arc::ptr_eq(presenter, renderer));
    let companion_device = state
        .companion
        .presenter
        .as_ref()
        .and_then(|presenter| presenter.0.shared_device());
    let companion_matches = dual_screen
        && companion_device
            .as_ref()
            .zip(system.config.gpu_device.as_ref())
            .is_some_and(|(presenter, renderer)| std::sync::Arc::ptr_eq(presenter, renderer));
    // Ask each screen once. A second lookup reports the frame already shown.
    let top_gpu = renderer_matches
        .then(|| system.direct_screen_image(zakuro_common::Screen::Top))
        .flatten();
    let bottom_gpu = renderer_matches
        .then(|| system.direct_screen_image(zakuro_common::Screen::Bottom))
        .flatten();
    let companion_gpu = companion_matches && renderer_matches;
    let readback_top = top_gpu.is_none() || (dual_screen && !companion_gpu);
    let readback_bottom = bottom_gpu.is_none() || (dual_screen && !companion_gpu);
    let readback_started = Instant::now();
    let top = readback_top.then(|| system.read_screen_scaled(zakuro_common::Screen::Top));
    let bottom = readback_bottom.then(|| system.read_screen_scaled(zakuro_common::Screen::Bottom));
    let readback_time = readback_started.elapsed();
    let top_gpu_available = top_gpu.is_some();
    let bottom_gpu_available = bottom_gpu.is_some();
    let top_image = make_screen_image(top_gpu, top.as_ref());
    let bottom_image = make_screen_image(bottom_gpu, bottom.as_ref());
    let primary = state
        .primary
        .presenter
        .as_mut()
        .ok_or_else(|| "Android Vulkan presenter has no active surface".to_owned())?;
    let filter = if smooth { ScreenFilter::Smooth } else { ScreenFilter::Pixels };
    let primary_bottom = dual_screen && companion_shows_top;
    primary.0.set_scaling(filter, false);
    primary.0.set_top_crop(top_crop);
    // The precomputed areas carry aspect, integer-scale, and stretch settings.
    primary
        .0
        .set_viewports(Some(screen_viewports(areas, dual_screen, primary_bottom)));
    let overlay = convert_overlays(
        overlays,
        primary_bottom,
        dual_screen,
        false,
        primary_size,
    );
    let result = primary.0.present(
        copy_screen_image(&top_image),
        copy_screen_image(&bottom_image),
        ScreenImage { width: 0, height: 0, pixels: &[], gpu: None },
        &overlay,
    );
    if dual_screen {
        let companion = state.companion.presenter.as_mut().expect("checked above");
        let companion_bottom = !companion_shows_top;
        companion.0.set_layout(if companion_bottom { ScreenLayout::BottomOnly } else { ScreenLayout::TopOnly });
        companion.0.set_scaling(filter, false);
        companion.0.set_top_crop(0.0);
        let mut companion_viewports = [None, None];
        if companion_stretched {
            companion_viewports[usize::from(companion_bottom)] = Some(Viewport {
                x: 0.0,
                y: 0.0,
                width: companion_size.0 as f32,
                height: companion_size.1 as f32,
            });
        }
        companion.0.set_viewports(companion_stretched.then_some(companion_viewports));
        let overlay = convert_overlays(
            overlays,
            companion_bottom,
            true,
            true,
            companion_size,
        );
        let companion_top = if companion_gpu { top_gpu } else { None };
        let companion_bottom_image = if companion_gpu { bottom_gpu } else { None };
        companion.0.present(
            make_screen_image(companion_top, top.as_ref()),
            make_screen_image(companion_bottom_image, bottom.as_ref()),
            ScreenImage { width: 0, height: 0, pixels: &[], gpu: None },
            &overlay,
        ).map_err(|error| format!("Android Vulkan companion presentation failed: {error}"))?;
    }
    let total_time = started.elapsed();
    let frame = PRESENTATION_COUNT.fetch_add(1, Ordering::Relaxed) + 1;
    if frame.is_multiple_of(120) {
        log::info!(
            "Android Vulkan A/B frame {frame}: renderer_matches={renderer_matches}, companion_shared={companion_matches}, direct_images={}/{}, dual_screen={dual_screen}, readback={:.2} ms, present_total={:.2} ms",
            top_gpu_available,
            bottom_gpu_available,
            readback_time.as_secs_f64() * 1000.0,
            total_time.as_secs_f64() * 1000.0,
        );
    }
    match result {
        Ok(()) | Err(PresentError::OutOfDate) => Ok(()),
        Err(error) => Err(format!("Android Vulkan presentation failed: {error}")),
    }
}

fn make_screen_image<'a>(
    gpu: Option<(GpuScreen, u32, u32)>,
    pixels: Option<&'a zakuro_core::Screen>,
) -> ScreenImage<'a> {
    let (width, height) = gpu
        .map(|(_, width, height)| (width, height))
        .or_else(|| pixels.map(|(_, width, height)| (*width, *height)))
        .unwrap_or((0, 0));
    ScreenImage {
        width,
        height,
        pixels: pixels.map_or(&[], |(pixels, _, _)| pixels.as_slice()),
        gpu: gpu.map(|(image, _, _)| image),
    }
}

fn copy_screen_image<'a>(image: &ScreenImage<'a>) -> ScreenImage<'a> {
    ScreenImage {
        width: image.width,
        height: image.height,
        pixels: image.pixels,
        gpu: image.gpu,
    }
}

fn convert_overlays(
    overlays: &[std::sync::Arc<zakuro_gpu::Overlay>],
    show_bottom: bool,
    dual_screen: bool,
    companion: bool,
    (width, height): (u32, u32),
) -> Overlay {
    let mut converted = Overlay::default();
    for source in overlays {
        if dual_screen
            && ((companion && source.whole) || (!source.whole && source.bottom != show_bottom))
        {
            continue;
        }
        converted
            .textures
            .extend(source.textures.iter().map(|texture| OverlayTexture {
                id: texture.id,
                offset: texture.offset,
                size: texture.size,
                pixels: texture.pixels.clone(),
                linear: texture.linear,
            }));
        let scale = (width as f32 / 640.0).min(height as f32 / 480.0);
        let offset = [
            (width as f32 - 640.0 * scale) / 2.0,
            (height as f32 - 480.0 * scale) / 2.0,
        ];
        converted.meshes.extend(source.meshes.iter().map(|mesh| {
            let [left, top, right, bottom] = mesh.clip;
            let point = |x: u32, y: u32| [
                (x as f32 * scale + offset[0]).round() as u32,
                (y as f32 * scale + offset[1]).round() as u32,
            ];
            let clip_left_top = point(left, top);
            let clip_right_bottom = point(right, bottom);
            OverlayMesh {
                texture: mesh.texture,
                clip: [
                    clip_left_top[0].min(width),
                    clip_left_top[1].min(height),
                    clip_right_bottom[0].min(width),
                    clip_right_bottom[1].min(height),
                ],
                vertices: mesh
                    .vertices
                    .iter()
                    .map(|vertex| OverlayVertex {
                        position: [
                            vertex.position[0] * scale + offset[0],
                            vertex.position[1] * scale + offset[1],
                        ],
                        uv: vertex.uv,
                        color: vertex.color,
                    })
                    .collect(),
                indices: mesh.indices.clone(),
            }
        }));
        converted.free.extend_from_slice(&source.free);
    }
    converted
}
