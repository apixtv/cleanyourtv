package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

/** Default is permanent; the APiX catalogue will deliver at most one custom theme to the TV. */
public final class ThemeManagerActivity extends Activity {
    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_theme_manager);
        if (getResources().getBoolean(R.bool.rtl_menu_bar))
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        findViewById(R.id.btnThemeBack).setOnClickListener(v -> finish());
        boolean customActive = Config.load(this).overlayApplied;
        TextView defaultStatus = findViewById(R.id.defaultThemeStatus);
        defaultStatus.setText(customActive ? R.string.theme_default_available : R.string.theme_active);
        TextView customStatus = findViewById(R.id.customThemeStatus);
        customStatus.setText(customActive ? R.string.theme_custom_active : R.string.theme_custom_empty);
        View reset = findViewById(R.id.btnThemeReset);
        reset.setVisibility(customActive ? View.VISIBLE : View.GONE);
        reset.setOnClickListener(v -> confirmDefault());
    }

    private void confirmDefault() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.theme_default_title)
                .setMessage(R.string.theme_restore_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.theme_return_default, (dialog, which) -> {
                    try {
                        ThemeLibrary.reset(this);
                        Toast.makeText(this, R.string.theme_default_restored, Toast.LENGTH_SHORT).show();
                        Intent home = new Intent(this, MainActivity.class);
                        home.setAction(MainActivity.ACTION_THEME_CHANGED);
                        home.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                        startActivity(home);
                        finish();
                    } catch (Exception e) {
                        String message = e.getMessage() == null
                                ? e.getClass().getSimpleName() : e.getMessage();
                        Toast.makeText(this, getString(R.string.theme_operation_failed, message),
                                Toast.LENGTH_LONG).show();
                    }
                }).show();
    }
}
