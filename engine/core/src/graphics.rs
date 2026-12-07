use std::path::Path;
use std::sync::Arc;
use std::time::Duration;

use zakuro_gpu as gles;
use zakuro_gpu_standard as vulkan;

#[cfg(target_os = "android")]
use raw_window_handle::{
    AndroidNdkWindowHandle, DisplayHandle, HasDisplayHandle, HasWindowHandle, RawWindowHandle, WindowHandle,
};

#[cfg(target_os = "android")]
struct AndroidWindow(std::ptr::NonNull<std::ffi::c_void>);

#[cfg(target_os = "android")]
impl HasDisplayHandle for AndroidWindow {
    fn display_handle(&self) -> Result<DisplayHandle<'_>, raw_window_handle::HandleError> {
        Ok(DisplayHandle::android())
    }
}

#[cfg(target_os = "android")]
impl HasWindowHandle for AndroidWindow {
    fn window_handle(&self) -> Result<WindowHandle<'_>, raw_window_handle::HandleError> {
        let handle = RawWindowHandle::AndroidNdk(AndroidNdkWindowHandle::new(self.0));
        // SAFETY: the Android activity owns the ANativeWindow until its
        // matching surface-removal callback has dropped this presenter.
        Ok(unsafe { WindowHandle::borrow_raw(handle) })
    }
}

#[cfg(target_os = "android")]
#[derive(Default)]
struct AndroidPresenters {
    active: bool,
    primary_window: Option<(usize, (u32, u32))>,
    second_window: Option<(usize, (u32, u32))>,
    primary: Option<vulkan::backend::vulkan::VulkanPresenter>,
    second: Option<vulkan::backend::vulkan::VulkanPresenter>,
    second_shows_top: bool,
    second_stretched: bool,
}

#[cfg(target_os = "android")]
static ANDROID_PRESENTERS: std::sync::OnceLock<std::sync::Mutex<AndroidPresenters>> = std::sync::OnceLock::new();

#[cfg(target_os = "android")]
fn android_presenters() -> &'static std::sync::Mutex<AndroidPresenters> {
    ANDROID_PRESENTERS.get_or_init(|| std::sync::Mutex::new(AndroidPresenters::default()))
}

#[cfg(target_os = "android")]
pub fn android_vulkan_shared_device() -> Result<Option<Arc<vulkan::SharedDevice>>, String> {
    let presenters = android_presenters()
        .lock()
        .map_err(|_| "Android Vulkan presenter lock is poisoned".to_owned())?;
    Ok(presenters.primary.as_ref().and_then(|primary| primary.shared_device()))
}

#[cfg(target_os = "android")]
pub fn android_vulkan_companion_screen_index() -> Result<Option<usize>, String> {
    let presenters = android_presenters()
        .lock()
        .map_err(|_| "Android Vulkan presenter lock is poisoned".to_owned())?;
    Ok(presenters.second.as_ref().map(|_| if presenters.second_shows_top { 0 } else { 1 }))
}

#[cfg(target_os = "android")]
fn update_android_presenter(
    presenter: &mut Option<vulkan::backend::vulkan::VulkanPresenter>,
    window: Option<(usize, (u32, u32))>,
    changed: bool,
) -> Result<(), String> {
    let Some((pointer, size)) = window else {
        if let Some(presenter) = presenter {
            presenter
                .detach_surface()
                .map_err(|error| error.to_string())?;
        }
        return Ok(());
    };
    let native = AndroidWindow(
        std::ptr::NonNull::new(pointer as *mut std::ffi::c_void)
            .ok_or_else(|| "Android Vulkan surface has no native window".to_owned())?,
    );
    if let Some(presenter) = presenter {
        if changed || !presenter.surface_attached() {
            presenter
                .attach_surface(&native, size)
                .map_err(|error| error.to_string())?;
        } else {
            vulkan::Presenter::resize(presenter, size.0, size.1);
        }
    } else {
        *presenter = Some(
            vulkan::backend::vulkan::VulkanPresenter::new(&native, size)
                .map_err(|error| error.to_string())?,
        );
    }
    Ok(())
}

/// Updates the native Android window used by Vulkan presentation. A surface
/// is detached before its ANativeWindow reference is released by the caller;
/// the presenter keeps its device so renderer images remain shareable.
#[cfg(target_os = "android")]
pub fn set_android_window(
    second: bool,
    window: *mut std::ffi::c_void,
    size: (u32, u32),
) -> Result<(), String> {
    let mut presenters = android_presenters()
        .lock()
        .map_err(|_| "Android Vulkan presenter lock is poisoned".to_owned())?;
    let slot = if second {
        &mut presenters.second_window
    } else {
        &mut presenters.primary_window
    };
    let value = (!window.is_null()).then_some((window as usize, (size.0.max(1), size.1.max(1))));
    let changed = slot.map(|old| old.0) != value.map(|new| new.0);
    *slot = value;
    if !second && !window.is_null() && size.0 > 0 && size.1 > 0 {
        gles::set_panel_size((size.0 as i32, size.1 as i32));
    }

    if !presenters.active {
        return Ok(());
    }

    if second {
        update_android_presenter(&mut presenters.second, value, changed)?;
    } else {
        update_android_presenter(&mut presenters.primary, value, changed)?;
    }
    Ok(())
}

