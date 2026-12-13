package com.vishal.soundsync;

import android.content.Context;
import android.database.Cursor;
import android.media.MediaPlayer;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

public class HostEngine {
    public static HostEngine current;
    private static final String TAG = "SoundSyncHost";
    public static final int CTRL_PORT = 8765;
    public static final int HTTP_PORT = 8766;
    public static final int DISC_PORT = 8767;
    public static final int LEAD_MS = 1500;
    public static final int START_COMP_MS = 45;

    public interface Listener {
        void onDevices();
        void onPlayState();
        void onError(String msg);
        /** The whole session ended (Band karo from the notification, or stop()). */
        void onStopped();
    }

    public static class Dev {
        public String name = "Phone";
        public String ip = "";
        public int pingMs = -1;
        public boolean ready = false;
        public int nudgeMs = 0;
        public int volume = 100;
        public boolean muted = false;
        public Socket socket;
        PrintWriter out;
    }

    private final Context ctx;
    public final Handler ui = new Handler(Looper.getMainLooper());
    public final List<Dev> devs = new CopyOnWriteArrayList<Dev>();
    private Listener listener;

    private Uri uri;
    public final java.util.ArrayList<Uri> queue = new java.util.ArrayList<Uri>();
    public final java.util.ArrayList<String> queueTitles = new java.util.ArrayList<String>();
    public final java.util.ArrayList<Long> queueSizes = new java.util.ArrayList<Long>();
    public int index = 0;
    public int sleepMinutes = 0;
    public String title = "";
    public long size = 0;
    public String room = "0000";
    public String hostName = "Host";
    public String myIp = "0.0.0.0";

    private volatile ServerSocket ctrlSock, httpSock;
    private volatile DatagramSocket discSock;
    private volatile boolean running = false;

    private MediaPlayer mp;
    private boolean pendingPlay = false;
    private boolean playing = false;
    private int posAtStart = 0;
    private long startAt = 0;
    private int volume = 100;
    private PowerManager.WakeLock wake;
    private WifiManager.WifiLock wifiLock;

    public HostEngine(Context c) {
        ctx = c.getApplicationContext();
    }

    public void setListener(Listener l) { listener = l; }

    public void start(java.util.List<Uri> uris) {
        queue.clear();
        queueTitles.clear();
        queueSizes.clear();
        for (Uri u : uris) {
            String[] m = readMeta(u);
            queue.add(u);
            queueTitles.add(m[0]);
            queueSizes.add(Long.parseLong(m[1]));
        }
        index = 0;
        startServers(queue.get(0));
    }

    public void start(Uri u) {
        java.util.ArrayList<Uri> one = new java.util.ArrayList<Uri>();
        one.add(u);
        start(one);
    }

    private void startServers(Uri u) {
        current = this;
        uri = u;
        String[] meta = readMeta(u);
        title = meta[0];
        size = Long.parseLong(meta[1]);
        hostName = (Build.MODEL == null || Build.MODEL.trim().isEmpty()) ? "Host phone" : Build.MODEL.trim();
        room = String.format(Locale.US, "%04d", new Random().nextInt(10000));
        running = true;
        myIp = findIp();
        acquireLocks();
        prepareLocalPlayer();
        startCtrl();
        startHttp();
        startDiscovery();
        ui.postDelayed(new Runnable() { public void run() { broadcastState(); } }, 600);
    }

    private String[] readMeta(Uri u) {
        String name = "song.mp3";
        long sz = 0;
        try {
            Cursor c = ctx.getContentResolver().query(u, null, null, null, null);
            if (c != null) {
                int ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int si = c.getColumnIndex(OpenableColumns.SIZE);
                if (c.moveToFirst()) {
                    if (ni >= 0) name = c.getString(ni);
                    if (si >= 0) sz = c.getLong(si);
                }
                c.close();
            }
        } catch (Exception e) { Log.w(TAG, "meta " + e); }
        return new String[]{name, String.valueOf(sz)};
    }

