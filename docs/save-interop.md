# Save interop (Apricot Native ↔ other 3DS emulators)

Zakuro (Apricot Native’s runtime) stores **SaveData as an expanded host
folder**, not as a Nintendo DISA/DIFF `.sav` blob. Citra-family emulators
(Azahar, Lime3DS, older Citra) do the same conceptually. This document is the
compatibility plan for import/export across those layouts.

## Zakuro on-disk layout

```
<data>/user/savedata/<16-hex Title ID>/     # archive filesystem (files the game creates)
<data>/user/savedata/<16-hex Title ID>.format   # 16-byte FormatInfo sidecar
```

`<data>` is normally `<pack>/data`. A per-game folder override or
`ZAKURO_SAVEDATA` can replace the title folder path. The archive is considered
formatted only when the `.format` sidecar exists; importing foreign saves must
create that sidecar or the next launch can call `FormatThisUserSaveData` and
wipe the folder.

## Foreign layouts the layer understands

| Kind | Typical source | Wire form | Title ID |
|---|---|---|---|
| `APRICOT_NATIVE` | Apricot / Pocket Native export | ZIP + `__pocket_native_save__/manifest.txt` | Manifest |
| `CITRA_AZAHAR` | Azahar / Citra / Lime3DS user tree | ZIP (or folder) containing `…/title/<high8>/<low8>/data/00000001/` | Path |
| `CHECKPOINT` | Checkpoint / JKSM expanded backup | ZIP of flat save files (no Nintendo 3DS tree) | Assumed = selected game |
| `DISA_RAW` | GodMode9 cart `*.sav`, raw SD image | Single file, `DISA` magic at `0x100` | Not parsed yet |

Encrypted SD `00000001.sav` files from a console without decryption are
**not** supported (no usable plaintext filesystem).

## Compatibility layer (`SaveInterop`)

Parsing is isolated from UI and from Zakuro host install/backup:

1. **Identify** — sniff ZIP central names or the first `0x104` bytes of a
   non-ZIP file (`DISA` at `0x100`).
2. **Parse** — map the wire form onto a **normalized host tree**: relative
   paths inside the SaveData archive only (no `Nintendo 3DS/…` prefix, no
   Apricot manifest).
3. **Validate** — Title ID must match the selected pack (`CITRA_AZAHAR` /
   `APRICOT_NATIVE`). `CHECKPOINT` trusts the user’s game selection.
4. **Install** — `SaveArchive` swaps the staged tree into
   `savedata/<Title ID>/`, keeps an in-app ZIP safety backup, and ensures the
   `.format` sidecar exists.
5. **Export** — pack the host tree as Apricot Native ZIP or as a
   Citra/Azahar-shaped ZIP under the all-zero ID0/ID1 path Citra uses.

### Parser responsibilities

- **Apricot ZIP** — require Format 1 manifest for this Title ID; unpack entry
  paths as-is (existing behavior).
- **Citra-family ZIP** — locate
  `title/<TID-high>/<TID-low>/data/00000001/` (any `Nintendo 3DS/<ID0>/<ID1>/`
  prefix). Strip that prefix so `main` stays `main`. Reject archives whose
  only title folders are for another game.
- **Checkpoint ZIP** — treat as already-expanded SaveData files. Strip a
  single shared top-level folder if every entry shares one. Refuse paths that
  look like an unparsed `Nintendo 3DS` tree without a matching title.
- **DISA raw** — detect only. Full DISA/DIFF partition and SAVE IVFC parsing
  is a later step; the identifier returns a clear error directing users to
  Checkpoint or an Azahar folder export.

### Export shapes

- **Apricot Native** — portable round-trip for this app (manifest + files).
- **Citra / Azahar** —

  ```
  Nintendo 3DS/000…0/000…0/title/<high>/<low>/data/00000001/<files>
  ```

  Drop the unzipped tree into another emulator’s `sdmc` (or merge the `title`
  folder). ExtSaveData is out of scope for this layer’s first cut.

## What is not in scope yet

- DISA/DIFF extraction and re-packing (cart `.sav` ↔ host tree)
- ExtSaveData / system save / NAND interop
- Save states (Azahar `.cst` and similar)
- Encrypted console SD saves without keys

## UI

**Saves** on a title offers export format choice (Apricot Native ZIP or
Citra/Azahar ZIP) and import of ZIP/`.sav` with automatic detection. Raw DISA
imports show the unsupported-format message instead of corrupting Zakuro’s
folder.
