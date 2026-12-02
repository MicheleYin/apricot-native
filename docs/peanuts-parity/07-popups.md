# Popups instead of Toasts

**Status:** implemented
**Peanuts:** v0.1.10-1 — `Popups.java`, `PopupQueue.java`, `PopupQueueJvmTest`  
**Wave:** 1 · **PRs:** 2

## Goal

Replace launcher/in-game **Android Toasts** with Peanuts **edge-anchored popup cards** (queued, kind-colored info/success/warning, touch-through, controller-safe). Settings › App toggles. Keep `PocketUi.sheet` / `dialog` / blocking progress as-is.

**Inventory:** ~125 `Toast.makeText` in 6 files (~106 in `Launcher.java`; also `PauseMenu`, `InGameStats`, `ButtonMapUi`, `GameShortcuts`, `QuickButton`).

## Kind mapping

- **WARNING:** guards, failures, blockers  
- **SUCCESS:** short confirmations  
- **INFO:** neutral status; drop duplicates of cover/build UI  

Stable **keys** for coalesce (e.g. `build-wait`, `library-count`).

## New files

`PopupQueue.java` (pure Java), `Popups.java` (overlay + prefs), optional in-game grey constants, `PopupQueueJvmTest`, optional wiring grep test.

## Apricot files

`Launcher.java`, `PauseMenu`, `InGameStats`, `ButtonMapUi`, `QuickButton`, `GameShortcuts`, `PageModels` (App › Pop-ups rows), settings handler, `peanuts-ui-parity.md`.

## Steps

1. **PR 1 — Infra:** queue + UI + prefs (`pocket_ui` + `MODE_MULTI_PROCESS` for Game) + Settings rows + sample + JVM tests.
2. Inventory table: kind + key per Toast site.
3. **PR 2 — Migrate:** replace all Toasts; grep clean; chunks: guards → storage → build → library → in-game.
4. Z-order: above game, below modal sheets; honour Motion-off.
5. Docs note. Pop-up sound optional later (no UiTones yet).

## PR shape

| PR | Focus |
|----|--------|
| Infra | Queue correctness, multi-process prefs, accessibility |
| Migrate | Message/kind/key; no sheet/dialog changes |

## Dependencies / risks

Game process prefs · Motion reduced · z-order vs PauseMenu/GameKeyboard · long URI wrap.

The queue, overlay, App settings, sample, and JVM coverage are landed. Theme-picture errors now use warning pop-ups too; popup sound remains optional.
