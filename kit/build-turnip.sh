#!/bin/bash
# kit/build-turnip.sh <dir>: Turnip, Mesa's Vulkan driver for Adreno, for
# the Android app to load in place of the phone's own through
# libadrenotools. Mesa is cloned at its pinned commit into the dir, meson,
# newer than distributions have it, downloaded once and checked, the NDK
# comes from the Android build image. Needs git, cmake, ninja, bison, flex,
# glslangValidator and python3 with mako and yaml. Leaves in <dir>/out
# apricot-native-turnip-26.3.2.zip, the driver as adrenotools' driver
# managers read it.
set -euo pipefail
dir="$(realpath -m "${1:?usage: kit/build-turnip.sh <dir>}")"
repo="$(cd "$(dirname "$0")/.." && pwd)"
jobs=${JOBS:-$(nproc)}
mesa=26.3.2
mesa_commit=959338a325b2ef29977b68cd67fd34df39a97093
meson_version=1.12.1
mkdir -p "$dir/dl" "$dir/src" "$dir/out"

get() {
    [ -f "$dir/dl/$1" ] || { curl -fSL "$2" -o "$dir/dl/$1.part" && mv "$dir/dl/$1.part" "$dir/dl/$1"; }
    echo "$3  $dir/dl/$1" | sha256sum -c --quiet - || { rm -f "$dir/dl/$1"; echo "$1 isn't the file it should be"; exit 1; }
}
get "meson-$meson_version.tar.gz" "https://files.pythonhosted.org/packages/f9/c9/8c9983f4f3d9c4e22fd76bcf8cd053e4472aefae45fd044669b6daa34b53/meson-$meson_version.tar.gz" ab0a6ca09f8ef70c564c8241fb5a23957886a0b53fb58412b5e07eaf07dba743
[ -d "$dir/meson-$meson_version" ] || tar -xzf "$dir/dl/meson-$meson_version.tar.gz" -C "$dir"
meson=(python3 "$dir/meson-$meson_version/meson.py")

[ -d "$dir/src/mesa" ] || git clone -q --depth 1 --branch "mesa-$mesa" https://gitlab.freedesktop.org/mesa/mesa.git "$dir/src/mesa"
[ "$(git -C "$dir/src/mesa" rev-parse HEAD)" = "$mesa_commit" ] || { echo "mesa isn't at $mesa_commit"; exit 1; }

ndk=${ANDROID_NDK:-${ANDROID_NDK_HOME:-$dir/ndk}}
if [ ! -d "$ndk" ]; then
    engine=$(command -v podman || command -v docker)
    image=apricot-native-android:$(sha256sum "$repo/scripts/android/Containerfile" | cut -c1-12)
    "$engine" image exists "$image" 2>/dev/null || "$engine" build -t "$image" -f "$repo/scripts/android/Containerfile" "$repo/scripts/android"
    box=$("$engine" create "$image")
    "$engine" cp "$box:/opt/ndk" "$ndk.part" && "$engine" rm "$box" >/dev/null && mv "$ndk.part" "$ndk"
fi
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"

# Android 11, as the app, the C++ library inside the driver, as Mesa's own
# Android instructions have it
cat > "$dir/android-aarch64.ini" <<END
[binaries]
ar = '$bin/llvm-ar'
c = ['$bin/aarch64-linux-android30-clang']
cpp = ['$bin/aarch64-linux-android30-clang++', '-fno-exceptions', '-fno-unwind-tables', '-fno-asynchronous-unwind-tables', '--start-no-unused-arguments', '-static-libstdc++', '--end-no-unused-arguments']
c_ld = 'lld'
cpp_ld = 'lld'
strip = '$bin/llvm-strip'
pkg-config = ['/bin/false']

[host_machine]
system = 'android'
cpu_family = 'aarch64'
cpu = 'armv8'
endian = 'little'
END
# KGSL, the kernel driver the phones have; every extension the driver has,
# not only those Android lists, as emulators build it; no LTO, which Mesa
# refuses; and nothing fetched on the side
reconfigure=()
[ -f "$dir/build-mesa/build.ninja" ] && reconfigure=(--reconfigure)
"${meson[@]}" setup "${reconfigure[@]}" "$dir/build-mesa" "$dir/src/mesa" --cross-file "$dir/android-aarch64.ini" --wrap-mode=nodownload \
    -Dbuildtype=release -Dplatforms=android -Dplatform-sdk-version=30 -Dandroid-stub=true -Dandroid-libbacktrace=disabled -Dandroid-strict=false \
    -Degl=disabled -Dgallium-drivers= -Dvulkan-drivers=freedreno -Dfreedreno-kmds=kgsl -Dxmlconfig=disabled -Dzstd=disabled >/dev/null
ninja -C "$dir/build-mesa" -j "$jobs" src/freedreno/vulkan/libvulkan_freedreno.so

pkg="$dir/pkg"
rm -rf "${pkg:?}" && mkdir -p "$pkg"
"$bin/llvm-strip" --strip-all -o "$pkg/libvulkan_freedreno.so" "$dir/build-mesa/src/freedreno/vulkan/libvulkan_freedreno.so"
cat > "$pkg/meta.json" <<END
{
  "schemaVersion": 1,
  "name": "Turnip (Apricot Native)",
  "description": "Mesa's open-source Vulkan driver for Adreno GPUs, KGSL, built from mesa-$mesa",
  "author": "Mesa contributors, built for Apricot Native",
  "packageVersion": "1",
  "vendor": "Mesa",
  "driverVersion": "$mesa",
  "minApi": 30,
  "libraryName": "libvulkan_freedreno.so"
}
END
touch -d @315619200 "$pkg"/*
zip="$dir/out/apricot-native-turnip-$mesa.zip"
rm -f "$zip"
(cd "$pkg" && TZ=UTC zip -q -X -9 "$zip" meta.json libvulkan_freedreno.so)
cp "$dir/src/mesa/licenses/MIT" "$dir/out/LICENSE-mesa.txt"

ls -l "$pkg/libvulkan_freedreno.so" "$zip"
sha256sum "$zip"
