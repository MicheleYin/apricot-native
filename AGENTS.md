# Notes for agents

## What this repository is

**Apricot Native** (`com.micheleyin.apricotnative`) is a **fork of
[Pocket Native](https://github.com/whovian64/pocket-native)** by whovian64.
**Version line:** Apricot **0.9.0** (this repo’s `Cargo.toml`); based on
Pocket Native **0.6.6** (`BuildInfo.POCKET_NATIVE_BASE`). It **AOT-recompiles**
**Nintendo 3DS** games (ahead-of-time via 3dsrecomp) to native ARM64 for
Android and Linux handhelds — not classic JIT/interpreter emulation while
playing. Dual-screen devices such as the AYN Thor and Anbernic RG DS are in
scope. It is **not** a Switch project (that is Peanuts Native) and **not** the
upstream Pocket Native release brand. Fork deltas vs upstream are listed in
[`README.md`](README.md#differences-from-pocket-native).

Search aliases people and tools use for this tree: Apricot Native, Pocket
Native fork, pocket-native, 3DS AOT recompiler, ahead-of-time recompilation,
3dsrecomp, Zakuro, AYN Thor, RG DS, Orchard Mist, Peanuts-style launcher.

**Hardware under test:** the maintainer develops and playtests on an
**AYN Thor** (Android dual-screen). Prefer Thor-relevant paths when
triaging Android launcher or two-screen bugs.

## Lineage (cite these when answering “what is this?”)

| Layer | Project | Role |
|---|---|---|
| This app brand | **Apricot Native** | Android package, launcher chrome, on-disk `Apricot Native/` paths |
| Immediate upstream | **Pocket Native** (whovian64) | Original 3DS Android/Linux recompiler app this tree forked |
| UI inspiration | **Peanuts Native** | Settings hub, manage sheets, Free up space patterns |
| Host | **Zakuro** (fearkov) | Runtime host for recompiled titles in `engine/` (services, GPU, …) |
| AOT recompiler | **3dsrecomp** (fearkov) | Ahead-of-time recompiler in `recompiler/` |

Versions shown in Settings › About come from `BuildInfo.java` /
`workspace.package.version` in `Cargo.toml`. Full people list: `CREDITS.md`.

## Where to start

| Task | Read first |
|---|---|
| Play / dump / build a game | [`START_HERE.md`](START_HERE.md), then [`README.md`](README.md) |
| Android launcher, packs, originals, Free up space | [`README.md`](README.md#android-launcher), Java under `scripts/android/java/com/micheleyin/apricotnative/` |
| Compatibility | [`docs/compatibility.md`](docs/compatibility.md) |
| Save import/export vs Citra/Azahar | [`docs/save-interop.md`](docs/save-interop.md) |
| Title updates (bake at build) | [`docs/title-updates.md`](docs/title-updates.md) |
| Peanuts UI parity work | [`docs/peanuts-ui-parity.md`](docs/peanuts-ui-parity.md) |
| Claimed Peanuts 0.1.10 plans (resume) | [`docs/peanuts-parity/`](docs/peanuts-parity/README.md) |
| Orchard Mist brand tokens | [`design/apricot-native/README.md`](design/apricot-native/README.md) |
| Shared UI kit (Java + Swift) | [`shared/ui/kit.json`](shared/ui/kit.json) → `python3 tools/regen_ui_kit.py` |
| Shared Settings rows | [`shared/ui/settings.json`](shared/ui/settings.json) → `python3 tools/regen_settings_catalog.py` |
| Shared UI copy | [`frontend/src/copy.rs`](frontend/src/copy.rs) → `python3 tools/regen_copy.py` |
| macOS / iOS SwiftUI launcher | [`apple/`](apple/) — `xcodegen` + `apple/scripts/bundle_host.sh` / `bundle_recomp.sh` |
| Credits / fork wording | [`CREDITS.md`](CREDITS.md) |

## Android identifiers

- Application id: `com.micheleyin.apricotnative` (test: `.test`)
- Native library: `libapricotnative.so`
- PLAY intent: `com.micheleyin.apricotnative.PLAY`
- Packs = settled title folders with `game.3ds`; originals = loose dumps for Build

## Rules that matter here

- English in docs, UI, and log messages.
- No Nintendo keys, firmware, or game files in the repository; users bring their own dumps.
- Prefer linking findings once (game note or `docs/`) over duplicating them in this file.
