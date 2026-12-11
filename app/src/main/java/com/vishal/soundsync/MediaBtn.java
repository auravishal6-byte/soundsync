package com.vishal.soundsync;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Notification / lock-screen buttons for the host session. */
public class MediaBtn extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        HostEngine h = HostEngine.current;
        if (h == null) return;
        String a = i.getAction() == null ? "" : i.getAction();
        if ("com.vishal.soundsync.PLAY".equals(a)) { if (h.isPlaying()) h.pause(); else h.play(); }
        else if ("com.vishal.soundsync.NEXT".equals(a)) h.next();
        else if ("com.vishal.soundsync.PREV".equals(a)) h.prev();
    }
}
