# Peanuts UI → Pocket UI parity

Reference: [igawa6/peanuts-native](https://github.com/igawa6/peanuts-native). Historical pin for this gap list: `c10d5fea` (0.1.9). **Latest Peanuts release compared later:** **v0.1.10-1** (`ee7947e`). Platform differences (Switch vs 3DS) are ignored; the goal is for Pocket’s Android launcher and in-game chrome to *feel* like Peanuts: same icons, type, spacing, interactions, pages, and Back/B behaviour.

**Claimed 0.1.10 workstreams (resume here):** [`docs/peanuts-parity/`](peanuts-parity/README.md) — Themes, Home views, Builds page, BuildPill, Screens Off, key bar, Popups, Game page behaviour, second-screen explain. Note: Peanuts 0.1.10 **reintroduced a Builds page**; §8 “no Build page” below is stale relative to that release.

Branch `feature/android-app-feature-parity` already landed banana chrome, cover grid, Manage sheet, Feel/Haptics/Motion, settings hub, Back/B reliability, and in-game Look colours. **Popups infra** (`PopupQueue` / `Popups` + Settings › App › Pop-ups) is on master; this PR migrates launcher/in-game Android Toasts to Popups. This document remains the **historical** 0.1.9 gap list plus how to close it — including a Peanuts-like **build/import** simplification.

---

## Architecture

| Layer | Peanuts | Pocket today |
| --- | --- | --- |
| Launcher UI | Java Views in `android/app/.../dev/peanuts/ui` + `dev/nxnative/android` | Java Views in `scripts/android/java/io/github/pocketnative` |
| Design system | `PUi.java` + banana `colors.xml` / themes + Themes overlay | `PocketUi.java` + `bn_*`→`an*` attrs; Classic = Orchard Mist (`Themes` / ThemeStart) |
| Icons | `pi_*` / `pis_*` (~94 / ~17) via `Icons` / in-game `Look` | Same counts vendored; `Icons.tile` on launcher rows |
| Interactions | `Feel`, `Haptics`, `Motion`, `MenuFeel`, `FocusFrame`, `PadFocus` | Feel/Haptics/Motion/PadFocus/FocusFrame ported; **MenuFeel missing** |
| In-game menu | Android overlay: `GameMenu`, `Rail`, `BottomMenu`, `Look` | Android `PauseMenu` PocketUi sheet + Rust `menu.rs` fallback |
| Software keyboard | Host `TextInput` dialog | `GameKeyboard` (Material) + Rust `keyboard.rs` fallback |
| Build / import | Builds Now/History + cover strip + notification | Per-game Build/Update on Manage + game page; **Builds** page for Now/History; no Build all |

---

## 1. Screen inventory

| Peanuts screen | Pocket equivalent | Status |
| --- | --- | --- |
| Home / library grid (`Library.java`) | `LibraryPage` + `Launcher` | **Closer** — cover grid, banana bg, Y/long-press Manage, empty setup; missing Not Supported / hidden filters, sort |
| Settings shell (hub / sidebar / drawer) | `SettingsPage` + `SettingsShell` | **Matched modes** — tablet hub tiles, wide sidebar+detail, phone page+drawer (same thresholds as Peanuts); Pocket maps 3DS sections |
| Theme picker (Settings › App › Theme) | `ThemePage` + `Themes` | **Implemented** — Classic, Black, Paper, Contours, Game art, and Custom picture/colour; dual-screen continuity still needs manual Thor QA |
| Settings search sheet | `SettingsPage.openSearch` | **Close** |
| Game page (`GamePage` + `GameAreas`) | `GamePage` | **Partial** — missing Mods & Cheats, Companion area, L1/R1 step, Y-to-Play, Back-to-tiles nesting |
| Per-game settings | Host-driven `SettingsPage` | **Closer** — icons on rows; value-dependent icons thin |
| Build progress | Cover strip + Building pin + Builds page + notification | **Closer** — cover + Building-only pin + `BuildsPage` (Now/History, 3DS stages); FGS opens Builds |
| GameSheet / Manage | `showGameManageSheet` | **Closer** — Base + Update setting + Play/Build/Rebuild; missing DLC/companion/import-pack rows (3DS remap) |
| Second / bottom screen | `LauncherSecondDisplay` | **Partial** — chrome present; row explain thinner |
| Screens Off (build OLED guard) | `ScreensOff` + Home toolbar / pinned card | **Landed** — DEVICE displays only; auto-hide when idle |
| In-game quick / game menu | Rust `menu.rs` | **Partial** — Look colours; no rail/`pis_*`/MenuFeel |
| About / credits / cracked peanut | About section text | **Missing / thin** |
| Keyboard | `GameKeyboard` + Rust | **Partial** — B cancel; Material chrome ≠ Peanuts sheet |

---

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
| In-game menu icons | Pause sheet uses `Icons.tile`; Rust overlay still text-only | Optional `pis_*` on pause rows / overlay |
| MenuFeel missing | No focus tick / optional sine tones in-game | Port `MenuFeel` + App toggle |
| Value-dependent settings icons | Peanuts `BY_VALUE` swaps icons with live state | Port `SettingsSections.icon(Place, value, on)` |
| Game areas incomplete | No Mods/Cheats/Companion tiles | Add 3DS-appropriate areas + `pi_mods` / companion |
| Keyboard Material | Plain EditText dialog | Sheet padding, banana buttons, PadFocus like Peanuts `TextInput` + PocketUi |
| Stats overlay | Still has `⚙` emoji row | Swap to `pi_*` / `pis_*` |
| Emoji fallback path | `Icons.tile` returns false → emoji text | Audit rows that still pass emoji strings |

---

## 4. Interactions / feel

| Piece | Peanuts | Pocket |
| --- | --- | --- |
| Feel / Haptics / Motion | Full | Ported + App toggles |
| FocusFrame / PadFocus | Dialogs + pages | Ported; not every surface uses tab step |
| Key bar glyphs (A/B/X/Y) | `PadGlyphs` / `KeyGlyph` on Home + Game | **Landed** — `PadGlyphs` / `KeyGlyph`; Home wide+pad footer; Game page Y/B footer |
| MenuFeel | In-game | **Missing** |
| Smooth Experience | Nested App extras | **Missing** |
| L1/R1 on game page | Area step | Wired via `PadFocus.tabStep` on overview |
| Y on game page | Play | Overview Y → Play/Build (footer + chord) |

---

## 5. Library UX

**Landed:** cover grid (3/4), filters, Find, banana background, setup card, Manage sheet, status dots, pinned build card, **BuildPill + animated Hammer** (queued hourglass `#n`; cover Strip removed).

**Still unlike Peanuts Home:**

1. No **Not Supported Yet** / hidden-games chips.
2. No **Sort** control.
3. Loose dumps under originals still **do not appear as covers**. Peanuts shows NSP/XCI as Build needed covers from the game folder scan.
4. Ready cover green ✓ leaf badge is weaker / absent vs Peanuts.
5. Filter-row density (Find + chips) still a bit busier than Peanuts’ chip row.

---

## 6. Settings UX

| Peanuts | Pocket |
| --- | --- |
| Tablet hub / wide sidebar / phone drawer | **Same shell modes** via `SettingsShell` (600 / 196 dp) |
| 10 sections (Library…About) | 9 3DS-mapped sections |
| Feel + Smooth Experience under App | Haptics / Motion only |
| About with cracked peanut art + tabs | Version / short blurb |
| Value-dependent row icons | Mostly static `pi_*` names |
| Help self-test / Q&A | Help copy thinner |

**Plan:** keep 3DS section set; add Smooth Experience block; thicken About; wire `BY_VALUE` icons; second-screen explain on focused rows.

---

## 7. Game page / in-game / keyboard

**Game page**

- Match area set where 3DS makes sense: Graphics, Mods & Cheats (if Pocket gains cheats UI), Saves, Game options, Controls, Companion (second screen), Files, Help, Advanced.
- Wide: left game panel + right area; phone: tiles → full area; **B** area→tiles→library; **Y** Play; **L1/R1** step areas.

**In-game**

- Short term: `pis_*` in Rust or Android overlay; MenuFeel.
- Medium: optional Android `GameMenu`/`Rail` for identical interactions.

**Keyboard**

- Style `GameKeyboard` with PocketUi sheet padding, banana actions, PadFocus; align Rust drawn keyboard with Look greys if it still shows.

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
| A | Scan **loose dumps as Build needed covers** (synthetic ids `dump:<path>`), Manage sheet Build starts that dump | Peanuts shows dumps as Home covers |
| B | Collapse UX copy: “Game folder” primary; packs vs originals as advanced / same-folder default | Peanuts one game folder mental model |
| C | ~~Old dual-bar BuildPage / Build all…~~ **Done** — per-game Build + Peanuts **Builds** Now/History | Matches Peanuts Builds |
| D | Optional **Import pack** (prebuilt `Apricot Native/` folder from PC kit) as sheet action — copy/settle without recompile when `title.so` present | Closest to Peanuts Import pack |
| E | Keep capability gate (`Builder.judge`) but surface it on the sheet like Peanuts keys/firmware warnings | Same refusal UX |
| F | Update `START_HERE.md` / README Android section to match hub + sheet flow | Docs currently lag |
| G | Builds queue cancel / remove from Up next; richer ETA | Peanuts queue management |

**Non-goal:** replacing the recompiler. Peanuts “import” builds an `.nup` then prepares a pack; Pocket must still compile. The UX should hide the queue machinery for the common case.

---

## 9. Phased plan (updated)

### Done on `feature/android-app-feature-parity`

- Phase 0 Back/B + PadFocus dialogs; API 33+ `OnBackInvokedCallback` so Settings / game details pop to the library under predictive back
- Phase 1 Icons + banana tokens
- Phase 2 Feel / Haptics / Motion / FocusFrame
- Phase 3 Settings shell (tablet hub / wide sidebar / phone drawer) + Help/About stubs
- Phase 4 partial: cover grid, Manage, empty/banana, Look colours

### This branch (`cursor/peanuts-ui-parity-plan-82da`)

- Refresh this gap list against Peanuts @ `c10d5fea`
- Build/import UX slice: GameSheet-style Manage, cover progress for one-game builds; Build page removed

### Next implementation PRs (feel gaps — no Mods / Companion)

Detailed recipes: [§12](#12-feel-gaps-fix-plan-no-modcompanion).

1. **Game page** L1/R1 area step + Y-to-Play + Back-to-tiles (existing areas only).
2. **Keyboard** sheet parity (`GameKeyboard` + Rust Look colours).
3. **In-game** `pis_*` icons + `MenuFeel` (haptics/optional tones).
4. **Settings** Smooth Experience + value-dependent (`BY_VALUE`) icons.
5. **Library** loose dumps as Build needed covers + Manage-sheet Build.
6. Later: Import pack, Not Supported / sort, About art — not required for “feel”.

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

**Pocket today:** Areas exist (Graphics, Game options, Controls, Saves, Files, Help, Advanced). `PadFocus.tabStep` unused. Y is library Manage only. Areas open settings immediately (weak tiles nesting).

**Fix**

1. Keep area set as-is (no Mods/Companion tiles).
2. Introduce area-open state on phone: tiles → full area page; wide can keep left cover + right area.
3. In `Launcher.dispatchKeyEvent` while game overview is up:
   - L1/R1 → `PadFocus.tabStep` → step among *openable* areas when an area is focused/open; no-op on tiles.
   - Y ACTION_UP → `playOrBuild` (same press/release gate as Peanuts so open-page Y doesn’t fire).
4. Extend `navigateUp` / game Back: area → tiles → library.
5. JVM/controller tests for tab step deltas and Y-not-on-down.

**PR:** one focused “game page chrome” PR. Low risk; no engine change.

---

### 12.2 Keyboard — leave Material-looking SWKBD

**Peanuts:** `TextInput` — `PadFocus.Builder` dialog, OK gated on min length, B/Back cancel, no outside cancel, no extract UI. Not a fancy banana keyboard chrome; the “feel” is dialog contract + focus.

**Pocket today:** `GameKeyboard` already uses `PocketUi.dialog` + B cancel. Still plain Material field. Rust `keyboard.rs` fallback uses blue palette, not Look greys.

**Fix**

1. `GameKeyboard.show`: PocketUi sheet padding, banana PRIMARY OK / quiet Cancel, `PadFocus.watch` on dialog window, `setCanceledOnTouchOutside(false)`, min-length OK enable (match host min if exposed).
2. `keyboard.rs`: swap panel/edge/text colours to Look greys + banana focus (`#FFD54F` / sheet greys already used in `menu.rs`).
3. Keep Android dialog as primary path; drawn keyboard only when external IME fails.

**PR:** “keyboard sheet + Look fallback”. Tiny; safe.

---

### 12.3 In-game menu — PocketUi pause sheet (done on Android)

**Peanuts:** `GameMenu` / `Rail` / `Look` / `MenuFeel` as Android Views over the game.

**Pocket today:** Back/FN on Android opens `PauseMenu` — a blocking PocketUi sheet (same cards/type/radii as launcher Settings) with Picture / Speed / Controls / Game actions, Advanced sub-sheet, and `MenuFeel` haptics. Rust `menu.rs` remains for Linux handhelds and as a fallback if the sheet fails. Performance is one toggleable HUD (`show_performance`) drawn as a Peanuts-style dark pill (FPS, level bars, 1%L).

**Follow-ups (optional)**

1. Value-dependent `pi_*` / `pis_*` on pause rows (today: section icons via `Icons.tile`).
2. Optional menu sine tones (Peanuts `MenuFeel` sounds; still off by default).
3. Second-screen explain while the pause sheet is focused.
4. Dark-mode sheet already follows `PocketUi.isDark`.

---

### 12.4 Settings — Smooth Experience + value-dependent icons

**Peanuts:** App › Feel (Haptics/Motion) + Extras › Smooth Experience master + nested `start_log` / `warm` / `skip`. `SettingsSections.BY_VALUE` swaps `pi_*` from value line / switch.

**Pocket today:** App = Haptics + Motion only. Icons from static `emojiFor(section, item)`. Display already has unrelated “Smooth scaling”.

**Fix**

1. **Smooth Experience** (name clearly; do not collide with smooth scaling):
   - Prefs: `smooth_experience` (false), `smooth_start_log` / `smooth_warm` / `smooth_skip` (true when master on).
   - `PageModels` App section: master toggle + nested rows (visible only when on), tinted block like Peanuts (`bn_tint`, indent).
   - Wire `Smooth.hides`-equivalent at: start/log cover, “preparing” notice, driver notice — **only where Pocket already shows those notices**; if a notice doesn’t exist yet, ship the settings rows first and gate when the UI appears.
2. **BY_VALUE icons** (3DS-mapped subset — no companion rows):

   | Row | Mapping |
   | --- | --- |
   | Bottom screen | On → `companion` icon name if used for second display, Off → `screens-android` / landscape |
   | Screen rotation / orientation | Auto → `screen-rotate`, Landscape → `screen-landscape` |
   | Keep screen on / power-adjacent | on → `awake`, off → `sleep` (if such a row exists) |
   | Any On/Off switch in scope | on/off pair when listed |

3. `SettingsPage`: on value/switch change, refresh row tile via `Icons.tile` (TextWatcher / toggle listener like Peanuts `watch`).
4. Hub/sidebar section icons that already flip once at build time (Screens) should refresh when second display availability changes.

**PR:** (a) BY_VALUE wiring; (b) Smooth Experience prefs + nested UI + gates. Risk: naming clash with smooth scaling — use distinct ids (`smooth_experience`).

---

### 12.5 Library — loose dumps as Build needed covers

**Peanuts:** Scanner lists dumps/NSP as covers with status BUILD before pack exists; tap → GameSheet Build; art from cache/probe.

**Pocket today:** Covers = settled `…/<titleId>/game.3ds` only. Loose dumps are not covers yet. Recompile remains mandatory.

**Fix**

1. `GameLibraryScan` / `Launcher.refresh`: merge `findLooseRoms(originals)` into library model as synthetic items (`id = dump:<absPath>`, ready=false, building if in queue).
2. `LibraryPage`: render them like Build needed covers (name from filename; optional banner probe later).
3. Tap / Manage sheet: Build → `startImmediateDumpBuild(file)` (same Builder path as queue entry); no Play until settled.
4. After settle, dump cover disappears / replaced by titleId folder (dedupe if both exist).
5. CIA still gated on `aes_keys.txt` — show warn chip on sheet like Peanuts keys warning.
6. Tests: scan merge, dump id routing, dedupe with settled pack.

**PR:** “dump covers + Manage Build”. Risk: path stability if originals move; do not claim Instant play — compile still runs; progress stays on cover (already landed).

---

### 12.6 Suggested PR order

| Order | PR | Why first |
| --- | --- | --- |
| 1 | Game page L1/R1 + Y-to-Play | Pure launcher; biggest controller-feel win |
| 2 | Keyboard sheet + Rust Look | Small, visible |
| 3 | BY_VALUE settings icons | No new prefs surface beyond live tiles |
| 4 | Smooth Experience | Needs prefs + notice gates |
| 5 | MenuFeel + `pis_*` in-game | Crosses Java↔Rust; do after Feel prefs are solid |
| 6 | Loose dump covers | Touches library model + Builder entry points |

**Out of scope here:** Mods/Cheats tiles, Companion area, Miis/Users, Switch-only settings, replacing the recompiler.
