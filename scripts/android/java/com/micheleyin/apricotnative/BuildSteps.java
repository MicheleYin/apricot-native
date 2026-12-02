package com.micheleyin.apricotnative;

/**
 * 3DS build stages as the Builds page shows them (Peanuts {@code BuildSteps},
 * remapped: no NSP import / companion). Heuristic mapping from Builder notes.
 */
final class BuildSteps {
    static final int PREPARING = 0;
    static final int COMPILER = 1;
    static final int RECOMPILING = 2;
    static final int SHADERS = 3;
    static final int INSTALLING = 4;
    static final int COUNT = 5;

    static final String[] NAMES = {
            "Preparing the game",
            "Setting up the compiler",
            "Recompiling",
            "Shaders and data",
            "Installing the pack"
    };

    private BuildSteps() {}

    /** Snapshot of the build that is running now. */
    static final class Now {
        String id = "";
        String name = "";
        int percent = -1;
        int stage = -1;
        int stagePercent = -1;
        String detail = "";
        long leftMs = -1;
    }

    /** Queue row for Up next. */
    static final class Waiting {
        final String id;
        final String name;
        final int place;
        final int of;

        Waiting(String id, String name, int place, int of) {
            this.id = id == null ? "" : id;
            this.name = name == null || name.isEmpty() ? this.id : name;
            this.place = place;
            this.of = of;
        }
    }

    static String placeText(int place, int of) {
        if (place <= 0 || of <= 0) return "Queued";
        return place + " of " + of;
    }

    /**
     * Map a Builder progress note to a stage index. Unknown / empty →
     * {@link #RECOMPILING} when compiling-like, else {@link #PREPARING}.
     */
    static int stageFromNote(String note) {
        if (note == null || note.isEmpty()) return PREPARING;
        String n = note.toLowerCase(java.util.Locale.ROOT);
        if (n.contains("unpacking the c compiler") || n.contains("llvm")) return COMPILER;
        if (n.startsWith("compiling") || n.contains(" of ") && n.contains("file")) {
            return RECOMPILING;
        }
        if (n.contains("shader")) return SHADERS;
        if (n.contains("install") || n.contains("settling") || n.contains("copying into")
                || n.contains("writing pack") || n.contains("finishing")) {
            return INSTALLING;
        }
        if (n.contains("title update") || n.contains("baking") || n.contains("dlc")
                || n.contains("prepar") || n.contains("copy")) {
            return PREPARING;
        }
        if (n.contains("warning")) return PREPARING;
        return RECOMPILING;
    }

    static String name(int stage) {
        if (stage < 0 || stage >= NAMES.length) return "";
        return NAMES[stage];
    }
}
