package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;

/** TV-friendly library for saving, applying, editing and removing independent theme packages. */
public class ThemeManagerActivity extends Activity {
    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_theme_manager);
        listContainer = findViewById(R.id.themeList);
        findViewById(R.id.btnThemeBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnThemeSaveCurrent).setOnClickListener(v -> askCurrentThemeName());
        findViewById(R.id.btnThemeReset).setOnClickListener(v -> confirmReset());
        refreshThemes();
    }

    private void refreshThemes() {
        listContainer.removeAllViews();
        List<ThemeLibrary.ThemeInfo> themes = ThemeLibrary.list(this);
        if (themes.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.theme_empty);
            empty.setTextColor(0xFFB8C4D6);
            empty.setTextSize(19);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(20), dp(42), dp(20), dp(42));
            listContainer.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        LayoutInflater inflater = LayoutInflater.from(this);
        for (ThemeLibrary.ThemeInfo theme : themes) {
            View row = inflater.inflate(R.layout.item_theme_card, listContainer, false);
            TextView name = row.findViewById(R.id.themeName);
            TextView status = row.findViewById(R.id.themeStatus);
            TextView apply = row.findViewById(R.id.themeApply);
            TextView edit = row.findViewById(R.id.themeEdit);
            name.setText(theme.title);
            status.setText(theme.active ? R.string.theme_active : R.string.theme_installed);
            status.setTextColor(theme.active ? 0xFF7DD9A2 : 0xFF9AA7BA);
            apply.setText(theme.active ? R.string.theme_active : R.string.theme_apply);
            apply.setEnabled(!theme.active);
            apply.setAlpha(theme.active ? 0.55f : 1f);
            apply.setOnClickListener(v -> applyTheme(theme));
            edit.setOnClickListener(v -> editTheme(theme));
            row.setOnClickListener(v -> applyTheme(theme));
            View.OnLongClickListener deleteOnHold = v -> {
                confirmDelete(theme);
                return true;
            };
            row.setOnLongClickListener(deleteOnHold);
            name.setOnLongClickListener(deleteOnHold);
            status.setOnLongClickListener(deleteOnHold);
            apply.setOnLongClickListener(deleteOnHold);
            edit.setOnLongClickListener(deleteOnHold);
            row.setContentDescription(getString(R.string.theme_card_accessibility, theme.title));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = dp(10);
            listContainer.addView(row, params);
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
        name.setHint(R.string.theme_name_hint);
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

    private void editTheme(ThemeLibrary.ThemeInfo theme) {
        final JSONObject config;
        try {
            config = ThemeLibrary.loadConfig(this, theme.id);
        } catch (Exception e) {
            toast(getString(R.string.theme_operation_failed, safeMessage(e)));
            return;
        }

        EditText editor = new EditText(this);
        String formatted;
        try {
            formatted = config.toString(2);
        } catch (JSONException e) {
            formatted = config.toString();
        }
        editor.setText(formatted);
        editor.setTextSize(14);
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setGravity(Gravity.TOP | Gravity.LEFT);
        editor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setPadding(dp(14), dp(12), dp(14), dp(12));
        editor.setMinLines(14);
        GradientDrawable editorBackground = new GradientDrawable();
        editorBackground.setColor(0xFF111923);
        editorBackground.setCornerRadius(dp(10));
        editor.setBackground(editorBackground);
        ScrollView scroller = new ScrollView(this);
        scroller.addView(editor, new ScrollView.LayoutParams(-1, -2));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.theme_customize_title, theme.title))
                .setMessage(R.string.theme_editor_hint)
                .setView(scroller)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.theme_save, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                boolean active = theme.id.equals(ThemeLibrary.activeId(this));
                JSONObject updated = new JSONObject(editor.getText().toString());
                ThemeLibrary.saveConfig(this, theme.id, updated);
                if (active) {
                    ThemeLibrary.apply(this, theme.id);
                    restartHome();
                } else {
                    dialog.dismiss();
                    refreshThemes();
                    toast(getString(R.string.theme_saved, theme.title));
                }
            } catch (Exception e) {
                editor.setError(safeMessage(e));
            }
        }));
        dialog.show();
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
