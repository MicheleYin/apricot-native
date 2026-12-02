# Home views / sort / behaviour

**Status:** partial — the core views, sort choices, Home toolbar actions, and portrait-phone dock are implemented; the remaining parity items are listed below.
**Peanuts:** v0.1.10-1 — `HomeViews`, `HomeDock`, `HomeOrder`, `HomeShelf`, `FlipCovers`, `CoverMarks`, `LibrarySort`, `Library.java`, `HOME.md`  
**Wave:** 3 · **PRs:** 1–2 staged

## Goal

Five **views** (Grid / Row / Compact / Carousel / Covers), **sort** modes, phone **dock** (Find / Sort / View), **Continue** + **New**, **ZL/ZR** letter jump (+ letter rail), **FlipCovers** on view change, corner **cover marks** (ready / update / build / queue / New). Keep 3DS filter semantics. **Do not** implement BuildPill here (see [04-buildpill.md](04-buildpill.md)).

**Implemented:** Grid / Row / Compact / Carousel / Covers (including Peanuts-style responsive Compact columns and smaller Compact cards); persisted view and sort; Last played / Name A-Z / Recently added / Play time; building-first order; toolbar Find / Sort / View and folder actions; a bottom dock on portrait phones; count-bearing underline tabs; a single-sheet Sort picker; Continue when a played, ready game is available; play-time tracking.

**Remaining:** A Home-view / grouped-sort setting, New cover marks, ZL/ZR letter jump (+ letter rail), FlipCovers transitions, pinch zoom, tablet split pane, and the Not Supported / hidden-game filters. BuildPill remains a separate workstream.

## Apricot files to touch

`LibraryPage.java`, `Launcher.java`, `LibraryReadiness.java`, `LibraryCovers.java`, `PocketUi` / `Motion` / `Haptics`, `LauncherSecondDisplay.java`, `PageModels` / `SettingsPage` / `Copy`, `RecentGames` / `RecentGameHistory`.

## New files

Pure-Java first (JVM tests): `HomeViews` (or `LibraryHomeViews`), `LibrarySort`, `HomeOrder`, `HomeShelf`, `FlipCovers`, `CoverMarks` (no `BuildPill` — static building mark + existing strip), `LibraryDock`, minimal `PlayLedger` (lastPlayed / added / playMs). Optional: `LetterRail`, split pane.

Tests: `HomeViewsTest`, `LibrarySortTest`, `HomeOrderTest`, `HomeShelfTest`.

## Steps

1. **Done:** Persisted view/sort, play ledger, building-first sort order, five library views, and Continue.
2. **Done:** Find / Sort / View toolbar actions and portrait-phone dock; underline tabs with state counts and L1/R1 filter stepping.
3. **Remaining:** `HomeOrder.isNew`, New marks, FlipCovers transitions, ZL/ZR letter jump, optional LetterRail, tablet split pane, and pinch zoom.
4. **Docs:** Keep this plan and `peanuts-ui-parity.md` §5 current as remaining work lands.

## PR shape

One branch `cursor/home-library-peanuts-…`, either one PR with staged commits or stack:

- **PR A:** data/sort/views grid+compact+covers/dock  
- **PR B:** row/carousel/split/marks/letter jump/FlipCovers/Continue  

## Dependencies

| Item | Notes |
|------|--------|
| BuildPill | Separate; keep strip + simple mark here |
| Key bar | Soft; Row/Carousel wide hints |
| Not Supported | Optional; don’t block views/sort/dock |

## Risks

No play-time ledger today → ship `PlayLedger` v1 · FlipCovers + full re-render · Thor dual-screen vs dock/split · controller focus on shelf.
