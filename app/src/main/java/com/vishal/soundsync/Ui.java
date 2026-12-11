package com.vishal.soundsync;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.LinearGradient;
import android.view.MotionEvent;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.animation.ValueAnimator;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Glass design system: pastel background, frosted cards, glowing gradient pills. */
public class Ui {
    public static int TEXT = 0xFF1E1B3A;
    public static int MUTED = 0xFF6B6F80;
    public static int DIM = 0xFF7A7F93;
    public static final int VIOLET = 0xFF7C5CFF;
    public static final int VIOLET_LIGHT = 0xFFA78BFF;
    public static int VIOLET_DEEP = 0xFF5B3BE0;
    public static final int MINT = 0xFF5EEAD4;
    public static final int MINT_DARK = 0xFF0B3B34;
    public static final int AQUA = 0xFF4CB8F5;
    public static final int AQUA_DARK = 0xFF083A52;
    public static final int GREEN = 0xFF0E8F6F;
    public static final int WHITE = 0xFFFFFFFF;

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    public static boolean dark = false;

    public static void applyTheme(boolean d) {
        dark = d;
        TEXT = d ? 0xFFF3F1FB : 0xFF1E1B3A;
        MUTED = d ? 0xFFA9A5BF : 0xFF6B6F80;
        DIM = d ? 0xFF8B87A2 : 0xFF7A7F93;
        VIOLET_DEEP = d ? 0xFFB7A2FF : 0xFF5B3BE0;
    }

    private static Typeface reg, semi;

    public static Typeface tf(Context c, boolean bold) {
        try {
            if (reg == null) reg = Typeface.createFromAsset(c.getAssets(), "fonts/Inter-Regular.ttf");
            if (semi == null) semi = Typeface.createFromAsset(c.getAssets(), "fonts/Inter-SemiBold.ttf");
        } catch (Exception e) {
            return bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT;
        }
        return bold ? semi : reg;
    }

    public static TextView tv(Context c, String s, float sizeSp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        t.setTypeface(tf(c, bold));
        t.setIncludeFontPadding(false);
        return t;
    }

    public static Drawable glassBg(Context c, float radiusDp) {
        return new GlassDrawable(c, radiusDp);
    }

    /** Frosted fill, 1px translucent white border and a soft inner highlight along the top edge. */
    public static class GlassDrawable extends Drawable {
        private final float radius;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hi = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float one;

        public GlassDrawable(Context c, float radiusDp) {
            radius = dp(c, radiusDp);
            one = Math.max(1f, dp(c, 1));
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(one);
            edge.setColor(dark ? 0x33FFFFFF : 0x99FFFFFF);
            hi.setStyle(Paint.Style.STROKE);
            hi.setStrokeWidth(one * 1.4f);
        }

