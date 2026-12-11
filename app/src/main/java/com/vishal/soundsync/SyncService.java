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

    public static void update(Context c, boolean playing, String title) {
        try {
            Intent i = new Intent(c, SyncService.class);
            i.putExtra("text", title == null ? "Music chal raha hai" : title);
            i.putExtra("playing", playing);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception ignored) { }
    }

    android.app.PendingIntent act(Context c, String a) {
        Intent i = new Intent(a);
        i.setClass(c, MediaBtn.class);
        int flags = Build.VERSION.SDK_INT >= 23 ? android.app.PendingIntent.FLAG_IMMUTABLE : 0;
        return android.app.PendingIntent.getBroadcast(c, a.hashCode(), i, flags);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String text = intent == null ? "Music chal raha hai" : intent.getStringExtra("text");
        if (text == null) text = "Music chal raha hai";
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, CH);
        else b = new Notification.Builder(this);
        boolean playing = intent != null && intent.getBooleanExtra("playing", true);
        b.setContentTitle("SoundSync")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_media_previous, "Pichhla", act(this, "com.vishal.soundsync.PREV"))
                .addAction(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                        playing ? "Pause" : "Play", act(this, "com.vishal.soundsync.PLAY"))
                .addAction(android.R.drawable.ic_media_next, "Agla", act(this, "com.vishal.soundsync.NEXT"));
        startForeground(1001, b.build());
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
