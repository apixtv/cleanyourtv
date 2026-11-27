package com.gathin.tvhome;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public final class HiddenAppsActivity extends Activity {
    private LinearLayout list;
    private TextView empty;

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_hidden_apps);
        if (getResources().getBoolean(R.bool.rtl_menu_bar))
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        list = findViewById(R.id.hiddenAppsList);
        empty = findViewById(R.id.hiddenAppsEmpty);
        findViewById(R.id.hiddenAppsBack).setOnClickListener(v -> finish());
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (list != null) refresh();
    }

    private void refresh() {
        list.removeAllViews();
        Set<String> hidden = AppVisibility.effectiveHidden(this, Config.load(this).hiddenApps);
        List<String> packages = new ArrayList<>(hidden);
        Collections.sort(packages, String::compareToIgnoreCase);
        empty.setVisibility(packages.isEmpty() ? View.VISIBLE : View.GONE);
        for (String pkg : packages) addRow(pkg);
    }

    private void addRow(String pkg) {
        PackageManager pm = getPackageManager();
        String label = pkg;
        android.graphics.drawable.Drawable icon = null;
        try {
            ApplicationInfo app = pm.getApplicationInfo(pkg, 0);
            label = String.valueOf(pm.getApplicationLabel(app));
            icon = pm.getApplicationIcon(app);
        } catch (PackageManager.NameNotFoundException ignored) {
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(11), dp(16), dp(11));
        row.setBackground(background(0xFF101B2A, 0x554A6486));
        row.setFocusable(true);

        ImageView image = new ImageView(this);
        image.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(46)));
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (icon != null) image.setImageDrawable(icon);
        row.addView(image);

        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(14), 0, dp(12), 0);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0, -2, 1f);
        row.addView(names, nameParams);

        TextView title = new TextView(this);
        title.setText(label);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(18);
        title.setMaxLines(1);
        names.addView(title);

        TextView packageLabel = new TextView(this);
        packageLabel.setText(pkg);
        packageLabel.setTextColor(0xFF91A4BC);
        packageLabel.setTextSize(12);
        packageLabel.setMaxLines(1);
        names.addView(packageLabel);

        TextView show = new TextView(this);
        show.setText(R.string.hidden_apps_show);
        show.setTextColor(0xFFFFFFFF);
        show.setTextSize(15);
        show.setGravity(Gravity.CENTER);
        show.setPadding(dp(16), dp(10), dp(16), dp(10));
        show.setBackground(background(0xFF1D4160, 0x8877A7D9));
        show.setFocusable(true);
        show.setOnClickListener(v -> {
            if (AppVisibility.show(this, pkg)) {
                bumpRevision();
                refresh();
            } else {
                Toast.makeText(this, R.string.hidden_apps_save_failed, Toast.LENGTH_LONG).show();
            }
        });
        row.addView(show);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(10);
        list.addView(row, params);
    }

    private void bumpRevision() {
        android.content.SharedPreferences prefs = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        prefs.edit().putLong(Config.SETTINGS_REVISION_KEY,
                prefs.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
    }

    private GradientDrawable background(int color, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(14));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
