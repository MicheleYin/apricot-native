# GLES bottom-screen transfer findings

## Handoff summary

On an AYN Thor running Android 13, Pokémon Omega Ruby intermittently showed
the primary screen duplicated on the secondary/bottom screen when using the
GLES transfer path. The user confirmed that synchronizing the bottom transfer
source through the normal GPU memory-coherence path removes the visible issue.

The minimal fix is in `engine/gpu/src/lib.rs`: before a GLES transfer that
reaches the bottom screen, synchronize the source range with
`Gpu::sync_memory_for`, then leave the transfer on the GPU. It is not a global
`glFlush`, a `glFinish`, or a CPU-transfer fallback.

## Evidence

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

## Performance and follow-up

The sync is limited to bottom-screen transfers, but can read a dirty GLES
surface back into guest memory and stall for synchronization. The 512 KiB
source range is the maximum observed per transfer; actual readback and frame
time costs have not been benchmarked. Measure frame times on device before
assuming the impact is negligible.

### Experimental deferred readback

The opt-in `ZAKURO_GLES_DEFER_BOTTOM_READBACK=1` switch skips the pre-transfer
source sync only when the GLES renderer can use a cached source surface
directly. If there is no matching surface or the GPU transfer declines the
operation, the existing synchronization and CPU fallback remain in place.
Later guest-memory access still synchronizes the surface normally. Leave the
switch unset for the known-correct behavior.

On the device, set this in the game's environment and restart the game:

```text
ZAKURO_GLES_DEFER_BOTTOM_READBACK=1
```

Compare against the baseline with the switch unset. The `device.sh env` helper
replaces the game's full environment file, so preserve any other active
settings when enabling or clearing this switch. The startup log should include
`bottom GLES readback deferred for a current surface` when the switch is active.
The first successful direct transfer logs
`bottom GLES transfer used cached surface`; if the path declines, the first
fallback logs `bottom GLES transfer could not use cached surface`.

Next, build and test the minimal fix on device with diagnostics disabled,
confirm the secondary screen remains correct and upscaling still works, then
compare frame-time metrics with and without source synchronization if possible.

## Branch handoff

`feature/opengl-fix` was rebuilt on `origin/master` as a single-fix branch. The
previous branch tip is preserved locally as
`backup/feature-opengl-fix-before-cleanup`. The source change, GPU documentation,
README entry, and this findings note are the intended scope. Do not add the
local release signing keystore to the commit.
