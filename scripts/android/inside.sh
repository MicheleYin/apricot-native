#!/bin/bash
# inside.sh <out.apk> <keystore> [package]: the Android app, built in the
# container: /src the repository, read only, /work the scratch space kept
# between builds.
set -euo pipefail
out="$1" keystore="$2" package="${3:-com.micheleyin.apricotnative}"
cd /src
cargo build --release --locked --target aarch64-linux-android -p pocket-native-android
"$NDK_BIN/llvm-strip" -o /work/libapricotnative.so "$CARGO_TARGET_DIR/aarch64-linux-android/release/libapricotnative.so"
# the titles: profiles, and the overrides and shader lists a game built
# on the phone takes
rm -rf /work/assets && mkdir -p /work/assets
cp -r titles /work/assets/
cp scripts/android/assets/controller-art.txt /work/assets/
# the licenses, as the kit puts them beside the program
python3 tools/third_party.py /work/assets/THIRD_PARTY_LICENSES.txt pocket-native-android aarch64-linux-android >/dev/null
cp LICENSE CREDITS.md assets/fonts/OFL.txt /work/assets/
libs=()
# libadrenotools loads an imported Vulkan driver. Its hooks have to be
# files in the app's native library directory, which Android extracts
# because the manifest sets extractNativeLibs. The same hooks stay in
# assets for a build that still unpacks them.
if [ -f /work/adrenotools/lib/libadrenotools.a ] && [ -f /work/adrenotools/hooks/arm64-v8a/libmain_hook.so ]; then
    mkdir -p /work/assets/adrenotools
    cp /work/adrenotools/hooks/arm64-v8a/libhook_impl.so /work/adrenotools/hooks/arm64-v8a/libmain_hook.so /work/assets/adrenotools/
    printf '{ global: adrenotools_*; local: *; };\n' > /work/adrenotools.map
    "$NDK_BIN/aarch64-linux-android${ANDROID_API}-clang++" -shared -o /work/libadrenotools.so -Wl,-soname,libadrenotools.so \
        -Wl,--version-script,/work/adrenotools.map -Wl,--gc-sections -Wl,-u,adrenotools_open_libvulkan \
        /work/adrenotools/lib/libadrenotools.a /work/adrenotools/lib/liblinkernsbypass.a -static-libstdc++ -landroid -ldl -llog
    "$NDK_BIN/llvm-strip" --strip-unneeded /work/libadrenotools.so
    libs=(/work/libadrenotools.so /work/adrenotools/hooks/arm64-v8a/libhook_impl.so /work/adrenotools/hooks/arm64-v8a/libmain_hook.so)
    printf '\n' >> /work/assets/THIRD_PARTY_LICENSES.txt
    cat scripts/android/adrenotools-license.txt >> /work/assets/THIRD_PARTY_LICENSES.txt
    if [ -f /work/turnip.zip ]; then
        mkdir -p /work/assets/drivers/turnip
        unzip -q -o /work/turnip.zip meta.json libvulkan_freedreno.so -d /work/assets/drivers/turnip
    fi
fi
# the compiler a game is built with on the phone
llvm_version=$(sed -n 's/.*String LLVM = "\(.*\)";/\1/p' scripts/android/java/com/micheleyin/apricotnative/Builder.java)
llvm_archive="/work/llvm-$llvm_version-android.zip"
[ -f "$llvm_archive" ] || { echo "missing $llvm_archive"; exit 1; }
cp "$llvm_archive" /work/assets/
sha256sum "$llvm_archive" | cut -d ' ' -f1 > "/work/assets/llvm-$llvm_version-android.sha256"
label="Apricot Native"
[ "$package" = com.micheleyin.apricotnative ] || label="Apricot Native (test)"
bash scripts/android/make_apk.sh "$package" "$label" /work/libapricotnative.so /work/assets "$out" "$keystore" "${libs[@]}"
