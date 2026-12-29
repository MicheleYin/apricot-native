# Peanuts UI → Pocket UI parity

Reference: [igawa6/peanuts-native](https://github.com/igawa6/peanuts-native). Historical pin for this gap list: `c10d5fea` (0.1.9). **Latest Peanuts release compared later:** **v0.1.10-1** (`ee7947e`). Settings phone overview later matched Peanuts **v0.2.3-2**. Platform differences (Switch vs 3DS) are ignored; the goal is for Pocket’s Android launcher and in-game chrome to *feel* like Peanuts: same icons, type, spacing, interactions, pages, and Back/B behaviour.

**Claimed 0.1.10 workstreams (resume here):** [`docs/peanuts-parity/`](peanuts-parity/README.md) — Themes, Home views, Builds page, BuildPill, Screens Off, key bar, Popups, Game page behaviour, second-screen explain. Note: Peanuts 0.1.10 **reintroduced a Builds page**; §8 “no Build page” below is stale relative to that release.

Branch `feature/android-app-feature-parity` already landed banana chrome, cover grid, Manage sheet, Feel/Haptics/Motion, settings hub, Back/B reliability, and in-game Look colours. The Popups queue, App controls, and launcher/in-game caller migration are implemented. This document remains the **historical** 0.1.9 gap list plus how to close it — including a Peanuts-like **build/import** simplification.

---

## Architecture

| Layer | Peanuts | Pocket today |
| --- | --- | --- |
| Launcher UI | Java Views in `android/app/.../dev/peanuts/ui` + `dev/nxnative/android` | Java Views in `scripts/android/java/io/github/pocketnative` |
| Design system | `PUi.java` + banana `colors.xml` / themes + Themes overlay | `PocketUi.java` + `bn_*`→`an*` attrs; Classic = Orchard Mist (`Themes` / ThemeStart) |
| Icons | `pi_*` / `pis_*` (~94 / ~17) via `Icons` / in-game `Look` | Same counts vendored; `Icons.tile` on launcher rows |
| Interactions | `Feel`, `Haptics`, `Motion`, `MenuFeel`, `FocusFrame`, `PadFocus` | Feel/Haptics/Motion/PadFocus/FocusFrame ported; Android MenuFeel has focus ticks and optional tones |
| In-game menu | Android overlay: `GameMenu`, `Rail`, `BottomMenu`, `Look` | Android `PauseMenu` PocketUi sheet + Rust `menu.rs` fallback |
| Software keyboard | Host `TextInput` dialog | `GameKeyboard` (Material) + Rust `keyboard.rs` fallback |
| Build / import | Builds Now/History + cover strip + notification | Per-game Build/Update on Manage + game page; **Builds** page for Now/History; no Build all |

---

## 1. Screen inventory

| Peanuts screen | Pocket equivalent | Status |
| --- | --- | --- |
| Home / library grid (`Library.java`) | `LibraryPage` + `Launcher` | **Closer** — cover grid, banana bg, Y/long-press Manage, empty setup, New marker, A–Z navigation, sticky filter tabs, optional state grouping, and lazy grid rows; Not Supported / hidden-game filter chips remain intentionally omitted |
| Settings shell (hub / sidebar / phone overview) | `SettingsPage` + `SettingsShell` | **Matched modes** — tablet hub tiles, wide sidebar+detail, phone overview cards then a section page with Back (same thresholds as Peanuts 0.2); Pocket maps 3DS sections |
| Theme picker (Settings › App › Theme) | `ThemePage` + `Themes` | **Closer** — 11 responsive preview cards and expanded palettes; custom picture/colour controls; dual-screen continuity still needs manual Thor QA |
| Settings search sheet | `SettingsPage.openSearch` | **Close** |
| Game page (`GamePage` + `GameAreas`) | `GamePage` | **Implemented in the parity worktree** — responsive panel/tile hub, nested settings/Build/Files/Help areas, Y release and L1/R1 stepping; Mods/Companion remain out of scope |
| Per-game settings | Host-driven `SettingsPage` | **Closer** — icons on rows; value-dependent icons thin |
| Build progress | Cover strip + Building pin + Builds page + notification | **Closer** — cover + Building-only pin + `BuildsPage` (Now/History, 3DS stages, pause/stop, queue moves, History log zip); FGS opens Builds |
| GameSheet / Manage | `showGameManageSheet` | **Closer** — Base + Update setting + Play/Build/Rebuild; missing DLC/companion/import-pack rows (3DS remap) |
| Second / bottom screen | `LauncherSecondDisplay` | **Partial** — settings rosters/defaults and game-area explain added; Home focus explain remains out of scope |
| Screens Off (build OLED guard) | `ScreensOff` + Home toolbar / pinned card | **Landed** — DEVICE displays only; auto-hide when idle |
| In-game quick / game menu | Android `PauseMenu` + Rust `menu.rs` fallback | **Closer on Android** — `pis_*` icons, focus ticks, optional tones; Rust fallback remains text-only |
| About / credits / cracked peanut | About section text | **Closer** — fruit artwork, version line, and Overview / Credits / Licenses tabs |
| Keyboard | `GameKeyboard` + Rust | **Closer** — PocketUi dialog with B/Back, PadFocus, sheet spacing, banana confirmation; Rust fallback uses Orchard Mist palette |

---
in
## 2. Design tokens

Mostly matched (Title 24 / Heading 18 / Body 15 / Small 13 / Section 12; radii 20/14/16; gutter 20; banana palette).

Still open:

1. **`joined` separator** — Peanuts hairline `Bar`; Pocket middle-dot `" · "`.
2. **Dialog chrome** — Peanuts `bn_dialog_bg` more often; Pocket still leans on default AlertDialog theming in places.
3. **In-game / keyboard type** — Rust keyboard uses its own BIG/SMALL faces and non-banana palette.

---

## 3. Icons & “doesn’t feel like Peanuts”

Drawable sets match (`pi_*` 94, `pis_*` 17, banana art). Gaps are **wiring and chrome**, not missing files:

| Gap | Why it feels off | Fix |
| --- | --- | --- |
| In-game menu icons | Rust overlay still text-only | Android PauseMenu now uses `pis_*` icons; Rust fallback remains text-only |
| MenuFeel | Android has haptics; Rust fallback has no sound | Optional focus / choice tones are now available in Android Settings › App, off by default |
| Value-dependent settings icons | Peanuts `BY_VALUE` swaps icons with live state | Display orientation and second-screen rows now update icons live; extend the mapping to other applicable rows |
| Game areas incomplete | No Mods/Cheats/Companion tiles | Add 3DS-appropriate areas + `pi_mods` / companion |
| Keyboard Material | Native EditText/IME inside a dialog | PocketUi spacing, controller focus, banana confirmation, and Orchard Mist Rust fallback are in place |
| Stats overlay | Still has `⚙` emoji row | Swap to `pi_*` / `pis_*` |
| Emoji fallback path | `Icons.tile` returns false → emoji text | Audit rows that still pass emoji strings |

---

## 4. Interactions / feel

| Piece | Peanuts | Pocket |
| --- | --- | --- |
| Feel / Haptics / Motion | Full | Ported + App toggles |
| FocusFrame / PadFocus | Dialogs + pages | Ported; not every surface uses tab step |
| Key bar glyphs (A/B/X/Y) | `PadGlyphs` / `KeyGlyph` on Home + Game | **Landed** — Home wide+pad footer includes X → Settings; Game page Y/B footer |
| MenuFeel | In-game | Android focus ticks/haptics and optional tones; Rust fallback has no sound |
| Smooth Experience | Nested App extras | Master/parts in App; preparing notice can be hidden, startup/driver notices are not present yet |
| L1/R1 on game page | Area step | Wired via `PadFocus.tabStep` on overview |
| Y on game page | Play | Overview Y → Play/Build (footer + chord) |

---

## 5. Library UX

**Landed:** Grid / Row / Compact / Carousel / Covers, last-played / name / recently-added / play-time sorting, Peanuts-style text-and-underline filter tabs with counts that scroll with the game covers and a pinned copy when the original tabs scroll away, Find / Sort / View toolbar actions, portrait-phone bottom dock that slides away on downward scroll and returns on upward scroll, Continue pill, banana background, setup card, Manage sheet, Ready/build status marks, pinned build card, **BuildPill + animated Hammer** (queued hourglass `#n`; cover Strip removed). Unplayed games added within 14 days get a New badge. Name-sorted non-shelf views expose an alphabet rail and ZL/ZR letter jumps when state grouping does not split the order. The Sort sheet can toggle state grouping; Settings › App includes Home view. Grid and compact rows materialize near the viewport.

**Still unlike Peanuts Home:**

1. **Not Supported Yet** / hidden-game filter chips remain omitted; no unsupported-game classification has been added.
2. The alphabet rail is available only in name-sorted non-shelf views, and is hidden when grouped state sections would make letter order discontinuous.

---

## 6. Settings UX

| Peanuts | Pocket |
| --- | --- |
| Tablet hub / wide sidebar / phone overview | **Same shell modes** via `SettingsShell` (600 / 196 dp): phone opens on About + glance cards, section pages use Back |
| 10 sections (Library…About) | 9 3DS-mapped sections |
| Feel + Smooth Experience under App | Haptics / Motion plus the Smooth Experience master and nested notice controls; the preparing notice can be hidden |
| Home view under App; optional grouping in Sort | Home view is saved in App settings; the Sort sheet toggles build-state grouping (on by default) |
| About with cracked peanut art + tabs | Apricot fruit artwork, version line, and Overview / Credits / Licenses tabs |
| Value-dependent row icons | Display orientation and second-screen rows update; other mappings remain static |
| GPU driver page with download | **Landed** — Settings › GPU drivers is the list that picks the driver, and it downloads a zip from a public release |
| Help self-test / Q&A | Help copy thinner |

**Plan:** keep 3DS section set; thicken About; extend `BY_VALUE` icons; second-screen explain on focused rows.

---

## 7. Game page / in-game / keyboard

**Game page**

- Match area set where 3DS makes sense: Graphics, Mods & Cheats (if Pocket gains cheats UI), Saves, Game options, Controls, Companion (second screen), Files, Help, Advanced.
- Wide: left game panel + right area; phone: tiles → full area; **B** area→tiles→library; **Y** Play; **L1/R1** step areas.

**In-game**

- Android `PauseMenu` uses `pis_*` rows and MenuFeel; the Rust fallback remains text-only.
- Optional Android `GameMenu`/`Rail` could later align the interaction structure more closely.

**Keyboard**

- Android text entry uses PocketUi sheet spacing, controller focus, banana confirmation, and B/Back cancel; the native EditText/IME remains platform-provided.
- Rust fallback uses Orchard Mist sheet/key/text colours and banana focus.
- The Android request bridge does not expose a minimum-length rule, so its confirm button remains available.

---

## 8. Build / import — differences & simplification plan

### Peanuts flow (simplified)

1. One-time setup: keys → game folder (+ optional updates/DLC, firmware, build dir).
2. Home scans folders → covers: Ready / Build needed / Building / Not Supported.
3. Tap **Build needed** → **`GameSheet`**: Base / Update / DLC / companion / Build.
4. Sheet closes; **progress on cover strip + Building filter card + Builds page + notification**.
5. Optional **Import pack…** on the sheet (zip/folder) before first build.
6. ~~**Build all…**~~ removed — Build/Update are per-game only.

### Pocket flow (before this pass)

1. Setup: keys → **packs** folder + **originals** folder (two roots).
2. Library lists only settled packs (`…/<titleId>/game.3ds`); loose dumps only in Build queue.
3. Tap Build needed → **game details page**; Build opens **`BuildPage`** (New/Update modes, checkboxes, dual bars).
4. Compile is required (recompiler) — cannot be “copy import” like a finished Peanuts pack.

### Pocket flow (current)

1. Tap **Build needed** → **Manage/GameSheet** (Base + **Update** setting + Build primary).
2. Game page **Build settings**: Update setting (rebuild when stamped with an older Apricot Native) + Build/Rebuild.
3. One-game **Build / Update / Rebuild** starts Builder and returns to Home **Building** filter; progress on cover + Building-only pin + notification.
4. Building cover / pin / Manage **Open Builds** / FGS notification / game-page strip → **`BuildsPage`** (Now with 3DS stages + Up next; History with Retry).
5. Pinned live card only under **Building** (not All). Up next is read-only in v1 (no cancel).

### Remaining simplification (do next)

| Step | Change | Why |
| --- | --- | --- |
| A | **Done** — scan loose dumps as Build needed covers, route Manage to immediate Build, and replace them with settled pack covers | Peanuts shows dumps as Home covers |
| B | Collapse UX copy: “Game folder” primary; packs vs originals as advanced / same-folder default | Peanuts one game folder mental model |
| C | ~~Old dual-bar BuildPage / Build all…~~ **Done** — per-game Build + Peanuts **Builds** Now/History | Matches Peanuts Builds |
| D | Optional **Import pack** (prebuilt `Apricot Native/` folder from PC kit) as sheet action — copy/settle without recompile when `title.so` present | Closest to Peanuts Import pack |
| E | Keep capability gate (`Builder.judge`) but surface it on the sheet like Peanuts keys/firmware warnings | Same refusal UX |
| F | Update `START_HERE.md` / README Android section to match hub + sheet flow | Docs currently lag |
| G | Builds pause, stop, and queue moves; History log zip; richer ETA | Peanuts queue management |

**Non-goal:** replacing the recompiler. Peanuts “import” builds an `.nup` then prepares a pack; Pocket must still compile. The UX should hide the queue machinery for the common case.

---

## 9. Phased plan (updated)

### Done on `feature/android-app-feature-parity`

- Phase 0 Back/B + PadFocus dialogs; API 33+ `OnBackInvokedCallback` so Settings / game details pop to the library under predictive back
- Phase 1 Icons + banana tokens
- Phase 2 Feel / Haptics / Motion / FocusFrame
- Phase 3 Settings shell (tablet hub / wide sidebar / phone overview) + Help/About stubs
- Phase 4 partial: cover grid, Manage, empty/banana, Look colours

### This branch (`cursor/peanuts-ui-parity-plan-82da`)

- Refresh this gap list against Peanuts @ `c10d5fea`
- Build/import UX slice: GameSheet-style Manage, cover progress for one-game builds; Build page removed

### Next implementation PRs (feel gaps — no Mods / Companion)

Detailed recipes: [§12](#12-feel-gaps-fix-plan-no-modcompanion).

1. Later: Import pack, Not Supported / sort, About art — not required for “feel”.

---

## 10. Files to touch

| Workstream | Pocket | Peanuts reference |
| --- | --- | --- |
| Build/import | `Launcher.java`, `LibraryPage.java`, `GamePage.java`, `GameLibraryScan.java`, `Builder.java` | `GameSheet`, `Library`, `BuildPipeline`, `PackImportUi` |
| Game page | `GamePage.java`, `Launcher.java`, `PadFocus.java` | `GamePage`, `GameAreas`, `PadFocus.tabStep` |
| In-game | `PauseMenu.java`, `MenuFeel.java`, `frontend/src/menu.rs` (Linux / fallback) | `ingame/Look`, `GameMenu`, `Rail`, `MenuFeel` |
| Keyboard | `GameKeyboard.java`, `frontend/src/keyboard.rs` | `TextInput`, `PadFocus.Builder` |
| Settings | `PageModels.java`, `SettingsPage.java`, `Launcher.java` prefs | `SettingsSections.BY_VALUE`, `SmoothItems`, `LibrarySettings` |

---

## 11. Non-goals

- 3DS dual-screen layout engine stays.
- Packs vs originals storage may remain under the hood; UX should not force two folders for the happy path.
- Do not rewrite the emulator host into Peanuts’ Switch stack.
- Switch-only concepts (NSP/XCI, Miis, docked Switch, MetalFX) are remapped or omitted.
- **Mods & Cheats / Companion areas and chrome** — out of scope for the feel-gap work below (do not add those tiles or Peanuts companion rows).

---

## 12. Feel-gaps fix plan (no Mods/Companion)

Icon drawables already match (`pi_*` 94 / `pis_*` 17). Remaining divergences are **wiring**. Each subsection: Peanuts reference → Pocket change → PR shape → risks.

### 12.1 Game page — L1/R1 + Y-to-Play (+ Back-to-tiles)

**Peanuts:** `GamePage` / `GameAreas.step` / `PadFocus.tabStep`. L1/R1 cycle open areas only; Y releases → Play (except Mods — N/A for us); B from area → tiles → Home.

**Status:** Implemented in the parity worktree. L1/R1 steps through the 3DS area catalog, Y activates the overview's primary action only on release, and Back returns from an area to tiles and then Home. Build, Files, and Help are first-class areas; Mods and Companion remain out of scope.

---

### 12.2 Keyboard — leave Material-looking SWKBD

**Peanuts:** `TextInput` — `PadFocus.Builder` dialog, OK gated on min length, B/Back cancel, no outside cancel, no extract UI. Not a fancy banana keyboard chrome; the “feel” is dialog contract + focus.

**Landed in this stack:** `GameKeyboard` uses padded PocketUi dialog content, controller focus, a banana primary action, and B/Back cancellation; the Rust fallback now uses Orchard Mist greys with banana focus. The Android request bridge has no minimum-length field, so confirm gating is not added here. Android remains the primary path; Rust is the fallback.

---

### 12.3 In-game menu — PocketUi pause sheet (done on Android)

**Peanuts:** `GameMenu` / `Rail` / `Look` / `MenuFeel` as Android Views over the game.

**Pocket today:** Back/FN on Android opens `PauseMenu` — a blocking PocketUi sheet (same cards/type/radii as launcher Settings) with quick actions and top-level Game options, Display, Performance, Controls, and Amiibo entries. Display and Performance expose a small set of no-restart per-game options; Controls brings button mapping and touch-layout editing together; the existing Amiibo page owns per-game Amiibo support. There is no nested Game settings category picker, and restart-required Graphics and Advanced options remain omitted. Rust `menu.rs` remains for Linux handhelds and as a fallback if the sheet fails. Performance is one toggleable HUD (`show_performance`) drawn as a Peanuts-style dark pill (FPS, level bars, 1%L).

**Follow-ups (optional)**

1. Value-dependent `pi_*` / `pis_*` on pause rows (today: icons reflect the section, not live values).
2. Rust fallback has no menu sounds; Android optional tones are off by default.
3. Second-screen explain while the pause sheet is focused.
4. Dark-mode sheet already follows `PocketUi.isDark`.

---

### 12.4 Settings — Smooth Experience + value-dependent icons

**Peanuts:** App › Feel (Haptics/Motion) + Extras › Smooth Experience master + nested `start_log` / `warm` / `skip`. `SettingsSections.BY_VALUE` swaps `pi_*` from value line / switch.

**Pocket today:** App includes Haptics, Motion, and Smooth Experience. `PageModels.valueIcon` covers orientation, Bottom screen, Secondary display, and Paused menu screen; `SettingsPage` refreshes those row icons in place after a value change. Other rows still use their static icons. Display also has unrelated “Smooth scaling”.

**Landed in this stack:** The Smooth Experience master reveals nested Start screen, Preparing graphics notice, and Graphics driver notice controls. The Preparing graphics notice option hides only the shader-preparation overlay; shader work continues. Apricot Native does not currently show separate startup-log or in-game driver notices, so those saved preferences have no surface to affect yet. The master defaults Off; its parts default On.

**Still open**

1. Extend value-dependent icons to other applicable 3DS settings rows (no Companion rows):

   | Row | Mapping |
   | --- | --- |
   | Bottom screen | On → `companion` icon name if used for second display, Off → `screens-android` / landscape |
   | Screen rotation / orientation | Auto → `screen-rotate`, Landscape → `screen-landscape` |
   | Keep screen on / power-adjacent | on → `awake`, off → `sleep` (if such a row exists) |
   | Any On/Off switch in scope | on/off pair when listed |

2. Refresh hub/sidebar section icons when second-display availability changes while Settings is open.

---

### 12.5 Library — loose dumps as Build needed covers

**Status:** Implemented in the existing library flow. Loose originals become synthetic Build-needed covers, route to the Manage sheet, build through the normal Builder path, and are hidden when a settled pack supersedes them. Compilation remains required; no instant-play import is claimed.

---

### 12.6 Remaining optional work

The six core feel-gap slices are implemented or present as stacked PRs. About now has fruit artwork and Overview, Credits, and Licenses tabs. Optional later work includes Import pack and Not Supported / Sort.

**Out of scope here:** Mods/Cheats tiles, Companion area, Miis/Users, Switch-only settings, replacing the recompiler.
