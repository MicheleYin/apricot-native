#!/bin/bash
# build_angle.sh: build Apricot's patched Android ANGLE libraries from an
# already synced standalone ANGLE checkout. Run on Linux with depot_tools.
set -euo pipefail

repo="$(cd "$(dirname "$0")/../.." && pwd)"
angle_src="${ANGLE_SOURCE:-}"
[ -n "$angle_src" ] || { echo "set ANGLE_SOURCE to a synced ANGLE checkout"; exit 2; }
[ -f "$angle_src/src/common/vulkan/libvulkan_loader.cpp" ] || {
    echo "ANGLE_SOURCE is not an ANGLE checkout"
    exit 2
}
[ "$(uname -s)" = Linux ] || { echo "ANGLE Android libraries must be built on Linux"; exit 2; }
command -v gn >/dev/null || { echo "gn is required; add depot_tools to PATH"; exit 2; }
command -v autoninja >/dev/null || { echo "autoninja is required; add depot_tools to PATH"; exit 2; }

patch="$repo/scripts/android/angle/angle-custom-vulkan-loader.patch"
if git -C "$angle_src" apply --reverse --check "$patch" >/dev/null 2>&1; then
    echo "ANGLE custom-driver loader patch is already applied"
else
    git -C "$angle_src" apply --check "$patch"
    git -C "$angle_src" apply "$patch"
fi

out="${ANGLE_OUT:-$angle_src/src/out/Apricot}"
libs="${ANGLE_LIB_DIR:-$repo/build/angle/arm64-v8a}"
mkdir -p "$libs"
cd "$angle_src/src"
gn gen "$out" --args='target_os="android" target_cpu="arm64" arm_control_flow_integrity="none" is_component_build=false is_debug=false angle_enable_vulkan=true angle_libs_suffix="_apricot"'
autoninja -C "$out" libEGL libGLESv2

for library in libEGL_apricot.so libGLESv2_apricot.so; do
    built="$(find "$out" -type f -name "$library" -print -quit)"
    [ -n "$built" ] || { echo "ANGLE build did not produce $library"; exit 1; }
    cp "$built" "$libs/$library"
done
cp "$angle_src/LICENSE" "$libs/ANGLE_LICENSE.txt"
echo "ANGLE Android libraries ready in $libs"
