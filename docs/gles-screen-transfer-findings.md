# GLES bottom-screen transfer findings

## Current path

Apricot Native now uses the Pocket Native 0.7.5 GLES display-transfer path.
That path draws the fragments a transfer covers, keys transfer programs, and
falls back to the CPU when the same surface is both source and destination.

The earlier Apricot covering-row rule is gone. That rule copied from the
surface whose dirty rows covered the copied rows, and read coherent memory
when no drawing covered those rows. Pocket Native 0.7.5 replaces it.

## Earlier Thor history

On an AYN Thor running Android 13, Pokémon Omega Ruby intermittently showed
the primary screen duplicated on the secondary/bottom screen when using the
GLES transfer path. Synchronizing the bottom transfer source through the
normal GPU memory-coherence path removed the visible issue in that run.

The earlier Apricot workaround synced the bottom transfer source with
`Gpu::sync_memory_for` and left the transfer on the GPU. That was not a global
`glFlush`, a `glFinish`, or a CPU-transfer fallback.

Later Apricot builds used the covering-row rule: a display transfer copied
from the surface whose dirty rows covered the copied rows, the same rule
texture sampling uses for an overlapping taller cache. If no drawing covered
those rows, the transfer read coherent memory. GPU display transfers stayed
on. That local rule was discarded when the GLES sources moved to Pocket
Native 0.7.5.

## Evidence from the Thor runs

| Test | Result |
|---|---|
| Bottom-screen CPU transfers | User reports the duplication disappears. This bypasses the GLES GPU transfer path. |
| GL memory barrier before transfer dispatch | Did not fix the issue. |
| `glFlush()` before source lookup | Did not fix the issue; submission alone was insufficient. |
| GPU fence/server-side wait before source lookup | Switch was confirmed active on device, but duplication and verifier mismatches persisted. |
| `glFinish()` on the GLES worker before source lookup | Confirmed active, but duplication and verifier mismatches persisted in the latest run. |
| Source-range coherence sync before the bottom GLES transfer | User confirms the issue disappears. The device log confirmed the sync ran and sampled verifier outputs matched. |

Failing runs reported differences of up to 169,920 of 230,400 bytes at each
bottom output (`0x1F000000` and `0x1F038400`). The GLES transfer input was
256x512 RGBA8 (524,288 bytes); the selected cached source surface was logged
at `0x1F070800`, row 192. The verifier is diagnostic and may compare different
source snapshots, so treat it as supporting evidence rather than proof of a
shader error.

These results point to guest-memory/GLES-source coherence rather than simple
GPU command submission or completion. The exact stale-data path is not yet
proven.

## Follow-up

Play Omega Ruby and other dual-screen titles on the Thor with the 0.7.5 GLES
path, and confirm the secondary screen stays correct while upscaling still
works.
