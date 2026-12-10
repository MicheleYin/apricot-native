# GPU rendering

The normal Android build uses OpenGL ES 3.1 through `zakuro-gpu`. Build a test
APK with both the GLES and experimental Vulkan engine libraries using:

```sh
LLVM_ZIP=build/llvm/llvm-18.1.8-android.zip \
  scripts/android/build.sh --vulkan --test
```

The build requires Docker or Podman and the matching Android LLVM archive.
The test APK is written under `build/android-vulkan/`; it installs alongside
the normal app. While a game is paused, open **Graphics backend**, choose
**Vulkan (experimental)**, and restart to apply it. The choice is saved per
game; GLES remains the default. Omit `--test` to build a release-signed APK
with the usual `KEYSTORE` and `KEYSTORE_PASS` environment variables. Pass
`--out DIR` to select a different output directory.
The menu entry is hidden in builds made without `--vulkan`, because those
APKs do not contain the Vulkan engine library.

Including Vulkan is a build-time opt-in; choosing between the included
renderers is an in-game setting that takes effect after restart. The Vulkan
path is experimental and currently presents through the main Android surface
only. It reads screen pixels back to the CPU before presentation, so it may
be slower than GLES, and it has no automatic GLES fallback if Vulkan
initialization or presentation fails. It has not been verified on a physical
Android device.

The in-game **Advanced > Renderer** option is separate. It switches PICA
drawing between software and the active host GPU renderer; it does not select
between graphics APIs.
