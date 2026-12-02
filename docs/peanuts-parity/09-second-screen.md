# Secondary-screen explain

**Status:** planned  
**Peanuts:** v0.1.10-1 — `BottomScreen`, `BottomPanel`, `SettingsPage.explain*`, `GamePage.explain*`, `SettingsHelp`, `GameHelp`  
**Wave:** 4 · **PRs:** 1  
**Hardware:** AYN Thor / dual-screen handhelds

## Goal

Bottom companion explains **what has focus on the top screen** with Peanuts-like depth: long-form copy, live **Now** value, **app default** where relevant, section summaries with row rosters, game-page area/row/Play context. Do not change handoff when the game owns the 3DS bottom screen (`releaseForGame()`).

## Current coverage

| Surface | Today | Gap |
|---------|--------|-----|
| Home | LOGO / CARD | No EXPLAIN for filter/setup; thin card fields |
| Settings | EXPLAIN via focus | Missing defaults, section row roster, live refresh on value change |
| Game page | CARD on overview; partial in embedded settings | No tile/Play/Build/Files explain on overview |
| Play | releaseForGame before start | No launch “Starting…” panel (product call; likely out) |
| Build | BUILD mode | Mostly OK |

## New / touch

**New:** `SettingsHelp.java`, `GameHelp.java` (3DS copy maps; revive SettingsHelp beyond Copy alias).  
**Core:** `Launcher.secondDisplayState`, `LauncherSecondDisplay` (State / bindExplain).  
**Wiring:** `SettingsPage` live refresh + section explain; `GamePage` + Launcher focus (`onAreaFocused`, `onPlayFocused`, …).  
**Docs/tests:** JVM help maps; precedence test; `peanuts-ui-parity.md`.

## Steps

1. Catalog PageModels/Copy vs Peanuts SettingsHelp; add GameHelp; define `deflt` strings.
2. Router priorities: dialogs → game areas → settings → home card; add game overview focus states.
3. Settings depth: section roster, refresh on toggle/value without refocus, defaults.
4. Game page: focus callbacks → area lines + GameHelp; hide Now for action rows.
5. Panel polish: Now/default chips; optional section sub-list phase 2.
6. Home: keep CARD; optional enrich / chrome explain later.
7. Play: document intentional release; optional Starting panel = separate product PR.
8. Tests + doc status.

## PR shape

One PR, commits: (A) help maps, (B) Settings depth, (C) Game page wiring, (D) tests/docs.  
Split only if heavy: Settings then Game page.

## Dependencies

Settings focus mostly done · Game page focus hooks ([08](08-game-page.md)) · ScreenRole / bottom-screen pref · BY_VALUE/Smooth orthogonal · Play handoff hard constraint.

## Order inside stream

Settings explain depth first → game page explain → optional Home chrome.
