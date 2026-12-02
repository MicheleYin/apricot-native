# Home views / sort / behaviour

**Status:** planned  
**Peanuts:** v0.1.10-1 — `HomeViews`, `HomeDock`, `HomeOrder`, `HomeShelf`, `FlipCovers`, `CoverMarks`, `LibrarySort`, `Library.java`, `HOME.md`  
**Wave:** 3 · **PRs:** 1–2 staged

## Goal

Five **views** (Grid / Row / Compact / Carousel / Covers), **sort** modes, phone **dock** (Find / Sort / View), **Continue** + **New**, **ZL/ZR** letter jump (+ letter rail), **FlipCovers** on view change, corner **cover marks** (ready / update / build / queue / New). Keep 3DS filter semantics. **Do not** implement BuildPill here (see [04-buildpill.md](04-buildpill.md)).

**Today:** Grid only; Find + chips in-page; hard-coded building-first A–Z; status text under tile; no view/sort prefs, dock, letter jump, or marks.

## Apricot files to touch

`LibraryPage.java`, `Launcher.java`, `LibraryReadiness.java`, `LibraryCovers.java`, `PocketUi` / `Motion` / `Haptics`, `LauncherSecondDisplay.java`, `PageModels` / `SettingsPage` / `Copy`, `RecentGames` / `RecentGameHistory`.

## New files

Pure-Java first (JVM tests): `HomeViews` (or `LibraryHomeViews`), `LibrarySort`, `HomeOrder`, `HomeShelf`, `FlipCovers`, `CoverMarks` (no `BuildPill` — static building mark + existing strip), `LibraryDock`, minimal `PlayLedger` (lastPlayed / added / playMs). Optional: `LetterRail`, split pane.

Tests: `HomeViewsTest`, `LibrarySortTest`, `HomeOrderTest`, `HomeShelfTest`.

## Steps

1. Data: `LibraryItem` model; prefs `library_sort` / `library_view` / grouped / zoom; `PlayLedger` + launch hooks.
2. Sort: replace inline sorts with `LibrarySort`; building-first on All preserved.
3. Views: refactor `LibraryPage.render()` per mode; Grid default; then Row/Carousel (`HomeShelf`), Compact, Covers + name bar.
4. Header + phone dock: Find/Sort/View; scroll-hide dock; persist + FlipCovers.
5. Continue pill + `HomeOrder.isNew` + New mark.
6. Cover marks (not BuildPill); accessibility on title line.
7. Input: L/R filters; ZL/ZR letter jump when A–Z; optional LetterRail.
8. Tablet split pane when not dual-screen; pinch zoom prefs.
9. Docs / settings copy; refresh `peanuts-ui-parity.md` §5.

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
