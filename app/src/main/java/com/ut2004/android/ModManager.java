package com.ut2004.android;

import android.content.Context;
import android.net.Uri;
import android.util.Log;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Safe Mod & Addon Manager for UT2004 Android.
 * Protects core game files, skips incompatible Windows binaries (.dll/.exe),
 * tracks installed .zip files in a manifest for atomic uninstall, cleans Cache/,
 * and repairs missing characters in User.ini to prevent ghost character slots.
 */
final class ModManager {
    private static final String TAG = "UT2004";
    private static final String MANIFEST_DIR = "mods_manifest";

    private static final Set<String> PROTECTED_FILES = new HashSet<>(Arrays.asList(
            "ut2004.ini", "user.ini", "default.ini", "defuser.ini",
            "core.u", "engine.u", "editor.u", "fire.u", "ipdrv.u", "uweb.u",
            "gameplay.u", "unrealgame.u", "xgame.u", "xweapons.u", "xinterface.u",
            "xeffects.u", "xpickups.u", "gui2k4.u", "vehicles.u", "onslaught.u",
            "onslaughtfull.u", "ut2k4assault.u", "ut2k4assaultfull.u", "bonuspack.u",
            "skaarjpack.u", "skaarjpack_rc.u", "utclassic.u", "xvoting.u",
            "xplayersl1.upl", "xplayersl2.upl", "xbots.upl", "xplayersl3b.upl",
            "entry.ut2", "index.ut2", "nvidialogo.ut2"
    ));

    private static final Set<String> BLOCKED_EXTS = new HashSet<>(Arrays.asList(
            "dll", "exe", "bat", "cmd", "com", "msi", "so", "sh", "dylib"
    ));

    static final class InstalledAddon {
        final String id;
        final String name;
        final long totalBytes;
        final List<String> files;

        InstalledAddon(String id, String name, long totalBytes, List<String> files) {
            this.id = id;
            this.name = name;
            this.totalBytes = totalBytes;
            this.files = files;
        }
    }

    static final class TotalConversion {
        final String folderName;
        final String title;
        final long sizeBytes;

        TotalConversion(String folderName, String title, long sizeBytes) {
            this.folderName = folderName;
            this.title = title;
            this.sizeBytes = sizeBytes;
        }
    }

    static final class MutatorInfo {
        final String className;
        final String friendlyName;

        MutatorInfo(String className, String friendlyName) {
            this.className = className;
            this.friendlyName = friendlyName;
        }
    }

    static final class InstallResult {
        final String name;
        final int installedFiles;
        final int skippedFiles;
        final long totalBytes;
        final String error;

        InstallResult(String name, int installedFiles, int skippedFiles, long totalBytes, String error) {
            this.name = name;
            this.installedFiles = installedFiles;
            this.skippedFiles = skippedFiles;
            this.totalBytes = totalBytes;
            this.error = error;
        }
    }

    static final class CleanupReport {
        final int cacheDeleted;
        final boolean characterReset;
        final int orphanServerPackages;

        CleanupReport(int cacheDeleted, boolean characterReset, int orphanServerPackages) {
            this.cacheDeleted = cacheDeleted;
            this.characterReset = characterReset;
            this.orphanServerPackages = orphanServerPackages;
        }
    }

    private ModManager() {
    }

