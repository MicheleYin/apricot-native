# GPU backends and custom drivers

Apricot Native draws 3DS games through Zakuro. Two GPU crates live in this tree:

| Crate | Role |
| --- | --- |
| `zakuro-gpu` (`engine/gpu`) | Android / handheld path: **OpenGL ES 3.1** (`gles`) via `present_panel` / `set_window` |
| `zakuro-gpu-standard` (`engine/gpu-standard`) | Upstream fearkov/zakuro **v0.2.33**: **Vulkan**, **OpenGL**, **JIT** |

## Settings › Performance

| Row | Values | Effect today |
| --- | --- | --- |
| **GPU backend** | Auto · OpenGL ES · Vulkan | Stored in `settings.toml` as `gpu_backend`. Auto → GLES on Android. Passed to the game process as `ZAKURO_GPU_BACKEND`. Vulkan is remembered and logged; presentation still uses GLES until the Android host speaks Zakuro’s `Presenter` API. |
| **GPU driver** | System · installed Turnip/Mesa zips | Stored in launcher prefs (`gpu_driver`). Custom picks unpack under `files/gpu_drivers/<id>/`. Passed as `ZAKURO_VK_DRIVER` and `DM_VK_DRIVER` (Peanuts-compatible name) when not System. |
| **Install GPU driver…** | Zip with `meta.json` + `libraryName` `.so` | Same layout Eden / Peanuts / other Android emulators use. Installing a zip also switches the backend preference to Vulkan. |
| **Remove picked GPU driver** | Deletes the app’s copy | Falls back to System. |

In-game advanced **Renderer** (Software vs GPU) is separate: that toggles PICA draws on the CPU vs the host GPU **within** the active backend.

## Plan: load Turnip / Mesa (custom Vulkan ICDs)

Custom drivers only matter once games present through **Vulkan**. The intended path mirrors Peanuts / Banana Native:

1. **Keep GLES as the default Android presenter** until a Vulkan surface path exists (`ANativeWindow` → Vulkan swapchain via `zakuro-gpu-standard`’s `Presenter`, instead of EGL `set_window`).
2. **Before the first `vkCreateInstance`**, open the picked driver with [libadrenotools](https://github.com/bylaws/libadrenotools) (or equivalent linker-namespace hook):  
   `adrenotools_open_libvulkan(..., hookLibDir, customDriverDir, libraryName, ...)`.  
   Folder comes from `ZAKURO_VK_DRIVER` / `DM_VK_DRIVER`; `system` / unset uses `/system/lib64/libvulkan.so`.
3. **Namespace shader / pipeline caches by driver id** (folder name + `meta.json` version), so switching System ↔ Turnip does not reuse foreign binaries. GLES already keys on `GL_RENDERER` / `GL_VERSION`; Vulkan should use an explicit `cache/zakuro/vulkan/<driverId>/` tree and wipe or ignore it when the pick changes.
4. **Game process only**: load the ICD in `:game` (`Game` NativeActivity), never in the launcher UI process. Preferences are read at start (`commit()` on select).
5. **Optional later**: per-game driver override (Peanuts: Default / System / installed), readiness check that reports `driverID` / vendor, and a download list for known Turnip builds. Install-from-zip is enough for v1.
6. **Do not** vendor driver `.so` files in the APK or git; players supply zips.

Until step 1 lands, picking Vulkan or installing Turnip is safe preference plumbing: the log records the choice, GLES keeps drawing, and no custom `.so` is `dlopen`’d.

## Refresh upstream Vulkan sources

```bash
scripts/sync_zakuro_gpu_standard.sh v0.2.33
cargo check -p zakuro-gpu-standard --features "vulkan,opengl,jit"
cargo check -p zakuro-core   # still GLES
```

See `engine/gpu-standard/README.md` and `UPSTREAM.toml`.
