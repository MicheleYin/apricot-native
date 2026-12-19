# GPU rendering

The normal Android build uses OpenGL ES 3.1 through `zakuro-gpu`. Build a test
APK with both the GLES and Vulkan engine libraries using:

```sh
LLVM_ZIP=build/llvm/llvm-18.1.8-android.zip \
  scripts/android/build.sh --vulkan --test
```

The build requires Docker or Podman and the matching Android LLVM archive.
The test APK is written under `build/android-vulkan/`; it installs alongside
the normal app. Vulkan is available in **Settings > Performance > Graphics backend** as the
global default and in **Game settings > Graphics backend** as a per-game
override. The per-game **Default (global)** choice follows the global setting.
Changes apply the next time a game starts. Automatic selects OpenGL ES unless
a game explicitly overrides it. The in-game pause menu offers the same
per-game GLES/Vulkan switch.

The Vulkan build includes Turnip/Mesa custom-driver support. In **Settings >
Performance > Vulkan driver**, choose the system driver or import a compatible
driver ZIP. The ZIP must contain a root `meta.json` with `libraryName`, `name`,
and optionally `driverVersion`, plus the named `.so` library. Drivers are
installed in app-private storage; import rejects archive paths outside the
installation folder and archives larger than 512 MiB after extraction. Driver
selection takes effect the next time a Vulkan game starts.

Vulkan presentation supports the primary and Android companion surfaces; the
secondary-display setting selects which 3DS screen goes to the companion
display. The swapchain prefers the identity surface transform when supported
to avoid display-driven rotation. When the hardware renderer and primary
presenter share a Vulkan device, the primary surface samples renderer-owned
screen images directly instead of reading them back to the CPU. The companion
surface is created on that same device when the display can present from it,
so a dual-screen layout can sample those images too. A screen still falls
back to readback when the renderer has no compatible GPU image, or when the
companion surface had to open a separate device. Unchanged screens with no
overlay are not presented again, except for a refresh every sixth frame.
Initialization and
presentation failures are reported but do not switch automatically to GLES.
Validate performance and custom-driver behavior on the target device before
relying on them.

Translated Vulkan programs are cached per title alongside the driver pipeline
cache. The versioned cache stores generated source and SPIR-V, is capped at
64 MiB per title, and is invalidated when its format/translation version
changes. Cache hits are logged under `zakuro_gpu::programs`. On Android,
`../android/src/lib.rs` sets `XDG_CACHE_HOME` to the app's selected shader-data
directory (or its internal cache directory), matching the GLES program-cache
location; Vulkan uses that same setting.
Vulkan swapchain presents are dispatched on a bounded worker thread on Android
by default. Set `ZAKURO_ASYNC_PRESENT=0` in the game's `data/env.txt` to disable
it there; the launcher applies that file before renderer initialization.
Elsewhere it remains opt-in with `ZAKURO_ASYNC_PRESENT=1`. Queue access is
serialized with renderer submissions, and queued presents are drained before
swapchain recreation or teardown. Compare it against the synchronous path on
each target device; performance gains have not been established.

Omit `--test` to build a release-signed APK with the usual `KEYSTORE` and
`KEYSTORE_PASS` environment variables. Pass `--out DIR` to select a different
output directory. The Vulkan controls are hidden in builds made without
`--vulkan`, because those APKs do not contain the Vulkan engine or driver
helpers.

The in-game **Advanced > Renderer** option is separate. It switches PICA
drawing between software and the active host GPU renderer; it does not select
between graphics APIs.

Before a GLES display transfer reaches the bottom screen, its source range is
synchronized through the GPU memory-coherence path. The transfer still runs
on the GPU; this avoids stale GLES source contents on affected devices.

## macOS Vulkan performance

The experimental macOS frontend uses Vulkan through MoltenVK. GPU command
submission runs on its own thread unless `ZAKURO_SYNC_GPU` is set, matching
the handheld loop, so the CPU can continue while the previous draws finish.
Set
`ZAKURO_PERF=1` when launching it to log five-second summaries of frame rate,
average and 95th-percentile frame work, event handling, emulation, CPU screen
readback time and bandwidth, and Vulkan presentation CPU time. The log also
counts frames over the 16.67 ms budget and frames using shared GPU images
directly. For example:

```sh
ZAKURO_PERF=1 cargo run -p pocket-native --release -- path/to/game.3ds
```

For an uncapped throughput check, run:

```sh
ZAKURO_FPS_CAP=0 ZAKURO_PERF=1 ZAKURO_PERF_SECONDS=20 \
  cargo run -p pocket-native --release -- path/to/game.3ds
```

For a bounded run, add `ZAKURO_PERF_SECONDS=35`. `ZAKURO_GPU_TIMES=1`
enables the renderer's GPU-side work breakdown; it adds query overhead, so set
it for both sides of an A/B comparison (or neither).
`ZAKURO_FPS_CAP=0` disables the macOS loop's frame pacing and prefers an
immediate (non-vsync) Vulkan present mode when supported; set
`ZAKURO_PERF=1` as well to report throughput in console-speed multiples
(60 emulated frames per second is 1x). This intentionally runs the game and
audio generation faster than real time; audio is not a valid quality measure
in this mode. Window and input events are polled at 60 Hz while emulation
continues between polls. A `ZAKURO_PRESENT_MODE` override still takes
precedence.
Positive `ZAKURO_FPS_CAP` values set a custom frame cap, and the default
remains 60 FPS.
To compare dynamic blend state against static pipeline state, add
`ZAKURO_STATIC_BLEND=1` to the static-state run; startup logs report which
dynamic state features were actually enabled.
For other A/Bs, `ZAKURO_COPY_SCREENS=1` forces screen copies instead of shared
GPU images, and `ZAKURO_PRESENT_MODE=fifo|immediate` selects the swapchain mode
(`immediate` may tear). Compare frame work and GPU timings as well as FPS.
Compare asynchronous presentation with `ZAKURO_ASYNC_PRESENT=1`; leave it
unset for the synchronous baseline. Warm the title first when measuring the
shader cache, then compare cold and warm runs separately: shader hits appear in
the `zakuro_gpu::programs` debug logs.
The macOS direct-Vulkan path skips unchanged screen frames and forces a
refresh every sixth emulated frame for titles that write screen buffers on
the CPU; the performance summary reports how many presents were skipped.

`present CPU` includes CPU-side waits and Vulkan calls; it is not GPU execution
time. Compare it with the emulation and readback columns to locate likely
bottlenecks before profiling the corresponding CPU or GPU work in Instruments.
