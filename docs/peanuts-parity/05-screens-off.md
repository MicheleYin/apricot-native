# Screens Off

**Status:** implemented
**Peanuts:** v0.1.10-1 — `ScreensOff.java`, `Library.screensOffButton`, `Screens.ownScreen`  
**Wave:** 1 · **PRs:** 1  
**Hardware:** AYN Thor dual OLED

## Goal

While a build runs (often 30+ minutes), blank **device-owned** screens with true black + minimum brightness, **keep device awake**, tap any covered screen (or key/Back) to restore. Auto-hide when no build remains. Do **not** cover TV/cast.

This is OLED burn-in guard — not new build plumbing. Distinct from Settings “bottom screen Off”.

## Apricot files to touch

`Launcher.java` (build lifecycle, `isBuildProgressVisible`, `syncKeepScreenOnForBuild`, toolbar), `LibraryPage.java` (pinned card action), `LauncherSecondDisplay.java` (suspend while covered), `DisplayScreens` / `ScreenRole` / `LauncherDisplayPolicy`, `PocketUi` icon button, `docs/peanuts-ui-parity.md`.

## New files

`ScreensOff.java` (port; use `DisplayScreens` + `ScreenRole.DEVICE`), drawable `ic_screens_off` or reuse `pi_screens_cover`. Optional `deviceOwnedDisplays` helper + JVM eligibility test.

## Steps

1. `show` / `hide` / `on`: primary Dialog + Presentation per DEVICE display; `BRIGHTNESS_OVERRIDE_OFF`, `FLAG_KEEP_SCREEN_ON`; 3s fading hint.
2. Enumerate PRESENTATION then all displays; skip non-DEVICE / invalid / primary already covered.
3. Before show: hide/suspend `LauncherSecondDisplay`; skip reconcile while on; restore after hide.
4. Auto-hide on FINISHED / empty queue / `onResume` when not building; `onDestroy` cleanup.
5. Entry: toolbar icon beside Settings while building; pinned card “Screens off”; optional BUILD second-display affordance.
6. `syncScreensOffUi()` from updateGameList / progress / startBuilds.
7. Doc one-liner.

## Thor risks

Screen-2 only under PRESENTATION · don’t stack Presentations · never cover EXTERNAL TV · tap either panel wakes both · prefer hidePanel over dismissPanel.

## QA

Thor pack + dump builds; bottom pref on/off; HDMI TV must not cover; wake top vs Screen-2; finish with cover on.

## Dependencies

Build progress on Home already landed. Coordinate with LibraryPage pin / Builds finish PRs. Independent of Builder/recompiler.

## Out of scope v1

Auto-off setting · sleep on idle · docked() gating · in-game cover during play.

Core device-owned display coverage and build-lifecycle cleanup are implemented. Thor multi-display QA remains.
