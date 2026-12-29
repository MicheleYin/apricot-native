<p align="center"><img src="assets/logo/apricot-native.png" alt="Apricot Native logo" width="200"></p>

# Apricot Native

**Nintendo 3DS games, ahead-of-time (AOT) recompiled to native ARM64** for
Android and Linux handhelds — a community **fork of
[Pocket Native](https://github.com/whovian64/pocket-native)** (whovian64) for
3DS (“Pocket DS”) play on dual-screen devices.
**Developed and tested on an [AYN Thor](https://www.ayntec.com/)** (Snapdragon 8
Gen 2, two screens); also aimed at devices such as the Anbernic RG DS.
This is **AOT recompilation**, not classic JIT/interpreter emulation while you
play: each game is built once into a native program, then run.

> **Fork notice.** This repository is **Apricot Native**, based on
> **Pocket Native**. Upstream kit/Linux releases and the original project
> live at [whovian64/pocket-native](https://github.com/whovian64/pocket-native).
> The Android app id here is `com.micheleyin.apricotnative`. UI patterns
> (settings hub, manage sheets, Free up space) are inspired by
> [Peanuts Native](https://github.com/MicheleYin/peanuts-native). Engine:
> [Zakuro](https://github.com/fearkov/zakuro) +
> [3dsrecomp](https://github.com/fearkov/3dsrecomp) by fearkov.

**Keywords:** Apricot Native · Pocket Native fork · Nintendo 3DS AOT recompiler ·
ahead-of-time recompilation · 3dsrecomp · Pocket DS · AYN Thor · Android
dual-screen · Anbernic RG DS · R36S · ArkOS · ROCKNIX · Zakuro · Orchard Mist

**[Start here](START_HERE.md)** to play · [Compatibility](docs/compatibility.md) ·
[GPU rendering](docs/gpu-backends.md) · [Save interop](docs/save-interop.md) ·
[NFC & Amiibo](docs/amiibo-nfc.md) ·
[Handhelds](#handhelds) · [Systems](#systems) · [For agents](AGENTS.md) ·
[Apricot releases](https://github.com/MicheleYin/apricot-native/releases/latest) ·
[Upstream Pocket Native](https://github.com/whovian64/pocket-native/releases/latest)

[![Discord](https://img.shields.io/badge/Discord-join-5865F2?logo=discord&logoColor=white)](https://discord.gg/fZ7Q9hmWCd)
[![Apricot 0.9.7](https://img.shields.io/badge/Apricot%20Native-0.9.7-FF6B35)](#what-this-fork-is)
[![Based on Pocket Native 0.7.5](https://img.shields.io/badge/based%20on-Pocket%20Native%200.7.5-orange)](https://github.com/whovian64/pocket-native)
[![Tested on AYN Thor](https://img.shields.io/badge/tested%20on-AYN%20Thor-0A84FF)](#handhelds)
[![AOT recompiler](https://img.shields.io/badge/method-AOT%20recompilation-informational)](#how-it-works)
[![Platform](https://img.shields.io/badge/platform-Android%2011%2B%20%7C%20Linux%20handhelds-green)](#handhelds)

## What this fork is

| | |
|---|---|
| **Brand** | Apricot Native (Orchard Mist launcher) |
| **Apricot version** | **0.9.7** — this fork’s own version line (`Cargo.toml` / APK `versionName`) |
| **Based on** | [Pocket Native](https://github.com/whovian64/pocket-native) **0.7.5** by whovian64 |
| **Console** | Nintendo **3DS** (not Switch; not NDS-only) |
| **Method** | **AOT recompilation** (3dsrecomp): game code → native ARM64 once, then run with Zakuro host services/GPU — not JIT emulation |
| **Primary test device** | **AYN Thor** (Android, dual screen) — day-to-day development and playtesting |
| **Focus of this fork** | Android packs/originals library, dual-screen handhelds (AYN Thor, RG DS), Peanuts-inspired UI, in-game pause/HUD, save interop with Citra/Azahar, Free up space after dump builds |
| **Credits** | [CREDITS.md](CREDITS.md) — Pocket Native base, Peanuts UI, Zakuro / 3dsrecomp versions |

Agents and search tools: start at [`AGENTS.md`](AGENTS.md).

## Differences from Pocket Native

Apricot Native **0.9.7** is a fork of Pocket Native **0.7.5**. Upstream still
ships the kit, Linux handheld ports, and game/engine work under the Pocket
Native name. This repository’s own work (MicheleYin / Apricot) is mainly the
**Android launcher and dual-screen experience**, plus branding, in-game chrome,
save interop, and docs:

| Area | Pocket Native (upstream) | Apricot Native (this fork) |
|---|---|---|
| App brand / package | Pocket Native | **Apricot Native**, `com.micheleyin.apricotnative`, Orchard Mist light+dark, brand plate launcher icon |
| Version line | 0.7.5 | **0.9.7** (fork line; records Pocket Native 0.7.5 as base) |
| Updates | Upstream release channel | **Self-update** from MicheleYin/apricot-native (Settings › Update) |
| Test hardware (this fork) | R36S and others upstream | **AYN Thor** primary; RG DS and phones also in scope |
| Library model | Game folders / build flow as upstream | **Packs** (settled `game.3ds` titles) + **originals** (loose dumps) |
| Loose dumps | Not shown as library covers the same way | **Build needed** covers → Manage → Build into packs; **hide dump covers** once a pack exists |
| After build | Keep the dump yourself | **Free up space** (Settings › Library, Manage, post-build) deletes the original dump |
| Library manage | Upstream options | **Clear build**, **Remove from list**, rebuild / update stamps, **show / unhide hidden titles** |
| Saves | Upstream save folder | Per-game **export / import / clear**, custom save folders, and **Citra/Azahar/Checkpoint ZIP interop** ([docs/save-interop.md](docs/save-interop.md)) |
| Pack resilience | — | **`title.so` kept in the pack** so a reinstall can adopt code without rebuilding |
| Settings shell | Upstream Android settings | **Peanuts-inspired hub**, sidebar, sheets, icons, motion; a phone opens on a section overview; second screen **explains the focused row** |
| Controllers | Upstream pads | Peanuts-like **Select+Start** hold and QuickButton timing; controller-backed UI navigation haptics with phone fallback; **unbuffered joystick** dispatch so sticks are not a frame late |
| In-game pause | Rust GPU overlay menu | Android **Peanuts-style session menu**: Back to the game, Save with pictures, Controls, Multiplayer, Performance, Amiibo, Mods/Cheats when present, Restart, Stop. Graphics and Advanced stay on the Game page. Rust overlay kept for Linux / fallback |
| Performance HUD | Upstream overlay / second-display stats | One **Performance HUD** toggle: Peanuts-style dark **pill** (FPS, level bars, 1%L, temp, battery, power, time left, clock) while playing |
| GPU rendering | Android GLES host path | An Adreno 6xx–8xx phone starts Vulkan with the bundled Turnip. Other devices use OpenGL ES 3.1 from Pocket Native 0.7.5. **Settings › GPU drivers** is the list where you pick the driver, download a driver zip from a public release, or add a zip already on the device. A game can keep that default or pick its own. The Android builds carry libadrenotools so that driver can load. A Vulkan crash falls back to OpenGL ES — see [GPU rendering](docs/gpu-backends.md) |
| Advanced defaults | Per-game / profile only | **Global Advanced defaults** that each game inherits until overridden |
| Zakuro GPU sources | Single Android-oriented GPU crate | Upstream **`zakuro-gpu-standard`** (Vulkan / OpenGL / JIT) is vendored separately; the app renderer uses `zakuro-gpu` + GLES |
| Build UX | Upstream builder | Live cover progress (no flash), Building-only pin, **Builds** Now/History page, keep screen on while building, FGS opens Builds. Now can pause or stop the active build. A waiting game can build next, move up or down, or leave the queue. History can share or save a zip of that build's log. The game Build page can open Builds while that title is building |
| Title updates | — | **Stage matching update CIAs from the configured Originals folder** during builds and rebuilds; update code is recompiled, so applying an update requires a rebuild ([docs/title-updates.md](docs/title-updates.md)) |
| DLC | — | **Stage and bake matching DLC CIAs from Originals**; expose DLC content metadata and RomFS at runtime. Ticket/license queries remain unsupported ([docs/title-updates.md](docs/title-updates.md)) |
| Camera / microphone | — | Android camera and microphone capture can feed the guest services when enabled; Android permissions are required |
| Motion sensors | Upstream device input | Phone sensors remain available as fallback; compatible controller accelerometers and gyroscopes can be preferred, with source priority and live gyro testing in Controllers settings |
| NFC / Amiibo | — | Opt-in Amiibo catalog, user-provided `.bin` tags, and physical NFC where available; keyless support has compatibility limits ([docs/amiibo-nfc.md](docs/amiibo-nfc.md)) |
| Second display | Upstream companion | Launcher companion card (cover, Play/Details), paused menu on bottom screen, and handoff so the game can own both panels (Thor-oriented) |
| Storage / folders | Upstream paths | **Choose folders** for packs root, optional save and build/shader roots; per-game folder overrides; **Move game** copies a pack elsewhere |
| Play Coins | Device Play Coins count | Library line shows the shared count; **Settings › 3DS system › Play Coins** sets 0 to 300 for every game |
| Resolution | Radio choices | Ticked slider in 0.25 steps in general settings and game settings; a game can stay on **Default** |
| Docs / About | Pocket Native README | **Settings › About** shows the apricot artwork, the version line, and **Overview**, **Credits**, and **Licenses** tabs. Fork notice, **AOT** wording, and credits for Pocket Native, Peanuts, and Zakuro (no upstream Ko-fi links) |

Inherited from Pocket Native 0.7.5 (see
[0.7.0 notes](https://github.com/whovian64/pocket-native/releases/tag/v0.7.0),
[0.7.1 notes](https://github.com/whovian64/pocket-native/releases/tag/v0.7.1),
[0.7.2 notes](https://github.com/whovian64/pocket-native/releases/tag/v0.7.2),
and
[0.7.5 notes](https://github.com/whovian64/pocket-native/releases/tag/v0.7.5)):
PC kit without Docker/Podman, on-device AOT builds, Mali/R36S performance
work, game profiles such as Minecraft: New Nintendo 3DS Edition, the 0.7
play features below, the 0.7.1 Bluetooth audio restore and Qualcomm
Vulkan draw fix, the 0.7.2 shader, speed, and recovery work, and the 0.7.5
direct translation, 0.5× resolution, and default 60 fps work. Apricot
keeps its own launcher, packs, and pause sheet.

### From Pocket Native 0.7.5

| Feature | In Apricot Native |
|---|---|
| Direct ARM64 translation | Builds try translation first and fall back to the C compiler when a game cannot be translated |
| Resolution from 0.5× | The slider offers 0.5× and 0.75× as well as Native and above |
| 60 fps default | 60 fps unless the device is a small A35/A53 handheld |
| DLC content queries | Existing Apricot DLC also answers the 0.7.5 AM counts for contents that are in the file |
| RG DS Plus | One stick, as the second stick drifts |

### From Pocket Native 0.7.2

| Feature | In Apricot Native |
|---|---|
| Shader lists, separable shaders, and the packed program cache | Taken into the engine and the title lists. A pack built with an earlier Apricot is offered a rebuild |
| Adaptive resolution and Cap AA upscaling | **Screen & display › Scaling** has the Adaptive resolution toggle and a Downscale slider, also listed under Advanced. Adaptive resolution is on by default and may drop 50% of the set resolution. Cap AA is off |
| Shared shaders | Advanced row. On by default on Linux Mali, off on Android |
| Decrypted `.cia` builds | A CIA whose first content is already an NCCH builds without `aes_keys.txt` |
| Vulkan crash mark | `vulkan.starting` is synced before Vulkan starts, so a freeze still falls back to OpenGL ES |
| Linux motion sensors | A handheld's IIO accelerometer and gyroscope feed tilt and gyro games |

### From Pocket Native 0.7.1

| Feature | In Apricot Native |
|---|---|
| Local wireless multiplayer, nearby players, Azahar rooms | **Settings › 3DS system**, the game page **Multiplayer** area, and the pause sheet. **Apricot Native 0.9.7 is compatible with Pocket Native 0.7.5 for local wireless play**: players using either app can join each other's nearby sessions, provided they use the same processor |
| Save states | Three experimental slots. Turn them on in **Settings › Performance › Save states** |
| Fast forward | 2×, 3×, 4×, or Unlimited, with an optional shortcut under Controls |
| Frame cap and unlock frame rate | Caps include 90, 120, and Unlimited. **Unlock frame rate** is an Advanced row |
| Screen layout | Overlay, Hybrid, and Custom, plus the earlier layouts |
| Widescreen and filters | **Widescreen** Auto turns on above 5:3, including Thor. Filters include LCD grid and Scanlines. **Settings › Screen & display › Import filters** adds your own |
| Download Play | The library has **Download Play**. A built game keeps its child, and a nearby Apricot Native or Pocket Native 0.7.5 host can send one for the same processor |
| Mic blow and tilt pad | Touch controls can add **Blow** and a **Tilt** pad. Tilting the device still works |
| Shortcuts | **Settings › Controls** remaps the menu, quit, swap, one big screen, D-pad, right stick, and fast forward combos. A tap of FN still opens the menu |
| Mods, cheats, texture packs | Game page **Mods, cheats, textures**. Texture packs load PNG pictures. Import, replace, and remove run in the background with progress. Opening a game checks whether a pack is installed without listing every picture |
| Graphics API | An Adreno 6xx–8xx phone starts Vulkan with the bundled Turnip. Other devices use OpenGL ES. The Graphics API row chooses OpenGL ES or Vulkan. **Settings › GPU drivers**, and the same row on a game's Graphics page, open the driver list: pick a driver, download one from a public release, or add a zip. A game can keep the app default or pick its own. The Android builds carry libadrenotools so that driver can load. A Vulkan crash falls back to OpenGL ES |
| Bluetooth audio | After a headset disconnects, the Android audio stream reopens when the route comes back |
| Dual-screen picture | GLES display transfers follow Pocket Native 0.7.5, including a transfer that draws only the fragments it covers |
| Play Coins | Shared count on the library line and in **Settings › 3DS system**. A console that has not walked starts at 42 |
| Resolution | Ticked slider from 0.5× to the device cap, in 0.25 steps. Changing it needs a restart |

Packs stamped **0.9.6** are offered a rebuild on **0.9.7**.

## How it works

**Ahead-of-time (AOT) recompilation**, not “emulate the CPU every frame.”

A classic 3DS emulator interprets or JIT-compiles guest code **while you
play**. That costs too much on a $40 handheld. Apricot Native (like Pocket
Native upstream) runs **3dsrecomp** once up front — on your PC kit or in the
Android app — and turns the game's code into a **native ARM64 program**. At
play time that program runs on the device CPU; Zakuro supplies the remaining
**host** pieces the recompiled game still calls: 3DS system services, GPU via
OpenGL ES, sound, and a handheld frontend. Shaders are also prepared ahead of
the first start where possible.

That's enough even for an R36S, a quad Cortex-A35 with a Mali-G31 and
1 GB of RAM — and for dual-screen Android devices such as the AYN Thor.

You bring your own games: **no game data is included**, and Apricot
Native only works with games dumped from your own console. **No
precompiled shaders are included either**, so each game builds its own
the first time it runs.

Apricot Native inherits Pocket Native's AOT stack on top of
[3dsrecomp](https://github.com/fearkov/3dsrecomp) (recompiler) and
[Zakuro](https://github.com/fearkov/zakuro) (host for recompiled titles),
both by fearkov:

- **AOT recompiler** that writes most of a game's code as ARM64, with C for
  the rest
- an OpenGL ES 3.1 renderer, tuned for Mali and modern Android GPUs
- a frontend for handhelds with no desktop: KMS or the framebuffer for
  the screens, evdev for the buttons, ALSA for sound
- an in-game menu for layouts, frame cap, power, controls and per-game
  settings
- per-game profiles in `titles/`, and a probe mode for trying games
- a kit with a window that builds your games on Windows or Linux with no
  container, works out their shaders ahead of time
- an Android app that plays the games and can build them on the phone
- a lot of performance work for low-powered handhelds and Android

## Games

Pokémon Omega Ruby and Alpha Sapphire are the showcase and play well.
Pokémon X and Y, Sun and Moon, Animal Crossing: New Leaf, Mario Kart 7,
Smash, A Link Between Worlds, both Project X Zones and Minecraft: New
Nintendo 3DS Edition are playable, and plenty more get somewhere. It's
still early days: a game nobody has tried may not boot at all, or it might
run at 60 fps, we won't know till you try it.

The [compatibility list](docs/compatibility.md) has what's known for
each game, and the kit's window shows it next to each game you add. Tried
one that isn't on it? Please
[open an issue](https://github.com/MicheleYin/apricot-native/issues)
on this fork or upstream, working or not, with the game's `log.txt`.

## Handhelds

| Handheld | Chip | Systems | State |
|---|---|---|---|
| R36S and its clones | RK3326, Mali-G31 | ArkOS, dArkOS, dArkOSRE, ArkOS and dArkOS for clones, ROCKNIX | The main Linux target upstream; developed and tested on an R36S with ArkOS |
| Powkiddy RX6H | RK3326, Mali-G31 | dArkOS for clones | Played by testers. No FN button: L3 does its job. Its Mali driver crashes while building some games' shaders: the game notes the shader and gets past it on its next start |
| Anbernic RG351P and RG351M | RK3326, Mali-G31 | ArkOS, ROCKNIX | The OSH PB board's buttons and sticks are mapped, under ROCKNIX too |
| Anbernic H700 handhelds: RG35XX and RG40XX families, RG CubeXX | H700, Mali-G31 | Knulli, muOS | Played by testers: Super Mario 3D Land, A Link Between Worlds, Smash, Project X Zone 1 and 2, Shantae and the Pirate's Curse, Dragon Ball Z: Extreme Butoden, Kingdom Hearts 3D, Pokémon Omega Ruby, Donkey Kong Country Returns 3D, Bravely Default |
| Anbernic RG353 and RG503 | RK3566, Mali-G52 | ArkOS, ROCKNIX | Buttons mapped, no tester report yet |
| Miyoo Flip | RK3566, Mali-G52 | spruceOS 4.2 | Played: Ocarina of Time 3D, Majora's Mask 3D, Pokémon Omega Ruby/Sun/Y, Metroid: Samus Returns, Mario Kart 7, NSMB2, SM3DL, ALBW. Pad `MIYOO Player1`; spruce leaves two cores offline, `run.sh` wakes them |
| Anbernic RG52 Mini | RK3562 | dArkOS | Played by testers |
| Anbernic RG DS and RG DS Plus | RK3568, Mali-G52, two screens | ROCKNIX, BananaOS, Android | Dual-screen Pocket DS focus: both screens and both touch screens. Played under ROCKNIX: Pokémon Alpha Sapphire at full speed. Anbernic's own Linux not yet: one screen only, buttons not found |
| TrimUI handhelds | PowerVR | TrimUI's own firmware | Draws on the PowerVR GPU since 0.6.0 ([#70](https://github.com/whovian64/pocket-native/pull/70), AleWiccan) |
| MagicX Zero 40 | | | Its portrait panel is handled, both screens using the whole of it ([#88](https://github.com/whovian64/pocket-native/issues/88)) |
| One-stick handhelds (Dgame, Miniloong Pocket 1 ...) | | | **Controls > Left stick > Touch cursor** puts the touch cursor on the only stick |
| **AYN Thor** | Snapdragon 8 Gen 2, two screens | Android | **Primary test device for this fork.** Both screens, touch, and the Android launcher (packs, originals, Free up space) are developed and verified here |
| Android phones | | Android | Works, with touch controls or a gamepad |

Screens other than the R36S's 640x480 work: the layouts follow the
panel's shape (16:9, square, portrait, 720x480, 1024x768), and **Display >
Rotation** turns the picture for a panel mounted sideways.

## Systems

| System | State |
|---|---|
| ArkOS | The main Linux target. Its EmulationStation lists the `Apricot Native` folder under Ports only with **Scan Ports folder on boot** on (Start > UI Settings) |
| dArkOS, dArkOSRE, ArkOS and dArkOS for clones | Played by testers on R36S clones, the RX6H and the RG52 Mini |
| Knulli | Played by testers on H700 handhelds. Ports run as root, with no sudo. **Power**'s Balanced and Performance hold the H700's GPU at its top speed, and the game's log says what it got |
| muOS | Played by testers on H700 handhelds. The screens go through `/dev/fb0`, muOS having no `libgbm`, and both of muOS's pads are read: its kernel's `muOS-Keys` and the one muOS makes itself. **Power**'s Balanced and Performance raise the H700's GPU clock as well as the CPU's |
| spruceOS 4.2 | Played on the Miyoo Flip. The TrimUI Smart Pro's pad is found under it too |
| ROCKNIX | Played on the RG DS, with Mali's own driver. The launcher hands sway's panels to the game and back. Pads numbering their buttons the usual way are read (the R36S's `r36s_Gamepad` among them), and the PS5 pad InputPlumber stands in for the RK3566 handhelds' own from ROCKNIX 20261101 |
| BananaOS | Played by testers on the RG DS and the RG DS Plus. Both panels are lit since 0.6.0, the picture stacked as under ROCKNIX |
| TrimUI's own firmware | Draws on the PowerVR GPU since 0.6.0 |
| nuubOS | Its desktop keeps the panel while a port runs, so the screens go to a Wayland window there instead, slowly so far |
| Android 11 or newer, 64-bit | Primary test platform is the **AYN Thor**; also works on phones and the RG DS, with one screen or two. Phone motion sensors or a compatible connected controller's sensors stand in for the console's; controller motion sensor access requires Android 12+. The app can build games itself on a phone with 4 GB of memory or more (8 GB for big games). Build workers are limited by currently available memory, though Android can still stop a large build when the device is under pressure |
| AmberELEC | Not yet |

### The RG DS under ROCKNIX

The 3DS's top screen goes on the top panel and its bottom screen on the
bottom one, which you can touch. A tap of L2 or FN + L1 swaps them.
**Display > Aspect ratio** shapes the top screen on its panel as it does
on one screen, and **Crop** there fills the top panel with the top
screen's 4:3 middle, its sides cut off. **Display > Stretch** fills a
panel instead of keeping the screen's shape.
Sway, ROCKNIX's desktop, keeps running while you play: the launcher
switches the console away from it, which hands the panels to the game,
and switches back when you quit.

If something comes out wrong, these go in `run.sh` next to the other
`export` lines:

| Setting | Does |
|---|---|
| `ZAKURO_KMS_TOP=DSI-1` | Puts the top screen on the other panel (`DSI-2` by default) |
| `ZAKURO_KMS_SINGLE=1` | Uses one panel only, as on a handheld with one screen |
| `ZAKURO_TOUCH_BOTTOM=...` | Names the bottom panel's touch screen by its place in `/sys` (`fe5e0000.i2c` by default) |
| `ZAKURO_TOUCH_FLIP=x`, `y` or `xy` | Mirrors the touch screens, for touches landing on the wrong side |

The game's log is `log.txt` in its `data` folder: please add it to a
report.

## Android launcher

The app opens to the library. In landscape the launcher hides Android's
status and navigation bars on both screens, as a game does; a swipe from the
edge shows them for a moment. Portrait keeps the bars. When there are multiple library states, Home
shows Peanuts-style **All**, **Building**, **Ready**, and **Build needed**
tabs. Choose **Grid**, **Row**, **Compact**, **Carousel**, or **Covers**; sort
by last played, name, recently added, or play time. On portrait phones,
**Find**, **Sort**, and **View** move into a bottom dock; on wider layouts they
sit in the Home toolbar. **Settings** uses a left section list and a right
detail pane on wider screens; on a tablet or an upright phone it opens on an
overview of sections, and Back from a section returns there. With two screens, the companion
shows the focused setting's description and value, or a game's current value,
default status and available choices. While the library is open, a second
display can show the selected cover with **Play** / **Details**; that card
closes before a game starts so Zakuro can use both panels, then returns when
you quit. The library line shows the app version and the shared **Play Coins**
count.

The library discovers **packs** (settled title folders with `game.3ds`) and
**originals** (loose dumps) automatically. Tap a ready tile to play; a dump
cover opens Manage → **Build**. While a title compiles, progress stays on the
cover and under the **Building** filter; **Open Builds** (cover, pin, Manage,
game page, the game Build page while that title is building, or the build
notification) opens **Builds** with a Now tab (stages and Up next) and a
History tab (Retry on failures). Back returns to the page that opened Builds.
Now can pause or stop the active build. Pause finishes the current step, then
waits. Stop ends only that game; games still waiting stay in the queue. A
waiting game can **Build next**, **Move up**, **Move down**, or leave the queue.
History can share or save a zip of that build's log. Build failures also show a
launcher popup; full diagnostics remain in History. After a dump builds,
**Settings › Library › Free up space** can delete the original to reclaim
storage. Hold a tile or press **Y** for options, including **Pin shortcut**.
**Settings > Library** has **Rescan game packs**. **Settings > Storage ›
Choose folders** sets the scanned packs root plus optional save and
build/shader roots (title-ID subfolders); per-game overrides win. **Move
game** in Details copies a whole pack to another folder and points the
library at the new copy.

**Settings › Library & storage › Storage breakdown** lists each game's pack,
saves, shader/build data, and compiled code with storage meters. While a game
builds, its staged output is compared with free space on the packs volume.
**Free up space** keeps original dumps separate as reclaimable files.

**Saves** on a title export or restore a ZIP (with an in-app safety backup),
clear savedata, or pick a custom save folder. Export can write an **Apricot
Native** ZIP or a **Citra / Azahar**-shaped ZIP; import auto-detects Apricot,
Citra/Azahar, and Checkpoint-style ZIPs. Raw DISA `.sav` dumps are recognized
but not unpacked yet — see [docs/save-interop.md](docs/save-interop.md).

**Game settings** on the launcher edit per-game values (Default follows global /
profile / built-in). Inherited boolean values show their effective state (for example,
**Default · On**) in the row and its details. The in-game menu keeps session
actions: resume, save states with a picture, controls, multiplayer, performance,
Amiibo, and stop. Graphics, Advanced, and other game options stay on the Game
page. On dual-screen devices, general
settings edited from either display update the same shared setting.
Advanced rows inherit **global Advanced defaults** until you override them.
**Resolution** is a ticked slider in 0.25 steps in general settings and game
settings. A game can choose **Default** to follow
the global value. **Adaptive resolution** sits under the same Scaling group:
a toggle, and a Downscale slider from 0% to 90% in 5% steps. **Settings › 3DS system › Play Coins** sets the shared
count, from 0 to 300.

**Settings › Screen & display › GPU drivers** is where you pick the driver.
The list shows System, the built-in Turnip when the build packed one, and
any driver you added. A radio marks the driver in use. Open a public release list to download a driver zip,
or pick a zip or a 64-bit ARM library already on the device. Nothing is
downloaded until you open a source. A game's Graphics page has the same
**GPU drivers** row. The pick applies from the next game start, when
Graphics API is Vulkan. See [GPU rendering](docs/gpu-backends.md).

**Settings › About** shows the apricot artwork and the version line, with
**Overview**, **Credits**, and **Licenses** tabs for the fork, the host, the
recompiler, and the licenses that ship with the app.

**Title updates and DLC** are read from the configured Originals (ROMs)
folder during first builds and pack rebuilds. Keep each CIA beside its base
ROM, or put matching add-ons directly in the Originals root. Updates are
recompiled into the pack; DLC is baked into it and exposed to the game at
runtime. Encrypted CIAs need the required keys. See
[Title updates and DLC](docs/title-updates.md) for matching rules and current
runtime limits.

**Amiibo support is off by default**; enable it globally or per game. The
in-game **NFC / Amiibo → Amiibo** menu can choose a compatible Amiibo from
the bundled 3DS catalog, load a user-provided `.bin` dump, or use Android's
physical NFC reader when available. Keyless virtual tags provide public
identity data only, so games requiring encrypted tag data may not work. See
[NFC & Amiibo](docs/amiibo-nfc.md) for details.

Package: `com.micheleyin.apricotnative`. See
[`design/apricot-native/README.md`](design/apricot-native/README.md) for
Orchard Mist tokens.

## Controls

| Handheld | 3DS |
|---|---|
| A / B / X / Y | A / B / X / Y |
| L1 / R1 | L / R |
| D-pad | D-pad |
| Left stick | Circle pad, or the D-pad or the touch cursor (**Controls > Left stick**) |
| Right stick | New 3DS C-stick by default (L2 / R2 as ZL / ZR); **R3** switches to the touch cursor |
| L2 / R2 | ZL / ZR in C-stick mode; L2 tilts and R2 touches in touch-cursor mode |
| R3 | Switches the right stick between C-stick (ZL/ZR) and touch cursor |
| Touch screen | Touches the bottom screen where it is shown (RG DS under ROCKNIX, Android) |
| L2 held + right stick | Tilts the console when the stick is the touch cursor. On Android, tilting the device does too |
| Start / Select | Start / Select |

| Hotkey | Does |
|---|---|
| Tap FN, or L3 + R2 | Opens the menu and pauses |
| FN + Start | Quits |
| Tap L2, or FN + L1 | Swaps the screens |
| FN + R1 | Switches between both screens and one big screen |
| FN + Select | Switches the D-pad between D-pad, circle pad and touch cursor |

On a handheld with no FN button, L3 does what FN does.

A game's **Controls** page groups **Button mapping**, touch cursor rows,
**Controller mapping**, and **Input**, matching Settings › Controls.
**Button mapping** maps your handheld's buttons to each 3DS button,
including New 3DS ZL and ZR. **Right stick** selects the
C-stick or touch cursor independently of the global default.

**Settings › Controls** keeps face-button layout, stick routing, input
options, and in-game shortcuts on the main page, with dedicated **Controllers**
and **Touch controls** subpages. Controllers shows every connected pad in a
compact switcher, with external controllers first and device-specific button
setup, stick calibration, and navigation haptics. It also provides live input
feedback and gyro source selection/testing. Controller navigation haptics use
the controller vibrator when Android exposes one, with phone haptics as
fallback. Controller gyro is used when Android exposes both controller motion
sensors; the phone remains the configurable fallback. Per-game 3DS button
mappings remain available separately and override the A/B layout for that
title.

On Android, the touch controls cover all of this, with a Menu button in
place of FN, and a C-stick with ZL and ZR for New 3DS games. They hide
while you use a gamepad. A finger on a face button or the D-pad can slide
onto a neighbour; between two face buttons it can press both. A finger that
lands on a stick keeps that stick until it lifts. Touches that miss the
controls and land on the bottom screen are the 3DS touch screen.
**Settings › Controls › Touch controls › Edit touch controls**, or
**Controls > Edit touch controls** in the menu, opens the layout editor,
separately for holding the device upright and sideways. Drag a control to
move it, tap it for size, presses, look and hide, pinch with two fingers to
resize, and use Undo, Grid, Buttons, Colors, Reset and Done along the top.

## The menu

On Android, Back / FN opens a **PocketUi Settings sheet** (same Orchard Mist
cards as the launcher). Linux handhelds keep the Rust overlay menu; Android
falls back to it if the sheet fails. Stick and D-pad move the focus; every
row has a short help line.

- **Picture:** layout (big top, side by side, one screen, original size,
  Overlay, Hybrid, Custom, and more), aspect ratio, widescreen, filter,
  render resolution, smooth scaling, frame interpolation, shader and
  saving popups, rotation, and the paused menu on the bottom screen when
  a second screen is available
- **Speed:** frame cap (15 through 60, then 90, 120, or Unlimited, kept
  per game), fast forward, power (saver, balanced, performance), save
  states, and **Performance HUD** — one On/Off toggle for a
  Peanuts-style dark pill (FPS, level-coloured frame bars, 1% low, SoC
  temp, battery, clock) while playing
- **This game:** options from the game's profile, where it has some
- **Controls:** touch cursor speed, the touch cursor shown or hidden
  (on two screens Auto shows it only while the stick moves it), Nintendo
  or Xbox A/B, the left stick as circle pad, D-pad or touch cursor, the
  D-pad's job, the right stick as touch cursor or C-stick, tilt
  directions, the touch controls on Android, and **Button mapping**
- **Game:** resume, advanced settings, reset, quit

On a dual-screen handheld (AYN Thor, RG DS), **Secondary display** is
Azahar-style: **Off (both on main)** enables full **Screen layout** (Big
top, Side by side, …) on the main/top panel — useful when docked;
**Bottom screen** / **Top screen** put that 3DS screen on the companion.
While secondary is on, layout choices are kept for when you turn it Off;
**Stretch panels** letterboxes or fills each display, and Aspect collapses
to keep-shape vs stretch-to-fill. **Smooth filtering**, **Render
resolution**, and **Adaptive resolution** are always available. Resolution is a ticked slider in 0.25
steps and needs a restart. Adaptive resolution can lower the drawn size by the Downscale percent while the GPU can't keep up. The Performance HUD prefers the bottom display
when one is available. The pause sheet can open on the bottom screen too
when that option is on.

The layout and which screen is on top are kept per game, a game played
for the first time starting with the last one used. Strong devices (PCs,
strong phones) start at 2x resolution and 60 fps.

**Advanced settings** are saved per game, and on Android they inherit
**global Advanced defaults** (Settings › Advanced) until a title overrides
them. They switch the engine's speed hacks and its graphics, CPU and loading
options for a game that doesn't run or look right, and set the language and
region the game is told, and **Your name**, which every game is told.
**Most compatible** turns off every speed hack at once: if that fixes a
game, turn them back on one at a time to find the one it trips over.
Settings under a "requires restart" heading need **Restart game**, and
**Reset to defaults** puts a game back to what it starts with.

**Experimental cores.** **Advanced > CPU** has **3DS second core** and
**New 3DS third core**, which run those cores on threads of their own.
They're on by default (with New 3DS mode). They can help on devices with 6 or more cores; on
4-core handhelds like the R36S the second core is about even in my testing
and the third core is a bit slower.

**Aspect ratio > Crop** shows the top screen's 4:3 middle, its sides cut
off, a little bigger than the whole of it would be: on a 4:3 panel the
top screen fills it.

**Frame interpolation** draws an in-between picture for a game running
below the target, up to 30 or 60 fps. It follows motion in 16 pixel
blocks, so slow scenes come out smooth and fast ones can smear thin
details. It's off by default.

**Typing.** A game that asks for a name or other text opens a keyboard
over the bottom screen, the game waiting under it: the d-pad and A type,
or a finger on the bottom screen. On one panel where the bottom screen
is small, it's shown by itself while you type.

**Texture packs.** A Citra or Azahar texture pack goes in a `textures`
folder in the game's `data` folder, next to its `log.txt`: what the pack
puts in `load/textures/<title id>/`, its PNGs and `pack.json`. Import,
replace, and remove copy or delete that pack in the background, with
progress on the textures page and in a notification. The textures page stays
on the pack you are looking at while that work runs. Opening a game or its
mods page only checks whether a pack is installed, and does not list every
picture. It needs the GPU drawing, and its pictures take memory, so a big
pack may be too much for a handheld with 1 GB.

## For developers

| Path | What's in it |
|---|---|
| `engine/` | Zakuro **host** for AOT-recompiled games: CPU helpers, GPU, file systems, system services |
| `engine/gpu/src/raster/gles.rs` | The OpenGL ES renderer: surfaces, textures, draws and transfers |
| `engine/gpu/src/raster/gles/` | Its parts: the GLSL (`sources.rs`), building programs and the compiler threads (`programs.rs`), getting pictures onto the panels (`display.rs`) |
| `recompiler/` | **3dsrecomp** AOT recompiler: game code → ARM64 and C, plus the kit's build (`kit.rs`, `compile.rs`) |
| `frontend/` | The `pocket-native` program: panel, input, sound, menu, probe |
| `android/` | The Android app's native side, the build on the phone included |
| `kit/` | The kit's window |
| `titles/<title id>/` | Per-game profiles, shader lists and hand-written code overrides |
| `scripts/` | The kit's build scripts (`build.sh`, `build.ps1`, `container/`), the Android build (`scripts/android/`) and what runs on the handheld (`device/`) |
| `tools/` | Build helpers: title IDs, `.cia` and `.3ds` decryption, the system font, licenses |
| `AGENTS.md` | Agent / SEO entry: fork lineage, identifiers, where to start |

Apricot Native builds and runs on a Linux PC too, with Mesa's OpenGL ES:

```bash
cargo build --release -p pocket-native
cargo test --workspace --features zakuro-gpu/gles
```

Android launcher unit tests (JDK-only, no emulator) live under
`scripts/android/tests/` and run in CI via:

```bash
bash scripts/android/run_jdk_tests.sh
```

### Code coverage

Rust (workspace, needs `cargo-llvm-cov` and `llvm-tools-preview`):

```bash
cargo install cargo-llvm-cov --locked
bash scripts/coverage-rust.sh
# → coverage/rust/{lcov.info,cobertura.xml,html/}
```

Java launcher suite (JaCoCo over the same JDK tests):

```bash
bash scripts/android/run_jdk_tests.sh --coverage
# → coverage/java/{jacoco.xml,html/}
```

CI uploads both as workflow artifacts (`coverage-rust`, `coverage-java`).
Java coverage only includes sources that `run_jdk_tests.sh` compiles
(no `import android.*` yet).

GitHub Actions builds an Android test APK on pushes and pull requests. Open
the **Build Android test APK** run and download its `apricot-native-test-apk`
artifact; you can also trigger the
[workflow](.github/workflows/android-apk.yml) manually from the Actions tab.
The test APK installs beside the release app. The LLVM compiler is cached
across app commits; its expensive build is repeated only when the compiler
version changes or the workflow's `cache-v1` key is deliberately bumped.
The same workflow builds libadrenotools and packs it into the test APK, so
an imported Vulkan driver can load.

With no panel, `ZAKURO_PANEL_SHOT=file.ppm` draws offscreen and saves
what the panel would show (a `%` in the name saves every frame).
`--probe` runs a game unattended and writes a report.
[docs/games.md](docs/games.md) covers probing a game, writing its
profile and the advanced settings a profile can set.

## Credits and license

See [CREDITS.md](CREDITS.md). Apricot Native is under the MIT license,
like Zakuro and Pocket Native, see [LICENSE](LICENSE). Logos may have
extra terms at the end of [LICENSE](LICENSE). The menu font is under the SIL
Open Font License, see [assets/fonts/OFL.txt](assets/fonts/OFL.txt).
Every build also puts `LICENSE`, `CREDITS.md`, `OFL.txt` and
`THIRD_PARTY_LICENSES.txt` in `Apricot Native/apricot-native`.

Apricot Native is not affiliated with or endorsed by Nintendo. Nintendo
3DS and the game names are trademarks of their owners. Not affiliated with
upstream Pocket Native releases beyond this being a public fork of that
codebase.
