#!/bin/bash
# inside.sh <out.apk> <keystore> [package]: the Android app, built in the
# container: /src the repository, read only, /work the scratch space kept
# between builds.
set -euo pipefail
out="$1" keystore="$2" package="${3:-com.micheleyin.apricotnative}"
cd /src
features=()
if [ "${ANDROID_VULKAN:-0}" = 1 ]; then
    features+=(--features pocket-native-android/android-vulkan)
fi
cargo build --release --locked --target aarch64-linux-android -p pocket-native-android "${features[@]}"
"$NDK_BIN/llvm-strip" -o /work/libapricotnative.so "$CARGO_TARGET_DIR/aarch64-linux-android/release/libapricotnative.so"
# the titles: profiles, and the overrides and shader lists a game built
# on the phone takes
rm -rf /work/assets && mkdir -p /work/assets
cp -r titles /work/assets/
# the licenses, as the kit puts them beside the program
python3 tools/third_party.py /work/assets/THIRD_PARTY_LICENSES.txt pocket-native-android aarch64-linux-android >/dev/null
cp LICENSE CREDITS.md assets/fonts/OFL.txt /work/assets/
# the compiler a game is built with on the phone
llvm_version=$(sed -n 's/.*String LLVM = "\(.*\)";/\1/p' scripts/android/java/com/micheleyin/apricotnative/Builder.java)
llvm_archive="/work/llvm-$llvm_version-android.zip"
[ -f "$llvm_archive" ] || { echo "missing $llvm_archive"; exit 1; }
cp "$llvm_archive" /work/assets/
sha256sum "$llvm_archive" | cut -d ' ' -f1 > "/work/assets/llvm-$llvm_version-android.sha256"
label="Apricot Native"
[ "$package" = com.micheleyin.apricotnative ] || label="Apricot Native (test)"
bash scripts/android/make_apk.sh "$package" "$label" /work/libapricotnative.so /work/assets "$out" "$keystore"
