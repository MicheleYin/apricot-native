# GPU rendering

The app's Android and handheld renderer uses OpenGL ES 3.1 through
`zakuro-gpu`, or Vulkan. Settings › Screen & display can switch the graphics
API and pick a GPU driver. A game's Graphics settings can leave
that choice on Default or pick its own API and driver. The choice applies
from the next start.
An Adreno 6xx, 7xx, or 8xx phone starts Vulkan with the built-in Turnip
when the player has not chosen and Vulkan has not crashed. Other devices,
including a phone whose GPU is not one of those Adrenos, use OpenGL ES
until the player switches.

If Vulkan fails to start, the game draws with OpenGL ES and says so. If a
start with Vulkan crashes before a picture is up, the next start uses
OpenGL ES, including when Vulkan was the player's own choice.

A custom driver is a zip or a 64-bit ARM library imported from Settings. It
is kept in the app's `drivers` folder. The system driver stays available.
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

A GLES display transfer copies from the drawing whose dirty rows cover the
rows being copied. A taller cached surface that only drew elsewhere in the
same memory is left out. If no drawing covers those rows, the transfer reads
coherent memory instead of that stale cache. GPU display transfers stay on.
