package com.micheleyin.apricotnative;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.net.ssl.HttpsURLConnection;

/** Reads a driver source and downloads one zip. Call off the main thread. */
final class DriverFetch {
    static final long MOST = 256L << 20;

    interface Progress {
        void update(long done, long total);
    }

    private DriverFetch() {}

    static List<DriverCatalog.Release> releases(String repo) throws IOException {
        HttpsURLConnection connection = open(
                "https://api.github.com/repos/" + repo + "/releases?per_page=30",
                "application/vnd.github+json", true);
        try (InputStream in = connection.getInputStream()) {
            return DriverCatalog.releases(read(in, 4 << 20));
        } finally {
            connection.disconnect();
        }
    }

    static void download(String url, File to, long expected, Progress progress) throws IOException {
        if (!DriverCatalog.allowedUrl(url)) throw new IOException("that download is not a GitHub file");
        if (expected > MOST) throw new IOException("the file is larger than a driver should be");
        HttpsURLConnection connection = open(url, "application/octet-stream", false);
        long total = connection.getContentLengthLong();
        if (total <= 0) total = expected;
        try (InputStream in = connection.getInputStream();
                OutputStream out = new FileOutputStream(to)) {
            byte[] buffer = new byte[1 << 16];
            long done = 0;
            int read;
            long last = 0;
            while ((read = in.read(buffer)) > 0) {
                done += read;
                if (done > MOST) throw new IOException("the download is larger than a driver should be");
                out.write(buffer, 0, read);
                long now = System.currentTimeMillis();
                if (progress != null && now - last > 200) {
                    last = now;
                    progress.update(done, total);
                }
            }
            if (progress != null) progress.update(done, total > 0 ? total : done);
        } finally {
            connection.disconnect();
        }
    }

    private static HttpsURLConnection open(String url, String accept, boolean api) throws IOException {
        String current = url;
        for (int hop = 0; hop < 6; hop++) {
            if (!(api ? DriverCatalog.allowedApiUrl(current) : DriverCatalog.allowedUrl(current))) {
                throw new IOException(api ? "the release list is not a GitHub address"
                        : "that download is not a GitHub file");
            }
            URL parsed = new URL(current);
            if (!"https".equals(parsed.getProtocol())) throw new IOException("not an https address");
            HttpsURLConnection connection = (HttpsURLConnection) parsed.openConnection();
            connection.setRequestProperty("User-Agent", "ApricotNative-driver-page");
            connection.setRequestProperty("Accept", accept);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            // Follow each hop here so the next address is checked before it is opened.
            connection.setInstanceFollowRedirects(false);
            int code = connection.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307 || code == 308) {
                String next = connection.getHeaderField("Location");
                connection.disconnect();
                if (next == null || next.isEmpty()) {
                    throw new IOException("GitHub redirected without an address");
                }
                current = new URL(parsed, next).toString();
                continue;
            }
            if (code == 403 || code == 429) {
                connection.disconnect();
                throw new IOException("GitHub's limit for this hour is reached");
            }
            if (code != HttpURLConnection.HTTP_OK) {
                connection.disconnect();
                throw new IOException("GitHub answered " + code);
            }
            return connection;
        }
        throw new IOException("GitHub redirected too many times");
    }

    private static String read(InputStream in, int most) throws IOException {
        byte[] buffer = new byte[1 << 16];
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int read;
        while ((read = in.read(buffer)) > 0) {
            if (out.size() + read > most) throw new IOException("the release list is too large");
            out.write(buffer, 0, read);
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }
}
