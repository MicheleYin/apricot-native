//! the system's Vulkan library and an instance of it, on any host incl macOS,
//! where Vulkan is MoltenVK over Metal and only shows up to an instance that asks for portable drivers

use ash::vk;
use std::ffi::{c_char, CStr};
#[cfg(target_os = "android")]
use std::ffi::{c_void, CString};
#[cfg(any(target_os = "android", test))]
use std::path::{Path, PathBuf};

/// where macOS keeps a Vulkan library when the loader's own name finds none,
/// Homebrew's on Apple silicon and on Intel, then MoltenVK by itself,
/// a program can start straight from it w/o the loader
#[cfg(target_os = "macos")]
const MACOS_LIBRARIES: [&str; 4] = [
    "/opt/homebrew/lib/libvulkan.1.dylib",
    "/usr/local/lib/libvulkan.1.dylib",
    "/opt/homebrew/lib/libMoltenVK.dylib",
    "/usr/local/lib/libMoltenVK.dylib",
];

/// the MoltenVK Zakuro.app ships w/, in its Frameworks folder, it asks nothing of the computer
#[cfg(target_os = "macos")]
fn bundled() -> Option<std::path::PathBuf> {
    let program = std::env::current_exe().ok()?;
    Some(program.parent()?.parent()?.join("Frameworks/libMoltenVK.dylib"))
}

/// the system's Vulkan library by the loader's name, or on macOS the one Zakuro.app ships w/ first,
/// then from where Homebrew and the Vulkan SDK put it
/// the error is the one for the loader's name, which says where it looked
pub(crate) fn entry() -> Result<ash::Entry, ash::LoadingError> {
    #[cfg(target_os = "android")]
    match custom_android_entry() {
        Ok(Some(entry)) => return Ok(entry),
        Ok(None) => {}
        Err(error) => {
            log::warn!("custom Vulkan driver could not be loaded ({error}); trying the system Vulkan loader");
        }
    }
    #[cfg(target_os = "macos")]
    if let Some(path) = bundled().filter(|path| path.is_file()) {
        // safe bc it's a Vulkan library at a path of its own
        if let Ok(entry) = unsafe { ash::Entry::load_from(path) } {
            return Ok(entry);
        }
    }
    // safe bc loading the system's Vulkan library is the documented way to start
    let error = match unsafe { ash::Entry::load() } {
        Ok(entry) => return Ok(entry),
        Err(error) => error,
    };
    #[cfg(target_os = "macos")]
    for path in MACOS_LIBRARIES {
        // safe for the same reason, a Vulkan library at a path of its own
        if let Ok(entry) = unsafe { ash::Entry::load_from(path) } {
            return Ok(entry);
        }
    }
    Err(error)
}

#[cfg(target_os = "android")]
fn custom_android_entry() -> Result<Option<ash::Entry>, String> {
    static DRIVER: std::sync::OnceLock<Result<Option<(usize, usize)>, String>> =
        std::sync::OnceLock::new();
    let driver = DRIVER
        .get_or_init(load_custom_android_driver)
        .as_ref()
        .map_err(Clone::clone)?;
    let Some((_, get_instance_proc_addr)) = driver else {
        return Ok(None);
    };
    let static_fn = ash::StaticFn::load(|_| *get_instance_proc_addr as *const c_void);
    // SAFETY: libadrenotools keeps the custom Vulkan loader and function table
    // alive for the process; the Android namespace hook returns this GIPA.
    Ok(Some(unsafe { ash::Entry::from_static_fn(static_fn) }))
}

