package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Pack-local mods, cheats, and texture packs the 0.7.2 engine can load. */
final class ContentFiles {
    static final class Mod {
        final String name;
        final File folder;
        final boolean on;
        final boolean code;

        Mod(String name, File folder, boolean on, boolean code) {
            this.name = name;
            this.folder = folder;
            this.on = on;
            this.code = code;
        }
    }

    static final class Cheat {
        final String name;
        final boolean on;
        final List<String> notes;
        final List<String> codes;

        Cheat(String name, boolean on, List<String> notes, List<String> codes) {
            this.name = name;
            this.on = on;
            this.notes = notes;
            this.codes = codes;
        }
    }

    private ContentFiles() {}

    static File modsDir(File pack) {
        return new File(pack, "mods");
    }

    static File cheatsFile(File pack) {
        return new File(pack, "cheats.txt");
    }

    static File texturesDir(File pack) {
        File beside = new File(pack, "textures");
        if (hasEntries(beside)) return beside;
        return new File(new File(pack, "data"), "textures");
    }

    /**
     * True when the folder has at least one entry. Stops at the first name so a
     * texture pack with thousands of pictures is not listed just to see whether
     * a pack is installed. The pictures themselves are read only when a game starts.
     */
    static boolean hasEntries(File dir) {
        if (dir == null || !dir.isDirectory()) return false;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir.toPath())) {
            return entries.iterator().hasNext();
        } catch (IOException error) {
            return false;
        }
    }

    /** A mod with no title ID folder is matched by its folder name. */
    static boolean matchedByName(File mod, String titleId) {
        if (titleId == null || titleId.isEmpty()) return true;
        return !hasTitleFolder(mod, titleId.toUpperCase(Locale.ROOT), 0);
    }

    static boolean writesCode(Cheat cheat) {
        if (cheat == null) return false;
        for (String line : cheat.codes) {
            if (line.length() >= 3 && line.startsWith("001")) return true;
        }
        return false;
    }

    static boolean hasUnreadTextures(File dir) {
        return unreadTextures(dir, 0);
    }

    static List<Mod> mods(File pack) {
        List<Mod> list = new ArrayList<>();
        File[] folders = modsDir(pack).listFiles();
        if (folders == null) return list;
        Arrays.sort(folders, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File folder : folders) {
            if (!folder.isDirectory() || folder.getName().startsWith(".")) continue;
            if (!looksLikeMod(folder)) continue;
            list.add(new Mod(folder.getName(), folder, !new File(folder, "off").exists(), hasCode(folder)));
        }
        return list;
    }

    static boolean looksLikeMod(File folder) {
        return hasCode(folder) || romfs(folder) != null;
    }

    static boolean hasCode(File folder) {
        return named(folder, "code.bin") || named(folder, "code.ips") || named(folder, "code.bps")
                || named(new File(folder, "exefs"), "code.bin")
                || named(new File(folder, "exefs"), "code.ips")
                || named(new File(folder, "exefs"), "code.bps");
    }

    static File romfs(File folder) {
        File direct = childDir(folder, "romfs");
        if (direct != null) return direct;
        File luma = childDir(folder, "luma");
        if (luma == null) return null;
        File titles = childDir(luma, "titles");
        if (titles == null) return null;
        File[] ids = titles.listFiles(File::isDirectory);
        if (ids == null) return null;
        for (File id : ids) {
            File romfs = childDir(id, "romfs");
            if (romfs != null) return romfs;
        }
        return null;
    }

    static void setModOn(Mod mod, boolean on) throws IOException {
        File off = new File(mod.folder, "off");
        if (on) {
            if (off.exists() && !off.delete()) throw new IOException("could not turn " + mod.name + " on");
        } else if (!off.exists() && !off.createNewFile()) {
            throw new IOException("could not turn " + mod.name + " off");
        }
    }

    static List<Cheat> cheats(File pack) throws IOException {
        File file = cheatsFile(pack);
        if (!file.isFile()) return new ArrayList<>();
        return parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
    }

    static List<Cheat> parse(String text) {
        List<Cheat> cheats = new ArrayList<>();
        String name = null;
        boolean on = false;
        List<String> notes = new ArrayList<>();
        List<String> codes = new ArrayList<>();
        for (String raw : text.replace("\uFEFF", "").split("\n", -1)) {
            String line = raw.replace("\0", "").trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("[") && line.endsWith("]") && line.length() >= 2) {
                if (name != null && !codes.isEmpty()) {
                    cheats.add(new Cheat(name, on, notes, codes));
                }
                name = line.substring(1, line.length() - 1);
                on = false;
                notes = new ArrayList<>();
                codes = new ArrayList<>();
            } else if (name == null) {
                continue;
            } else if ("*citra_enabled".equals(line)) {
                on = true;
            } else if (line.startsWith("*")) {
                notes.add(line.substring(1));
            } else if (code(line) != null) {
                codes.add(code(line));
            }
        }
        if (name != null && !codes.isEmpty()) cheats.add(new Cheat(name, on, notes, codes));
        return cheats;
    }

    static String write(List<Cheat> cheats) {
        StringBuilder text = new StringBuilder();
        for (Cheat cheat : cheats) {
            text.append('[').append(cheat.name).append("]\n");
            if (cheat.on) text.append("*citra_enabled\n");
            for (String note : cheat.notes) text.append('*').append(note).append('\n');
            for (String code : cheat.codes) text.append(code).append('\n');
            text.append('\n');
        }
        return text.toString();
    }

    static void save(File pack, List<Cheat> cheats) throws IOException {
        File file = cheatsFile(pack);
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("could not write cheats");
        }
        Files.write(file.toPath(), write(cheats).getBytes(StandardCharsets.UTF_8));
    }

    static int merge(List<Cheat> into, List<Cheat> from) {
        int added = 0;
        for (Cheat cheat : from) {
            boolean have = false;
            for (Cheat existing : into) {
                if (existing.name.equals(cheat.name)) {
                    have = true;
                    break;
                }
            }
            if (!have) {
                into.add(cheat);
                added++;
            }
        }
        return added;
    }

    static void setCheatOn(File pack, int index, boolean on) throws IOException {
        List<Cheat> list = cheats(pack);
        if (index < 0 || index >= list.size()) throw new IOException("that cheat is gone");
        Cheat cheat = list.get(index);
        list.set(index, new Cheat(cheat.name, on, cheat.notes, cheat.codes));
        save(pack, list);
    }

    static boolean texturePackPresent(File pack) {
        return hasEntries(texturesDir(pack));
    }

    static String modsSummary(File pack) {
        List<Mod> list = mods(pack);
        if (list.isEmpty()) return "No mods yet";
        int on = 0;
        for (Mod mod : list) if (mod.on) on++;
        return on + " of " + list.size() + " on";
    }

    static String cheatsSummary(File pack) {
        try {
            List<Cheat> list = cheats(pack);
            if (list.isEmpty()) return "No cheats yet";
            int on = 0;
            for (Cheat cheat : list) if (cheat.on) on++;
            return on + " of " + list.size() + " on";
        } catch (IOException error) {
            return "Could not read cheats";
        }
    }

    static String texturesSummary(File pack) {
        return texturePackPresent(pack) ? "Texture pack installed" : "No texture pack";
    }

    private static boolean named(File folder, String name) {
        File[] files = folder.listFiles();
        if (files == null) return false;
        for (File file : files) {
            if (file.isFile() && file.getName().equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private static File childDir(File folder, String name) {
        File[] files = folder.listFiles();
        if (files == null) return null;
        for (File file : files) {
            if (file.isDirectory() && file.getName().equalsIgnoreCase(name)) return file;
        }
        return null;
    }

    private static boolean hasTitleFolder(File dir, String titleId, int depth) {
        if (dir == null || depth > 5) return false;
        File[] files = dir.listFiles();
        if (files == null) return false;
        for (File file : files) {
            if (!file.isDirectory()) continue;
            if (file.getName().equalsIgnoreCase(titleId)) return true;
            if (hasTitleFolder(file, titleId, depth + 1)) return true;
        }
        return false;
    }

    private static boolean unreadTextures(File dir, int depth) {
        return unreadTextures(dir == null ? null : dir.toPath(), depth);
    }

    private static boolean unreadTextures(Path dir, int depth) {
        if (dir == null || depth > 8 || !Files.isDirectory(dir)) return false;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir)) {
            for (Path entry : entries) {
                String name = entry.getFileName().toString().toLowerCase(Locale.ROOT);
                if (name.endsWith(".dds") || name.endsWith(".ktx")) return true;
                if (name.endsWith(".png")) continue;
                if (Files.isDirectory(entry) && unreadTextures(entry, depth + 1)) return true;
            }
        } catch (IOException error) {
            return false;
        }
        return false;
    }

    private static String code(String line) {
        String[] words = line.split("\\s+");
        if (words.length != 2 || words[0].length() != 8 || words[1].length() != 8) return null;
        for (String word : words) {
            for (int i = 0; i < word.length(); i++) {
                if (Character.digit(word.charAt(i), 16) < 0) return null;
            }
        }
        return words[0].toUpperCase(Locale.ROOT) + " " + words[1].toUpperCase(Locale.ROOT);
    }
}
