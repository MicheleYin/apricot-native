//! Platform entry points for the handheld and macOS frontends.

#[cfg(not(target_os = "macos"))]
include!("handheld.rs");

#[cfg(target_os = "macos")]
mod macos;

#[cfg(target_os = "macos")]
pub use macos::run;
