package com.micheleyin.apricotnative;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;

public final class StoragePathTest {
    public static void main(String[] args) throws Exception {
        File root = Files.createTempDirectory("pocket-native-storage-path").toFile();
        File primary = new File(root, "primary");
        File removable = new File(root, "ABCD-1234");
        check(primary.mkdir() && removable.mkdir(), "create volume roots");
        try {
            File gameFiles = new File(primary, "Games/Title");
            check(gameFiles.mkdirs(), "create primary folder");
            File removableFiles = new File(removable, "Saves/Title");
            check(removableFiles.mkdirs(), "create removable folder");

            check(StoragePath.fromDocumentId("primary:Games/Title", primary, Arrays.asList(removable))
                    .equals(gameFiles.getCanonicalFile()), "resolve primary storage");
            check(StoragePath.fromDocumentId("ABCD-1234:Saves/Title", primary, Arrays.asList(removable))
                    .equals(removableFiles.getCanonicalFile()), "resolve removable storage");
            expectFailure(() -> StoragePath.fromDocumentId("ABCD-1234:../../escape", primary,
                    Arrays.asList(removable)), "reject paths escaping a volume");
            expectFailure(() -> StoragePath.fromDocumentId("MISSING:Games", primary,
                    Collections.emptyList()), "reject unavailable volumes");
            expectFailure(() -> StoragePath.fromDocumentId("invalid", primary,
                    Collections.emptyList()), "reject non-volume document IDs");
        } finally {
            remove(root);
        }
        System.out.println("StoragePathTest passed");
    }

    private static void expectFailure(Throwing action, String message) throws Exception {
        try {
            action.run();
        } catch (IOException expected) {
            return;
        }
        throw new AssertionError(message);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void remove(File file) throws IOException {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) remove(child);
        }
        if (file.exists() && !file.delete()) throw new IOException("could not clean test data");
    }

    private interface Throwing {
        void run() throws Exception;
    }
}