    private void acquireLocks() {
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SoundSync:host");
            wake.acquire();
        } catch (Exception e) { Log.w(TAG, "wake " + e); }
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "SoundSync:wifi");
            wifiLock.acquire();
        } catch (Exception e) { Log.w(TAG, "wifi " + e); }
    }

    private void prepareLocalPlayer() {
        new Thread(new Runnable() { public void run() { prepareLocalPlayerNow(); } }, "prepare").start();
    }

    private void prepareLocalPlayerNow() {
        try {
            mp = new MediaPlayer();
            mp.setAudioStreamType(android.media.AudioManager.STREAM_MUSIC);
            mp.setDataSource(ctx, uri);
            mp.prepare();
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                public boolean onError(MediaPlayer m, int what, int extra) {
                    if (listener != null) listener.onError("Song baj nahi paya (code " + what + ")");
                    return false;
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                public void onCompletion(MediaPlayer m) {
                    if (queue.size() > 1) {
                        next();
                    } else {
                        playing = false;
                        posAtStart = 0;
                        ui.post(new Runnable() { public void run() { if (listener != null) listener.onPlayState(); } });
                    }
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "prepare " + e);
            if (listener != null) listener.onError("Song khol nahi paya: " + e.getMessage());
        }
        ui.post(new Runnable() { public void run() { if (listener != null) listener.onPlayState(); } });
        if (pendingPlay) {
            pendingPlay = false;
            play();
        }
    }

    private void startCtrl() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    ctrlSock = new ServerSocket();
                    ctrlSock.setReuseAddress(true);
                    ctrlSock.bind(new InetSocketAddress(CTRL_PORT));
                    while (running) {
                        final Socket s = ctrlSock.accept();
                        new Thread(new Runnable() { public void run() { handleClient(s); } }).start();
                    }
                } catch (Exception e) {
                    if (running) Log.e(TAG, "ctrl " + e);
                }
            }
        }, "ctrl").start();
    }

    private void startHttp() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    httpSock = new ServerSocket();
                    httpSock.setReuseAddress(true);
                    httpSock.bind(new InetSocketAddress(HTTP_PORT));
                    while (running) {
                        final Socket s = httpSock.accept();
                        new Thread(new Runnable() { public void run() { serveFile(s); } }).start();
                    }
                } catch (Exception e) {
                    if (running) Log.e(TAG, "http " + e);
                }
            }
        }, "http").start();
    }

    private void serveFile(Socket s) {
        try {
            s.setSoTimeout(15000);
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
            String line = r.readLine();
            if (line == null) { s.close(); return; }
            String h;
            while ((h = r.readLine()) != null && !h.isEmpty()) { }
            OutputStream o = s.getOutputStream();
            if (!line.contains("/song") || uri == null) {
                o.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes("UTF-8"));
                s.close();
                return;
            }
            String head = "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\n"
                    + (size > 0 ? "Content-Length: " + size + "\r\n" : "")
                    + "Connection: close\r\nCache-Control: no-store\r\n\r\n";
            o.write(head.getBytes("UTF-8"));
            InputStream in = ctx.getContentResolver().openInputStream(uri);
            byte[] buf = new byte[128 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            in.close();
            o.flush();
            s.close();
        } catch (Exception e) {
            try { s.close(); } catch (Exception ignored) { }
        }
    }

    private void startDiscovery() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    discSock = new DatagramSocket(null);
                    discSock.setReuseAddress(true);
                    discSock.setBroadcast(true);
                    discSock.bind(new InetSocketAddress(DISC_PORT));
                    byte[] buf = new byte[256];
                    while (running) {
                        DatagramPacket p = new DatagramPacket(buf, buf.length);
                        discSock.receive(p);
                        String msg = new String(p.getData(), 0, p.getLength(), "UTF-8").trim();
                        if (!msg.startsWith("SSD")) continue;
                        JSONObject o = new JSONObject();
                        o.put("t", "room");
                        o.put("name", hostName);
                        o.put("room", room);
                        o.put("ip", myIp);
                        o.put("devs", devs.size());
                        byte[] out = o.toString().getBytes("UTF-8");
                        discSock.send(new DatagramPacket(out, out.length, p.getAddress(), p.getPort()));
                    }
                } catch (Exception e) {
                    if (running) Log.e(TAG, "disc " + e);
                }
            }
        }, "disc").start();
    }

    private void handleClient(final Socket s) {
        final Dev d = new Dev();
        d.socket = s;
        d.ip = s.getInetAddress() == null ? "?" : s.getInetAddress().getHostAddress();
        try {
            s.setSoTimeout(0);
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
            PrintWriter out = new PrintWriter(s.getOutputStream(), true);
            d.out = out;
            devs.add(d);
            out.println(welcome().toString());
            notifyDevices();
            String line;
            while ((line = in.readLine()) != null) {
                JSONObject o = new JSONObject(line);
                String t = o.optString("t");
                if ("hello".equals(t)) {
                    String n = o.optString("name", "").trim();
                    if (!n.isEmpty()) d.name = n;
                    notifyDevices();
                } else if ("ping".equals(t)) {
                    JSONObject p = new JSONObject();
                    p.put("t", "pong");
                    p.put("id", o.optLong("id"));
                    p.put("h", SystemClock.elapsedRealtime());
                    out.println(p.toString());
                } else if ("rtt".equals(t)) {
                    d.pingMs = o.optInt("ms", -1);
                    notifyDevices();
                } else if ("state?".equals(t)) {
                    sendStateTo(d);
                } else if ("ready".equals(t)) {
                    d.ready = true;
                    notifyDevices();
                    sendStateTo(d);
                } else if ("cmd".equals(t)) {
                    // Play / pause asked for from a joined phone.
                    if ("toggle".equals(o.optString("a"))) toggle();
                } else if ("selfnudge".equals(t)) {
                    d.nudgeMs = o.optInt("ms", 0);
                    notifyDevices();
                } else if ("bye".equals(t)) {
                    break;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "client " + e);
        } finally {
            devs.remove(d);
            try { s.close(); } catch (Exception ignored) { }
            notifyDevices();
        }
    }

    private JSONObject welcome() {
        JSONObject o = new JSONObject();
        try {
            o.put("t", "welcome");
            o.put("room", room);
            o.put("host", hostName);
            o.put("ip", myIp);
            o.put("title", title);
            o.put("size", size);
            o.put("url", "http://" + myIp + ":" + HTTP_PORT + "/song");
            o.put("playing", playing);
            o.put("pos", currentPos());
            o.put("startAt", playing ? startAt : 0);
            o.put("vol", volume);
            o.put("index", index);
            o.put("total", queue.size());
        } catch (Exception ignored) { }
        return o;
    }

    private void sendStateTo(Dev d) {
        if (d.out == null) return;
        try {
            JSONObject o = new JSONObject();
            o.put("t", playing ? "play" : "pause");
            o.put("pos", currentPos());
            o.put("startAt", playing ? startAt : 0);
            o.put("vol", volume);
            o.put("index", index);
            o.put("total", queue.size());
            d.out.println(o.toString());
        } catch (Exception ignored) { }
    }

    public void broadcastState() {
        for (Dev d : devs) sendStateTo(d);
    }

    private void notifyDevices() {
        ui.post(new Runnable() { public void run() { if (listener != null) listener.onDevices(); } });
    }

    private void broadcast(JSONObject o) {
        String s = o.toString();
        for (Dev d : devs) {
            try { if (d.out != null) d.out.println(s); } catch (Exception ignored) { }
        }
    }

    public int currentPos() {
        if (!playing) return posAtStart;
        int p = posAtStart + (int) (SystemClock.elapsedRealtime() - startAt);
        int dur = duration();
        if (dur > 0 && p > dur) p = dur;
        return Math.max(0, p);
    }

    public int duration() {
        try { return mp == null ? 0 : mp.getDuration(); } catch (Exception e) { return 0; }
    }

    public boolean isPlaying() { return playing; }

    /** One entry point for every play/pause button, in the app and in the notification. */
    public void toggle() {
        if (playing) pause(); else play();
    }

    public void play() {
        if (mp == null) {
            // Song still opening (or a failed jump): remember the tap and start as soon as it is ready.
            pendingPlay = true;
            prepareLocalPlayer();
            return;
        }
        startAt = SystemClock.elapsedRealtime() + LEAD_MS;
        posAtStart = posAtStart >= duration() - 300 ? 0 : posAtStart;
        playing = true;
        try {
            mp.seekTo(posAtStart);
            mp.setVolume(volume / 100f, volume / 100f);
        } catch (Exception ignored) { }
        ui.postDelayed(new Runnable() {
            public void run() {
                try {
                    if (playing && mp != null && !mp.isPlaying()) mp.start();
                } catch (Exception e) { Log.w(TAG, "start " + e); }
            }
        }, Math.max(0, LEAD_MS - START_COMP_MS));
        JSONObject o = new JSONObject();
        try {
            o.put("t", "play");
            o.put("pos", posAtStart);
            o.put("startAt", startAt);
            o.put("vol", volume);
            o.put("index", index);
            o.put("total", queue.size());
        } catch (Exception ignored) { }
        broadcast(o);
        startSyncTicker();
        SyncService.update(ctx, true, title);
        ui.post(new Runnable() { public void run() { if (listener != null) listener.onPlayState(); } });
    }

    public void pause() {
        if (mp == null) return;
        posAtStart = currentPos();
        playing = false;
        try { if (mp.isPlaying()) mp.pause(); } catch (Exception ignored) { }
        JSONObject o = new JSONObject();
        try {
            o.put("t", "pause");
            o.put("pos", posAtStart);
        } catch (Exception ignored) { }
        broadcast(o);
        SyncService.update(ctx, false, title);
        ui.post(new Runnable() { public void run() { if (listener != null) listener.onPlayState(); } });
    }

    public void seekTo(int pos) {
        posAtStart = Math.max(0, pos);
        try { mp.seekTo(posAtStart); } catch (Exception ignored) { }
        if (playing) {
            // Hold this phone too, so it starts with the others instead of jumping 1.5 s ahead.
            startAt = SystemClock.elapsedRealtime() + LEAD_MS;
            try { if (mp != null && mp.isPlaying()) mp.pause(); } catch (Exception ignored) { }
            ui.postDelayed(new Runnable() {
                public void run() {
                    try {
                        if (playing && mp != null && !mp.isPlaying()) mp.start();
                    } catch (Exception e) { Log.w(TAG, "start " + e); }
                }
            }, Math.max(0, LEAD_MS - START_COMP_MS));
            JSONObject o = new JSONObject();
            try {
                o.put("t", "seek");
                o.put("pos", posAtStart);
                o.put("startAt", startAt);
            } catch (Exception ignored) { }
            broadcast(o);
        } else {
            broadcastState();
        }
        ui.post(new Runnable() { public void run() { if (listener != null) listener.onPlayState(); } });
    }

    public void setVolume(int v) {
        volume = Math.max(0, Math.min(100, v));
        try { mp.setVolume(volume / 100f, volume / 100f); } catch (Exception ignored) { }
        JSONObject o = new JSONObject();
        try {
            o.put("t", "vol");
            o.put("v", volume);
        } catch (Exception ignored) { }
        broadcast(o);
        // Repaint so the "Volume N%" label follows the buttons.
        ui.post(new Runnable() { public void run() { if (listener != null) listener.onPlayState(); } });
    }

    public int volume() { return volume; }

    public void setNudge(Dev d, int nudge) {
        d.nudgeMs = nudge;
        JSONObject o = new JSONObject();
        try {
            o.put("t", "nudge");
            o.put("ms", nudge);
        } catch (Exception ignored) { }
        try { if (d.out != null) d.out.println(o.toString()); } catch (Exception ignored) { }
        notifyDevices();
    }

    private void startSyncTicker() {
        ui.postDelayed(new Runnable() {
            public void run() {
                if (!playing || !running) return;
                JSONObject o = new JSONObject();
                try {
                    o.put("t", "sync");
                    o.put("pos", currentPos());
                    o.put("sentAt", SystemClock.elapsedRealtime());
                } catch (Exception ignored) { }
                broadcast(o);
                ui.postDelayed(this, 2000);
            }
        }, 2000);
    }

    public void jumpTo(int i) { jump(i); }

    public void next() { jump(index + 1); }

    public void prev() { jump(index - 1); }

    private void jump(int to) {
        if (queue.isEmpty()) return;
        int n = queue.size();
        index = ((to % n) + n) % n;
        uri = queue.get(index);
        title = queueTitles.get(index);
        size = queueSizes.get(index);
        try { if (mp != null) { mp.release(); mp = null; } } catch (Exception ignored) { }
        playing = false;
        posAtStart = 0;
        pendingPlay = true;
        prepareLocalPlayer();
        JSONObject o = new JSONObject();
        try {
            o.put("t", "song");
            o.put("title", title);
            o.put("size", size);
            o.put("index", index);
            o.put("total", queue.size());
        } catch (Exception ignored) { }
        broadcast(o);
        ui.post(new Runnable() { public void run() { if (listener != null) listener.onPlayState(); } });
    }

    /** Short tone on every phone at the same instant, so the offset is audible. */
    public void beep() {
        long at = SystemClock.elapsedRealtime() + 900;
        JSONObject o = new JSONObject();
        try { o.put("t", "beep"); o.put("at", at); } catch (Exception ignored) { }
        broadcast(o);
        Tone.play(at);
    }

    public void setSleep(int minutes) {
        sleepMinutes = Math.max(0, minutes);
        ui.removeCallbacks(sleepRunnable);
        if (sleepMinutes > 0) ui.postDelayed(sleepRunnable, sleepMinutes * 60000L);
        ui.post(new Runnable() { public void run() { if (listener != null) listener.onPlayState(); } });
    }

    private final Runnable sleepRunnable = new Runnable() {
        public void run() {
            sleepMinutes = 0;
            if (playing) pause();
            ui.post(new Runnable() { public void run() { if (listener != null) listener.onPlayState(); } });
        }
    };

    public void setDevVolume(Dev d, int v) {
        d.volume = Math.max(0, Math.min(100, v));
        d.muted = d.volume == 0;
        JSONObject o = new JSONObject();
        try { o.put("t", "vol"); o.put("v", d.volume); } catch (Exception ignored) { }
        try { if (d.out != null) d.out.println(o.toString()); } catch (Exception ignored) { }
        ui.post(new Runnable() { public void run() { if (listener != null) listener.onDevices(); } });
    }

    public void stop() {
        // Tell every joined phone first, so none of them keeps playing into an empty room.
        JSONObject bye = new JSONObject();
        try { bye.put("t", "stop"); bye.put("why", "Host ne session band kiya"); } catch (Exception ignored) { }
        broadcast(bye);
        if (current == this) current = null;
        running = false;
        try { if (mp != null) { mp.release(); mp = null; } } catch (Exception ignored) { }
        for (Dev d : devs) { try { d.socket.close(); } catch (Exception ignored) { } }
        devs.clear();
        try { if (ctrlSock != null) ctrlSock.close(); } catch (Exception ignored) { }
        try { if (httpSock != null) httpSock.close(); } catch (Exception ignored) { }
        try { if (discSock != null) discSock.close(); } catch (Exception ignored) { }
        try { if (wake != null && wake.isHeld()) wake.release(); } catch (Exception ignored) { }
        try { if (wifiLock != null && wifiLock.isHeld()) wifiLock.release(); } catch (Exception ignored) { }
        playing = false;
        posAtStart = 0;
        SyncService.stop(ctx);
        ui.post(new Runnable() { public void run() { if (listener != null) listener.onStopped(); } });
    }

    public static String findIp() {
        try {
            Enumeration<NetworkInterface> ifs = NetworkInterface.getNetworkInterfaces();
            String best = null;
            for (NetworkInterface ni : Collections.list(ifs)) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                String nm = ni.getName();
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a.isLoopbackAddress() || !(a instanceof java.net.Inet4Address)) continue;
                    String ip = a.getHostAddress();
                    if (ip == null) continue;
                    if (ip.startsWith("192.168.43.")) return ip;
                    if (best == null) best = ip;
                    if (ip.startsWith("192.168.") && (best == null || !best.startsWith("192.168."))) best = ip;
                }
            }
            return best == null ? "0.0.0.0" : best;
        } catch (Exception e) {
            return "0.0.0.0";
        }
    }
}
