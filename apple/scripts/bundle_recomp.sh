#!/usr/bin/env bash
# Build the recomp3ds crate (binary name: 3dsrecomp) and install it next to
# the Swift app Host helpers.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

PROFILE="${PROFILE:-release}"
# Cargo package is recomp3ds; [[bin]] name is 3dsrecomp.
NAME="3dsrecomp"

echo "Building recomp3ds / $NAME ($PROFILE) for macOS…"
if [[ "$PROFILE" == "release" ]]; then
  cargo build --release -p recomp3ds --bin 3dsrecomp
  BIN="$ROOT/target/release/$NAME"
else
  cargo build -p recomp3ds --bin 3dsrecomp
  BIN="$ROOT/target/debug/$NAME"
fi

if [[ ! -x "$BIN" ]]; then
  echo "error: expected executable at $BIN" >&2
  exit 1
fi

DEST_DIR="${1:-$ROOT/apple/ApricotNative/Resources/Host}"
mkdir -p "$DEST_DIR"
cp -f "$BIN" "$DEST_DIR/$NAME"
chmod +x "$DEST_DIR/$NAME"
echo "Installed $DEST_DIR/$NAME"

if [[ "${2:-}" == *.app ]]; then
  APP_MACOS="$2/Contents/MacOS"
  mkdir -p "$APP_MACOS"
  cp -f "$DEST_DIR/$NAME" "$APP_MACOS/$NAME"
  chmod +x "$APP_MACOS/$NAME"
  echo "Also installed $APP_MACOS/$NAME"
fi