    private static File manifestDir(Context ctx) {
        File dir = new File(ctx.getFilesDir(), MANIFEST_DIR);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    static File resolveActiveDataRoot(Context ctx) {
        android.content.SharedPreferences prefs = ctx.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
        File internal = GameActivity.internalRoot(ctx);
        boolean useExternal = prefs.getBoolean("runFromExternal", !GameActivity.hasGameTree(internal));
        if (!useExternal && GameActivity.hasGameTree(internal)) {
            return internal;
        }
        File ext = GameActivity.resolveExternalRoot(ctx);
        if (GameActivity.hasGameTree(ext)) {
            return ext;
        }
        return GameActivity.hasGameTree(internal) ? internal : null;
    }

    private static String targetSubdirForExt(String ext, String normalizedEntryPath) {
        switch (ext) {
            case "ut2": return "Maps";
            case "u":
            case "ucl":
            case "upl":
            case "int":
            case "ini":
            case "det":
            case "est":
            case "frt":
            case "itt":
                return "System";
            case "utx": return "Textures";
            case "usx": return "StaticMeshes";
            case "ukx": return "Animations";
            case "uax": {
                String lowerPath = "/" + normalizedEntryPath.toLowerCase(Locale.US);
                return lowerPath.contains("/speech/") ? "Speech" : "Sounds";
            }
            case "ogg":
            case "umx":
                return "Music";
            case "ka": return "KarmaData";
            default:
                return null;
        }
    }

    /**
     * Quick pre-scan to see if a .zip contains UT2004Mod.ini (a Total Conversion mod).
     * Returns the directory prefix before UT2004Mod.ini ("" if at zip root), or null if not a TC.
     */
    private static String findTotalConversionPrefix(Context ctx, Uri zipUri) {
        try (InputStream rawIn = ctx.getContentResolver().openInputStream(zipUri)) {
            if (rawIn == null) return null;
            try (ZipInputStream zin = new ZipInputStream(rawIn)) {
                ZipEntry entry;
                while ((entry = zin.getNextEntry()) != null) {
                    if (!entry.isDirectory()) {
                        String norm = entry.getName().replace('\\', '/');
                        String base = new File(norm).getName();
                        if ("ut2004mod.ini".equalsIgnoreCase(base)) {
                            int slash = norm.lastIndexOf('/');
                            return slash >= 0 ? norm.substring(0, slash + 1) : "";
                        }
                    }
                    zin.closeEntry();
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static InstallResult installTotalConversionZip(Context ctx, File dataRoot, Uri zipUri, String cleanName, String prefix) {
        String folderName = prefix.isEmpty() ? cleanName : new File(prefix.substring(0, prefix.length() - 1)).getName();
        folderName = folderName.replaceAll("[^A-Za-z0-9_\\-]", "");
        if (folderName.isEmpty()) folderName = "Mod_" + System.currentTimeMillis();
        File modRoot = new File(dataRoot, folderName);

        int installed = 0;
        int skipped = 0;
        long totalBytes = 0;
        try (InputStream rawIn = ctx.getContentResolver().openInputStream(zipUri)) {
            if (rawIn == null) {
                return new InstallResult(folderName, 0, 0, 0, "Cannot open .zip stream");
            }
            String canonicalModRoot = modRoot.getCanonicalPath();
            try (ZipInputStream zin = new ZipInputStream(rawIn)) {
                ZipEntry entry;
                byte[] buf = new byte[65536];
                while ((entry = zin.getNextEntry()) != null) {
                    if (entry.isDirectory()) {
                        zin.closeEntry();
                        continue;
                    }
                    String norm = entry.getName().replace('\\', '/');
                    if (!prefix.isEmpty()) {
                        if (!norm.startsWith(prefix)) {
                            zin.closeEntry();
                            continue;
                        }
                        norm = norm.substring(prefix.length());
                    }
                    if (norm.isEmpty() || norm.contains("..")) {
                        skipped++;
                        zin.closeEntry();
                        continue;
                    }
                    String baseName = new File(norm).getName();
                    String lower = baseName.toLowerCase(Locale.US);
                    int dot = lower.lastIndexOf('.');
                    String ext = dot > 0 ? lower.substring(dot + 1) : "";
                    if (BLOCKED_EXTS.contains(ext)) {
                        skipped++;
                        zin.closeEntry();
                        continue;
                    }
                    File outFile = new File(modRoot, norm);
                    if (!outFile.getCanonicalPath().startsWith(canonicalModRoot)) {
                        skipped++;
                        zin.closeEntry();
                        continue;
                    }
                    File parent = outFile.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    File part = new File(outFile.getAbsolutePath() + ".part");
                    long written = 0;
                    try (FileOutputStream fos = new FileOutputStream(part)) {
                        int n;
                        while ((n = zin.read(buf)) > 0) {
                            fos.write(buf, 0, n);
                            written += n;
                        }
                    } catch (IOException e) {
                        part.delete();
                        throw e;
                    }
                    if (outFile.exists()) outFile.delete();
                    if (!part.renameTo(outFile)) {
                        part.delete();
                        throw new IOException("Cannot finalize " + norm);
                    }
                    installed++;
                    totalBytes += written;
                    zin.closeEntry();
                }
            }
        } catch (Exception e) {
            return new InstallResult(folderName, installed, skipped, totalBytes,
                    e.getMessage() == null ? e.toString() : e.getMessage());
        }
        return new InstallResult(folderName + " (-mod)", installed, skipped, totalBytes, null);
    }

    static InstallResult installZipAddon(Context ctx, File dataRoot, Uri zipUri, String displayName) {
        String cleanName = displayName != null ? displayName.replaceAll("(?i)\\.zip$", "").trim() : "Addon";
        if (cleanName.isEmpty()) cleanName = "Addon";
        if (dataRoot == null || !dataRoot.canWrite()) {
            return new InstallResult(cleanName, 0, 0, 0, ctx.getString(R.string.mods_no_write));
        }

        // If the zip is a Total Conversion (contains UT2004Mod.ini), isolate it into UT2004/<ModName>/
        String tcPrefix = findTotalConversionPrefix(ctx, zipUri);
        if (tcPrefix != null) {
            return installTotalConversionZip(ctx, dataRoot, zipUri, cleanName, tcPrefix);
        }

        List<String> installedPaths = new ArrayList<>();
        int skipped = 0;
        long totalBytes = 0;

        try (InputStream rawIn = ctx.getContentResolver().openInputStream(zipUri)) {
            if (rawIn == null) {
                return new InstallResult(cleanName, 0, 0, 0, "Cannot open .zip stream");
            }
            try (ZipInputStream zin = new ZipInputStream(rawIn)) {
                ZipEntry entry;
                byte[] buf = new byte[65536];
                while ((entry = zin.getNextEntry()) != null) {
                    if (entry.isDirectory()) {
                        zin.closeEntry();
                        continue;
                    }
                    String norm = entry.getName().replace('\\', '/');
                    String baseName = new File(norm).getName();
                    if (baseName.isEmpty() || baseName.startsWith(".") || baseName.contains("..")) {
                        zin.closeEntry();
                        continue;
                    }
                    String lower = baseName.toLowerCase(Locale.US);
                    int dot = lower.lastIndexOf('.');
                    String ext = dot > 0 ? lower.substring(dot + 1) : "";

                    // Block Windows executables/DLLs and protected core files
                    if (BLOCKED_EXTS.contains(ext) || PROTECTED_FILES.contains(lower)) {
                        skipped++;
                        zin.closeEntry();
                        continue;
                    }
                    String subdir = targetSubdirForExt(ext, norm);
                    if (subdir == null) {
                        zin.closeEntry();
                        continue;
                    }
                    String relPath = subdir + "/" + baseName;
                    File outFile = new File(dataRoot, relPath);
                    // Never overwrite pre-existing game/addon files
                    if (outFile.exists()) {
                        skipped++;
                        zin.closeEntry();
                        continue;
                    }
                    File parent = outFile.getParentFile();
                    if (parent != null && !parent.exists()) {
                        parent.mkdirs();
                    }
                    File part = new File(outFile.getAbsolutePath() + ".part");
                    long written = 0;
                    try (FileOutputStream fos = new FileOutputStream(part)) {
                        int n;
                        while ((n = zin.read(buf)) > 0) {
                            fos.write(buf, 0, n);
                            written += n;
                        }
                    } catch (IOException e) {
                        part.delete();
                        throw e;
                    }
                    if (!part.renameTo(outFile)) {
                        part.delete();
                        throw new IOException("Cannot finalize " + relPath);
                    }
                    installedPaths.add(relPath);
                    totalBytes += written;
                    zin.closeEntry();
                }
            }
        } catch (Exception e) {
            return new InstallResult(cleanName, installedPaths.size(), skipped, totalBytes,
                    e.getMessage() == null ? e.toString() : e.getMessage());
        }

        if (!installedPaths.isEmpty()) {
            saveManifest(ctx, cleanName, totalBytes, installedPaths);
        }
        return new InstallResult(cleanName, installedPaths.size(), skipped, totalBytes, null);
    }

    private static void saveManifest(Context ctx, String name, long totalBytes, List<String> files) {
        String id = "addon_" + System.currentTimeMillis();
        Properties p = new Properties();
        p.setProperty("name", name);
        p.setProperty("bytes", Long.toString(totalBytes));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < files.size(); i++) {
            if (i > 0) sb.append('|');
            sb.append(files.get(i));
        }
        p.setProperty("files", sb.toString());
        File out = new File(manifestDir(ctx), id + ".properties");
        try (FileOutputStream fos = new FileOutputStream(out)) {
            p.store(fos, "UT2004 Managed Addon");
        } catch (IOException e) {
            Log.e(TAG, "failed to save addon manifest", e);
        }
    }

    static List<InstalledAddon> listManagedAddons(Context ctx) {
        List<InstalledAddon> list = new ArrayList<>();
        File[] files = manifestDir(ctx).listFiles((d, n) -> n.endsWith(".properties"));
        if (files == null) return list;
        Arrays.sort(files);
        for (File f : files) {
            Properties p = new Properties();
            try (FileInputStream fis = new FileInputStream(f)) {
                p.load(fis);
                String id = f.getName().replace(".properties", "");
                String name = p.getProperty("name", id);
                long bytes = Long.parseLong(p.getProperty("bytes", "0"));
                String rawFiles = p.getProperty("files", "");
                List<String> rels = new ArrayList<>();
                if (!rawFiles.isEmpty()) {
                    Collections.addAll(rels, rawFiles.split("\\|"));
                }
                list.add(new InstalledAddon(id, name, bytes, rels));
            } catch (Throwable ignored) {
            }
        }
        return list;
    }

    static CleanupReport uninstallAddon(Context ctx, File dataRoot, InstalledAddon addon) {
        for (String rel : addon.files) {
            String lower = new File(rel).getName().toLowerCase(Locale.US);
            if (PROTECTED_FILES.contains(lower)) continue;
            File f = new File(dataRoot, rel);
            if (f.isFile()) {
                f.delete();
            }
        }
        File mf = new File(manifestDir(ctx), addon.id + ".properties");
        mf.delete();
        return cleanAndVerify(dataRoot);
    }

    static List<TotalConversion> listTotalConversions(File dataRoot) {
        List<TotalConversion> list = new ArrayList<>();
        if (dataRoot == null || !dataRoot.isDirectory()) return list;
        File[] dirs = dataRoot.listFiles(File::isDirectory);
        if (dirs == null) return list;
        for (File dir : dirs) {
            File modIni = new File(dir, "UT2004Mod.ini");
            if (modIni.isFile()) {
                String title = readModTitle(modIni, dir.getName());
                list.add(new TotalConversion(dir.getName(), title, Storage.dirSize(dir)));
            }
        }
        Collections.sort(list, (a, b) -> a.title.compareToIgnoreCase(b.title));
        return list;
    }

    private static String readModTitle(File modIni, String fallback) {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(modIni), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                String t = line.trim();
                if (t.toLowerCase(Locale.US).startsWith("modtitle=")) {
                    String val = t.substring(9).trim();
                    if (!val.isEmpty()) return val;
                }
            }
        } catch (IOException ignored) {
        }
        return fallback;
    }

    static List<MutatorInfo> scanMutators(File dataRoot) {
        Map<String, MutatorInfo> map = new LinkedHashMap<>();
        if (dataRoot == null) return new ArrayList<>();
        File sysDir = new File(dataRoot, "System");
        File[] ucls = sysDir.listFiles((d, n) -> n.toLowerCase(Locale.US).endsWith(".ucl"));
        if (ucls == null) return new ArrayList<>();

        Pattern classPat = Pattern.compile("ClassName=([^,)\\s]+)");
        Pattern namePat = Pattern.compile("FriendlyName=\"?([^\"),]+)\"?");

        for (File ucl : ucls) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(ucl), StandardCharsets.ISO_8859_1))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (!line.startsWith("Mutator=")) continue;
                    Matcher cm = classPat.matcher(line);
                    if (!cm.find()) continue;
                    String cls = cm.group(1).trim();
                    Matcher nm = namePat.matcher(line);
                    String friendly = nm.find() ? nm.group(1).trim() : cls;
                    if (!map.containsKey(cls)) {
                        map.put(cls, new MutatorInfo(cls, friendly));
                    }
                }
            } catch (IOException ignored) {
            }
        }
        List<MutatorInfo> result = new ArrayList<>(map.values());
        Collections.sort(result, (a, b) -> a.friendlyName.compareToIgnoreCase(b.friendlyName));
        return result;
    }

    static CleanupReport cleanAndVerify(File dataRoot) {
        int cacheDeleted = 0;
        if (dataRoot == null) return new CleanupReport(0, false, 0);

        // 1. Clean Cache/ folder
        File cacheDir = new File(dataRoot, "Cache");
        if (cacheDir.isDirectory()) {
            File[] cached = cacheDir.listFiles();
            if (cached != null) {
                for (File f : cached) {
                    if (f.isFile() && f.delete()) {
                        cacheDeleted++;
                    }
                }
            }
        }

        // 2. Verify active Character in User.ini still exists in any System/*.upl
        boolean charReset = repairMissingCharacter(dataRoot);

        // 3. Detect orphan ServerPackages in UT2004.ini
        int orphans = countOrphanServerPackages(dataRoot);

        return new CleanupReport(cacheDeleted, charReset, orphans);
    }

    private static boolean repairMissingCharacter(File dataRoot) {
        File sysDir = new File(dataRoot, "System");
        File userIni = new File(sysDir, "User.ini");
        if (!userIni.isFile()) return false;

        Set<String> validChars = new HashSet<>();
        File[] upls = sysDir.listFiles((d, n) -> n.toLowerCase(Locale.US).endsWith(".upl"));
        Pattern charPat = Pattern.compile("DefaultName=\"?([^\"),]+)\"?");
        if (upls != null) {
            for (File upl : upls) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(upl), StandardCharsets.ISO_8859_1))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        Matcher m = charPat.matcher(line);
                        if (m.find()) {
                            validChars.add(m.group(1).trim().toLowerCase(Locale.US));
                        }
                    }
                } catch (IOException ignored) {
                }
            }
        }
        if (validChars.isEmpty()) return false;

        try {
            List<String> lines = new ArrayList<>();
            boolean inDefaultPlayer = false;
            boolean modified = false;
            try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(userIni), StandardCharsets.ISO_8859_1))) {
                String line;
                while ((line = br.readLine()) != null) {
                    String trimmed = line.trim();
                    if (trimmed.startsWith("[")) {
                        inDefaultPlayer = "[DefaultPlayer]".equalsIgnoreCase(trimmed);
                    } else if (inDefaultPlayer && trimmed.toLowerCase(Locale.US).startsWith("character=")) {
                        String curChar = trimmed.substring(10).trim();
                        if (!curChar.isEmpty() && !validChars.contains(curChar.toLowerCase(Locale.US))) {
                            line = "Character=Jakob";
                            modified = true;
                        }
                    }
                    lines.add(line);
                }
            }
            if (modified) {
                try (OutputStreamWriter w = new OutputStreamWriter(new FileOutputStream(userIni), StandardCharsets.ISO_8859_1)) {
                    for (String l : lines) {
                        w.write(l);
                        w.write("\r\n");
                    }
                }
                Log.i(TAG, "Reset missing Character in User.ini to Jakob");
                return true;
            }
        } catch (IOException e) {
            Log.w(TAG, "User.ini character check failed", e);
        }
        return false;
    }

    private static boolean packageExists(File dataRoot, String pkg) {
        return new File(new File(dataRoot, "System"), pkg + ".u").isFile()
                || new File(new File(dataRoot, "Textures"), pkg + ".utx").isFile()
                || new File(new File(dataRoot, "Animations"), pkg + ".ukx").isFile()
                || new File(new File(dataRoot, "StaticMeshes"), pkg + ".usx").isFile()
                || new File(new File(dataRoot, "Sounds"), pkg + ".uax").isFile();
    }

    private static int countOrphanServerPackages(File dataRoot) {
        File sysDir = new File(dataRoot, "System");
        File utIni = new File(sysDir, "UT2004.ini");
        if (!utIni.isFile()) return 0;
        int orphans = 0;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(utIni), StandardCharsets.ISO_8859_1))) {
            String line;
            while ((line = br.readLine()) != null) {
                String t = line.trim();
                if (t.startsWith("ServerPackages=")) {
                    String pkg = t.substring("ServerPackages=".length()).trim();
                    if (!pkg.isEmpty() && !packageExists(dataRoot, pkg)) {
                        orphans++;
                    }
                }
            }
        } catch (IOException ignored) {
        }
        return orphans;
    }
}
