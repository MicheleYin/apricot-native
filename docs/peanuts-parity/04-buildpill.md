# BuildPill + animated Hammer

**Status:** implemented
**Peanuts:** v0.1.10-1 — `CoverMarks.BuildPill`, `CoverMarks.queued()`, `Hammer.java`, `Library.java` wiring  
**Wave:** 2 · **PRs:** 1

## Goal

On building covers: top-right **yellow BuildPill** with **animated Hammer** + percent fill. Queued: pale banana **hourglass + `#n`**. Percent/queue stay authoritative in `Launcher`. After this, **Strip stays on pinned build card only** (not on cover).

**Today:** bottom 4dp Strip + caption; queued = text only.

## Apricot files to touch

| File | Changes |
|------|---------|
| `LibraryPage.java` | Marks on `coverTile`; drop cover Strip; live `pill.percent()` |
| `Strip.java` | Pinned card only |
| `Motion.java` | Add `IN` interpolator for finish |
| `Launcher.java` | Pass `queuePlace` on `GameItem` |
| `docs/peanuts-ui-parity.md` | Building-cover marks landed |

## New files

`Hammer.java`, `CoverMarks.java` (scoped: `size`, `place`, `queued`, `BuildPill`). Defer Tape / ready round marks to Home stream.

## Steps

1. Port Hammer + BuildPill; wire `bn_*` / PocketUi colours.
2. `GameItem.queuePlace` from `buildQueuePlace`.
3. `coverTile`: queued → hourglass; active → BuildPill; `grow()` once per active target.
4. `updateLiveProgress` → `pill.percent()` (indeterminate → `-1`).
5. Optional `finish()` → green check before Ready re-render.
6. JVM: `Hammer.angle` / `give`, `CoverMarks.size`. Manual: 2-deep queue + motion-off still.

## Motion-off

Hammer `still(true)` · grow/finish snap · no animator on attach. Marks `IMPORTANT_FOR_ACCESSIBILITY_NO`; TalkBack on title line.

## PR shape

One PR (~400–650 LOC): Library BuildPill + Hammer (+ queue hourglass). Evidence: recording of hammer + `#2`.

## Dependencies

Home covers = integration surface · Builds queue data (no refactor) · broader Home marks independent.

## Out of scope

Ready green check / build-needed round mark · GamePage marks · full Tape.

The queued hourglass and active hammer/percent pill are landed and update live. Ready/New/Tape marks remain part of the separate Home stream.
