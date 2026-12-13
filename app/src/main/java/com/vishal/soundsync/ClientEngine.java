package com.vishal.soundsync;

import android.content.Context;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.RouteInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class ClientEngine {
    private static final String TAG = "SoundSyncClient";

    /** The live join, so the notification's "Band karo" can reach it even with the screen closed. */
    public static ClientEngine current;

    public interface Listener {
        void onRooms(List<Room> rooms);
        void onConnected();
        void onInfo();
        void onState();
        void onProgress(int pct);
        void onError(String msg);
        void onClosed(String reason);
    }

    public static class Room {
        public String name = "Host";
        public String ip = "";
        public String room = "0000";
        public int devs = 0;
    }

    private final Context ctx;
    public final Handler ui = new Handler(Looper.getMainLooper());
    private Listener listener;

    public final List<Room> rooms = new CopyOnWriteArrayList<Room>();
    private volatile boolean discovering = false;
    private volatile boolean connected = false;

    private Socket sock;
    private PrintWriter out;
    private BufferedReader in;

    public String host = "";
    private String lastIp = "";
    public String ipAddress() { return lastIp; }
    public String title = "";
    public String roomCode = "";
    public long size = 0;
    public int progressPct = 0;
    public int offsetMs = 0;
    public int rttMs = -1;
    public int nudgeMs = 0;
    public boolean ready = false;
    public boolean playing = false;
    private String closedReason = null;

    private long offset = 0;
    private long bestRtt = Long.MAX_VALUE;
    private int posAtStart = 0;
    private long startAtLocal = 0;
    private int volume = 100;
    private int durationMs = 0;

    private File localFile;
    private MediaPlayer mp;
    private PowerManager.WakeLock wake;
    private WifiManager.WifiLock wifiLock;
    private final Handler play = new Handler(Looper.getMainLooper());

    public ClientEngine(Context c) { ctx = c.getApplicationContext(); }

    public void setListener(Listener l) { listener = l; }

    public void startDiscovery() {
        if (discovering) return;
        discovering = true;
        rooms.clear();
        new Thread(new Runnable() {
            public void run() {
                DatagramSocket ds = null;
                try {
                    ds = new DatagramSocket();
                    ds.setBroadcast(true);
                    ds.setSoTimeout(700);
                    byte[] req = "SSD?".getBytes("UTF-8");
                    // Keep looking until a room is joined: the auto-connect to the hotspot gateway
                    // fails on ordinary WiFi, and the old 20 s cap left the Join screen dead.
                    while (discovering && !connected) {
                        try {
                            ds.send(new DatagramPacket(req, req.length, InetAddress.getByName("255.255.255.255"), HostEngine.DISC_PORT));
                        } catch (Exception ignored) { }
                        long slot = SystemClock.elapsedRealtime() + 1500;
                        while (discovering && !connected && SystemClock.elapsedRealtime() < slot) {
                            try {
                                byte[] buf = new byte[512];
                                DatagramPacket p = new DatagramPacket(buf, buf.length);
                                ds.receive(p);
                                String s = new String(p.getData(), 0, p.getLength(), "UTF-8");
                                JSONObject o = new JSONObject(s);
                                if (!"room".equals(o.optString("t"))) continue;
                                Room r = new Room();
                                r.name = o.optString("name", "Host");
                                r.room = o.optString("room", "0000");
                                r.ip = o.optString("ip", p.getAddress().getHostAddress());
                                r.devs = o.optInt("devs", 0);
                                addRoom(r);
                            } catch (Exception ignored) { }
                        }
                    }
                } catch (Exception e) {
                    Log.w(TAG, "disc " + e);
                } finally {
                    try { if (ds != null) ds.close(); } catch (Exception ignored) { }
                }
            }
        }, "discovery").start();
    }

    /** "Dhoondho" on the Join screen: throw the old list away and scan again. */
    public void rescan() {
        if (connected) return;
        discovering = false;
        connected = false;
        rooms.clear();
        ui.post(notifyRooms);
        ui.postDelayed(new Runnable() { public void run() { startDiscovery(); } }, 300);
    }

    public void stopDiscovery() { discovering = false; }

    private void addRoom(Room r) {
        for (Room x : rooms) if (x.ip.equals(r.ip)) { x.devs = r.devs; x.room = r.room; x.name = r.name; ui.post(notifyRooms); return; }
        rooms.add(r);
        ui.post(notifyRooms);
    }

    private final Runnable notifyRooms = new Runnable() {
        public void run() { if (listener != null) listener.onRooms(new ArrayList<Room>(rooms)); }
    };

    public static String gatewayIp(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            LinkProperties lp = cm.getLinkProperties(cm.getActiveNetwork());
            if (lp != null) {
                for (RouteInfo r : lp.getRoutes()) {
                    if (r.isDefaultRoute() && r.getGateway() != null) {
                        String ip = r.getGateway().getHostAddress();
                        if (ip != null && ip.indexOf(':') < 0) return ip;
                    }
                }
            }
        } catch (Exception e) { Log.w(TAG, "gw " + e); }
        return null;
    }

    public void connect(final String ip) { connect(ip, false); }

    public void connect(final String ip, final boolean silent) {
        lastIp = ip;
        new Thread(new Runnable() {
            public void run() {
                try {
                    Socket s = new Socket();
                    s.connect(new InetSocketAddress(ip, HostEngine.CTRL_PORT), 4000);
                    s.setTcpNoDelay(true);
                    sock = s;
                    in = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
                    out = new PrintWriter(s.getOutputStream(), true);
                    JSONObject hello = new JSONObject();
                    hello.put("t", "hello");
                    hello.put("name", Build.MODEL == null ? "Phone" : Build.MODEL);
                    out.println(hello.toString());
                    String line = in.readLine();
                    if (line == null) throw new Exception("Host ne jawab nahi diya");
                    JSONObject w = new JSONObject(line);
                    if (!"welcome".equals(w.optString("t"))) throw new Exception("Galat jawab");
                    host = w.optString("host", "Host");
                    roomCode = w.optString("room", "");
                    title = w.optString("title", "song");
                    size = w.optLong("size", 0);
                    volume = w.optInt("vol", 100);
                    connected = true;
                    current = ClientEngine.this;
                    stopDiscovery();
                    acquireLocks();
                    ui.post(new Runnable() { public void run() { if (listener != null) listener.onConnected(); } });
                    measureClock();
                    String url = w.optString("url", "");
                    if (ip != null && ip.length() > 0) url = "http://" + ip + ":" + HostEngine.HTTP_PORT + "/song";
                    download(url);
                    out.println("{\"t\":\"ready\"}");
                    ready = true;
                    ui.post(new Runnable() { public void run() { if (listener != null) listener.onState(); } });
                    readLoop();
                } catch (Exception e) {
                    Log.w(TAG, "connect " + e);
                    final String msg = e.getMessage() == null ? "Connect nahi hua" : e.getMessage();
                    if (!silent) ui.post(new Runnable() { public void run() { if (listener != null) listener.onError(msg); } });
                    close("connect fail");
                    // Keep scanning so the Join screen is not left with an empty list and no retry.
                    if (listener != null && !connected) startDiscovery();
                }
            }
        }, "connect").start();
    }

    private void measureClock() throws Exception {
        bestRtt = Long.MAX_VALUE;
        for (int i = 0; i < 9; i++) {
            long c0 = SystemClock.elapsedRealtime();
            JSONObject p = new JSONObject();
            p.put("t", "ping");
            p.put("id", i);
            out.println(p.toString());
            String line = in.readLine();
            long c1 = SystemClock.elapsedRealtime();
            if (line == null) break;
            JSONObject r = new JSONObject(line);
            if (!"pong".equals(r.optString("t"))) continue;
            long h = r.optLong("h");
            long rtt = c1 - c0;
            if (rtt < bestRtt) {
                bestRtt = rtt;
                offset = h - (c0 + c1) / 2;
            }
            Thread.sleep(50);
        }
        offsetMs = (int) offset;
        rttMs = (int) Math.max(0, bestRtt);
        try {
            JSONObject o = new JSONObject();
            o.put("t", "rtt");
            o.put("ms", rttMs);
            out.println(o.toString());
        } catch (Exception ignored) { }
        ui.post(new Runnable() { public void run() { if (listener != null) listener.onInfo(); } });
    }

    private void download(String url) throws Exception {
        localFile = new File(ctx.getCacheDir(), "soundsync_song.dat");
        if (localFile.exists()) localFile.delete();
        java.net.URL u = new java.net.URL(url);
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) u.openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(20000);
        c.connect();
        if (c.getResponseCode() != 200) throw new Exception("Song download fail " + c.getResponseCode());
        long total = c.getContentLength();
        InputStream is = c.getInputStream();
        FileOutputStream fos = new FileOutputStream(localFile);
        byte[] buf = new byte[64 * 1024];
        long got = 0;
        int n;
        int lastPct = -1;
        while ((n = is.read(buf)) > 0) {
            fos.write(buf, 0, n);
            got += n;
            if (total > 0) {
                final int pct = (int) (got * 100 / total);
                if (pct != lastPct) {
                    lastPct = pct;
                    progressPct = pct;
                    ui.post(new Runnable() { public void run() { if (listener != null) listener.onProgress(pct); } });
                }
            }
        }
        fos.close();
        is.close();
        c.disconnect();
        progressPct = 100;
        preparePlayer();
    }

    private void preparePlayer() {
        try {
            mp = new MediaPlayer();
            mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
            mp.setDataSource(localFile.getAbsolutePath());
            mp.prepare();
            durationMs = mp.getDuration();
            mp.setVolume(volume / 100f, volume / 100f);
        } catch (Exception e) {
            Log.e(TAG, "prepare " + e);
        }
    }

    private void readLoop() {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                JSONObject o = new JSONObject(line);
                String t = o.optString("t");
                if ("play".equals(t)) {
                    schedule(o.optInt("pos", 0), o.optLong("startAt", 0));
                } else if ("pause".equals(t)) {
                    posAtStart = o.optInt("pos", currentPos());
                    playing = false;
                    play.removeCallbacksAndMessages(null);
                    try { if (mp != null && mp.isPlaying()) mp.pause(); } catch (Exception ignored) { }
                    ui.post(statePost);
                } else if ("seek".equals(t)) {
                    if (o.has("startAt") && o.optLong("startAt") > 0) schedule(o.optInt("pos", 0), o.optLong("startAt", 0));
                    else { posAtStart = o.optInt("pos", 0); try { mp.seekTo(posAtStart); } catch (Exception ignored) { } ui.post(statePost); }
                } else if ("sync".equals(t)) {
                    correct(o.optInt("pos", 0), o.optLong("sentAt", 0));
                } else if ("vol".equals(t)) {
                    volume = o.optInt("v", 100);
                    try { mp.setVolume(volume / 100f, volume / 100f); } catch (Exception ignored) { }
                } else if ("song".equals(t)) {
                    final String newTitle = o.optString("title", title);
                    final long newSize = o.optLong("size", size);
                    title = newTitle;
                    size = newSize;
                    SyncService.startClient(ctx, title);
                    ui.post(new Runnable() { public void run() { if (listener != null) listener.onInfo(); } });
                    new Thread(new Runnable() {
                        public void run() {
                            try {
                                playing = false;
                                play.removeCallbacksAndMessages(null);
                                if (mp != null) { mp.release(); mp = null; }
                                download("http://" + lastIp + ":" + HostEngine.HTTP_PORT + "/song");
                                ready = true;
                                out.println("{\"t\":\"state?\"}");
                                ui.post(new Runnable() { public void run() { if (listener != null) listener.onState(); } });
                            } catch (Exception e) { Log.w(TAG, "resong " + e); }
                        }
                    }, "resong").start();
                } else if ("stop".equals(t)) {
                    closedReason = o.optString("why", "Host ne session band kar diya");
                    break;
                } else if ("beep".equals(t)) {
                    long at = o.optLong("at", 0);
                    Tone.play(at - offset + nudgeMs);
                } else if ("nudge".equals(t)) {
                    nudgeMs = o.optInt("ms", 0);
                    if (playing && mp != null) {
                        int p = currentPos();
                        schedule(p, SystemClock.elapsedRealtime() + offset + 500);
                    }
                    ui.post(statePost);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "read " + e);
        }
        // Whatever ended the loop (host stop, host gone, network drop), this phone stops playing.
        String why = closedReason == null ? "Host se connection band ho gaya" : closedReason;
        close(why);
    }

    private void schedule(int pos, long hostStartAt) {
        if (mp == null) return;
        long localStart = hostStartAt - offset + nudgeMs;
        long delay = localStart - SystemClock.elapsedRealtime() - HostEngine.START_COMP_MS;
        posAtStart = pos;
        startAtLocal = localStart;
        playing = true;
        play.removeCallbacksAndMessages(null);
        try { mp.seekTo(pos); } catch (Exception ignored) { }
        play.postDelayed(new Runnable() {
            public void run() {
                try {
                    if (mp != null && !mp.isPlaying()) {
                        mp.setVolume(volume / 100f, volume / 100f);
                        mp.start();
                    }
                } catch (Exception e) { Log.w(TAG, "start " + e); }
            }
        }, Math.max(0, delay));
        ui.post(statePost);
    }

    private void correct(int hostPos, long sentAt) {
        if (!playing || mp == null || !mp.isPlaying()) return;
        long elapsed = SystemClock.elapsedRealtime() - (sentAt - offset);
        int expected = hostPos + (int) elapsed;
        int actual = mp.getCurrentPosition();
        int diff = expected - actual;
        if (Math.abs(diff) > 300) {
            try { mp.seekTo(expected); } catch (Exception ignored) { }
        }
    }

    private final Runnable statePost = new Runnable() {
        public void run() { if (listener != null) listener.onState(); }
    };

    public int currentPos() {
        if (!playing) return posAtStart;
        int p = posAtStart + (int) (SystemClock.elapsedRealtime() - startAtLocal);
        if (durationMs > 0 && p > durationMs) p = durationMs;
        return Math.max(0, p);
    }

    public int duration() { return durationMs; }

    public void setNudge(int ms) {
        nudgeMs = Math.max(-500, Math.min(500, ms));
        // Tell the host, so its phone list shows the real offset for this phone.
        try {
            JSONObject o = new JSONObject();
            o.put("t", "selfnudge");
            o.put("ms", nudgeMs);
            if (out != null) out.println(o.toString());
        } catch (Exception ignored) { }
        ui.post(statePost);
    }

    /** Play / pause asked for on this phone; the host does it for everybody. */
    public void toggle() {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "cmd");
            o.put("a", "toggle");
            if (out != null) out.println(o.toString());
        } catch (Exception ignored) { }
    }

    public boolean isConnected() { return connected; }

    /** Stop this phone's music right now. */
    public void stopLocal() {
        playing = false;
        play.removeCallbacksAndMessages(null);
        try {
            if (mp != null) {
                if (mp.isPlaying()) mp.pause();
                mp.release();
                mp = null;
            }
        } catch (Exception ignored) { }
        ui.post(statePost);
    }

    private void acquireLocks() {
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SoundSync:client");
            wake.acquire();
        } catch (Exception ignored) { }
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "SoundSync:clientwifi");
            wifiLock.acquire();
        } catch (Exception ignored) { }
    }

    public void close(String reason) {
        boolean wasConnected = connected;
        connected = false;
        discovering = false;
        play.removeCallbacksAndMessages(null);
        stopLocal();
        try { if (out != null) out.println("{\"t\":\"bye\"}"); } catch (Exception ignored) { }
        try { if (sock != null) sock.close(); } catch (Exception ignored) { }
        try { if (wake != null && wake.isHeld()) wake.release(); } catch (Exception ignored) { }
        try { if (wifiLock != null && wifiLock.isHeld()) wifiLock.release(); } catch (Exception ignored) { }
        ready = false;
        playing = false;
        if (current == this) current = null;
        // The "Band karo" notification belongs to this join; take it away with it.
        SyncService.stop(ctx);
        final String why = reason == null ? "Join band ho gaya" : reason;
        if (wasConnected) {
            ui.post(new Runnable() { public void run() { if (listener != null) listener.onClosed(why); } });
        }
    }
}
