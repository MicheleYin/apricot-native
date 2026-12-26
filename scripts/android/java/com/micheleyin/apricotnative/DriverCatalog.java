package com.micheleyin.apricotnative;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Public GitHub releases that publish Vulkan driver zips Apricot can install.
 * Parsing stays off Android so a plain JVM test can read a releases document.
 */
final class DriverCatalog {
    /** { owner/name, label, family: adreno, mali, or both } */
    static final String[][] SOURCES = {
            {"MrPurple666/purple-turnip", "Mr. Purple Turnip", "adreno"},
            {"K11MCH1/AdrenoToolsDrivers", "KIMCHI Turnip", "adreno"},
            {"Weab-chan/freedreno_turnip-CI", "Freedreno Turnip CI", "adreno"},
            {"JimVulkan/mali-panvk", "PanVK for Mali", "mali"},
            {"faux123/panvk-faux123-driver-rp4pro", "PanVK faux123", "mali"},
    };

    private DriverCatalog() {}

    static final class Asset {
        final String name;
        final String url;
        final long size;
        final Set<String> gpus;

        Asset(String name, String url, long size, Set<String> gpus) {
            this.name = name;
            this.url = url;
            this.size = size;
            this.gpus = gpus;
        }
    }

    static final class Release {
        final String title;
        final String date;
        final String notes;
        final boolean prerelease;
        final List<Asset> assets;

        Release(String title, String date, String notes, boolean prerelease, List<Asset> assets) {
            this.title = title;
            this.date = date;
            this.notes = notes;
            this.prerelease = prerelease;
            this.assets = assets;
        }
    }

    static List<String[]> sourcesFor(String family) {
        List<String[]> first = new ArrayList<>();
        List<String[]> rest = new ArrayList<>();
        for (String[] source : SOURCES) {
            if (family != null && family.equals(source[2])) first.add(source);
            else rest.add(source);
        }
        first.addAll(rest);
        return first;
    }

    static String about(String repo) {
        if ("MrPurple666/purple-turnip".equals(repo)) {
            return "Turnip builds for Adreno 6xx, 7xx, and 8xx.";
        }
        if ("K11MCH1/AdrenoToolsDrivers".equals(repo)) {
            return "Turnip builds, and Qualcomm drivers taken from other devices.";
        }
        if ("Weab-chan/freedreno_turnip-CI".equals(repo)) {
            return "Turnip built from Mesa about every two weeks.";
        }
        if ("JimVulkan/mali-panvk".equals(repo)) {
            return "Mesa PanVK for Mali GPUs that use Arm's kernel driver.";
        }
        if ("faux123/panvk-faux123-driver-rp4pro".equals(repo)) {
            return "PanVK builds for several Mali GPUs. Experimental.";
        }
        return "";
    }

