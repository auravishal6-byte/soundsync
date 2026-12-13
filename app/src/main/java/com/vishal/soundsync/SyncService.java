package com.vishal.soundsync;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * Keeps the session alive outside the app: transport buttons on the host phone,
 * a single "Band karo" on a joined phone. Also keeps the process alive so the
 * engine behind those buttons is still there when one is tapped.
 */
public class SyncService extends Service {
    public static final String CH = "soundsync_status";
    public static final int ID = 1001;

    static final String EXTRA_TEXT = "text";
    static final String EXTRA_PLAYING = "playing";
    static final String EXTRA_CLIENT = "client";

    private static String sText = "Music chal raha hai";
    private static boolean sPlaying = true;
    private static boolean sClient = false;

    public static void startHost(Context c, String text, boolean playing) {
        sText = text == null || text.trim().isEmpty() ? "Music chal raha hai" : text;
        sPlaying = playing;
        sClient = false;
        go(c, sText, sPlaying, false);
    }

    public static void startClient(Context c, String text) {
        sText = text == null || text.trim().isEmpty() ? "Gaana chal raha hai" : text;
        sPlaying = true;
        sClient = true;
        go(c, sText, true, true);
    }

    /** Kept for the host engine: the notification follows play / pause / song change. */
    public static void update(Context c, boolean playing, String title) {
        startHost(c, title, playing);
    }

    private static void go(Context c, String text, boolean playing, boolean client) {
        try {
            Intent i = new Intent(c, SyncService.class);
            i.putExtra(EXTRA_TEXT, text);
            i.putExtra(EXTRA_PLAYING, playing);
            i.putExtra(EXTRA_CLIENT, client);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception ignored) { }
    }

    public static void stop(Context c) {
        try { c.stopService(new Intent(c, SyncService.class)); } catch (Exception ignored) { }
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(ID);
        } catch (Exception ignored) { }
    }

    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel(CH, "SoundSync", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            ch.setSound(null, null);
            nm.createNotificationChannel(ch);
        }
    }

    private int piFlags() {
        return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    }

    private PendingIntent action(String a) {
        Intent i = new Intent(this, MediaBtn.class);
        i.setAction(a);
        return PendingIntent.getBroadcast(this, a.hashCode(), i, piFlags());
    }

    private PendingIntent openApp() {
        Intent i = new Intent(this, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(this, 41, i, piFlags());
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String text = sText;
        boolean playing = sPlaying;
        boolean client = sClient;
        if (intent != null) {
            String t = intent.getStringExtra(EXTRA_TEXT);
            if (t != null && !t.trim().isEmpty()) text = t;
            playing = intent.getBooleanExtra(EXTRA_PLAYING, playing);
            client = intent.getBooleanExtra(EXTRA_CLIENT, client);
            sText = text;
            sPlaying = playing;
            sClient = client;
        } else if (HostEngine.current == null && ClientEngine.current == null) {
            // Restarted with no session behind it: take the dead notification away.
            try { stopForeground(true); } catch (Exception ignored) { }
            stopSelf();
            return START_NOT_STICKY;
        }

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, CH);
        else b = new Notification.Builder(this);
        b.setContentTitle("SoundSync")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openApp());

        if (client) {
            b.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Band karo", action(MediaBtn.STOP));
        } else {
            b.addAction(android.R.drawable.ic_media_previous, "Pichhla", action(MediaBtn.PREV))
                    .addAction(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                            playing ? "Pause" : "Play", action(MediaBtn.PLAY))
                    .addAction(android.R.drawable.ic_media_next, "Agla", action(MediaBtn.NEXT))
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Band", action(MediaBtn.STOP));
        }

        Notification n = b.build();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(ID, n);
            }
        } catch (Exception e) {
            try { startForeground(ID, n); } catch (Exception ignored) { }
        }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        super.onDestroy();
        try { stopForeground(true); } catch (Exception ignored) { }
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
