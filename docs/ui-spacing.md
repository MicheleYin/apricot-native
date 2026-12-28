# UI spacing

Launcher padding and gaps follow `PocketUi`. New screens use these values.
A screen that still matches Peanuts keeps the Peanuts number listed under
Exceptions.

## Scale

`SPACE_1` 4, `SPACE_2` 8, `SPACE_3` 12 (`GAP`), `SPACE_4` 16, `SPACE_5` 20,
`SPACE_6` 24 (`SECTION_GAP`), `SPACE_8` 32.

## Page

- Side gutter is `SPACE_5`. Use `SPACE_4` when the screen is under 360dp wide.
- Top inset is `PAGE_TOP` (4). Bottom inset is `PAGE_BOTTOM` (20), plus the
  system bar.
- The first block under a page header or a game-area header starts `SPACE_2`
  below that header.
- Cards and other blocks on a page are `SPACE_2` apart.
- A section label is `SECTION_GAP` below the previous block. The card under
  that label is `SPACE_2` below it.

## Cards and rows

- A standard card uses 18dp padding. A list card uses 6dp padding.
- Settings rows use 10dp horizontal and 7dp vertical padding, with a 52dp
  minimum height.
- Rows inside one list card stack with no extra gap.
- Buttons side by side are `SPACE_2` apart.
- Dialog content uses `PocketUi.padDialog`: 20dp sides, 4dp top, 8dp bottom.

## Game pages

- A game-area page keeps one header. Game settings use that header, and the
  settings search button sits on it.
- A narrow game-area title uses the same 14dp inset as the Settings phone
  header.
- The settings stage under that header starts with no extra top gap.
- The first block on Build, Files, Saves, and Help starts directly under the
  header gap.

## Game area hub

The game area hub follows the Settings hub at the same width.

- Narrow: 10dp gap between cards, 14dp card padding. This matches the
  Settings phone overview.
- Wide: `GAP` (12) between cards, 16dp card padding. This matches the wide
  Settings hub.
- The Advanced card uses the same gap as the rows above it.

## Exceptions

These stay as they are. The Peanuts matches keep the Peanuts number. The
pause menu keeps the settings-row inset.

- Settings phone overview: 10dp gap, 14dp card padding, 14dp after the app
  card.
- Settings wide hub tiles: 16dp padding and a `GAP` between tiles.
- Settings sidebar: 18dp gap beside the section pane.
- Theme cards: 6dp margin around each card.
- Pause menu rows keep a 10dp container inset beside the 10dp settings-row
  padding, so the text lines up with the 20dp page gutter.
