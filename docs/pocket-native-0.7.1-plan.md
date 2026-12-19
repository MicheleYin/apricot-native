# Bring Pocket Native 0.7.1 into Apricot without replacing the UI

**Status:** Stage 4 pause extras (save states behind a default-off toggle, fast-forward shortcut, Multiplayer) on `cursor/play-pocket-native-0.7.1-84ce`, stacked on Stage 3. Download Play stays deferred.  
**Branch:** `cursor/plan-pocket-native-0.7.1-84ce`  
**Apricot now:** 0.9.0, based on Pocket Native **0.6.6** (`BuildInfo.POCKET_NATIVE_BASE`)  
**Upstream latest:** [Pocket Native 0.7.1](https://github.com/whovian64/pocket-native/releases/tag/v0.7.1) (`v0.7.1`, commit `9753379`), published 19 Dec 2026 14:34 Europe/Rome.  
**Must also read:** [0.7.0 notes](https://github.com/whovian64/pocket-native/releases/tag/v0.7.0) — 0.7.1 is a hotfix; the feature set is 0.7.0 plus Linux Vulkan, a Qualcomm Vulkan draw fix found on a Thor, and a few engine logs.

This plan is how to take 0.7.1’s engine, fixes, and play features into Apricot while keeping Orchard Mist, packs/originals, the Peanuts-style hub, and the Android pause sheet.

## Why a straight merge will break Apricot

Pocket Native 0.7.0 did three things Apricot cannot absorb as a checkout:

1. **Rewrote the Android launcher.** Upstream moved `scripts/android/` to `android/app/` and replaced the launcher with a few large Java files: `Launcher.java` (Games / Build / Settings), plus `Game.java`, `Folders.java`, `Cheats.java`, `Drivers.java`, `Toml.java`. Apricot’s Android UI is ~122 Java files under `scripts/android/java/com/micheleyin/apricotnative/`, with JNI names in `android/src/*.rs` bound to `com.micheleyin.apricotnative`. Copying upstream Java would delete the library, Builds page, Manage sheet, Game page, Themes, dual-screen launcher, save interop, and Peanuts chrome.
2. **Split the on-disk layout.** 0.7.0 moved from per-game folders that hold ROM + build + saves to `engine/`, `games/<id>/`, `roms/`, `saves/`, `mods/`, `cheats/`, `textures/`, `amiibo/`, `filters/`. Apricot packs keep `game.3ds`, `title.so`, `data/`, optional custom save/build roots, Free up space, and `title.so` kept for reinstall adopt. A layout migration that follows upstream would orphan every existing Apricot pack.
3. **Replaced the in-game menu.** Upstream’s pause UI is a new paged Rust overlay (Settings / Device / Controls / Multiplayer / This game / Advanced). Apricot’s Android path is `PauseMenu.java` over Orchard Mist, with the Rust overlay as Linux/fallback and restyled to match. Taking upstream `frontend/src/menu.rs` as-is would drop Amiibo’s current Android flow, Performance HUD semantics, dual-screen layout rules, and pause-sheet navigation.

Apricot also **diverged after 0.6.6** (965 commits on this tree). Of the files Pocket Native changed between `v0.6.6` and `v0.7.1`:

| Kind | Count | Meaning |
|---|---:|---|
| Files changed upstream | 269 | `+54720 / −6801` across 457 commits |
| Still identical to 0.6.6 in Apricot | 82 | Safe to take upstream with a normal merge |
| Diverged in Apricot since 0.6.6 | 36 | Must 3-way merge: GLES, dual display, camera/mic/NFC, JNI, menu, settings, builder |
| New upstream files missing here | ~90 | Engine features, GPU Vulkan/filter code, title patches, builtins — take these, then wire UI |

The 36 diverged files are the real risk, especially:

- `engine/gpu/src/raster/gles.rs` and `gles/display.rs` (Apricot’s bottom-screen transfer fix)
- `engine/core` services for cam / mic / nfc / fs
- `engine/fs` update/DLC bake
- `frontend/src/{lib,settings,layout,menu,input,touch,profile}.rs`
- `android/src/{lib,builder}.rs` JNI
- `recompiler` kit/build/decrypt/rom

**Rule for every later PR:** take engine behavior; re-skin and re-home UI in Apricot’s existing surfaces. Do not import `android/app/java/io/github/pocketnative/*`.

## Inventory: 0.7.0 + 0.7.1 features vs Apricot today

Keep = Apricot already has a better or different version. Port = runtime exists upstream, Apricot needs UI wiring. Skip UI = do not copy upstream Android pages.

### Play / engine (take first)

| Upstream feature | Apricot today | Plan |
|---|---|---|
| Game fixes (Smash hang, FE Awakening, Mii faces, Pokémon-Amie, Cave Story, DQ VII, FE Fates maker, 30 fps cap drop, save-from-another-game, sound crackle, GPU-thread crash log, full-card save failure) | On 0.6.6 engine | Take in the engine merge |
| Speed-ups that need a rebuild (clock waits, Pokémon native routines, Smash memory, Kid Icarus bottom screen, video decode, MK7 frames, 3D Land unpack, native divisions) | 0.6.6 builtins | Take builtins + title patches; stamp packs so Rebuild is offered |
| Shader precache / generic shader first-start fixes, Panfrost merge, real-time GPU wait | Partial GLES work in Apricot | Take Pocket Native 0.7.1 GLES present/transfer |
| Android Bluetooth audio restore, SD-card copy | Unknown / partial | Take native fixes; keep Apricot copy/Move game UI |
| Dual-screen: bottom window stayed on second display after Home (#157) | Thor-critical | Take the host fix; re-verify on AYN Thor |
| 0.7.1: Qualcomm Vulkan ground/track/screen dropout (found on Thor) | Vulkan not in the app renderer | Record for the later Vulkan wave; do not enable Vulkan in the same PR as the engine merge |
| 0.7.1: Linux handheld Vulkan, Panfrost default on Mali-G52 | Linux path | Later, after Android GLES still works |

### New runtime features (port onto Apricot UI)

| Upstream feature | Upstream UI | Apricot home |
|---|---|---|
| Local wireless, nearby list, favorites/block/kick, add-by-address | New Multiplayer pause page | New **Multiplayer** area on Game page + pause sheet; default **off** |
| Azahar rooms (host/join by address) | Same Multiplayer page | Same area, labeled as experimental |
| Download Play | Always in upstream Games list | Library special cover or Builds-adjacent entry, **not** a Games/Build/Settings tab rewrite |
| Save states (3 slots, experimental) | First pause page | Pause sheet rows + optional Game page; default hidden behind a toggle until Thor soak |
| Unlock frame rate | Settings › Speed | Game options / Advanced, default off except known titles |
| Fast forward 2×/3×/4×/Unlimited + shortcut | Controls › Shortcuts | Settings › Controls and pause Controls; reuse Apricot controller mapping |
| Frame cap 90 / 120 / Unlimited; 90/120 Hz switch | Speed | Performance section; keep 15/20/30/40/45/60 as defaults |
| Interpolation fills up to 60 when cap is under 60 | Speed | Existing Frame interpolation row |
| Resolution up to 10× | Screens | Screen & display choices, cap by device memory like upstream |
| Layouts Overlay / Hybrid / Custom | Settings › Layout | Add to existing Screen layout list in `game_settings.rs` + pause Picture rows; keep Apricot dual-display rules |
| Filters (LCD grid, Scanlines, user RetroArch/Citra/Azahar) | Filter page | New row under Screen & display / pause Picture; store per game |
| Widescreen (Auto on >5:3, including Thor) | Settings › Screens | New row; default Auto on Thor; restart required |
| Mods (Luma/Citra, IPS/BPS, optional exheader) | This game › Mods | New Game page area **Mods**; pause row; keep bake-at-build for code mods that change `.code` |
| Cheats (Gateway, Citra/Azahar file layout) | This game › Cheats | New Game page area **Cheats** + import/add sheets in PocketUi |
| Texture packs (PNG only) | Import on game page | Game page › Files or a new Textures area |
| amiibo `.bin` folder | This game › amiibo | **Keep Apricot NFC** (catalog, physical NFC, `data/amiibo/`). Optionally also scan a shared `.bin` folder |
| Play coins | Device | 3DS system section |
| Per-button remap including C-stick / ZL / ZR, shortcuts | Controls pages | Map onto existing Controllers / Game Controls; do not replace PadArt setup |
| Keyboard key page | Android settings | Settings › Controls, if still missing after 0.9.0 touch work |
| Touch add/remove/resize, tilt pad, mic blow | Device › Touch | **Keep Apricot/Peanuts touch editor** from 0.9.0; cherry-pick only missing gestures |
| Mods/updates listed at build time | Upstream Build page checkboxes | Builds / Manage / Game page Build area; keep Apricot update+DLC bake |
| Resume interrupted builds | Kit / phone build | Builder + Builds page |
| HOME Menu icon/banner in game folder | Handheld frontends | Optional pack metadata; Linux only unless Android wants covers from it |
| Vulkan + Turnip default on Adreno, Import driver | Device › Graphics API | **Later wave.** Apricot is GLES-only today (`docs/gpu-backends.md`). Thor needs the 0.7.1 Qualcomm fix before Vulkan can be a default |

### Already in Apricot — do not replace with upstream UI

| Area | Apricot | Upstream 0.7 |
|---|---|---|
| Library | Packs + originals, hide dumps, Free up space, Clear build, hidden titles | Games list of built folders |
| Settings | Peanuts hub, search, second-screen explain | New Settings page in the rewritten launcher |
| Saves | Export/import/clear, Citra/Azahar/Checkpoint ZIP | Import save on game page |
| Title updates / DLC | Bake from Originals at build | Update/mods beside ROM at build |
| Amiibo | Catalog + `.bin` + physical NFC | `.bin` folder + in-game pick |
| Camera / mic / motion | Android capture + controller gyro | Device sensors |
| Pause | Android PocketUi sheet | Paged Rust overlay |
| HUD | Peanuts Performance pill | FPS/clock overlay toggles |
| Touch editor | 0.9.0 Peanuts port | 0.7 editor |
| Brand / package / self-update | Apricot Native | Pocket Native |

## Folder layout decision

**Keep Apricot’s pack layout on Android.** Do not run upstream `recompiler/src/migrate.rs` against user packs.

When engine code from 0.7 expects `saves/`, `mods/`, `cheats/`, `textures/`, `amiibo/`, `filters/`:

1. Add a small Apricot path adapter (same idea as today’s pack `data/` and optional save-folder override).
2. Default extras **inside the pack** (`<pack>/mods`, `<pack>/cheats.txt` or `<pack>/data/cheats`, `<pack>/textures`) so Move game and Delete files stay coherent.
3. Optional shared folders under the chosen storage root (`Apricot Native/amiibo`, `…/filters`) for dumps the user reuses across games.
4. Linux kit/handheld layout can move closer to 0.7 **only after** Android packs still launch. Brand the root `Apricot Native`, not `Pocket Native`. Never write upstream `migration.txt` into an Apricot card without a dedicated migrator that understands packs.

Saves stay at `<pack>/data/user/savedata/…` (or the custom save folder). Do not relocate saves into a global `saves/<id>/` on Android.

## Staged PRs

Do not land this as one merge commit. Each stage must leave the current launcher, pause sheet, and Thor dual-screen path working.

### Stage 0 — this plan

Planning document only. No version bump.

### Stage 1 — engine merge, UI frozen

Goal: Apricot 0.9.x still looks and behaves like 0.9.0, but runs 0.7.1 host/recompiler code.

1. Add `whovian64/pocket-native` as a remote; merge `v0.7.1` with **ours** for:
   - all of `scripts/android/java/**`
   - `scripts/android/res/**`, launcher icons, Orchard Mist
   - `README.md`, `START_HERE.md`, `CREDITS.md`, `AGENTS.md`, brand assets
   - `Cargo.toml` workspace version (stay on Apricot’s line)
2. Take **theirs** for new engine/recompiler/title files listed above.
3. 3-way merge the 36 diverged files. Resolve toward Apricot for JNI package names, camera/mic/NFC, DLC/update bake, dual display, `game_settings.rs` JSON bridge. Take Pocket Native 0.7.1 GLES (`gles.rs`, `display.rs`, transfer/present). Keep Apricot HUD hooks (`presentation.rs`, `loaded_programs`) so the frozen Performance and shader-start screens still compile.
4. Keep `frontend/src/menu.rs` as Apricot’s Orchard Mist fallback; port new **fields** (widescreen, filters, save state, wireless) as data, not as a visual restyle.
5. Keep `GameSettingsBridge` JSON ids stable so `PageModels` / `PauseMenu` / `GamePage` keep compiling.
6. Do **not** switch Android source root to `android/app/`.
7. Version: bump `POCKET_NATIVE_BASE` to `0.7.1` only when Stage 1 actually ships; Apricot app version stays on its own line (next unused 0.9.x / 0.10.0, maintainer’s choice).

**Stage 1 done when:** existing packs still list, build, play, pause, save, and use both Thor screens; Java unit tests pass; no new settings rows required.

Rebuild warning: many 0.7 speed-ups need a rebuild. Surface that on the pack (existing Update/Rebuild stamp), do not auto-rebuild the library.

### Stage 2 — settings plumbing, still no new chrome experiments

Extend `frontend/src/game_settings.rs` and `PageModels` for keys the engine now reads:

- `widescreen`, `filter`, Overlay/Hybrid/Custom layout extras
- `unlock_frame_rate`, `fast_forward`, frame caps above 60, resolution to 10×
- `local_wireless` (stored, UI can stay hidden)

Wire rows into **existing** sections: Screen & display, Performance, Controls, Advanced. PauseMenu Picture/Speed categories read the same ids.

**Stage 2 done when:** changing a new row persists, pause sheet shows the same value, restart-required keys still prompt Restart.

### Stage 3 — Game page areas for content the engine can load

Add Apricot Game areas (same `GameAreas3ds` pattern as Amiibo / Saves):

- Mods
- Cheats
- Textures (if the engine path is live)

Import uses Android document picker + PocketUi sheets, not upstream `AlertDialog` pages. Manage sheet can gain Import mod / Import cheats later.

Pause sheet: add Mods / Cheats next to Amiibo, still Orchard Mist.

Default extras stay inside the pack: `<pack>/mods`, `<pack>/cheats.txt`, and `<pack>/textures` or `<pack>/data/textures`. Rebuild of a settled pack sets `ZAKURO_PACK` so code mods and code cheats bake. Texture packs load PNG only; DDS or KTX say so. A mod with no title ID folder is matched by folder name and the Mods page says so.

**Stage 3 done when:** Mods, Cheats, and Textures open from the Game page while the game is closed, pause Mods and Cheats toggle the same pack files, and a rebuild picks up code mods and code cheats.

### Stage 4 — pause extras that change play

- Save states (experimental, off until a Thor session survives save/load/quit)
- Fast-forward shortcut
- Multiplayer page (local wireless default off)

Download Play waits until library scanning can show a child title without treating it as a normal pack.

**Stage 4 done when:** save states stay hidden until Settings or Saves turns them on, the fast-forward shortcut starts Off and is chosen in Settings › Controls and pause Controls, and Multiplayer on the Game page and pause sheet can turn local wireless on (default off) and show nearby players.

### Stage 5 — Vulkan, optional and last

Only after Stage 1 GLES is proven on Thor:

- Port `Drivers.java` behavior into Apricot Settings › Screen or a Graphics subsection
- Default policy: do **not** copy “Vulkan default on Adreno/Thor” until 0.7.1’s Qualcomm fix is in the merged GPU and Thor playtests pass
- Keep GLES as the fallback the 0.7.1 notes already describe
- Custom driver import is a new Settings action, not a launcher rewrite

Linux handheld Vulkan is a separate Linux frontend task.

## UI mapping (do not copy upstream pages)

```text
Upstream pause Main
  Settings / Device / Controls / Multiplayer / This game / Advanced
  Save state / Load state

Apricot pause sheet (keep)
  Back to the game
  Amiibo
  Game settings          ← existing categories; add Picture rows for layout/filter/widescreen
  Multiplayer            ← Stage 4
  Mods / Cheats          ← Stage 3
  Save state             ← Stage 4, experimental
  Edit touch controls
  Restart / Stop
```

```text
Apricot Game page areas today
  Graphics, Game options, Controls, NFC & Amiibo, Saves, Build, Files, Help, Advanced

Add
  Mods, Cheats, Multiplayer (Stage 3–4)
```

Global Settings hub stays the source of defaults. New play features inherit the same global-then-per-game override model Apricot already uses for Advanced.

## Collision checklist (test on AYN Thor before each stage merges)

- Library still shows packs and “Build needed” originals; dump covers still hide when a pack exists
- Free up space still deletes the original dump only
- Choose folders / Move game / per-game save folder still work
- Pause sheet, second-screen pause, and Performance HUD still open
- Dual-screen handoff: game owns both panels; Home does not leave the bottom window stuck (0.7.0 #157)
- GLES bottom screen: verify Pocket Native 0.7.1 transfer/present on Thor
- Amiibo catalog / physical NFC / `data/amiibo/` still work
- Title update and DLC bake still happen at Build
- Save export/import ZIP still round-trips Citra/Azahar/Checkpoint
- Touch layout editor from Settings and pause still opens
- Controller mapping, Select+Start, QuickButton unchanged
- Self-update still points at Apricot releases
- About still says Apricot version **and** Pocket Native base `0.7.1` after Stage 1 ships
- JNI: `JniPackageSymbolsTest` still sees `com.micheleyin.apricotnative`

## What not to do

- Do not replace Apricot’s launcher with 0.7.1 `Launcher.java`
- Do not run the 0.7.0 folder migration on existing packs
- Do not restyle the pause menu to upstream’s blue GPU overlay
- Do not make Vulkan the Thor default in the engine-merge PR
- Do not drop Apricot Amiibo, DLC bake, or save interop because upstream added a thinner version
- Do not bump the app to “0.7.1”; that is the upstream base, not Apricot’s version
- Do not enable local wireless, save states, or widescreen-forced-on without a default-off or Auto policy and a Thor pass

## Suggested first implementation PR after this plan

**Stage 1 only:** merge `v0.7.1` engine/recompiler/titles, freeze Apricot UI, keep pack paths, take Pocket Native 0.7.1 GLES. Follow with Stage 2 settings keys. Content areas and multiplayer come after the app still plays current packs.

Source inventory for Stage 1:

- Upstream tags `v0.6.6` → `v0.7.1`
- Diverged Apricot files listed in the table above
- New engine modules: `cheats`, `state`, `wireless`, `uds`, `dlp`, `soc`, `ac`, `room`, `enet`, `nasc`, `live`, `serial`, `fs/overlay`, `fs/extras`, `gpu` vulkan/filter/mid/preset
- New frontend modules: `amiibo.rs` (reconcile with Apricot NFC), `cheats.rs`, `mods.rs`, `filters.rs`, `pacing.rs`, `download_play.rs`

## Release-note coverage check

The first draft of this plan named the headline 0.7.0 / 0.7.1 features. These notes items were missing or only implied. They belong in the same stages.

`master` currently **is** `v0.7.1` (`9753379`). The “31 commits since this release” line on the 0.7.0 GitHub page is the 0.7.0→0.7.1 gap, not unreleased work after 0.7.1.

### Must not lose in Stage 1

| Release note | Why it matters for Apricot |
|---|---|
| First start after updating rebuilds shaders | Existing packs will hitch once even if the UI is frozen |
| Shader lists no longer fill with unrelated games (Kirby lists vs Pokémon X) | First-start / precache behavior change |
| Rebuild no longer slows random parts of a game | Rebuild stamp / compatibility note |
| MK7 lens-flare partial depth readback; right-eye skip no longer stays off; Panfrost packed buffers | Named speed-ups beyond the collapsed “Faster” row |
| Sound costs less; games use a bit less memory; cheaper FPS/clock overlay draw | HUD and audio path |
| Adreno: one shader compiler thread (#108) | Thor / Snapdragon first start |
| Precache / generic shaders actually used on first start | Preparing-shaders screen vs in-game pop-in |
| Dual-eye buffer games (RE: Revelations, Star Fox 64 3D) | GLES merge must keep the fix |
| Pokémon-Amie both screens (#142) | Dual-screen Thor/RG DS |
| Home leaves bottom window on second display (#157) | Already listed; still the Thor gate |
| Bluetooth headset restore (#145); SD-card copy (#146, #149) | Android host, keep Apricot Move game UI |
| GPU-thread crash writes a log; full card reports save failure | Host crash/save path |
| Kit refuses a lone update or DLC as if it were the game | Keep Apricot’s hide-from-library + bake; take the “not a base game” check so a CIA cannot become a white-screen pack |
| Encrypted / cut-short `.3ds` messages | Builder copy |
| 0.7.1 damaged-engine `log.txt` line | Linux card; Android equivalent if the `.so` is truncated |
| 0.7.1 Vulkan crash → next start GLES | Stage 5 fallback policy |

Named game and handheld fixes from 0.7.0 (Smash hang, FE Awakening, Mii faces, Cave Story, DQ VII, FE Fates maker, Fantasy Life 30 fps drop, foreign-save format, crackle, ROCKNIX black screen, X55 menu, RG52 R2, upside-down R50S/RG28XX, `play_joystick`, short left stick, Knulli GPU clock, PowerVR shader skip, Emerald hack, MK7 ghosts, Luigi’s Mansion shadows, Digimon menu, fast-mode flicker, KR/CN/TW region, Adventure Time / Mario & Luigi names, Mac kit cargo) ride in with the engine merge. They do not need new Apricot UI.

### Settings and play details the first draft skipped

| Release note | Plan home |
|---|---|
| Widescreen Auto on screens wider than 5:3, including Thor; Off on 4:3 | Stage 2; Thor default **Auto**, not forced On |
| After five minutes with no 3D, a game stays 5:3 | Engine behavior; show it in the widescreen help text |
| On a 4:3 panel, On shows more above and below | Help text |
| Widescreen needs a restart; turn off a widescreen cheat | Restart prompt; help text |
| Layout and filter kept per game; **Set as default** | Stage 2, same global-then-override model as other Apricot rows |
| Custom layout is experimental | Label it experimental |
| Overlay corner / size / opacity | Stage 2 with the Overlay layout |
| Control remap **Apply to** this game or all games | Stage 2 / Controls; Apricot already has per-game maps |
| Frame cap and power are per game | Already true in Apricot `game_settings.rs`; keep that |
| Play coins on Device | New 3DS system row; Apricot engine writes coins but has no UI |
| Android page to set **keyboard keys** | Settings › Controls; Apricot has no hardware-keyboard map page today |
| Import filters from the app | Stage 2/3 picker, not only built-in LCD/Scanlines |
| Texture packs: PNG only; DDS/KTX say so | Files / Textures area |
| Mods without a title ID matched by file name | Build / Mods UI warning |
| Save states: same game **and same app version**; blocked with extra cores, wireless, or keyboard; load does not roll back the in-game save | Stage 4 help; 0.7.1 notes say 0.7.0 states do not load |
| Download Play children deleted when the game ends; both devices need the same version | Stage 4 library rules |
| Local wireless / rooms: everyone on the same version | Multiplayer help |
| 0.7.1 Linux Vulkan default on Mali-G52 Panfrost; other Mali stay GLES unless switched; crash falls back | Linux frontend, Stage 5 |

### Upstream packaging Apricot can skip or defer

- Handheld scripts losing `.sh` (`engine/run`, `engine/3ds`) and BananaOS shelf / EmulationStation path notes
- BananaOS top panel, shader cache between runs, engine-only store zip
- Windows kit icon
- Smaller APK/kit and leftover `.work` / `recomp` cleanup (take the builder cleanup; no UI)
- Upstream “Copy a game to a handheld”: Apricot already has **Move game**; do not add a second copy flow
- Upstream delete-game-and-saves: Apricot already has Delete files with a save warning

### Apricot features the notes do not replace

Keep these even after 0.7.1 lands: packs/originals, Free up space, Citra/Azahar/Checkpoint ZIP interop, title-update and DLC **bake**, Amiibo catalog and physical NFC, camera/mic, Peanuts hub, pause sheet, Performance HUD, 0.9.0 touch editor, self-update.
