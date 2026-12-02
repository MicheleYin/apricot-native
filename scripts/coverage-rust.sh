#!/usr/bin/env bash
# Workspace Rust coverage via cargo-llvm-cov (LCOV + Cobertura XML + HTML).
# Requires: rustup component llvm-tools-preview, cargo-llvm-cov on PATH.
set -euo pipefail

repo="$(cd "$(dirname "$0")/.." && pwd)"
cd "$repo"

out="${COVERAGE_OUT:-$repo/coverage/rust}"
mkdir -p "$out"

if ! command -v cargo-llvm-cov >/dev/null 2>&1; then
  echo "coverage-rust: install cargo-llvm-cov (cargo install cargo-llvm-cov --locked)" >&2
  exit 2
fi

rustup component add llvm-tools-preview >/dev/null

echo "== cargo llvm-cov (workspace, zakuro-gpu/gles)"
cargo llvm-cov clean --workspace >/dev/null 2>&1 || true
cargo llvm-cov --workspace --features zakuro-gpu/gles --no-report
cargo llvm-cov report --lcov --output-path "$out/lcov.info"
cargo llvm-cov report --cobertura --output-path "$out/cobertura.xml"
cargo llvm-cov report --html --output-dir "$out/html"

echo "== rust coverage written under $out"
ls -la "$out"
