//! Platform entry points for the handheld and macOS frontends.

#[cfg(not(target_os = "macos"))]
include!("handheld.rs");

#[cfg(all(target_os = "android", feature = "android-vulkan"))]
mod android_vulkan;

/// Shared settings / title-profile modules for the macOS MoltenVK host
/// (handheld already declares these inside `handheld.rs`).
#[cfg(target_os = "macos")]
pub mod settings;
#[cfg(target_os = "macos")]
mod profile;

#[cfg(target_os = "macos")]
mod macos;

#[cfg(all(target_os = "android", feature = "android-vulkan"))]
pub fn set_android_vulkan_window(
    window: *mut std::ffi::c_void,
    width: i32,
    height: i32,
) -> Result<(), String> {
    android_vulkan::set_window(window, width, height)
}

#[cfg(all(target_os = "android", feature = "android-vulkan"))]
pub fn set_android_vulkan_companion_window(
    window: *mut std::ffi::c_void,
    width: i32,
    height: i32,
) -> Result<(), String> {
    android_vulkan::set_companion_window(window, width, height)
}

#[cfg(target_os = "macos")]
pub use macos::run;
