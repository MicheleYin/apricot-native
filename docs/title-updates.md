# Title updates (bake at build)

Apricot Native applies Nintendo 3DS **title updates** (`0004000E…` CIAs)
by **baking them into the pack at build time**, not by installing them
while you play.

## Why bake

The pack’s native library is AOT-recompiled. If an update replaces
`.code`, that code must be recompiled into `title.so` when the pack is
built. Dropping an update CIA next to a finished pack at play time is not
enough.

RomFS-only updates are still sealed into the pack at build so the
handheld always has a self-contained title folder.

## Pack layout

```text
packs/<baseTitleId>/
  game.3ds       # base dump (unchanged)
  update.cia     # decrypted update content, when one was baked
  update.txt     # optional: update title id + version stamp
  dlc/
    0004008Cxxxxxxxx.cia  # one decrypted CIA per matching DLC title
  title.so       # recompiled from update .code when present, else base
  …
```

Base title id stays `00040000xxxxxxxx`. The update’s id is the same low
word with high word `0004000E`.

## Build inputs

Put the update beside the base dump before Build, for example:

- `Something.3ds` + `Something.update.cia`
- or `update.cia` in the same folder as the dump
- or any `.cia` whose TMD title id is `0004000E` + this game’s low word
  (odd dump names work; the library already hides those)
- or `update.cia` already inside a settled pack folder (rebuild keeps it)

Build logs (`BuildTrace` / build log via Copy game logs) record what was
searched and what matched. Manage’s **Game update** row shows the same
detail when nothing is found.

Encrypted update CIAs need the same `aes_keys.txt` as eShop game CIAs
(including `slot0x3DKeyX` and the matching `commonN` line). If the update
cannot be decrypted, Build continues with the **base game only**, logs
`skipping title update`, and the launcher shows a **warning** toast.

Put DLC CIAs (`0004008C…`) beside the base dump before Build. They are
decrypted and baked into
`dlc/` when their title-id low word matches the base game. Multiple DLC
titles are supported; if duplicate CIAs for one title are found, the
highest TMD version is kept. Encrypted DLC requires the same keys as other
eShop CIAs. When required keys are missing, that DLC is skipped with a
build-log warning while the base game still builds.

For Android builds, matching updates and DLC are staged from the configured
originals (ROMs) folder during both first builds and pack rebuilds. A rebuild
matches the pack's base title ID to its original ROM when present; add-ons
directly under the originals root are also checked. Matching files are staged
temporarily and are not copied into the pack as source CIAs. Existing baked
add-ons in the pack remain available when no matching original input is found.
Manage reports the baked DLC count, and Free up space removes matching
original DLC only after the pack has a baked copy.

Update and DLC CIAs are **not** listed as their own library covers (by
sibling name or by TMD title-id high word `0004000E` / `0004008C`). Only
the base dump / pack cover appears; the update is attached at Build.

**Free up space** (and Manage › Delete original dump) deletes baked
sibling updates and matching DLC dumps with the base dump. Unbaked
add-ons are kept so you can rebuild once keys are complete.

Manage and the game page **Build settings** show **Base**, **Game update**,
and **DLC** status for what this pack baked or found. **App version** is
separate: rebuild when the pack was stamped with an older Apricot Native.

## Runtime

- `game.3ds` remains the base title (saves, program id, base RomFS).
- When `update.cia` is present, Zakuro loads it as the update overlay:
  - SelfNCCH **update RomFS** comes from the update when it has one
    (missing update RomFS returns not found — not the base RomFS)
  - if the update has `.code`, that code is what was recompiled and what
    the loader maps; a broken update RomFS is skipped with a warning so
    the code overlay still loads
  - a present but unreadable `update.cia` fails load (avoids running an
    update-built `title.so` against base `.code`)
- `am:app` reports the baked update and DLC title/content metadata.
- DLC content is opened through the NCCH SD-title archive using its title
  id and TMD content index; each present content must contain a decrypted
  NCCH RomFS.
- `am:app` reports installed DLC title and content metadata. DLC ticket
  storage and ticket/license-count queries are not emulated, so titles
  that require those queries may need additional compatibility work.

## Out of scope (for now)

- Applying an update without rebuilding the pack
- Peanuts-style Manage rows for picking updates in the UI (attach by file
  layout first)
