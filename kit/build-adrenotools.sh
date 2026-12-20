#!/bin/bash
# kit/build-adrenotools.sh <dir>: libadrenotools and the hooks an imported
# Vulkan driver loads through, for the Android app. libadrenotools is
# cloned at a pinned commit into the dir. Needs git, cmake, and a C++
# compiler; ninja is used when it is installed. The NDK comes from
# ANDROID_NDK, ANDROID_NDK_HOME, or the Android build image. Leaves in
# <dir>/out/libadrenotools: lib/libadrenotools.a, lib/liblinkernsbypass.a,
# include/, and hooks/arm64-v8a/libhook_impl.so and libmain_hook.so.
set -euo pipefail
dir="$(realpath -m "${1:?usage: kit/build-adrenotools.sh <dir>}")"
repo="$(cd "$(dirname "$0")/.." && pwd)"
jobs=${JOBS:-$(nproc)}
tools_commit=8fae8ce254dfc1344527e05301e43f37dea2df80
mkdir -p "$dir/src" "$dir/out"

if [ ! -d "$dir/src/libadrenotools" ]; then
    git init -q "$dir/src/libadrenotools"
    git -C "$dir/src/libadrenotools" fetch -q --depth 1 https://github.com/bylaws/libadrenotools.git "$tools_commit"
    git -C "$dir/src/libadrenotools" checkout -q FETCH_HEAD
    git -C "$dir/src/libadrenotools" submodule --quiet update --init --depth 1
fi
[ "$(git -C "$dir/src/libadrenotools" rev-parse HEAD)" = "$tools_commit" ] || {
    echo "libadrenotools isn't at $tools_commit"
    exit 1
}

ndk=${ANDROID_NDK:-${ANDROID_NDK_HOME:-}}
if [ -z "$ndk" ] || [ ! -d "$ndk" ]; then
    ndk="$dir/ndk"
fi
if [ ! -d "$ndk" ]; then
    engine=$(command -v podman || command -v docker)
    image=pocket-native-android:$(sha256sum "$repo/scripts/android/Containerfile" | cut -c1-12)
    "$engine" image exists "$image" 2>/dev/null || "$engine" build -t "$image" -f "$repo/scripts/android/Containerfile" "$repo/scripts/android"
    box=$("$engine" create "$image")
    "$engine" cp "$box:/opt/ndk" "$ndk.part" && "$engine" rm "$box" >/dev/null && mv "$ndk.part" "$ndk"
fi
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
[ -x "$bin/llvm-strip" ] || { echo "the NDK at $ndk has no llvm-strip"; exit 1; }

generator=(-G "Unix Makefiles")
build=(cmake --build "$dir/build-adrenotools" -j "$jobs")
if command -v ninja >/dev/null; then
    generator=(-G Ninja)
fi
cmake "${generator[@]}" -S "$dir/src/libadrenotools" -B "$dir/build-adrenotools" \
    -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-30 -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release >/dev/null
"${build[@]}"

tools="$dir/out/libadrenotools"
rm -rf "${tools:?}" && mkdir -p "$tools/lib" "$tools/include/adrenotools" "$tools/hooks/arm64-v8a"
cp "$dir/build-adrenotools/libadrenotools.a" "$dir/build-adrenotools/lib/linkernsbypass/liblinkernsbypass.a" "$tools/lib/"
cp "$dir/src/libadrenotools/include/adrenotools/"{driver,priv,bcenabler}.h "$tools/include/adrenotools/"
for hook in libhook_impl.so libmain_hook.so; do
    "$bin/llvm-strip" --strip-unneeded -o "$tools/hooks/arm64-v8a/$hook" "$dir/build-adrenotools/src/hook/$hook"
done
cp "$dir/src/libadrenotools/LICENSE" "$tools/LICENSE-libadrenotools.txt"
cp "$dir/src/libadrenotools/lib/linkernsbypass/LICENSE" "$tools/LICENSE-linkernsbypass.txt"

ls -l "$tools/lib/"* "$tools/hooks/arm64-v8a/"*