    /** Adreno family (6xx, 7xx, 8xx) or mali. Null when the GPU text is missing. */
    static String family(String gpu) {
        if (gpu == null) return null;
        String text = gpu.trim();
        if (text.isEmpty()) return null;
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("mali") || lower.contains("immortalis")) return "mali";
        int at = indexOfAdreno(text);
        if (at < 0) return null;
        String rest = text.substring(at + "Adreno".length()).trim();
        if (rest.regionMatches(true, 0, "(TM)", 0, 4)) rest = rest.substring(4).trim();
        int digits = 0;
        while (digits < rest.length() && Character.isDigit(rest.charAt(digits))) digits++;
        if (digits != 3) return null;
        char lead = rest.charAt(0);
        if (lead == '6') return "6xx";
        if (lead == '7') return "7xx";
        if (lead == '8') return "8xx";
        return null;
    }

    static Set<String> gpusIn(String text) {
        Set<String> found = new LinkedHashSet<>();
        if (text == null || text.isEmpty()) return found;
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("a6xx") || lower.contains("adreno 6") || lower.contains("6xx")) {
            found.add("6xx");
        }
        if (lower.contains("a7xx") || lower.contains("adreno 7") || lower.contains("7xx")) {
            found.add("7xx");
        }
        if (lower.contains("a8xx") || lower.contains("adreno 8") || lower.contains("8xx")
                || lower.contains("gen8") || lower.contains("8 elite")) {
            found.add("8xx");
        }
        if (lower.contains("mali") || lower.contains("panvk") || lower.contains("immortalis")) {
            found.add("mali");
        }
        return found;
    }

    static boolean otherGpu(Set<String> fileGpus, String phone) {
        if (phone == null || fileGpus == null || fileGpus.isEmpty()) return false;
        if ("mali".equals(phone)) return !fileGpus.contains("mali");
        if (fileGpus.contains("mali") && fileGpus.size() == 1) return true;
        return !fileGpus.contains(phone);
    }

    static String words(Set<String> gpus) {
        if (gpus == null || gpus.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        for (String gpu : gpus) {
            if (out.length() > 0) out.append(", ");
            if ("mali".equals(gpu)) out.append("Mali");
            else out.append("Adreno ").append(gpu);
        }
        return out.toString();
    }

    static boolean allowedUrl(String url) {
        if (url == null || !url.startsWith("https://")) return false;
        String host = hostOf(url);
        return "github.com".equals(host)
                || "objects.githubusercontent.com".equals(host)
                || "release-assets.githubusercontent.com".equals(host)
                || host.endsWith(".githubusercontent.com");
    }

    /** The releases document is read from GitHub's API, not from a download host. */
    static boolean allowedApiUrl(String url) {
        if (url == null || !url.startsWith("https://")) return false;
        return "api.github.com".equals(hostOf(url));
    }

    static String hostOf(String url) {
        int start = url.indexOf("://");
        if (start < 0) return "";
        start += 3;
        int end = url.length();
        for (int i = start; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                end = i;
                break;
            }
        }
        String host = url.substring(start, end);
        int colon = host.indexOf(':');
        if (colon >= 0) host = host.substring(0, colon);
        return host.toLowerCase(Locale.ROOT);
    }

    static List<Release> releases(String json) {
        Object parsed = new Json(json).value();
        if (!(parsed instanceof List)) return Collections.emptyList();
        List<Release> out = new ArrayList<>();
        for (Object item : (List<?>) parsed) {
            if (!(item instanceof java.util.Map)) continue;
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> release = (java.util.Map<String, Object>) item;
            if (Boolean.TRUE.equals(release.get("draft"))) continue;
            String tag = text(release.get("tag_name"));
            String name = text(release.get("name")).trim();
            String notes = release.get("body") == null ? "" : text(release.get("body"));
            String title = name.isEmpty() ? tag : name;
            List<Asset> assets = new ArrayList<>();
            Object rawAssets = release.get("assets");
            if (rawAssets instanceof List) {
                for (Object raw : (List<?>) rawAssets) {
                    if (!(raw instanceof java.util.Map)) continue;
                    @SuppressWarnings("unchecked")
                    java.util.Map<String, Object> asset = (java.util.Map<String, Object>) raw;
                    String file = text(asset.get("name"));
                    String url = text(asset.get("browser_download_url"));
                    if (!file.toLowerCase(Locale.ROOT).endsWith(".zip") || !allowedUrl(url)) {
                        continue;
                    }
                    long size = number(asset.get("size"));
                    Set<String> gpus = gpusIn(file + " " + title + " " + tag + " " + notes);
                    assets.add(new Asset(file, url, size, gpus));
                }
            }
            if (assets.isEmpty()) continue;
            out.add(new Release(title, text(release.get("published_at")), notes,
                    Boolean.TRUE.equals(release.get("prerelease")), assets));
        }
        return out;
    }

    private static int indexOfAdreno(String text) {
        return text.toLowerCase(Locale.ROOT).indexOf("adreno");
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static long number(Object value) {
        if (value instanceof Number) return ((Number) value).longValue();
        return 0;
    }

    /** Small JSON reader for a GitHub releases document. */
    private static final class Json {
        private final String text;
        private int at;

        Json(String text) {
            this.text = text == null ? "" : text;
        }

        Object value() {
            skip();
            Object parsed = read();
            return parsed;
        }

        private Object read() {
            skip();
            if (at >= text.length()) return null;
            char c = text.charAt(at);
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (c == 't' || c == 'f') return bool();
            if (c == 'n') {
                at += 4;
                return null;
            }
            return number();
        }

        private java.util.Map<String, Object> object() {
            java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
            at++;
            skip();
            if (at < text.length() && text.charAt(at) == '}') {
                at++;
                return map;
            }
            while (at < text.length()) {
                skip();
                String key = string();
                skip();
                if (at < text.length() && text.charAt(at) == ':') at++;
                map.put(key, read());
                skip();
                if (at < text.length() && text.charAt(at) == ',') {
                    at++;
                    continue;
                }
                if (at < text.length() && text.charAt(at) == '}') at++;
                break;
            }
            return map;
        }

        private List<Object> array() {
            List<Object> list = new ArrayList<>();
            at++;
            skip();
            if (at < text.length() && text.charAt(at) == ']') {
                at++;
                return list;
            }
            while (at < text.length()) {
                list.add(read());
                skip();
                if (at < text.length() && text.charAt(at) == ',') {
                    at++;
                    continue;
                }
                if (at < text.length() && text.charAt(at) == ']') at++;
                break;
            }
            return list;
        }

        private String string() {
            if (at >= text.length() || text.charAt(at) != '"') return "";
            at++;
            StringBuilder out = new StringBuilder();
            while (at < text.length()) {
                char c = text.charAt(at++);
                if (c == '"') break;
                if (c == '\\' && at < text.length()) {
                    char next = text.charAt(at++);
                    if (next == 'n') out.append('\n');
                    else if (next == 'r') out.append('\r');
                    else if (next == 't') out.append('\t');
                    else if (next == 'u' && at + 4 <= text.length()) {
                        out.append((char) Integer.parseInt(text.substring(at, at + 4), 16));
                        at += 4;
                    } else out.append(next);
                } else out.append(c);
            }
            return out.toString();
        }

        private Boolean bool() {
            if (text.startsWith("true", at)) {
                at += 4;
                return Boolean.TRUE;
            }
            at += 5;
            return Boolean.FALSE;
        }

        private Number number() {
            int start = at;
            if (at < text.length() && text.charAt(at) == '-') at++;
            while (at < text.length()) {
                char c = text.charAt(at);
                if ((c >= '0' && c <= '9') || c == '.' || c == 'e' || c == 'E' || c == '+'
                        || c == '-') {
                    at++;
                } else break;
            }
            String raw = text.substring(start, at);
            if (raw.indexOf('.') >= 0 || raw.indexOf('e') >= 0 || raw.indexOf('E') >= 0) {
                return Double.valueOf(raw);
            }
            return Long.valueOf(raw);
        }

        private void skip() {
            while (at < text.length() && text.charAt(at) <= ' ') at++;
        }
    }
}
