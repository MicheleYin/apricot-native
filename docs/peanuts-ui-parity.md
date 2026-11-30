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
| Build / import | **No Build page** — `GameSheet` → cover strip + notification | `BuildPage` multi-select queue still exists; one-game path now sheet → cover |

---

## 1. Screen inventory

| Peanuts screen | Pocket equivalent | Status |
| --- | --- | --- |
| Home / library grid (`Library.java`) | `LibraryPage` + `Launcher` | **Closer** — cover grid, banana bg, Y/long-press Manage, Build all…, empty setup; missing Not Supported / hidden filters, sort |
| Settings shell (hub / sidebar / drawer) | `SettingsPage` + `SettingsShell` | **Matched modes** — tablet hub tiles, wide sidebar+detail, phone page+drawer (same thresholds as Peanuts); Pocket maps 3DS sections |
| Settings search sheet | `SettingsPage.openSearch` | **Close** |
| Game page (`GamePage` + `GameAreas`) | `GamePage` | **Partial** — missing Mods & Cheats, Companion area, L1/R1 step, Y-to-Play, Back-to-tiles nesting |
| Per-game settings | Host-driven `SettingsPage` | **Closer** — icons on rows; value-dependent icons thin |
| Build progress | Cover strip + pinned card + notification | **Closer** — one-game Build stays on Home; **Build all…** still uses `BuildPage` |
| GameSheet / Manage | `showGameManageSheet` | **Closer** — Base + Play/Build/Rebuild actions; missing Update/DLC/companion/import-pack rows (3DS remap) |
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

### Pocket flow (this pass — first slice)

1. Tap **Build needed** → **Manage/GameSheet** (Base path + Build primary).
2. One-game **Build/Rebuild** starts Builder and returns to Home **Building** filter; progress on cover + pin + notification.
3. Home **Build all…** opens the existing multi-game `BuildPage` (queue / originals scan).
4. Building cover tap stays on library progress (does not force Build page).

### Remaining simplification (do next)

| Step | Change | Why |
| --- | --- | --- |
| A | Scan **loose dumps as Build needed covers** (synthetic ids `dump:<path>`), Manage sheet Build starts that dump | Peanuts shows dumps as Home covers |
| B | Collapse UX copy: “Game folder” primary; packs vs originals as advanced / same-folder default | Peanuts one game folder mental model |
| C | Retarget `BuildPage` as **queue manager only** (Build all / Update all); never primary one-game path | Matches Peanuts |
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

### Next implementation PRs

1. **Loose dumps as library covers** + dump Build from Manage sheet (build-import A/B).
2. **Game page** L1/R1 / Y-to-Play / Mods·Cheats·Companion / Back-to-tiles.
3. **In-game** `pis_*` + MenuFeel; keyboard sheet parity.
4. **Settings polish** — Smooth Experience, value-dependent icons, About art.
5. **Library polish** — Not Supported / hidden / sort; Ready ✓ badge.
6. **Import pack** path for PC-built packs (D).
7. Side-by-side screenshot checklist; document intentional 3DS-only diffs.

---

## 10. Files to touch

| Workstream | Pocket | Peanuts reference |
| --- | --- | --- |
| Build/import | `Launcher.java`, `LibraryPage.java`, `BuildPage.java`, `GameLibraryScan.java`, `Builder.java` | `GameSheet`, `Library`, `BuildPipeline`, `PackImportUi` |
| Game page | `GamePage.java`, `Launcher.java` | `GamePage`, `GameAreas` |
| In-game | `frontend/src/menu.rs`, optional Android overlay | `ingame/Look`, `GameMenu`, `Rail`, `MenuFeel` |
| Keyboard | `GameKeyboard.java`, `frontend/src/keyboard.rs` | `TextInput` |
| Settings | `PageModels.java`, `SettingsPage.java` | `SettingsSections`, `LibrarySettings`, `SmoothItems`, `AboutPage` |

---

## 11. Non-goals

- 3DS dual-screen layout engine stays.
- Packs vs originals storage may remain under the hood; UX should not force two folders for the happy path.
- Do not rewrite the emulator host into Peanuts’ Switch stack.
- Switch-only concepts (NSP/XCI, Miis, docked Switch, MetalFX) are remapped or omitted.
