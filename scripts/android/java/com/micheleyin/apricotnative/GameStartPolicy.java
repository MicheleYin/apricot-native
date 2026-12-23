package com.micheleyin.apricotnative;

import java.io.File;

final class GameStartPolicy {
    private GameStartPolicy() {}

    static boolean requiresSaveDirectory(File folder) {
        return folder != null && !"download-play".equals(folder.getName());
    }
}
