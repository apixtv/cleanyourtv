package com.gathin.tvhome;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.os.Environment;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Private, multi-theme library. Installed themes live in filesDir/themes; only the selected theme is
 * copied to Config.dir(), where the existing Config loader and wallpaper renderer continue to read it.
 */
final class ThemeLibrary {
    private static final String PREFS = "theme_library";
    private static final String ACTIVE = "active_theme";
    private static final long MAX_ARCHIVE_BYTES = 24L * 1024L * 1024L;
    private static final long MAX_ENTRY_BYTES = 8L * 1024L * 1024L;
    private static final int MAX_ARCHIVE_ENTRIES = 256;

    static final class ThemeInfo {
        final String id;
        final String title;
        final File directory;
        final File preview;
        final boolean active;

        ThemeInfo(String id, String title, File directory, File preview, boolean active) {
            this.id = id;
            this.title = title;
            this.directory = directory;
            this.preview = preview;
            this.active = active;
        }
    }

    private ThemeLibrary() {}

    private static File root(Context context) {
        return new File(context.getFilesDir(), "themes");
    }

    static String activeId(Context context) {
        String id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(ACTIVE, null);
        if (id == null) return null;
        File activeDirectory = Config.dir(context);
        if (activeDirectory == null || !Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) return id;
        File libraryConfig = new File(new File(root(context), id), Config.FILE_NAME);
        File activeConfig = new File(activeDirectory, Config.FILE_NAME);
        if (!sameContents(libraryConfig, activeConfig)) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(ACTIVE).apply();
            return null;
        }
        return id;
    }

    static List<ThemeInfo> list(Context context) {
        File directory = root(context);
        File[] folders = directory.listFiles(File::isDirectory);
        if (folders == null || folders.length == 0) return Collections.emptyList();
        String current = activeId(context);
        List<ThemeInfo> result = new ArrayList<>();
        for (File folder : folders) {
            String id = folder.getName();
            if (!validId(id)) continue;
            File config = new File(folder, Config.FILE_NAME);
            JSONObject json = readConfigFile(config);
            if (json == null) continue;
            String title = json.optString("theme_name", "").trim();
            if (title.isEmpty()) title = prettyName(id);
            result.add(new ThemeInfo(id, title, folder, previewFile(folder), id.equals(current)));
        }
        Collections.sort(result, Comparator.comparing(t -> t.title.toLowerCase(Locale.ROOT)));
        return result;
    }

    static JSONObject loadConfig(Context context, String id) throws IOException, JSONException {
        File file = themeConfig(context, id);
        if (!file.isFile() || file.length() > 64 * 1024) throw new IOException("Theme config.json is missing or larger than 64 KB");
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] bytes = readLimited(input, 64 * 1024);
            JSONObject json = new JSONObject(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
            return json;
        }
    }

    static void saveConfig(Context context, String id, JSONObject config) throws IOException, JSONException {
        if (!validId(id) || config == null) throw new IOException("Invalid theme");
        byte[] bytes = config.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (bytes.length > 64 * 1024) throw new IOException("Theme config.json must be 64 KB or smaller");
        File target = themeConfig(context, id);
        if (!target.getParentFile().isDirectory() && !target.getParentFile().mkdirs()) {
            throw new IOException("Could not create theme folder");
        }
        writeAtomic(target, bytes);
    }

    /** Save the theme currently installed by tools/theme.sh so it can join the private library. */
    static String saveCurrent(Context context, String requestedName) throws IOException, JSONException {
        File activeDirectory = Config.dir(context);
        File sourceConfig = activeDirectory == null ? null : new File(activeDirectory, Config.FILE_NAME);
        if (sourceConfig == null || !sourceConfig.isFile()) throw new IOException("There is no current theme to save");
        JSONObject config = readConfigFile(sourceConfig);
        if (config == null) throw new IOException("The current config.json is invalid");
        String base = requestedName == null || requestedName.trim().isEmpty() ? "saved-theme" : requestedName.trim();
        String id = uniqueId(context, base);
        File target = new File(root(context), id);
        if (!target.mkdirs()) throw new IOException("Could not create the theme library folder");
        try {
            copyThemeFiles(activeDirectory, target);
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(ACTIVE, id).commit();
            return id;
        } catch (IOException e) {
            deleteRecursively(target);
            throw e;
        }
    }

    /** Import one theme ZIP. It may contain config.json at its root or one enclosing theme folder. */
    static String importZip(Context context, Uri uri) throws IOException, JSONException {
        if (uri == null) throw new IOException("No file selected");
        File library = root(context);
        if (!library.isDirectory() && !library.mkdirs()) throw new IOException("Could not create the theme library");
        File temporary = new File(library, ".import-" + UUID.randomUUID().toString());
        if (!temporary.mkdirs()) throw new IOException("Could not prepare the import folder");
        try {
            int entries = 0;
            long total = 0;
            InputStream raw = context.getContentResolver().openInputStream(uri);
            if (raw == null) throw new IOException("Could not open the selected file");
            try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(raw))) {
                ZipEntry entry;
                byte[] buffer = new byte[8192];
                while ((entry = zip.getNextEntry()) != null) {
                    if (++entries > MAX_ARCHIVE_ENTRIES) throw new IOException("The ZIP contains too many files");
                    String name = entry.getName();
                    validateArchivePath(name);
                    if (entry.isDirectory()) {
                        File folder = new File(temporary, name);
                        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Could not create ZIP folder");
                        continue;
                    }
                    File output = new File(temporary, name);
                    String base = temporary.getCanonicalPath() + File.separator;
                    if (!output.getCanonicalPath().startsWith(base)) throw new IOException("Unsafe ZIP path");
                    File parent = output.getParentFile();
                    if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Could not create ZIP folder");
                    long written = 0;
                    try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(output))) {
                        int count;
                        while ((count = zip.read(buffer)) != -1) {
                            written += count;
                            total += count;
                            if (written > MAX_ENTRY_BYTES || total > MAX_ARCHIVE_BYTES) {
                                throw new IOException("The ZIP is too large");
                            }
                            out.write(buffer, 0, count);
                        }
                    }
                }
            }

            List<File> configs = new ArrayList<>();
            findConfigs(temporary, 0, configs);
            if (configs.size() != 1) throw new IOException("Choose a ZIP containing exactly one theme folder");
            File source = configs.get(0).getParentFile();
            File sourceConfig = configs.get(0);
            if (sourceConfig.length() > 64 * 1024 || readConfigFile(sourceConfig) == null) {
                throw new IOException("The theme config.json is invalid or larger than 64 KB");
            }
            String fallback = displayName(context, uri);
            String baseName = source.equals(temporary) ? fallback : source.getName();
            String id = uniqueId(context, baseName);
            File target = new File(library, id);
            if (!target.mkdirs()) throw new IOException("Could not create the imported theme folder");
            try {
                copyThemeFiles(source, target);
                return id;
            } catch (IOException e) {
                deleteRecursively(target);
                throw e;
            }
        } finally {
            deleteRecursively(temporary);
        }
    }

    static void apply(Context context, String id) throws IOException, JSONException {
        if (!validId(id)) throw new IOException("Invalid theme name");
        File source = new File(root(context), id);
        JSONObject config = readConfigFile(new File(source, Config.FILE_NAME));
        if (config == null) throw new IOException("The selected theme is incomplete");
        File destination = Config.dir(context);
        if (destination == null) throw new IOException("TV app storage is unavailable");
        if (!destination.isDirectory() && !destination.mkdirs()) throw new IOException("Could not access TV app storage");

        copyAtomic(new File(source, Config.FILE_NAME), new File(destination, Config.FILE_NAME));
        copyOptional(source, destination, "wallpaper.jpg");
        clearWallpaperCollection(destination);
        File pictures = new File(source, ThemeFiles.WALLPAPERS);
        File[] images = pictures.listFiles(File::isFile);
        if (images != null) {
            for (File image : images) {
                if (ThemeFiles.collectionImage(image.getName())
                        || WallpaperCaptions.FILE_NAME.equals(image.getName())) {
                    File target = new File(new File(destination, ThemeFiles.WALLPAPERS), image.getName());
                    copyAtomic(image, target);
                }
            }
        }
        File revision = new File(destination, "theme_revision");
        writeAtomic(revision, UUID.randomUUID().toString().getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(ACTIVE, id).commit();
    }

    static void reset(Context context) throws IOException {
        File destination = Config.dir(context);
        if (destination != null) {
            deleteFile(new File(destination, Config.FILE_NAME));
            deleteFile(new File(destination, "wallpaper.jpg"));
            clearWallpaperCollection(destination);
            deleteFile(new File(destination, "theme_revision"));
        }
        deleteFile(new File(context.getFilesDir(), Config.FILE_NAME));
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(ACTIVE).commit();
    }

    static void delete(Context context, String id) throws IOException {
        if (!validId(id)) throw new IOException("Invalid theme name");
        if (id.equals(activeId(context))) reset(context);
        File folder = new File(root(context), id);
        if (folder.exists() && !deleteRecursively(folder)) throw new IOException("Could not delete the selected theme");
    }

    static String prettyName(String id) {
        String[] parts = id.replace('_', '-').split("-");
        StringBuilder result = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (result.length() > 0) result.append(' ');
            result.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) result.append(part.substring(1));
        }
        return result.length() == 0 ? id : result.toString();
    }

    private static File themeConfig(Context context, String id) throws IOException {
        if (!validId(id)) throw new IOException("Invalid theme name");
        return new File(new File(root(context), id), Config.FILE_NAME);
    }

    private static boolean validId(String id) {
        return id != null && id.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")
                && !".".equals(id) && !"..".equals(id);
    }

    private static String uniqueId(Context context, String requested) throws IOException {
        String base = requested == null ? "" : requested.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9._-]+", "-").replaceAll("^[^a-z0-9]+", "")
                .replaceAll("-{2,}", "-");
        if (base.isEmpty()) base = "theme";
        if (base.length() > 64) base = base.substring(0, 64);
        File folder = root(context);
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Could not create the theme library");
        String candidate = base;
        int suffix = 2;
        while (new File(folder, candidate).exists()) {
            String ending = "-" + suffix++;
            candidate = base.substring(0, Math.min(base.length(), 64 - ending.length())) + ending;
        }
        return candidate;
    }

    private static File previewFile(File folder) {
        String[] preferred = {"preview.jpg", "screenshot.jpg", Config.WALLPAPER_NAME};
        for (String name : preferred) {
            File file = new File(folder, name);
            if (file.isFile() && file.length() > 0) return file;
        }
        File pictures = new File(folder, ThemeFiles.WALLPAPERS);
        File[] files = pictures.listFiles(f -> f.isFile() && ThemeFiles.collectionImage(f.getName()));
        return files == null || files.length == 0 ? null : files[0];
    }

    private static JSONObject readConfigFile(File file) {
        if (file == null || !file.isFile() || file.length() > 64 * 1024) return null;
        try (FileInputStream input = new FileInputStream(file)) {
            return new JSONObject(new String(readLimited(input, 64 * 1024),
                    java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            return null;
        }
    }

    private static byte[] readLimited(InputStream input, int limit) throws IOException {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > limit) throw new IOException("File is too large");
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private static void copyThemeFiles(File source, File target) throws IOException {
        File config = new File(source, Config.FILE_NAME);
        if (!config.isFile()) throw new IOException("Theme folder has no config.json");
        copyAtomic(config, new File(target, Config.FILE_NAME));
        copyOptional(source, target, Config.WALLPAPER_NAME);
        copyOptional(source, target, "preview.jpg");
        copyOptional(source, target, "screenshot.jpg");
        copyOptional(source, target, "CREDITS.md");
        File sourcePictures = new File(source, ThemeFiles.WALLPAPERS);
        File[] files = sourcePictures.listFiles(File::isFile);
        if (files != null) {
            for (File file : files) {
                if (ThemeFiles.collectionImage(file.getName())
                        || WallpaperCaptions.FILE_NAME.equals(file.getName())) {
                    copyAtomic(file, new File(new File(target, ThemeFiles.WALLPAPERS), file.getName()));
                }
            }
        }
    }

    private static void copyOptional(File source, File target, String name) throws IOException {
        File file = new File(source, name);
        File destination = new File(target, name);
        if (file.isFile()) copyAtomic(file, destination);
        else deleteFile(destination);
    }

    private static void copyAtomic(File source, File destination) throws IOException {
        File parent = destination.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Could not create theme files folder");
        File temporary = new File(parent, destination.getName() + ".tmp");
        try (InputStream in = new BufferedInputStream(new FileInputStream(source));
             BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(temporary))) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        } catch (IOException e) {
            deleteFile(temporary);
            throw e;
        }
        if (destination.exists() && !destination.delete()) {
            deleteFile(temporary);
            throw new IOException("Could not replace " + destination.getName());
        }
        if (!temporary.renameTo(destination)) {
            deleteFile(temporary);
            throw new IOException("Could not finish writing " + destination.getName());
        }
    }

    private static void writeAtomic(File destination, byte[] bytes) throws IOException {
        File parent = destination.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Could not create theme files folder");
        File temporary = new File(parent, destination.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temporary)) {
            out.write(bytes);
            out.getFD().sync();
        }
        if (destination.exists() && !destination.delete()) throw new IOException("Could not replace theme file");
        if (!temporary.renameTo(destination)) {
            deleteFile(temporary);
            throw new IOException("Could not finish writing theme file");
        }
    }

    private static void clearWallpaperCollection(File directory) throws IOException {
        File pictures = new File(directory, ThemeFiles.WALLPAPERS);
        File[] files = pictures.listFiles(File::isFile);
        if (files != null) {
            for (File file : files) {
                if ((ThemeFiles.collectionImage(file.getName())
                        || WallpaperCaptions.FILE_NAME.equals(file.getName())) && !file.delete()) {
                    throw new IOException("Could not clear an old wallpaper");
                }
            }
        }
    }

    private static boolean sameContents(File first, File second) {
        if (first == null || second == null || !first.isFile() || !second.isFile()
                || first.length() != second.length()) return false;
        try (InputStream a = new FileInputStream(first); InputStream b = new FileInputStream(second)) {
            byte[] x = new byte[4096];
            byte[] y = new byte[4096];
            while (true) {
                int ax = a.read(x);
                int by = b.read(y);
                if (ax != by) return false;
                if (ax == -1) return true;
                for (int i = 0; i < ax; i++) if (x[i] != y[i]) return false;
            }
        } catch (IOException ignored) {
            return false;
        }
    }

    private static void validateArchivePath(String name) throws IOException {
        if (name == null || name.isEmpty() || name.startsWith("/") || name.indexOf('\\') >= 0
                || name.matches("^[A-Za-z]:.*")) throw new IOException("The ZIP contains an unsafe file path");
        String[] parts = name.split("/");
        for (String part : parts) {
            if ("..".equals(part) || ".".equals(part)) throw new IOException("The ZIP contains an unsafe file path");
        }
    }

    private static void findConfigs(File directory, int depth, List<File> result) {
        if (depth > 4 || result.size() > 1) return;
        File[] files = directory.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.isFile() && Config.FILE_NAME.equals(file.getName())) result.add(file);
            else if (file.isDirectory() && !file.getName().startsWith(".")
                    && !"__MACOSX".equals(file.getName())) findConfigs(file, depth + 1, result);
        }
    }

    private static String displayName(Context context, Uri uri) {
        String name = null;
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
        } catch (Exception ignored) {}
        if (name == null || name.trim().isEmpty()) name = uri.getLastPathSegment();
        if (name == null) return "theme";
        return name.replaceFirst("(?i)\\.zip$", "");
    }

    private static void deleteFile(File file) throws IOException {
        if (file.exists() && !file.delete()) throw new IOException("Could not delete " + file.getName());
    }

    private static boolean deleteRecursively(File file) {
        if (file == null || !file.exists()) return true;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) if (!deleteRecursively(child)) return false;
        return file.delete();
    }
}
