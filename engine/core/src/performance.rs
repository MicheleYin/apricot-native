use std::ffi::c_void;
use std::sync::atomic::{AtomicBool, Ordering};
use std::time::Duration;

type Report = unsafe extern "C" fn(*mut c_void, i64) -> i32;
type Close = unsafe extern "C" fn(*mut c_void);

pub struct PerformanceHint {
    library: *mut c_void,
    session: *mut c_void,
    report: Report,
    close: Close,
    report_failed: AtomicBool,
}

impl PerformanceHint {
    pub fn new(target: Duration, worker: &'static str) -> Option<PerformanceHint> {
        #[cfg(not(target_os = "android"))]
        {
            let _ = (target, worker);
            return None;
        }
        #[cfg(target_os = "android")]
        {
            Self::new_android(target, worker)
        }
    }

    #[cfg(target_os = "android")]
    fn new_android(target: Duration, worker: &'static str) -> Option<PerformanceHint> {
        if target.is_zero() {
            return None;
        }
        let target = i64::try_from(target.as_nanos()).ok()?;
        // SAFETY: libandroid's symbols are checked before calling and their
        // signatures match the Android NDK declarations.
        unsafe {
            let library = libc::dlopen(c"libandroid.so".as_ptr(), libc::RTLD_NOW);
            if library.is_null() {
                log::debug!(
                    "Android performance hints unavailable for {worker}: libandroid could not be opened"
                );
                return None;
            }
            let find = |name: &std::ffi::CStr| libc::dlsym(library, name.as_ptr());
            let (manager, create, report, close) = (
                find(c"APerformanceHint_getManager"),
                find(c"APerformanceHint_createSession"),
                find(c"APerformanceHint_reportActualWorkDuration"),
                find(c"APerformanceHint_closeSession"),
            );
            if manager.is_null() || create.is_null() || report.is_null() || close.is_null() {
                log::debug!(
                    "Android performance hints unavailable for {worker}: required API is missing"
                );
                libc::dlclose(library);
                return None;
            }
            let manager = std::mem::transmute::<*mut c_void, unsafe extern "C" fn() -> *mut c_void>(
                manager,
            )();
            if manager.is_null() {
                log::debug!("Android performance hints unavailable for {worker}: no manager");
                libc::dlclose(library);
                return None;
            }
            let create = std::mem::transmute::<
                *mut c_void,
                unsafe extern "C" fn(*mut c_void, *const i32, usize, i64) -> *mut c_void,
            >(create);
            let thread = libc::gettid();
            let session = create(manager, &thread, 1, target);
            if session.is_null() {
                log::debug!(
                    "Android performance hints unavailable for {worker}: session creation failed"
                );
                libc::dlclose(library);
                return None;
            }
            log::info!(
                "performance hints: {worker}'s work reported against {:.1} ms",
                target as f64 / 1e6
            );
            Some(PerformanceHint {
                library,
                session,
                report: std::mem::transmute::<*mut c_void, Report>(report),
                close: std::mem::transmute::<*mut c_void, Close>(close),
                report_failed: AtomicBool::new(false),
            })
        }
    }

    pub fn report(&self, work: Duration) {
        // SAFETY: the session belongs to this process and is reported on its
        // creating thread.
        let result = unsafe { (self.report)(self.session, work.as_nanos().max(1) as i64) };
        if result != 0 && !self.report_failed.swap(true, Ordering::Relaxed) {
            log::warn!("Android performance hint report failed with status {result}");
        }
    }
}

impl Drop for PerformanceHint {
    fn drop(&mut self) {
        // SAFETY: this session and library handle were created by `new`.
        unsafe {
            (self.close)(self.session);
            libc::dlclose(self.library);
        }
    }
}
