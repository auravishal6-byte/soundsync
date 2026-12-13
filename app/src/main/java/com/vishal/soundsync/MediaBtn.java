package com.vishal.soundsync;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Notification / lock-screen buttons. Every button lands here. */
public class MediaBtn extends BroadcastReceiver {
    public static final String PLAY = "com.vishal.soundsync.PLAY";
    public static final String NEXT = "com.vishal.soundsync.NEXT";
    public static final String PREV = "com.vishal.soundsync.PREV";
    public static final String STOP = "com.vishal.soundsync.STOP";

    @Override public void onReceive(Context c, Intent i) {
        String a = i == null || i.getAction() == null ? "" : i.getAction();

        if (STOP.equals(a)) {
            HostEngine h = HostEngine.current;
            if (h != null) h.stop();
            final ClientEngine cl = ClientEngine.current;
            if (cl != null) {
                cl.stopLocal();               // silence this phone right now
                new Thread(new Runnable() {   // say bye to the host off the main thread
                    public void run() { cl.close("Gaana band kar diya"); }
                }, "stop").start();
            }
            SyncService.stop(c);
            return;
        }

        HostEngine h = HostEngine.current;
        if (h == null) {
            // No host session behind this notification: never leave a button that does nothing.
            SyncService.stop(c);
            return;
        }
        if (PLAY.equals(a)) h.toggle();
        else if (NEXT.equals(a)) h.next();
        else if (PREV.equals(a)) h.prev();
    }
}
