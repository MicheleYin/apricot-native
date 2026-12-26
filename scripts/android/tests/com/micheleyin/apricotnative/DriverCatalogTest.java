package com.micheleyin.apricotnative;

import java.util.List;
import java.util.Set;

public final class DriverCatalogTest {
    public static void main(String[] args) {
        String json = "["
                + "{\"tag_name\":\"v1\",\"name\":\"Turnip A7xx\",\"body\":\"For Adreno 7xx\","
                + "\"published_at\":\"2026-01-14T13:54:43Z\",\"draft\":false,\"prerelease\":true,"
                + "\"assets\":["
                + "{\"name\":\"Turnip_A7xx.zip\",\"browser_download_url\":"
                + "\"https://github.com/o/r/releases/download/v1/Turnip_A7xx.zip\",\"size\":2048},"
                + "{\"name\":\"notes.txt\",\"browser_download_url\":"
                + "\"https://github.com/o/r/releases/download/v1/notes.txt\",\"size\":10},"
                + "{\"name\":\"bad.zip\",\"browser_download_url\":\"http://example.com/bad.zip\",\"size\":9}"
                + "]},"
                + "{\"tag_name\":\"draft\",\"name\":\"Hidden\",\"draft\":true,\"assets\":["
                + "{\"name\":\"hidden.zip\",\"browser_download_url\":"
                + "\"https://github.com/o/r/releases/download/draft/hidden.zip\",\"size\":1}]}"
                + "]";
        List<DriverCatalog.Release> releases = DriverCatalog.releases(json);
        check(releases.size() == 1, "a draft and a non-zip stay out of the list");
        DriverCatalog.Release release = releases.get(0);
        check(release.assets.size() == 1 && "Turnip_A7xx.zip".equals(release.assets.get(0).name),
                "only the https GitHub zip is kept");
        check(release.assets.get(0).gpus.contains("7xx"), "the file name names Adreno 7xx");
        check("7xx".equals(DriverCatalog.family("Adreno (TM) 740")),
                "an Adreno 740 is the 7xx family");
        check("mali".equals(DriverCatalog.family("Mali-G57")), "a Mali name is the Mali family");
        check(DriverCatalog.otherGpu(release.assets.get(0).gpus, "8xx"),
                "a 7xx file is marked for another GPU on an 8xx phone");
        check(!DriverCatalog.otherGpu(release.assets.get(0).gpus, "7xx"),
                "a 7xx file matches a 7xx phone");
        check(!DriverCatalog.allowedUrl("https://example.com/driver.zip"),
                "a download outside GitHub is refused");
        check(!DriverCatalog.allowedUrl("https://api.github.com/repos/o/r/releases"),
                "the releases API is not a driver download");
        check(DriverCatalog.allowedApiUrl("https://api.github.com/repos/o/r/releases?per_page=30"),
                "the releases list is read from the GitHub API");
        check(!DriverCatalog.allowedApiUrl("https://github.com/o/r/releases"),
                "a release page is not the releases API");
        List<String[]> maliFirst = DriverCatalog.sourcesFor("mali");
        check("mali".equals(maliFirst.get(0)[2]), "Mali sources come first on a Mali GPU");
        Set<String> both = DriverCatalog.gpusIn("Turnip_A6xx_A7xx.zip");
        check(both.contains("6xx") && both.contains("7xx"), "one file can name two Adreno families");
        System.out.println("DriverCatalogTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
