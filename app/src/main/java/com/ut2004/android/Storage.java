package com.ut2004.android;

import android.content.ContentResolver;
import android.content.Context;
import android.content.res.AssetManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.StatFs;
import android.provider.DocumentsContract;
import android.util.Log;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

final class Storage {

    interface Listener {
        void onProgress(long scannedBytes, long totalBytes, long copiedBytes, String relativePath);
    }

    private Storage() {
    }

    static long freeBytes(File dir) {
        try {
            return new StatFs(dir.getAbsolutePath()).getAvailableBytes();
        } catch (Throwable unused) {
            return -1L;
        }
    }

    static long dirSize(File file) {
        long sum = 0;
        if (file != null && file.exists()) {
            if (file.isFile()) {
                return file.length();
            }
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    sum += dirSize(child);
                }
            }
        }
        return sum;
    }

    static String syncTree(File src, File dst, Listener listener) {
        if (src == null || !src.isDirectory()) {
            return "Nothing to copy at " + src;
        }
        long[] stats = new long[2];
        try {
            copyRecursive(src, dst, src, dirSize(src), stats, listener);
            return null;
        } catch (IOException e) {
            String msg = e.getMessage() == null ? e.toString() : e.getMessage();
            if (msg.contains("ENOSPC") || msg.toLowerCase(Locale.US).contains("no space")) {
                return "Out of space after copying " + human(stats[1]);
            }
            return "Stopped after " + human(stats[1]) + " copied (" + msg + ")";
        }
    }

    private static void copyRecursive(File src, File dst, File root, long total, long[] stats, Listener listener) throws IOException {
        File[] list = src.listFiles();
        if (list == null) {
            return;
        }
        for (File f : list) {
            File target = new File(dst, f.getName());
            if (f.isDirectory()) {
                copyRecursive(f, target, root, total, stats, listener);
            } else {
                if (!target.exists() || target.length() != f.length()) {
                    File parent = target.getParentFile();
                    if (parent != null && !parent.exists() && !parent.mkdirs()) {
                        throw new IOException("cannot create " + parent);
                    }
                    copyFile(f, target);
                    stats[1] += f.length();
                }
                stats[0] += f.length();
                if (listener != null) {
                    listener.onProgress(stats[0], total, stats[1], rel(root, f));
                }
            }
        }
    }

    private static void copyFile(File src, File dst) throws IOException {
        try (FileInputStream in = new FileInputStream(src)) {
            copyStream(in, dst);
        }
    }

    static void copyStream(InputStream in, File dst) throws IOException {
        File part = new File(dst.getAbsolutePath() + ".part");
        try (FileOutputStream out = new FileOutputStream(part)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            out.flush();
        } catch (IOException e) {
            part.delete();
            throw e;
        }
        if (dst.exists() && !dst.delete()) {
            part.delete();
            throw new IOException("cannot replace " + dst);
        }
        if (!part.renameTo(dst)) {
            part.delete();
            throw new IOException("cannot finalize " + dst);
        }
    }

    static String copyFileInto(File src, File dst) {
        if (src == null || !src.isFile()) {
            return null;
        }
        try {
            File parent = dst.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IOException("cannot create " + parent);
            }
            copyFile(src, dst);
            return null;
        } catch (IOException e) {
            return e.getMessage() == null ? e.toString() : e.getMessage();
        }
    }

    static boolean deleteTree(File file) {
        if (file == null || !file.exists()) {
            return true;
        }
        boolean ok = true;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    ok &= deleteTree(child);
                }
            }
        }
        return file.delete() && ok;
    }

    static final class Doc {
        final boolean dir;
        final String id;
        final String name;
        final long size;

        Doc(String id, String name, boolean dir, long size) {
            this.id = id;
            this.name = name;
            this.dir = dir;
            this.size = size;
        }
    }

    static List<Doc> children(ContentResolver resolver, Uri treeUri, String parentDocId) throws IOException {
        ArrayList<Doc> result = new ArrayList<>();
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId);
        try (Cursor cursor = resolver.query(
                childrenUri,
                new String[]{
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_SIZE
                },
                null, null, null)) {
            if (cursor == null) {
                throw new IOException("cannot list " + childrenUri);
            }
            while (cursor.moveToNext()) {
                result.add(new Doc(
                        cursor.getString(0),
                        cursor.getString(1),
                        DocumentsContract.Document.MIME_TYPE_DIR.equals(cursor.getString(2)),
                        cursor.isNull(3) ? 0L : cursor.getLong(3)
                ));
            }
        }
        return result;
    }

    static Doc child(ContentResolver resolver, Uri treeUri, String parentDocId, String name) throws IOException {
        for (Doc doc : children(resolver, treeUri, parentDocId)) {
            if (doc.name != null && doc.name.equalsIgnoreCase(name)) {
                return doc;
            }
        }
        return null;
    }

    static boolean isGameTree(ContentResolver resolver, Uri treeUri) {
        try {
            Doc sys = child(resolver, treeUri, DocumentsContract.getTreeDocumentId(treeUri), "System");
            if (sys != null && sys.dir) {
                return child(resolver, treeUri, sys.id, "Core.u") != null;
            }
        } catch (Exception unused) {
        }
        return false;
    }

    private static long treeSize(ContentResolver resolver, Uri treeUri, String parentDocId) throws IOException {
        long sum = 0;
        for (Doc doc : children(resolver, treeUri, parentDocId)) {
            sum += doc.dir ? treeSize(resolver, treeUri, doc.id) : doc.size;
        }
        return sum;
    }

    static String syncFromTree(ContentResolver resolver, Uri treeUri, File dst, Listener listener) {
        long[] stats = new long[2];
        try {
            String rootId = DocumentsContract.getTreeDocumentId(treeUri);
            copyTreeRecursive(resolver, treeUri, rootId, dst, "", treeSize(resolver, treeUri, rootId), stats, listener);
            return null;
        } catch (IOException e) {
            String msg = e.getMessage() == null ? e.toString() : e.getMessage();
            if (msg.contains("ENOSPC") || msg.toLowerCase(Locale.US).contains("no space")) {
                return "Out of space after copying " + human(stats[1]);
            }
            return "Stopped after " + human(stats[1]) + " copied (" + msg + ")";
        }
    }

    private static void copyTreeRecursive(ContentResolver resolver, Uri treeUri, String docId, File dst, String prefix, long total, long[] stats, Listener listener) throws IOException {
        for (Doc doc : children(resolver, treeUri, docId)) {
            File target = new File(dst, doc.name);
            String relPath = prefix.isEmpty() ? doc.name : prefix + "/" + doc.name;
            if (doc.dir) {
                copyTreeRecursive(resolver, treeUri, doc.id, target, relPath, total, stats, listener);
            } else {
                if (!target.exists() || target.length() != doc.size) {
                    File parent = target.getParentFile();
                    if (parent != null && !parent.exists() && !parent.mkdirs()) {
                        throw new IOException("cannot create " + parent);
                    }
                    Uri docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, doc.id);
                    try (InputStream in = resolver.openInputStream(docUri)) {
                        if (in == null) {
                            throw new IOException("cannot read " + relPath);
                        }
                        copyStream(in, target);
                        stats[1] += doc.size;
                    }
                }
                stats[0] += doc.size;
                if (listener != null) {
                    listener.onProgress(stats[0], total, stats[1], relPath);
                }
            }
        }
    }

    private static String treeDir(ContentResolver resolver, Uri treeUri, String parentId, String name) throws IOException {
        Doc existing = child(resolver, treeUri, parentId, name);
        if (existing != null) {
            return existing.id;
        }
        Uri created = DocumentsContract.createDocument(
                resolver,
                DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId),
                DocumentsContract.Document.MIME_TYPE_DIR,
                name
        );
        if (created == null) {
            throw new IOException("cannot create " + name);
        }
        return DocumentsContract.getDocumentId(created);
    }

    private static void writeToTree(ContentResolver resolver, Uri treeUri, String parentId, String name, File src) throws IOException {
        Doc existing = child(resolver, treeUri, parentId, name);
        Uri targetUri;
        if (existing != null) {
            targetUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, existing.id);
        } else {
            targetUri = DocumentsContract.createDocument(
                    resolver,
                    DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId),
                    "application/octet-stream",
                    name
            );
        }
        if (targetUri == null) {
            throw new IOException("cannot create " + name);
        }
        try (OutputStream out = resolver.openOutputStream(targetUri, "wt");
             FileInputStream in = new FileInputStream(src)) {
            if (out == null) {
                throw new IOException("cannot write " + name);
            }
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        }
    }

    static int exportToTree(ContentResolver resolver, Uri treeUri, File srcRoot, String[] paths, StringBuilder errors) {
        String rootId = DocumentsContract.getTreeDocumentId(treeUri);
        int count = 0;
        for (String path : paths) {
            File src = new File(srcRoot, path);
            if (src.exists()) {
                try {
                    String[] parts = path.split("/");
                    String dirId = rootId;
                    for (int i = 0; i < parts.length - 1; i++) {
                        dirId = treeDir(resolver, treeUri, dirId, parts[i]);
                    }
                    count += exportFile(resolver, treeUri, dirId, src);
                } catch (IOException e) {
                    errors.append(path).append(": ").append(e.getMessage() == null ? e.toString() : e.getMessage()).append('\n');
                }
            }
        }
        return count;
    }

    private static int exportFile(ContentResolver resolver, Uri treeUri, String parentId, File src) throws IOException {
        if (!src.isDirectory()) {
            writeToTree(resolver, treeUri, parentId, src.getName(), src);
            return 1;
        }
        String dirId = treeDir(resolver, treeUri, parentId, src.getName());
        File[] list = src.listFiles();
        if (list == null) {
            return 0;
        }
        int count = 0;
        for (File f : list) {
            count += exportFile(resolver, treeUri, dirId, f);
        }
        return count;
    }

    private static String rel(File root, File file) {
        String rootPath = root.getAbsolutePath();
        String filePath = file.getAbsolutePath();
        if (filePath.startsWith(rootPath) && filePath.length() > rootPath.length()) {
            return filePath.substring(rootPath.length() + 1);
        }
        return file.getName();
    }

    static String human(long bytes) {
        if (bytes < 0) {
            return "?";
        }
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024.0) {
            return String.format(Locale.US, "%.0f KB", kb);
        }
        double mb = kb / 1024.0;
        if (mb < 1024.0) {
            return String.format(Locale.US, "%.1f MB", mb);
        }
        return String.format(Locale.US, "%.2f GB", mb / 1024.0);
    }

    static int installSystemFiles(Context context, File dataRoot) {
        File sysDir = new File(dataRoot, "System");
        AssetManager assets = context.getAssets();
        int installed = 0;
        try {
            String[] list = assets.list("system");
            if (list == null) {
                return 0;
            }
            for (String name : list) {
                byte[] expected = readAll(assets.open("system/" + name));
                File target = new File(sysDir, name);
                boolean same = target.isFile()
                        && target.length() == expected.length
                        && Arrays.equals(readAll(new FileInputStream(target)), expected);
                if (!same) {
                    if (!sysDir.exists()) {
                        sysDir.mkdirs();
                    }
                    copyStream(new ByteArrayInputStream(expected), target);
                    installed++;
                    Log.i("UT2004", "installed " + target + " from the APK");
                }
            }
        } catch (IOException e) {
            Log.e("UT2004", "could not install the APK's System files into " + sysDir, e);
        }
        return installed;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
