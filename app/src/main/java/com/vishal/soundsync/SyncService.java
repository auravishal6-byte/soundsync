package com.vishal.soundsync;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

public class SyncService extends Service {
    public static final String CH = "soundsync_status";

    public static void start(Context c, String text) {
        try {
            Intent i = new Intent(c, SyncService.class);
            i.putExtra("text", text);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception ignored) { }
    }

    public static void stop(Context c) {
        try { c.stopService(new Intent(c, SyncService.class)); } catch (Exception ignored) { }
    }

    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel(CH, "SoundSync", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String text = intent == null ? "Music chal raha hai" : intent.getStringExtra("text");
        if (text == null) text = "Music chal raha hai";
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, CH);
        else b = new Notification.Builder(this);
        b.setContentTitle("SoundSync")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setOngoing(true);
        startForeground(1001, b.build());
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
