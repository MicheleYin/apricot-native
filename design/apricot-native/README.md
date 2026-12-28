# Apricot Native — Orchard Mist

Locked palette for the Peanuts interaction shell with **light and dark**
(system night mode).

Open [`brand-board.html`](brand-board.html) for marks and UI previews.

## Tokens

| Role | Light | Dark |
|------|-------|------|
| Background | `#EEF2F0` mist | `#121614` |
| Card / sheet | `#F7F9F8` | `#1C221F` |
| Stroke | `#D5DDD8` | `#2A332E` |
| Tonal tint | `#FFE0D0` | `#3A2A22` |
| Primary (CTA) | `#FF6B35` apricot | `#FF6B35` |
| Primary deep | `#E04E1C` | `#E04E1C` |
| On primary | `#1A100C` | `#1A100C` |
| Text | `#14110F` | `#F5F1EA` |
| Text muted | `#5C6B63` | `#A89A8C` |
| Accent | `#E04E1C` | `#FF6B35` |
| Leaf / success | `#2F6B4F` | `#7FC79A` |

In-game Look: grey sheets unchanged; focus ring `#FF6B35`.

## App icon

Shipping launcher mark is the brand-board **App icon** raster
[`assets/apricot-native-icon.jpg`](assets/apricot-native-icon.jpg)
(fruit on the dark plate). Derived PNGs beside it (`*-fruit.png`,
`*-mono.png`, `*-icon-plate.png`) bake into README / kit logos and
`scripts/android/res/mipmap-*/ic_launcher*.png` via
[`tools/bake_logo.py`](../../tools/bake_logo.py). Adaptive icon
background is `icon_background` (`#18171C`); the foreground is the brand
plate flattened onto that same field so home-screen masks match the JPG.

Traced SVGs (VTracer from those rasters) live next to them as
`apricot-native-fruit.svg` / `apricot-native-icon-plate.svg`, and under
[`assets/logo/source/`](../../assets/logo/source/). In-app wallpaper and
setup badge use `ic_apricot.png` / `ic_apricot_happy.png` (same fruit).

## Code map

- **Classic theme = Orchard Mist** — Settings › App › Theme (`ThemePage`).
  Also: Black, Paper, Contours, Game art (pack `icon.png`), Custom (colour).
- `PocketUi.col()` + `bn_*` colour lists → `an*` theme attrs; fallbacks match this table
- Primary buttons and selected settings navigation use the themed Primary / On-primary roles.
- Launcher padding and gaps follow [`docs/ui-spacing.md`](../../docs/ui-spacing.md).
- `frontend/src/menu.rs` + `peanuts_ingame.xml` / `pil_layout_*.xml` — Look focus
- APK label / About / toolbar strings — **Apricot Native**
- Save archive writes `Apricot Native`; still reads legacy Pocket manifests

## Package

| | Id |
|---|---|
| Release | `com.micheleyin.apricotnative` |
| Test (`build.sh --test`) | `com.micheleyin.apricotnative.test` |

Java sources stay under `com.micheleyin.apricotnative` (fully qualified in the
manifest). PLAY intent: `com.micheleyin.apricotnative.PLAY`.

## Follow-ups

- On-disk kit/ports folder: `Apricot Native/apricot-native/`
