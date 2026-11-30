# Pocket UI → Peanuts UI parity

Comparison of [igawa6/peanuts-native](https://github.com/igawa6/peanuts-native) (Android launcher + in-game panel) against Pocket Native (Android launcher + Rust in-game overlay), ignoring Switch vs 3DS platform differences. Goal: Pocket should feel like Peanuts down to icons, interactions, type sizes, and navigation.

Peanuts was cloned for this review at `/agent/repos/peanuts-native` (upstream `main` as of 2026-11-30).

---

## Architecture at a glance

| Layer | Peanuts | Pocket today |
|---|---|---|
| Launcher | Full Android Java UI under `dev.nxnative.android` + Peanuts overlay `dev.peanuts.ui` | One file: `scripts/android/java/.../Launcher.java` (~1.7k lines), programmatic views |
| Design system | `Ui.java` / `PUi.java` + `colors.xml` + `themes.xml` + vector icons | Hard-coded black/blue, no shared widgets, no icon set |
| Settings | Ten sections (sidebar / tiles / drawer) via `SettingsPage` + `SettingsSections` | Flat “Device” page with 6 choices; most settings only in-game |
| Game page | Area tiles + cover panel (`GamePage` / `GameAreas`); upstream tabs still exist under the hood | List row → plays immediately; long-press pins shortcut |
| In-game UI | Game menu + quick menu (`InGamePanel` / `SidePanel` / Peanuts `Rail`), focus frame, B closes | Rust overlay menu (`frontend/src/menu.rs`), blue panel over paused game |
| Keyboard | Android soft keyboard dialog (`TextInput.java`) over the game | Software keyboard drawn on the bottom screen (`frontend/src/keyboard.rs`) |
| Controller nav | `PadFocus`: D-pad moves focus, A confirms, **B = Back**, L1/R1 tabs | Launcher: none. In-game: d-pad/A/B in Rust menu only |
| Icons | ~94 `pi_*` shell/kernel vectors + `ic_*` chrome; emoji fallback | No icons; text buttons / list rows |
| Fonts | System sans, explicit sp/weights (24/18/15/13/12) | Launcher: default. In-game: baked Rounded M+ atlas (`menu.font`) |

---

## Visual & interaction differences

### 1. Palette and surfaces

**Peanuts** (`android/app/src/main/res/values/colors.xml`, night variant):

- Cream background `#FFF6E0`, card `#FFFDF6`, banana primary `#FFD43B`, peel-brown text `#3B2A1A`, gold accent `#9A6400`, leaf green `#1E5B3A`
- Cards: 20 dp corners, 1 dp hairline stroke, 18 dp padding, 12 dp between cards
- Buttons: 48 dp tall, 14 dp corners, 15 sp semibold; primary = banana
- Theme: `Theme.Banana` (Material light / night)

**Pocket launcher**:

- Flat black background, blue `#2F6FE0` / grey `#3A3A3A` buttons, white/grey text
- No cards, no ripples, no theme resource beyond `icon_background`
- Top bar of equal-weight text buttons (Update / Add game / Build games / Device)

**Plan:** Port Peanuts’ token set into Pocket resources (`colors.xml`, `themes.xml`, night). Keep Pocket branding (name, logo, peanut→pocket swap later) but match radii, gutters (20 dp / 16 on narrow), type scale, and card/button geometry exactly via a `PUi`-style helper (copy `dev.peanuts.ui.PUi` patterns into `io.github.pocketnative.ui`).

### 2. Icons

**Peanuts:** `peanuts/scripts/icons.py` generates `pi_*.xml` (shell stroke + kernel fill, theme attributes `pnIconInk` / `pnIconKernel`). Rows use `Icons.tile()` instead of emoji when a matching icon exists. Header chrome uses tinted `ic_*.xml`.

**Pocket:** none.

**Plan:**

1. Vendor the icon generator (or copy the drawable set) under `scripts/android/res/` / a Pocket `icons.py`.
2. Remap Peanuts names that are Switch-specific; keep shared ones (`folder`, `settings`, `controller`, `gauge`, `play`, `search`, `driver`, `clock`, …).
3. Add a Pocket brand mark in the same shell/kernel style (replace peanut).
4. Wire every settings row and nav entry through an `Icons`-equivalent so tiles match Peanuts’ 36 dp tile / 22 dp glyph inset.

### 3. Typography

**Peanuts (`PUi`):** page title 24 sp / weight 800; heading 18/700; body 15/400; small 13/400 secondary; section label 12 sp caps; buttons 15 sp; line spacing 1.1.

**Pocket launcher:** ad-hoc 13–18 sp, default typeface, no weights.

**In-game Pocket:** custom atlas (Rounded M+), two sizes (`BIG`/`SMALL`), row height 19 px in a 640×480 overlay — looks nothing like Peanuts’ side panel.

**Plan:** Launcher adopts Peanuts sp/weights via shared helpers. In-game overlay (Phase C) either (a) restyles the Rust menu colors/spacing toward Peanuts’ dark panel (`#202124` sheet, banana focus `#FFD54F`) or (b) longer-term ports a Java side panel like Peanuts for Android only and keeps the Rust menu for Linux handhelds.

### 4. Launcher information architecture

**Peanuts Home:** banana-grid library of game covers, profile button, Settings entry (controller X shortcut), search/sort, play-time, readiness, build queue, etc.

**Peanuts Settings:** ten sections — Library, Console, Graphics, Controls, Screens, Users, App, Help, Developer, About — with per-row icons and value-dependent icons (`SettingsSections.BY_VALUE`).

**Peanuts game page:** tabs (Performance / Game / Saves / …), Play CTA, chevron rows, toggles, recommended presets.

**Pocket Home:** `ListView` of icons + names; four bar buttons.

**Pocket “Device”:** Orientation, Touch controls, Aspect ratio, Resolution, Smooth scaling, Screens (second display), Copy logs, version note.

**Pocket in-game menu (where most settings live):** Display, Performance, Controls, Advanced (~36 toggles), Button mapping, Resume/Reset/Quit.

**Plan — migrate settings into launcher sections** (Peanuts layout, Pocket-relevant rows):

| Peanuts section | Pocket content to place there |
|---|---|
| Library | Game / pack folders, Add game, Build games, Free space / storage, Rescan |
| Graphics | Resolution, Smooth scaling, Aspect, defaults for frame cap / power (today only in-game) |
| Controls | Touch controls on/off, A/B layout, button mapping entry, rumble if/when added |
| Screens | Orientation, second-display / one-screen flag, rotation |
| App | Update check, haptics (new), start/feel polish |
| Help | Copy / share logs, readiness-style device notes, Q&A |
| About | Version, credits, licenses |
| Console / Users / Developer | Only add when Pocket gains firmware/keys/users/advanced-tester surfaces; until then omit or fold Advanced into a single Developer page that deep-links “open in-game Advanced” |

Per-game page: stop auto-playing on tap; open a Peanuts-style game sheet (Play + tabs for this game’s overrides that today live in `GameSettings` / `titles/` / in-game Advanced).

### 5. In-game panel vs overlay

**Peanuts:** `InGamePanel` (game menu + quick menu) over a *running* game; tabs Performance / Display / Controls / General (+ Mods); left rail (`Rail`); solid `pis_*` icons. Sheet tokens (`Look.java`): `SHEET 0xF5202124`, text `#E8EAED`, quiet `#B0B3B8`, focus yellow `#FFD54F`, peanut brown `#4A3920`, tan `#CDB48C`, scrim `0x66000000`; open 240 ms / close 180 ms.

**Pocket `menu.rs`:** centered ~400×448 panel; game *paused*; FN opens; B backs out of subpages then resumes; blue `PANEL [13,20,32]` / `EDGE [40,110,210]` / `HIGHLIGHT [24,64,124]`.

**Plan:**

- **Short term:** restyle Rust menu colors/focus/headers toward Peanuts `Look` tokens; keep pause-on-open (3DS dual-screen makes a live overlay harder on handhelds).
- **Android medium term:** optional Java side panel for phone/tablet (Peanuts interactions), same `settings.toml` / per-game files.
- **Linux handhelds:** keep Rust menu; share design constants.

### 6. Keyboard

**Peanuts:** system IME in a `PadFocus.Builder` dialog; B/Back cancels; OK confirms; used for Switch keyboard applet and name fields.

**Pocket:** full on-screen QWERTY/numpad drawn on the bottom 3DS screen (`keyboard.rs`) — appropriate for dual-screen handhelds and titles that expect a bottom-screen keyboard.

**Plan:** Keep the bottom-screen keyboard for gameplay (it mirrors the console). For *launcher* text fields (search, rename, filters), use Peanuts-style dialog + IME + B-to-cancel. Optionally on phone-only Android builds, offer IME dialog as an alternate for the in-game name field (`EditName`) while keeping the drawn keyboard on dual-screen devices.

### 7. Focus, haptics, motion

**Peanuts:** `PadFocus.frame` (white/dark ring + accent fill, 14 dp radius); `Feel` haptics on row/switch/button/tab; `Motion` enter animations; `PagePlace` restores scroll/focus after rebuild; `FocusFrame` fixes scrolled one-line buttons.

**Pocket:** none in the launcher; Rust menu highlights a row in blue fill only.

**Plan:** Port `PadFocus` + `Feel` + page-place into Pocket’s Android UI. Map B → back at every level (see Back/B below). Add the same focus ring constants to the Rust menu highlight for visual parity on handhelds.

---

## Back / B button (bug + fix plan)

### What Peanuts does

- `PadFocus.isBack` = `KEYCODE_BUTTON_B`
- `MainActivity.dispatchKeyEvent`: when on Settings / game page / advanced, B → `onBackPressed()` and **consume**
- `onBackPressed`: Release page → `SettingsPage.onBack` (section → tiles) → close advanced → leave settings → else exit
- Dialogs: `PadFocus.Builder` OnKeyListener cancels on B
- In-game: Back / edge swipe opens menus via `InGamePanel.back`; B closes / steps back — never finishes while nested
- Handheld quirk (AYN Thor): controller-sourced `KEYCODE_BACK` (not `FLAG_FALLBACK`) opens game menu on press / quick menu on hold, so Home doesn’t dump to the Android launcher (`InGamePanel.backKey`)

### What was wrong in Pocket

1. **Launcher:** no `dispatchKeyEvent` for B; only Device/Build handled system Back — elsewhere `super` exited the app.
2. **In-game:** gesture / predictive Back often calls `onBackPressed` **without** a native `KEYCODE_BACK`. Unoverridden NativeActivity **finished the game**. Separately, mapping Back→FN meant a phone Back while on Advanced/Buttons closed the *whole* menu instead of one level (FN tap always Resume).
3. **Keyboard:** typing loop ignored FN/Back, so system Back did nothing useful while the OSK was open.

### Fix (Phase 0 — in this branch)

| Surface | Change |
|---|---|
| `Game.onBackPressed` + native `menuBack` | Sets `input::MENU_BACK`; never `finish()`. |
| `android` key handler | `KEYCODE_BACK` consumed as `MENU_BACK` (not FN), so KeyEvent + `onBackPressed` cannot open-then-close in one press. |
| Frontend | Menu closed → open; menu open → synthetic B (one level); typing → cancel (button 0); touch-edit → done. |
| `Launcher` | `BUTTON_B` backs out of Device/Build. |

Still to do later: PadFocus-style B on launcher dialogs; Thor-style controller-Back hold for a quick menu once Pocket has one; section stack like `SettingsPage.onBack` when Settings is multi-page.

---

## Migration phases

### Phase 0 — Navigation correctness (this PR starts here)

- Stop Game activity from finishing on system Back; route to menu back/open.
- Capture B and Back in the launcher for Device/Build (and dialogs).
- Document parity targets (this file).

### Phase 1 — Design system skeleton

- Add `colors.xml` / `themes.xml` / night (Peanuts tokens, Pocket label).
- Add `ui/PUi.java` (or Kotlin-free Java copy of helpers): text, card, button, header, setting row, icon button, ripple, dp.
- Apply theme to `AndroidManifest`; rebuild Home chrome with header + icon buttons (not four grey bars).

### Phase 2 — Icons

- Import `icons.py` + `pi_*` / `ic_*` drawables; Pocket mark.
- `Icons.java` + wire Setting tiles and nav.

### Phase 3 — Settings IA

- Replace Device with sectioned Settings (Library, Graphics, Controls, Screens, App, Help, About).
- Move Device fields into the right sections; surface high-value in-game defaults (frame cap, power, layout) as global defaults with “per-game overrides in-game” notes.
- PadFocus + Feel + PagePlace.

### Phase 4 — Library & game page

- Cover grid (or rich rows) instead of bare ListView.
- Game page with Play CTA + tabs for per-game overrides / logs / rebuild.
- Tap opens page; Play starts (Peanuts behavior).

### Phase 5 — In-game visual parity

- Restyle Rust menu colors/type/focus to Peanuts panel tokens.
- Align help-line and section header sizes; banana focus on selected row.
- Optional Android Java SidePanel later.

### Phase 6 — Polish

- Haptics, enter motion, drawer/sidebar for Settings, search in Settings (`SettingsSearch`), value-dependent icons.
- Launcher keyboard dialogs for search/rename.
- Regression pass: B/Back at every depth; no accidental `finish()`.

---

## File map (where to work)

| Concern | Peanuts reference | Pocket target |
|---|---|---|
| Tokens / widgets | `.../Ui.java`, `.../peanuts/ui/PUi.java`, `res/values/colors.xml` | `scripts/android/java/.../ui/`, `scripts/android/res/values/` |
| Icons | `peanuts/scripts/icons.py`, `.../peanuts/ui/Icons.java` | same paths under Pocket |
| Settings sections | `.../peanuts/ui/SettingsSections.java`, `SettingsPage.java` | new Pocket Settings UI |
| Pad / Back | `PadFocus.java`, `MainActivity.dispatchKeyEvent` | `Launcher.java`, new `PadFocus.java` |
| In-game Back | `GameActivity.onBackPressed` → panel | `Game.java` + `android/src/lib.rs` / `frontend` |
| In-game menu look | `SidePanel.java`, `PanelLook.java`, `peanuts/ingame/Look.java` | `frontend/src/menu.rs`, `font.rs` |
| Soft keyboard (launcher) | `TextInput.java` | new dialog helper |
| Soft keyboard (game) | n/a (IME) | keep `frontend/src/keyboard.rs` |

---

## Out of scope (platform, not UI chrome)

- Switch companions, Miis, Vulkan upscalers, NUP/pack pipeline, second-screen Switch companions — only borrow UX patterns when Pocket has an analogue (e.g. dual displays → Screens section).
- Replacing the Rust handheld frontend with Java.

---

## Success criteria

- Someone who knows Peanuts recognizes Pocket’s launcher structure, type scale, icon tiles, and B-to-go-back without being told.
- System Back and controller B never finish an activity while a nested page, dialog, or in-game menu level is open.
- Settings that today hide in the in-game Advanced list have a clear home in launcher sections or on the game page, with the same labels/icons/spacing as Peanuts rows.
