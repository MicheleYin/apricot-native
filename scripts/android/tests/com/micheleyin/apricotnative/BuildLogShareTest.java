package com.micheleyin.apricotnative;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipFile;

public final class BuildLogShareTest {
    public static void main(String[] args) throws Exception {
        check(BuildLogShare.safeId("dump:/sd/Game 1.3ds").equals("dump__sd_Game_1.3ds"),
                "log names keep a dump id on one path segment");

        File dir = Files.createTempDirectory("apricot-build-log").toFile();
        File older = new File(dir, "00040000-1.log");
        File newer = new File(dir, "00040000-2.log");
        Files.write(older.toPath(), "old".getBytes(StandardCharsets.UTF_8));
        Files.write(newer.toPath(), "new log".getBytes(StandardCharsets.UTF_8));
        older.setLastModified(1_000L);
        newer.setLastModified(2_000L);
        File found = BuildLogShare.newestLog(dir, "00040000");
        check(found != null && found.getName().equals("00040000-2.log"),
                "newest log for that game is chosen");
        check(BuildLogShare.newestLog(dir, "missing") == null,
                "another game does not pick up this log");

        String summary = BuildLogShare.summary("0.9.5", "AYN Thor", "Sample", "00040000",
                false, "Build stopped");
        check(summary.contains("Sample") && summary.contains("Stopped")
                        && summary.contains("does not include keys"),
                "summary names the build and excludes private files");
        check("Failed".equals(BuildLogShare.outcome(false, "compiler failed")),
                "a failed build is not labeled stopped");
        check(BuildLogShare.keptName("00040000-2.log")
                        && !BuildLogShare.keptName("../build.log")
                        && !BuildLogShare.keptName("notes.txt"),
                "only a kept log file name is opened");

        File zip = new File(dir, "build.zip");
        BuildLogShare.writeZip(zip, summary, newer);
        try (ZipFile opened = new ZipFile(zip)) {
            check(opened.getEntry("summary.txt") != null && opened.getEntry("build.log") != null,
                    "zip holds the summary and the build log");
        }
        System.out.println("BuildLogShareTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
