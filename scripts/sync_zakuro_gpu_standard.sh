#!/usr/bin/env bash
# Refresh engine/gpu-standard from fearkov/zakuro (desktop Vulkan/OpenGL/JIT).
# Does not touch engine/gpu (Apricot GLES). Usage:
#   scripts/sync_zakuro_gpu_standard.sh [ref]
# Default ref: the tag/commit recorded below.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
REF="${1:-v0.2.33}"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
git clone --depth 1 --branch "$REF" https://github.com/fearkov/zakuro.git "$TMP/zakuro" \
  || git clone --depth 1 https://github.com/fearkov/zakuro.git "$TMP/zakuro" \
  && git -C "$TMP/zakuro" checkout "$REF"
DEST="$ROOT/engine/gpu-standard"
rm -rf "$DEST/src" "$DEST/shaders"
cp -a "$TMP/zakuro/crates/zakuro-gpu/src" "$DEST/"
cp -a "$TMP/zakuro/crates/zakuro-gpu/shaders" "$DEST/"
COMMIT="$(git -C "$TMP/zakuro" rev-parse HEAD)"
# Keep our package name and README; refresh Cargo features/deps from upstream.
python3 - <<PY
from pathlib import Path
up = Path("$TMP/zakuro/crates/zakuro-gpu/Cargo.toml").read_text()
up = up.replace('name = "zakuro-gpu"', 'name = "zakuro-gpu-standard"', 1)
Path("$DEST/Cargo.toml").write_text(up)
Path("$DEST/UPSTREAM.toml").write_text(
    "# Pin for the vendored fearkov/zakuro GPU tree in this crate.\\n"
    "# Refresh with: scripts/sync_zakuro_gpu_standard.sh [ref]\\n"
    'repo = "https://github.com/fearkov/zakuro"\\n'
    f'tag = "{("$REF")}"\\n'
    f'commit = "{("$COMMIT")}"\\n'
    'crate_path = "crates/zakuro-gpu"\\n'
    'features = ["vulkan", "opengl", "jit"]\\n'
)
print("synced zakuro-gpu-standard from", "$REF", "@", "$COMMIT")
PY
