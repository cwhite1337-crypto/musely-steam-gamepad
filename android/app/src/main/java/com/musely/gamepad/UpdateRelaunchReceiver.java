package com.musely.gamepad;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Reopens Musely after an update the user started from inside the app. */
public final class UpdateRelaunchReceiver extends BroadcastReceiver {
    static final String PREFS = "musely_update";
    static final String KEY_RELAUNCH = "relaunch";
    private static final String CHANNEL = "update";

    static void armRelaunch(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_RELAUNCH, true).apply();
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            return;
        }
        android.content.SharedPreferences prefs =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(KEY_RELAUNCH, false)) {
            return;
        }
        prefs.edit().putBoolean(KEY_RELAUNCH, false).apply();

        Intent launch = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            context.startActivity(launch);
            return;
        }
        // Android 10+ blocks background launches, so offer a tap-to-open notification instead.
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Updates", NotificationManager.IMPORTANCE_HIGH));
        PendingIntent open = PendingIntent.getActivity(context, 0, launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        manager.notify(1, new Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Musely was updated")
                .setContentText("Tap to open")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build());
    }
}
