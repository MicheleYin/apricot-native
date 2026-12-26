# GPU rendering

The app's Android and handheld renderer uses OpenGL ES 3.1 through
`zakuro-gpu`, or Vulkan. Settings › Screen & display can switch the graphics
API. Settings › Screen & display › GPU drivers picks the driver. A game's
Graphics settings can leave the API on Default or pick its own, and its
GPU drivers page can leave the driver on Default or pick one. The choice
applies from the next start.
An Adreno 6xx, 7xx, or 8xx phone starts Vulkan with the built-in Turnip
when the player has not chosen and Vulkan has not crashed. Other devices,
including a phone whose GPU is not one of those Adrenos, use OpenGL ES
until the player switches.

If Vulkan fails to start, the game draws with OpenGL ES and says so. If a
start with Vulkan crashes before a picture is up, the next start uses
OpenGL ES, including when Vulkan was the player's own choice.

Settings › Screen & display › GPU drivers lists the drivers on the device.
That list is where you pick the driver, and a radio marks the one in use. From the same page you can remove
one you added, add a zip or a 64-bit ARM library, or open a public GitHub
release list and install a driver zip. Nothing is downloaded until you
open a source. A game's Graphics page has the same GPU drivers row; a pick
there applies to that game. The driver is kept in the app's `drivers`
folder. The system driver stays available.
The Android test and release builds carry libadrenotools and its hooks, so
an imported driver can load. `ADRENOTOOLS` names the folder
`kit/build-adrenotools.sh` writes. Those builds also carry Turnip from
`kit/build-turnip.sh`, packed when `TURNIP_PACK` is set. Without
libadrenotools, Vulkan uses the system driver.
Android extracts the native libraries so those hooks sit in the app's
native library directory.

On Linux, Vulkan is the default only for a Mali-G52 under Panfrost when the
program carries PanVK beside it. Other Mali GPUs stay on OpenGL ES unless
switched. A crash falls back the same way.

The workspace also vendors upstream `zakuro-gpu-standard`, which contains
Vulkan, OpenGL, and JIT implementations. It is not connected to the active
`zakuro-core` renderer path.

The in-game **Advanced > Renderer** option is separate. It switches PICA
drawing between software and the active host GPU renderer; it does not select
between graphics APIs.

The GLES path is Pocket Native 0.7.5. A display transfer draws the fragments
it covers, reuses programs keyed by the transfer, and falls back to the CPU
when the same surface is both the source and the destination. GPU display
transfers stay on. See [GLES transfer findings](gles-screen-transfer-findings.md)
for the Thor bottom-screen history that led to dropping the earlier covering-row rule.
