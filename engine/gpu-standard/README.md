# zakuro-gpu-standard

Pristine [fearkov/zakuro](https://github.com/fearkov/zakuro) GPU crate (**v0.2.33**, see `UPSTREAM.toml`), vendored so Apricot keeps upstream **Vulkan**, **OpenGL** presentation, and **JIT** shader features that the Android/Pocket `zakuro-gpu` crate replaced with OpenGL ES.

| Crate | Role |
| --- | --- |
| `zakuro-gpu` (`engine/gpu`) | Apricot/Pocket Android & handheld path: OpenGL ES 3.1 (`gles`) |
| `zakuro-gpu-standard` (this crate) | Upstream desktop configurations: `vulkan`, `opengl`, `jit` |

`zakuro-common::hash` (`IntMap`) is restored in `engine/common` so this crate builds against the shared workspace types.

Build checks:

```bash
cargo check -p zakuro-gpu-standard --features "vulkan,opengl,jit"
cargo check -p zakuro-core   # still uses zakuro-gpu + gles
```

Refresh from upstream:

```bash
scripts/sync_zakuro_gpu_standard.sh v0.2.33
```

Do not enable this crate from `zakuro-core` on Android until the frontend speaks upstream `Presenter` instead of `present_panel` / `set_window`.

Settings › Performance already exposes **GPU backend** (Auto / OpenGL ES / Vulkan) and **GPU driver** (System + installed Turnip/Mesa zips). See [docs/gpu-backends.md](../../docs/gpu-backends.md) for how those prefs map to `ZAKURO_GPU_BACKEND` / `ZAKURO_VK_DRIVER` and the plan to load custom Vulkan ICDs.
