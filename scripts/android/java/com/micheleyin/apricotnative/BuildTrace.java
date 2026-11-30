package com.micheleyin.apricotnative;

import android.app.Application;
import android.content.Context;
import android.os.Process;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Durable breadcrumbs for Build starts. Written under the app's files dir so
 * both the launcher and {@code :builder} can append, and so a reason-4 kill
 * still leaves a trail for {@code Copy game logs}.
 */
final class BuildTrace {
    private static final String TAG = "PocketNative.Build";
    private static final String FILE = "build-start.log";
    private static final long LIMIT = 256 << 10;
    private static final Object LOCK = new Object();

    private BuildTrace() {}

    static File file(Context context) {
        return new File(context.getApplicationContext().getFilesDir(), FILE);
    }

    static void mark(Context context, String step) {
        mark(context, step, null);
    }

    static void mark(Context context, String step, Throwable error) {
        String process;
        try {
            process = Application.getProcessName();
        } catch (Throwable ignored) {
            process = "?";
        }
        String line = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.US)
                .format(new Date())
                + " pid=" + Process.myPid()
                + " proc=" + process
                + " " + step;
        if (error != null) {
            line += " :: " + error.getClass().getName() + ": " + error.getMessage();
        }
        Log.i(TAG, line);
        if (error != null) {
            Log.e(TAG, step, error);
        }
        Context app = context == null ? null : context.getApplicationContext();
        if (app == null) {
            return;
        }
        synchronized (LOCK) {
            File out = file(app);
            try {
                if (out.length() > LIMIT) {
                    // Keep the tail so a long session does not bury the crash.
                    byte[] all = readBytes(out);
                    int keep = (int) Math.min(all.length, LIMIT / 2);
                    try (FileOutputStream fos = new FileOutputStream(out, false)) {
                        fos.write(all, all.length - keep, keep);
                        fos.write('\n');
                    }
                }
                try (FileOutputStream fos = new FileOutputStream(out, true);
                        OutputStreamWriter writer = new OutputStreamWriter(fos, StandardCharsets.UTF_8)) {
                    writer.write(line);
                    writer.write('\n');
                    if (error != null) {
                        StringWriter stack = new StringWriter();
                        error.printStackTrace(new PrintWriter(stack));
                        writer.write(stack.toString());
                        if (!stack.toString().endsWith("\n")) {
                            writer.write('\n');
                        }
                    }
                    writer.flush();
                    fos.getFD().sync();
                }
            } catch (IOException io) {
                Log.w(TAG, "could not write " + out.getPath() + ": " + io.getMessage());
            }
        }
    }

    /** Install once per process so RemoteServiceException / native faults leave a line. */
    static void installCrashHook(Context context) {
        Context app = context.getApplicationContext();
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                mark(app, "uncaught in " + thread.getName(), error);
            } catch (Throwable ignored) {
            }
            if (previous != null) {
                previous.uncaughtException(thread, error);
            }
        });
        mark(app, "crash hook installed");
    }

    static String readForReport(Context context) {
        File out = file(context);
        if (!out.isFile() || out.length() == 0) {
            return "(no build-start.log yet)\n";
        }
        try {
            return new String(readBytes(out), StandardCharsets.UTF_8);
        } catch (IOException error) {
            return "(could not read build-start.log: " + error.getMessage() + ")\n";
        }
    }

    private static byte[] readBytes(File file) throws IOException {
        long length = file.length();
        byte[] bytes = new byte[(int) Math.min(length, Integer.MAX_VALUE / 2)];
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            int at = 0;
            while (at < bytes.length) {
                int n = in.read(bytes, at, bytes.length - at);
                if (n < 0) {
                    break;
                }
                at += n;
            }
            if (at == bytes.length) {
                return bytes;
            }
            byte[] trimmed = new byte[at];
            System.arraycopy(bytes, 0, trimmed, 0, at);
            return trimmed;
        }
    }
}
