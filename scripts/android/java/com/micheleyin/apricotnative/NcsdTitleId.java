package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * Title ID from a decrypted NCSD {@code .3ds}/{@code .cci} (and settled
 * {@code game.3ds}). Encrypted or {@code .cia} dumps are not readable here.
 */
final class NcsdTitleId {
    private NcsdTitleId() {}

    /** 16 uppercase hex digits, or throws when the file is not a decrypted NCSD. */
    static String read(File rom) throws IOException {
        if (rom == null || !rom.isFile()) {
            throw new IOException("rom is missing");
        }
        try (RandomAccessFile in = new RandomAccessFile(rom, "r")) {
            byte[] header = new byte[0x110];
            in.readFully(header);
            if (header[0x100] != 'N' || header[0x101] != 'C'
                    || header[0x102] != 'S' || header[0x103] != 'D') {
                throw new IOException("not a decrypted .3ds");
            }
            long id = 0;
            for (int i = 7; i >= 0; i--) {
                id = (id << 8) | (header[0x108 + i] & 0xFF);
            }
            return String.format("%016X", id);
        }
    }

    /** Same as {@link #read} or null when the file cannot yield a title ID. */
    static String tryRead(File rom) {
        try {
            return read(rom);
        } catch (IOException ignored) {
            return null;
        }
    }
}
