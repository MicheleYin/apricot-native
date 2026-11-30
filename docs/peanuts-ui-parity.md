# Peanuts UI → Pocket UI parity

Reference: [igawa6/peanuts-native](https://github.com/igawa6/peanuts-native) @ `c10d5fea` (same tip as MicheleYin/peanuts-native). Platform differences (Switch vs 3DS) are ignored; the goal is for Pocket’s Android launcher and in-game chrome to *feel* like Peanuts: same icons, type, spacing, interactions, pages, and Back/B behaviour.

Branch `feature/android-app-feature-parity` already landed banana chrome, cover grid, Manage sheet, Feel/Haptics/Motion, settings hub, Back/B reliability, and in-game Look colours. This document is the **current** gap list (verified against both trees) plus how to close it — including a Peanuts-like **build/import** simplification.

---

## Architecture

| Layer | Peanuts | Pocket today |
| --- | --- | --- |
| Launcher UI | Java Views in `android/app/.../dev/peanuts/ui` + `dev/nxnative/android` | Java Views in `scripts/android/java/io/github/pocketnative` |
| Design system | `PUi.java` + banana `colors.xml` / `themes.xml` | `PocketUi.java` (aligned with `PUi`) + matching `bn_*` colours |
| Icons | `pi_*` / `pis_*` (~94 / ~17) via `Icons` / in-game `Look` | Same counts vendored; `Icons.tile` on launcher rows |
| Interactions | `Feel`, `Haptics`, `Motion`, `MenuFeel`, `FocusFrame`, `PadFocus` | Feel/Haptics/Motion/PadFocus/FocusFrame ported; **MenuFeel missing** |
| In-game menu | Android overlay: `GameMenu`, `Rail`, `BottomMenu`, `Look` | Rust `menu.rs` Look greys + banana focus; no `pis_*` bitmaps |
| Software keyboard | Host `TextInput` dialog | `GameKeyboard` (Material) + Rust `keyboard.rs` fallback |
| Build / import | **No Build page** — `GameSheet` → cover strip + notification | Per-game Build/Update on Manage + game page; `BuildPage` is Build all… queue only |

---

## 1. Screen inventory

| Peanuts screen | Pocket equivalent | Status |
| --- | --- | --- |
| Home / library grid (`Library.java`) | `LibraryPage` + `Launcher` | **Closer** — cover grid, banana bg, Y/long-press Manage, Build all…, empty setup; missing Not Supported / hidden filters, sort |
| Settings shell (hub / sidebar / drawer) | `SettingsPage` + `SettingsShell` | **Matched modes** — tablet hub tiles, wide sidebar+detail, phone page+drawer (same thresholds as Peanuts); Pocket maps 3DS sections |
| Settings search sheet | `SettingsPage.openSearch` | **Close** |
| Game page (`GamePage` + `GameAreas`) | `GamePage` | **Partial** — missing Mods & Cheats, Companion area, L1/R1 step, Y-to-Play, Back-to-tiles nesting |
| Per-game settings | Host-driven `SettingsPage` | **Closer** — icons on rows; value-dependent icons thin |
| Build progress | Cover strip + pinned card + notification | **Closer** — one-game Build/Update stays on Home; **Build all…** is queue-only (`BuildPage`) |
| GameSheet / Manage | `showGameManageSheet` | **Closer** — Base + Update setting + Play/Build/Rebuild; missing DLC/companion/import-pack rows (3DS remap) |
| Second / bottom screen | `LauncherSecondDisplay` | **Partial** — chrome present; row explain thinner |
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
| In-game menu text-only | Rust menu never loads `pis_*` | Port `Look.icon` path or Android overlay menu |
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
| MenuFeel | In-game | **Missing** |
| Smooth Experience | Nested App extras | **Missing** |
| L1/R1 on game page | Area step | `PadFocus.tabStep` unused |
| Y on game page | Play | Library Manage only |

---

## 5. Library UX

**Landed:** cover grid (3/4), filters, Find, banana background, setup card, Manage sheet, Build all…, status dots, pinned build card.

**Still unlike Peanuts Home:**

1. No **Not Supported Yet** / hidden-games chips.
2. No **Sort** control.
3. Loose dumps under originals still **do not appear as covers** (only via Build all…). Peanuts shows NSP/XCI as Build needed covers from the game folder scan.
4. Ready cover green ✓ leaf badge is weaker / absent vs Peanuts.
5. Filter-row density (Build all + Find + chips) still a bit busier than Peanuts’ chip row.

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
4. Sheet closes; **progress on cover strip + Building filter card + notification**. No dedicated Build page.
5. Optional **Import pack…** on the sheet (zip/folder) before first build.
6. **Build all…** bulk-queues from Home.

### Pocket flow (before this pass)

1. Setup: keys → **packs** folder + **originals** folder (two roots).
2. Library lists only settled packs (`…/<titleId>/game.3ds`); loose dumps only in Build queue.
3. Tap Build needed → **game details page**; Build opens **`BuildPage`** (New/Update modes, checkboxes, dual bars).
4. Compile is required (recompiler) — cannot be “copy import” like a finished Peanuts pack.

### Pocket flow (current)

1. Tap **Build needed** → **Manage/GameSheet** (Base + **Update** setting + Build primary).
2. Game page **Build settings**: Update setting (rebuild when stamped with an older Pocket Native) + Build/Rebuild.
3. One-game **Build / Update / Rebuild** starts Builder and returns to Home **Building** filter; progress on cover + pin + notification.
4. Home **Build all…** opens queue-only `BuildPage` (first builds + loose dumps); optional **Update all outdated…**.
5. Building cover tap stays on library progress (does not force Build page).

### Remaining simplification (do next)

| Step | Change | Why |
| --- | --- | --- |
| A | Scan **loose dumps as Build needed covers** (synthetic ids `dump:<path>`), Manage sheet Build starts that dump | Peanuts shows dumps as Home covers |
| B | Collapse UX copy: “Game folder” primary; packs vs originals as advanced / same-folder default | Peanuts one game folder mental model |
| C | ~~Retarget `BuildPage` as queue manager only~~ **Done** — Update is per-game; Build all… keeps the bulk queue | Matches Peanuts |
| D | Optional **Import pack** (prebuilt `Pocket Native/` folder from PC kit) as sheet action — copy/settle without recompile when `title.so` present | Closest to Peanuts Import pack |
| E | Keep capability gate (`Builder.judge`) but surface it on the sheet like Peanuts keys/firmware warnings | Same refusal UX |
| F | Update `START_HERE.md` / README Android section to match hub + sheet flow | Docs currently lag |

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
- Build/import UX slice: GameSheet-style Manage, Build all…, cover progress for one-game builds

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
| Build/import | `Launcher.java`, `LibraryPage.java`, `BuildPage.java`, `GameLibraryScan.java`, `Builder.java` | `GameSheet`, `Library`, `BuildPipeline`, `PackImportUi` |
| Game page | `GamePage.java`, `Launcher.java`, `PadFocus.java` | `GamePage`, `GameAreas`, `PadFocus.tabStep` |
| In-game | `frontend/src/menu.rs`, new `MenuFeel.java` | `ingame/Look`, `GameMenu`, `Rail`, `MenuFeel` |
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

### 12.3 In-game menu — `pis_*` + MenuFeel

**Peanuts:** `Look.icon` loads `pis_<name>` with REST/SELECTED/MENU inks. `MenuFeel` (`peanuts_panel` prefs): move/edge/select/tab/open/back → Haptics + optional sine tones. GameMenu / Rail call it on focus and confirm.

**Pocket today:** Rust `menu.rs` has Look colours + `step_back`; text rows only; no MenuFeel; `pis_*` unused.

**Fix (preferred path — stay in Rust menu short term)**

1. **Icons:** decode `pis_*` vectors once in Java (`Look` helper or asset bake) → pass bitmaps/IDs into native via existing JNI/bridge, or rasterize to PNG assets under `assets/` at pack time. Map row kinds: play/pause/panel/save-up/buttons/log/stop/settings/back.
2. **MenuFeel:** port `MenuFeel.java` into the **game** process (`Game` activity / shared prefs `peanuts_panel`: `menu_haptics` default on, `menu_sounds` default off). JNI hooks from `menu.rs` on focus step / activate / `step_back` / open.
3. App Settings › Feel: add “Menu sounds” (and ensure in-game haptics follow launcher Haptics off).
4. Medium term (optional): Android overlay `GameMenu`/`Rail` for pixel-identical chrome — not required if Rust paints `pis_*`.

**PR sequence:** (a) MenuFeel prefs + JNI ticks without icons; (b) `pis_*` blit on rows. Risk: game-process prefs + AudioTrack on low-end devices — keep sounds off by default.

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

**Pocket today:** Covers = settled `…/<titleId>/game.3ds` only. Loose dumps feed Build all… queue only (`dump:<path>`). Recompile remains mandatory.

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
