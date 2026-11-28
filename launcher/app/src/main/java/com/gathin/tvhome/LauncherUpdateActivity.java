package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;

/** TV-friendly update screen for APK releases uploaded from the APiX control panel. */
public final class LauncherUpdateActivity extends Activity {
    private JSONObject update;
    private File apk;
    private TextView status;
    private TextView actionButton;
    private TextView skipButton;
    private ProgressBar progress;
    private boolean forceUpdate;
    private boolean returnedFromInstallPermission;

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_launcher_update);
        if (getResources().getBoolean(R.bool.rtl_menu_bar))
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        try {
            update = new JSONObject(getIntent().getStringExtra(LauncherUpdateClient.EXTRA_UPDATE_JSON));
        } catch (Exception invalid) {
            finish();
            return;
        }
        forceUpdate = update.optBoolean("_apixForceUpdate", update.optBoolean("forceUpdate", false));
        ((TextView) findViewById(R.id.launcherUpdateTitle)).setText(R.string.launcher_update_title);
        String version = update.optString("versionName", "");
        if (version.isEmpty()) version = String.valueOf(update.optLong("targetVersionCode", 0));
        ((TextView) findViewById(R.id.launcherUpdateVersion))
                .setText(getString(R.string.launcher_update_version, version));
        ((TextView) findViewById(R.id.launcherUpdateMessage))
                .setText(update.optString("message", getString(R.string.launcher_update_message)));
        status = findViewById(R.id.launcherUpdateStatus);
        progress = findViewById(R.id.launcherUpdateProgress);
        actionButton = findViewById(R.id.launcherUpdateAction);
        skipButton = findViewById(R.id.launcherUpdateSkip);

        if (forceUpdate) {
            skipButton.setVisibility(View.GONE);
            TextView required = findViewById(R.id.launcherUpdateRequired);
            required.setVisibility(View.VISIBLE);
            required.setText(R.string.launcher_update_required);
        } else {
            skipButton.setVisibility(View.VISIBLE);
            skipButton.setOnClickListener(v -> finish());
        }
        actionButton.setOnClickListener(v -> {
            if (apk == null) downloadUpdate();
            else installUpdate();
        });
        status.setText(R.string.launcher_update_message);
        actionButton.requestFocus();
    }

    private void downloadUpdate() {
        actionButton.setEnabled(false);
        if (skipButton.getVisibility() == View.VISIBLE) skipButton.setEnabled(false);
        progress.setProgress(0);
        status.setText(R.string.launcher_update_downloading);
        LauncherUpdateClient.download(this, update, new LauncherUpdateClient.DownloadCallback() {
            @Override public void onProgress(int percent) {
                progress.setProgress(percent);
                status.setText(getString(R.string.launcher_update_progress, percent));
            }

            @Override public void onReady(File downloaded) {
                apk = downloaded;
                progress.setProgress(100);
                status.setText(R.string.launcher_update_downloaded);
                actionButton.setText(R.string.launcher_update_install);
                actionButton.setEnabled(true);
                if (skipButton.getVisibility() == View.VISIBLE) skipButton.setEnabled(true);
                actionButton.requestFocus();
            }

            @Override public void onError(String error) {
                status.setText(R.string.launcher_update_failed);
                Toast.makeText(LauncherUpdateActivity.this, error, Toast.LENGTH_LONG).show();
                actionButton.setEnabled(true);
                if (skipButton.getVisibility() == View.VISIBLE) skipButton.setEnabled(true);
            }
        });
    }

    private void installUpdate() {
        if (apk == null || !apk.isFile()) {
            downloadUpdate();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !getPackageManager().canRequestPackageInstalls()) {
            returnedFromInstallPermission = true;
            status.setText(R.string.launcher_update_permission);
            try {
                Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName()));
                startActivity(settings);
            } catch (Exception error) {
                Toast.makeText(this, R.string.launcher_update_permission, Toast.LENGTH_LONG).show();
            }
            return;
        }
        try {
            LauncherUpdateClient.openInstaller(this, apk);
        } catch (Exception error) {
            status.setText(R.string.launcher_update_failed);
            Toast.makeText(this, error.getMessage() == null
                    ? getString(R.string.launcher_update_failed) : error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (returnedFromInstallPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && getPackageManager().canRequestPackageInstalls()) {
            returnedFromInstallPermission = false;
            status.setText(R.string.launcher_update_downloaded);
            actionButton.setEnabled(true);
            actionButton.requestFocus();
        }
    }

    @Override
    public void onBackPressed() {
        if (!forceUpdate) super.onBackPressed();
    }
}
