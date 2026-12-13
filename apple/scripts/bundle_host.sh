#!/usr/bin/env bash
# Build the Rust MoltenVK play host and install it next to the Swift app
# (or into a built .app). Mirrors shipping libapricotnative inside the APK.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

PROFILE="${PROFILE:-release}"
HOST_NAME="apricot-native-host"

echo "Building pocket-native ($PROFILE) for macOS…"
if [[ "$PROFILE" == "release" ]]; then
  cargo build --release -p pocket-native
  BIN="$ROOT/target/release/pocket-native"
else
  cargo build -p pocket-native
  BIN="$ROOT/target/debug/pocket-native"
fi

if [[ ! -x "$BIN" ]]; then
  echo "error: expected executable at $BIN" >&2
  exit 1
fi

DEST_DIR="${1:-}"
if [[ -z "$DEST_DIR" ]]; then
  # Default: copy beside Sources for PlayHostLocator + Xcode Copy Files.
  DEST_DIR="$ROOT/apple/ApricotNative/Resources/Host"
fi
mkdir -p "$DEST_DIR"
cp -f "$BIN" "$DEST_DIR/$HOST_NAME"
chmod +x "$DEST_DIR/$HOST_NAME"
echo "Installed $DEST_DIR/$HOST_NAME"

# Optional: if an .app path is passed as second arg, also install into MacOS/.
if [[ "${2:-}" == *.app ]]; then
  APP_MACOS="$2/Contents/MacOS"
  mkdir -p "$APP_MACOS"
  cp -f "$DEST_DIR/$HOST_NAME" "$APP_MACOS/$HOST_NAME"
  chmod +x "$APP_MACOS/$HOST_NAME"
  echo "Also installed $APP_MACOS/$HOST_NAME"
fi
