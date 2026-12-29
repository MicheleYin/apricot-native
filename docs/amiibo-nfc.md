# NFC and Amiibo

Enable **Amiibo support** in global Settings, or set a per-game override from
the in-game pause menu's **Amiibo → Per-game support** setting. It is off by
default. Per-game changes take effect when the game next starts. The pause
menu's **Amiibo** entry also provides tag-source actions.

The **Amiibo** submenu contains:

- **Used in this game** lists Amiibo with saved application-area data in this
  game pack. Open one to use it again. To reset an Amiibo's data, close the
  game and reset its saved entry from the game's Amiibo page. Reset removes
  only that Amiibo's data from this game pack; it does not change the Amiibo
  or its source dump.
- **Choose from Amiibo library** selects an entry from the bundled 3DS catalog
  and presents its public identity as a virtual tag. No `.bin` dump or keys
  are needed. Game-written application-area data is stored locally for that
  Amiibo identity and title.
- **Load Amiibo dump (.bin)** opens Android's document picker. The common
  532-, 540-, and 572-byte Amiibo dump sizes are accepted.
- **Use physical NFC** appears only when Android reports an NFC adapter. Turn
  NFC on in Android settings, choose this source, then hold an Amiibo to the
  device's reader. The reader is active only while this source is selected and
  the game is in the foreground.
- **Remove Amiibo** clears the current tag source and stops physical NFC.

This is the keyless path: Apricot reads the Amiibo's public UID and ID, without
requesting or bundling keys. Physical tags and imported `.bin` files are not
written. For a physical tag, Android reads only the UID and ID pages; it does
not copy the encrypted region. Game application areas are kept separately per
game, Amiibo, and application access ID under that game's `data/amiibo/`
directory. Consequently, games that need encrypted register information or
encrypted data already stored on a physical tag may not work correctly. A
catalog-created virtual tag has only the identity metadata, so compatibility
depends on which NFC data the game uses.

The emulated reader implements the 3DS `nfc:u` / `nfc:m` service path. This
does not add NFC hardware to devices without an Android NFC adapter; simulated
`.bin` tags remain available there.

## 3DS Amiibo catalog

The in-game **Amiibo → Choose from Amiibo library** action searches the
bundled list of Amiibo that AmiiboAPI associates with that title's `games3DS`
entries. The catalog works offline. It is a metadata reference, not a
guarantee that every listed Amiibo works in every game mode, and an unlisted
tag may still be accepted by a game.

The generated list contains 810 Amiibo across 105 3DS title IDs. It uses
AmiiboAPI's catalog and `games_info.json` from commit
[`855a0ff4308278de756bed01de1eca89936f456b`](https://github.com/8bitDream/AmiiboAPI/tree/855a0ff4308278de756bed01de1eca89936f456b),
filtered to 3DS compatibility only. Rebuild it with
[`scripts/amiibo-db-3ds.py`](../scripts/amiibo-db-3ds.py). AmiiboAPI is MIT
licensed; its notice is included in
[`licenses/AMIIBOAPI-MIT.txt`](../licenses/AMIIBOAPI-MIT.txt). The catalog
contains metadata only, not Amiibo tag dumps, keys, or images.
