package com.vishal.soundsync;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.SystemClock;

/** Short 1 kHz beep used by the sync test; every phone fires it at the same clock instant. */
public class Tone {
    private static final int RATE = 44100;

    public static void play(final long atElapsed) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    int ms = 160;
                    int n = RATE * ms / 1000;
                    short[] buf = new short[n];
                    for (int i = 0; i < n; i++) {
                        double env = Math.min(1.0, Math.min(i / (RATE * 0.01), (n - i) / (RATE * 0.02)));
                        buf[i] = (short) (Math.sin(2 * Math.PI * 1000.0 * i / RATE) * 12000 * env);
                    }
                    AudioTrack t = new AudioTrack(AudioManager.STREAM_MUSIC, RATE,
                            AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                            buf.length * 2, AudioTrack.MODE_STATIC);
                    t.write(buf, 0, buf.length);
                    long wait = atElapsed - SystemClock.elapsedRealtime();
                    if (wait > 0) Thread.sleep(wait);
                    t.play();
                    Thread.sleep(ms + 120);
                    t.release();
                } catch (Exception ignored) { }
            }
        }, "beep").start();
    }
}
