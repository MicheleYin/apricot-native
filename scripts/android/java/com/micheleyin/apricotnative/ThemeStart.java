package com.micheleyin.apricotnative;

import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;

/**
 * Applies {@link Themes} before the first launcher activity. Declared only on
 * the default process (not {@code :game} / {@code :builder}).
 */
public final class ThemeStart extends ContentProvider {
    @Override
    public boolean onCreate() {
        Context c = getContext();
        if (c == null) throw new IllegalStateException("ThemeStart has no context");
        Context application = c.getApplicationContext();
        if (!(application instanceof Application)) {
            throw new IllegalStateException("ThemeStart requires an Application context");
        }
        Themes.start((Application) application);
        return true;
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
            String[] args, String sort) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] args) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection,
            String[] args) { return 0; }
}
