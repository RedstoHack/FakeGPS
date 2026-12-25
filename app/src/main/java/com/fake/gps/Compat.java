package com.fake.gps;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.view.WindowManager;

/** Вызовы API 26+. */
final class Compat {
    private static final String CHANNEL = "mock";

    private Compat() {
    }

    static Notification.Builder notification(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            m.createNotificationChannel(new NotificationChannel(
                    CHANNEL, Lang.text(c, R.string.channel_name), NotificationManager.IMPORTANCE_LOW));
            return new Notification.Builder(c, CHANNEL);
        }
        return new Notification.Builder(c);
    }

    static void startService(Context c, Intent i) {
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    @SuppressWarnings("deprecation")
    static int overlayType() {
        return Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }
}
