package com.gathin.tvhome;

import android.content.Context;

import java.io.File;
import java.io.IOException;

/**
 * Only the built-in Default reset remains on-device.
 * Custom themes will be streamed from the APiX catalogue into one replaceable slot.
 */
final class ThemeLibrary {
    private static final String PREFS = "theme_library";
    private static final String ACTIVE = "active_theme";

    private ThemeLibrary() {}

    static void reset(Context context) throws IOException {
        File destination = Config.dir(context);
        if (destination != null) {
            deleteFile(new File(destination, Config.FILE_NAME));
            deleteFile(new File(destination, Config.WALLPAPER_NAME));
            clearWallpaperCollection(destination);
            deleteFile(new File(destination, "theme_revision"));
        }
        deleteFile(new File(context.getFilesDir(), Config.FILE_NAME));
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().remove(ACTIVE).commit();
    }

    private static void clearWallpaperCollection(File directory) throws IOException {
        File pictures = new File(directory, ThemeFiles.WALLPAPERS);
        File[] files = pictures.listFiles(File::isFile);
        if (files == null) return;
        for (File file : files) {
            if ((ThemeFiles.collectionImage(file.getName())
                    || WallpaperCaptions.FILE_NAME.equals(file.getName())) && !file.delete()) {
                throw new IOException("Could not clear an old wallpaper");
            }
        }
    }

    private static void deleteFile(File file) throws IOException {
        if (file.exists() && !file.delete()) {
            throw new IOException("Could not delete " + file.getName());
        }
    }
}
