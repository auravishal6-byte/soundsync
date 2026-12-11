package com.vishal.soundsync;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity implements HostEngine.Listener, ClientEngine.Listener {

    static final int REQ_PICK = 41;
    static final int HOME = 0, HOST = 1, JOIN = 2, PLAYER = 3, CLIENT_PLAYER = 4;

    FrameLayout root;
    ScrollView scroll;
    LinearLayout content;
    Handler ui = new Handler(Looper.getMainLooper());

    HostEngine host;
    ClientEngine client;
    int screen = HOME;

    SeekBar bar;
    TextView timeNow, timeEnd, statusLine;
    Ui.PlayView playBtn;
    boolean dragging = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        root = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF101635, 0xFF080B18, 0xFF05060D});
        root.setBackground(bg);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        content = Ui.col(this);
        scroll.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        applyInsets();
        showHome();
        startTicker();
        if (Build.VERSION.SDK_INT >= 33) {
            try { requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7); } catch (Exception ignored) { }
        }
    }

    void applyInsets() {
        ui.post(new Runnable() {
            public void run() {
                int top = 0, bottom = 0;
                if (Build.VERSION.SDK_INT >= 23) {
                    WindowInsets wi = root.getRootWindowInsets();
                    if (wi != null) {
                        top = wi.getSystemWindowInsetTop();
                        bottom = wi.getSystemWindowInsetBottom();
                    }
                }
                content.setPadding(Ui.dp(MainActivity.this, 20), top + Ui.dp(MainActivity.this, 8),
                        Ui.dp(MainActivity.this, 20), bottom + Ui.dp(MainActivity.this, 20));
            }
        });
    }

    void setScreen(int s, View v) {
        screen = s;
        content.removeAllViews();
        content.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.scrollTo(0, 0);
    }

    TextView label(String s) {
        TextView t = Ui.tv(this, s.toUpperCase(Locale.US), 10.5f, 0xFF7C86A8, true);
        return t;
    }

    TextView tiny(String s) {
        TextView t = Ui.tv(this, s, 10.5f, Ui.DIM, true);
        t.setLetterSpacing(0.12f);
        return t;
    }

    TextView title(String s, float sp) {
        return Ui.tv(this, s, sp, Ui.WHITE, true);
    }

    TextView body(String s, float sp) {
        return Ui.tv(this, s, sp, Ui.MUTED, false);
    }

    LinearLayout cardBox(float radius) {
        LinearLayout l = Ui.card(this, radius);
        Ui.pad(l, this, 16, 16, 16, 16);
        return l;
    }

    LinearLayout.LayoutParams full(int heightDp) {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                heightDp <= 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : Ui.dp(this, heightDp));
    }

    View primaryButton(String text, View.OnClickListener c) {
        TextView t = Ui.tv(this, text, 14f, Ui.GOLD_DARK, true);
        t.setGravity(Gravity.CENTER);
        t.setLetterSpacing(0.04f);
        t.setBackground(Ui.gradient(Ui.GOLD, 0xFFF0B154, this, 18));
        Ui.pad(t, this, 16, 18, 16, 18);
        t.setOnClickListener(c);
        return t;
    }

    View ghostButton(String text, View.OnClickListener c) {
        TextView t = Ui.tv(this, text, 13f, Ui.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(0x1AFFFFFF, 0x33FFFFFF, this, 14));
        Ui.pad(t, this, 14, 12, 14, 12);
        t.setOnClickListener(c);
        return t;
    }

    LinearLayout rowBack(String titleText, View.OnClickListener c) {
        LinearLayout r = Ui.row(this);
        FrameLayout back = new FrameLayout(this);
        back.setBackground(Ui.round(0x1AFFFFFF, 0x33FFFFFF, this, 13));
        Ui.Chevron ch = new Ui.Chevron(this);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18), Gravity.CENTER);
        back.addView(ch, clp);
        back.setOnClickListener(c);
        r.addView(back, new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38)));
        TextView t = title(titleText, 18f);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.leftMargin = Ui.dp(this, 12);
        r.addView(t, tp);
        return r;
    }

    LinearLayout.LayoutParams marginTop(int dp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Ui.dp(this, dp);
        return p;
    }

    String fmt(int ms) {
        if (ms < 0) ms = 0;
        int s = ms / 1000;
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    String mb(long bytes) {
        if (bytes <= 0) return "";
        return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
    }
    // ---------- HOME ----------
    void showHome() {
        LinearLayout v = Ui.col(this);

        LinearLayout brand = Ui.row(this);
        TextView logo = Ui.tv(this, "\u266A  SoundSync", 16f, Ui.WHITE, true);
        brand.addView(logo);
        TextView ver = Ui.tv(this, "v1.0", 10.5f, Ui.MUTED, true);
        ver.setBackground(Ui.round(0x14FFFFFF, 0x33FFFFFF, this, 20));
        Ui.pad(ver, this, 10, 5, 10, 5);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vp.leftMargin = 0;
        LinearLayout.LayoutParams lpVer = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brand.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        brand.addView(ver, lpVer);
        v.addView(brand, full(0));

        LinearLayout hero = Ui.col(this);
        TextView h1 = Ui.tv(this, "Ek phone se", 36f, Ui.WHITE, true);
        h1.setLetterSpacing(-0.02f);
        TextView h2 = Ui.tv(this, "sabhi phones pe", 36f, Ui.GOLD, true);
        h2.setLetterSpacing(-0.02f);
        hero.addView(h1, marginTop(26));
        hero.addView(h2, marginTop(2));
        TextView sub = body("Song chalao, baaki sabhi phones pe bhi wahi gaana, ek saath.", 13.5f);
        sub.setLineSpacing(Ui.dp(this, 3), 1f);
        hero.addView(sub, marginTop(10));
        v.addView(hero, full(0));

        LinearLayout hostCard = roleCard("\u25B6", "Host bano", "Is phone se music bajao", "HOST", Ui.GOLD, 0x2EF7C86B);
        hostCard.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { pickSong(); }
        });
        v.addView(hostCard, marginTop(26));

        LinearLayout joinCard = roleCard("+", "Join karo", "Doosre phone se host se judo", "JOIN", Ui.TEAL, 0x2E7DE3D0);
        joinCard.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { showJoin(); }
        });
        v.addView(joinCard, marginTop(12));

        LinearLayout steps = cardBox(20);
        steps.addView(tiny("KAISE CHALTA HAI"));
        steps.addView(stepRow("1", "Host phone pe song chuno", "Files se koi bhi mp3"), marginTop(12));
        steps.addView(stepRow("2", "Baaki phones Join karein", "Room list me dikhega, ya IP daal do"), marginTop(10));
        steps.addView(stepRow("3", "Play dabao", "Sabhi phones pe gaana ek saath"), marginTop(10));
        v.addView(steps, marginTop(22));

        TextView foot = Ui.tv(this, "MADE BY VISHAL", 10.5f, 0xD9F7C86B, true);
        foot.setLetterSpacing(0.18f);
        foot.setGravity(Gravity.CENTER);
        v.addView(foot, marginTop(26));

        TextView hint = Ui.tv(this, "Same WiFi ya hotspot pe, internet ki zaroorat nahi", 10.5f, Ui.DIM, false);
        hint.setGravity(Gravity.CENTER);
        v.addView(hint, marginTop(8));

        setScreen(HOME, v);
    }

    LinearLayout roleCard(String icon, String title, String sub, String tag, int accent, int accentBg) {
        LinearLayout c = Ui.card(this, 22);
        Ui.pad(c, this, 16, 18, 16, 18);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        TextView ic = Ui.tv(this, icon, 18f, accent, true);
        ic.setGravity(Gravity.CENTER);
        ic.setBackground(Ui.round(accentBg, 0x33FFFFFF, this, 15));
        c.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 50), Ui.dp(this, 50)));
        LinearLayout mid = Ui.col(this);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        mp.leftMargin = Ui.dp(this, 14);
        mid.addView(title(title, 16.5f));
        mid.addView(body(sub, 12f), marginTop(3));
        c.addView(mid, mp);
        TextView tg = Ui.tv(this, tag, 10f, accent, true);
        tg.setLetterSpacing(0.12f);
        tg.setBackground(Ui.round(accentBg, 0, this, 9));
        Ui.pad(tg, this, 9, 6, 9, 6);
        c.addView(tg);
        return c;
    }

    LinearLayout stepRow(String n, String t, String s) {
        LinearLayout r = Ui.row(this);
        r.setGravity(Gravity.TOP);
        TextView num = Ui.tv(this, n, 10.5f, Ui.GOLD, true);
        num.setGravity(Gravity.CENTER);
        num.setBackground(Ui.round(0x1FF7C86B, 0x3DF7C86B, this, 7));
        r.addView(num, new LinearLayout.LayoutParams(Ui.dp(this, 21), Ui.dp(this, 21)));
        LinearLayout mid = Ui.col(this);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        mp.leftMargin = Ui.dp(this, 11);
        mid.addView(title(t, 12.5f));
        mid.addView(body(s, 10.5f), marginTop(2));
        r.addView(mid, mp);
        return r;
    }

    // ---------- HOST ----------
    void pickSong() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivityForResult(i, REQ_PICK); }
        catch (Exception e) { toast("Files app nahi mila"); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) { }
        if (host != null) host.stop();
        host = new HostEngine(this);
        host.setListener(this);
        host.start(u);
        SyncService.start(this, "Host chal raha hai");
        showHost();
    }

    void toast(String s) {
        try { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); } catch (Exception ignored) { }
    }
    void showHost() {
        if (host == null) { showHome(); return; }
        LinearLayout v = Ui.col(this);
        LinearLayout top = rowBack("Host", new View.OnClickListener() {
            public void onClick(View x) { confirmExit(); }
        });
        TextView pill = Ui.tv(this, "\u25CF  Room " + host.room, 10.5f, Ui.GOLD, true);
        pill.setBackground(Ui.round(0x1AF7C86B, 0x4DF7C86B, this, 20));
        Ui.pad(pill, this, 11, 6, 11, 6);
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        top.addView(pill);
        v.addView(top, full(0));

        v.addView(tiny("SONG"), marginTop(22));
        LinearLayout song = Ui.card(this, 20);
        Ui.pad(song, this, 15, 15, 15, 15);
        song.setOrientation(LinearLayout.HORIZONTAL);
        song.setGravity(Gravity.CENTER_VERTICAL);
        TextView art = Ui.tv(this, "\u266A", 22f, Ui.GOLD_DARK, true);
        art.setGravity(Gravity.CENTER);
        art.setBackground(Ui.gradient(Ui.GOLD, 0xFFD97F2A, this, 14));
        song.addView(art, new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52)));
        LinearLayout mid = Ui.col(this);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        mp.leftMargin = Ui.dp(this, 13);
        mid.addView(title(host.title, 14f));
        String meta = fmt(host.duration()) + "  ·  " + mb(host.size);
        mid.addView(body(meta, 11.5f), marginTop(3));
        song.addView(mid, mp);
        TextView change = Ui.tv(this, "Badlo", 11.5f, Ui.GOLD, true);
        change.setBackground(Ui.round(0x1AF7C86B, 0x59F7C86B, this, 10));
        Ui.pad(change, this, 11, 7, 11, 7);
        change.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { pickSong(); }
        });
        song.addView(change);
        v.addView(song, marginTop(9));

        v.addView(tiny("JUDE HUE PHONES · " + host.devs.size()), marginTop(22));
        LinearLayout devCard = Ui.card(this, 20);
        Ui.pad(devCard, this, 15, 6, 15, 6);
        if (host.devs.isEmpty()) {
            TextView empty = body("Abhi koi phone nahi juda. Doosre phone pe Join dabao.", 12f);
            empty.setLineSpacing(Ui.dp(this, 3), 1f);
            Ui.pad(empty, this, 0, 12, 0, 12);
            devCard.addView(empty);
        } else {
            for (int i = 0; i < host.devs.size(); i++) {
                HostEngine.Dev d = host.devs.get(i);
                LinearLayout r = Ui.row(this);
                Ui.pad(r, this, 0, 12, 0, 12);
                TextView ic = Ui.tv(this, "\u25A2", 13f, 0xCCFFFFFF, true);
                ic.setGravity(Gravity.CENTER);
                ic.setBackground(Ui.round(0x14FFFFFF, 0x22FFFFFF, this, 11));
                r.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34)));
                LinearLayout mid2 = Ui.col(this);
                LinearLayout.LayoutParams mp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                mp2.leftMargin = Ui.dp(this, 11);
                mid2.addView(title(d.name, 13f));
                mid2.addView(body(d.ip + (d.ready ? "  ·  ready" : "  ·  song aa raha hai"), 10.5f), marginTop(2));
                r.addView(mid2, mp2);
                String lbl = d.pingMs >= 0 ? d.pingMs + " ms" : "…";
                TextView ms = Ui.tv(this, lbl, 10.5f, d.pingMs >= 0 ? Ui.GREEN : Ui.MUTED, true);
                ms.setBackground(Ui.round(0x1A4ADE80, 0, this, 8));
                Ui.pad(ms, this, 8, 5, 8, 5);
                r.addView(ms);
                devCard.addView(r);
                if (i < host.devs.size() - 1) devCard.addView(Ui.hline(this, 0x0DFFFFFF));
            }
        }
        v.addView(devCard, marginTop(9));

        LinearLayout code = Ui.card(this, 20);
        Ui.pad(code, this, 18, 16, 18, 16);
        code.setOrientation(LinearLayout.HORIZONTAL);
        code.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = Ui.col(this);
        TextView big = Ui.tv(this, host.room, 38f, Ui.GOLD, true);
        big.setLetterSpacing(0.12f);
        left.addView(big);
        TextView rc = tiny("ROOM CODE");
        left.addView(rc, marginTop(4));
        code.addView(left);
        TextView hint = body("Doosre phone pe SoundSync kholo aur Join dabao. Host apne aap mil jayega, kuch type nahi karna.", 11f);
        hint.setLineSpacing(Ui.dp(this, 3), 1f);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        hp.leftMargin = Ui.dp(this, 16);
        code.addView(hint, hp);
        v.addView(code, marginTop(20));

        LinearLayout hs = cardBox(18);
        hs.setBackground(Ui.round(0x0F7DE3D0, 0x297DE3D0, this, 18));
        hs.addView(tiny("HOTSPOT SE JODNA HAI"));
        hs.addView(stepRow("1", "Is phone pe hotspot on karo", "Settings → Hotspot. Internet ki zaroorat nahi"), marginTop(10));
        hs.addView(stepRow("2", "Baaki phones usse jodo", "Unke WiFi me is phone ka hotspot dikhega"), marginTop(8));
        hs.addView(stepRow("3", "Unme SoundSync kholo → Join", "Host khud list me aa jayega"), marginTop(8));
        v.addView(hs, marginTop(14));

        TextView ip = Ui.tv(this, "Host IP: " + host.myIp, 10.5f, Ui.DIM, false);
        ip.setGravity(Gravity.CENTER);
        v.addView(ip, marginTop(12));

        String btn = host.isPlaying() ? "PLAYER KHOLO" : "SABHI PHONES PE CHALAO";
        View go = primaryButton(btn, new View.OnClickListener() {
            public void onClick(View x) {
                if (!host.isPlaying()) host.play();
                showPlayer();
            }
        });
        v.addView(go, marginTop(16));
        TextView sub2 = Ui.tv(this, "Song sirf is phone se jayega, baaki phones pe copy nahi chahiye", 10.5f, Ui.DIM, false);
        sub2.setGravity(Gravity.CENTER);
        v.addView(sub2, marginTop(10));
        setScreen(HOST, v);
    }

    void confirmExit() {
        new AlertDialog.Builder(this)
                .setMessage("Host band kar dein? Jude hue phones kat jayenge.")
                .setPositiveButton("Band karo", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) { stopEverything(); showHome(); }
                })
                .setNegativeButton("Nahi", null)
                .show();
    }

    void stopEverything() {
        if (host != null) { host.stop(); host = null; }
        if (client != null) { client.close("user"); client = null; }
        SyncService.stop(this);
    }
    // ---------- PLAYER (host) ----------
    void showPlayer() {
        if (host == null) { showHome(); return; }
        LinearLayout v = Ui.col(this);
        LinearLayout top = Ui.row(this);
        FrameLayout down = new FrameLayout(this);
        down.setBackground(Ui.round(0x1AFFFFFF, 0x33FFFFFF, this, 13));
        Ui.Chevron ch = new Ui.Chevron(this);
        ch.down = true;
        down.addView(ch, new FrameLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18), Gravity.CENTER));
        down.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { showHost(); }
        });
        top.addView(down, new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38)));
        LinearLayout mid = Ui.col(this);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        mp.leftMargin = Ui.dp(this, 12);
        mid.addView(body("Host  ·  Room " + host.room, 12f));
        mid.addView(body(host.devs.size() + " phone jude hain", 10.5f), marginTop(2));
        top.addView(mid, mp);
        TextView live = Ui.tv(this, "\u25CF  LIVE", 10f, Ui.GREEN, true);
        live.setLetterSpacing(0.1f);
        live.setBackground(Ui.round(0x1A4ADE80, 0x384ADE80, this, 20));
        Ui.pad(live, this, 10, 6, 10, 6);
        top.addView(live);
        v.addView(top, full(0));

        FrameLayout cover = new FrameLayout(this);
        cover.setBackground(Ui.gradient(0xFF3B2F7A, 0xFF2A5D63, this, 28));
        TextView note = Ui.tv(this, "\u266A", 64f, 0xE6FFFFFF, true);
        note.setGravity(Gravity.CENTER);
        cover.addView(note, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(Ui.dp(this, 240), Ui.dp(this, 240));
        cp.topMargin = Ui.dp(this, 20);
        cp.gravity = Gravity.CENTER_HORIZONTAL;
        v.addView(cover, cp);

        TextView t = title(host.title, 20f);
        t.setGravity(Gravity.CENTER);
        v.addView(t, marginTop(20));
        TextView sub = body(fmt(host.duration()) + "  ·  " + host.devs.size() + " phones pe chal raha hai", 11.5f);
        sub.setGravity(Gravity.CENTER);
        v.addView(sub, marginTop(6));

        bar = new SeekBar(this);
        bar.setMax(Math.max(1, host.duration()));
        bar.setProgress(host.currentPos());
        bar.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser && timeNow != null) timeNow.setText(fmt(p));
            }
            public void onStartTrackingTouch(SeekBar s) { dragging = true; }
            public void onStopTrackingTouch(SeekBar s) {
                dragging = false;
                if (host != null) host.seekTo(s.getProgress());
            }
        });
        v.addView(bar, marginTop(12));

        LinearLayout times = Ui.row(this);
        timeNow = Ui.tv(this, fmt(host.currentPos()), 10.5f, Ui.MUTED, true);
        timeEnd = Ui.tv(this, fmt(host.duration()), 10.5f, Ui.MUTED, true);
        times.addView(timeNow);
        times.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        times.addView(timeEnd);
        v.addView(times);

        LinearLayout ctrl = Ui.row(this);
        ctrl.setGravity(Gravity.CENTER);
        playBtn = new Ui.PlayView(this);
        playBtn.playing = host.isPlaying();
        playBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                if (host == null) return;
                if (host.isPlaying()) host.pause(); else host.play();
            }
        });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(Ui.dp(this, 74), Ui.dp(this, 74));
        pp.topMargin = Ui.dp(this, 18);
        ctrl.addView(playBtn, pp);
        v.addView(ctrl);

        LinearLayout vol = Ui.row(this);
        vol.setGravity(Gravity.CENTER);
        TextView vm = Ui.tv(this, "\u2212", 16f, Ui.WHITE, true);
        vm.setGravity(Gravity.CENTER);
        vm.setBackground(Ui.round(0x1AFFFFFF, 0x33FFFFFF, this, 20));
        vm.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { if (host != null) host.setVolume(host.volume() - 10); }
        });
        TextView vt = Ui.tv(this, "Volume " + (host == null ? 100 : host.volume()) + "%", 11f, Ui.MUTED, true);
        vt.setGravity(Gravity.CENTER);
        TextView vp = Ui.tv(this, "+", 16f, Ui.WHITE, true);
        vp.setGravity(Gravity.CENTER);
        vp.setBackground(Ui.round(0x1AFFFFFF, 0x33FFFFFF, this, 20));
        vp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { if (host != null) host.setVolume(host.volume() + 10); }
        });
        LinearLayout.LayoutParams sm = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40));
        vol.addView(vm, sm);
        LinearLayout.LayoutParams vtp = new LinearLayout.LayoutParams(Ui.dp(this, 110), ViewGroup.LayoutParams.WRAP_CONTENT);
        vol.addView(vt, vtp);
        vol.addView(vp, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        v.addView(vol, marginTop(14));

        LinearLayout sync = cardBox(18);
        sync.addView(tiny("SABHI PHONES · SYNC"));
        if (host.devs.isEmpty()) {
            sync.addView(body("Koi phone juda nahi hai.", 11.5f), marginTop(10));
        } else {
            for (HostEngine.Dev d : host.devs) {
                LinearLayout r = Ui.row(this);
                Ui.pad(r, this, 0, 10, 0, 10);
                LinearLayout col = Ui.col(this);
                LinearLayout.LayoutParams cp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                col.addView(title(d.name, 12.5f));
                String st = d.ready ? "juda hua  ·  " + (d.pingMs >= 0 ? d.pingMs + " ms" : "…") : "song aa raha hai…";
                col.addView(body(st, 10f), marginTop(2));
                r.addView(col, cp2);
                final HostEngine.Dev dd = d;
                TextView minus = Ui.tv(this, "\u2212", 13f, Ui.WHITE, true);
                minus.setGravity(Gravity.CENTER);
                minus.setBackground(Ui.round(0x14FFFFFF, 0x22FFFFFF, this, 9));
                minus.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) { host.setNudge(dd, dd.nudgeMs - 20); }
                });
                TextView val = Ui.tv(this, (d.nudgeMs == 0 ? "0" : (d.nudgeMs > 0 ? "+" + d.nudgeMs : "" + d.nudgeMs)) + " ms", 10.5f, Ui.MUTED, true);
                val.setGravity(Gravity.CENTER);
                TextView plus = Ui.tv(this, "+", 13f, Ui.WHITE, true);
                plus.setGravity(Gravity.CENTER);
                plus.setBackground(Ui.round(0x14FFFFFF, 0x22FFFFFF, this, 9));
                plus.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) { host.setNudge(dd, dd.nudgeMs + 20); }
                });
                r.addView(minus, new LinearLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28)));
                r.addView(val, new LinearLayout.LayoutParams(Ui.dp(this, 52), ViewGroup.LayoutParams.WRAP_CONTENT));
                r.addView(plus, new LinearLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28)));
                sync.addView(r);
            }
        }
        v.addView(sync, marginTop(18));

        TextView foot = Ui.tv(this, "MADE BY VISHAL", 10f, 0xD9F7C86B, true);
        foot.setLetterSpacing(0.18f);
        foot.setGravity(Gravity.CENTER);
        v.addView(foot, marginTop(18));
        setScreen(PLAYER, v);
    }
    // ---------- JOIN ----------
    void showJoin() {
        if (client == null) {
            client = new ClientEngine(this);
            client.setListener(this);
            client.startDiscovery();
            final ClientEngine c0 = client;
            ui.postDelayed(new Runnable() {
                public void run() {
                    if (c0 != client || client == null) return;
                    String gw = ClientEngine.gatewayIp(MainActivity.this);
                    if (gw != null) c0.connect(gw, true);
                }
            }, 2200);
        }
        LinearLayout v = Ui.col(this);
        LinearLayout top = rowBack("Join", new View.OnClickListener() {
            public void onClick(View x) {
                if (client != null) { client.close("back"); client = null; }
                showHome();
            }
        });
        TextView scan = Ui.tv(this, "\u25CC  Dhoond raha hai", 10.5f, Ui.TEAL, true);
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        top.addView(scan);
        v.addView(top, full(0));

        v.addView(tiny("AAS PAAS KE ROOMS"), marginTop(22));
        if (client.rooms.isEmpty()) {
            LinearLayout wait = cardBox(18);
            wait.addView(body("Host ka phone dhoond raha hoon…\nHost wale phone pe SoundSync khula rakho.", 12f));
            v.addView(wait, marginTop(10));
        } else {
            for (final ClientEngine.Room r : client.rooms) {
                LinearLayout c = Ui.card(this, 20);
                Ui.pad(c, this, 14, 14, 14, 14);
                c.setOrientation(LinearLayout.HORIZONTAL);
                c.setGravity(Gravity.CENTER_VERTICAL);
                c.setBackground(Ui.round(0x1AF7C86B, 0x61F7C86B, this, 20));
                TextView ic = Ui.tv(this, "\u266A", 16f, Ui.GOLD, true);
                ic.setGravity(Gravity.CENTER);
                ic.setBackground(Ui.round(0x1FF7C86B, 0x33FFFFFF, this, 13));
                c.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
                LinearLayout mid = Ui.col(this);
                LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                mp.leftMargin = Ui.dp(this, 12);
                mid.addView(title(r.name, 13.5f));
                mid.addView(body("Room " + r.room + "  ·  " + r.devs + " jude  ·  " + r.ip, 10.5f), marginTop(3));
                c.addView(mid, mp);
                TextView jb = Ui.tv(this, "JOIN", 11.5f, Ui.GOLD_DARK, true);
                jb.setBackground(Ui.gradient(Ui.GOLD, 0xFFF5D18A, this, 11));
                Ui.pad(jb, this, 15, 9, 15, 9);
                jb.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) { joinAt(r.ip); }
                });
                c.addView(jb);
                v.addView(c, marginTop(10));
            }
        }

        TextView manual = Ui.tv(this, "Room nahi mila?  IP se jodo", 11.5f, Ui.GOLD, true);
        manual.setGravity(Gravity.CENTER);
        v.addView(manual, marginTop(18));
        manual.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { askIp(); }
        });

        LinearLayout after = cardBox(20);
        after.addView(tiny("JUDNE KE BAAD"));
        after.addView(stepRow("\u2713", "Gaana apne aap is phone pe bajega", "Host jab play dabaye, sabhi pe ek saath"), marginTop(12));
        after.addView(stepRow("\u2713", "Host pause kare to yahan bhi ruk jayega", "Ek hi remote se sab phones chalte hain"), marginTop(10));
        after.addView(stepRow("\u2713", "Awaaz is phone ke speaker pe", "Jitne phones, utni jagah music"), marginTop(10));
        v.addView(after, marginTop(20));

        TextView note = body("Yaad rakho: jis phone pe hotspot on hai wahi Host banega. Baaki phones usi hotspot se jude hone chahiye. Internet ki zaroorat nahi.", 11f);
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        note.setBackground(Ui.round(0x0F7DE3D0, 0x297DE3D0, this, 16));
        Ui.pad(note, this, 14, 12, 14, 12);
        v.addView(note, marginTop(12));

        TextView foot = Ui.tv(this, "MADE BY VISHAL", 10f, 0xD9F7C86B, true);
        foot.setLetterSpacing(0.18f);
        foot.setGravity(Gravity.CENTER);
        v.addView(foot, marginTop(20));
        setScreen(JOIN, v);
    }

    void joinAt(final String ip) {
        if (client == null) { showJoin(); return; }
        toast("Jod raha hoon: " + ip);
        client.connect(ip);
    }

    void askIp() {
        final EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setHint("jaise 192.168.43.1");
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(0xFF6B7189);
        new AlertDialog.Builder(this)
                .setTitle("Host ka IP")
                .setMessage("Host wale phone ki screen pe IP dikhta hai.")
                .setView(e)
                .setPositiveButton("Jodo", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        String ip = e.getText().toString().trim();
                        if (!ip.isEmpty()) joinAt(ip);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------- CLIENT PLAYER ----------
    void showClientPlayer() {
        if (client == null) { showHome(); return; }
        LinearLayout v = Ui.col(this);
        LinearLayout top = Ui.row(this);
        FrameLayout down = new FrameLayout(this);
        down.setBackground(Ui.round(0x1AFFFFFF, 0x33FFFFFF, this, 13));
        Ui.Chevron ch = new Ui.Chevron(this);
        ch.down = true;
        down.addView(ch, new FrameLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18), Gravity.CENTER));
        down.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                if (client != null) { client.close("back"); client = null; }
                showHome();
            }
        });
        top.addView(down, new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38)));
        LinearLayout mid = Ui.col(this);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        mp.leftMargin = Ui.dp(this, 12);
        mid.addView(body("Host: " + client.host, 12f));
        mid.addView(body("Room " + client.roomCode, 10.5f), marginTop(2));
        top.addView(mid, mp);
        TextView syncPill = Ui.tv(this, "SYNC " + Math.abs(client.offsetMs) + " ms", 9.5f, Ui.GREEN, true);
        syncPill.setLetterSpacing(0.1f);
        syncPill.setBackground(Ui.round(0x1A4ADE80, 0x384ADE80, this, 20));
        Ui.pad(syncPill, this, 9, 6, 9, 6);
        top.addView(syncPill);
        v.addView(top, full(0));

        FrameLayout cover = new FrameLayout(this);
        cover.setBackground(Ui.gradient(0xFF3B2F7A, 0xFF2A5D63, this, 28));
        TextView note = Ui.tv(this, "\u266A", 64f, 0xE6FFFFFF, true);
        note.setGravity(Gravity.CENTER);
        cover.addView(note, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(Ui.dp(this, 220), Ui.dp(this, 220));
        cp.topMargin = Ui.dp(this, 24);
        cp.gravity = Gravity.CENTER_HORIZONTAL;
        v.addView(cover, cp);

        TextView t = title(client.title, 19f);
        t.setGravity(Gravity.CENTER);
        v.addView(t, marginTop(18));
        statusLine = body(client.playing ? "Sabhi phones pe ek saath chal raha hai" : "Host ke play karne ka intezaar…", 11.5f);
        statusLine.setGravity(Gravity.CENTER);
        v.addView(statusLine, marginTop(6));

        bar = new SeekBar(this);
        bar.setMax(Math.max(1, client.duration()));
        bar.setProgress(client.currentPos());
        bar.setEnabled(false);
        bar.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        v.addView(bar, marginTop(12));
        LinearLayout times = Ui.row(this);
        timeNow = Ui.tv(this, fmt(client.currentPos()), 10.5f, Ui.MUTED, true);
        timeEnd = Ui.tv(this, fmt(client.duration()), 10.5f, Ui.MUTED, true);
        times.addView(timeNow);
        times.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        times.addView(timeEnd);
        v.addView(times);

        LinearLayout ctrl = Ui.row(this);
        ctrl.setGravity(Gravity.CENTER);
        playBtn = new Ui.PlayView(this);
        playBtn.playing = client.playing;
        playBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { toast("Play/pause host ke phone se hota hai"); }
        });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(Ui.dp(this, 66), Ui.dp(this, 66));
        pp.topMargin = Ui.dp(this, 16);
        ctrl.addView(playBtn, pp);
        v.addView(ctrl);

        LinearLayout nudgeCard = cardBox(18);
        nudgeCard.addView(tiny("AWAAZ THODA AAGE / PEECHE"));
        nudgeCard.addView(body("Agar is phone ki awaaz thodi der se aaye to yahan se adjust karo.", 10.5f), marginTop(6));
        LinearLayout nr = Ui.row(this);
        nr.setGravity(Gravity.CENTER);
        TextView minus = Ui.tv(this, "\u2212", 16f, Ui.WHITE, true);
        minus.setGravity(Gravity.CENTER);
        minus.setBackground(Ui.round(0x1AFFFFFF, 0x33FFFFFF, this, 12));
        minus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { if (client != null) { client.setNudge(client.nudgeMs - 20); showClientPlayer(); } }
        });
        TextView val = Ui.tv(this, (client.nudgeMs > 0 ? "+" : "") + client.nudgeMs + " ms", 12f, Ui.GOLD, true);
        val.setGravity(Gravity.CENTER);
        TextView plus = Ui.tv(this, "+", 16f, Ui.WHITE, true);
        plus.setGravity(Gravity.CENTER);
        plus.setBackground(Ui.round(0x1AFFFFFF, 0x33FFFFFF, this, 12));
        plus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { if (client != null) { client.setNudge(client.nudgeMs + 20); showClientPlayer(); } }
        });
        nr.addView(minus, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        nr.addView(val, new LinearLayout.LayoutParams(Ui.dp(this, 90), ViewGroup.LayoutParams.WRAP_CONTENT));
        nr.addView(plus, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        nudgeCard.addView(nr, marginTop(10));
        v.addView(nudgeCard, marginTop(18));

        TextView foot = Ui.tv(this, "MADE BY VISHAL", 10f, 0xD9F7C86B, true);
        foot.setLetterSpacing(0.18f);
        foot.setGravity(Gravity.CENTER);
        v.addView(foot, marginTop(18));
        setScreen(CLIENT_PLAYER, v);
    }

    // ---------- ticker ----------
    void startTicker() {
        ui.postDelayed(new Runnable() {
            public void run() {
                try { tick(); } catch (Exception ignored) { }
                ui.postDelayed(this, 500);
            }
        }, 500);
    }

    void tick() {
        if (screen == PLAYER && host != null) {
            if (!dragging && bar != null) {
                bar.setMax(Math.max(1, host.duration()));
                bar.setProgress(host.currentPos());
                timeNow.setText(fmt(host.currentPos()));
                timeEnd.setText(fmt(host.duration()));
            }
            if (playBtn != null) { playBtn.playing = host.isPlaying(); playBtn.invalidate(); }
        } else if (screen == CLIENT_PLAYER && client != null) {
            if (bar != null) {
                bar.setMax(Math.max(1, client.duration()));
                bar.setProgress(client.currentPos());
                timeNow.setText(fmt(client.currentPos()));
                timeEnd.setText(fmt(client.duration()));
            }
            if (playBtn != null) { playBtn.playing = client.playing; playBtn.invalidate(); }
            if (statusLine != null) statusLine.setText(client.playing ? "Sabhi phones pe ek saath chal raha hai" : "Host ke play karne ka intezaar…");
        }
    }

    // ---------- engine callbacks ----------
    public void onDevices() {
        if (screen == HOST) showHost();
        else if (screen == PLAYER) showPlayer();
    }

    public void onPlayState() {
        if (screen == PLAYER) showPlayer();
        else if (screen == HOST) showHost();
    }

    public void onError(String msg) {
        toast(msg);
    }

    public void onRooms(List<ClientEngine.Room> rooms) {
        if (screen == JOIN) showJoin();
    }

    public void onConnected() {
        SyncService.start(this, "Host se jud gaya");
        showClientPlayer();
    }

    public void onInfo() {
        if (screen == CLIENT_PLAYER) showClientPlayer();
    }

    public void onState() {
        if (screen == CLIENT_PLAYER) showClientPlayer();
    }

    public void onProgress(int pct) {
        if (screen == CLIENT_PLAYER && statusLine != null) statusLine.setText("Song aa raha hai… " + pct + "%");
    }

    public void onClosed(String reason) {
        toast(reason);
        client = null;
        showHome();
    }

    @Override public void onBackPressed() {
        if (screen == HOME) { super.onBackPressed(); return; }
        if (screen == HOST) { confirmExit(); return; }
        if (screen == PLAYER) { showHost(); return; }
        if (client != null) { client.close("back"); client = null; }
        showHome();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        try { if (host != null) host.stop(); } catch (Exception ignored) { }
        try { if (client != null) client.close("destroy"); } catch (Exception ignored) { }
    }
}
