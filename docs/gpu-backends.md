# GPU rendering

The normal Android build uses OpenGL ES 3.1 through `zakuro-gpu`. An
experimental Vulkan APK can be built separately with:

```sh
LLVM_ZIP=build/llvm/llvm-18.1.8-android.zip \
  scripts/android/build.sh --vulkan --test
```

The build requires Docker or Podman and the matching Android LLVM archive.
The test APK is written under `build/android-vulkan/`; it installs alongside
the normal app. Omit `--test` to build a release-signed APK with the usual
`KEYSTORE` and `KEYSTORE_PASS` environment variables. `--out DIR` selects a
different output directory.

Vulkan is a build-time opt-in, not an in-app setting; GLES remains the default.
This initial Vulkan path is experimental and currently presents through the
main Android surface only. It reads screen pixels back to the CPU before
presentation, so it may be slower than GLES, and it has no automatic GLES
fallback if Vulkan initialization or presentation fails. It has not been
verified on a physical Android device.

The in-game **Advanced > Renderer** option is separate. It switches PICA
drawing between software and the active host GPU renderer; it does not select
between graphics APIs.
