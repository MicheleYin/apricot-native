package com.micheleyin.apricotnative;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

/**
 * Custom theme: ground + accent + picture or colour background + dim.
 */
final class CustomTheme {
    static final String COLOUR = "colour";
    static final String PICTURE = "picture";
    static final String[] GROUNDS = {"charcoal", "midnight", "forest", "light"};
    static final int[] GROUND_BG = {0xFF0E0D0C, 0xFF0B1020, 0xFF0C1511, 0xFFF4F1EC};
    static final int[] GROUND_QUIET = {0xFFB8AFA3, 0xFFA9B4C8, 0xFFA6B8AD, 0xFF59606A};
    static final String[] ACCENTS = {
            "yellow", "orange", "coral", "pink", "violet", "blue", "cyan", "green", "lime", "silver"
    };
    static final int[] ACCENT_COLOURS = {
            0xFFFFD43B, 0xFFFF9F5A, 0xFFFF8A7A, 0xFFFF8FC8, 0xFFB9A4FF,
            0xFF8DB8FF, 0xFF6FD8E8, 0xFF8EDDB0, 0xFFCBE36A, 0xFFE4E0D8
    };
    static final int[] COLOURS = {
            0xFF2B3A55, 0xFF1F4E5F, 0xFF2F5D3A, 0xFF5C4A1E, 0xFF6B2E2E, 0xFF5A2D5E,
            0xFF3B3355, 0xFF3A3A3A, 0xFFC9D6E8, 0xFFE8D9C4, 0xFFD5E8D4, 0xFFF0D3DC
    };

    private static final int MAX_IMAGE_BYTES = 40 << 20;
    private static final int MAX_IMAGE_SIDE = 2048;
    private static final Paint FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint IMAGE = new Paint(Paint.FILTER_BITMAP_FLAG);
    private static Bitmap cachedPicture;
    private static long cachedPictureStamp = Long.MIN_VALUE;