/// Enables Android Vulkan presentation after the primary ANativeWindow has
/// arrived. Failure is returned to the frontend so it can select GLES.
#[cfg(target_os = "android")]
pub fn activate_android_vulkan() -> Result<(), String> {
    let mut presenters = android_presenters()
        .lock()
        .map_err(|_| "Android Vulkan presenter lock is poisoned".to_owned())?;
    presenters.active = true;
    let primary_window = presenters
        .primary_window
        .ok_or_else(|| "Android Vulkan presenter has no primary window".to_owned())?;
    update_android_presenter(&mut presenters.primary, Some(primary_window), true)?;
    if let Some(window) = presenters.second_window {
        match update_android_presenter(&mut presenters.second, Some(window), true) {
            Ok(()) => {}
            Err(error) => {
                log::warn!("the companion Vulkan presenter is unavailable: {error}");
            }
        }
    }
    Ok(())
}

#[cfg(target_os = "android")]
pub fn deactivate_android_vulkan() {
    match android_presenters().lock() {
        Ok(mut presenters) => {
            presenters.active = false;
            presenters.primary = None;
            presenters.second = None;
        }
        Err(_) => log::error!("Android Vulkan presenter lock is poisoned while disabling Vulkan"),
    }
}

#[cfg(target_os = "android")]
pub fn set_android_second_screen_options(shows_top: bool, stretched: bool) {
    match android_presenters().lock() {
        Ok(mut presenters) => {
            presenters.second_shows_top = shows_top;
            presenters.second_stretched = stretched;
        }
        Err(_) => log::error!("Android Vulkan presenter lock is poisoned while updating the second screen"),
    }
}

#[cfg(target_os = "android")]
struct PixelFrame {
    pixels: Vec<u8>,
    width: u32,
    height: u32,
}

#[cfg(any(target_os = "android", test))]
#[derive(Clone, Copy)]
struct LayoutFit {
    scale_x: f32,
    scale_y: f32,
    left: f32,
    top: f32,
}

#[cfg(any(target_os = "android", test))]
impl LayoutFit {
    fn new(layout: (u32, u32), output: (u32, u32)) -> Self {
        let scale = (output.0 as f32 / layout.0.max(1) as f32).min(output.1 as f32 / layout.1.max(1) as f32);
        Self {
            scale_x: scale,
            scale_y: scale,
            left: (output.0 as f32 - layout.0 as f32 * scale) / 2.0,
            top: (output.1 as f32 - layout.1 as f32 * scale) / 2.0,
        }
    }

    fn fill(layout: (u32, u32), output: (u32, u32)) -> Self {
        Self {
            scale_x: output.0 as f32 / layout.0.max(1) as f32,
            scale_y: output.1 as f32 / layout.1.max(1) as f32,
            left: 0.0,
            top: 0.0,
        }
    }

    fn point(self, x: f32, y: f32) -> (f32, f32) {
        (self.left + x * self.scale_x, self.top + y * self.scale_y)
    }

    fn area(self, [x, y, width, height]: [i32; 4]) -> [i32; 4] {
        let (left, top) = self.point(x as f32, y as f32);
        let (right, bottom) = self.point((x + width) as f32, (y + height) as f32);
        [left.round() as i32, top.round() as i32, (right - left).round() as i32, (bottom - top).round() as i32]
    }
}

#[cfg(test)]
mod layout_fit_tests {
    use super::LayoutFit;

    #[test]
    fn contain_preserves_screen_shape_and_centers_it() {
        let fit = LayoutFit::new((400, 240), (640, 480));
        assert_eq!(fit.area([0, 0, 400, 240]), [0, 48, 640, 384]);
    }

    #[test]
    fn fill_stretches_both_axes_to_the_output() {
        let fit = LayoutFit::fill((400, 240), (640, 480));
        assert_eq!(fit.area([0, 0, 400, 240]), [0, 0, 640, 480]);
    }
}