#[cfg(target_os = "android")]
fn load_custom_android_driver() -> Result<Option<(usize, usize)>, String> {
    let configured = std::env::var("ZAKURO_VK_DRIVER").unwrap_or_else(|_| "system".into());
    if configured.is_empty() || configured == "system" {
        return Ok(None);
    }

    let (directory, library_name) = custom_driver_location(&configured)?;
    let library_path = directory.join(&library_name);
    let directory = CString::new(format!(
        "{}/",
        directory
            .to_str()
            .ok_or_else(|| "custom driver directory is not valid UTF-8".to_owned())?
    ))
    .map_err(|_| "custom driver directory contains a NUL byte".to_owned())?;
    let library_name = CString::new(library_name)
        .map_err(|_| "custom driver name contains a NUL byte".to_owned())?;
    let hook_directory = CString::new(format!("{}/", android_library_directory()?))
        .map_err(|_| "Android native-library directory contains a NUL byte".to_owned())?;

    // SAFETY: the APK packages these helper libraries; handles remain open so
    // the Vulkan function pointers returned by the driver stay valid.
    unsafe {
        const RTLD_NOW: i32 = 2;
        const RTLD_LOCAL: i32 = 0;
        let helper = dlopen(c"libnxadreno.so".as_ptr(), RTLD_NOW | RTLD_LOCAL);
        if helper.is_null() {
            return Err(format!("libnxadreno.so: {}", dl_error()));
        }
        let open = dlsym(helper, c"adrenotools_open_libvulkan".as_ptr());
        if open.is_null() {
            return Err(format!(
                "libnxadreno.so has no adrenotools_open_libvulkan: {}",
                dl_error()
            ));
        }
        let open: OpenLibVulkan = std::mem::transmute(open);
        let driver = open(
            RTLD_NOW,
            1,
            std::ptr::null(),
            hook_directory.as_ptr(),
            directory.as_ptr(),
            library_name.as_ptr(),
            std::ptr::null(),
            std::ptr::null_mut(),
        );
        if driver.is_null() {
            return Err(format!(
                "libadrenotools rejected {}: {}",
                library_path.display(),
                dl_error()
            ));
        }
        let get_instance_proc_addr = dlsym(driver, c"vkGetInstanceProcAddr".as_ptr());
        if get_instance_proc_addr.is_null() {
            return Err(format!(
                "{} has no vkGetInstanceProcAddr: {}",
                library_path.display(),
                dl_error()
            ));
        }
        log::info!("loaded custom Vulkan driver {}", library_path.display());
        Ok(Some((driver as usize, get_instance_proc_addr as usize)))
    }
}

#[cfg(any(target_os = "android", test))]
fn custom_driver_location(configured: &str) -> Result<(PathBuf, String), String> {
    let path = PathBuf::from(configured);
    let (directory, name) = if path.extension().is_some_and(|extension| extension == "so") {
        let name = path
            .file_name()
            .and_then(|name| name.to_str())
            .ok_or_else(|| "custom Vulkan driver path has no valid library name".to_owned())?;
        (
            path.parent()
                .ok_or_else(|| "custom Vulkan driver path has no parent directory".to_owned())?
                .to_path_buf(),
            name.to_owned(),
        )
    } else {
        let metadata = std::fs::read(path.join("meta.json"))
            .map_err(|error| format!("could not read custom driver metadata: {error}"))?;
        let metadata: serde_json::Value = serde_json::from_slice(&metadata)
            .map_err(|error| format!("custom driver metadata is invalid: {error}"))?;
        let name = metadata
            .get("libraryName")
            .and_then(serde_json::Value::as_str)
            .filter(|name| !name.is_empty())
            .ok_or_else(|| "custom driver metadata has no libraryName".to_owned())?;
        (path, name.to_owned())
    };
    if Path::new(&name).file_name().and_then(|name| name.to_str()) != Some(name.as_str()) {
        return Err("custom driver libraryName must be a plain filename".into());
    }

    let directory = directory
        .canonicalize()
        .map_err(|error| format!("custom driver directory is unavailable: {error}"))?;
    if directory.starts_with("/sdcard") || directory.starts_with("/storage") {
        return Err("custom Vulkan drivers must be installed in app-private storage".into());
    }
    let library = directory
        .join(&name)
        .canonicalize()
        .map_err(|error| format!("custom Vulkan driver library is unavailable: {error}"))?;
    if !library.starts_with(&directory) || !library.is_file() {
        return Err("custom Vulkan driver library must be a file inside its installation directory".into());
    }
    Ok((directory, name))
}

#[cfg(target_os = "android")]
fn android_library_directory() -> Result<String, String> {
    let mut info = DlInfo {
        file_name: std::ptr::null(),
        base: std::ptr::null_mut(),
        symbol_name: std::ptr::null(),
        symbol: std::ptr::null(),
    };
    // SAFETY: the function pointer belongs to the loaded game library and the
    // output structure is writable for the duration of the call.
    if unsafe { dladdr(entry as *const () as *const c_void, &mut info) } == 0
        || info.file_name.is_null()
    {
        return Err("could not locate the Android native library directory".into());
    }
    // SAFETY: successful dladdr returns a NUL-terminated path valid here.
    let path = unsafe { CStr::from_ptr(info.file_name) }.to_string_lossy();
    Path::new(path.as_ref())
        .parent()
        .map(|path| path.to_string_lossy().into_owned())
        .ok_or_else(|| "Android native library path has no parent directory".into())
}

