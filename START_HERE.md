# Start here

**Apricot Native** is a fork of
[Pocket Native](https://github.com/whovian64/pocket-native) for Nintendo
**3DS** games. It uses **ahead-of-time (AOT) recompilation** (not classic
emulation while you play): Pocket DS titles are rebuilt into a native program
for Android and Linux handhelds. It is developed and tested on an **AYN Thor**.
It doesn't come with games, and it doesn't play your dumps directly. Each of
your 3DS games is AOT-recompiled for your device first. There are two ways to
do that:

- **On a PC (Windows or Linux)** with the kit, a program for any device:
  drop your games on it, then copy the `Apricot Native` folder it makes to
  your handheld's card, or add it in the Android app.
- **On an Android phone**, in the app itself: pick a folder with your
  games and it builds them right there.

Before you start, check [which games work](docs/compatibility.md),
[which handhelds](README.md#handhelds) and
[which systems](README.md#systems).

## What you need

- **A device:**
  - a Linux handheld from the [list](README.md#handhelds), or
  - an Android phone or handheld with Android 11 or newer, 64-bit (almost
    any from the last few years)
- **Something to build the games on**, one of:
  - **a PC with Windows or Linux.** Docker or Podman aren't needed any
    more, the kit builds by itself. Windows on Arm laptops work too in my
    testing. Free space: two to three times each game's size for each game
    you build, plus a small compiler the first build downloads once (44 MB
    on Linux, 75 MB on Windows).
  - **the Android app on a phone with 4 GB of memory or more.** With less
    than 8 GB a big game may not build, and on a slower phone a big game
    takes half an hour or more. The app tells you before it starts.
- **Your own games**, dumped from your own console: a `.3ds`/`.cci` or
  a `.cia`, also compressed as `.zcci`/`.zcia`. An encrypted one, and any
  `.cia`, needs your console's `aes_keys.txt` too. Any region works.
  Optional **title updates** (`.cia` with title id `0004000E…`) bake into
  the pack at build time — put `update.cia` or `Game.update.cia` beside
  the base dump. See [`docs/title-updates.md`](docs/title-updates.md).

## 1. Get the kit (PC)

Building on your phone instead? Skip to [step 2b](#2b-or-build-on-your-phone).

Open the [latest release](https://github.com/MicheleYin/apricot-native/releases/latest)
and download, under Assets:

- **Windows:** `pocket-native-kit.exe`
- **Linux:** `Pocket_Native_Kit-*version*-x86_64.AppImage`. Make it
  executable first: right-click it, Properties, tick "Allow executing file as
  program" (or `chmod +x` it in a terminal).

That one file is the whole kit. Open it and it sets itself up the first
time, and it tells you when a new version is out.

Rather use scripts or a terminal? See [The kit as a folder](#the-kit-as-a-folder)
below.

## 2. Build your games (PC)

Open the kit. Then:

1. **Drop your games on the window**, or use **Add games…** or **Find
   games in a folder…**. Each game shows what the
   [compatibility list](docs/compatibility.md) says about it.
2. **Console keys:** a `.cia` or an encrypted game needs your console's
   `aes_keys.txt`. **Choose…** it, or put it next to the game and the kit
   finds it.
3. Tick what you want:
   - **Precache shaders** works out, from a game's files, the shaders its
     3D models need, and the handheld builds them the first time the game
     starts instead of while you play. More on it [below](#precache-shaders).
   - **Build games only** leaves Apricot Native itself out, for a handheld
     or Android app that already has it: copy the folder it makes over the
     one you have.
4. **Build**, and wait. The window shows how far along each game is and
   keeps the log, which is also saved as `apricot-native-kit-log.txt` in
   the build folder as it goes.

The very first build downloads the small compiler once. After that, each
game takes a few minutes, a big one longer, most of it recompiling the
game's code. If the PC runs short on memory, the kit holds a compile back
and runs it again later, so a build may slow down near the end on a PC
with little memory.

When it's done, **Open the build folder**. Unless you changed it with
**Build into**, that's a `Apricot Native` folder in your home folder
(`C:\Users\<you>\Apricot Native` on Windows, `~/Apricot Native` on Linux).
In it is the `Apricot Native` folder with your games, the one that goes on
your device. Building more games later adds them to the same folder.

Windows says it protected your PC, or Linux won't open the kit? See
[If something goes wrong](#if-something-goes-wrong).

### Precache shaders

With **Precache shaders** ticked, a game's first start builds its 3D
models' shaders before the game itself, with a progress bar and the time
left. That first start takes longer, several minutes on a Mali-G31 device
like the R36S, and B skips the rest. It reads the 3D models of games made
with Nintendo's own formats (NintendoWare and the SDK's H3D: Mario Kart 7,
Super Mario 3D Land, Animal Crossing, the Pokémon X/Y and Omega
Ruby/Alpha Sapphire games, Kirby, A Link Between Worlds and many more), and
games the kit has a shader list for. Menus, text, effects and other
games' shaders are built the first time they're drawn, as before.

**Share your shaders.** Each game keeps a list of the shaders it built on
your handheld. Copy the card's `Apricot Native` folder back into the kit's
build folder and run **Rebuild all games** with Precache shaders ticked:
the kit builds those shaders in too, and writes `Apricot Native/shaders to
share/<title id>.txt`. That file holds only GPU settings, no game data.
Send it to us (a GitHub issue or the Discord) and it goes into the kit, so
everyone's first start of that game has them, and other games' too where
they use the same shaders.

### The kit as a folder

For scripts or a terminal, download **pocket-native-kit-*version*.zip**
under Assets instead and unzip it somewhere: the folder you get is the kit,
with the same program in it (`pocket-native-kit.exe` or `pocket-native-kit`)
and the scripts beside it. Its build folder is `build` inside it.

Drag your games onto `Build a game.bat` (Windows) or `Build a game` (Linux),
or in a terminal in the kit's folder:

```bash
scripts/build.sh path/to/game.3ds path/to/other.cia --keys path/to/aes_keys.txt
```

or on Windows, in PowerShell, with your own files' paths:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\build.ps1 C:\path\to\game.3ds -Keys C:\path\to\aes_keys.txt
```

`--precache` (`-Precache`) and `--game-only` there do what the window's
boxes do. `Update Apricot Native` and `Rebuild all games` (`.bat` on Windows)
are its update and rebuild.

## 2b. Or build on your phone

1. **Install the app.** Download `apricot-native.apk` under Assets on the
   [latest release](https://github.com/MicheleYin/apricot-native/releases/latest)
   onto the phone and open it. The first time, Android asks you to allow
   installing apps from your browser or file manager. Later, Settings › App ›
   Check for update can download a newer APK from the same releases.
2. **Choose packs and originals folders** (Library setup, or Settings >
   Storage). Packs hold settled title folders for the library; originals
   hold loose dumps. Settled titles appear with a **Build needed** chip
   until you compile them.
3. **Build a game from Manage or the game page.** Tap a Build needed cover
   → **Build**, or open the game page **Build settings**. **Update** there
   rebuilds a pack stamped with an older Apricot Native. Progress stays on
   the cover and in the notification.
4. **Add console keys** if your games need them (a `.cia`, or an
   encrypted game).
5. **Precache shaders** in Settings › Library if you want shaders worked
   out ahead of the first start.

The first build downloads a compiler once. Each game shows up in the
library as soon as it's scanned (Build needed) and becomes Ready after
build. The build's log is `build.log` beside the games. Choose a
user-accessible folder (not app-private storage).

## 3. Put the games on your device

Built on your phone? They're in the app already, skip to [step 4](#4-play).

### On a Linux handheld

Put the handheld's SD card in your PC and copy the **whole**
`Apricot Native` folder from the build folder into the folder your system
keeps ports in:

| System | Where it goes |
|---|---|
| ArkOS, ArkOS4Clones, dArkOS, dArkOSRE | `roms/ports`, or `roms2/ports` with two cards |
| Knulli | `roms/ports` on the SHARE partition |
| muOS | `ROMS/Ports` |
| ROCKNIX | `roms/ports` on the GAMES partition (`/storage/roms/ports`) |

On ArkOS it ends up like this:

```
roms/ports/Apricot Native/Pokémon Omega Ruby.sh
roms/ports/Apricot Native/apricot-native/
```

The `.sh` files are the launchers, one per game, and `apricot-native`
holds the program and the games. They only work together, so copy the
folder as it is: don't rename anything or move files between the two.

Put the card back, restart the handheld's frontend (EmulationStation on
ArkOS), and your games are under Ports.

### On Android

1. **Install the app**, as in [step 2b](#2b-or-build-on-your-phone).
2. **Copy your games over.** Copy the `Apricot Native` folder from the
   kit's build folder onto the device, for example into `Download`
   over USB.
3. **Choose that folder in the app.** Tap **Choose folder** (or
   **Settings > Storage**), pick the folder that contains your game
   folders, and allow access. The library scans it for folders with
   `game.3ds` and lists them with a **Build needed** chip when they are
   not compiled yet. Build or Update each title from Manage / the game page.

Games stay in the folder you chose. Uninstalling the app does not remove
that shared folder. To update the app, install a newer `.apk` over the
old one.

## 4. Play

**The first start of each game is slow.** It builds the GPU programs
the game needs, which can take a few minutes with a black screen or a
stuttering title screen. Let it run. After that, each start shows
**Loading shaders** for a few seconds while it loads the ones it built
before (B skips it), and any that were still missing get built as you
play.

### On a Linux handheld

The buttons you need right away:

- **A tap of FN** opens the menu and pauses the game. No FN button? Press
  **L3 and R2** together.
- **FN + Start** quits (**L3 + Start** without FN).
- The **right stick** is the **C-stick** by default (**L2** / **R2** as
  **ZL** / **ZR**). **R3** switches it to a touch cursor over the bottom
  screen. Only one stick? **Controls > Left stick > Touch cursor**.
- **Controls > Button mapping** can remap ZL and ZR for each game, and
  **Right stick** can override the global C-stick / touch-cursor mode.

The full list of controls is in the [README](README.md#controls).

### On Android

Tap a game to play it. Search by its name or title ID, sort by name or
title ID, and filter by the build version recorded in the app. **Details**
shows the title ID, game-file size and whether the game is up to date;
from there you can play, pin a home-screen shortcut, or use **Build
settings** (**Update** when the pack was built with an older Apricot Native,
or **Build** / **Rebuild**). Manage on a cover has the same Update setting.
**Manage save**
exports or restores a ZIP, or deletes that game's savedata; restore and
delete make an in-app safety backup first. Export can write an Apricot Native
ZIP or a Citra/Azahar-shaped ZIP. Import auto-detects Apricot, Citra/Azahar,
and Checkpoint-style ZIPs (raw DISA `.sav` dumps are recognized but not
unpacked yet — see [`docs/save-interop.md`](docs/save-interop.md)). Export a
copy somewhere outside the app to keep it if you uninstall Apricot Native.
These actions touch only the selected save folder (by default
`data/user/savedata/<title ID>`), not logs or other game data, and are
unavailable while a game is running.
**Game folders** lets you select this title's existing game folder, save
folder, and build/shader data folder. Picking a game folder changes which
folder the library uses; it does not move it. When a selected save folder is
empty, you can copy the current save into it without changing the original.
**Help & report** shows metadata and
the log files for that title; copy or share its report to include those
title-specific logs. It does not estimate compatibility. Long-press a game
to pin a home-screen shortcut on launchers that support shortcuts. Touch
controls cover everything, and a gamepad works too: the touch controls hide
while you use one and come back when you touch the screen.
Search fields and games' text-entry requests use Android's on-screen keyboard
without opening the full-screen extract editor; in-game text entry appears in
a dialog over the game.
**Game settings** edits per-game values, with
Default following the global, game-profile or built-in value. **Reset all game
settings** asks for confirmation and removes only that game's overrides;
settings cannot be edited or reset while that title is running. Use the
D-pad and A/Enter to navigate and choose; Android Back returns to the game
list, and returning from a setting choice restores the focused row. The
in-game menu is for play: Back to the game, Save, Controls, Multiplayer,
Performance, Amiibo, Restart, and Stop. Graphics and Advanced stay on the
Game page.

**Settings › Library & storage** shows the chosen game folder and free space
there. **Storage breakdown** lists how much space each game uses.
**Choose folders** sets the scanned game folder plus optional save and
build/shader roots; save and build data use a title-ID subfolder, and
per-game choices take precedence. The
library is filled by scanning the game folder — there is no separate Add game
copy step. Changing the save root copies existing saves into empty per-title
folders when possible, keeping the originals. Shader lists are copied when
possible. Chosen folders need **All files access** and must be on the device's
internal or removable shared storage. **Move game** in Details copies and
verifies the whole game folder into a destination you pick, then switches the
library to the new copy while leaving the original in place.

- The on-screen **Menu** button, Android **Back**, and controller
  **Back/Mode** or **Menu** all open the same in-game menu. Press one again,
  or **B**, to close it and resume. **Save** keeps a picture of the moment
  with the state. **Controls** maps the pad and edits on-screen buttons.
  **Performance** shows FPS, power, and battery time left.
- **Settings › Controls › Touch controls › Edit touch controls**, or
  **Controls > Edit touch controls** in the menu, lets you drag the
  buttons and sticks where you want them and make them bigger or
  smaller, separately for holding the device upright and sideways.
  Tap a control for its size, presses, look and hide. Face buttons
  and the D-pad follow a sliding finger, and two face buttons can press
  together. New 3DS games get a C-stick and ZL/ZR.
- **Game settings > Controls** includes per-game ZL/ZR button mappings and
  a right-stick mode override for the C-stick or touch cursor.
- **Device**, at the top right of the app, groups and searches the global
  orientation, touch controls, aspect ratio, resolution, smooth scaling
  and screen-output controls. Under **Screen & display > Paused menu screen**,
  choose **Bottom screen** to show the paused in-game menu on the bottom
  screen while a second display is active. Both game screens stay in place;
  closing the menu resumes gameplay and restores the live bottom screen.
  Without an active second display the option is unavailable and the menu
  stays on the main screen. These settings apply to every game; per-game options
  are in Details > Game settings. On a handheld with
  two screens (AYN Thor, RG DS), Device also selects whether the bottom
  screen goes on the second
  one. **Copy game logs to Downloads** still exports the latest game's
  logs; use **Details > Help & report** for a selected game's logs. Device
  settings use a section selector on phones and a section rail on wide
  screens. The D-pad and A/Enter navigate and choose; Android Back returns
  to the game list, and the last focused setting is restored when Device is
  reopened.

  While the launcher is open, a second display automatically shows the
  selected game's cover, name, title ID, build and storage summary, with
  **Play** and **Details** actions. The library and its controller focus stay
  on the primary display. The launcher card closes before a game starts so
  the game can use the second display for its own screens, and returns when
  the launcher resumes. With no second display, the launcher behaves as
  usual.

### The menu

The menu has a line of help for each setting at the bottom. The ones
worth knowing first:

- **Performance > Frame cap:** 30 fps by default on handhelds, which is
  what most 3DS games run at, kept per game. 60 is there for the games made
  for 60. Strong devices (PCs, strong phones) start at 60, and at 2x
  resolution.
- **Display > Layout:** both screens, one big screen, side by side and
  more. FN + R1 switches between both screens and one big one in game
  on a Linux handheld.
- **This game:** options for that game, where it has any.
- **Advanced settings > Most compatible:** for a game that crashes or
  looks wrong, then **Restart game**. If that fixes it, the setting
  that broke it is one of the ones it turned off.

## Updating

**The kit** tells you when a new version is out: click **Update to
*version*** in its window (or, with the kit as a folder, open `Update
Apricot Native`). It downloads the new version into the kit and builds
every game in the build folder again from the copies the last build kept,
so you don't need your game files for it.

Then:

- **Linux handheld:** copy the `Apricot Native` folder onto the card
  again, over the old one.
- **Android, games built on the PC:** install the new `.apk`, then add the
  rebuilt `Apricot Native` folder in the app again. A game added again
  keeps its saves and settings.

**The Android app** looks for a new version itself and offers to download
and install it, your games and saves stay. Games built on the phone: open
**Manage** or the game page and tap **Update** to rebuild with the new
version from their own copies.

The menu shows which version you're running, at the top.

A game that ran parts of itself slowly, interpreted, writes down where in
`title.hints` beside it on the card. Copy the `Apricot Native` folder from
the card back over the one in the kit's build folder, then **Rebuild all
games** in the kit, and the build makes those parts run at full speed too. Copy the
folder onto the card again after. Games built on the phone keep their
hints themselves; **Update** on that game builds them in.

On Android with games built on the PC, the app keeps `title.hints` in the
game's own folder under the folder you chose in Settings > Storage. Copy it
into the same game's folder in the kit's build folder,
`Apricot Native/apricot-native/games/<title id>/`, then **Rebuild all games**
and point the app at the rebuilt tree again: its saves, settings and hints
stay.

## If something goes wrong

**Windows says it protected your PC, or asks whether to run the file.**
It does that for anything from the internet. Click **More info**, then
**Run anyway**.

**Nothing happens when you open the kit on Linux.** The file manager
doesn't run programs it doesn't trust yet. Allow it when it asks, or tick
"Allow executing file as program" in the file's properties, or `chmod +x`
it in a terminal.

**PowerShell says `build.ps1` is not digitally signed.** PowerShell
won't run scripts from the internet when started straight from it. Use
the kit's window or `Build a game.bat`, or start the script with
`-ExecutionPolicy Bypass` as in [The kit as a folder](#the-kit-as-a-folder).

**A build fails or crashes.** The kit's log is
`apricot-native-kit-log.txt` in the build folder: please send it. A game
that won't build with the kit's own compiler falls back to Docker or
Podman if one of them is running.

**The PC slows to a crawl or freezes during a big build.** It ran out of
memory. 0.6.5 holds a compile back when memory runs short, so update the
kit first. If it still happens, close other programs and build that game
on its own, and please send the kit's log.

**The build stops with "Killed" (`Killed signal terminated program
cc1`).** The PC ran out of memory while compiling. The build starts only
as many compiles at once as memory has room for, and when one runs out
anyway it goes again with fewer at once, so a "Killed" line on its own is
fine. If the build stops even so, close other programs and build again.

**Miis have no heads, or heads with no faces (experimental).** Mii heads
are drawn from the console's Mii parts, which are Nintendo's and can't come
with Apricot Native. The build gets them and copies them into every game it
builds:
- with your console's full `aes_keys.txt` (one with the `slot0x3DKeyX` and
  `common0` lines), it downloads them from Nintendo's update servers and
  opens them with your keys, as a 3DS gets its system data;
- a `CFL_Res.dat` from your own console, or the `00000000.app.romfs` Citra
  and Azahar keep them in (`nand/.../title/0004009b/00010202/content/`), put
  in the kit's folder (`%LOCALAPPDATA%\Apricot Native\kit` on Windows,
  `~/.local/share/apricot-native/kit` on Linux, when you use the kit's program
  on its own), works too, as does a game you build that carries
  them (Animal Crossing: New Leaf does).

Without them, Miis get an open-source placeholder head with no face. After
adding them, run **Rebuild all games** and copy the folder onto the card
again. This is experimental and may not work in every game. The game's log
says which head it used, so if your Miis look wrong, please send it.

**The build says the game is encrypted.** Give the kit your console's
`aes_keys.txt` and build again, or decrypt the dump first (GodMode9:
Decrypt file). An eShop game's `.cia` is encrypted with its title key too:
that needs the full `aes_keys.txt`, with the `slot0x3DKeyX` and `common0`
lines.

**The build says your aes_keys.txt has no line for a key.** Your
aes_keys.txt is missing keys. It needs a `generator=` line and a
`slot0x2CKeyX=` line, and newer games need `slot0x25KeyX`, `slot0x18KeyX`
or `slot0x1BKeyX` too. Dump it from your console again, or decrypt the game
first (GodMode9: Decrypt file) and build it without keys.

**The phone says it can't build games.** Building needs an Arm phone with
4 GB of memory or more and a processor that isn't too slow. Build them on
a PC with the kit instead, with **Build games only** ticked, copy the
`Apricot Native` folder onto the device, and choose that folder in
**Settings > Storage**.

**The update can't reach GitHub.** Check the connection and try again, or
download the new kit by hand as in step 1.

**The game isn't under Ports.** The folder is in the wrong place, or
the frontend hasn't been restarted. The whole `Apricot Native` folder
goes inside the ports folder. If it still doesn't show, your system may
only list launchers sitting directly in the ports folder. On ArkOS
that's EmulationStation's **Scan Ports folder on boot** (Start > UI
Settings), which is off by default: turn it on. Or move the `.sh` files
and the `apricot-native` folder out of `Apricot Native`, side by side
into the ports folder itself.

**The game is listed but won't start.** The folder arrived in pieces.
Delete it from the card and copy the whole folder again.

**The Android app says there's no game there.** Pick the `Pocket
Native` folder the kit made, the one with `apricot-native` inside.
Games built with a kit from 0.3.0 or before don't load on Android:
update the kit and build them again.

**A black screen for minutes on the first start.** Usually the GPU
programs being built, see step 4. If it never comes up, look in the
game's `log.txt`. On a Linux handheld, a line with
`could not initialize EGL` means the GPU didn't start for Pocket
Native, please report it.

**A game crashes, freezes or looks wrong.** Try **Advanced settings >
Most compatible** and **Restart game** first. The
[compatibility list](docs/compatibility.md) says what's known for each
game.

**A game that ran well is slow now.** An advanced setting may have been
changed: **Generic lighting** On, for one, makes Pokémon Sun and Moon
run at a fifth of their speed on an R36S. **Reset to defaults** at the
bottom of **Advanced settings**, then **Restart game**. That also picks up
a game's new defaults after an update, as Minecraft's in 0.6.5.

**A game crashes while its shaders build, with `gles-compiler` in
`log.txt`.** That's the GPU driver's own shader compiler crashing, as
the RX6H's does on some games. The log names the shader and the next
start leaves it out, so start the game again. Please send that first log,
it shows what the driver can't take.

## Reporting a problem

Open an [issue](https://github.com/MicheleYin/apricot-native/issues) or ask
on the [Discord](https://discord.gg/fZ7Q9hmWCd), and say:

- the device and the system on it (ArkOS, Knulli, muOS, Android ...)
- the game, and which region
- the Apricot Native version, from the top of the menu
- what happened, and where in the game

and attach the game's `log.txt`:

- **Linux handheld:** `Apricot Native/apricot-native/games/<title id>/data/log.txt`
  on the card
- **Android:** **Device > Copy game logs to Downloads** makes a
  `apricot-native-logs.txt` in Downloads, with the last run's log too.

Copy it off right after the problem, the next start of that game
replaces it. For a build problem, send `apricot-native-kit-log.txt` from
the kit's build folder, or the app's `build.log`.

A game that works is worth an issue too, it goes on the
[compatibility list](docs/compatibility.md).
