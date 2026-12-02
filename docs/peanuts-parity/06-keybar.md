# Key bar glyphs (A/B/X/Y)

**Status:** implemented
**Peanuts:** v0.1.10-1 — `PadGlyphs`, `Pads`, `Library.keyBar` / `keyHint`, `BottomPanel.KeyGlyph`, `BottomScreen.keyGlyph`  
**Wave:** 1 · **PRs:** 1

## Goal

With a gamepad connected, **Home** and **Game page** show a Peanuts-style **console footer**: circular face-button glyphs beside action words. Glyphs follow the **physical pad** (Sony → PlayStation shapes; else A/B/X/Y letters). Touch-only: no footer. Settings Nintendo/Xbox touch pref must **not** drive launcher glyphs.

## Apricot implementation

Physical-pad glyphs, hotplug refresh, Home A/X/Y hints, and the Game Y/B footer are implemented. X opens Settings on Home; Sony pads draw PlayStation shapes.

## New / touch

| Layer | Files |
|-------|--------|
| New | `PadGlyphs.java`, `KeyGlyph.java`, `PadGlyphsTest` |
| Pads | `Pads.java` — `style`, external-first `pad()`, multi-callback `watch` |
| Chrome | `PocketUi` — `keyBarLine`, `keyGlyph`, `keyHintRow` |
| Home | `LibraryPage`, `Launcher` (selection, Pads.watch, refresh) |
| Game | `GamePage`, `Launcher` overview |
| Docs | `peanuts-ui-parity.md` |

## Steps

1. Foundation: PadGlyphs + KeyGlyph; Pads.style/watch; Launcher `refreshPadChrome()`.
2. Home keyBar when pad + wide (~600dp): A/X/Y bind to Play/Manage/Build and Settings per readiness; taps = existing callbacks.
3. Game page footer when pad: Y = primary Play/Build; B = close; optional L1/R1 later with Game page stream.
4. JVM PadGlyphs tests pass; manual Thor hotplug DS4 vs letters remains.

## PR shape

One PR (~400–700 LOC), commits: (1) foundation, (2) Home bar, (3) Game footer.

## Dependencies

Existing chords unchanged (visual + tap only). Soft with Game page L1/R1. Second-display glyphs optional later.

## Non-goals

Settings hub footers · Manage sheet · pause menu · bitmap `pg_*` (Canvas KeyGlyph only).