#[cfg(target_os = "android")]
fn present_android_vulkan(
    shown: [Option<(PanelImage, [i32; 4])>; 2],
    cursor: Option<(i32, i32)>,
    overlays: Vec<Arc<gles::Overlay>>,
    smooth: bool,
) -> Result<bool, String> {
    let mut frames: [Option<PixelFrame>; 2] = [None, None];
    let mut gpu_images = [None, None];
    let mut areas = [None, None];
    for (index, item) in shown.into_iter().enumerate() {
        let Some((image, area)) = item else { continue };
        areas[index] = Some(area);
        match image {
            PanelImage::Pixels(pixels, width, height)
            | PanelImage::Gles(gles::PanelImage::Pixels(pixels, width, height)) => {
                frames[index] = Some(PixelFrame { pixels, width, height });
            }
            PanelImage::Vulkan { image, companion_pixels } => {
                gpu_images[index] = Some(image);
                if let Some((pixels, width, height)) = companion_pixels {
                    frames[index] = Some(PixelFrame { pixels, width, height });
                }
            }
            PanelImage::Gles(gles::PanelImage::Gpu(_)) => {
                return Err("Vulkan presenter received a GLES framebuffer instead of pixels".into());
            }
        }
    }

    let lock_started = std::time::Instant::now();
    let lock_result = android_presenters().lock();
    crate::PRESENT_VULKAN_LOCK_WAIT_US.fetch_add(
        lock_started.elapsed().as_micros() as u64,
        std::sync::atomic::Ordering::Relaxed,
    );
    let mut presenters = lock_result.map_err(|_| "Android Vulkan presenter lock is poisoned".to_owned())?;
    let Some(primary) = presenters.primary.as_ref() else {
        return Err("Android Vulkan primary presenter is not initialized".into());
    };
    if !primary.surface_attached() {
        return Ok(false);
    }
    let layout = gles::layout_size();
    let primary_size = presenters.primary_window.map(|(_, size)| size).unwrap_or((1, 1));
    let fit = LayoutFit::new(layout, primary_size);
    let second_size = presenters.second_window.and_then(|(_, size)| {
        presenters
            .second
            .as_ref()
            .filter(|presenter| presenter.surface_attached())
            .map(|_| size)
    });
    let has_second = second_size.is_some();
    let shows_top = presenters.second_shows_top;
    let stretched = presenters.second_stretched;
    let secondary_index = if shows_top { 0 } else { 1 };
    let mut primary_areas = areas.map(|area| area.map(|area| fit.area(area)));
    if has_second {
        primary_areas[secondary_index] = None;
    }

    let mut primary_overlay = vulkan::Overlay::default();
    for overlay in overlays.iter().filter(|overlay| !(has_second && !shows_top && overlay.bottom)) {
        let transform: Box<dyn Fn(f32, f32) -> (f32, f32)> = if overlay.whole {
            Box::new(move |x, y| fit.point(x, y))
        } else if overlay.bottom {
            match areas[1] {
                Some([x, y, width, height]) => {
                    let area = fit.area([x, y, width, height]);
                    let scale = (area[2] as f32 / 640.0).min(area[3] as f32 / 480.0);
                    let left = area[0] as f32 + (area[2] as f32 - 640.0 * scale) / 2.0;
                    let top = area[1] as f32 + (area[3] as f32 - 480.0 * scale) / 2.0;
                    Box::new(move |x, y| (left + x * scale, top + y * scale))
                }
                None => {
                    let left = (layout.0 as i32 - 640) as f32 / 2.0;
                    let down = if gles::stacked() || layout.1 > layout.0 { 0.0 } else { (layout.1 as i32 - 480) as f32 / 2.0 };
                    Box::new(move |x, y| fit.point(left + x, down + y))
                }
            }
        } else {
            let left = (layout.0 as i32 - 640) as f32 / 2.0;
            let down = if gles::stacked() || layout.1 > layout.0 { 0.0 } else { (layout.1 as i32 - 480) as f32 / 2.0 };
            Box::new(move |x, y| fit.point(left + x, down + y))
        };
        append_overlay(&mut primary_overlay, overlay, |x, y| transform(x, y), primary_size);
    }
    if let Some((x, y)) = cursor.filter(|_| !has_second || shows_top) {
        append_cursor(
            &mut primary_overlay,
            fit.point(x as f32, y as f32),
            (fit.scale_x, fit.scale_y),
            primary_size,
        );
    }

    let top = pixel_image(frames[0].as_ref(), gpu_images[0]);
    let bottom = pixel_image(frames[1].as_ref(), gpu_images[1]);
    let primary = presenters.primary.as_mut().expect("checked above");
    vulkan::Presenter::set_scaling(
        primary,
        if smooth { vulkan::ScreenFilter::Smooth } else { vulkan::ScreenFilter::Pixels },
        false,
    );
    let primary_started = std::time::Instant::now();
    let primary_result = primary.present_areas(
        top,
        bottom,
        &primary_overlay,
        primary_areas.map(|area| area.map(|[x, y, width, height]| vulkan::Viewport {
            x: x as f32,
            y: y as f32,
            width: width as f32,
            height: height as f32,
        })),
    );
    crate::PRESENT_VULKAN_PRIMARY_US.fetch_add(
        primary_started.elapsed().as_micros() as u64,
        std::sync::atomic::Ordering::Relaxed,
    );
    accumulate_vulkan_present_timings();
    match primary_result {
        Ok(()) => {}
        Err(vulkan::PresentError::OutOfDate) => return Ok(false),
        Err(error) => return Err(error.to_string()),
    }

    if let (Some(second), Some(second_size)) = (presenters.second.as_mut(), second_size) {
        let source = frames[secondary_index].as_ref();
        let image = pixel_image(source, None);
        let source_size = source
            .map(|frame| (frame.width, frame.height))
            .unwrap_or(if secondary_index == 0 { (400, 240) } else { (320, 240) });
        let screen_fit = if stretched {
            LayoutFit::fill(source_size, second_size)
        } else {
            LayoutFit::new(source_size, second_size)
        };
        let screen_area = screen_fit.area([0, 0, source_size.0 as i32, source_size.1 as i32]);
        let mut second_overlay = vulkan::Overlay::default();
        if !shows_top {
            for overlay in overlays.iter().filter(|overlay| overlay.bottom) {
                let fit = if stretched {
                    LayoutFit::fill((640, 480), second_size)
                } else {
                    LayoutFit::new((640, 480), second_size)
                };
                append_overlay(&mut second_overlay, overlay, |x, y| fit.point(x, y), second_size);
            }
            if let Some((x, y)) = cursor {
                let fit = LayoutFit::new((320, 240), second_size);
                append_cursor(
                    &mut second_overlay,
                    fit.point(x as f32, y as f32),
                    (fit.scale_x, fit.scale_y),
                    second_size,
                );
            }
        }
        vulkan::Presenter::set_scaling(
            second,
            if smooth { vulkan::ScreenFilter::Smooth } else { vulkan::ScreenFilter::Pixels },
            false,
        );
        let companion_started = std::time::Instant::now();
        let companion_result = second.present_areas(
            image,
            pixel_image(None, None),
            &second_overlay,
            [
                Some(vulkan::Viewport {
                    x: screen_area[0] as f32,
                    y: screen_area[1] as f32,
                    width: screen_area[2] as f32,
                    height: screen_area[3] as f32,
                }),
                None,
            ],
        );
        crate::PRESENT_VULKAN_COMPANION_US.fetch_add(
            companion_started.elapsed().as_micros() as u64,
            std::sync::atomic::Ordering::Relaxed,
        );
        accumulate_vulkan_present_timings();
        match companion_result {
            Ok(()) | Err(vulkan::PresentError::OutOfDate) => {}
            Err(error) => return Err(format!("companion display: {error}")),
        }
    }
    Ok(true)
}

