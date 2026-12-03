# Secondary-screen explain

**Status:** partially implemented
**Peanuts:** v0.1.10-1 — `BottomScreen`, `BottomPanel`, `SettingsPage.explain*`, `GamePage.explain*`, `SettingsHelp`, `GameHelp`  
**Wave:** 4 · **PRs:** 1  
**Hardware:** AYN Thor / dual-screen handhelds

## Goal

Bottom companion explains **what has focus on the top screen** with Peanuts-like depth: long-form copy, live **Now** value, **app default** where relevant, section summaries with row rosters, game-page area/row/Play context. Do not change handoff when the game owns the 3DS bottom screen (`releaseForGame()`).

## Current coverage

| Surface | Today | Gap |
|---------|--------|-----|
| Home | LOGO / CARD | No EXPLAIN for filter/setup; thin card fields |
| Settings | EXPLAIN via focus | Device and per-game rows share displayed-value/default labels; section rosters included |
| Game page | EXPLAIN on focused tile/Play/action; area/setting explanations and A/Y/B/L/R hints | Manual focus/precedence QA remains |
| Play | releaseForGame before start | No launch “Starting…” panel (product call; likely out) |
| Build | BUILD mode | Mostly OK |

## New / touch

**New:** `GameHelp.java`, `SettingsDefaults.java`; `SettingsHelp.java` supplies shared section-roster formatting and legacy fallbacks.
**Core:** `Launcher.secondDisplayState`, `LauncherSecondDisplay` (State / bindExplain).  
**Wiring:** `SettingsPage` live refresh + section explain; `GamePage` + Launcher focus (`onAreaFocused`, `onPlayFocused`, …).  
**Docs/tests:** JVM help maps; precedence test; `peanuts-ui-parity.md`.

## Steps

- [x] Add 3DS `GameHelp` copy, app defaults, and shared roster helpers.
- [x] Explain focused game tiles and Play/Build, plus the active game area.
- [x] Explain focused Build, Files, Saves, and Help actions without a misleading Now value.
- [x] Use the same `SettingsPage.valueLabel/defaultLabel` path for device and game rows; keep live value refresh.
- [x] Preserve dialog → game area/settings → Home card precedence and the game handoff.
- [ ] Add a precedence test and run manual AYN Thor dual-screen focus/refresh QA.

Home explain remains out of scope; launch “Starting…” remains a separate product decision.

## PR shape

One PR, commits: (A) help maps, (B) Settings depth, (C) Game page wiring, (D) tests/docs.  
Split only if heavy: Settings then Game page.

## Dependencies

Settings focus mostly done · Game page focus hooks ([08](08-game-page.md)) · ScreenRole / bottom-screen pref · BY_VALUE/Smooth orthogonal · Play handoff hard constraint.

## Order inside stream

Settings explain depth first → game page explain → optional Home chrome.
