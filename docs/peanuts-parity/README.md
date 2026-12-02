# Peanuts → Apricot claimed parity plans

**Reference:** [igawa6/peanuts-native](https://github.com/igawa6/peanuts-native) **v0.1.10-1** (`ee7947e`).  
**Older gap list:** [`docs/peanuts-ui-parity.md`](../peanuts-ui-parity.md) (still useful; pin was 0.1.9 / `c10d5fea` — treat Builds “no Build page” as stale).

These plans are the workstreams Michele claimed after comparing Apricot to Peanuts 0.1.10. Each file is self-contained so a later agent can resume one stream without the chat history.

## Merge order (~12–14 PRs)

| Wave | Workstreams | PRs | Plan |
|------|-------------|-----|------|
| **1** Quick feel | Popups → Key bar → Screens Off | 2 + 1 + 1 | [07](07-popups.md) · [06](06-keybar.md) · [05](05-screens-off.md) |
| **2** Builds | BuildPill → Builds page (Building-tab-only card) | 1 + 1 | [04](04-buildpill.md) · [03](03-builds.md) |
| **3** Chrome | Themes (A→B→C) ∥ Home views/sort/dock | 3 + 1–2 | [01](01-themes.md) · [02](02-home.md) |
| **4** Behaviour | Game page → Second-screen explain | 1 + 1 | [08](08-game-page.md) · [09](09-second-screen.md) |

**Suggested sequence:** Popups infra → Key bar → Screens Off → BuildPill → Builds page → Themes A/B/C ∥ Home → Game page → Second-screen explain.

Prefer **BuildPill before Builds page** (smaller `LibraryPage` overlap). Themes can parallel Home once Wave 2 clears that file. Avoid overlapping `LibraryPage` / Launcher build-finish paths across Builds, BuildPill, and Screens Off without sequencing.

## Claimed (in these plans)

1. Themes (Classic = Orchard Mist)
2. Home library views + sort (+ dock / Continue / New / letter jump / FlipCovers / cover marks)
3. Builds page + detailed steps + queue
4. BuildPill + animated hammer
5. Build card only on Building tab
6. Screens Off during builds
7. A/B/X/Y key bar glyphs
8. Popups instead of Toasts
9. Game page behaviour (wide panel+pane, phone tiles nesting, L1/R1/Y/B)
10. Secondary-screen explain depth

## Still not claimed

Smooth Experience · BY_VALUE settings icons · Import pack · Manage-sheet capability warnings · Setup wizard · LaunchLift · About art / Help depth · Not Supported filter (optional inside Home) · Switch-only (Local, amiibo, CTGP, mods areas).

## Non-goals (all streams)

- Mods & Cheats / Companion / amiibo game-page tiles
- Replacing 3dsrecomp; Switch NSP/XCI / Local / CTGP
- Rewriting Zakuro into Peanuts’ Switch host

## How to resume a stream

1. Open the numbered plan file.
2. Create branch `cursor/<stream-slug>-c6b8` from current `master`.
3. Follow **Steps** / **PR shape**; keep English UI/log copy; no Nintendo keys/dumps in repo.
4. Update this README checkbox or the plan’s Status line when the PR merges.