        @Override protected void onBoundsChange(android.graphics.Rect b) {
            fill.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                    dark ? 0x1FFFFFFF : 0x80FFFFFF, dark ? 0x0FFFFFFF : 0x5EFFFFFF, Shader.TileMode.CLAMP));
            hi.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                    dark ? 0x40FFFFFF : 0xE6FFFFFF, 0x0DFFFFFF, Shader.TileMode.CLAMP));
        }

        @Override public void draw(Canvas cv) {
            android.graphics.Rect b = getBounds();
            RectF r = new RectF(b.left, b.top, b.right, b.bottom);
            cv.drawRoundRect(r, radius, radius, fill);
            RectF inner = new RectF(r.left + one, r.top + one, r.right - one, r.bottom - one);
            cv.drawRoundRect(inner, Math.max(0, radius - one), Math.max(0, radius - one), hi);
            cv.drawRoundRect(r, radius, radius, edge);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Subtle press scale, the way the reference app reacts to a tap. */
    public static void pressable(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View view, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    view.animate().scaleX(0.965f).scaleY(0.965f).setDuration(90).start();
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(140)
                            .setInterpolator(new DecelerateInterpolator()).start();
                }
                return false;
            }
        });
    }

    public static GradientDrawable pillBg(Context c, int from, int to, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{from, to});
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(dp(c, 1), 0x8CFFFFFF);
        return g;
    }

    /** Vertical gradient with the glossy highlight across the top half. */
    public static class GlossDrawable extends android.graphics.drawable.Drawable {
        private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float radius;
        private final int top, bottom;
        private final float one;

        public GlossDrawable(Context c, int topColor, int bottomColor, float radiusDp) {
            radius = dp(c, radiusDp);
            top = topColor; bottom = bottomColor;
            one = Math.max(1f, dp(c, 1));
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(one);
            edge.setColor(0x8CFFFFFF);
        }

        @Override protected void onBoundsChange(android.graphics.Rect b) {
            base.setShader(new LinearGradient(0, b.top, 0, b.bottom, top, bottom, Shader.TileMode.CLAMP));
            gloss.setShader(new LinearGradient(0, b.top, 0, b.top + (b.bottom - b.top) * 0.52f,
                    0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        }

        @Override public void draw(Canvas cv) {
            android.graphics.Rect b = getBounds();
            RectF r = new RectF(b.left, b.top, b.right, b.bottom);
            cv.drawRoundRect(r, radius, radius, base);
            cv.drawRoundRect(r, radius, radius, gloss);
            cv.drawRoundRect(r, radius, radius, edge);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    public static GlossDrawable gloss(Context c, int top, int bottom, float radiusDp) {
        return new GlossDrawable(c, top, bottom, radiusDp);
    }

    public static GradientDrawable round(int fill, int stroke, Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) g.setStroke(dp(c, 1), stroke);
        return g;
    }

    public static void glow(View v, Context c, int color, float elevationDp) {
        v.setElevation(dp(c, elevationDp));
        if (Build.VERSION.SDK_INT >= 28) {
            v.setOutlineAmbientShadowColor(color);
            v.setOutlineSpotShadowColor(color);
        }
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setClipChildren(false);
        l.setClipToPadding(false);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setClipChildren(false);
        l.setClipToPadding(false);
        return l;
    }

    /** Frosted glass card with a soft coloured shadow. */
    /** The one big container card that holds a whole screen. */
    public static LinearLayout shell(Context c) {
        LinearLayout l = col(c);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                dark ? new int[]{0x1AFFFFFF, 0x0DFFFFFF} : new int[]{0x59FFFFFF, 0x3DFFFFFF});
        g.setCornerRadius(dp(c, 32));
        g.setStroke(Math.max(2, dp(c, 1.5f)), dark ? 0x33FFFFFF : 0x99FFFFFF);
        l.setBackground(g);
        glow(l, c, 0x40504A78, 18);
        return l;
    }

    public static LinearLayout glass(Context c, float radiusDp, int glowColor) {
        LinearLayout l = col(c);
        l.setBackground(glassBg(c, radiusDp));
        glow(l, c, glowColor, 10);
        return l;
    }

    public static void pad(View v, Context c, float l, float t, float r, float b) {
        v.setPadding(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
    }

    /** Circular glass icon button; put a child view (chevron, glyph) inside. */
    public static FrameLayout iconButton(Context c, int sizeDp) {
        FrameLayout f = new FrameLayout(c);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xE6FFFFFF, 0x73FFFFFF});
        g.setShape(GradientDrawable.OVAL);
        g.setStroke(dp(c, 1), 0xF2FFFFFF);
        f.setBackground(g);
        glow(f, c, 0x66A46BFF, 8);
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return f;
    }

    public static TextView pillButton(Context c, String label, int from, int to, int textColor, int glowColor) {
        TextView t = tv(c, label, 14.5f, textColor, true);
        t.setGravity(Gravity.CENTER);
        t.setLetterSpacing(0.02f);
        t.setBackground(pillBg(c, from, to, 30));
        glow(t, c, glowColor, 14);
        return t;
    }

    public static View hline(Context c) {
        View v = new View(c);
        v.setBackgroundColor(0x66FFFFFF);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1))));
        return v;
    }

    public static View spacer(Context c, int h) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, h)));
        return v;
    }

    /** Chevron drawn with canvas. */
    public static class Chevron extends View {
        public boolean down = false;
        public int color = 0xFF4A4E60;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        public Chevron(Context c) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(dp(c, 2.2f));
        }

        @Override protected void onDraw(Canvas cv) {
            p.setColor(color);
            float w = getWidth(), h = getHeight();
            Path path = new Path();
            if (down) {
                path.moveTo(w * 0.30f, h * 0.42f);
                path.lineTo(w * 0.5f, h * 0.62f);
                path.lineTo(w * 0.70f, h * 0.42f);
            } else {
                path.moveTo(w * 0.60f, h * 0.28f);
                path.lineTo(w * 0.40f, h * 0.5f);
                path.lineTo(w * 0.60f, h * 0.72f);
            }
            cv.drawPath(path, p);
        }
    }

    /** Play/pause with an optional circular progress ring around it. */
    public static class RingPlay extends View {
        public boolean playing = false;
        public float progress = 0f;      // 0..1
        public boolean ring = true;
        private ValueAnimator anim;

        public void setProgressAnimated(float p) {
            if (anim != null) anim.cancel();
            final float from = progress;
            final float to = Math.max(0f, Math.min(1f, p));
            anim = ValueAnimator.ofFloat(from, to);
            anim.setDuration(420);
            anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) {
                    progress = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            anim.start();
        }
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);

        public RingPlay(Context c) {
            super(c);
            track.setStyle(Paint.Style.STROKE);
            track.setStrokeWidth(dp(c, 6));
            track.setColor(0x99FFFFFF);
            track.setStrokeCap(Paint.Cap.ROUND);
            arc.setStyle(Paint.Style.STROKE);
            arc.setStrokeWidth(dp(c, 6));
            arc.setColor(VIOLET);
            arc.setStrokeCap(Paint.Cap.ROUND);
            disc.setColor(0xF7FFFFFF);
            ink.setColor(VIOLET_DEEP);
        }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float rr = Math.min(w, h) / 2f - dp(getContext(), 3);
            if (ring) {
                cv.drawCircle(cx, cy, rr, track);
                RectF box = new RectF(cx - rr, cy - rr, cx + rr, cy + rr);
                cv.drawArc(box, -90, 360f * Math.max(0.002f, Math.min(1f, progress)), false, arc);
            }
            float inner = rr - dp(getContext(), 12);
            cv.drawCircle(cx, cy, inner, disc);
            if (playing) {
                float bw = inner * 0.20f, bh = inner * 0.62f, gap = inner * 0.14f;
                RectF a = new RectF(cx - gap - bw, cy - bh / 2, cx - gap, cy + bh / 2);
                RectF b = new RectF(cx + gap, cy - bh / 2, cx + gap + bw, cy + bh / 2);
                cv.drawRoundRect(a, bw / 2, bw / 2, ink);
                cv.drawRoundRect(b, bw / 2, bw / 2, ink);
            } else {
                Path p = new Path();
                float s = inner * 0.46f;
                p.moveTo(cx - s * 0.55f, cy - s);
                p.lineTo(cx + s * 0.95f, cy);
                p.lineTo(cx - s * 0.55f, cy + s);
                p.close();
                cv.drawPath(p, ink);
            }
        }
    }
}
