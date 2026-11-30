package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** Resolves Android's external-storage document IDs to paths the native host can open. */
final class StoragePath {
    private StoragePath() {}

    static File fromDocumentId(String documentId, File primary, List<File> mountedRoots) throws IOException {
        int separator = documentId == null ? -1 : documentId.indexOf(':');
        if (separator <= 0) {
            throw new IOException("the selected folder is not on shared storage");
        }
        String volumeId = documentId.substring(0, separator);
        File root = null;
        if ("primary".equalsIgnoreCase(volumeId)) {
            root = primary;
        } else {
            for (File candidate : mountedRoots) {
                if (candidate != null && volumeId.equalsIgnoreCase(candidate.getName())) {
                    root = candidate;
                    break;
                }
            }
        }
        if (root == null || !root.isDirectory()) {
            throw new IOException("the selected storage volume is not mounted");
        }
        File canonicalRoot = root.getCanonicalFile();
        File target = new File(canonicalRoot, documentId.substring(separator + 1)).getCanonicalFile();
        if (!target.equals(canonicalRoot) && !target.getPath().startsWith(canonicalRoot.getPath() + File.separator)) {
            throw new IOException("the selected folder path is not safe");
        }
        return target;
    }
}