#[cfg(target_os = "android")]
fn dl_error() -> String {
    // SAFETY: dlerror returns a NUL-terminated string or null.
    unsafe {
        let error = dlerror();
        if error.is_null() {
            "unknown dynamic-loader error".into()
        } else {
            CStr::from_ptr(error).to_string_lossy().into_owned()
        }
    }
}

#[cfg(target_os = "android")]
type OpenLibVulkan = unsafe extern "C" fn(
    i32,
    i32,
    *const c_char,
    *const c_char,
    *const c_char,
    *const c_char,
    *const c_char,
    *mut *mut c_void,
) -> *mut c_void;

#[cfg(target_os = "android")]
#[repr(C)]
struct DlInfo {
    file_name: *const c_char,
    base: *mut c_void,
    symbol_name: *const c_char,
    symbol: *const c_void,
}

#[cfg(target_os = "android")]
unsafe extern "C" {
    fn dlopen(name: *const c_char, flags: i32) -> *mut c_void;
    fn dlsym(handle: *mut c_void, symbol: *const c_char) -> *mut c_void;
    fn dlerror() -> *const c_char;
    fn dladdr(address: *const c_void, info: *mut DlInfo) -> i32;
}

/// an instance w/ the extensions given, plus the drivers that implement Vulkan on top of another API (MoltenVK's)
/// when the library lists them apart, like the loader does from 1.3.216 on
pub(crate) fn new(entry: &ash::Entry, application: &vk::ApplicationInfo, extensions: &[*const c_char]) -> ash::prelude::VkResult<ash::Instance> {
    // safe bc it's a query of the library w/ no layer named
    let available = unsafe { entry.enumerate_instance_extension_properties(None) }.unwrap_or_default();
    let portable = available.iter().any(|e| e.extension_name_as_c_str() == Ok(ash::khr::portability_enumeration::NAME));
    let mut extensions = extensions.to_vec();
    let mut flags = vk::InstanceCreateFlags::empty();
    if portable {
        extensions.push(ash::khr::portability_enumeration::NAME.as_ptr());
        flags |= vk::InstanceCreateFlags::ENUMERATE_PORTABILITY_KHR;
    }
    let info = vk::InstanceCreateInfo::default().application_info(application).enabled_extension_names(&extensions).flags(flags);
    // safe bc these are extensions the library lists, the caller's included
    unsafe { entry.create_instance(&info, None) }
}

/// the extension a device made on a GPU has to be made w/ when the GPU only does part of Vulkan (like MoltenVK's), none on any other
pub(crate) fn portability_subset(instance: &ash::Instance, physical: vk::PhysicalDevice) -> Option<&'static CStr> {
    // safe bc it's a query on a GPU of the instance
    let available = unsafe { instance.enumerate_device_extension_properties(physical) }.unwrap_or_default();
    available
        .iter()
        .any(|e| e.extension_name_as_c_str() == Ok(ash::khr::portability_subset::NAME))
        .then_some(ash::khr::portability_subset::NAME)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn driver_dir(suffix: &str) -> PathBuf {
        let directory = std::env::temp_dir().join(format!(
            "apricot-vulkan-{suffix}-{}",
            std::process::id()
        ));
        let _ = std::fs::remove_dir_all(&directory);
        std::fs::create_dir_all(&directory).unwrap();
        directory
    }

    #[test]
    fn custom_driver_location_reads_installed_metadata() {
        let directory = driver_dir("metadata");
        std::fs::write(
            directory.join("meta.json"),
            r#"{"libraryName":"vulkan.turnip.so"}"#,
        )
        .unwrap();
        std::fs::write(directory.join("vulkan.turnip.so"), []).unwrap();

        let (found_directory, library) =
            custom_driver_location(directory.to_str().unwrap()).unwrap();

        assert_eq!(found_directory, directory.canonicalize().unwrap());
        assert_eq!(library, "vulkan.turnip.so");
        std::fs::remove_dir_all(directory).unwrap();
    }

    #[test]
    fn custom_driver_location_rejects_library_path_traversal() {
        let directory = driver_dir("path-traversal");
        std::fs::write(
            directory.join("meta.json"),
            r#"{"libraryName":"../vulkan.turnip.so"}"#,
        )
        .unwrap();

        assert!(custom_driver_location(directory.to_str().unwrap()).is_err());
        std::fs::remove_dir_all(directory).unwrap();
    }
}