    private CustomTheme() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("apricot_custom", Context.MODE_PRIVATE);
    }

    static String ground(Context c) {
        return known(prefs(c).getString("ground", GROUNDS[0]), GROUNDS);
    }

    static String accent(Context c) {
        return known(prefs(c).getString("accent", "cyan"), ACCENTS);
    }

    static int colour(Context c) {
        return prefs(c).getInt("colour", COLOURS[0]) | 0xFF000000;
    }

    static boolean pictureMode(Context c) {
        return PICTURE.equals(prefs(c).getString("background", COLOUR));
    }

    static boolean hasPicture(Context c) {
        return pictureFile(c).isFile();
    }

    static void pictureMode(Context c, boolean picture) {
        prefs(c).edit().putString("background", picture ? PICTURE : COLOUR).apply();
        changed();
    }

    static boolean light(Context c) {
        return "light".equals(ground(c));
    }

    static void ground(Context c, String g) {
        prefs(c).edit().putString("ground", known(g, GROUNDS)).apply();
        changed();
    }

    static void accent(Context c, String a) {
        prefs(c).edit().putString("accent", known(a, ACCENTS)).apply();
        changed();
    }

    static void colour(Context c, int colour) {
        prefs(c).edit().putInt("colour", colour).apply();
        changed();
    }

    static String style(String key) {
        return key.substring(0, 1).toUpperCase(Locale.ROOT) + key.substring(1);
    }

    static String known(String k, String[] all) {
        if (k != null) {
            for (String a : all) {
                if (a.equals(k)) return a;
            }
        }
        return all[0];
    }

    private static int groundIndex(Context c) {
        String g = ground(c);
        for (int i = 0; i < GROUNDS.length; i++) {
            if (GROUNDS[i].equals(g)) return i;
        }
        return 0;
    }

    static float dim(Context c) {
        return Math.max(least(c), prefs(c).getFloat("dim", 0.35f));
    }

    static float least(Context c) {
        int g = groundIndex(c);
        if (pictureMode(c)) {
            Bitmap image = picture(c);
            if (image != null) {
                String key = "least_" + GROUNDS[g];
                float saved = prefs(c).getFloat(key, -1f);
                if (saved >= 0f) return saved;
                float required = Shade.least(image, GROUND_BG[g], GROUND_QUIET[g]);
                prefs(c).edit().putFloat(key, required).apply();
                return required;
            }
        }
        return Shade.least(colour(c), GROUND_BG[g], GROUND_QUIET[g]);
    }

    static void dim(Context c, float value) {
        prefs(c).edit().putFloat("dim", Math.max(0f, Math.min(0.95f, value))).apply();
        changed();
    }

    static void savePicture(Context c, InputStream input) throws IOException {
        File directory = new File(c.getFilesDir(), "apricot-theme");
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IOException("Could not create theme storage");
        }
        File incoming = new File(directory, "custom-image.incoming");
        File encoded = new File(directory, "custom-image.jpg.tmp");
        File destination = new File(directory, "custom-image.jpg");
        long length = 0;
        try (FileOutputStream output = new FileOutputStream(incoming)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                length += read;
                if (length > MAX_IMAGE_BYTES) {
                    throw new IOException("The picture is larger than 40 MB");
                }
                output.write(buffer, 0, read);
            }
        } catch (IOException e) {
            incoming.delete();
            throw e;
        }

        Bitmap decoded = null;
        Bitmap image = null;
        boolean installed = false;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(incoming.getPath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw new IOException("The selected file is not a supported picture");
            }
            int sample = 1;
            while ((long) Math.max(bounds.outWidth, bounds.outHeight) / sample
                    > MAX_IMAGE_SIDE) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            decoded = BitmapFactory.decodeFile(incoming.getPath(), options);
            if (decoded == null) {
                throw new IOException("Could not decode the selected picture");
            }
            image = Shade.fit(decoded, MAX_IMAGE_SIDE);
            try (FileOutputStream output = new FileOutputStream(encoded)) {
                if (!image.compress(Bitmap.CompressFormat.JPEG, 90, output)) {
                    throw new IOException("Could not save the selected picture");
                }
            }
            Files.move(encoded.toPath(), destination.toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
            synchronized (CustomTheme.class) {
                cachedPicture = image;
                cachedPictureStamp = stamp(destination);
            }
            SharedPreferences.Editor editor = prefs(c).edit()
                    .putString("background", PICTURE)
                    .remove("dim");
            for (String value : GROUNDS) editor.remove("least_" + value);
            editor.apply();
            installed = true;
            changed();
        } finally {
            incoming.delete();
            encoded.delete();
            if (!installed) {
                if (image != null && image != decoded) image.recycle();
                if (decoded != null) decoded.recycle();
            } else if (image != decoded && decoded != null) {
                decoded.recycle();
            }
        }
    }

    static void paint(Canvas c, Context ctx, float ox, float oy, float fw, float fh,
            float vw, float vh) {
        int g = groundIndex(ctx);
        int ground = GROUND_BG[g];
        FILL.setColor(ground);
        c.drawRect(ox, oy, ox + vw, oy + vh, FILL);
        Bitmap image = pictureMode(ctx) ? picture(ctx) : null;
        if (image != null) {
            Shade.cover(c, image, new RectF(0, 0, fw, fh), IMAGE);
        } else {
            FILL.setColor(colour(ctx));
            c.drawRect(ox, oy, ox + vw, oy + vh, FILL);
        }
        FILL.setColor((Math.round(dim(ctx) * 255) << 24) | (ground & 0xFFFFFF));
        c.drawRect(ox, oy, ox + vw, oy + vh, FILL);
    }

    private static File pictureFile(Context c) {
        return new File(new File(c.getFilesDir(), "apricot-theme"), "custom-image.jpg");
    }

    private static synchronized Bitmap picture(Context c) {
        File file = pictureFile(c);
        long stamp = stamp(file);
        if (stamp != cachedPictureStamp) {
            cachedPictureStamp = stamp;
            cachedPicture = stamp == 0 ? null : BitmapFactory.decodeFile(file.getPath());
        }
        return cachedPicture;
    }

    private static long stamp(File file) {
        return file.isFile() ? file.lastModified() ^ file.length() : 0;
    }

    private static void changed() {
        Backdrop.redraw();
    }
}
