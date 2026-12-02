# Themes

**Status:** implemented
**Peanuts:** v0.1.10-1 — `Themes.java`, `ThemePage.java`, `CustomTheme.java`, `Backdrop.java`, `BackgroundFlow.java`, `GameArt.java`, `peanuts_themes.xml`  
**Wave:** 3 · **PRs:** 3 (A → B → C)

## Goal

Add Peanuts-style **Settings › App › Look › Theme**: Classic plus alternate launcher themes (animated backdrops + palette overlays), **Custom** (picture/colour, ground, accent), and **Game art** (focused pack art as wallpaper). **Orchard Mist stays Classic** (default brand). In-game Look/menu greys unchanged.

## Apricot files to touch

| File | Why |
|------|-----|
| `PocketUi.java` | Resolve `bn_*` from active theme |
| `BananaBackgroundView.java` | Delegate draw/motion to `Backdrop`; Classic = apricot grid |
| `Launcher.java` | Theme lifecycle, recreate, dual-screen field, cover focus |
| `LauncherSecondDisplay.java` | `BackgroundFlow` + `Themes.apply` on Presentation |
| `LibraryPage.java` | Cover focus → `GameArt.focus(titleId)` |
| `PageModels.java` / `Copy.java` / `SettingsPage.java` | App › Look › Theme row |
| `Icons.java`, `RecentGames.java` | Theme-aware ink; Game art fallback |
| `colors.xml`, `values-night`, `themes.xml`, `AndroidManifest.xml` | Theme attrs + ThemePage activity |
| `design/apricot-native/README.md` | Classic = Orchard Mist |

## New files

`Themes.java`, `ThemePage.java`, `CustomTheme.java`, `Backdrop.java`, `BackgroundFlow.java`, `GameArt.java`, `Shade.java`, `ThemeStart.java` (or Application), `res/values/apricot_themes.xml`, light JVM `ThemesTest`.

## Steps

1. Prefs `launcher_theme` (default `classic` = Orchard Mist).
2. XML overlay attrs; `ApricotColors.OrchardMist` from current mist tokens.
3. `Themes` + `ThemeStart` — apply on launcher activities; skip `Game` / `:builder`.
4. `PocketUi.col(context, …)` theme-aware (JVM test fallbacks).
5. `Backdrop` + `BananaBackgroundView` — non-Classic paint; honour `Motion.on()`.
6. `BackgroundFlow` for Thor top + bottom launcher.
7. `ThemePage` activity + settings chevron.
8. `CustomTheme` + `GameArt` (pack `icon.png`; optional banner later).
9. Badge/marks + second-display restyle on change.
10. Manual Thor QA: dual-screen continuity, Game art on focus, Custom picture.

## PR shape

| PR | Contents |
|----|----------|
| **A** | `apricot_themes.xml`, `Themes`, `ThemeStart`, `PocketUi.col()`, Classic = Orchard Mist, settings stub |
| **B** | `Backdrop`, `BackgroundFlow`, `BananaBackgroundView`, animated themes |
| **C** | `ThemePage`, `CustomTheme`, `GameArt`, `Shade`, manifest, Copy, tests |

## Dependencies

None hard. Soft: Motion pref, dual-screen `BackgroundFlow`, stable title ids for Game art.

## Risks

Large `PocketUi` colour refactor · no Application class today · Game art softer without wide banners · never ship Peanuts banana as default Classic.

The theme picker, Classic/alternate palettes, Custom options, shared backdrops, and Game art are implemented. Thor dual-screen continuity and custom-picture behavior still need manual QA.
