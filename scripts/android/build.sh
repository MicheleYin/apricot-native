#!/bin/bash
# build.sh [--out dir] [--test] [--vulkan]:
# builds Apricot Native's Android app, apricot-native.apk in the output
# directory (build/ by default), inside a container (podman or docker).
# --vulkan includes the experimental renderer beside GLES and enables its
# in-game selector; --test makes
# com.micheleyin.apricotnative.test,
# signed with a test key, which installs beside the real app. The real app is
# signed with the keystore in KEYSTORE (its password in KEYSTORE_PASS), kept
# by whoever releases it. LLVM_ZIP names the compiler the app builds games
# with, llvm-<version>-android.zip from kit/build-llvm.sh, packed in it.
set -euo pipefail

repo="$(cd "$(dirname "$0")/../.." && pwd)"
out="$repo/build" test=0 android_vulkan=0 out_explicit=0
while [ $# -gt 0 ]; do
    case "$1" in
        --out) out="$(realpath -m "$2")"; out_explicit=1; shift 2 ;;
        --test) test=1; shift ;;
        --vulkan) android_vulkan=1; shift ;;
        -h|--help) sed -n '2,11p' "$0"; exit 0 ;;
        *) echo "unknown option $1"; exit 2 ;;
    esac
done
if [ "$android_vulkan" = 1 ] && [ "$out_explicit" = 0 ]; then
    out="$repo/build/android-vulkan"
fi
engine=$(command -v podman || command -v docker) || { echo "the build needs podman or docker"; exit 1; }
image=pocket-native-android:amd64-$(sha256sum "$repo/scripts/android/Containerfile" | cut -c1-12)
if ! "$engine" image inspect "$image" >/dev/null 2>&1; then
    echo "== making the Android build container, once (the NDK is about 1 GB)"
    # Apt mirrors on CI can flake while the image is built; retry a few times.
    built=0
    for attempt in 1 2 3; do
        if "$engine" build --platform linux/amd64 \
                -f "$repo/scripts/android/Containerfile" -t "$image" "$repo/scripts/android"; then
            built=1
            break
        fi
        echo "== container build failed (attempt $attempt), retrying..."
        sleep $((attempt * 15))
    done
    [ "$built" = 1 ] || { echo "Android build container failed after retries"; exit 1; }
fi
mkdir -p "$out/.work-android"
llvm=$(sed -n 's/.*String LLVM = "\(.*\)";/\1/p' "$repo/scripts/android/java/com/micheleyin/apricotnative/Builder.java")
[ -n "${LLVM_ZIP:-}" ] && [ -f "$LLVM_ZIP" ] || { echo "LLVM_ZIP names llvm-$llvm-android.zip, which kit/build-llvm.sh android makes"; exit 2; }
[ "$(basename "$LLVM_ZIP")" = "llvm-$llvm-android.zip" ] || { echo "LLVM_ZIP must be named llvm-$llvm-android.zip for Builder.java version $llvm"; exit 2; }
cp "$LLVM_ZIP" "$out/.work-android/llvm-$llvm-android.zip"
user=(--user "$(id -u):$(id -g)")
[ "$(basename "$engine")" = podman ] && user=(--userns=keep-id)
mounts=(-v "$repo:/src:ro" -v "$out/.work-android:/work" -v "$out:/out")
if [ $test = 1 ]; then
    args=(/out/apricot-native-test.apk /work/test.keystore com.micheleyin.apricotnative.test)
else
    [ -n "${KEYSTORE:-}" ] && [ -f "$KEYSTORE" ] || { echo "KEYSTORE names the release keystore; --test builds without it"; exit 2; }
    mounts+=(-v "$(dirname "$(realpath "$KEYSTORE")"):/keys")
    args=(/out/apricot-native.apk "/keys/$(basename "$KEYSTORE")")
fi
"$engine" run --platform linux/amd64 --rm "${user[@]}" "${mounts[@]}" \
    -e CARGO_HOME=/work/cargo -e CARGO_TARGET_DIR=/work/target -e HOME=/work \
    -e ANDROID_VULKAN="$android_vulkan" \
    -e KEYSTORE_PASS="${KEYSTORE_PASS:-android}" "$image" bash /src/scripts/android/inside.sh "${args[@]}"
echo "== $out/$(basename "${args[0]}")"
