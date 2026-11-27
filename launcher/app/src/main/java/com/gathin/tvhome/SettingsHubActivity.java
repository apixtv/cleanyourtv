package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

/** Four clear destinations opened from the Home Settings button. */
public final class SettingsHubActivity extends Activity {
    private static final int REQUEST_LAUNCHER_SETTINGS = 17;

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_settings_hub);
        if (getResources().getBoolean(R.bool.rtl_menu_bar))
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        findViewById(R.id.hubBack).setOnClickListener(v -> finish());
        findViewById(R.id.hubSettings).setOnClickListener(v ->
                startActivityForResult(new Intent(this, LauncherSettingsActivity.class),
                        REQUEST_LAUNCHER_SETTINGS));
        findViewById(R.id.hubThemes).setOnClickListener(v ->
                startActivity(new Intent(this, ThemeManagerActivity.class)));
        findViewById(R.id.hubHiddenApps).setOnClickListener(v ->
                startActivity(new Intent(this, HiddenAppsActivity.class)));
        findViewById(R.id.hubBackground).setOnClickListener(v ->
                startActivity(new Intent(this, ThemeBackgroundActivity.class)));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_LAUNCHER_SETTINGS && resultCode == RESULT_OK && data != null
                && data.getBooleanExtra(LauncherSettingsActivity.EXTRA_REORDER, false)) {
            setResult(RESULT_OK, data);
            finish();
        }
    }
}
