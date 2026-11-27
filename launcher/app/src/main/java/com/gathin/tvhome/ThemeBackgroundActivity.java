package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Lets the owner select the theme wallpaper or keep one personal image outside theme storage. */
public final class ThemeBackgroundActivity extends Activity {
    static final String MODE_KEY = "apix_background_mode";
    static final String MODE_THEME = "theme";
    static final String MODE_GALLERY = "gallery";
    static final String USER_WALLPAPER_FILE = "apix-user-wallpaper.img";
    private static final int REQUEST_GALLERY = 91;
    private static final long MAX_IMAGE_BYTES = 32L * 1024L * 1024L;

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_theme_background);
        if (getResources().getBoolean(R.bool.rtl_menu_bar))
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        findViewById(R.id.backgroundBack).setOnClickListener(v -> finish());
        findViewById(R.id.backgroundDynamic).setOnClickListener(v -> explainDynamic());
        findViewById(R.id.backgroundTheme).setOnClickListener(v -> useThemeWallpaper());
        findViewById(R.id.backgroundGallery).setOnClickListener(v -> chooseGalleryImage());
        refreshStatus();
    }

    private void explainDynamic() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.background_dynamic_unavailable_title)
                .setMessage(R.string.background_dynamic_unavailable)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void useThemeWallpaper() {
        SharedPreferences preferences = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        preferences.edit()
                .putString(MODE_KEY, MODE_THEME)
                .remove(Config.WALLPAPER_CHOICE_KEY)
                .putLong(Config.SETTINGS_REVISION_KEY,
                        preferences.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1)
                .commit();
        Toast.makeText(this, R.string.background_theme_applied, Toast.LENGTH_SHORT).show();
        finish();
    }

    private void chooseGalleryImage() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("image/*");
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(pick, REQUEST_GALLERY);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_GALLERY || resultCode != RESULT_OK || data == null || data.getData() == null)
            return;
        try {
            copyAndApply(data.getData());
            Toast.makeText(this, R.string.background_gallery_applied, Toast.LENGTH_SHORT).show();
            finish();
        } catch (Exception e) {
            Toast.makeText(this, R.string.background_gallery_failed, Toast.LENGTH_LONG).show();
        }
    }

    private void copyAndApply(Uri uri) throws Exception {
        File target = new File(getFilesDir(), USER_WALLPAPER_FILE);
        File temporary = new File(getFilesDir(), USER_WALLPAPER_FILE + ".tmp");
        File backup = new File(getFilesDir(), USER_WALLPAPER_FILE + ".bak");
        if (temporary.exists() && !temporary.delete()) throw new java.io.IOException("Cannot clear temporary image");
        long total = 0;
        try (InputStream input = getContentResolver().openInputStream(uri);
             FileOutputStream output = new FileOutputStream(temporary)) {
            if (input == null) throw new java.io.IOException("Image could not be opened");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > MAX_IMAGE_BYTES) throw new java.io.IOException("Image is too large");
                output.write(buffer, 0, count);
            }
            output.getFD().sync();
        } catch (Exception e) {
            temporary.delete();
            throw e;
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(temporary.getAbsolutePath(), bounds);
        if (bounds.outWidth < 2 || bounds.outHeight < 2) {
            temporary.delete();
            throw new java.io.IOException("Selected file is not a supported image");
        }

        if (backup.exists() && !backup.delete()) {
            temporary.delete();
            throw new java.io.IOException("Cannot replace previous backup");
        }
        if (target.exists() && !target.renameTo(backup)) {
            temporary.delete();
            throw new java.io.IOException("Cannot stage previous image");
        }
        if (!temporary.renameTo(target)) {
            if (backup.exists()) backup.renameTo(target);
            temporary.delete();
            throw new java.io.IOException("Cannot save new image");
        }
        if (backup.exists()) backup.delete();

        SharedPreferences preferences = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        preferences.edit()
                .putString(MODE_KEY, MODE_GALLERY)
                .remove(Config.WALLPAPER_CHOICE_KEY)
                .putLong(Config.SETTINGS_REVISION_KEY,
                        preferences.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1)
                .commit();
    }

    private void refreshStatus() {
        SharedPreferences preferences = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        String mode = preferences.getString(MODE_KEY, MODE_THEME);
        TextView status = findViewById(R.id.backgroundCurrentStatus);
        if (MODE_GALLERY.equals(mode) && new File(getFilesDir(), USER_WALLPAPER_FILE).isFile()) {
            status.setText(R.string.background_gallery);
        } else {
            status.setText(R.string.background_theme);
        }
    }
}
