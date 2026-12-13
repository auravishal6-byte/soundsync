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

    android.content.SharedPreferences prefs;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("soundsync", MODE_PRIVATE);
        Ui.applyTheme(prefs.getBoolean("dark", false));
        root = new FrameLayout(this);
        Drawable bg = getResources().getDrawable(Ui.dark ? R.drawable.bg_dark : R.drawable.bg);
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
        setBarIcons();
        applyInsets();
        // A session outlives this screen (notification buttons, screen off): pick it back up.
        if (HostEngine.current != null) {
            host = HostEngine.current;
            host.setListener(this);
        } else if (ClientEngine.current != null) {
            client = ClientEngine.current;
            client.setListener(this);
        }
        if (host != null) {
            if (host.isPlaying()) showPlayer(); else showHost();
        } else if (client != null && client.isConnected()) {
            showClientPlayer();
        } else {
            client = null;
            showHome();
        }
        startTicker();
        if (Build.VERSION.SDK_INT >= 33) {
            try { requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7); } catch (Exception ignored) { }
        }
    }

    void setBarIcons() {
        try {
            int flags = Ui.dark ? 0 : (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            getWindow().getDecorView().setSystemUiVisibility(flags);
        } catch (Exception ignored) { }
    }

    void toggleTheme() {
        boolean d = !Ui.dark;
        prefs.edit().putBoolean("dark", d).apply();
        Ui.applyTheme(d);
        root.setBackground(getResources().getDrawable(d ? R.drawable.bg_dark : R.drawable.bg));
        setBarIcons();
        if (screen == PLAYER) showPlayer();
        else if (screen == CLIENT_PLAYER) showClientPlayer();
        else if (screen == HOST) showHost();
        else if (screen == JOIN) showJoin();
        else showHome();
    }

    void askSleep() {
        if (host == null) { toast("Pehle Host bano"); return; }
        final String[] opts = {"Off", "15 min", "30 min", "60 min"};
        new AlertDialog.Builder(this)
                .setTitle("Sleep timer")
                .setItems(opts, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        int[] v2 = {0, 15, 30, 60};
                        host.setSleep(v2[w]);
                        showHome();
                    }
                })
                .show();
    }

    void showHotspotHelp() {
        new AlertDialog.Builder(this)
                .setTitle("Hotspot se jodna hai")
                .setMessage("1. Is phone pe hotspot on karo. Internet ki zaroorat nahi.\n"
                        + "2. Baaki phones uske WiFi se jodo.\n"
                        + "3. Unme SoundSync kholo aur Join dabao - host khud list me aa jayega.")
                .setPositiveButton("Theek hai", null)
                .show();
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
        boolean sameScreen = (s == screen);
        int keepY = scroll.getScrollY();
        screen = s;
        content.removeAllViews();
        LinearLayout shell = Ui.shell(this);
        Ui.pad(shell, this, 16, 16, 16, 14);
        shell.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        content.addView(shell, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (sameScreen) {
            // A repaint (new phone joined, volume, nudge) must not throw the user back to the top.
            scroll.post(new Runnable() { public void run() { scroll.scrollTo(0, keepY); } });
        } else {
            scroll.scrollTo(0, 0);
        }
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

        LinearLayout qc = glassCard(0x331E1B3A);
        qc.addView(tiny("Queue"));
        if (host == null || host.queueTitles.isEmpty()) {
            TextView q0 = body("Abhi koi song nahi. Host bano se song chuno.", 11f);
            qc.addView(q0, marginTop(8));
        } else {
            for (int i = 0; i < Math.min(3, host.queueTitles.size()); i++) {
                LinearLayout r = Ui.row(this);
                Ui.pad(r, this, 0, 7, 0, 7);
                TextView n2 = Ui.tv(this, i == host.index ? "\u266A" : String.valueOf(i + 1), 10f, Ui.VIOLET, true);
                n2.setGravity(Gravity.CENTER);
                n2.setBackground(Ui.round(0x2E7C5CFF, 0xF2FFFFFF, this, 8));
                r.addView(n2, new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
                LinearLayout midq = Ui.col(this);
                LinearLayout.LayoutParams mpq = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                mpq.leftMargin = Ui.dp(this, 10);
                midq.addView(title(host.queueTitles.get(i), 12f));
                midq.addView(body(i == host.index ? "abhi baj raha hai" : (i == host.index + 1 ? "next" : "queue me"), 10f), marginTop(1));
                r.addView(midq, mpq);
                qc.addView(r);
            }
        }
        v.addView(qc, marginTop(12));

        LinearLayout pill2 = Ui.row(this);
        TextView sl = Ui.tv(this, host != null && host.sleepMinutes > 0 ? "Sleep " + host.sleepMinutes + " min" : "Sleep timer", 10.5f, 0xFF3B3F55, true);
        sl.setGravity(Gravity.CENTER);
        sl.setBackground(Ui.round(0x66FFFFFF, 0x99FFFFFF, this, 24));
        Ui.pad(sl, this, 10, 11, 10, 11);
        sl.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { askSleep(); }
        });
        Ui.pressable(sl);
        TextView st2 = Ui.tv(this, "Sync test", 10.5f, 0xFF3B3F55, true);
        st2.setGravity(Gravity.CENTER);
        st2.setBackground(Ui.round(0x66FFFFFF, 0x99FFFFFF, this, 24));
        Ui.pad(st2, this, 10, 11, 10, 11);
        st2.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { if (host != null) host.beep(); else toast("Pehle Host bano"); }
        });
        Ui.pressable(st2);
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        pill2.addView(sl, p1);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p2.leftMargin = Ui.dp(this, 12);
        pill2.addView(st2, p2);
        v.addView(pill2, marginTop(12));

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
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivityForResult(i, REQ_PICK); }
        catch (Exception e) { toast("Files app nahi mila"); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null) return;
        java.util.ArrayList<Uri> picked = new java.util.ArrayList<Uri>();
        if (data.getClipData() != null) {
            for (int k = 0; k < data.getClipData().getItemCount(); k++) {
                Uri uu = data.getClipData().getItemAt(k).getUri();
                if (uu != null) picked.add(uu);
            }
        } else if (data.getData() != null) {
            picked.add(data.getData());
        }
        if (picked.isEmpty()) return;
        for (Uri u : picked) {
            try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) { }
        }
        if (host != null) host.stop();
        host = new HostEngine(this);
        host.setListener(this);
        host.start(picked);
        SyncService.startHost(this, "Host chal raha hai", false);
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
        if (client != null) { client.close("Join band kar diya"); client = null; }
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

        v.addView(tiny("Queue · " + host.queueTitles.size()), marginTop(16));
        LinearLayout q = glassCard(0x331E1B3A);
        Ui.pad(q, this, 14, 6, 14, 6);
        int qn = Math.min(host.queueTitles.size(), 4);
        for (int i = 0; i < qn; i++) {
            final int idx = i;
            LinearLayout r = Ui.row(this);
            Ui.pad(r, this, 0, 9, 0, 9);
            boolean cur = i == host.index;
            TextView num = Ui.tv(this, cur ? "\u266A" : String.valueOf(i + 1), 10f, Ui.VIOLET, true);
            num.setGravity(Gravity.CENTER);
            num.setBackground(cur ? Ui.round(0x2E7C5CFF, 0xF2FFFFFF, this, 8) : Ui.round(0x73FFFFFF, 0x66C9CBD6, this, 8));
            r.addView(num, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
            LinearLayout midq = Ui.col(this);
            LinearLayout.LayoutParams mpq = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            mpq.leftMargin = Ui.dp(this, 11);
            midq.addView(title(host.queueTitles.get(i), 12f));
            midq.addView(body(cur ? "abhi baj raha hai" : (i == host.index + 1 ? "next" : "queue me"), 10f), marginTop(1));
            r.addView(midq, mpq);
            TextView go2 = Ui.tv(this, cur ? "PLAY" : "\u25B6", 10f, Ui.VIOLET_DEEP, true);
            go2.setGravity(Gravity.CENTER);
            go2.setBackground(Ui.round(0xCCFFFFFF, 0xF2FFFFFF, this, 20));
            Ui.pad(go2, this, 10, 6, 10, 6);
            go2.setOnClickListener(new View.OnClickListener() {
                public void onClick(View x) { if (host != null) { host.jumpTo(idx); showPlayer(); } }
            });
            r.addView(go2);
            q.addView(r);
            if (i < qn - 1) q.addView(Ui.hline(this));
        }
        v.addView(q, marginTop(8));

        v.addView(tiny("Jude hue phones · " + host.devs.size()), marginTop(16));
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

                LinearLayout ctl = Ui.row(this);
                Ui.pad(ctl, this, 0, 0, 0, 10);
                final HostEngine.Dev dd = d;
                TextView spk = Ui.tv(this, d.volume == 0 ? "\u2715" : "\u266A", 11f, d.volume == 0 ? 0xFFC2543F : 0xFF4A4763, true);
                spk.setGravity(Gravity.CENTER);
                spk.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) { if (host != null) host.setDevVolume(dd, dd.volume == 0 ? 100 : 0); }
                });
                ctl.addView(spk, new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
                SeekBar vol = new SeekBar(this);
                vol.setMax(100);
                vol.setProgress(d.volume);
                vol.setPadding(Ui.dp(this, 2), Ui.dp(this, 6), Ui.dp(this, 2), Ui.dp(this, 6));
                vol.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.VIOLET));
                vol.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.VIOLET_DEEP));
                vol.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x66FFFFFF));
                vol.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                        if (fromUser) dd.volume = p;
                    }
                    public void onStartTrackingTouch(SeekBar sb) { }
                    public void onStopTrackingTouch(SeekBar sb) { if (host != null) host.setDevVolume(dd, sb.getProgress()); }
                });
                LinearLayout.LayoutParams vp2 = new LinearLayout.LayoutParams(0, Ui.dp(this, 30), 1);
                vp2.leftMargin = Ui.dp(this, 6);
                ctl.addView(vol, vp2);
                TextView minus2 = Ui.tv(this, "\u2212", 12f, 0xFF4A4763, true);
                minus2.setGravity(Gravity.CENTER);
                minus2.setBackground(Ui.round(0xD9FFFFFF, 0xF2FFFFFF, this, 20));
                minus2.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) { if (host != null) host.setNudge(dd, dd.nudgeMs - 20); }
                });
                Ui.pressable(minus2);
                TextView val2 = Ui.tv(this, (dd.nudgeMs > 0 ? "+" : "") + dd.nudgeMs + " ms", 9f, Ui.VIOLET_DEEP, true);
                val2.setGravity(Gravity.CENTER);
                TextView plus2 = Ui.tv(this, "+", 12f, 0xFF4A4763, true);
                plus2.setGravity(Gravity.CENTER);
                plus2.setBackground(Ui.round(0xD9FFFFFF, 0xF2FFFFFF, this, 20));
                plus2.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) { if (host != null) host.setNudge(dd, dd.nudgeMs + 20); }
                });
                Ui.pressable(plus2);
                ctl.addView(minus2, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
                ctl.addView(val2, new LinearLayout.LayoutParams(Ui.dp(this, 44), ViewGroup.LayoutParams.WRAP_CONTENT));
                ctl.addView(plus2, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
                devCard.addView(ctl);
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

        LinearLayout pills = Ui.row(this);
        TextView beep = Ui.tv(this, "\u2933  Sync test", 11f, 0xFF3B3F55, true);
        beep.setGravity(Gravity.CENTER);
        beep.setBackground(Ui.round(0x66FFFFFF, 0x99FFFFFF, this, 24));
        Ui.pad(beep, this, 10, 12, 10, 12);
        beep.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { if (host != null) host.beep(); }
        });
        Ui.pressable(beep);
        TextView help = Ui.tv(this, "Hotspot help", 11f, 0xFF3B3F55, true);
        help.setGravity(Gravity.CENTER);
        help.setBackground(Ui.round(0x66FFFFFF, 0x99FFFFFF, this, 24));
        Ui.pad(help, this, 10, 12, 10, 12);
        help.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { showHotspotHelp(); }
        });
        Ui.pressable(help);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        pills.addView(beep, bp);
        LinearLayout.LayoutParams hpz = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        hpz.leftMargin = Ui.dp(this, 12);
        pills.addView(help, hpz);
        v.addView(pills, marginTop(12));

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
        FrameLayout moon = Ui.iconButton(this, 38);
        TextView mg = Ui.tv(this, "\u263E", 15f, Ui.MUTED, true);
        mg.setGravity(Gravity.CENTER);
        moon.addView(mg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        moon.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { toggleTheme(); }
        });
        LinearLayout.LayoutParams mp2 = new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38));
        mp2.leftMargin = Ui.dp(this, 8);
        top.addView(moon, mp2);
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
        TextView prev = Ui.tv(this, "\u23EE", 18f, Ui.MUTED, true);
        prev.setGravity(Gravity.CENTER);
        prev.setBackground(Ui.round(0xB3FFFFFF, 0xF2FFFFFF, this, 24));
        Ui.glow(prev, this, 0x33504A78, 6);
        prev.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { if (host != null) host.prev(); }
        });
        Ui.pressable(prev);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(Ui.dp(this, 104), Ui.dp(this, 104));
        ringWrap.addView(prev, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        LinearLayout.LayoutParams rpp = new LinearLayout.LayoutParams(Ui.dp(this, 104), Ui.dp(this, 104));
        rpp.leftMargin = Ui.dp(this, 18);
        rpp.rightMargin = Ui.dp(this, 18);
        ringWrap.addView(playBtn, rpp);
        TextView nextB = Ui.tv(this, "\u23ED", 18f, Ui.MUTED, true);
        nextB.setGravity(Gravity.CENTER);
        nextB.setBackground(Ui.round(0xB3FFFFFF, 0xF2FFFFFF, this, 24));
        Ui.glow(nextB, this, 0x33504A78, 6);
        nextB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { if (host != null) host.next(); }
        });
        Ui.pressable(nextB);
        ringWrap.addView(nextB, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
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

        LinearLayout sleepRow = Ui.row(this);
        sleepRow.setGravity(Gravity.CENTER);
        String[] mins = {"Off", "15 min", "30 min", "60 min"};
        int[] vals = {0, 15, 30, 60};
        for (int si = 0; si < mins.length; si++) {
            final int mv = vals[si];
            boolean on = host.sleepMinutes == mv;
            TextView chip = Ui.tv(this, mins[si], 10.5f, on ? Ui.WHITE : Ui.MUTED, true);
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(on ? Ui.gloss(this, 0xFF9B7CFF, 0xFF6A4BFF, 20) : Ui.round(0x73FFFFFF, 0x99FFFFFF, this, 20));
            Ui.pad(chip, this, 12, 8, 12, 8);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View x) { if (host != null) { host.setSleep(mv); showPlayer(); } }
            });
            LinearLayout.LayoutParams cp3 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp3.rightMargin = Ui.dp(this, 8);
            sleepRow.addView(chip, cp3);
        }
        v.addView(sleepRow, marginTop(10));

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
                if (client != null) { client.close("Join chhod diya"); client = null; }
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

        String lastIp = prefs.getString("last_ip", "");
        String lastName = prefs.getString("last_host", "");
        if (!lastIp.isEmpty()) {
            LinearLayout rec = glassCard(0x4D5EEAD4);
            rec.setOrientation(LinearLayout.HORIZONTAL);
            rec.setGravity(Gravity.CENTER_VERTICAL);
            TextView ic = Ui.tv(this, "\u21BB", 15f, Ui.GREEN, true);
            ic.setGravity(Gravity.CENTER);
            ic.setBackground(Ui.round(0x2E5EEAD4, 0xF2FFFFFF, this, 13));
            rec.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38)));
            LinearLayout mid = Ui.col(this);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            mp.leftMargin = Ui.dp(this, 12);
            mid.addView(title("Pichhla room", 12.5f));
            mid.addView(body(lastName + "  ·  " + lastIp, 10f), marginTop(2));
            rec.addView(mid, mp);
            TextView jb2 = Ui.tv(this, "JUDO", 10.5f, Ui.WHITE, true);
            jb2.setBackground(Ui.gloss(this, 0xFF9B7CFF, 0xFF6A4BFF, 20));
            Ui.glow(jb2, this, 0x669B7CFF, 8);
            Ui.pad(jb2, this, 14, 8, 14, 8);
            jb2.setOnClickListener(new View.OnClickListener() {
                public void onClick(View x) { joinAt(lastIp); }
            });
            Ui.pressable(jb2);
            rec.addView(jb2);
            v.addView(rec, marginTop(14));
        }

        v.addView(tiny("Aas paas ke rooms"), marginTop(16));
        if (client.rooms.isEmpty()) {
            LinearLayout wait = glassCard(0x33A46BFF);
            TextView w = body("Host ka phone dhoond raha hoon…\nHost wale phone pe SoundSync khula rakho.", 11.5f);
            w.setLineSpacing(Ui.dp(this, 3), 1f);
            wait.addView(w);
            TextView again = Ui.tv(this, "\u21BB  Phir se dhoondo", 11f, Ui.VIOLET, true);
            again.setGravity(Gravity.CENTER);
            again.setBackground(Ui.round(0xCCFFFFFF, 0xF2FFFFFF, this, 14));
            Ui.pad(again, this, 12, 9, 12, 9);
            again.setOnClickListener(new View.OnClickListener() {
                public void onClick(View x) {
                    if (client != null) client.rescan();
                    toast("Dhoond raha hoon…");
                }
            });
            Ui.pressable(again);
            wait.addView(again, marginTop(12));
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

    /** Leave the session on this phone: stop the music here and tell the host we are gone. */
    void stopClient(String why) {
        ClientEngine c = client;
        client = null;
        if (c != null) c.close(why);
        showHome();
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
                if (client != null) { client.close("Join chhod diya"); client = null; }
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
            public void onClick(View x) {
                if (client == null) return;
                boolean wasPlaying = client.playing;
                client.toggle();
                toast(wasPlaying ? "Host ko pause bheja" : "Host ko play bheja");
            }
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

        TextView stop = Ui.pillButton(this, "BAND KARO", 0xFFFF9C9C, 0xFFE05B5B, Ui.WHITE, 0x66E05B5B);
        Ui.pad(stop, this, 18, 16, 18, 16);
        stop.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { stopClient("Join band kar diya"); }
        });
        Ui.pressable(stop);
        v.addView(stop, marginTop(16));
        TextView stopHint = body("Gaana rokne ke liye BAND KARO dabao. Notification se bhi band kar sakte ho.", 10f);
        stopHint.setGravity(Gravity.CENTER);
        v.addView(stopHint, marginTop(7));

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
        try {
            prefs.edit().putString("last_host", client.host).putString("last_ip", client.ipAddress()).apply();
        } catch (Exception ignored) { }
        // Joined phone: the shade gets a real "Band karo" instead of host-only buttons.
        SyncService.startClient(this, client.title + " · jude hue");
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

    /** Host session ended (Band karo in the notification, or the host pressed stop). */
    public void onStopped() {
        // A new session may already have replaced the one that stopped (Badlo -> pick a song).
        if (HostEngine.current != null) return;
        host = null;
        toast("Session band ho gaya");
        showHome();
    }

    @Override public void onBackPressed() {
        if (screen == HOME) { super.onBackPressed(); return; }
        if (screen == HOST) { confirmExit(); return; }
        if (screen == PLAYER) { showHost(); return; }
        if (client != null) { client.close("Join chhod diya"); client = null; }
        showHome();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        // Do NOT stop the engines here: the notification keeps working after the screen goes away.
        // The session ends from "Band karo" in the shade, or from Host screen -> back.
        try { if (host != null) host.setListener(null); } catch (Exception ignored) { }
        try { if (client != null) client.setListener(null); } catch (Exception ignored) { }
    }

    @Override protected void onResume() {
        super.onResume();
        refreshFromSession();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        refreshFromSession();
    }

    /** Coming back to the app while a session is running shows that session again. */
    void refreshFromSession() {
        if (host == null && HostEngine.current != null) {
            host = HostEngine.current;
            host.setListener(this);
        }
        if (client == null && ClientEngine.current != null) {
            client = ClientEngine.current;
            client.setListener(this);
        }
        if (host != null) {
            if (host.isPlaying()) { if (screen != PLAYER) showPlayer(); }
            else if (screen == HOME) showHost();
        } else if (client != null && client.isConnected()) {
            if (screen != CLIENT_PLAYER) showClientPlayer();
        }
    }
}
