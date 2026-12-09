package com.micheleyin.apricotnative;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Builds the public identity buffer used by the keyless virtual Amiibo reader. */
final class AmiiboVirtualTag {
    private AmiiboVirtualTag() {}

    static byte[] forCatalogEntry(Amiibo3dsDb.Amiibo amiibo) {
        if (amiibo == null || amiibo.id == null || amiibo.id.length() != 16) {
            throw new IllegalArgumentException("Amiibo catalog entry has an invalid ID.");
        }

        byte[] id = new byte[8];
        for (int i = 0; i < id.length; i++) {
            int high = Character.digit(amiibo.id.charAt(i * 2), 16);
            int low = Character.digit(amiibo.id.charAt(i * 2 + 1), 16);
            if (high < 0 || low < 0) {
                throw new IllegalArgumentException("Amiibo catalog entry has an invalid ID.");
            }
            id[i] = (byte) ((high << 4) | low);
        }
        if (id[7] != 0x02 && id[7] != 0x03) {
            throw new IllegalArgumentException("Amiibo catalog entry has an unsupported tag type.");
        }

        byte[] bytes = new byte[540];
        byte[] uidHash = digest(id);
        bytes[0] = 0x04;
        bytes[1] = uidHash[0];
        bytes[2] = uidHash[1];
        bytes[3] = (byte) (0x88 ^ bytes[0] ^ bytes[1] ^ bytes[2]);
        bytes[4] = uidHash[2];
        bytes[5] = uidHash[3];
        bytes[6] = uidHash[4];
        bytes[7] = uidHash[5];
        bytes[8] = (byte) (bytes[4] ^ bytes[5] ^ bytes[6] ^ bytes[7]);
        System.arraycopy(id, 0, bytes, 0x54, id.length);
        return bytes;
    }

    private static byte[] digest(byte[] id) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(id);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is required for virtual Amiibo IDs.", error);
        }
    }
}
