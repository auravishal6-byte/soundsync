package com.vishal.soundsync;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

public class Ui {
    public static final int BG = 0xFF070A16;
    public static final int CARD = 0x14FFFFFF;
    public static final int CARD_SOLID = 0xFF121829;
    public static final int STROKE = 0x22FFFFFF;
    public static final int GOLD = 0xFFF7C86B;
    public static final int GOLD_DARK = 0xFF2A1A00;
    public static final int TEAL = 0xFF7DE3D0;
    public static final int GREEN = 0xFF4ADE80;
    public static final int WHITE = 0xFFFFFFFF;
    public static final int MUTED = 0xFF8E94AB;
    public static final int DIM = 0xFF5C6178;

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    public static TextView tv(Context c, String s, float sizeSp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setIncludeFontPadding(false);
        return t;
    }

    public static GradientDrawable round(int fill, int stroke, Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) g.setStroke(dp(c, 1), stroke);
        return g;
    }

    public static GradientDrawable gradient(int from, int to, Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{from, to});
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lpm(int w, int h, int marginTopDp, Context c) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(c, marginTopDp);
        return p;
    }

    public static void pad(View v, Context c, float l, float t, float r, float b) {
        v.setPadding(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
    }

    public static LinearLayout card(Context c, float radius) {
        LinearLayout l = col(c);
        l.setBackground(round(CARD, STROKE, c, radius));
        return l;
    }

    public static View spacer(Context c, int h) {
        View v = new View(c);
        v.setLayoutParams(lp(1, dp(c, h)));
        return v;
    }

    /** Circular play / pause button drawn with canvas so no icon assets are needed. */
    public static class PlayView extends View {
        public boolean playing = false;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);

        public PlayView(Context c) {
            super(c);
            ink.setColor(GOLD_DARK);
            fill.setColor(GOLD);
        }

        @Override protected void onDraw(Canvas cv) {
            int w = getWidth(), h = getHeight();
            float r = Math.min(w, h) / 2f;
            cv.drawCircle(w / 2f, h / 2f, r, fill);
            float cx = w / 2f, cy = h / 2f;
            if (playing) {
                float bw = r * 0.20f, bh = r * 0.62f, gap = r * 0.14f;
                RectF a = new RectF(cx - gap - bw, cy - bh / 2, cx - gap, cy + bh / 2);
                RectF b = new RectF(cx + gap, cy - bh / 2, cx + gap + bw, cy + bh / 2);
                cv.drawRoundRect(a, bw / 2, bw / 2, ink);
                cv.drawRoundRect(b, bw / 2, bw / 2, ink);
            } else {
                Path p = new Path();
                float s = r * 0.44f;
                p.moveTo(cx - s * 0.62f, cy - s);
                p.lineTo(cx + s, cy);
                p.lineTo(cx - s * 0.62f, cy + s);
                p.close();
                cv.drawPath(p, ink);
            }
        }
    }

    /** Small chevron / arrow drawn with canvas. */
    public static class Chevron extends View {
        public boolean down = false;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        public Chevron(Context c) {
            super(c);
            p.setColor(WHITE);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(c, 2.2f));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }
        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            Path path = new Path();
            if (down) {
                path.moveTo(w * 0.28f, h * 0.40f);
                path.lineTo(w * 0.5f, h * 0.62f);
                path.lineTo(w * 0.72f, h * 0.40f);
            } else {
                path.moveTo(w * 0.62f, h * 0.26f);
                path.lineTo(w * 0.38f, h * 0.5f);
                path.lineTo(w * 0.62f, h * 0.74f);
            }
            cv.drawPath(path, p);
        }
    }

    public static View hline(Context c, int color) {
        View v = new View(c);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.7f))));
        return v;
    }
}
