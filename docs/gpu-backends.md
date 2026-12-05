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

On Android with Vulkan selected, the Vulkan PICA renderer is enabled when the advanced **Renderer** choice selects GPU rendering. On Linux/Android, GPU jobs run on a worker and submit batches without waiting for each batch to finish. A separate fence-completion worker tracks submitted batches in order and releases their GSP interrupts only after the corresponding fence signals; the submission worker can continue queueing later batches meanwhile. When no guest thread is runnable, the scheduler can wake for the first fence-completed interrupt instead of draining the entire pending queue; explicit GPU-idle waits and dual-core synchronization still drain it. At most two panel-update jobs may be outstanding, letting presentation overlap the next update while bounding present backlog; the producer waits for a slot only when both are occupied. The GPU device, renderer, and guest memory remain serialized on the GPU worker; separate completion and protected-memory workers overlap fence waits and guest-memory requests without concurrently mutating that state. The submission worker still waits when it runs out of reusable command buffers or when guest-memory visibility requires it. Protected guest-memory accesses queue a targeted readback on the same worker before the CPU resumes. Ordinary bus and direct physical-memory accesses use the same synchronization path. If guarded-page setup or the worker is unavailable, the renderer waits for submitted work and falls back to synchronous full-surface flushes. Async DSP remains disabled while Vulkan PICA rendering is active.

Vulkan **Vertex shading** now offers Auto, CPU, and GPU. Auto preserves the device heuristic; GPU explicitly opts into translated vertex programs even on integrated GPUs, while CPU forces the reference path. If a translated vertex pipeline fails to compile after GPU shading was explicitly forced, the renderer disables GPU vertex shading for the rest of the session and uses the CPU path for future draws. The renderer logs whether CPU or GPU shading was selected and whether the choice was forced or automatic. Direct primary-screen presentation also shares the presenter's Vulkan device with the renderer and samples renderer-owned screen images without a CPU pixel readback or re-upload when the shared path is available. If it is unavailable, presentation keeps the CPU-pixel fallback. A companion Android surface uses that fallback for its selected screen because it has a separate Vulkan device.

Vulkan color-surface readback copies only the dirty row span into the staging buffer; depth readback remains full-surface. This reduces color transfer volume without changing the synchronous guest-memory visibility guarantee.

## Diagnosing Vulkan performance

The frontend's periodic `speed` log (every 300 frames) reports thread CPU use, GPU wait time, and device GPU load/frequency when Android exposes those metrics. The HUD's live FPS is measured from the game loop, not confirmed surface scanout; the log's `shown` count is successful presenter submissions, so compare it with loop FPS and present wait when diagnosing choppy output. The `present ...` row breaks that path down into GPU-worker queue delay and screen-image preparation, GLES call dispatch/worker time and panel-slot backpressure, and Vulkan call, presenter-lock, primary/companion, and low-level fence/acquire/record/submit/queue-present times. These are accumulated wall-clock times for the reporting interval; Vulkan's low-level stages are included within the primary/companion and overall call times, so do not add those nested values together. The GLES worker duration includes clear flushing and frame pacing; it is not a GPU execution timer.

Vulkan worker mode also reports `Vulkan async N jobs: record X ms wall/Y ms CPU, submit A ms wall/B ms CPU, fence wait Z ms / C completions, synchronous drains D ms / W; demand sync S: T ms, E targeted + F guard-failure full-flush fallbacks`. `record` and `submit` report both elapsed wall time and actual CPU time on the serialized Vulkan worker; a large wall/CPU gap indicates the worker is blocked or descheduled rather than actively recording or submitting. `fence wait` measures time the separate completion worker waits for batches; that fence-wait time does not itself block submission. `C completions` counts tracked completion requests, while `synchronous drains` and `W` count and time waits retained for guarded-memory fallback. `demand sync` counts CPU accesses that required surface readback. The two fallback counts distinguish a failed targeted sync from guarded-page setup failure. The `Vulkan sync ...` row remains for synchronous fallback mode and reports dirty surfaces and estimated bytes. Compare these with the `GPU ...%` device-load metric and the same scene under GLES to distinguish CPU job overhead, required readbacks, GPU waiting, and GPU saturation. Vulkan's deeper GPU batch breakdown can be enabled with `ZAKURO_GPU_TIMES=1`. On Android, add `ZAKURO_GPU_TIMES=1` as a line in the title's `data/env.txt`; the launcher loads these per-title environment variables before starting the game. Remove it after profiling because timestamp and pipeline-statistics queries can add overhead. Its `GPU over 600 batches` row reports hardware GPU execution time by batch category (when timestamp queries are supported), plus pipeline invocation counts when available; it also reports CPU time spent staging Vulkan vertex draws and ring-buffer bytes reserved for programs, uniforms, inputs, and indices. Vertex staging values only cover draws that take the GPU vertex path. Failed translated Vulkan pipeline creation logs include the `VkResult`, pipeline key, and compile duration, followed by a separate fallback message.

Vulkan also saves recipes for pipelines the game has used and replays them during startup on later launches. The reusable recipe list is separate from GLES program binaries and from Vulkan's driver-owned pipeline-cache blob. Vulkan cache blobs are keyed by `pipelineCacheUUID`, so a driver change rebuilds native pipelines from the saved recipes instead of reusing a blob from another driver. The first Vulkan run has no learned recipes, so previously unseen pipelines can still compile during gameplay; each run adds the successfully used pipelines for the next startup. Startup preparation can be skipped from the existing preparation screen.

## Android surface lifecycle

The Android host registers the primary `ANativeWindow` and the optional companion-display window, forwards size changes, and unregisters each surface before releasing its native-window reference. Zakuro owns the Vulkan swapchains and presents renderer-owned images directly on the shared primary device when possible, using CPU-produced pixels as a compatibility fallback and for the companion surface. Apricot's screen layout and overlays remain in the presenter. A `SUBOPTIMAL` acquire or present remains usable; the presenter recreates only after a resize or `OUT_OF_DATE` result, avoiding a recreate-and-drop loop on drivers that keep reporting `SUBOPTIMAL`. The presenter prefers an identity surface transform when supported to avoid rotating the rendered layout; it logs when the surface only supports a non-identity transform. The Android package extracts its native libraries so libadrenotools can locate the hook libraries in the app's native-library directory.

## Remaining Vulkan work

1. A system-Vulkan smoke run on the AYN Thor (Android 13, Adreno 740) confirms Vulkan PICA rendering and presentation; recent reports no longer show repeated swapchain-out-of-date errors. Per-batch fence completion and early interrupt wakeup now decouple guest scheduling from both submission and full-queue drain, but need a same-scene device run to verify performance and ordering. Validate companion-screen layout, custom Turnip loading, lifecycle recreation, overlays, fallback behavior, and performance on additional physical devices.
2. Depth buffers still use CPU nearest-neighbor scaling when the Vulkan device cannot blit the selected depth format. A GPU path must preserve D24/stencil packing and the exact guest-visible results on upload and readback.
3. PICA geometry-stage execution and triangle expansion remain CPU-side. A GPU translation needs to preserve primitive order, output limits, clipping, and the existing fallback for unsupported programs.

## Refresh upstream Vulkan sources

```bash
scripts/sync_zakuro_gpu_standard.sh v0.2.33
cargo check -p zakuro-gpu-standard --features "vulkan,opengl,jit"
cargo check -p zakuro-core   # still GLES
```

See `engine/gpu-standard/README.md` and `UPSTREAM.toml`.
