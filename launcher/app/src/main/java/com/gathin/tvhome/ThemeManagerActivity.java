package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** TV-friendly library for installing, applying, editing and removing independent theme packages. */
public class ThemeManagerActivity extends Activity {
    private static final int REQUEST_THEME_ZIP = 731;
    private static final int PAD = 18;

    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        buildScreen();
        refreshThemes();
    }

    private void buildScreen() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(34), dp(24), dp(34), dp(22));
        page.setBackgroundColor(Color.rgb(7, 10, 16));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);
        TextView title = label(getString(R.string.theme_manager), 28, Color.WHITE, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView back = action(getString(R.string.theme_back));
        back.setOnClickListener(v -> finish());
        header.addView(back, new LinearLayout.LayoutParams(-2, dp(44)));
        page.addView(header);

        TextView hint = label(getString(R.string.theme_manager_hint), 15, 0xFF9AA7BA, false);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, -2);
        hintParams.topMargin = dp(5);
        page.addView(hint, hintParams);

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView saveCurrent = action(getString(R.string.theme_save_current));
        saveCurrent.setOnClickListener(v -> askCurrentThemeName());
        actions.addView(saveCurrent, buttonParams());
        TextView importZip = action(getString(R.string.theme_import_zip));
        importZip.setOnClickListener(v -> openZipPicker());
        actions.addView(importZip, buttonParams());
        TextView reset = action(getString(R.string.theme_reset_default));
        reset.setOnClickListener(v -> confirmReset());
        actions.addView(reset, buttonParams());
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-1, -2);
        actionParams.topMargin = dp(16);
        actionParams.bottomMargin = dp(14);
        page.addView(actions, actionParams);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listContainer, new ScrollView.LayoutParams(-1, -2));
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        setContentView(page);
    }

    private void refreshThemes() {
        listContainer.removeAllViews();
        List<ThemeLibrary.ThemeInfo> themes = ThemeLibrary.list(this);
        if (themes.isEmpty()) {
            TextView empty = label(getString(R.string.theme_empty), 19, 0xFFB8C4D6, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(24), dp(50), dp(24), dp(50));
            listContainer.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            return;
        }

        LinearLayout row = null;
        int column = 0;
        for (ThemeLibrary.ThemeInfo theme : themes) {
            if (row == null || column == 3) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
                rowParams.bottomMargin = dp(15);
                listContainer.addView(row, rowParams);
                column = 0;
            }
            View card = createCard(theme);
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(0, -2, 1f);
            if (column > 0) cardParams.leftMargin = dp(12);
            row.addView(card, cardParams);
            column++;
        }
        if (column > 0 && column < 3) {
            while (column++ < 3) {
                View spacer = new View(this);
                row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
            }
        }
    }

    private View createCard(ThemeLibrary.ThemeInfo theme) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setFocusable(true);
        card.setClickable(true);
        card.setPadding(dp(9), dp(9), dp(9), dp(11));
        card.setBackground(cardBackground(theme.active));

        ImageView preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        preview.setBackground(roundBackground(0xFF222D3C, 9));
        preview.setImageResource(android.R.color.transparent);
        if (theme.preview != null) {
            Bitmap bitmap = decodePreview(theme.preview);
            if (bitmap != null) preview.setImageBitmap(bitmap);
        }
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(-1, dp(112));
        card.addView(preview, imageParams);

        TextView name = label(theme.title, 19, Color.WHITE, true);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(-1, -2);
        nameParams.topMargin = dp(10);
        card.addView(name, nameParams);

        TextView status = label(theme.active ? getString(R.string.theme_active) : getString(R.string.theme_installed),
                13, theme.active ? 0xFF7DD9A2 : 0xFF8F9DB1, false);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(-1, -2);
        statusParams.topMargin = dp(3);
        card.addView(status, statusParams);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        TextView apply = action(theme.active ? getString(R.string.theme_active) : getString(R.string.theme_apply));
        apply.setEnabled(!theme.active);
        apply.setAlpha(theme.active ? 0.6f : 1f);
        apply.setOnClickListener(v -> applyTheme(theme));
        buttons.addView(apply, new LinearLayout.LayoutParams(0, dp(40), 1f));
        TextView edit = action(getString(R.string.theme_edit));
        LinearLayout.LayoutParams editParams = new LinearLayout.LayoutParams(0, dp(40), 1f);
        editParams.leftMargin = dp(8);
        edit.setOnClickListener(v -> editTheme(theme));
        buttons.addView(edit, editParams);
        LinearLayout.LayoutParams buttonRow = new LinearLayout.LayoutParams(-1, -2);
        buttonRow.topMargin = dp(11);
        card.addView(buttons, buttonRow);

        card.setOnClickListener(v -> applyTheme(theme));
        View.OnLongClickListener deleteOnHold = v -> {
            confirmDelete(theme);
            return true;
        };
        card.setOnLongClickListener(deleteOnHold);
        preview.setOnLongClickListener(deleteOnHold);
        name.setOnLongClickListener(deleteOnHold);
        status.setOnLongClickListener(deleteOnHold);
        apply.setOnLongClickListener(deleteOnHold);
        edit.setOnLongClickListener(deleteOnHold);
        card.setContentDescription(getString(R.string.theme_card_accessibility, theme.title));
        return card;
    }

    private Bitmap decodePreview(File file) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = Math.max(1, Math.min(bounds.outWidth / 500, bounds.outHeight / 300));
        options.inPreferredConfig = Bitmap.Config.RGB_565;
        try {
            return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        } catch (OutOfMemoryError ignored) {
            return null;
        }
    }

    private void applyTheme(ThemeLibrary.ThemeInfo theme) {
        if (theme.active) return;
        try {
            ThemeLibrary.apply(this, theme.id);
            restartHome();
        } catch (Exception e) {
            toast(getString(R.string.theme_operation_failed, safeMessage(e)));
        }
    }

    private void askCurrentThemeName() {
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setTextSize(18);
        name.setHint(getString(R.string.theme_name_hint));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.theme_save_current_title)
                .setMessage(R.string.theme_save_current_message)
                .setView(name)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.theme_save, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = name.getText().toString().trim();
            if (title.isEmpty()) {
                name.setError(getString(R.string.theme_name_required));
                return;
            }
            try {
                String id = ThemeLibrary.saveCurrent(this, title);
                dialog.dismiss();
                refreshThemes();
                toast(getString(R.string.theme_saved, ThemeLibrary.prettyName(id)));
            } catch (Exception e) {
                name.setError(safeMessage(e));
            }
        }));
        dialog.show();
    }

    private void openZipPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,
                new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        try {
            startActivityForResult(intent, REQUEST_THEME_ZIP);
        } catch (Exception e) {
            toast(getString(R.string.theme_picker_unavailable));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_THEME_ZIP || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        try {
            String id = ThemeLibrary.importZip(this, uri);
            refreshThemes();
            toast(getString(R.string.theme_imported, ThemeLibrary.prettyName(id)));
        } catch (Exception e) {
            toast(getString(R.string.theme_operation_failed, safeMessage(e)));
        }
    }

    private void editTheme(ThemeLibrary.ThemeInfo theme) {
        final JSONObject config;
        try {
            config = ThemeLibrary.loadConfig(this, theme.id);
        } catch (Exception e) {
            toast(getString(R.string.theme_operation_failed, safeMessage(e)));
            return;
        }

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(12), dp(4), dp(12), dp(4));
        ScrollView scroller = new ScrollView(this);
        scroller.addView(form);

        EditText background = addField(form, getString(R.string.theme_background), 
                config.optString("background_color", "#000000"), InputType.TYPE_CLASS_TEXT);
        EditText columns = addField(form, getString(R.string.theme_columns),
                String.valueOf(config.optInt("columns", 5)), InputType.TYPE_CLASS_NUMBER);
        EditText opacity = addField(form, getString(R.string.theme_dock_opacity),
                String.valueOf(config.optInt("dock_opacity", 100)), InputType.TYPE_CLASS_NUMBER);
        EditText dim = addField(form, getString(R.string.theme_wallpaper_dim),
                String.valueOf(config.optInt("wallpaper_dim", 0)), InputType.TYPE_CLASS_NUMBER);
        EditText rotation = addField(form, getString(R.string.theme_wallpaper_rotation),
                String.valueOf(config.optInt("wallpaper_rotation_minutes", 0)), InputType.TYPE_CLASS_NUMBER);
        Switch glass = addSwitch(form, getString(R.string.theme_glass_dock), config.optBoolean("dock_glass", false));
        Switch glow = addSwitch(form, getString(R.string.theme_ambient_glow), config.optBoolean("ambient_glow", false));
        Switch wallpaper = addSwitch(form, getString(R.string.theme_wallpaper_enabled), config.optBoolean("wallpaper", true));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.theme_customize_title, theme.title))
                .setView(scroller)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.theme_save, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                String color = background.getText().toString().trim();
                if (!color.matches("#[0-9a-fA-F]{6}")) {
                    background.setError(getString(R.string.theme_color_invalid));
                    return;
                }
                int columnValue = parseRange(columns, 1, 8);
                int opacityValue = parseRange(opacity, 30, 100);
                int dimValue = parseRange(dim, 0, 90);
                int rotationValue = parseRange(rotation, 0, 1440);
                config.put("background_color", color);
                config.put("columns", columnValue);
                config.put("dock_opacity", opacityValue);
                config.put("wallpaper_dim", dimValue);
                config.put("wallpaper_rotation_minutes", rotationValue);
                config.put("dock_glass", glass.isChecked());
                config.put("ambient_glow", glow.isChecked());
                config.put("wallpaper", wallpaper.isChecked());
                boolean active = theme.id.equals(ThemeLibrary.activeId(this));
                ThemeLibrary.saveConfig(this, theme.id, config);
                if (active) {
                    ThemeLibrary.apply(this, theme.id);
                    restartHome();
                } else {
                    dialog.dismiss();
                    refreshThemes();
                    toast(getString(R.string.theme_saved, theme.title));
                }
            } catch (Exception e) {
                toast(getString(R.string.theme_operation_failed, safeMessage(e)));
            }
        }));
        dialog.show();
    }

    private int parseRange(EditText field, int min, int max) {
        try {
            int value = Integer.parseInt(field.getText().toString().trim());
            if (value < min || value > max) throw new NumberFormatException();
            return value;
        } catch (NumberFormatException e) {
            field.setError(getString(R.string.theme_value_range, min, max));
            throw e;
        }
    }

    private EditText addField(LinearLayout parent, String title, String value, int inputType) {
        TextView label = label(title, 14, 0xFFB8C4D6, true);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-1, -2);
        labelParams.topMargin = dp(10);
        parent.addView(label, labelParams);
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setTextSize(17);
        field.setInputType(inputType);
        field.setText(value);
        field.setSelectAllOnFocus(true);
        parent.addView(field, new LinearLayout.LayoutParams(-1, dp(48)));
        return field;
    }

    private Switch addSwitch(LinearLayout parent, String title, boolean checked) {
        Switch toggle = new Switch(this);
        toggle.setText(title);
        toggle.setTextColor(Color.WHITE);
        toggle.setTextSize(16);
        toggle.setPadding(0, dp(8), 0, dp(8));
        toggle.setChecked(checked);
        parent.addView(toggle, new LinearLayout.LayoutParams(-1, -2));
        return toggle;
    }

    private void confirmDelete(ThemeLibrary.ThemeInfo theme) {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.theme_delete_title, theme.title))
                .setMessage(theme.active ? R.string.theme_delete_active_message : R.string.theme_delete_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.theme_delete, (dialog, which) -> {
                    try {
                        ThemeLibrary.delete(this, theme.id);
                        if (theme.active) restartHome();
                        else {
                            refreshThemes();
                            toast(getString(R.string.theme_deleted, theme.title));
                        }
                    } catch (Exception e) {
                        toast(getString(R.string.theme_operation_failed, safeMessage(e)));
                    }
                }).show();
    }

    private void confirmReset() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.theme_reset_title)
                .setMessage(R.string.theme_reset_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.theme_reset_default, (dialog, which) -> {
                    try {
                        ThemeLibrary.reset(this);
                        restartHome();
                    } catch (Exception e) {
                        toast(getString(R.string.theme_operation_failed, safeMessage(e)));
                    }
                }).show();
    }

    private void restartHome() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setAction(MainActivity.ACTION_THEME_CHANGED);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(44));
        params.rightMargin = dp(10);
        return params;
    }

    private TextView action(String text) {
        TextView view = label(text, 14, Color.WHITE, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(15), 0, dp(15), 0);
        view.setMinWidth(dp(74));
        view.setBackground(actionBackground());
        view.setFocusable(true);
        view.setClickable(true);
        return view;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private GradientDrawable roundBackground(int color, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    private StateListDrawable actionBackground() {
        StateListDrawable states = new StateListDrawable();
        GradientDrawable focused = roundBackground(0xFF304968, 22);
        focused.setStroke(dp(2), 0xFF9CCFFF);
        GradientDrawable normal = roundBackground(0xFF263448, 22);
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{android.R.attr.state_pressed}, focused);
        states.addState(new int[]{}, normal);
        return states;
    }

    private StateListDrawable cardBackground(boolean active) {
        StateListDrawable states = new StateListDrawable();
        GradientDrawable focused = roundBackground(active ? 0xFF20364D : 0xFF202B3B, 13);
        focused.setStroke(dp(3), 0xFF9CCFFF);
        GradientDrawable normal = roundBackground(active ? 0xFF18283A : 0xFF151B25, 13);
        normal.setStroke(dp(active ? 2 : 1), active ? 0xFF6FB8FF : 0xFF303B4C);
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{android.R.attr.state_pressed}, focused);
        states.addState(new int[]{}, normal);
        return states;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private String safeMessage(Exception e) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty() ? e.getClass().getSimpleName() : message;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
