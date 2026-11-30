# Peanuts UI → Pocket UI parity

Reference clone used for this plan: [igawa6/peanuts-native](https://github.com/igawa6/peanuts-native) (public). Platform differences (Switch vs 3DS) are ignored; the goal is for Pocket’s Android launcher and in-game chrome to *feel* like Peanuts: same icons, type, spacing, interactions, pages, and Back/B behaviour.

Branch `feature/android-app-feature-parity` already landed banana chrome, search IME sheets, second-display selection, build progress, and some Back fixes. This document lists what is still visibly or behaviourally different, and how to close the gaps.

---

## Architecture (what to compare)

| Layer | Peanuts | Pocket today |
| --- | --- | --- |
| Launcher UI | Java Views in `android/app/.../dev/peanuts/ui` + `dev/nxnative/android` | Java Views in `scripts/android/java/io/github/pocketnative` |
| Design system | `PUi.java` (copy of upstream `Ui.java`) + banana `colors.xml` / `themes.xml` | `PocketUi.java` (intentionally aligned with `PUi`) + matching `bn_*` colours |
| Icons | `pi_*` / `pis_*` vector set (~120) via `Icons.java` / in-game `Look.java` | **Vendored `pi_*`/`pis_*` + `Icons.tile`** (emoji fallback only) |
| Interactions | `Feel`, `Haptics`, `Motion`, `MenuFeel`, `FocusFrame`, `PadFocus` | **`Feel`/`Haptics`/`Motion`/`PadFocus`/`FocusFrame` ported**; MenuFeel still pending |
| In-game menu | Android overlay: `ingame/GameMenu`, `Rail`, `BottomMenu`, `Look` | Rust `menu.rs` restyled to Peanuts Look greys + banana focus |
| Software keyboard | Android sheets / in-game paths | `GameKeyboard.java` + Rust `keyboard.rs` fallback |
| Back / B | `dispatchKeyEvent` + `PadFocus` + layered `onBackPressed` hooks | `onKeyDown` + partial `navigateUp()` |

---

## 1. Screen inventory

| Peanuts screen | Pocket equivalent | Status |
| --- | --- | --- |
| Home / library grid (`Library.java`) | `LibraryPage` + `Launcher` | **Closer** — cover grid, banana background, Y/long-press Manage sheet, first-run setup card; still missing hidden-games toggle / Not Supported filter |
| Settings hub (10 section tiles, `SettingsSections`) | `SettingsPage` + `PageModels.deviceSettings` | **Closer** — hub tiles → section pages + Help/About; value-dependent icons / Smooth Experience still thin |
| Settings search sheet | `SettingsPage.openSearch` + `PocketUi.prepareSearchSheet` | **Close** — IME / B handling present |
| Game page areas (`GamePage` + `GameAreas`) | `GamePage` areas | **Partial** — areas use `pi_*` names; missing Mods & Cheats chrome, Companion area, L1/R1 area step, Y-to-Play, second-screen explain panel |
| Per-game settings rows | Host-driven `SettingsPage` from game settings | **Closer** — `Icons.tile` on rows; help/grouping still thinner |
| Build queue / progress | `BuildPage`, `Strip`, library pinned card | **Close** — banana strip already Peanuts-like |
| Second / bottom screen companion | `LauncherSecondDisplay` | **Partial** — selection + chrome matched earlier; explain-what-focus-is-on still thinner |
| In-game quick / game menu | Rust `menu.rs` | **Closer** — Look greys + banana focus + `step_back`; still no `pis_*` bitmaps / MenuFeel sounds |
| Users / Miis | — | **Missing** (3DS-appropriate subset may differ; still need Users-equivalent if Peanuts UX is the bar) |
| About / credits / cracked peanut art | — | **Missing / thin** |
| Driver / readiness / self-test pages | library readiness helpers | **Partial** |
| Font / keyboard overlays | `GameKeyboard` + Rust keyboard | **Partial** — Android dialog is plain Material; no B capture; drawn keyboard style ≠ Peanuts |

---

## 2. Design tokens (mostly done)

`PocketUi` already mirrors Peanuts type and shape:

- Title 24 / heading 18 / body 15 / small 13 / section 12 caps
- Card radius 20, control 14, action 16, chip pill
- Gutter 20 (16 narrow), header 56, card pad 18, gap 12, section gap 24
- Banana palette `bn_*` matches Peanuts light + night

Remaining micro-diffs:

1. **`joined` separator** — Peanuts draws a hairline `Bar` span (`PUi.joined`); Pocket uses a middle-dot string (`" · "`).
2. **Status chips** — Peanuts `PUi.status` uses `●` + live region; Pocket status lines are plain small text in several places.
3. **Happy-banana / banana background** — Peanuts `BananaBackgroundView`, `ic_banana_happy*`; Pocket has neither drawable nor animated peel background.
4. **Dialog chrome** — Peanuts `bn_dialog_bg`; Pocket relies on default AlertDialog theming more often.

---

## 3. Icon system (largest visual gap)

**Peanuts**

- Launcher rows: emoji placeholder replaced by `Icons.tile(...)` → `pi_<name>` with shell/kernel theme (`peanuts_icons.xml`).
- In-game: solid `pis_*` via `Look.Ink`.
- Settings / game areas declare icon names in `SettingsSections` / `GameAreas` tables; some icons follow live values (`BY_VALUE`).

**Pocket (follow-up PR)**

- Vendored `pi_*` / `pis_*` + banana drawables, `Icons.tile`, `peanuts_icons.xml` themes.
- Settings / game areas pass icon **names**; emoji only if the drawable is missing.
- In-game Rust menu still uses text (no `pis_*` bitmaps yet).

---

## 4. Interactions / “feel” (haptics, motion, sounds)

Peanuts treats feedback as first-class:

| Piece | Role |
| --- | --- |
| `Feel` | Wraps row/button/launch/switch/dialog listeners with haptic words + motion dips |
| `Haptics` | TICK / CLICK / HEAVY / EDGE / REJECT / DONE |
| `Motion` | Page enter, press dip, launch fade |
| `MenuFeel` | In-game focus tick + optional sine menu tones |
| `FocusFrame` + `PadFocus` | Controller focus ring; B cancels dialogs; L1/R1 tabs |

**Pocket (follow-up PR):** `Feel` / `Haptics` / `Motion` / `FocusFrame` / `PadFocus` ported; wired through settings rows + library launch; App toggles for Haptics / Motion. Still missing MenuFeel tones and full dialog Feel wrapping everywhere.

---

## 5. Library UX gaps

Already present: filters, search sheet, build pin, readiness, folder actions.

**Landed:** cover **grid** (3 phone / 4 wide) with focus scale + launch haptics/`PadFocus.frame`.

Still unlike Peanuts Home:

1. State chips on covers (Building · N %, Ready) vs simpler tiles.
2. Long-press / **Y → Manage** sheet pattern.
3. Empty-state first-run card with three Setting rows + happy banana.
4. Animated / tappable **banana background**.
5. Sort / hidden missing games affordances.

---

## 6. Settings UX gaps

| Peanuts | Pocket |
| --- | --- |
| Hub of 10 section tiles → one section page | Flat sections in one page (rail on wide, spinner on phone) |
| Per-row `pi_*` icons, some value-dependent | **`Icons.tile` names**; value-dependent icons still thin |
| `SettingsHelp` copy on second screen / sheets | Descriptions in models; less companion explain |
| App Feel / Smooth Experience / notices | **Haptics / Motion toggles**; menu sounds / Smooth Experience still missing |
| About section | Version note only |

**Plan**

1. Introduce Pocket `SettingsSections` data (Library, Storage/Console-analogue, Graphics, Controls, Screens, App, Help, About — drop Switch-only Console/Users/Miis or remap to 3DS system + keys).
2. Phone: hub tiles → section page (Back returns to hub). Tablet: keep/enhance rail but style nav items like Peanuts (`pi_*` + quiet/on-banana ink).
3. Wire help lines into second-display explain when a row is focused.

---

## 7. Game page / in-game / keyboard

**Game page**

- Match area set and tile summaries (`GameAreas`).
- Wide: left game panel + right area; phone: tiles then full area page.
- B: area → tiles → library (Peanuts `GamePage.onBack`); Pocket `navigateUp` already does settings → details → library when those flags are set — extend to area-within-game-page state.
- Y plays; L1/R1 step areas.

**In-game menu**

- **Landed (short term colors):** Rust `menu.rs` uses Peanuts Look greys + banana focus; `Menu::step_back` + FN/Android Back pops one level.
- Still todo: `pis_*` bitmaps, MenuFeel.
- Medium term: optional Android overlay menu (closer to Peanuts `GameMenu`/`Rail`) for identical interactions.

**Keyboard**

- Style `GameKeyboard` with `PocketUi` sheet padding, banana buttons, `PadFocus.Builder`, B/Back cancel.
- Align drawn Rust keyboard typography with launcher type scale where it still shows.

---

## 8. Back / B button gaps (bug)

### Symptoms

Back gesture / `KEYCODE_BACK` / controller **B** sometimes leave the app (or finish the game activity) instead of popping one UI level.

### Root causes

1. **Launcher uses `onKeyDown` only** (`Launcher.java`), not `dispatchKeyEvent`. Peanuts handles B in `MainActivity.dispatchKeyEvent` on **ACTION_UP** via `PadFocus.isBack`, and layers `onBackPressed` with page hooks. Some pads synthesize `KEYCODE_BACK` from B (`FLAG_FALLBACK`); if that reaches `onBackPressed` while nested UI is not recognized, the activity finishes.

2. **`navigateUp()` is incomplete.** It knows:
   - device/game settings choice + confirm dialogs
   - game settings dialog / page
   - game overview
   - Build page
   - Device settings page  
   It does **not** own: library/settings search sheets (mitigated only if the dialog’s own `OnKeyListener` wins), folder/storage/copy/confirm `AlertDialog`s created with bare `new AlertDialog.Builder`, `GameKeyboard`, stats dialogs, etc.

3. **Most dialogs lack B handlers.** Only a handful call `setOnKeyListener` / `PocketUi.prepareSearchSheet`. Peanuts’ `PadFocus.Builder` installs B→cancel on every dialog.

4. **Game activity** (`Game extends NativeActivity`) does not override `onBackPressed`. In-process Rust maps `Back`→FN and `ButtonB`→B (`android/src/lib.rs`), which is correct **while the native window owns input**. When an Android dialog (`GameKeyboard`, `InGameStats`) has focus, Back/B can miss Rust and finish or dismiss incorrectly.

5. **No central “overlay stack”.** Peanuts pages register `onBack` hooks (`SettingsPage.onBack`, `GamePage.onBack`, `InGamePanel.back`, `ReleasePage.back`). Pocket relies on boolean flags + dialog field references.

### Fix plan (do this first — user-facing bug)

1. Add `PadFocus` + make **all** launcher dialogs go through `PocketUi.dialogBuilder` that sets B/Back → `cancel()` on ACTION_UP.
2. Replace `onKeyDown` Back/B handling with `dispatchKeyEvent` mirroring Peanuts (consume B when any overlay/page is up; call the same `navigateUp()`).
3. Expand `navigateUp()` (or a small back-stack) to include: search dialogs, folder prompts, storage sheets, game Manage sheets, area-within-game-page, build confirmations.
4. On `Game`: override `onBackPressed` / `dispatchKeyEvent` so that:
   - open Android overlays (keyboard, stats) consume Back/B;
   - otherwise deliver to native (already maps Back→FN);
   - never `finish()` unless the pause menu Quit path asked for it.
5. Add JVM tests for back stack ordering (Peanuts has `ScreenKeysJvmTest`-style coverage).

---

## 9. Phased migration plan

### Phase 0 — Back/B reliability (unblock feel of “same app”)

- `PadFocus` + dialog builder
- `dispatchKeyEvent` on `Launcher` and `Game`
- Complete `navigateUp` / overlay stack
- Tests for nested dismiss vs exit

**Started in this PR:** `PocketUi.DialogBuilder` / `bindControllerBack` / `isBack` (peanuts PadFocus), all launcher `AlertDialog.Builder` call sites switched to `PocketUi.dialog`, `Launcher.dispatchKeyEvent` pops page overlays on B/Back release, `Game` no longer finishes on Back (overlays cancel; Quit stays in the pause menu), `GameKeyboard` / `StatsView` cancel helpers, `ControllerBackTest`.

### Phase 1 — Icons + tokens polish — **mostly done**

- Import `pi_*` / `pis_*` (+ banana art) ✅
- `Icons.tile` on Setting / area / settings-section rows ✅
- Still open: `joined` hairline; status dots; dialog background

### Phase 2 — Feel — **mostly done**

- Port `Haptics` / `Motion` / `Feel` ✅
- Focus ring for controller ✅
- Settings toggles for haptics/motion ✅ (menu sounds still open)

### Phase 3 — Settings IA — **mostly done**

- Hub tiles → section pages + Back to hub ✅
- Help/About sections ✅
- Still open: value-dependent icons, Smooth Experience / menu sounds

### Phase 4 — Library + game page structure — **partial**

- Cover grid ✅; Manage sheet ✅; empty/setup + banana background ✅
- Game page area tiles, L1/R1, Y-to-Play, Back-to-tiles
- Second-screen focus explain (hub explain landed; row explain still thinner)

### Phase 5 — In-game chrome — **partial**

- Restyle Rust menu to Peanuts `Look` ✅ (colors + step_back); Android overlay / `pis_*` still open
- `MenuFeel` haptics/sounds
- Keyboard sheet parity

### Phase 6 — Sweep

- Side-by-side checklist against Peanuts screenshots (library, settings hub, section, game tiles, area, pause menu, search sheet)
- Remove leftover emoji once icons cover all rows
- Document intentional 3DS-only differences (dual screens, CIA keys, etc.) so they are not “fixed” away

---

## 10. Suggested ownership / files to touch

| Workstream | Pocket files | Peanuts references |
| --- | --- | --- |
| Back/B | `Launcher.java`, `Game.java`, `PocketUi.java`, `GameKeyboard.java` | `MainActivity`, `PadFocus`, `ScreenKeys`, `InGamePanel` |
| Icons | `res/drawable/pi_*.xml`, `Icons` helper, `SettingsPage`, `GamePage` | `Icons.java`, `peanuts/scripts/icons.py`, `SettingsSections`, `GameAreas` |
| Feel | new `Feel`/`Haptics`/`Motion` | `dev.peanuts.ui.Feel` et al. |
| Settings IA | `PageModels.java`, `SettingsPage.java` | `SettingsPage.java`, `SettingsSections.java` |
| Library | `LibraryPage.java`, `Launcher.java` | `Library.java`, `BananaBackgroundView` |
| In-game | `frontend/src/menu.rs`, optional Android overlay | `ingame/Look.java`, `GameMenu.java`, `Rail.java` |

---

## 11. Non-goals / keep Pocket-specific

- 3DS dual-screen layout engine (`frontend/src/layout.rs`) stays.
- Packs vs originals storage model stays.
- Rust recompiler / zakuro core stays; do not rewrite the emulator in Peanuts’ host.
- Switch-only concepts (NSP/XCI, Miis, docked Switch mode, MetalFX) are not ported; remap or omit in settings tables.

---

## 12. Immediate next implementation PR (recommended)

Done: Phase 0–3 (Back/B, icons, Feel, settings hub); library cover grid + Manage + empty/banana; in-game Look + `step_back`.

Next:

1. Game-page L1/R1 / Y-to-Play / Mods·Cheats·Companion chrome.
2. In-game `pis_*` + MenuFeel; keyboard sheet parity.
3. Hidden/missing games; value-dependent settings icons; Smooth Experience.
