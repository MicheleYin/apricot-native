# GPU backends and custom drivers

Apricot Native draws 3DS games through Zakuro. Two GPU crates live in this tree:

| Crate | Role |
| --- | --- |
| `zakuro-gpu` (`engine/gpu`) | Android / handheld **OpenGL ES 3.1** (`gles`) renderer and presenter |
| `zakuro-gpu-standard` (`engine/gpu-standard`) | Zakuro **Vulkan** renderer and presenter; Android Vulkan currently uses its presenter |

## Settings › Performance

| Row | Values | Effect today |
| --- | --- | --- |
| **GPU backend** | Auto · OpenGL ES · Vulkan | Stored in `settings.toml` as `gpu_backend`. Auto → GLES on Android. Vulkan uses Zakuro swapchains for the primary and optional companion Android surfaces; initialization failures fall back to GLES. |
| **GPU driver** | System · installed Turnip/Mesa zips | Stored in launcher prefs (`gpu_driver`) and passed as `ZAKURO_VK_DRIVER`. Android custom ICDs load through libadrenotools before Zakuro creates its first Vulkan instance; a load failure is logged and falls back to the system Vulkan loader. |
| **Install GPU driver…** | Zip with `meta.json` + `libraryName` `.so` | Installs under `files/gpu_drivers/<id>/` and selects Vulkan. Drivers must remain in app-private storage, not shared storage. |
| **Remove picked GPU driver** | Deletes the app’s copy | Falls back to System. |

On Android with Vulkan selected, the Vulkan PICA renderer is enabled when the advanced **Renderer** choice selects GPU rendering. On Linux/Android, GPU jobs run on a worker and no longer read dirty surfaces back after every job. Fastmem pages overlapping GPU-written surfaces are protected, including mapped aliases; when the CPU touches a protected page, the worker writes back the relevant surface before the access resumes. Ordinary bus and direct physical-memory accesses use the same synchronization path. GPU completion and interrupt ordering are preserved. If guarded-page setup or the worker is unavailable, the renderer falls back to synchronous full-surface flushes. Async DSP remains disabled while Vulkan PICA rendering is active.

Vulkan color-surface readback copies only the dirty row span into the staging buffer; depth readback remains full-surface. This reduces color transfer volume without changing the synchronous guest-memory visibility guarantee.

## Diagnosing Vulkan performance

The frontend's periodic `speed` log (every 300 frames) reports thread CPU use, GPU wait time, and device GPU load/frequency when Android exposes those metrics. Vulkan worker mode also reports `Vulkan async N jobs: record X ms, GPU wait Y ms; demand sync Z: W ms, A targeted + B guard-failure full-flush fallbacks`. `record` measures CPU-side GPU job work, `GPU wait` measures time the worker waits for submitted Vulkan work, and `demand sync` counts CPU accesses that required surface readback. The two fallback counts distinguish a failed targeted sync from guarded-page setup failure. The `Vulkan sync ...` row remains for synchronous fallback mode and reports dirty surfaces and estimated bytes. Compare these with the `GPU ...%` device-load metric and the same scene under GLES to distinguish CPU job overhead, required readbacks, GPU waiting, and GPU saturation. Vulkan's deeper GPU batch breakdown can be enabled with `ZAKURO_GPU_TIMES=1` when that environment variable is available to the process.

## Android surface lifecycle

The Android host registers the primary `ANativeWindow` and the optional companion-display window, forwards size changes, and unregisters each surface before releasing its native-window reference. Zakuro owns the Vulkan swapchains and presents the CPU-produced screen buffers using Apricot's existing screen layout and overlays. A `SUBOPTIMAL` acquire or present remains usable; the presenter recreates only after a resize or `OUT_OF_DATE` result, avoiding a recreate-and-drop loop on drivers that keep reporting `SUBOPTIMAL`. The presenter prefers an identity surface transform when supported to avoid rotating the rendered layout; it logs when the surface only supports a non-identity transform. The Android package extracts its native libraries so libadrenotools can locate the hook libraries in the app's native-library directory.

## Remaining Vulkan work

1. Validate primary/companion presentation, custom Turnip loading, lifecycle recreation, overlays, and fallback on physical Android devices. No device validation has been completed yet.

## Refresh upstream Vulkan sources

```bash
scripts/sync_zakuro_gpu_standard.sh v0.2.33
cargo check -p zakuro-gpu-standard --features "vulkan,opengl,jit"
cargo check -p zakuro-core   # still GLES
```

See `engine/gpu-standard/README.md` and `UPSTREAM.toml`.