#[cfg(target_os = "android")]
fn accumulate_vulkan_present_timings() {
    let timings = vulkan::backend::vulkan::take_present_timings();
    use std::sync::atomic::Ordering::Relaxed;
    crate::PRESENT_VULKAN_FENCE_WAIT_US.fetch_add(timings.fence_wait_us, Relaxed);
    crate::PRESENT_VULKAN_ACQUIRE_US.fetch_add(timings.acquire_us, Relaxed);
    crate::PRESENT_VULKAN_RECORD_US.fetch_add(timings.record_us, Relaxed);
    crate::PRESENT_VULKAN_SUBMIT_US.fetch_add(timings.submit_us, Relaxed);
    crate::PRESENT_VULKAN_QUEUE_PRESENT_US.fetch_add(timings.queue_present_us, Relaxed);
}

#[cfg(target_os = "android")]
fn pixel_image(frame: Option<&PixelFrame>, gpu: Option<vulkan::GpuScreen>) -> vulkan::ScreenImage<'_> {
    if let Some(gpu) = gpu {
        return vulkan::ScreenImage { width: 0, height: 0, pixels: &[], gpu: Some(gpu) };
    }
    match frame {
        Some(frame) => vulkan::ScreenImage { width: frame.width, height: frame.height, pixels: &frame.pixels, gpu: None },
        None => vulkan::ScreenImage { width: 0, height: 0, pixels: &[], gpu: None },
    }
}

#[cfg(target_os = "android")]
fn append_overlay(
    target: &mut vulkan::Overlay,
    source: &gles::Overlay,
    transform: impl Fn(f32, f32) -> (f32, f32),
    output: (u32, u32),
) {
    target.textures.extend(source.textures.iter().map(|texture| vulkan::OverlayTexture {
        id: texture.id,
        offset: texture.offset,
        size: texture.size,
        pixels: texture.pixels.clone(),
        linear: texture.linear,
    }));
    target.meshes.extend(source.meshes.iter().map(|mesh| {
        let vertices = mesh.vertices.iter().map(|vertex| {
            let (x, y) = transform(vertex.position[0], vertex.position[1]);
            vulkan::OverlayVertex { position: [x, y], uv: vertex.uv, color: vertex.color }
        }).collect();
        let [left, top, right, bottom] = mesh.clip;
        let (left_x, top_y) = transform(left as f32, top as f32);
        let (right_x, bottom_y) = transform(right as f32, bottom as f32);
        let clip = [
            (left_x.floor() as i64).clamp(0, output.0 as i64) as u32,
            (top_y.floor() as i64).clamp(0, output.1 as i64) as u32,
            (right_x.ceil() as i64).clamp(0, output.0 as i64) as u32,
            (bottom_y.ceil() as i64).clamp(0, output.1 as i64) as u32,
        ];
        vulkan::OverlayMesh { texture: mesh.texture, clip, vertices, indices: mesh.indices.clone() }
    }));
    target.free.extend_from_slice(&source.free);
}

