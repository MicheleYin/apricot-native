package com.micheleyin.apricotnative;

import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class FolderSelection {
    private FolderSelection() {}

    static File fromTree(Context context, Uri tree) throws IOException {
        if (!"com.android.externalstorage.documents".equals(tree.getAuthority())) {
            throw new IOException("choose a folder on this device's internal or removable storage");
        }
        List<File> roots = new ArrayList<>();
        File[] appDirectories = context.getExternalFilesDirs(null);
        if (appDirectories != null) {
            for (File appDirectory : appDirectories) {
                if (appDirectory == null) continue;
                File android = appDirectory;
                while (android != null && !"Android".equals(android.getName())) android = android.getParentFile();
                if (android != null && android.getParentFile() != null) roots.add(android.getParentFile());
            }
        }
        File root = StoragePath.fromDocumentId(DocumentsContract.getTreeDocumentId(tree),
                Environment.getExternalStorageDirectory(), roots);
        if (!root.isDirectory()) {
            throw new IOException("the selected folder is no longer available");
        }
        return root;
    }
}
