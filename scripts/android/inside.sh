#!/bin/bash
# inside.sh <out.apk> <keystore> [package]: the Android app, built in the
# container: /src the repository, read only, /work the scratch space kept
# between builds.
set -euo pipefail
out="$1" keystore="$2" package="${3:-com.micheleyin.apricotnative}" angle_lib_dir="${4:-}"
cd /src
cargo build --release --locked --target aarch64-linux-android -p pocket-native-android
"$NDK_BIN/llvm-strip" -o /work/libapricotnative.so "$CARGO_TARGET_DIR/aarch64-linux-android/release/libapricotnative.so"
cmake -S scripts/android/adrenotools -B /work/adrenotools -G Ninja \
    -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=30 -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release
cmake --build /work/adrenotools --parallel
mkdir -p /work/adrenotools-libs
for library in nxadreno hook_impl main_hook apricot_angle_vulkan; do
    "$NDK_BIN/llvm-strip" -o "/work/adrenotools-libs/lib$library.so" "/work/adrenotools/lib/lib$library.so"
done
# the titles: profiles, and the overrides and shader lists a game built
# on the phone takes
rm -rf /work/assets && mkdir -p /work/assets
cp -r titles /work/assets/
# the licenses, as the kit puts them beside the program
python3 tools/third_party.py /work/assets/THIRD_PARTY_LICENSES.txt pocket-native-android aarch64-linux-android >/dev/null
{
    printf '\n\nlibadrenotools and liblinkernsbypass (BSD-2-Clause):\n'
    cat third_party/libadrenotools/LICENSE
    printf '\n\nKGSL UAPI header (GPL-2.0 WITH Linux-syscall-note):\n'
    cat /usr/share/common-licenses/GPL-2
    printf '\n\nLinux syscall exception: the GPL does not cover user programs that use kernel services through normal system calls; such use is not a derivative work of the kernel.\n'
} >> /work/assets/THIRD_PARTY_LICENSES.txt
if [ -n "$angle_lib_dir" ]; then
    cat "$angle_lib_dir/ANGLE_LICENSE.txt" >> /work/assets/THIRD_PARTY_LICENSES.txt
fi
cp LICENSE CREDITS.md assets/fonts/OFL.txt /work/assets/
# the compiler a game is built with on the phone
llvm_version=$(sed -n 's/.*String LLVM = "\(.*\)";/\1/p' scripts/android/java/com/micheleyin/apricotnative/Builder.java)
llvm_archive="/work/llvm-$llvm_version-android.zip"
[ -f "$llvm_archive" ] || { echo "missing $llvm_archive"; exit 1; }
cp "$llvm_archive" /work/assets/
sha256sum "$llvm_archive" | cut -d ' ' -f1 > "/work/assets/llvm-$llvm_version-android.sha256"
label="Apricot Native"
[ "$package" = com.micheleyin.apricotnative ] || label="Apricot Native (test)"
bash scripts/android/make_apk.sh "$package" "$label" /work/libapricotnative.so /work/assets "$out" "$keystore" \
    /work/adrenotools-libs "$angle_lib_dir"
