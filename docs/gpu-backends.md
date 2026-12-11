# GPU rendering

The app's Android and handheld renderer uses OpenGL ES 3.1 through
`zakuro-gpu`. The Settings UI does not offer a backend selector or custom
driver installation: Vulkan presentation and custom Vulkan ICD loading are
not wired into the active app renderer.

The workspace also vendors upstream `zakuro-gpu-standard`, which contains
Vulkan, OpenGL, and JIT implementations. It is not connected to the active
`zakuro-core` renderer path. Its presence does not enable Vulkan selection or
custom drivers in Apricot Native.

The in-game **Advanced > Renderer** option is separate. It switches PICA
drawing between software and the active host GPU renderer; it does not select
between graphics APIs.

Before a GLES display transfer reaches the bottom screen, its source range is
synchronized through the GPU memory-coherence path. The transfer still runs
on the GPU; this avoids stale GLES source contents on affected devices.
