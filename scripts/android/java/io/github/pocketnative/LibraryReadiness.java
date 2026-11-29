package io.github.pocketnative;

import java.io.File;

final class LibraryReadiness {
    private LibraryReadiness() {
    }

    static boolean ready(File gameFolder, File codeFile) {
        return gameFolder != null
                && codeFile != null
                && new File(gameFolder, "game.3ds").isFile()
                && codeFile.isFile();
    }

    static boolean matches(int filter, boolean ready) {
        return filter == 0 || (filter == 1 && ready) || (filter == 2 && !ready);
    }
}
