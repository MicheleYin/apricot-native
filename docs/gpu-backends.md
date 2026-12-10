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
screen images directly instead of reading them back to the CPU. Frames without
a compatible GPU image fall back to readback; the companion presenter also
uses readback because it owns a separate Vulkan device. Initialization and
presentation failures are reported but do not switch automatically to GLES.
Validate performance and custom-driver behavior on the target device before
relying on them.

Omit `--test` to build a release-signed APK with the usual `KEYSTORE` and
`KEYSTORE_PASS` environment variables. Pass `--out DIR` to select a different
output directory. The Vulkan controls are hidden in builds made without
`--vulkan`, because those APKs do not contain the Vulkan engine or driver
helpers.

The in-game **Advanced > Renderer** option is separate. It switches PICA
drawing between software and the active host GPU renderer; it does not select
between graphics APIs.
