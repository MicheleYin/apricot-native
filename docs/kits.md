# Game kits

A game kit is one signed `.ank` file for one 3DS title. It carries the same
files `titles/<title id>/` already uses: `profile.toml`, `patches.txt`,
`shaders.txt`, and `overrides/*.c`. It never contains the game, a title
update, or console keys.

After an app release that can read kits, a later fix can ship as a kit. The
app version stays the same. An app release is still required when the kit
reader, a profile key, the patch format, or the override interface changes.
A kit names the features it needs. This app lists `profile`, `patch.found`,
`shader.list`, and `override.c`.

## What a kit changes

| Kit file | When it applies | Build the game again |
|---|---|---|
| `profile.toml` | Next start | No |
| `patches.txt` | Next start, when the pack lists its code ranges | Yes, on an older pack with no code ranges |
| `shaders.txt` | Next build | Yes |
| `overrides/*.c` | Next build | Yes |

The shared `titles/patches.txt` stays in the app. A kit covers one title.

## On the phone

Settings › App has the kit controls. **Download game kits** stays off until
you turn it on. **Check for game kits** reads
`https://raw.githubusercontent.com/MicheleYin/apricot-native/kits/feed.json`.
**Import a game kit** installs a file. A signed kit is checked against the
public key in the app. An unsigned kit installs only after you trust that
file, and it cannot change patches or overrides.

The kit a game had before stays available under **Manage game kits**.
Removing a kit returns that game to the files bundled with the app.

Bundled titles refresh when the app version changes. Installed kits stay.
Play and Build read the bundled titles with each installed kit laid over
its game.

## Publishing a kit

The private signing key stays off this repository. The public key is
`kits/src/trust.rs`.

```bash
cargo build -p apricot-kits-cli -p apricot-kits-work
./target/debug/apricot-kits pack titles/000400000011C400 omega-ruby.ank 2 "What changed."
./target/debug/apricot-kits sign omega-ruby.ank /path/to/apricot-kit-signing.key
./target/debug/apricot-kits check omega-ruby.ank
```

`apricot-kits` reads the command line and passes it to `apricot-kits-do`,
which must sit in the same directory. The worker signs and checks the kit.

Put the `.ank` and a `feed.json` on the `kits` branch of this repository.
Each feed row names the title, kit version, `https` URL, SHA-256 of the
file, and the features the kit needs. See `kits-feed/feed.json`.

A kit newer than the one installed is offered. A kit that needs a feature
this app does not list waits for an app update.

## Linux handhelds

Installed kits live in `Apricot Native/apricot-native/config/kits/`. The
next start lays them over `titles/`. A shader or override change still
needs the game built again, with those kit files in the title folder the
build reads.
