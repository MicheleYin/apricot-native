# Builds page / queue / Building-tab-only card

**Status:** implemented
**Peanuts:** v0.1.10-1 — `BuildsPage`, `BuildSteps`, `BuildQueue`, `BuildPercent`, `BuildTime`, `BuildPipeline`, `BuildHistory`  
**Wave:** 2 · **PRs:** 1  
**Out of scope:** BuildPill ([04](04-buildpill.md)), Screens Off ([05](05-screens-off.md))

## Goal

Peanuts-style **Builds** surface: full-screen **Now / History** with **step breakdown**, **Up next** queue management, entry from library / game page / notification. Compile-on-device stays mandatory. **Pinned build card only on Building filter** (today also on All).

**3DS remap:** Drop Switch NSP import / companion install steps. Stages ≈ preparing (copy/bake/update), compiler setup, recompiling, shaders & data, installing pack.

## Apricot files to touch

| File | Why |
|------|-----|
| `Launcher.java` | Queue/state; body swap like Settings; notification → Builds; open from cover |
| `LibraryPage.java` | Building-tab-only pinned card; tap → Builds |
| `Builder.java` | Enrich PROGRESS: `stage`, `stagePercent`, timestamps |
| `GamePage.java` | Build strip tap → Builds while building |
| `LauncherSecondDisplay.java` | Explain Builds focus |
| `docs/peanuts-ui-parity.md` | §8 — Builds page is back (not old BuildPage) |

## New files

`BuildsPage.java`, `BuildSteps.java` (3DS `NAMES[]`), thin `BuildQueue` view model, `BuildHistory.java`, `BuildTime.java` (v1 coarse ETA). No new Activities.

## Steps

1. Stage contract Builder → Launcher (~5 stages); keep `note` for detail.
2. Launcher snapshot API → `BuildSteps.Now` + queue view; refresh without full list rebuild every tick.
3. BuildsPage Now: header, overall %, step list, Up next, Remove from queue; Stop/cancel may be v1.1.
4. History thin v1: append on done/fail; Retry → existing rebuild path.
5. **Pinned card only when `FILTER_BUILDING`.**
6. Entry: Building cover / pin / FGS notification / GamePage live row → `BuildsPage.open(id)`; Back like Settings.
7. JVM tests: stage mapping, queue place labels, pinned omitted on All.
8. README Android launcher note.

## PR shape

One PR: telemetry + model + BuildsPage + Building-only pin + entry wiring + tests + doc.

## Dependencies

Hard: existing `startBuilds` / FGS / cover progress. Soft: dump titles in queue. Blocked separate: Screens Off header, BuildPill.

## Risks

Heuristic stages from note + compile callback · weak ETA · no cancel API · dual queue truth (don’t fork `buildQueue`) · live update churn.

The Builds page can pause or stop the active build, and a waiting game can move next, up, or down, or leave the queue. History can share or save a zip of that build's log. Stage reporting remains note-derived and ETA is coarse. Pause waits until the current step finishes.
