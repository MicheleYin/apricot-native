# Game page behaviour

**Status:** implemented
**Peanuts:** v0.1.10-1 — `GamePage.java`, `GameAreas.java`  
**Wave:** 4 · **PRs:** 1  
**Out of scope:** Mods & Cheats, Companion, amiibo tiles

## Goal

Match Peanuts game-detail UX on **3DS areas only**:

- **Wide (≥600dp):** fixed left cover panel (~210dp) + right pane (tile hub or open area)
- **Phone:** cover + **tile grid** → full area page → B → tiles → Home
- **L1/R1** cycle open areas; **Y** Play/Build on ACTION_UP; **`pi_*` tiles** with live summary lines
- Dedicated **Build** area (space/time, update bake, `Builder.judge` warnings)

## Implemented

Wide layout keeps the game panel beside the area pane; phone uses a cover header and area tile grid. Settings, Build, Saves, Files, and Help open as nested pages; B returns to tiles. Build and file/removal actions live in their own areas, settings no longer falls back to a modal, and area tiles use settings snapshot summaries.

Per-game setting rows now flow together in one card without nested section navigation or subsection headings. The shared app toolbar supplies the single Back control; area pages keep only their area title.

Installed-game cards open the game page from Details, long-press, or Y; Build starts directly for a build-needed pack. The installed-game Manage sheet is removed. Loose original dumps retain their dedicated Build sheet, while deleting a retained original dump is available under Files.

Files shows the game/pack, save, and build/shader folder locations and chooser actions inline, rather than routing through a second Game folders page.

Settings search shares the section header row (and the phone drawer button) instead of occupying a search-only row; the controls have 48dp touch targets. Game-area subtitles are shown under their titles with extra vertical spacing on narrow screens.

Note: `peanuts-ui-parity.md` §12.1 understates existing key wiring; **structural** gap is the real work.

## 3DS area set (`shown`)

Graphics · Game options · Controls · Saves · **Build** · Files · Help · Advanced  
(omit MODS / COMPANION / AMIIBO)

## Files

| Role | Path |
|------|------|
| Layout | `GamePage.java` |
| Catalog | **New** `GameAreas3ds.java` |
| Nav / keys | `Launcher.java`, `LauncherNav.java` |
| Second screen | `LauncherSecondDisplay.java` |
| Reuse | `PadFocus`, `Icons`, `PocketUi`, `GameSettingsBridge` |
| Tests | `GameAreas3ds` step JVM; PadPanel as needed |
| Docs | `peanuts-ui-parity.md` §7 / §12.1 |

## Steps

- [x] Add an ordered 3DS-only area model with circular L1/R1 stepping.
- [x] Add wide game-panel + area-pane layout and phone cover + tile hub.
- [x] Render areas as tiles, with Advanced quiet and full-width.
- [x] Open settings, Build, Saves, Files, and Help as nested pages with Back to tiles.
- [x] Move build controls under Build; show folder locations inline and keep move/pin/remove under Files.
- [x] Remove the installed-game Manage sheet; route Details/long-press/Y to the game page and keep original-dump Build separate.
- [x] Put retained original-dump deletion under Files.
- [x] Show live setting values on tiles and route focus explanations to the companion.
- [x] Keep Y on release, B/Back navigation, and controller glyphs.
- [ ] Manual phone and AYN Thor layout/focus QA.

## PR shape

One PR: (1) GameAreas3ds + tests, (2) layout/tiles/panel, (3) Launcher nav/keys/second display, (4) docs.

QA: phone tiles→area→B→B · Thor wide L1/R1 · ready vs build-needed Y · building strip.

## Dependencies

Key bar · Builds/judge warnings · second-screen explain · GameSettingsBridge snapshots.

## Risk

Large GamePage/Launcher diff — converge flags toward hub vs area on one host (avoid a third parallel page flag).

L1/R1 wraps through the 3DS catalog, Y remains ACTION_UP-only, and focus explain hooks feed the second screen. Manual phone/Thor navigation and layout QA remains.
