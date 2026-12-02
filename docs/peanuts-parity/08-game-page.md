# Game page behaviour

**Status:** planned  
**Peanuts:** v0.1.10-1 — `GamePage.java`, `GameAreas.java`  
**Wave:** 4 · **PRs:** 1  
**Out of scope:** Mods & Cheats, Companion, amiibo tiles

## Goal

Match Peanuts game-detail UX on **3DS areas only**:

- **Wide (≥600dp):** fixed left cover panel (~210dp) + right pane (tile hub or open area)
- **Phone:** cover + **tile grid** → full area page → B → tiles → Home
- **L1/R1** cycle open areas; **Y** Play/Build on ACTION_UP; **`pi_*` tiles** with live summary lines
- Dedicated **Build** area (space/time, update bake, `Builder.judge` warnings)

## Current Apricot gaps

One ScrollView stack · areas as list rows → full settings page (leaves overview) · no tile hub / pane model · L1/R1 only when settings page visible · Y partial · static descriptions · Build settings section under hub · second screen card thin on overview.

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

1. Area model + `step()` + `pi_*` icon names.
2. Refactor `GamePage.create` → `panel` + `pane` (wide) / phone top + tiles|area.
3. Tile hub grid; Advanced quiet full-width.
4. Open area without leaving game host — re-render pane; phone area page with Back.
5. Move `buildSettings()` into Build tile body.
6. Live tile summary lines from settings snapshot.
7. Centralize L1/R1/Y/B in `dispatchKeyEvent`; `cameFrom` tile focus.
8. Second-screen: tile/area/Play explain hooks ([09](09-second-screen.md)).
9. Trim hub “Game actions” into Files/Build where sensible.

## PR shape

One PR: (1) GameAreas3ds + tests, (2) layout/tiles/panel, (3) Launcher nav/keys/second display, (4) docs.

QA: phone tiles→area→B→B · Thor wide L1/R1 · ready vs build-needed Y · building strip.

## Dependencies

Key bar · Builds/judge warnings · second-screen explain · GameSettingsBridge snapshots.

## Risk

Large GamePage/Launcher diff — converge flags toward hub vs area on one host (avoid a third parallel page flag).
