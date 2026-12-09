# NFC and Amiibo

The in-game pause menu has an **NFC / Amiibo** section with two tag sources:

- **Load simulated Amiibo (.bin)** opens Android's document picker. The common
  532-, 540-, and 572-byte Amiibo dump sizes are accepted.
- **Use physical NFC** appears only when Android reports an NFC adapter. Turn
  NFC on in Android settings, choose this source, then hold an Amiibo to the
  device's reader. The reader is active only while this source is selected and
  the game is in the foreground.
- **Remove Amiibo / stop NFC** clears the current tag source.

This is the keyless path: Apricot reads the Amiibo's public UID and ID, without
requesting or bundling keys. Physical tags and imported `.bin` files are not
written. For a physical tag, Android reads only the UID and ID pages; it does
not copy the encrypted region. Game application areas are kept separately per
game, Amiibo, and application access ID under that game's `data/amiibo/`
directory. Consequently, games that need encrypted register information or
encrypted data already stored on a physical tag may not work correctly;
compatibility depends on which NFC data the game uses.

The emulated reader implements the 3DS `nfc:u` / `nfc:m` service path. This
does not add NFC hardware to devices without an Android NFC adapter; simulated
`.bin` tags remain available there.
