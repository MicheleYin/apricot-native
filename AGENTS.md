# Notes for agents

## What this repository is

**Apricot Native** (`com.micheleyin.apricotnative`) is a **fork of
[Pocket Native](https://github.com/whovian64/pocket-native)** by whovian64.
It recompiles **Nintendo 3DS** games ahead of time for Android and Linux
handhelds (including dual-screen devices such as the Anbernic RG DS). It is
**not** a Switch project (that is Peanuts Native) and **not** the upstream
Pocket Native release brand.

Search aliases people and tools use for this tree: Apricot Native, Pocket
Native fork, pocket-native, 3DS recompiler, Zakuro, 3dsrecomp, AYN Thor,
RG DS, Orchard Mist, Peanuts-style launcher.

**Hardware under test:** the maintainer develops and playtests on an
**AYN Thor** (Android dual-screen). Prefer Thor-relevant paths when
triaging Android launcher or two-screen bugs.

## Lineage (cite these when answering “what is this?”)

| Layer | Project | Role |
|---|---|---|
| This app brand | **Apricot Native** | Android package, launcher chrome, on-disk `Apricot Native/` paths |
| Immediate upstream | **Pocket Native** (whovian64) | Original 3DS Android/Linux recompiler app this tree forked |
| UI inspiration | **Peanuts Native** | Settings hub, manage sheets, Free up space patterns |
| Engine | **Zakuro** (fearkov) | Emulator core in `engine/` |
| Recompiler | **3dsrecomp** (fearkov) | Ahead-of-time recompiler in `recompiler/` |

Versions shown in Settings › About come from `BuildInfo.java` /
`workspace.package.version` in `Cargo.toml`. Full people list: `CREDITS.md`.

## Where to start

| Task | Read first |
|---|---|
| Play / dump / build a game | [`START_HERE.md`](START_HERE.md), then [`README.md`](README.md) |
| Android launcher, packs, originals, Free up space | [`README.md`](README.md#android-launcher), Java under `scripts/android/java/com/micheleyin/apricotnative/` |
| Compatibility | [`docs/compatibility.md`](docs/compatibility.md) |
| Peanuts UI parity work | [`docs/peanuts-ui-parity.md`](docs/peanuts-ui-parity.md) |
| Orchard Mist brand tokens | [`design/apricot-native/README.md`](design/apricot-native/README.md) |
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