#[cfg(target_os = "android")]
fn append_cursor(
    target: &mut vulkan::Overlay,
    (x, y): (f32, f32),
    (scale_x, scale_y): (f32, f32),
    output: (u32, u32),
) {
    const CURSOR_TEXTURE: u64 = u64::MAX;
    target.textures.push(vulkan::OverlayTexture {
        id: CURSOR_TEXTURE,
        offset: None,
        size: [1, 1],
        pixels: vec![255; 4],
        linear: false,
    });
    for (size, color) in [(7.0, [0, 0, 0, 255]), (5.0, [255, 255, 255, 255])] {
        let (width, height) = ((size * scale_x).round().max(1.0), (size * scale_y).round().max(1.0));
        let left = (x - width / 2.0).round();
        let top = (y - height / 2.0).round();
        let vertices = [
            [left, top],
            [left + width, top],
            [left + width, top + height],
            [left, top + height],
        ].map(|position| vulkan::OverlayVertex { position, uv: [0.0, 0.0], color }).to_vec();
        target.meshes.push(vulkan::OverlayMesh {
            texture: CURSOR_TEXTURE,
            clip: [0, 0, output.0, output.1],
            vertices,
            indices: vec![0, 1, 2, 2, 3, 0],
        });
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub enum Backend {
    #[default]
    Gles,
    Vulkan,
}

pub enum Renderer {
    Gles(Box<dyn gles::Renderer>),
    Vulkan(Box<dyn vulkan::Renderer>),
}

impl Renderer {
    pub fn software(backend: Backend) -> Self {
        match backend {
            Backend::Gles => Self::Gles(Box::new(gles::SoftwareRenderer::default())),
            Backend::Vulkan => Self::Vulkan(Box::new(vulkan::SoftwareRenderer::default())),
        }
    }

    pub fn end_frame(&mut self) {
        match self {
            Self::Gles(renderer) => renderer.end_frame(),
            Self::Vulkan(renderer) => renderer.end_frame(),
        }
    }
}

#[derive(Clone, Copy)]
pub enum ScreenRef {
    Gles(gles::ScreenRef),
    Vulkan(vulkan::ScreenRef),
}

pub enum PanelImage {
    Gles(gles::PanelImage),
    Vulkan {
        image: vulkan::GpuScreen,
        companion_pixels: Option<(Vec<u8>, u32, u32)>,
    },
    Pixels(Vec<u8>, u32, u32),
}

#[derive(Clone, Copy, Default)]
pub struct Framebuffer {
    pub address_a_left: u32,
    pub address_a_right: u32,
    pub address_b_left: u32,
    pub address_b_right: u32,
    pub stride: u32,
    pub format: u32,
    pub active: u32,
}

impl Framebuffer {
    pub fn address_left(self) -> u32 {
        if self.active == 0 { self.address_a_left } else { self.address_b_left }
    }

    pub fn address_right(self) -> u32 {
        if self.active == 0 { self.address_a_right } else { self.address_b_right }
    }

    pub fn color_format(self) -> gles::format::ColorFormat {
        gles::format::ColorFormat::from_raw(self.format & 7)
    }
}

enum InnerGpu {
    Gles(gles::Gpu),
    Vulkan(vulkan::Gpu),
}

pub struct Gpu {
    inner: InnerGpu,
    pub pictures: u64,
    pub presented: Option<(u64, u32, u32)>,
    pub presented_frame: u64,
    pub presented_new: bool,
    shown: u64,
}

impl Gpu {
    pub fn new(backend: Backend) -> Self {
        Self {
            inner: match backend {
                Backend::Gles => InnerGpu::Gles(gles::Gpu::new()),
                Backend::Vulkan => InnerGpu::Vulkan(vulkan::Gpu::new()),
            },
            pictures: 0,
            presented: None,
            presented_frame: 0,
            presented_new: false,
            shown: 0,
        }
    }

    pub fn backend(&self) -> Backend {
        match &self.inner {
            InnerGpu::Gles(_) => Backend::Gles,
            InnerGpu::Vulkan(_) => Backend::Vulkan,
        }
    }

    pub fn set_framebuffer(&mut self, screen: u32, active: u32, left: u32, right: u32, stride: u32, format: u32) {
        match &mut self.inner {
            InnerGpu::Gles(gpu) => gpu.set_framebuffer(screen, active, left, right, stride, format),
            InnerGpu::Vulkan(gpu) => gpu.set_framebuffer(screen, active, left, right, stride, format),
        }
    }

    pub fn framebuffer(&self, screen: usize) -> Framebuffer {
        let config = match &self.inner {
            InnerGpu::Gles(gpu) => gpu.framebuffers.get(screen).copied().map(|config| Framebuffer {
                address_a_left: config.address_a_left,
                address_a_right: config.address_a_right,
                address_b_left: config.address_b_left,
                address_b_right: config.address_b_right,
                stride: config.stride,
                format: config.format,
                active: config.active,
            }),
            InnerGpu::Vulkan(gpu) => gpu.framebuffers.get(screen).copied().map(|config| Framebuffer {
                address_a_left: config.address_a_left,
                address_a_right: config.address_a_right,
                address_b_left: config.address_b_left,
                address_b_right: config.address_b_right,
                stride: config.stride,
                format: config.format,
                active: config.active,
            }),
        };
        config.unwrap_or_default()
    }

    pub fn read_external(&self, offset: u32) -> u32 {
        match &self.inner {
            InnerGpu::Gles(gpu) => gpu.read_external(offset),
            InnerGpu::Vulkan(gpu) => gpu.read_external(offset),
        }
    }

    pub fn write_external(&mut self, offset: u32, value: u32) {
        match &mut self.inner {
            InnerGpu::Gles(gpu) => gpu.write_external(offset, value),
            InnerGpu::Vulkan(gpu) => gpu.write_external(offset, value),
        }
    }

    pub fn process_command_list<M>(&mut self, memory: &mut M, renderer: &mut Renderer, paddr: u32, size: u32)
    where
        M: gles::GpuMemory + vulkan::GpuMemory,
    {
        match (&mut self.inner, renderer) {
            (InnerGpu::Gles(gpu), Renderer::Gles(renderer)) => gpu.process_command_list(memory, renderer.as_mut(), paddr, size),
            (InnerGpu::Vulkan(gpu), Renderer::Vulkan(renderer)) => gpu.process_command_list(memory, renderer.as_mut(), paddr, size),
            (gpu, _) => log::error!(
                "GPU renderer/backend mismatch: {:?}",
                match gpu {
                    InnerGpu::Gles(_) => Backend::Gles,
                    InnerGpu::Vulkan(_) => Backend::Vulkan,
                }
            ),
        }
    }

    pub fn memory_fill<M>(&mut self, memory: &mut M, start: u32, end: u32, value: u32, width: u32)
    where
        M: gles::GpuMemory + vulkan::GpuMemory,
    {
        match &mut self.inner {
            InnerGpu::Gles(gpu) => gpu.memory_fill(memory, start, end, value, width),
            InnerGpu::Vulkan(gpu) => gpu.memory_fill(memory, start, end, value, width),
        }
    }

    pub fn display_transfer<M>(&mut self, memory: &mut M, input: u32, output: u32, input_dimensions: u32, output_dimensions: u32, flags: u32)
    where
        M: gles::GpuMemory + vulkan::GpuMemory,
    {
        match &mut self.inner {
            InnerGpu::Gles(gpu) => gpu.display_transfer(memory, input, output, input_dimensions, output_dimensions, flags),
            InnerGpu::Vulkan(gpu) => gpu.display_transfer(memory, input, output, input_dimensions, output_dimensions, flags),
        }
        self.pictures = self.pictures.wrapping_add(1);
    }

    pub fn texture_copy<M>(&mut self, memory: &mut M, input: u32, output: u32, size: u32, input_gap: u32, output_gap: u32)
    where
        M: gles::GpuMemory + vulkan::GpuMemory,
    {
        match &mut self.inner {
            InnerGpu::Gles(gpu) => gpu.texture_copy(memory, input, output, size, input_gap, output_gap),
            InnerGpu::Vulkan(gpu) => gpu.texture_copy(memory, input, output, size, input_gap, output_gap),
        }
    }

    pub fn sync_memory_for<M>(&mut self, memory: &mut M, addr: u32, len: u32, _why: &'static str)
    where
        M: gles::GpuMemory + vulkan::GpuMemory,
    {
        match &mut self.inner {
            InnerGpu::Gles(gpu) => gpu.sync_memory_for(memory, addr, len, _why),
            InnerGpu::Vulkan(gpu) => gpu.sync_memory(memory, addr, len),
        }
    }

    pub fn try_sync_memory_for<M>(
        &mut self,
        memory: &mut M,
        addr: u32,
        len: u32,
    ) -> Result<(), String>
    where
        M: gles::GpuMemory + vulkan::GpuMemory,
    {
        match &mut self.inner {
            InnerGpu::Gles(_) => Ok(()),
            InnerGpu::Vulkan(gpu) => gpu.try_sync_memory(memory, addr, len),
        }
    }

    pub fn before_overwrite<M>(&mut self, memory: &mut M, addr: u32, len: u32)
    where
        M: gles::GpuMemory + vulkan::GpuMemory,
    {
        match &mut self.inner {
            InnerGpu::Gles(gpu) => gpu.before_overwrite(memory, addr, len),
            InnerGpu::Vulkan(gpu) => gpu.sync_memory(memory, addr, len),
        }
    }

    pub fn enable_hardware_renderer(
        &mut self,
        scale: f32,
        device: Option<Arc<vulkan::SharedDevice>>,
        title: Option<u64>,
    ) -> Result<String, String> {
        match &mut self.inner {
            InnerGpu::Gles(gpu) => gpu.enable_hardware_renderer(scale),
            InnerGpu::Vulkan(gpu) => gpu.enable_hardware_renderer(scale.round().clamp(1.0, 4.0) as u32, device, title),
        }
    }

    pub fn preparing(&self) -> (usize, usize) {
        match &self.inner {
            InnerGpu::Gles(_) => gles::preparing(),
            InnerGpu::Vulkan(_) => vulkan::preparing(),
        }
    }

    pub fn skip_preparing(&mut self) {
        match &mut self.inner {
            InnerGpu::Gles(_) => gles::skip_preparing(),
            InnerGpu::Vulkan(_) => vulkan::skip_preparing(),
        }
    }

    pub fn draws_on_gpu(&self) -> bool {
        match &self.inner {
            InnerGpu::Gles(_) => false,
            InnerGpu::Vulkan(gpu) => gpu.draws_on_gpu(),
        }
    }

    pub fn flush_memory<M>(&mut self, memory: &mut M) -> Result<vulkan::FlushStats, String>
    where
        M: gles::GpuMemory + vulkan::GpuMemory,
    {
        match &mut self.inner {
            InnerGpu::Gles(_) => Ok(vulkan::FlushStats::default()),
            InnerGpu::Vulkan(gpu) => gpu.flush_memory(memory),
        }
    }

    pub fn submit_pending(&mut self) -> Result<Option<u64>, String> {
        match &mut self.inner {
            InnerGpu::Gles(_) => Ok(None),
            InnerGpu::Vulkan(gpu) => gpu.submit_pending(),
        }
    }

    pub fn submission_count(&self) -> u64 {
        match &self.inner {
            InnerGpu::Gles(_) => 0,
            InnerGpu::Vulkan(gpu) => gpu.submission_count(),
        }
    }

    pub fn completion(&self) -> Option<vulkan::GpuCompletion> {
        match &self.inner {
            InnerGpu::Gles(_) => None,
            InnerGpu::Vulkan(gpu) => gpu.completion(),
        }
    }

    pub fn wait_idle(&mut self) -> Result<(), String> {
        match &mut self.inner {
            InnerGpu::Gles(_) => Ok(()),
            InnerGpu::Vulkan(gpu) => gpu.wait_idle(),
        }
    }

    pub fn enable_panel(&mut self) -> Result<(), String> {
        match &mut self.inner {
            InnerGpu::Gles(gpu) => gpu.enable_panel(),
            InnerGpu::Vulkan(_) => {
                #[cfg(target_os = "android")]
                {
                    let presenters = android_presenters().lock().map_err(|_| "Android Vulkan presenter lock is poisoned".to_owned())?;
                    if presenters.active && presenters.primary.is_some() {
                        Ok(())
                    } else {
                        Err("Android Vulkan presenter is not initialized".into())
                    }
                }
                #[cfg(not(target_os = "android"))]
                {
                    Err("Vulkan panel presentation is not attached to a host surface".into())
                }
            }
        }
    }

    pub fn stop_hardware(&mut self) {
        match &mut self.inner {
            InnerGpu::Gles(gpu) => gpu.stop_hardware(),
            InnerGpu::Vulkan(gpu) => gpu.stop_hardware(),
        }
    }

    pub fn set_texture_pack_path(&mut self, path: &Path) -> Option<bool> {
        match &mut self.inner {
            InnerGpu::Gles(gpu) => gles::pack::Pack::open(path)
                .map(Arc::new)
                .map(|pack| gpu.set_texture_pack(Some(pack))),
            InnerGpu::Vulkan(gpu) => vulkan::pack::Pack::open(path)
                .map(Arc::new)
                .map(|pack| gpu.set_texture_pack(Some(pack))),
        }
    }

    pub fn scale(&self) -> u32 {
        match &self.inner {
            InnerGpu::Gles(gpu) => gpu.scale(),
            InnerGpu::Vulkan(gpu) => gpu.scale(),
        }
    }

    pub fn scaled_screen(&mut self, addr: u32, size: (u32, u32), stride: u32, format: gles::format::ColorFormat, guest: &[u8]) -> Option<ScreenRef> {
        match &mut self.inner {
            InnerGpu::Gles(gpu) => gpu.scaled_screen(addr, size, stride, format, guest).map(ScreenRef::Gles),
            InnerGpu::Vulkan(gpu) => {
                let format = match format {
                    gles::format::ColorFormat::Rgba8 => vulkan::format::ColorFormat::Rgba8,
                    gles::format::ColorFormat::Rgb8 => vulkan::format::ColorFormat::Rgb8,
                    gles::format::ColorFormat::Rgb565 => vulkan::format::ColorFormat::Rgb565,
                    gles::format::ColorFormat::Rgb5A1 => vulkan::format::ColorFormat::Rgb5A1,
                    gles::format::ColorFormat::Rgba4 => vulkan::format::ColorFormat::Rgba4,
                };
                gpu.scaled_screen(addr, size, stride, format, guest).map(ScreenRef::Vulkan)
            }
        }
    }

    pub fn scaled_picture(&mut self, screen: ScreenRef) -> Option<(Arc<Vec<u8>>, u32)> {
        match (&mut self.inner, screen) {
            (InnerGpu::Gles(gpu), ScreenRef::Gles(screen)) => gpu.scaled_picture(screen),
            (InnerGpu::Vulkan(gpu), ScreenRef::Vulkan(screen)) => gpu.scaled_picture(screen),
            _ => None,
        }
    }

    pub fn screen_image(&mut self, screen: ScreenRef) -> Option<vulkan::GpuScreen> {
        match (&mut self.inner, screen) {
            (InnerGpu::Vulkan(gpu), ScreenRef::Vulkan(screen)) => gpu.screen_image(screen),
            _ => None,
        }
    }

    pub fn next_frame(&mut self, behind: bool, unshown: bool, most: u32) {
        if let InnerGpu::Gles(gpu) = &mut self.inner {
            gpu.next_frame(behind, unshown, most);
        }
    }

    pub fn set_bottom_full_rate(&mut self, full: bool) {
        if let InnerGpu::Gles(gpu) = &mut self.inner {
            gpu.bottom_full_rate = full;
        }
    }

    pub fn set_skip_bottom(&mut self, skip: bool) {
        if let InnerGpu::Gles(gpu) = &mut self.inner {
            gpu.skip_bottom = skip;
        }
    }

    pub fn set_skip_right_eye(&mut self, skip: bool) {
        if let InnerGpu::Gles(gpu) = &mut self.inner {
            gpu.skip_right_eye = skip;
        }
    }

    pub fn present_panel(&mut self, shown: [Option<(PanelImage, [i32; 4])>; 2], cursor: Option<(i32, i32)>, overlays: Vec<Arc<gles::Overlay>>, smooth: bool, interpolate: bool, frames: u32) {
        match &mut self.inner {
            InnerGpu::Gles(gpu) => {
                let shown = shown.map(|item| {
                    item.and_then(|(image, area)| {
                        let image = match image {
                            PanelImage::Gles(image) => image,
                            PanelImage::Pixels(pixels, width, height) => gles::PanelImage::Pixels(pixels, width, height),
                            PanelImage::Vulkan { companion_pixels: Some((pixels, width, height)), .. } => {
                                gles::PanelImage::Pixels(pixels, width, height)
                            }
                            PanelImage::Vulkan { .. } => {
                                log::error!("GLES presenter received a Vulkan image without a CPU fallback");
                                return None;
                            }
                        };
                        Some((image, area))
                    })
                });
                let started = std::time::Instant::now();
                gpu.present_panel(shown, cursor, overlays, smooth, interpolate, frames);
                crate::PRESENT_GLES_CALLS.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
                crate::PRESENT_GLES_DISPATCH_US.fetch_add(
                    started.elapsed().as_micros() as u64,
                    std::sync::atomic::Ordering::Relaxed,
                );
                self.shown = self.shown.wrapping_add(1);
            }
            InnerGpu::Vulkan(_) => {
                #[cfg(target_os = "android")]
                {
                    let started = std::time::Instant::now();
                    let result = present_android_vulkan(shown, cursor, overlays, smooth);
                    crate::PRESENT_VULKAN_CALLS.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
                    crate::PRESENT_VULKAN_CALL_US.fetch_add(
                        started.elapsed().as_micros() as u64,
                        std::sync::atomic::Ordering::Relaxed,
                    );
                    match result {
                    Ok(true) => self.shown = self.shown.wrapping_add(1),
                    Ok(false) => {
                        static OUT_OF_DATE_WARNING: std::sync::atomic::AtomicBool =
                            std::sync::atomic::AtomicBool::new(false);
                        if !OUT_OF_DATE_WARNING.swap(true, std::sync::atomic::Ordering::Relaxed) {
                            log::warn!("Vulkan skipped a presentation while recreating an out-of-date swapchain");
                        }
                    }
                    Err(error) => log::error!("could not present Vulkan screens: {error}"),
                    }
                }
                #[cfg(not(target_os = "android"))]
                {
                    if shown.iter().flatten().any(|(image, _)| matches!(image, PanelImage::Vulkan { .. })) {
                        log::error!("Vulkan GPU screen cannot be presented without an Android Vulkan surface");
                    }
                    log::error!("Vulkan presentation is only attached on Android");
                }
            }
        }
    }

    pub fn draw_calls(&self) -> u64 {
        match &self.inner {
            InnerGpu::Gles(gpu) => gpu.draw_calls,
            InnerGpu::Vulkan(gpu) => gpu.draw_calls,
        }
    }

    pub fn transfers(&self) -> u64 {
        match &self.inner {
            InnerGpu::Gles(gpu) => gpu.transfers,
            InnerGpu::Vulkan(gpu) => gpu.transfers,
        }
    }

    pub fn fills(&self) -> u64 {
        match &self.inner {
            InnerGpu::Gles(gpu) => gpu.fills,
            InnerGpu::Vulkan(gpu) => gpu.fills,
        }
    }

    pub fn busy(&self) -> Duration {
        match &self.inner {
            InnerGpu::Gles(gpu) => gpu.busy,
            InnerGpu::Vulkan(gpu) => gpu.busy,
        }
    }

    pub fn pictures(&self) -> u64 {
        self.pictures
    }

    pub fn top_pictures(&self) -> u64 {
        match &self.inner {
            InnerGpu::Gles(gpu) => gpu.top_pictures,
            InnerGpu::Vulkan(gpu) => gpu.transfers,
        }
    }

    pub fn bottom_pictures(&self) -> u64 {
        match &self.inner {
            InnerGpu::Gles(gpu) => gpu.bottom_pictures,
            InnerGpu::Vulkan(gpu) => gpu.transfers,
        }
    }

    pub fn shown(&self) -> u64 {
        self.shown
    }

    pub fn shown_address(&self, screen: usize) -> u32 {
        self.framebuffer(screen).address_left()
    }

    pub fn shown_address_for_gles(&self, screen: usize) -> u32 {
        match &self.inner {
            InnerGpu::Gles(gpu) => gpu.shown_address_for_gles(screen),
            InnerGpu::Vulkan(_) => self.shown_address(screen),
        }
    }

    pub fn note_picture(&mut self) {
        self.pictures = self.pictures.wrapping_add(1);
    }
}
