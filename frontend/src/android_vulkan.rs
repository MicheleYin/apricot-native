use std::ffi::c_void;
use std::ptr::NonNull;
use std::sync::{Mutex, OnceLock};
use std::time::Instant;

use raw_window_handle::{
    AndroidNdkWindowHandle, DisplayHandle, HasDisplayHandle, HasWindowHandle, RawWindowHandle,
    WindowHandle,
};
use zakuro_gpu_standard::backend::vulkan::VulkanPresenter;
use zakuro_gpu_standard::{
    Overlay, OverlayMesh, OverlayTexture, OverlayVertex, PresentError, Presenter, ScreenFilter,
    ScreenImage, ScreenLayout,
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
struct PresenterState {
    window: Option<usize>,
    size: (u32, u32),
    presenter: Option<SharedPresenter>,
}

static PRESENTER: OnceLock<Mutex<PresenterState>> = OnceLock::new();

fn presenter_state() -> &'static Mutex<PresenterState> {
    PRESENTER.get_or_init(|| Mutex::new(PresenterState::default()))
}

pub fn set_window(window: *mut c_void, width: i32, height: i32) -> Result<(), String> {
    let mut state = presenter_state()
        .lock()
        .map_err(|_| "Android Vulkan presenter lock is poisoned".to_owned())?;
    if window.is_null() {
        state.presenter = None;
        state.window = None;
        state.size = (0, 0);
        return Ok(());
    }

    let size = (
        u32::try_from(width).map_err(|_| format!("invalid Android surface width: {width}"))?,
        u32::try_from(height).map_err(|_| format!("invalid Android surface height: {height}"))?,
    );
    if size.0 == 0 || size.1 == 0 {
        return Err("Android Vulkan surface has an empty size".into());
    }

    if state.window == Some(window as usize) {
        if state.size != size {
            if let Some(presenter) = &mut state.presenter {
                presenter.0.resize(size.0, size.1);
            }
            state.size = size;
        }
        return Ok(());
    }

    let native = AndroidWindow(NonNull::new(window).ok_or("Android window pointer is null")?);
    let mut presenter = VulkanPresenter::new(&native, size).map_err(|error| error.to_string())?;
    presenter.set_layout(ScreenLayout::Stacked);
    presenter.set_scaling(ScreenFilter::Pixels, false);
    state.presenter = Some(SharedPresenter(presenter));
    state.window = Some(window as usize);
    state.size = size;
    Ok(())
}

pub fn present(
    system: &mut zakuro_core::System,
    areas: [Option<[i32; 4]>; 2],
    _cursor: Option<(i32, i32)>,
    smooth: bool,
    overlays: &[std::sync::Arc<zakuro_gpu::Overlay>],
) -> Result<(), String> {
    let (top, top_width, top_height) = system.read_screen_scaled(zakuro_common::Screen::Top);
    let (bottom, bottom_width, bottom_height) = system.read_screen_scaled(zakuro_common::Screen::Bottom);
    let overlay = convert_overlays(overlays);
    let mut state = presenter_state()
        .lock()
        .map_err(|_| "Android Vulkan presenter lock is poisoned".to_owned())?;
    let presenter = state
        .presenter
        .as_mut()
        .ok_or_else(|| "Android Vulkan presenter has no active surface".to_owned())?;
    let (layout, reverse) = presentation_layout(areas);
    presenter.0.set_layout(layout);
    presenter.0.set_scaling(
        if smooth {
            ScreenFilter::Smooth
        } else {
            ScreenFilter::Pixels
        },
        false,
    );
    let started = Instant::now();
    let (first, first_width, first_height, second, second_width, second_height) = if reverse {
        (&bottom, bottom_width, bottom_height, &top, top_width, top_height)
    } else {
        (&top, top_width, top_height, &bottom, bottom_width, bottom_height)
    };
    let result = presenter.0.present(
        ScreenImage {
            width: first_width,
            height: first_height,
            pixels: first.as_slice(),
            gpu: None,
        },
        ScreenImage {
            width: second_width,
            height: second_height,
            pixels: second.as_slice(),
            gpu: None,
        },
        ScreenImage {
            width: 0,
            height: 0,
            pixels: &[],
            gpu: None,
        },
        &overlay,
    );
    if started.elapsed().as_millis() > 100 {
        log::debug!("Android Vulkan presentation took {:.1} ms", started.elapsed().as_secs_f64() * 1000.0);
    }
    match result {
        Ok(()) | Err(PresentError::OutOfDate) => Ok(()),
        Err(error) => Err(format!("Android Vulkan presentation failed: {error}")),
    }
}

fn presentation_layout(areas: [Option<[i32; 4]>; 2]) -> (ScreenLayout, bool) {
    let (Some(first), Some(second)) = (areas[0], areas[1]) else {
        return if areas[0].is_some() {
            (ScreenLayout::TopOnly, false)
        } else {
            (ScreenLayout::BottomOnly, false)
        };
    };
    let horizontal = (second[0] + second[2] / 2) - (first[0] + first[2] / 2);
    let vertical = (second[1] + second[3] / 2) - (first[1] + first[3] / 2);
    if vertical.abs() >= horizontal.abs() {
        (ScreenLayout::Stacked, vertical < 0)
    } else if horizontal.abs() > first[2].abs().min(second[2].abs()) / 2 {
        (ScreenLayout::SideBySide, horizontal < 0)
    } else {
        (ScreenLayout::LargeTop, false)
    }
}

fn convert_overlays(overlays: &[std::sync::Arc<zakuro_gpu::Overlay>]) -> Overlay {
    let mut converted = Overlay::default();
    for source in overlays {
        converted
            .textures
            .extend(source.textures.iter().map(|texture| OverlayTexture {
                id: texture.id,
                offset: texture.offset,
                size: texture.size,
                pixels: texture.pixels.clone(),
                linear: texture.linear,
            }));
        converted.meshes.extend(source.meshes.iter().map(|mesh| OverlayMesh {
            texture: mesh.texture,
            clip: mesh.clip,
            vertices: mesh
                .vertices
                .iter()
                .map(|vertex| OverlayVertex {
                    position: vertex.position,
                    uv: vertex.uv,
                    color: vertex.color,
                })
                .collect(),
            indices: mesh.indices.clone(),
        }));
        converted.free.extend_from_slice(&source.free);
    }
    converted
}
