package com.gathin.tvhome;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;

public final class NotificationsActivity extends Activity {
    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_notifications);
        if (getResources().getBoolean(R.bool.rtl_menu_bar))
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        findViewById(R.id.notificationsBack).setOnClickListener(v -> finish());
    }
}
