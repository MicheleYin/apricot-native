package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * What a pack (or loose dump) has for base / title update / DLC content.
 * Used by Manage and the game page so players can see what was baked or found.
 */
final class PackContentStatus {
    static final class Summary {
        final String base;
        final String gameUpdate;
        final String dlc;

        Summary(String base, String gameUpdate, String dlc) {
            this.base = base;
            this.gameUpdate = gameUpdate;
            this.dlc = dlc;
        }
    }

    private PackContentStatus() {}

    /** Settled pack folder ({@code game.3ds}, optional {@code update.cia}). */
    static Summary forPack(File folder) {
        return forPack(folder, null);
    }

    /**
     * @param linkedDump optional loose original that produced this pack, used
     *                   to show a sibling update that is not baked yet.
     */
    static Summary forPack(File folder, File linkedDump) {
        if (folder == null || !folder.isDirectory()) {
            return new Summary("Missing", "None", "None · DLC is not applied yet");
        }
        File game = new File(folder, "game.3ds");
        String base = game.isFile()
                ? "Present · " + StorageUsage.format(game.length())
                : "Missing game.3ds";

        File baked = new File(folder, "update.cia");
        String gameUpdate;
        if (baked.isFile()) {
            gameUpdate = describeUpdateFile(baked, readUpdateStamp(folder), true);
        } else {
            File sibling = linkedDump == null
                    ? null
                    : TitleUpdateDump.findSibling(linkedDump, linkedDump.getName());
            if (sibling != null && sibling.isFile()) {
                gameUpdate = describeUpdateFile(sibling, null, false)
                        + " · rebuild to bake";
            } else {
                gameUpdate = "None";
            }
        }

        return new Summary(base, gameUpdate, describeDlc(folder, linkedDump));
    }

    /** Loose dump under originals — shows sibling update/DLC that Build will bake. */
    static Summary forDump(File rom) {
        if (rom == null || !rom.isFile()) {
            return new Summary("Missing", "None", "None · DLC is not applied yet");
        }
        String base = "Original dump · " + StorageUsage.format(rom.length());
        File sibling = TitleUpdateDump.findSibling(rom, rom.getName());
        String gameUpdate = sibling != null && sibling.isFile()
                ? "Will bake on Build · " + describeUpdateFile(sibling, null, false)
                : "None beside this dump";
        return new Summary(base, gameUpdate, describeDlc(rom.getParentFile(), rom));
    }

    private static String readUpdateStamp(File folder) {
        File stamp = new File(folder, "update.txt");
        if (!stamp.isFile()) {
            return null;
        }
        try {
            byte[] bytes = new byte[(int) Math.min(stamp.length(), 4096)];
            try (RandomAccessFile in = new RandomAccessFile(stamp, "r")) {
                in.readFully(bytes);
            }
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            return null;
        }
    }

    private static String describeUpdateFile(File update, String stamp, boolean baked) {
        String title = null;
        if (stamp != null) {
            for (String line : stamp.split("\n")) {
                if (line.startsWith("title=")) {
                    title = line.substring(6).trim();
                }
            }
        }
        if (title == null || title.isEmpty() || "unknown".equalsIgnoreCase(title)) {
            Long ciaId = TitleUpdateDump.tryReadCiaTitleId(update);
            if (ciaId != null) {
                title = String.format(Locale.ROOT, "%016X", ciaId);
            } else {
                title = tryReadNcchProgramId(update);
            }
        }
        String version = tryReadNcchVersion(update);
        StringBuilder text = new StringBuilder(baked ? "Baked" : "Found");
        if (version != null) {
            text.append(" · v").append(version);
        }
        if (title != null && !title.isEmpty()) {
            text.append(" · ").append(title);
        }
        text.append(" · ").append(StorageUsage.format(update.length()));
        return text.toString();
    }

    private static String describeDlc(File folder, File dumpHint) {
        File found = findDlcFile(folder);
        if (found == null && dumpHint != null) {
            found = findDlcFile(dumpHint.getParentFile());
        }
        if (found == null) {
            return "None · DLC is not applied yet";
        }
        Long id = TitleUpdateDump.tryReadCiaTitleId(found);
        String label = id != null
                ? String.format(Locale.ROOT, "%016X", id)
                : found.getName();
        return "Found · not applied yet · " + label
                + " · " + StorageUsage.format(found.length());
    }

    private static File findDlcFile(File directory) {
        if (directory == null || !directory.isDirectory()) {
            return null;
        }
        File[] children = directory.listFiles();
        if (children == null) {
            return null;
        }
        for (File child : children) {
            if (child == null || !child.isFile()) {
                continue;
            }
            String name = child.getName().toLowerCase(Locale.ROOT);
            if (name.equals("dlc.cia") || name.equals("dlc.zcia")
                    || name.endsWith(".dlc.cia") || name.endsWith(".dlc.zcia")) {
                return child;
            }
            if (name.endsWith(".cia")) {
                Integer high = TitleUpdateDump.tryReadCiaTitleHigh(child);
                if (high != null && high == TitleUpdateDump.TID_HIGH_DLC) {
                    return child;
                }
            }
        }
        return null;
    }

    /** Program id from NCCH / NCSD first partition (16 hex), or null. */
    static String tryReadNcchProgramId(File image) {
        long[] header = readNcchHeader(image);
        if (header == null) {
            return null;
        }
        return String.format(Locale.ROOT, "%016X", header[0]);
    }

    /** NCCH version field as decimal string, or null. */
    static String tryReadNcchVersion(File image) {
        long[] header = readNcchHeader(image);
        if (header == null) {
            return null;
        }
        return Long.toString(header[1]);
    }

    /** Returns {@code [programId, version]} or null. */
    private static long[] readNcchHeader(File image) {
        if (image == null || !image.isFile() || image.length() < 0x200) {
            return null;
        }
        try (RandomAccessFile in = new RandomAccessFile(image, "r")) {
            byte[] start = new byte[0x200];
            in.readFully(start);
            long ncchAt = 0;
            if (start[0x100] == 'N' && start[0x101] == 'C'
                    && start[0x102] == 'S' && start[0x103] == 'D') {
                long units = u32le(start, 0x120) & 0xFFFF_FFFFL;
                ncchAt = units * 0x200L;
                if (ncchAt + 0x200 > image.length()) {
                    return null;
                }
                in.seek(ncchAt);
                in.readFully(start);
            } else if (!(start[0x100] == 'N' && start[0x101] == 'C'
                    && start[0x102] == 'C' && start[0x103] == 'H')) {
                return null;
            }
            long programId = 0;
            for (int i = 7; i >= 0; i--) {
                programId = (programId << 8) | (start[0x118 + i] & 0xFF);
            }
            int version = (start[0x112] & 0xFF) | ((start[0x113] & 0xFF) << 8);
            return new long[] {programId, version};
        } catch (IOException ignored) {
            return null;
        }
    }

    private static int u32le(byte[] data, int at) {
        return (data[at] & 0xFF)
                | ((data[at + 1] & 0xFF) << 8)
                | ((data[at + 2] & 0xFF) << 16)
                | ((data[at + 3] & 0xFF) << 24);
    }
}
