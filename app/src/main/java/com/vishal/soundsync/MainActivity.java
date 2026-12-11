package com.vishal.soundsync;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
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

    TextView timeNow, timeEnd, statusLine;
    SeekBar bar;
    Ui.RingPlay playBtn;
    boolean dragging = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        root = new FrameLayout(this);
        Drawable bg = getResources().getDrawable(R.drawable.bg);
        root.setBackground(bg);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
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
                content.setPadding(Ui.dp(MainActivity.this, 12), top + Ui.dp(MainActivity.this, 2),
                        Ui.dp(MainActivity.this, 12), bottom + Ui.dp(MainActivity.this, 12));
            }
        });
    }

    void setScreen(int s, View v) {
        screen = s;
        content.removeAllViews();
        LinearLayout shell = Ui.shell(this);
        Ui.pad(shell, this, 16, 16, 16, 14);
        shell.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        content.addView(shell, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scroll.scrollTo(0, 0);
        v.setAlpha(0f);
        v.setTranslationY(Ui.dp(this, 14));
        v.animate().alpha(1f).translationY(0f).setDuration(190)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    TextView tiny(String s) {
        TextView t = Ui.tv(this, s.toUpperCase(Locale.US), 10f, Ui.DIM, true);
        t.setLetterSpacing(0.14f);
        return t;
    }

    TextView title(String s, float sp) {
        return Ui.tv(this, s, sp, Ui.TEXT, true);
    }

    TextView body(String s, float sp) {
        return Ui.tv(this, s, sp, Ui.MUTED, false);
    }

    LinearLayout glassCard(int glow) {
        LinearLayout l = Ui.glass(this, 24, glow);
        Ui.pad(l, this, 16, 15, 16, 15);
        return l;
    }

    View flex() {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, 0, 1f));
        return v;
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

    View iconBtn(int glyphRes, int sizeDp, boolean down, View.OnClickListener c) {
        FrameLayout f = Ui.iconButton(this, sizeDp);
        Ui.Chevron ch = new Ui.Chevron(this);
        ch.down = down;
        ch.color = 0xFF4A4E60;
        f.addView(ch, new FrameLayout.LayoutParams(Ui.dp(this, 17), Ui.dp(this, 17), Gravity.CENTER));
        f.setOnClickListener(c);
        Ui.pressable(f);
        return f;
    }

    /** Full-width gradient pill button with a leading icon circle. */
    View bigPill(String label, int from, int to, int textColor, int glowColor, String icon, View.OnClickListener c) {
        LinearLayout l = Ui.row(this);
        l.setBackground(Ui.gloss(this, from, to, 28));
        Ui.glow(l, this, glowColor, 16);
        Ui.pad(l, this, 8, 9, 14, 9);
        TextView ic = Ui.tv(this, icon, 14f, textColor, true);
        ic.setGravity(Gravity.CENTER);
        ic.setBackground(Ui.round(0x38FFFFFF, 0x59FFFFFF, this, 20));
        l.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));
        TextView t = Ui.tv(this, label, 14.5f, textColor, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tp.leftMargin = Ui.dp(this, 12);
        l.addView(t, tp);
        TextView ch = Ui.tv(this, "\u203A", 18f, textColor, true);
        ch.setGravity(Gravity.CENTER);
        ch.setBackground(Ui.round(0x38FFFFFF, 0x59FFFFFF, this, 20));
        l.addView(ch, new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30)));
        l.setOnClickListener(c);
        Ui.pressable(l);
        return l;
    }

    LinearLayout stepRow(String n, String t, String s, int accent) {
        LinearLayout r = Ui.row(this);
        r.setGravity(Gravity.TOP);
        TextView num = Ui.tv(this, n, 10.5f, accent, true);
        num.setGravity(Gravity.CENTER);
        num.setBackground(Ui.round(0xE6FFFFFF, 0xF2FFFFFF, this, 8));
        Ui.glow(num, this, 0x33A46BFF, 4);
        r.addView(num, new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
        LinearLayout mid = Ui.col(this);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        mp.leftMargin = Ui.dp(this, 11);
        mid.addView(title(t, 12.5f));
        mid.addView(body(s, 10.5f), marginTop(2));
        r.addView(mid, mp);
        return r;
    }

    void toast(String s) {
        try { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); } catch (Exception ignored) { }
    }
    // ---------- HOME ----------
    void showHome() {
        LinearLayout v = Ui.col(this);

        LinearLayout head = Ui.row(this);
        LinearLayout brand = Ui.row(this);
        TextView nm = Ui.tv(this, "SoundSync", 19f, Ui.TEXT, true);
        brand.addView(nm);
        TextView sp = Ui.tv(this, " \u2726", 15f, Ui.VIOLET_LIGHT, true);
        brand.addView(sp);
        head.addView(brand);
        head.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        head.addView(iconBtn(0, 40, false, new View.OnClickListener() {
            public void onClick(View x) { showInfo(); }
        }));
        v.addView(head, marginTop(4));

        TextView h1 = Ui.tv(this, "Ek phone se\nsabhi phones pe", 30f, Ui.TEXT, true);
        h1.setLineSpacing(Ui.dp(this, 2), 1f);
        v.addView(h1, marginTop(20));
        TextView sub = body("Song chalao, baaki sabhi phones pe bhi wahi gaana, ek saath.", 13f);
        sub.setLineSpacing(Ui.dp(this, 4), 1f);
        v.addView(sub, marginTop(8));

        View hostBtn = bigPill("Host bano", 0xFF9B7CFF, 0xFF6A4BFF, Ui.WHITE, 0x809B7CFF, "\u25B6", new View.OnClickListener() {
            public void onClick(View x) { pickSong(); }
        });
        v.addView(hostBtn, marginTop(22));
        View joinBtn = bigPill("Join karo", 0xFF7FF0DC, 0xFF3DC8B8, Ui.WHITE, 0x805EEAD4, "+", new View.OnClickListener() {
            public void onClick(View x) { showJoin(); }
        });
        v.addView(joinBtn, marginTop(12));

        LinearLayout steps = glassCard(0x33A46BFF);
        steps.addView(tiny("Kaise chalta hai"));
        steps.addView(stepRow("1", "Host phone pe song chuno", "Files se koi bhi mp3", Ui.VIOLET), marginTop(10));
        steps.addView(stepRow("2", "Baaki phones Join karein", "Host khud list me aa jayega", Ui.VIOLET), marginTop(8));
        steps.addView(stepRow("3", "Play dabao", "Sabhi phones pe gaana ek saath", Ui.VIOLET), marginTop(8));
        v.addView(steps, marginTop(20));

        LinearLayout tip = glassCard(0x3335C7AE);
        tip.setOrientation(LinearLayout.HORIZONTAL);
        tip.setGravity(Gravity.CENTER_VERTICAL);
        TextView ti = Ui.tv(this, "\u266A", 15f, Ui.VIOLET, true);
        ti.setGravity(Gravity.CENTER);
        ti.setBackground(Ui.round(0x2E6E3BF0, 0xF2FFFFFF, this, 12));
        tip.addView(ti, new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34)));
        TextView tt = body("Tip: song sirf host phone me hona chahiye. Baaki phones pe copy ki zaroorat nahi.", 11f);
        tt.setLineSpacing(Ui.dp(this, 3), 1f);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tp.leftMargin = Ui.dp(this, 11);
        tip.addView(tt, tp);
        v.addView(tip, marginTop(12));

        TextView net = Ui.tv(this, "Same WiFi ya hotspot pe, internet ki zaroorat nahi", 10.5f, Ui.DIM, false);
        net.setGravity(Gravity.CENTER);
        v.addView(net, marginTop(12));

        v.addView(flex());
        TextView foot = Ui.tv(this, "MADE BY VISHAL", 10f, 0xFF8A7FA8, true);
        foot.setLetterSpacing(0.2f);
        foot.setGravity(Gravity.CENTER);
        v.addView(foot, marginTop(22));

        setScreen(HOME, v);
    }

    void showInfo() {
        new AlertDialog.Builder(this)
                .setTitle("SoundSync")
                .setMessage("Ek phone (Host) apne hotspot se song bhejta hai, baaki phones usi gaana ek saath bajate hain.\n\n"
                        + "1. Host phone pe hotspot on karo.\n"
                        + "2. Host bano -> Files se song chuno.\n"
                        + "3. Baaki phones us hotspot se jodo, Join karo.\n"
                        + "4. Sabhi phones pe play dabao.\n\n"
                        + "Internet ki zaroorat nahi. Song sirf host phone me hona chahiye.")
                .setPositiveButton("Theek hai", null)
                .show();
    }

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

    void confirmExit() {
        new AlertDialog.Builder(this)
                .setMessage("Host band kar dein? Jude hue phones kat jayenge.")
                .setPositiveButton("Band karo", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { stopEverything(); showHome(); }
                })
                .setNegativeButton("Nahi", null)
                .show();
    }

    void stopEverything() {
        if (host != null) { host.stop(); host = null; }
        if (client != null) { client.close("user"); client = null; }
        SyncService.stop(this);
    }
    // ---------- HOST ----------
    void showHost() {
        if (host == null) { showHome(); return; }
        LinearLayout v = Ui.col(this);
        LinearLayout top = Ui.row(this);
        top.addView(iconBtn(0, 40, false, new View.OnClickListener() {
            public void onClick(View x) { confirmExit(); }
        }));
        TextView h = title("Host", 19f);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hp.leftMargin = Ui.dp(this, 12);
        top.addView(h, hp);
        TextView pill = Ui.tv(this, "\u25CF  Room " + host.room, 11f, Ui.VIOLET_DEEP, true);
        pill.setBackground(Ui.round(0x9EFFFFFF, 0xF2FFFFFF, this, 20));
        Ui.glow(pill, this, 0x66A46BFF, 8);
        Ui.pad(pill, this, 12, 6, 12, 6);
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        top.addView(pill);
        v.addView(top, marginTop(4));

        v.addView(tiny("Song"), marginTop(20));
        LinearLayout song = glassCard(0x4D8B5CF6);
        song.setOrientation(LinearLayout.HORIZONTAL);
        song.setGravity(Gravity.CENTER_VERTICAL);
        TextView art = Ui.tv(this, "\u266A", 20f, Ui.WHITE, true);
        art.setGravity(Gravity.CENTER);
        art.setBackground(Ui.pillBg(this, 0xFF8B5CF6, 0xFFC084FC, 16));
        Ui.glow(art, this, 0x998B5CF6, 10);
        song.addView(art, new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52)));
        LinearLayout mid = Ui.col(this);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        mp.leftMargin = Ui.dp(this, 13);
        mid.addView(title(host.title, 14f));
        mid.addView(body(fmt(host.duration()) + "  ·  " + mb(host.size), 10.5f), marginTop(3));
        song.addView(mid, mp);
        TextView change = Ui.tv(this, "Badlo", 11f, Ui.VIOLET, true);
        change.setBackground(Ui.round(0xCCFFFFFF, 0xF2FFFFFF, this, 12));
        Ui.glow(change, this, 0x4DA46BFF, 6);
        Ui.pad(change, this, 12, 7, 12, 7);
        change.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { pickSong(); }
        });
        song.addView(change);
        v.addView(song, marginTop(8));

        v.addView(tiny("Jude hue phones · " + host.devs.size()), marginTop(18));
        LinearLayout devCard = glassCard(0x333FD9BE);
        Ui.pad(devCard, this, 16, 4, 16, 4);
        if (host.devs.isEmpty()) {
            TextView empty = body("Abhi koi phone nahi juda. Doosre phone pe Join dabao.", 11.5f);
            empty.setLineSpacing(Ui.dp(this, 3), 1f);
            Ui.pad(empty, this, 0, 12, 0, 12);
            devCard.addView(empty);
        } else {
            for (int i = 0; i < host.devs.size(); i++) {
                HostEngine.Dev d = host.devs.get(i);
                LinearLayout r = Ui.row(this);
                Ui.pad(r, this, 0, 10, 0, 10);
                TextView ic = Ui.tv(this, d.ready ? "\u2713" : "", 11f, Ui.WHITE, true);
                ic.setGravity(Gravity.CENTER);
                if (d.ready) {
                    ic.setBackground(Ui.round(Ui.VIOLET, 0, this, 8));
                    Ui.glow(ic, this, 0x737C5CFF, 5);
                } else {
                    ic.setBackground(Ui.round(0x73FFFFFF, 0x66C9CBD6, this, 8));
                }
                r.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
                LinearLayout mid2 = Ui.col(this);
                LinearLayout.LayoutParams mp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                mp2.leftMargin = Ui.dp(this, 11);
                mid2.addView(title(d.name, 12.5f));
                mid2.addView(body(d.ip + (d.ready ? "  ·  ready" : "  ·  song aa raha hai"), 10f), marginTop(2));
                r.addView(mid2, mp2);
                String lbl = d.pingMs >= 0 ? d.pingMs + " ms" : "…";
                TextView ms = Ui.tv(this, lbl, 10f, Ui.GREEN, true);
                ms.setBackground(Ui.round(0xCCFFFFFF, 0xF2FFFFFF, this, 9));
                Ui.pad(ms, this, 9, 5, 9, 5);
                r.addView(ms);
                devCard.addView(r);
                if (i < host.devs.size() - 1) devCard.addView(Ui.hline(this));
            }
        }
        v.addView(devCard, marginTop(8));

        LinearLayout code = glassCard(0x4DA46BFF);
        code.setOrientation(LinearLayout.HORIZONTAL);
        code.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = Ui.col(this);
        TextView big = Ui.tv(this, host.room, 34f, Ui.VIOLET_DEEP, true);
        big.setLetterSpacing(0.12f);
        left.addView(big);
        left.addView(tiny("Room code"), marginTop(4));
        code.addView(left);
        TextView hint = body("Doosre phone pe SoundSync kholo aur Join dabao. Host apne aap mil jayega, kuch type nahi karna.", 11f);
        hint.setLineSpacing(Ui.dp(this, 3), 1f);
        LinearLayout.LayoutParams hp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        hp2.leftMargin = Ui.dp(this, 14);
        code.addView(hint, hp2);
        v.addView(code, marginTop(16));

        LinearLayout hs = glassCard(0x3335C7AE);
        hs.addView(tiny("Hotspot se jodna hai"));
        hs.addView(stepRow("1", "Is phone pe hotspot on karo", "Internet ki zaroorat nahi", Ui.GREEN), marginTop(10));
        hs.addView(stepRow("2", "Baaki phones usse jodo", "WiFi list me ye phone dikhega", Ui.GREEN), marginTop(8));
        hs.addView(stepRow("3", "Unme SoundSync → Join", "Host khud list me aa jayega", Ui.GREEN), marginTop(8));
        v.addView(hs, marginTop(12));

        v.addView(flex());
        String btn = host.isPlaying() ? "PLAYER KHOLO" : "SABHI PHONES PE CHALAO";
        TextView go = Ui.pillButton(this, btn, 0xFF9B7CFF, 0xFF6A4BFF, Ui.WHITE, 0x809B7CFF);
        Ui.pad(go, this, 18, 17, 18, 17);
        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                if (!host.isPlaying()) host.play();
                showPlayer();
            }
        });
        Ui.pressable(go);
        v.addView(go, marginTop(18));
        TextView ip = Ui.tv(this, "Host IP: " + host.myIp, 10f, Ui.DIM, false);
        ip.setGravity(Gravity.CENTER);
        v.addView(ip, marginTop(8));
        setScreen(HOST, v);
    }
    // ---------- PLAYER (host) ----------
    void showPlayer() {
        if (host == null) { showHome(); return; }
        LinearLayout v = Ui.col(this);
        LinearLayout top = Ui.row(this);
        top.addView(iconBtn(0, 40, true, new View.OnClickListener() {
            public void onClick(View x) { showHost(); }
        }));
        LinearLayout mid = Ui.col(this);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        mp.leftMargin = Ui.dp(this, 12);
        mid.addView(title("Host · Room " + host.room, 11.5f));
        mid.addView(body(host.devs.size() + " phones jude hain", 10f), marginTop(2));
        top.addView(mid, mp);
        TextView live = Ui.tv(this, "\u25CF  LIVE", 9.5f, Ui.GREEN, true);
        live.setLetterSpacing(0.1f);
        live.setBackground(Ui.round(0xCCFFFFFF, 0xF2FFFFFF, this, 20));
        Ui.glow(live, this, 0x550E8F6F, 6);
        Ui.pad(live, this, 11, 6, 11, 6);
        top.addView(live);
        v.addView(top, marginTop(4));

        FrameLayout cover = new FrameLayout(this);
        GradientDrawable cg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFB79BFF, 0xFF8B5CF6, 0xFF5ED7C6});
        cg.setCornerRadius(Ui.dp(this, 30));
        cover.setBackground(cg);
        Ui.glow(cover, this, 0xAA8B5CF6, 20);
        TextView note = Ui.tv(this, "\u266A", 58f, 0xF2FFFFFF, true);
        note.setGravity(Gravity.CENTER);
        cover.addView(note, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(Ui.dp(this, 228), Ui.dp(this, 228));
        cp.topMargin = Ui.dp(this, 14);
        cp.gravity = Gravity.CENTER_HORIZONTAL;
        v.addView(cover, cp);

        TextView t = title(host.title, 20f);
        t.setGravity(Gravity.CENTER);
        v.addView(t, marginTop(14));
        TextView sub = body(fmt(host.duration()) + "  ·  " + host.devs.size() + " phones pe chal raha hai", 10.5f);
        sub.setGravity(Gravity.CENTER);
        v.addView(sub, marginTop(5));

        LinearLayout ringWrap = Ui.row(this);
        ringWrap.setGravity(Gravity.CENTER);
        playBtn = new Ui.RingPlay(this);
        playBtn.playing = host.isPlaying();
        playBtn.progress = 0f;
        final float hostTarget = host.duration() > 0 ? host.currentPos() / (float) host.duration() : 0f;
        ui.postDelayed(new Runnable() { public void run() { if (playBtn != null) playBtn.setProgressAnimated(hostTarget); } }, 160);
        playBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                if (host == null) return;
                if (host.isPlaying()) host.pause(); else host.play();
            }
        });
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(Ui.dp(this, 104), Ui.dp(this, 104));
        ringWrap.addView(playBtn, rp);
        v.addView(ringWrap, marginTop(12));

        LinearLayout times = Ui.row(this);
        times.setGravity(Gravity.CENTER);
        timeNow = Ui.tv(this, fmt(host.currentPos()), 10f, Ui.MUTED, true);
        timeEnd = Ui.tv(this, fmt(host.duration()), 10f, Ui.MUTED, true);
        times.addView(timeNow);
        TextView dot = Ui.tv(this, "  ·  ", 10f, Ui.DIM, true);
        times.addView(dot);
        times.addView(timeEnd);
        v.addView(times, marginTop(6));

        bar = new SeekBar(this);
        bar.setMax(Math.max(1, host.duration()));
        bar.setProgress(host.currentPos());
        bar.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8));
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.VIOLET));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.VIOLET_DEEP));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x66FFFFFF));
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
        v.addView(bar, marginTop(2));

        LinearLayout vol = Ui.row(this);
        vol.setGravity(Gravity.CENTER);
        TextView vm = Ui.tv(this, "\u2212", 16f, 0xFF4A4E60, true);
        vm.setGravity(Gravity.CENTER);
        vm.setBackground(Ui.round(0xD9FFFFFF, 0xF2FFFFFF, this, 20));
        Ui.glow(vm, this, 0x4DA46BFF, 6);
        vm.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { if (host != null) host.setVolume(host.volume() - 10); }
        });
        TextView vt = Ui.tv(this, "Volume " + (host == null ? 100 : host.volume()) + "%", 10.5f, Ui.MUTED, true);
        vt.setGravity(Gravity.CENTER);
        TextView vp = Ui.tv(this, "+", 16f, 0xFF4A4E60, true);
        vp.setGravity(Gravity.CENTER);
        vp.setBackground(Ui.round(0xD9FFFFFF, 0xF2FFFFFF, this, 20));
        Ui.glow(vp, this, 0x4DA46BFF, 6);
        vp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { if (host != null) host.setVolume(host.volume() + 10); }
        });
        vol.addView(vm, new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38)));
        vol.addView(vt, new LinearLayout.LayoutParams(Ui.dp(this, 110), ViewGroup.LayoutParams.WRAP_CONTENT));
        vol.addView(vp, new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38)));
        v.addView(vol, marginTop(8));

        LinearLayout sync = glassCard(0x3335C7AE);
        sync.addView(tiny("Sabhi phones · sync"));
        if (host.devs.isEmpty()) {
            sync.addView(body("Koi phone juda nahi hai.", 11f), marginTop(10));
        } else {
            for (final HostEngine.Dev d : host.devs) {
                LinearLayout r = Ui.row(this);
                Ui.pad(r, this, 0, 9, 0, 9);
                LinearLayout col = Ui.col(this);
                LinearLayout.LayoutParams cp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                col.addView(title(d.name, 12f));
                String st = d.ready ? (d.nudgeMs == 0 ? "0 ms · bilkul saath" : (d.nudgeMs > 0 ? "+" + d.nudgeMs + " ms · peeche" : d.nudgeMs + " ms · aage"))
                        : "song aa raha hai…";
                col.addView(Ui.tv(this, st, 9.5f, Ui.GREEN, true), marginTop(2));
                r.addView(col, cp2);
                TextView minus = Ui.tv(this, "\u2212", 13f, 0xFF4A4E60, true);
                minus.setGravity(Gravity.CENTER);
                minus.setBackground(Ui.round(0xCCFFFFFF, 0xF2FFFFFF, this, 20));
                minus.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) { host.setNudge(d, d.nudgeMs - 20); }
                });
                Ui.pressable(minus);
                TextView val = Ui.tv(this, (d.nudgeMs > 0 ? "+" : "") + d.nudgeMs + " ms", 9.5f, Ui.VIOLET_DEEP, true);
                val.setGravity(Gravity.CENTER);
                TextView plus = Ui.tv(this, "+", 13f, 0xFF4A4E60, true);
                plus.setGravity(Gravity.CENTER);
                plus.setBackground(Ui.round(0xCCFFFFFF, 0xF2FFFFFF, this, 20));
                plus.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) { host.setNudge(d, d.nudgeMs + 20); }
                });
                Ui.pressable(plus);
                r.addView(minus, new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));
                r.addView(val, new LinearLayout.LayoutParams(Ui.dp(this, 52), ViewGroup.LayoutParams.WRAP_CONTENT));
                r.addView(plus, new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));
                sync.addView(r);
            }
        }
        v.addView(sync, marginTop(12));

        v.addView(flex());
        TextView foot = Ui.tv(this, "MADE BY VISHAL", 10f, 0xFF8A7FA8, true);
        foot.setLetterSpacing(0.2f);
        foot.setGravity(Gravity.CENTER);
        v.addView(foot, marginTop(14));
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
        LinearLayout top = Ui.row(this);
        top.addView(iconBtn(0, 40, false, new View.OnClickListener() {
            public void onClick(View x) {
                if (client != null) { client.close("back"); client = null; }
                showHome();
            }
        }));
        TextView h = title("Join", 19f);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hp.leftMargin = Ui.dp(this, 12);
        top.addView(h, hp);
        TextView scan = Ui.tv(this, "\u25CC  Dhoond raha hai", 10f, Ui.GREEN, true);
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        top.addView(scan);
        v.addView(top, marginTop(4));

        v.addView(tiny("Aas paas ke rooms"), marginTop(22));
        if (client.rooms.isEmpty()) {
            LinearLayout wait = glassCard(0x33A46BFF);
            TextView w = body("Host ka phone dhoond raha hoon…\nHost wale phone pe SoundSync khula rakho.", 11.5f);
            w.setLineSpacing(Ui.dp(this, 3), 1f);
            wait.addView(w);
            v.addView(wait, marginTop(8));
        } else {
            for (final ClientEngine.Room r : client.rooms) {
                LinearLayout c = glassCard(0x66A46BFF);
                c.setOrientation(LinearLayout.HORIZONTAL);
                c.setGravity(Gravity.CENTER_VERTICAL);
                TextView ic = Ui.tv(this, "\u266A", 15f, Ui.VIOLET, true);
                ic.setGravity(Gravity.CENTER);
                ic.setBackground(Ui.round(0x2E6E3BF0, 0xF2FFFFFF, this, 13));
                c.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
                LinearLayout mid = Ui.col(this);
                LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                mp.leftMargin = Ui.dp(this, 12);
                mid.addView(title(r.name, 13f));
                mid.addView(body("Room " + r.room + "  ·  " + r.devs + " jude  ·  " + r.ip, 10f), marginTop(3));
                c.addView(mid, mp);
                TextView jb = Ui.tv(this, "JOIN", 11f, Ui.WHITE, true);
                jb.setBackground(Ui.gloss(this, 0xFF9B7CFF, 0xFF6A4BFF, 20));
                Ui.glow(jb, this, 0x66A46BFF, 8);
                Ui.pad(jb, this, 15, 9, 15, 9);
                jb.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) { joinAt(r.ip); }
                });
                Ui.pressable(jb);
                c.addView(jb);
                v.addView(c, marginTop(8));
            }
        }

        TextView manual = Ui.tv(this, "Room nahi mila?  IP se jodo", 11.5f, Ui.VIOLET, true);
        manual.setGravity(Gravity.CENTER);
        manual.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { askIp(); }
        });
        v.addView(manual, marginTop(16));

        LinearLayout after = glassCard(0x3335C7AE);
        after.addView(tiny("Judne ke baad"));
        after.addView(stepRow("\u2713", "Gaana apne aap is phone pe bajega", "Host jab play dabaye, sabhi pe ek saath", Ui.GREEN), marginTop(10));
        after.addView(stepRow("\u2713", "Host pause kare to yahan bhi ruk jayega", "Ek hi remote se sab phones chalte hain", Ui.GREEN), marginTop(8));
        after.addView(stepRow("\u2713", "Awaaz is phone ke speaker pe", "Jitne phones, utni jagah music", Ui.GREEN), marginTop(8));
        v.addView(after, marginTop(16));

        LinearLayout note = glassCard(0x3335C7AE);
        TextView nt = body("Yaad rakho: jis phone pe hotspot on hai wahi Host banega. Baaki phones usi hotspot se jude hone chahiye. Internet ki zaroorat nahi.", 11f);
        nt.setLineSpacing(Ui.dp(this, 3), 1f);
        note.addView(nt);
        v.addView(note, marginTop(10));

        v.addView(flex());
        TextView foot = Ui.tv(this, "MADE BY VISHAL", 10f, 0xFF8A7FA8, true);
        foot.setLetterSpacing(0.2f);
        foot.setGravity(Gravity.CENTER);
        v.addView(foot, marginTop(18));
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
        e.setTextColor(Color.parseColor("#23262F"));
        e.setHintTextColor(Color.parseColor("#8A8EA3"));
        new AlertDialog.Builder(this)
                .setTitle("Host ka IP")
                .setMessage("Host wale phone ki screen pe IP dikhta hai.")
                .setView(e)
                .setPositiveButton("Jodo", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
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
        top.addView(iconBtn(0, 40, true, new View.OnClickListener() {
            public void onClick(View x) {
                if (client != null) { client.close("back"); client = null; }
                showHome();
            }
        }));
        LinearLayout mid = Ui.col(this);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        mp.leftMargin = Ui.dp(this, 12);
        mid.addView(title("Host: " + client.host, 11.5f));
        mid.addView(body("Room " + client.roomCode, 10f), marginTop(2));
        top.addView(mid, mp);
        TextView syncPill = Ui.tv(this, "SYNC " + Math.abs(client.offsetMs) + " ms", 9.5f, Ui.GREEN, true);
        syncPill.setLetterSpacing(0.08f);
        syncPill.setBackground(Ui.round(0xCCFFFFFF, 0xF2FFFFFF, this, 20));
        Ui.glow(syncPill, this, 0x550E8F6F, 6);
        Ui.pad(syncPill, this, 10, 6, 10, 6);
        top.addView(syncPill);
        v.addView(top, marginTop(4));

        FrameLayout cover = new FrameLayout(this);
        GradientDrawable cg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFB79BFF, 0xFF8B5CF6, 0xFF5ED7C6});
        cg.setCornerRadius(Ui.dp(this, 28));
        cover.setBackground(cg);
        Ui.glow(cover, this, 0xAA8B5CF6, 18);
        TextView note = Ui.tv(this, "\u266A", 52f, 0xF2FFFFFF, true);
        note.setGravity(Gravity.CENTER);
        cover.addView(note, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(Ui.dp(this, 200), Ui.dp(this, 200));
        cp.topMargin = Ui.dp(this, 16);
        cp.gravity = Gravity.CENTER_HORIZONTAL;
        v.addView(cover, cp);

        TextView t = title(client.title, 18f);
        t.setGravity(Gravity.CENTER);
        v.addView(t, marginTop(14));
        statusLine = body(client.playing ? "Sabhi phones pe ek saath chal raha hai" : "Host ke play karne ka intezaar…", 10.5f);
        statusLine.setGravity(Gravity.CENTER);
        v.addView(statusLine, marginTop(5));

        LinearLayout ringWrap = Ui.row(this);
        ringWrap.setGravity(Gravity.CENTER);
        playBtn = new Ui.RingPlay(this);
        playBtn.playing = client.playing;
        playBtn.progress = 0f;
        final float clTarget = client.duration() > 0 ? client.currentPos() / (float) client.duration() : 0f;
        ui.postDelayed(new Runnable() { public void run() { if (playBtn != null) playBtn.setProgressAnimated(clTarget); } }, 160);
        playBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { toast("Play/pause host ke phone se hota hai"); }
        });
        ringWrap.addView(playBtn, new LinearLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 96)));
        v.addView(ringWrap, marginTop(12));

        LinearLayout times = Ui.row(this);
        times.setGravity(Gravity.CENTER);
        timeNow = Ui.tv(this, fmt(client.currentPos()), 10f, Ui.MUTED, true);
        timeEnd = Ui.tv(this, fmt(client.duration()), 10f, Ui.MUTED, true);
        times.addView(timeNow);
        times.addView(Ui.tv(this, "  ·  ", 10f, Ui.DIM, true));
        times.addView(timeEnd);
        v.addView(times, marginTop(6));

        LinearLayout nudgeCard = glassCard(0x3335C7AE);
        nudgeCard.addView(tiny("Awaaz thoda aage / peeche"));
        nudgeCard.addView(body("Agar is phone ki awaaz thodi der se aaye to yahan se adjust karo.", 10.5f), marginTop(5));
        LinearLayout nr = Ui.row(this);
        nr.setGravity(Gravity.CENTER);
        TextView minus = Ui.tv(this, "\u2212", 16f, 0xFF4A4E60, true);
        minus.setGravity(Gravity.CENTER);
        minus.setBackground(Ui.round(0xD9FFFFFF, 0xF2FFFFFF, this, 20));
        minus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { if (client != null) { client.setNudge(client.nudgeMs - 20); showClientPlayer(); } }
        });
        Ui.pressable(minus);
        TextView val = Ui.tv(this, (client.nudgeMs > 0 ? "+" : "") + client.nudgeMs + " ms", 12f, Ui.VIOLET_DEEP, true);
        val.setGravity(Gravity.CENTER);
        TextView plus = Ui.tv(this, "+", 16f, 0xFF4A4E60, true);
        plus.setGravity(Gravity.CENTER);
        plus.setBackground(Ui.round(0xD9FFFFFF, 0xF2FFFFFF, this, 20));
        plus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { if (client != null) { client.setNudge(client.nudgeMs + 20); showClientPlayer(); } }
        });
        Ui.pressable(plus);
        nr.addView(minus, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
        nr.addView(val, new LinearLayout.LayoutParams(Ui.dp(this, 90), ViewGroup.LayoutParams.WRAP_CONTENT));
        nr.addView(plus, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
        nudgeCard.addView(nr, marginTop(8));
        v.addView(nudgeCard, marginTop(14));

        v.addView(flex());
        TextView foot = Ui.tv(this, "MADE BY VISHAL", 10f, 0xFF8A7FA8, true);
        foot.setLetterSpacing(0.2f);
        foot.setGravity(Gravity.CENTER);
        v.addView(foot, marginTop(16));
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
            if (playBtn != null) {
                playBtn.playing = host.isPlaying();
                playBtn.progress = host.duration() > 0 ? host.currentPos() / (float) host.duration() : 0f;
                playBtn.invalidate();
            }
        } else if (screen == CLIENT_PLAYER && client != null) {
            if (timeNow != null) timeNow.setText(fmt(client.currentPos()));
            if (timeEnd != null) timeEnd.setText(fmt(client.duration()));
            if (playBtn != null) {
                playBtn.playing = client.playing;
                playBtn.progress = client.duration() > 0 ? client.currentPos() / (float) client.duration() : 0f;
                playBtn.invalidate();
            }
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

    public void onError(String msg) { toast(msg); }

    public void onRooms(List<ClientEngine.Room> rooms) {
        if (screen == JOIN) showJoin();
    }

    public void onConnected() {
        SyncService.start(this, "Host se jud gaya");
        showClientPlayer();
    }

    public void onInfo() { if (screen == CLIENT_PLAYER) showClientPlayer(); }

    public void onState() { if (screen == CLIENT_PLAYER) showClientPlayer(); }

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
