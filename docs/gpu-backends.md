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

On Android with Vulkan selected, the Vulkan PICA renderer is enabled when the advanced **Renderer** choice selects GPU rendering. Each GPU job waits for dirty surfaces to be written back to guest memory before the CPU resumes. To keep that synchronization safe, GPU jobs run synchronously, and the asynchronous DSP and secondary-core threads are not started while Vulkan PICA rendering is active. This trades throughput for guest-memory correctness; GLES keeps its existing renderer selection.

## Android surface lifecycle

The Android host registers the primary `ANativeWindow` and the optional companion-display window, forwards size changes, and unregisters each surface before releasing its native-window reference. Zakuro owns the Vulkan swapchains and presents the CPU-produced screen buffers using Apricot's existing screen layout and overlays. The presenter prefers an identity surface transform when supported to avoid rotating the rendered layout; it logs when the surface only supports a non-identity transform. The Android package extracts its native libraries so libadrenotools can locate the hook libraries in the app's native-library directory.

## Remaining Vulkan work

1. Validate primary/companion presentation, custom Turnip loading, lifecycle recreation, overlays, and fallback on physical Android devices. No device validation has been completed yet.

## Refresh upstream Vulkan sources

```bash
scripts/sync_zakuro_gpu_standard.sh v0.2.33
cargo check -p zakuro-gpu-standard --features "vulkan,opengl,jit"
cargo check -p zakuro-core   # still GLES
```

See `engine/gpu-standard/README.md` and `UPSTREAM.toml`.
