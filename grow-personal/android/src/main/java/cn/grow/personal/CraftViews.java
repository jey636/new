package cn.grow.personal;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.*;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.*;

/**
 * Pure Android Canvas UI Craft Library:
 * - Luminous Aurora flow background & multi-layer Liquid Glass frosted cards (Screenshot 1)
 * - Scenic atmospheric mountain/sky Todo cards (Video 00:00)
 * - Colored squircle settings icons & iOS/HarmonyOS toggle switches (Screenshot 1)
 * - Giant luminous focus timer ring with dual breathing halo & smooth sweep (Video 00:29)
 * - Animated weekly heatmap, habit ring, hourly bar chart, Bezier trend curve, donut chart
 */
public class CraftViews {

    interface OnPick { void onPick(String summary); }

    /** Calibrated editorial spring-physics curves (zero wobble / gentle overshoot detent) */
    static final Interpolator CALM_EASE = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
    static final Interpolator CALM_SPRING = new PathInterpolator(0.22f, 1.12f, 0.36f, 1f);

    /** Tactile spring press scale animation (returns false so click/long-click fire normally) */
    static void attachPressScale(View v) {
        if (v == null) return;
        v.setOnTouchListener((view, ev) -> {
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                view.animate().scaleX(0.965f).scaleY(0.965f).setDuration(85).setInterpolator(CALM_EASE).start();
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                view.animate().scaleX(1f).scaleY(1f).setDuration(190).setInterpolator(CALM_SPRING).start();
            }
            return false;
        });
    }

    /** Hue-matched soft ambient shadow (API 28+ colored outline shadows, never muddy black) */
    static void applyTintedShadow(View v, Themes th, float elevDp) {
        if (v == null || th == null) return;
        Context ctx = v.getContext();
        v.setElevation(dp(ctx, elevDp));
        if (Build.VERSION.SDK_INT >= 28) {
            int tint = th.dark ? 0xAA000000 : withAlpha(th.accent, 44);
            v.setOutlineAmbientShadowColor(tint);
            v.setOutlineSpotShadowColor(tint);
        }
    }

    /** True multi-layer Liquid Glass Drawable: frosted fill + top inner specular sheen + luminous rim + 1dp border */
    static class LiquidGlassDrawable extends Drawable {
        final int fillColor, strokeColor, radiusPx, strokePx;
        final boolean dark, strongSheen;
        final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint sheenP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint strokeP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint rimP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF rect = new RectF();
        final RectF strokeRect = new RectF();
        final Path clipPath = new Path();
        float lastW = -1, lastH = -1;
        Shader sheenSh, rimSh;

        LiquidGlassDrawable(int fillColor, int strokeColor, int radiusPx, int strokePx, boolean dark, boolean strongSheen) {
            this.fillColor = fillColor;
            this.strokeColor = strokeColor;
            this.radiusPx = radiusPx;
            this.strokePx = Math.max(1, strokePx);
            this.dark = dark;
            this.strongSheen = strongSheen;
            fillP.setStyle(Paint.Style.FILL);
            fillP.setColor(fillColor);
            sheenP.setStyle(Paint.Style.FILL);
            strokeP.setStyle(Paint.Style.STROKE);
            strokeP.setStrokeWidth(this.strokePx);
            strokeP.setColor(strokeColor);
            rimP.setStyle(Paint.Style.STROKE);
            rimP.setStrokeWidth(Math.max(1.5f, this.strokePx * 1.15f));
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            float w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            if (w != lastW || h != lastH || sheenSh == null) {
                lastW = w; lastH = h;
                rect.set(b);
                float half = strokePx * 0.5f;
                strokeRect.set(b.left + half, b.top + half, b.right - half, b.bottom - half);
                clipPath.reset();
                clipPath.addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW);
                int topAlpha = dark ? (strongSheen ? 26 : 16) : (strongSheen ? 88 : 56);
                sheenSh = new LinearGradient(0, b.top, 0, b.top + h * 0.48f,
                    withAlpha(Color.WHITE, topAlpha), 0x00FFFFFF, Shader.TileMode.CLAMP);
                int rimTop = dark ? (strongSheen ? 86 : 52) : (strongSheen ? 215 : 148);
                rimSh = new LinearGradient(0, b.top, 0, b.top + Math.min(h * 0.52f, radiusPx * 2.4f),
                    withAlpha(Color.WHITE, rimTop), 0x00FFFFFF, Shader.TileMode.CLAMP);
            }
            int save = canvas.save();
            canvas.clipPath(clipPath);
            canvas.drawRoundRect(rect, radiusPx, radiusPx, fillP);
            sheenP.setShader(sheenSh);
            canvas.drawRect(rect.left, rect.top, rect.right, rect.top + h * 0.48f, sheenP);
            sheenP.setShader(null);
            canvas.restoreToCount(save);

            canvas.drawRoundRect(strokeRect, radiusPx, radiusPx, strokeP);
            rimP.setShader(rimSh);
            canvas.drawRoundRect(strokeRect, radiusPx, radiusPx, rimP);
            rimP.setShader(null);
        }

        @Override public void getOutline(Outline outline) {
            Rect b = getBounds();
            if (!b.isEmpty()) outline.setRoundRect(b, radiusPx);
        }
        @Override public void setAlpha(int a) { fillP.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { fillP.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** Soft luminous pastel aurora background (Screenshot 1 "流光"), bounds-cached for zero per-frame shader allocations */
    static class AuroraBgDrawable extends Drawable {
        final Themes th;
        final boolean aurora;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int lastW = -1, lastH = -1;
        Shader sh1, sh2, sh3;
        AuroraBgDrawable(Themes th, boolean aurora) {
            this.th = th;
            this.aurora = aurora;
        }
        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            p.setShader(null);
            p.setColor(th.canvas);
            canvas.drawRect(b, p);
            if (!aurora) return;

            float r1 = Math.max(w, h) * 0.62f;
            float r2 = Math.max(w, h) * 0.58f;
            float r3 = Math.max(w, h) * 0.60f;
            if (w != lastW || h != lastH || sh1 == null) {
                lastW = w; lastH = h;
                sh1 = new RadialGradient(w * 0.14f, h * 0.12f, r1, th.auroraA, th.auroraA & 0x00FFFFFF, Shader.TileMode.CLAMP);
                sh2 = new RadialGradient(w * 0.88f, h * 0.34f, r2, th.auroraB, th.auroraB & 0x00FFFFFF, Shader.TileMode.CLAMP);
                sh3 = new RadialGradient(w * 0.25f, h * 0.84f, r3, th.auroraC, th.auroraC & 0x00FFFFFF, Shader.TileMode.CLAMP);
            }
            p.setShader(sh1);
            canvas.drawCircle(w * 0.14f, h * 0.12f, r1, p);
            p.setShader(sh2);
            canvas.drawCircle(w * 0.88f, h * 0.34f, r2, p);
            p.setShader(sh3);
            canvas.drawCircle(w * 0.25f, h * 0.84f, r3, p);
            p.setShader(null);
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /** Atmospheric Scenic Card Drawable (Video 00:00), bounds-cached for zero-jank 120Hz scrolling */
    static class ScenicCardDrawable extends Drawable {
        final Themes.Scene sc;
        final float radiusPx;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path clip = new Path();
        final Path farHill = new Path();
        final Path nearHill = new Path();
        final Path ridge = new Path();
        final Path snowCap = new Path();
        final Path fir = new Path();
        final RectF rect = new RectF();
        float lastW = -1, lastH = -1;
        Shader skySh, sunSh, veilSh;

        ScenicCardDrawable(Themes.Scene sc, float radiusPx) {
            this.sc = sc;
            this.radiusPx = radiusPx;
            fir.moveTo(0, -1);
            for (int i = 1; i <= 3; i++) {
                fir.lineTo(.055f * i, i / 3f - 1);
                fir.lineTo(.022f * i, i / 3f - 1);
            }
            fir.lineTo(.018f, .15f);
            fir.lineTo(-.018f, .15f);
            for (int i = 3; i >= 1; i--) {
                fir.lineTo(-.022f * i, i / 3f - 1);
                fir.lineTo(-.055f * i, i / 3f - 1);
            }
            fir.close();
        }

        private void rebuildCache(Rect b, float w, float h) {
            lastW = w; lastH = h;
            rect.set(b);
            clip.reset();
            clip.addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW);
            skySh = new LinearGradient(0, 0, w * 0.85f, h,
                new int[]{sc.top, sc.mid, sc.bottom}, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP);
            float sunX = w * (sc.style % 2 == 0 ? 0.76f : 0.64f);
            float sunY = h * 0.28f;
            sunSh = new RadialGradient(sunX, sunY, h * 0.95f, sc.accentGlow, sc.accentGlow & 0x00FFFFFF, Shader.TileMode.CLAMP);
            veilSh = new LinearGradient(0, 0, 0, h, 0x06000000, 0x20000000, Shader.TileMode.CLAMP);

            farHill.reset();
            farHill.moveTo(0, h);
            if (sc.style == 4 || sc.style == 1) {
                farHill.lineTo(w * 0.36f, h);
                farHill.lineTo(w * 0.56f, h * 0.24f);
                farHill.lineTo(w * 0.76f, h * 0.74f);
                farHill.lineTo(w * 0.88f, h * 0.52f);
                farHill.lineTo(w, h * 0.80f);
            } else {
                farHill.lineTo(0, h * 0.76f);
                farHill.cubicTo(w * 0.22f, h * 0.52f, w * 0.44f, h * 0.84f, w * 0.68f, h * 0.56f);
                farHill.cubicTo(w * 0.82f, h * 0.42f, w * 0.92f, h * 0.62f, w, h * 0.54f);
            }
            farHill.lineTo(w, h);
            farHill.close();

            nearHill.reset();
            nearHill.moveTo(0, h);
            if (sc.style == 4 || sc.style == 1) {
                nearHill.lineTo(w * 0.48f, h);
                nearHill.lineTo(w * 0.66f, h * 0.30f);
                nearHill.lineTo(w * 0.84f, h);
            } else {
                nearHill.lineTo(0, h * 0.88f);
                nearHill.cubicTo(w * 0.28f, h * 0.70f, w * 0.56f, h * 0.94f, w, h * 0.70f);
                nearHill.lineTo(w, h);
            }
            nearHill.close();

            ridge.reset();
            ridge.moveTo(w * .54f, h);
            ridge.lineTo(w * .54f, h * .62f);
            ridge.cubicTo(w * .68f, h * .42f, w * .74f, h * .55f, w * .82f, h * .39f);
            ridge.cubicTo(w * .90f, h * .28f, w * .94f, h * .41f, w, h * .24f);
            ridge.lineTo(w, h);
            ridge.close();

            snowCap.reset();
            snowCap.moveTo(w * 0.56f, h * 0.24f);
            snowCap.lineTo(w * 0.525f, h * 0.37f);
            snowCap.lineTo(w * 0.595f, h * 0.36f);
            snowCap.close();
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            float w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            if (w != lastW || h != lastH || skySh == null) rebuildCache(b, w, h);

            int save = canvas.save();
            canvas.clipPath(clip);

            p.setStyle(Paint.Style.FILL);
            p.setAlpha(255);
            p.setShader(skySh);
            canvas.drawRect(rect, p);

            float sunX = w * (sc.style % 2 == 0 ? 0.76f : 0.64f);
            p.setShader(sunSh);
            canvas.drawCircle(sunX, h * 0.28f, h * 0.95f, p);
            p.setShader(null);

            float unit = Math.min(w, h);
            p.setColor(0x24FFF1C3);
            canvas.drawCircle(w * .84f, h * .26f, unit * .137f, p);
            p.setColor(0xCCFFF0C9);
            canvas.drawCircle(w * .84f, h * .26f, unit * .089f, p);
            p.setColor(sc.hillFar | 0x80000000);
            canvas.drawPath(ridge, p);

            p.setColor(sc.hillFar);
            canvas.drawPath(farHill, p);
            p.setColor(sc.hillNear);
            canvas.drawPath(nearHill, p);
            if (sc.style == 4 || sc.style == 1) {
                // Crisp sunlit snow-peak facets on alpine cards (cached Path)
                p.setColor(0x52FFFFFF);
                canvas.drawPath(snowCap, p);
            } else if (sc.style == 3 || sc.style == 5) {
                // Subtle twilight stars
                p.setColor(0x88FFFFFF);
                canvas.drawCircle(w * 0.62f, h * 0.20f, Math.max(1.6f, unit * 0.015f), p);
                canvas.drawCircle(w * 0.72f, h * 0.14f, Math.max(1.2f, unit * 0.011f), p);
                canvas.drawCircle(w * 0.51f, h * 0.27f, Math.max(1.1f, unit * 0.010f), p);
            }
            p.setColor(0x61304557);
            for (int i = 0; i < 34; i++) {
                float x = w * (.63f + .012f * i);
                float y = h * (.78f - .22f * i / 33 + .023f * (float)Math.sin(i * .46f));
                float height = unit * (.08f + .12f * ((i * 17) % 11) / 10f);
                canvas.save();
                canvas.translate(x, y);
                canvas.scale(height, height);
                canvas.drawPath(fir, p);
                canvas.restore();
            }

            if (sc.style == 2) {
                // Delicate minimalist flying birds on mint breeze card
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1.8f, h * 0.015f));
                p.setColor(0x55224A45);
                canvas.drawArc(w * 0.42f, h * 0.36f, w * 0.46f, h * 0.42f, 200, 120, false, p);
                canvas.drawArc(w * 0.46f, h * 0.36f, w * 0.50f, h * 0.42f, 220, 120, false, p);
                canvas.drawArc(w * 0.53f, h * 0.25f, w * 0.56f, h * 0.30f, 200, 120, false, p);
                canvas.drawArc(w * 0.56f, h * 0.25f, w * 0.59f, h * 0.30f, 220, 120, false, p);
                p.setStyle(Paint.Style.FILL);
            }

            p.setAlpha(255);
            p.setShader(veilSh);
            canvas.drawRect(rect, p);
            p.setShader(null);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, radiusPx * 0.08f));
            p.setColor(0x40FFFFFF);
            canvas.drawRoundRect(rect, radiusPx, radiusPx, p);
            canvas.restoreToCount(save);
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Full-Screen Scenic Backdrop for Immersive FocusActivity (bounds-cached shaders) */
    static class FullSceneDrawable extends Drawable {
        final Themes.Scene sc;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path hill = new Path();
        float lastW = -1, lastH = -1;
        Shader skySh, glowSh, veilSh;
        FullSceneDrawable(Themes.Scene sc) { this.sc = sc; }
        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            float w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            if (w != lastW || h != lastH || skySh == null) {
                lastW = w; lastH = h;
                skySh = new LinearGradient(0, 0, w * 0.35f, h,
                    new int[]{sc.top, sc.mid, sc.bottom}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
                glowSh = new RadialGradient(w * 0.5f, h * 0.44f, w * 0.92f, sc.accentGlow, sc.accentGlow & 0x00FFFFFF, Shader.TileMode.CLAMP);
                veilSh = new LinearGradient(0, 0, 0, h, 0x9C0A253A, 0xAB0D263B, Shader.TileMode.CLAMP);
                hill.reset();
                hill.moveTo(0, h);
                hill.lineTo(0, h * 0.80f);
                hill.cubicTo(w * 0.25f, h * 0.73f, w * 0.55f, h * 0.86f, w, h * 0.76f);
                hill.lineTo(w, h);
                hill.close();
            }
            p.setStyle(Paint.Style.FILL);
            p.setAlpha(255);
            p.setShader(skySh);
            canvas.drawRect(b, p);
            p.setShader(glowSh);
            canvas.drawCircle(w * 0.5f, h * 0.44f, w * 0.92f, p);
            p.setShader(null);
            p.setColor(0x20FFFFFF);
            canvas.drawOval(-w * 0.1f, h * 0.68f, w * 0.65f, h * 0.88f, p);
            canvas.drawOval(w * 0.35f, h * 0.72f, w * 1.15f, h * 0.94f, p);
            p.setColor(sc.hillFar);
            canvas.drawPath(hill, p);
            p.setAlpha(255);
            p.setShader(veilSh);
            canvas.drawRect(b, p);
            p.setShader(null);
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /** Crisp Colored Squircle Settings Icon (Screenshot 1 style, cached gradient & path) */
    static class SquircleIconView extends View {
        final int bgColor;
        final String glyph; // palette, sparkle, font, glass, back, home, clock, backup, sound, bell, info, chart
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint s = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();
        final Path gp = new Path();
        float lastW = -1, lastH = -1;
        Shader bgSh;

        SquircleIconView(Context c, int bgColor, String glyph) {
            super(c);
            this.bgColor = bgColor;
            this.glyph = glyph;
            s.setStyle(Paint.Style.STROKE);
            s.setColor(Color.WHITE);
            s.setStrokeCap(Paint.Cap.ROUND);
            s.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float rad = w * 0.28f;
            if (w != lastW || h != lastH || bgSh == null) {
                lastW = w; lastH = h;
                r.set(0, 0, w, h);
                bgSh = new LinearGradient(0, 0, w, h, blend(bgColor, Color.WHITE, 0.16f), bgColor, Shader.TileMode.CLAMP);
            }
            p.setStyle(Paint.Style.FILL);
            p.setShader(bgSh);
            canvas.drawRoundRect(r, rad, rad, p);
            p.setShader(null);

            float cx = w * 0.5f, cy = h * 0.5f, u = w * 0.24f;
            s.setStrokeWidth(Math.max(2f, w * 0.068f));
            p.setColor(Color.WHITE);

            if ("search".equals(glyph)) {
                canvas.drawCircle(cx - u * .2f, cy - u * .2f, u * .78f, s);
                canvas.drawLine(cx + u * .38f, cy + u * .38f, cx + u * 1.06f, cy + u * 1.06f, s);
            } else if ("palette".equals(glyph)) {
                canvas.drawCircle(cx, cy, u * 1.1f, s);
                canvas.drawCircle(cx - u * 0.42f, cy - u * 0.25f, u * 0.19f, p);
                canvas.drawCircle(cx + u * 0.12f, cy - u * 0.46f, u * 0.19f, p);
                canvas.drawCircle(cx + u * 0.48f, cy + u * 0.05f, u * 0.19f, p);
            } else if ("sparkle".equals(glyph) || "glass".equals(glyph)) {
                gp.reset();
                gp.moveTo(cx, cy - u * 1.2f);
                gp.quadTo(cx, cy, cx + u * 1.2f, cy);
                gp.quadTo(cx, cy, cx, cy + u * 1.2f);
                gp.quadTo(cx, cy, cx - u * 1.2f, cy);
                gp.quadTo(cx, cy, cx, cy - u * 1.2f);
                canvas.drawPath(gp, p);
            } else if ("font".equals(glyph)) {
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
                p.setTextSize(w * 0.42f);
                Paint.FontMetrics fm = p.getFontMetrics();
                canvas.drawText("TT", cx, cy - (fm.ascent + fm.descent) / 2f, p);
            } else if ("back".equals(glyph)) {
                gp.reset();
                gp.moveTo(cx - u * 0.2f, cy - u * 0.7f);
                gp.lineTo(cx - u * 0.95f, cy);
                gp.lineTo(cx - u * 0.2f, cy + u * 0.7f);
                canvas.drawPath(gp, s);
                canvas.drawLine(cx - u * 0.85f, cy, cx + u * 0.85f, cy, s);
            } else if ("home".equals(glyph)) {
                gp.reset();
                gp.moveTo(cx - u, cy + u * 0.05f);
                gp.lineTo(cx, cy - u * 0.95f);
                gp.lineTo(cx + u, cy + u * 0.05f);
                canvas.drawPath(gp, s);
                canvas.drawRect(cx - u * 0.65f, cy + u * 0.05f, cx + u * 0.65f, cy + u * 0.95f, s);
            } else if ("clock".equals(glyph)) {
                canvas.drawCircle(cx, cy, u * 1.05f, s);
                canvas.drawLine(cx, cy, cx, cy - u * 0.6f, s);
                canvas.drawLine(cx, cy, cx + u * 0.55f, cy + u * 0.25f, s);
            } else if ("backup".equals(glyph)) {
                canvas.drawRoundRect(cx - u * 0.9f, cy - u * 0.7f, cx + u * 0.9f, cy + u * 0.8f, u * 0.25f, u * 0.25f, s);
                canvas.drawLine(cx, cy - u * 0.25f, cx, cy + u * 0.45f, s);
                canvas.drawLine(cx - u * 0.35f, cy + u * 0.1f, cx, cy + u * 0.45f, s);
                canvas.drawLine(cx + u * 0.35f, cy + u * 0.1f, cx, cy + u * 0.45f, s);
            } else if ("dock".equals(glyph)) {
                canvas.drawRoundRect(cx - u * 0.92f, cy - u * 0.72f, cx + u * 0.92f, cy + u * 0.72f, u * 0.24f, u * 0.24f, s);
                canvas.drawLine(cx - u * 0.32f, cy - u * 0.42f, cx - u * 0.32f, cy + u * 0.42f, s);
                canvas.drawLine(cx + u * 0.32f, cy - u * 0.42f, cx + u * 0.32f, cy + u * 0.42f, s);
            } else if ("key".equals(glyph)) {
                canvas.drawCircle(cx - u * 0.32f, cy, u * 0.44f, s);
                canvas.drawLine(cx + u * 0.12f, cy, cx + u * 0.95f, cy, s);
                canvas.drawLine(cx + u * 0.58f, cy, cx + u * 0.58f, cy + u * 0.36f, s);
                canvas.drawLine(cx + u * 0.88f, cy, cx + u * 0.88f, cy + u * 0.36f, s);
            } else if ("widget".equals(glyph)) {
                float g = u * 0.14f, b = u * 0.82f;
                canvas.drawRoundRect(cx - b, cy - b, cx - g, cy - g, u * 0.18f, u * 0.18f, s);
                canvas.drawRoundRect(cx + g, cy - b, cx + b, cy - g, u * 0.18f, u * 0.18f, s);
                canvas.drawRoundRect(cx - b, cy + g, cx - g, cy + b, u * 0.18f, u * 0.18f, s);
                canvas.drawRoundRect(cx + g, cy + g, cx + b, cy + b, u * 0.18f, u * 0.18f, s);
            } else if ("update".equals(glyph)) {
                canvas.drawRoundRect(cx - u * 0.72f, cy - u * 0.98f, cx + u * 0.72f, cy + u * 0.98f, u * 0.28f, u * 0.28f, s);
                canvas.drawLine(cx, cy - u * 0.42f, cx, cy + u * 0.42f, s);
                canvas.drawLine(cx - u * 0.34f, cy + u * 0.08f, cx, cy + u * 0.42f, s);
                canvas.drawLine(cx + u * 0.34f, cy + u * 0.08f, cx, cy + u * 0.42f, s);
            } else if ("bell".equals(glyph)) {
                canvas.drawArc(cx - u * 0.8f, cy - u * 0.95f, cx + u * 0.8f, cy + u * 0.65f, 180, 180, false, s);
                canvas.drawLine(cx - u * 0.95f, cy + u * 0.45f, cx + u * 0.95f, cy + u * 0.45f, s);
                canvas.drawCircle(cx, cy + u * 0.85f, u * 0.18f, p);
            } else if ("chart".equals(glyph)) {
                canvas.drawLine(cx - u * 0.7f, cy + u * 0.75f, cx - u * 0.7f, cy + u * 0.05f, s);
                canvas.drawLine(cx, cy + u * 0.75f, cx, cy - u * 0.75f, s);
                canvas.drawLine(cx + u * 0.7f, cy + u * 0.75f, cx + u * 0.7f, cy - u * 0.25f, s);
            } else if ("sound".equals(glyph)) {
                canvas.drawLine(cx - u * 0.7f, cy - u * 0.3f, cx - u * 0.7f, cy + u * 0.3f, s);
                canvas.drawLine(cx - u * 0.25f, cy - u * 0.85f, cx - u * 0.25f, cy + u * 0.85f, s);
                canvas.drawLine(cx + u * 0.25f, cy - u * 0.55f, cx + u * 0.25f, cy + u * 0.55f, s);
                canvas.drawLine(cx + u * 0.7f, cy - u * 0.25f, cx + u * 0.7f, cy + u * 0.25f, s);
            } else {
                canvas.drawCircle(cx, cy, u * 0.95f, s);
                canvas.drawCircle(cx, cy, u * 0.22f, p);
            }
        }
    }

    /** Crisp animated iOS/HarmonyOS-style pill toggle switch (180ms smooth slide + color blend) */
    static class GlassSwitchView extends View {
        boolean checked;
        float pos; // 0f = off, 1f = on
        ValueAnimator anim;
        final int onColor, offColor;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();

        GlassSwitchView(Context c, boolean checked, int onColor, int offColor) {
            super(c);
            this.checked = checked;
            this.pos = checked ? 1f : 0f;
            this.onColor = onColor;
            this.offColor = offColor;
        }
        void setChecked(boolean v) {
            if (this.checked == v) return;
            this.checked = v;
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(pos, v ? 1f : 0f);
            anim.setDuration(180);
            anim.setInterpolator(new DecelerateInterpolator());
            anim.addUpdateListener(a -> { pos = (Float) a.getAnimatedValue(); invalidate(); });
            anim.start();
        }
        @Override protected void onDetachedFromWindow() {
            if (anim != null) anim.cancel();
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            r.set(0, 0, w, h);
            int trackOff = Color.luminance(offColor) > 0.5f ? blend(offColor, 0xFFC5D0E0, 0.42f) : offColor;
            p.setStyle(Paint.Style.FILL);
            p.setColor(blend(trackOff, onColor, pos));
            canvas.drawRoundRect(r, h / 2f, h / 2f, p);
            float pad = h * 0.1f;
            float thumbR = (h - pad * 2f) / 2f;
            float minX = pad + thumbR, maxX = w - pad - thumbR;
            float tx = minX + (maxX - minX) * pos;
            p.setColor(0x2A000000);
            canvas.drawCircle(tx, h / 2f + 1.8f, thumbR, p);
            p.setColor(Color.WHITE);
            canvas.drawCircle(tx, h / 2f, thumbR, p);
        }
    }

    /** Pure Canvas Optically-Centered Action Glyph View (eliminates Unicode/emoji font baseline shifts) */
    static class ActionGlyphView extends View {
        String kind;
        int color;
        final Paint s = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path = new Path();

        ActionGlyphView(Context c, String kind, int color) {
            super(c);
            this.kind = kind;
            this.color = color;
            s.setStyle(Paint.Style.STROKE);
            s.setStrokeCap(Paint.Cap.ROUND);
            s.setStrokeJoin(Paint.Join.ROUND);
            f.setStyle(Paint.Style.FILL);
        }

        void update(String nextKind, int nextColor) {
            this.kind = nextKind;
            this.color = nextColor;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w * 0.5f, cy = h * 0.5f, u = Math.min(w, h) * 0.34f;
            s.setColor(color);
            f.setColor(color);
            s.setStrokeWidth(Math.max(2f, Math.min(w, h) * 0.095f));

            if ("plus".equals(kind)) {
                canvas.drawLine(cx - u * 0.85f, cy, cx + u * 0.85f, cy, s);
                canvas.drawLine(cx, cy - u * 0.85f, cx, cy + u * 0.85f, s);
            } else if ("more".equals(kind)) {
                float r = Math.max(1.8f, u * 0.19f);
                canvas.drawCircle(cx, cy - u * 0.72f, r, f);
                canvas.drawCircle(cx, cy, r, f);
                canvas.drawCircle(cx, cy + u * 0.72f, r, f);
            } else if ("clock".equals(kind)) {
                canvas.drawCircle(cx, cy, u * 0.92f, s);
                canvas.drawLine(cx, cy, cx, cy - u * 0.52f, s);
                canvas.drawLine(cx, cy, cx + u * 0.44f, cy + u * 0.24f, s);
            } else if ("sun".equals(kind)) {
                canvas.drawCircle(cx, cy, u * 0.46f, s);
                for (int i = 0; i < 8; i++) {
                    double a = Math.toRadians(i * 45);
                    float c1 = (float) Math.cos(a), s1 = (float) Math.sin(a);
                    canvas.drawLine(cx + c1 * u * 0.72f, cy + s1 * u * 0.72f, cx + c1 * u * 0.96f, cy + s1 * u * 0.96f, s);
                }
            } else if ("moon".equals(kind)) {
                canvas.drawArc(cx - u * 0.82f, cy - u * 0.82f, cx + u * 0.82f, cy + u * 0.82f, 35, 250, false, s);
            } else if ("sound".equals(kind)) {
                canvas.drawLine(cx - u * 0.72f, cy - u * 0.30f, cx - u * 0.72f, cy + u * 0.30f, s);
                canvas.drawLine(cx - u * 0.24f, cy - u * 0.82f, cx - u * 0.24f, cy + u * 0.82f, s);
                canvas.drawLine(cx + u * 0.24f, cy - u * 0.54f, cx + u * 0.24f, cy + u * 0.54f, s);
                canvas.drawLine(cx + u * 0.72f, cy - u * 0.26f, cx + u * 0.72f, cy + u * 0.26f, s);
            } else if ("pause".equals(kind)) {
                canvas.drawLine(cx - u * 0.38f, cy - u * 0.72f, cx - u * 0.38f, cy + u * 0.72f, s);
                canvas.drawLine(cx + u * 0.38f, cy - u * 0.72f, cx + u * 0.38f, cy + u * 0.72f, s);
            } else if ("play".equals(kind)) {
                path.reset();
                path.moveTo(cx - u * 0.44f, cy - u * 0.74f);
                path.lineTo(cx + u * 0.68f, cy);
                path.lineTo(cx - u * 0.44f, cy + u * 0.74f);
                path.close();
                canvas.drawPath(path, f);
            } else if ("reset".equals(kind)) {
                canvas.drawArc(cx - u * 0.82f, cy - u * 0.82f, cx + u * 0.82f, cy + u * 0.82f, -45, 285, false, s);
                canvas.drawLine(cx + u * 0.24f, cy - u * 0.84f, cx + u * 0.68f, cy - u * 0.54f, s);
            } else if ("stop".equals(kind)) {
                canvas.drawRoundRect(cx - u * 0.62f, cy - u * 0.62f, cx + u * 0.62f, cy + u * 0.62f, u * 0.20f, u * 0.20f, f);
            } else if ("pen".equals(kind)) {
                canvas.drawLine(cx - u * 0.68f, cy + u * 0.68f, cx + u * 0.64f, cy - u * 0.64f, s);
                canvas.drawLine(cx - u * 0.72f, cy + u * 0.76f, cx - u * 0.18f, cy + u * 0.76f, s);
            } else if ("list".equals(kind)) {
                canvas.drawLine(cx - u * 0.78f, cy - u * 0.56f, cx + u * 0.78f, cy - u * 0.56f, s);
                canvas.drawLine(cx - u * 0.78f, cy, cx + u * 0.78f, cy, s);
                canvas.drawLine(cx - u * 0.78f, cy + u * 0.56f, cx + u * 0.42f, cy + u * 0.56f, s);
            } else if ("pie".equals(kind)) {
                canvas.drawCircle(cx, cy, u * 0.88f, s);
                canvas.drawLine(cx, cy, cx, cy - u * 0.88f, s);
                canvas.drawLine(cx, cy, cx + u * 0.72f, cy + u * 0.44f, s);
            } else if ("bolt".equals(kind)) {
                path.reset();
                path.moveTo(cx + u * 0.12f, cy - u * 0.92f);
                path.lineTo(cx - u * 0.58f, cy + u * 0.08f);
                path.lineTo(cx + u * 0.04f, cy + u * 0.08f);
                path.lineTo(cx - u * 0.14f, cy + u * 0.92f);
                path.lineTo(cx + u * 0.58f, cy - u * 0.08f);
                path.lineTo(cx - u * 0.04f, cy - u * 0.08f);
                path.close();
                canvas.drawPath(path, f);
            }
        }
    }

    /** Customizable Vector Tab Icon for Bottom Dock (5 tabs x 4 variants x 3 render styles, strictly centered at cx, cy) */
    static class DockIconView extends View {
        final int kind;        // 0=todo, 1=sets, 2=stats, 3=journal, 4=me
        final int variant;     // 0..3 user-chosen icon shape
        final int renderStyle; // 0=line, 1=filled when active, 2=duotone glass
        boolean active;
        int color;
        final Paint s = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint duo = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path = new Path();

        DockIconView(Context c, int kind, int color) {
            this(c, kind, Store.getDockIconVariant(c, kind), Store.getDockRenderStyle(c), true, color);
        }

        DockIconView(Context c, int kind, int variant, int renderStyle, boolean active, int color) {
            super(c);
            this.kind = kind;
            this.variant = Math.max(0, Math.min(3, variant));
            this.renderStyle = Math.max(0, Math.min(2, renderStyle));
            s.setStyle(Paint.Style.STROKE);
            s.setStrokeCap(Paint.Cap.ROUND);
            s.setStrokeJoin(Paint.Join.ROUND);
            f.setStyle(Paint.Style.FILL);
            duo.setStyle(Paint.Style.FILL);
            updateState(active, color);
        }

        void updateState(boolean active, int color) {
            this.active = active;
            this.color = color;
            s.setColor(color);
            f.setColor(color);
            duo.setColor(withAlpha(color, active ? 62 : 28));
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w * 0.5f, cy = h * 0.5f, u = Math.min(w, h) * 0.36f;
            float sw = Math.max(2.1f, Math.min(w, h) * 0.092f);
            s.setStrokeWidth(sw);
            boolean solid = (renderStyle == 1 && active);
            boolean tone = (renderStyle == 2);

            if (kind == 0) { // ---- Tab 0: 待办 ----
                if (variant == 0) { // 双横线 (geometrically centered!)
                    if (tone || solid) canvas.drawRoundRect(cx - u * 0.92f, cy - u * 0.80f, cx + u * 0.92f, cy + u * 0.80f, u * 0.28f, u * 0.28f, duo);
                    canvas.drawLine(cx - u * 0.68f, cy - u * 0.34f, cx + u * 0.68f, cy - u * 0.34f, s);
                    canvas.drawLine(cx - u * 0.68f, cy + u * 0.34f, cx + u * 0.68f, cy + u * 0.34f, s);
                } else if (variant == 1) { // 勾选框
                    if (tone) canvas.drawRoundRect(cx - u * 0.84f, cy - u * 0.84f, cx + u * 0.84f, cy + u * 0.84f, u * 0.28f, u * 0.28f, duo);
                    canvas.drawRoundRect(cx - u * 0.84f, cy - u * 0.84f, cx + u * 0.84f, cy + u * 0.84f, u * 0.28f, u * 0.28f, s);
                    path.reset();
                    path.moveTo(cx - u * 0.42f, cy + u * 0.02f);
                    path.lineTo(cx - u * 0.10f, cy + u * 0.34f);
                    path.lineTo(cx + u * 0.46f, cy - u * 0.28f);
                    canvas.drawPath(path, s);
                } else if (variant == 2) { // 新芽叶
                    path.reset();
                    path.moveTo(cx - u * 0.72f, cy + u * 0.72f);
                    path.quadTo(cx - u * 0.78f, cy - u * 0.72f, cx + u * 0.76f, cy - u * 0.76f);
                    path.quadTo(cx + u * 0.72f, cy + u * 0.78f, cx - u * 0.72f, cy + u * 0.72f);
                    if (solid) canvas.drawPath(path, f);
                    else {
                        if (tone) canvas.drawPath(path, duo);
                        canvas.drawPath(path, s);
                    }
                    if (!solid) canvas.drawLine(cx - u * 0.68f, cy + u * 0.68f, cx + u * 0.24f, cy - u * 0.24f, s);
                } else { // 专注钟
                    if (tone) canvas.drawCircle(cx, cy + u * 0.06f, u * 0.82f, duo);
                    canvas.drawCircle(cx, cy + u * 0.06f, u * 0.82f, s);
                    canvas.drawLine(cx - u * 0.32f, cy - u * 0.92f, cx + u * 0.32f, cy - u * 0.92f, s);
                    canvas.drawLine(cx, cy + u * 0.06f, cx + u * 0.36f, cy - u * 0.26f, s);
                }
            } else if (kind == 1) { // ---- Tab 1: 待办集 ----
                if (variant == 0) { // 三叠线 (centered dots + lines)
                    if (tone) canvas.drawRoundRect(cx - u * 0.92f, cy - u * 0.84f, cx + u * 0.92f, cy + u * 0.84f, u * 0.26f, u * 0.26f, duo);
                    float r = sw * 0.62f;
                    for (int row = -1; row <= 1; row++) {
                        float ry = cy + row * u * 0.56f;
                        canvas.drawCircle(cx - u * 0.72f, ry, r, f);
                        canvas.drawLine(cx - u * 0.34f, ry, cx + u * 0.78f, ry, s);
                    }
                } else if (variant == 1) { // 四宫格
                    float g = u * 0.14f, b = u * 0.84f;
                    Paint boxP = solid ? f : s;
                    if (tone && !solid) {
                        canvas.drawRoundRect(cx - b, cy - b, cx - g, cy - g, u * 0.2f, u * 0.2f, duo);
                        canvas.drawRoundRect(cx + g, cy + g, cx + b, cy + b, u * 0.2f, u * 0.2f, duo);
                    }
                    canvas.drawRoundRect(cx - b, cy - b, cx - g, cy - g, u * 0.2f, u * 0.2f, boxP);
                    canvas.drawRoundRect(cx + g, cy - b, cx + b, cy - g, u * 0.2f, u * 0.2f, s);
                    canvas.drawRoundRect(cx - b, cy + g, cx - g, cy + b, u * 0.2f, u * 0.2f, s);
                    canvas.drawRoundRect(cx + g, cy + g, cx + b, cy + b, u * 0.2f, u * 0.2f, boxP);
                } else if (variant == 2) { // 归档夹
                    path.reset();
                    path.moveTo(cx - u * 0.88f, cy - u * 0.68f);
                    path.lineTo(cx - u * 0.22f, cy - u * 0.68f);
                    path.lineTo(cx - u * 0.02f, cy - u * 0.42f);
                    path.lineTo(cx + u * 0.88f, cy - u * 0.42f);
                    path.lineTo(cx + u * 0.88f, cy + u * 0.72f);
                    path.lineTo(cx - u * 0.88f, cy + u * 0.72f);
                    path.close();
                    if (solid) canvas.drawPath(path, f);
                    else {
                        if (tone) canvas.drawPath(path, duo);
                        canvas.drawPath(path, s);
                    }
                } else { // 星标集
                    path.reset();
                    path.moveTo(cx - u * 0.64f, cy - u * 0.86f);
                    path.lineTo(cx + u * 0.64f, cy - u * 0.86f);
                    path.lineTo(cx + u * 0.64f, cy + u * 0.86f);
                    path.lineTo(cx, cy + u * 0.36f);
                    path.lineTo(cx - u * 0.64f, cy + u * 0.86f);
                    path.close();
                    if (solid) canvas.drawPath(path, f);
                    else {
                        if (tone) canvas.drawPath(path, duo);
                        canvas.drawPath(path, s);
                    }
                }
            } else if (kind == 2) { // ---- Tab 2: 统计 ----
                if (variant == 0) { // 扇形图
                    if (tone) canvas.drawArc(cx - u * 0.88f, cy - u * 0.88f, cx + u * 0.88f, cy + u * 0.88f, -90, 125, true, duo);
                    canvas.drawCircle(cx, cy, u * 0.88f, s);
                    canvas.drawLine(cx, cy, cx, cy - u * 0.88f, s);
                    canvas.drawLine(cx, cy, cx + u * 0.72f, cy + u * 0.48f, s);
                } else if (variant == 1) { // 柱状图
                    if (tone) canvas.drawRoundRect(cx - u * 0.90f, cy - u * 0.86f, cx + u * 0.90f, cy + u * 0.86f, u * 0.24f, u * 0.24f, duo);
                    canvas.drawLine(cx - u * 0.56f, cy + u * 0.72f, cx - u * 0.56f, cy + u * 0.08f, s);
                    canvas.drawLine(cx, cy + u * 0.72f, cx, cy - u * 0.72f, s);
                    canvas.drawLine(cx + u * 0.56f, cy + u * 0.72f, cx + u * 0.56f, cy - u * 0.32f, s);
                } else if (variant == 2) { // 趋势线
                    if (tone) canvas.drawRoundRect(cx - u * 0.90f, cy - u * 0.84f, cx + u * 0.90f, cy + u * 0.84f, u * 0.24f, u * 0.24f, duo);
                    path.reset();
                    path.moveTo(cx - u * 0.80f, cy + u * 0.46f);
                    path.lineTo(cx - u * 0.24f, cy - u * 0.14f);
                    path.lineTo(cx + u * 0.18f, cy + u * 0.22f);
                    path.lineTo(cx + u * 0.78f, cy - u * 0.48f);
                    canvas.drawPath(path, s);
                    canvas.drawCircle(cx + u * 0.78f, cy - u * 0.48f, sw * 0.7f, f);
                } else { // 圆环图
                    if (tone) canvas.drawCircle(cx, cy, u * 0.86f, duo);
                    canvas.drawCircle(cx, cy, u * 0.86f, s);
                    canvas.drawCircle(cx, cy, u * 0.36f, solid ? f : s);
                }
            } else if (kind == 3) { // ---- Tab 3: 手记 ----
                if (variant == 0) { // 日历本 (strictly centered top/bottom!)
                    if (tone) canvas.drawRoundRect(cx - u * 0.84f, cy - u * 0.78f, cx + u * 0.84f, cy + u * 0.82f, u * 0.24f, u * 0.24f, duo);
                    canvas.drawRoundRect(cx - u * 0.84f, cy - u * 0.78f, cx + u * 0.84f, cy + u * 0.82f, u * 0.24f, u * 0.24f, s);
                    canvas.drawLine(cx - u * 0.84f, cy - u * 0.24f, cx + u * 0.84f, cy - u * 0.24f, s);
                    canvas.drawCircle(cx - u * 0.30f, cy + u * 0.28f, u * 0.14f, f);
                    canvas.drawCircle(cx + u * 0.30f, cy + u * 0.28f, u * 0.14f, f);
                } else if (variant == 1) { // 书页签
                    if (tone) canvas.drawRoundRect(cx - u * 0.86f, cy - u * 0.74f, cx + u * 0.86f, cy + u * 0.74f, u * 0.20f, u * 0.20f, duo);
                    canvas.drawRoundRect(cx - u * 0.86f, cy - u * 0.74f, cx + u * 0.86f, cy + u * 0.74f, u * 0.20f, u * 0.20f, s);
                    canvas.drawLine(cx, cy - u * 0.72f, cx, cy + u * 0.72f, s);
                } else if (variant == 2) { // 钢笔尖
                    path.reset();
                    path.moveTo(cx, cy - u * 0.88f);
                    path.lineTo(cx + u * 0.64f, cy + u * 0.16f);
                    path.lineTo(cx + u * 0.34f, cy + u * 0.84f);
                    path.lineTo(cx - u * 0.34f, cy + u * 0.84f);
                    path.lineTo(cx - u * 0.64f, cy + u * 0.16f);
                    path.close();
                    if (tone) canvas.drawPath(path, duo);
                    canvas.drawPath(path, s);
                    canvas.drawLine(cx, cy - u * 0.84f, cx, cy + u * 0.08f, s);
                } else { // 时光轴
                    canvas.drawLine(cx - u * 0.50f, cy - u * 0.80f, cx - u * 0.50f, cy + u * 0.80f, s);
                    canvas.drawCircle(cx - u * 0.50f, cy - u * 0.38f, u * 0.20f, f);
                    canvas.drawCircle(cx - u * 0.50f, cy + u * 0.38f, u * 0.20f, f);
                    canvas.drawLine(cx - u * 0.06f, cy - u * 0.38f, cx + u * 0.78f, cy - u * 0.38f, s);
                    canvas.drawLine(cx - u * 0.06f, cy + u * 0.38f, cx + u * 0.58f, cy + u * 0.38f, s);
                }
            } else { // ---- Tab 4: 我的 ----
                if (variant == 0) { // 人物像 (optically centered head + shoulders!)
                    if (solid) {
                        canvas.drawCircle(cx, cy - u * 0.36f, u * 0.40f, f);
                        canvas.drawArc(cx - u * 0.82f, cy + u * 0.18f, cx + u * 0.82f, cy + u * 1.48f, 185, 170, true, f);
                    } else {
                        if (tone) canvas.drawCircle(cx, cy - u * 0.36f, u * 0.40f, duo);
                        canvas.drawCircle(cx, cy - u * 0.36f, u * 0.40f, s);
                        canvas.drawArc(cx - u * 0.82f, cy + u * 0.22f, cx + u * 0.82f, cy + u * 1.46f, 192, 156, false, s);
                    }
                } else if (variant == 1) { // 微笑脸
                    if (tone) canvas.drawCircle(cx, cy, u * 0.88f, duo);
                    canvas.drawCircle(cx, cy, u * 0.88f, s);
                    canvas.drawCircle(cx - u * 0.30f, cy - u * 0.18f, sw * 0.58f, f);
                    canvas.drawCircle(cx + u * 0.30f, cy - u * 0.18f, sw * 0.58f, f);
                    canvas.drawArc(cx - u * 0.42f, cy - u * 0.14f, cx + u * 0.42f, cy + u * 0.48f, 20, 140, false, s);
                } else if (variant == 2) { // 心流石
                    path.reset();
                    path.moveTo(cx, cy - u * 0.88f);
                    path.lineTo(cx + u * 0.82f, cy);
                    path.lineTo(cx, cy + u * 0.88f);
                    path.lineTo(cx - u * 0.82f, cy);
                    path.close();
                    if (solid) canvas.drawPath(path, f);
                    else {
                        if (tone) canvas.drawPath(path, duo);
                        canvas.drawPath(path, s);
                    }
                } else { // 四角星
                    path.reset();
                    path.moveTo(cx, cy - u * 0.92f);
                    path.quadTo(cx, cy, cx + u * 0.92f, cy);
                    path.quadTo(cx, cy, cx, cy + u * 0.92f);
                    path.quadTo(cx, cy, cx - u * 0.92f, cy);
                    path.quadTo(cx, cy, cx, cy - u * 0.92f);
                    if (solid) canvas.drawPath(path, f);
                    else {
                        if (tone) canvas.drawPath(path, duo);
                        canvas.drawPath(path, s);
                    }
                }
            }
        }
    }

    /** Giant Luminous Focus Circle with dual breathing aura & smooth arc interpolation */
    static class ImmersiveRingView extends View {
        final Paint auraP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint haloP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint trackP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint arcP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint textP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint subP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF oval = new RectF();
        float pct = 0f;
        float displayPct = 0f;
        float breath = 0f;
        boolean breathing = false;
        ValueAnimator breathAnim;
        ValueAnimator sweepAnim;
        String mainText = "开始";
        String subText = "";

        ImmersiveRingView(Context c) {
            super(c);
            auraP.setStyle(Paint.Style.STROKE);
            haloP.setStyle(Paint.Style.FILL);
            haloP.setColor(0x18FFFFFF);
            trackP.setStyle(Paint.Style.STROKE);
            trackP.setColor(0x4CFFFFFF);
            arcP.setStyle(Paint.Style.STROKE);
            arcP.setStrokeCap(Paint.Cap.ROUND);
            arcP.setColor(Color.WHITE);
            textP.setColor(Color.WHITE);
            textP.setTextAlign(Paint.Align.CENTER);
            textP.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            textP.setFontFeatureSettings("tnum");
            subP.setColor(0xDDFFFFFF);
            subP.setTextAlign(Paint.Align.CENTER);
        }

        void setBreathing(boolean on) {
            if (this.breathing == on) return;
            this.breathing = on;
            if (breathAnim != null) { breathAnim.cancel(); breathAnim = null; }
            if (on && ValueAnimator.areAnimatorsEnabled()) {
                breathAnim = ValueAnimator.ofFloat(0f, 1f);
                breathAnim.setDuration(2800);
                breathAnim.setRepeatCount(ValueAnimator.INFINITE);
                breathAnim.setRepeatMode(ValueAnimator.REVERSE);
                breathAnim.setInterpolator(new AccelerateDecelerateInterpolator());
                breathAnim.addUpdateListener(a -> { breath = (Float) a.getAnimatedValue(); invalidate(); });
                breathAnim.start();
            } else {
                breath = 0f;
                invalidate();
            }
        }

        @Override protected void onDetachedFromWindow() {
            if (breathAnim != null) { breathAnim.cancel(); breathAnim = null; }
            if (sweepAnim != null) { sweepAnim.cancel(); sweepAnim = null; }
            super.onDetachedFromWindow();
        }

        void setState(float progress, String main, String sub) {
            float target = Math.max(0f, Math.min(1f, progress));
            this.mainText = main == null ? "" : main;
            this.subText = sub == null ? "" : sub;
            if (Math.abs(target - pct) > 0.0005f) {
                float startVal = displayPct;
                pct = target;
                if (sweepAnim != null) { sweepAnim.cancel(); sweepAnim = null; }
                if (ValueAnimator.areAnimatorsEnabled() && Math.abs(target - startVal) < 0.35f) {
                    sweepAnim = ValueAnimator.ofFloat(startVal, target);
                    sweepAnim.setDuration(320);
                    sweepAnim.setInterpolator(CALM_EASE);
                    sweepAnim.addUpdateListener(a -> { displayPct = (Float) a.getAnimatedValue(); invalidate(); });
                    sweepAnim.start();
                } else {
                    displayPct = target;
                }
            }
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float s = Math.min(w, h);
            if (s <= 0) return;
            float stroke = Math.max(5f, s * 0.022f);
            float r = (s - stroke * 6.8f) / 2f;
            float cx = w / 2f, cy = h / 2f;

            if (breathing) {
                // Dual layered Tide-style calm breathing halo
                float outerR = r + stroke * (1.1f + breath * 2.1f);
                auraP.setStrokeWidth(stroke * (0.85f + breath * 0.45f));
                auraP.setColor(withAlpha(Color.WHITE, Math.round(24 + breath * 44)));
                canvas.drawCircle(cx, cy, outerR, auraP);

                float midR = r + stroke * (0.4f + breath * 0.9f);
                auraP.setStrokeWidth(stroke * 0.55f);
                auraP.setColor(withAlpha(Color.WHITE, Math.round(16 + (1f - breath) * 30)));
                canvas.drawCircle(cx, cy, midR, auraP);
            }

            canvas.drawCircle(cx, cy, r, haloP);
            trackP.setStrokeWidth(stroke);
            arcP.setStrokeWidth(stroke * 1.48f);
            oval.set(cx - r, cy - r, cx + r, cy + r);
            canvas.drawOval(oval, trackP);
            if (displayPct > 0.002f) {
                canvas.drawArc(oval, -90f, displayPct * 360f, false, arcP);
                double rad = Math.toRadians(-90.0 + displayPct * 360.0);
                float tipX = cx + (float) (Math.cos(rad) * r);
                float tipY = cy + (float) (Math.sin(rad) * r);
                haloP.setColor(0x5AFFFFFF);
                canvas.drawCircle(tipX, tipY, stroke * (1.55f + breath * 0.35f), haloP);
                haloP.setColor(Color.WHITE);
                canvas.drawCircle(tipX, tipY, stroke * 0.85f, haloP);
                haloP.setColor(0x18FFFFFF);
            }

            boolean isClock = mainText.contains(":");
            textP.setTextSize(isClock ? s * 0.205f : s * 0.165f);
            Paint.FontMetrics fm = textP.getFontMetrics();
            float ty = cy - (fm.ascent + fm.descent) / 2f - (subText.isEmpty() ? 0 : s * 0.045f);
            canvas.drawText(mainText, cx, ty, textP);
            if (!subText.isEmpty()) {
                subP.setTextSize(s * 0.058f);
                canvas.drawText(subText, cx, ty + s * 0.135f, subP);
            }
        }
    }

    /** Interactive 7-Day Weekly Heatmap Strip (tap any day to inspect minutes) */
    static class WeekHeatmapView extends View {
        final int[] mins;
        final int accent, emptyBg, labelColor;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint ringP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        int selectedIdx = -1;
        OnPick onPick;
        static final String[] DAYS = {"一", "二", "三", "四", "五", "六", "日"};

        WeekHeatmapView(Context c, int[] mins, int accent, int emptyBg, int labelColor) {
            super(c);
            this.mins = mins == null ? new int[7] : mins;
            this.accent = accent;
            this.emptyBg = emptyBg;
            this.labelColor = labelColor;
            ringP.setStyle(Paint.Style.STROKE);
            ringP.setColor(accent);
            ringP.setStrokeWidth(3.5f);
            t.setTextAlign(Paint.Align.CENTER);
        }

        void setOnPick(OnPick cb) { this.onPick = cb; }

        @Override public boolean onTouchEvent(MotionEvent ev) {
            if (ev.getActionMasked() == MotionEvent.ACTION_UP && getWidth() > 0) {
                int idx = Math.max(0, Math.min(6, (int) (ev.getX() / (getWidth() / 7f))));
                selectedIdx = idx;
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                invalidate();
                if (onPick != null) {
                    int m = idx < mins.length ? mins[idx] : 0;
                    onPick.onPick("周" + DAYS[idx] + " · " + (m > 0 ? ("专注 " + m + " 分钟") : "暂无专注记录"));
                }
                return true;
            }
            return ev.getActionMasked() == MotionEvent.ACTION_DOWN || super.onTouchEvent(ev);
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cellW = w / 7f;
            float r = Math.min(cellW * 0.35f, h * 0.30f);
            float cy = h * 0.42f;
            t.setTextSize(Math.max(18f, h * 0.21f));
            for (int i = 0; i < 7; i++) {
                float cx = cellW * (i + 0.5f);
                int m = i < mins.length ? mins[i] : 0;
                if (m <= 0) {
                    p.setColor(emptyBg);
                } else {
                    float alpha = m >= 60 ? 1f : (m >= 25 ? 0.68f : 0.38f);
                    p.setColor(withAlpha(accent, (int) (alpha * 255)));
                }
                canvas.drawCircle(cx, cy, r, p);
                if (i == selectedIdx) canvas.drawCircle(cx, cy, r + 3.5f, ringP);
                t.setColor(i == selectedIdx ? accent : labelColor);
                canvas.drawText(DAYS[i], cx, h * 0.92f, t);
            }
        }
    }

    /** Shared calm entrance reveal driver for charts (0 -> 1, respects system animator scale) */
    static ValueAnimator startReveal(View v, long durationMs, ValueAnimator.AnimatorUpdateListener l) {
        if (!ValueAnimator.areAnimatorsEnabled()) return null;
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(durationMs);
        a.setInterpolator(CALM_EASE);
        a.addUpdateListener(l);
        a.start();
        return a;
    }

    /** Habit Completion Progress Ring (Screenshot 2 "习惯完成度") with sweeping entrance */
    static class HabitRingView extends View {
        final float pct;
        final String centerTxt;
        final int accent, track, ink;
        final Paint trkP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint arcP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint txtP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF oval = new RectF();
        float reveal = 1f;
        ValueAnimator revealAnim;

        HabitRingView(Context c, float pct, String centerTxt, int accent, int track, int ink) {
            super(c);
            this.pct = Math.max(0f, Math.min(1f, pct));
            this.centerTxt = centerTxt;
            this.accent = accent; this.track = track; this.ink = ink;
            trkP.setStyle(Paint.Style.STROKE);
            trkP.setColor(track);
            arcP.setStyle(Paint.Style.STROKE);
            arcP.setStrokeCap(Paint.Cap.ROUND);
            arcP.setColor(accent);
            txtP.setColor(ink);
            txtP.setTextAlign(Paint.Align.CENTER);
            txtP.setTypeface(Typeface.DEFAULT_BOLD);
            txtP.setFontFeatureSettings("tnum");
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (revealAnim == null && pct > 0f) {
                reveal = ValueAnimator.areAnimatorsEnabled() ? 0f : 1f;
                revealAnim = startReveal(this, 720, a -> { reveal = (Float) a.getAnimatedValue(); invalidate(); });
            }
        }

        @Override protected void onDetachedFromWindow() {
            if (revealAnim != null) { revealAnim.cancel(); reveal = 1f; }
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float s = Math.min(w, h);
            if (s <= 0) return;
            float stroke = Math.max(6f, s * 0.11f);
            float r = (s - stroke * 2f) / 2f;
            trkP.setStrokeWidth(stroke);
            arcP.setStrokeWidth(stroke);
            oval.set(w / 2f - r, h / 2f - r, w / 2f + r, h / 2f + r);
            canvas.drawOval(oval, trkP);
            if (pct > 0f) canvas.drawArc(oval, -90f, Math.max(12f, pct * 360f) * reveal, false, arcP);
            txtP.setTextSize(s * 0.25f);
            Paint.FontMetrics fm = txtP.getFontMetrics();
            canvas.drawText(centerTxt, w / 2f, h / 2f - (fm.ascent + fm.descent) / 2f, txtP);
        }
    }

    /** Hourly Distribution Rounded Bar Chart (Video 00:45-00:53 "本月专注时段分布") */
    static class HourlyBarChartView extends View {
        static final String[] LABELS = {"0点", "3点", "6点", "9点", "12点", "15点", "18点", "21点"};
        final int[] buckets = new int[8];
        final int maxVal;
        final int accent, soft, muted, line;
        final Paint barP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint axisP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint txtP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();
        float lastW = -1, lastH = -1;
        Shader barSh;
        int selectedIdx = -1;
        OnPick onPick;
        float reveal = 1f;
        ValueAnimator revealAnim;

        void setOnPick(OnPick cb) { this.onPick = cb; }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (revealAnim == null) {
                reveal = ValueAnimator.areAnimatorsEnabled() ? 0f : 1f;
                revealAnim = startReveal(this, 680, a -> { reveal = (Float) a.getAnimatedValue(); invalidate(); });
            }
        }

        @Override protected void onDetachedFromWindow() {
            if (revealAnim != null) { revealAnim.cancel(); reveal = 1f; }
            super.onDetachedFromWindow();
        }

        @Override public boolean onTouchEvent(MotionEvent ev) {
            if (ev.getActionMasked() == MotionEvent.ACTION_UP && getWidth() > 0) {
                float padL = getWidth() * 0.11f, padR = getWidth() * 0.03f;
                float chartW = Math.max(1f, getWidth() - padL - padR);
                int idx = Math.max(0, Math.min(7, (int) ((ev.getX() - padL) / (chartW / 8f))));
                selectedIdx = idx;
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                invalidate();
                if (onPick != null) {
                    int h0 = idx * 3, h1 = h0 + 3;
                    onPick.onPick(String.format(Locale.US, "%02d:00–%02d:00 · 专注 %d 分钟", h0, h1, buckets[idx]));
                }
                return true;
            }
            return ev.getActionMasked() == MotionEvent.ACTION_DOWN || super.onTouchEvent(ev);
        }

        HourlyBarChartView(Context c, int[] hourly, int accent, int soft, int muted, int line) {
            super(c);
            int mx = 30;
            if (hourly != null) {
                for (int i = 0; i < 24 && i < hourly.length; i++) {
                    buckets[i / 3] += hourly[i];
                    if (buckets[i / 3] > mx) mx = buckets[i / 3];
                }
            }
            this.maxVal = mx;
            this.accent = accent; this.soft = soft; this.muted = muted; this.line = line;
            axisP.setColor(line);
            axisP.setStrokeWidth(1.5f);
            txtP.setColor(muted);
            txtP.setFontFeatureSettings("tnum");
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float padL = w * 0.11f, padR = w * 0.03f, padT = h * 0.14f, padB = h * 0.22f;
            float chartW = w - padL - padR, chartH = h - padT - padB;
            if (w != lastW || h != lastH || barSh == null) {
                lastW = w; lastH = h;
                barSh = new LinearGradient(0, padT, 0, padT + chartH, accent, withAlpha(accent, 110), Shader.TileMode.CLAMP);
            }

            txtP.setTextSize(Math.max(20f, h * 0.085f));
            txtP.setTextAlign(Paint.Align.RIGHT);
            for (int g = 0; g <= 2; g++) {
                float y = padT + chartH * (1f - g / 2f);
                canvas.drawLine(padL, y, w - padR, y, axisP);
                int val = Math.round(maxVal * g / 2f);
                canvas.drawText(val + "m", padL - 10f, y + txtP.getTextSize() * 0.35f, txtP);
            }

            float slotW = chartW / 8f;
            float barW = slotW * 0.48f;
            txtP.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < 8; i++) {
                float cx = padL + slotW * (i + 0.5f);
                float ratio = (float) buckets[i] / Math.max(1, maxVal);
                float stagger = Math.max(0f, Math.min(1f, reveal * 1.35f - i * 0.045f));
                float bh = Math.max(buckets[i] > 0 ? 12f : 4f, chartH * ratio * stagger);
                r.set(cx - barW / 2f, padT + chartH - bh, cx + barW / 2f, padT + chartH);
                if (buckets[i] > 0) {
                    barP.setShader(barSh);
                } else {
                    barP.setShader(null);
                    barP.setColor(soft);
                }
                canvas.drawRoundRect(r, barW * 0.38f, barW * 0.38f, barP);
                if (i == selectedIdx) {
                    barP.setShader(null);
                    barP.setStyle(Paint.Style.STROKE);
                    barP.setStrokeWidth(3.5f);
                    barP.setColor(accent);
                    canvas.drawRoundRect(r, barW * 0.38f, barW * 0.38f, barP);
                    barP.setStyle(Paint.Style.FILL);
                }
                if (buckets[i] > 0) {
                    txtP.setColor(accent);
                    canvas.drawText(String.valueOf(buckets[i]), cx, r.top - 8f, txtP);
                }
                txtP.setColor(i == selectedIdx ? accent : muted);
                canvas.drawText(LABELS[i], cx, h - 8f, txtP);
            }
            barP.setShader(null);
        }
    }

    /** Smooth Cubic Bezier Trend Curve Chart (Video 00:47 "年度/近期专注趋势", bounds-cached) */
    static class TrendCurveChartView extends View {
        final int[] vals;
        final String[] labels;
        final int maxVal;
        final int accent, muted, line;
        final Paint lineP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint dotP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint axisP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint txtP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path curve = new Path();
        final Path area = new Path();
        float[] xs, ys;
        float lastW = -1, lastH = -1;
        Shader fillSh;
        int selectedIdx = -1;
        OnPick onPick;
        float reveal = 1f;
        ValueAnimator revealAnim;

        void setOnPick(OnPick cb) { this.onPick = cb; }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (revealAnim == null) {
                reveal = ValueAnimator.areAnimatorsEnabled() ? 0f : 1f;
                revealAnim = startReveal(this, 900, a -> { reveal = (Float) a.getAnimatedValue(); invalidate(); });
            }
        }

        @Override protected void onDetachedFromWindow() {
            if (revealAnim != null) { revealAnim.cancel(); reveal = 1f; }
            super.onDetachedFromWindow();
        }

        @Override public boolean onTouchEvent(MotionEvent ev) {
            if (ev.getActionMasked() == MotionEvent.ACTION_UP && xs != null && xs.length >= 2) {
                float x = ev.getX();
                int best = 0;
                float bestDist = Float.MAX_VALUE;
                for (int i = 0; i < xs.length; i++) {
                    float d = Math.abs(xs[i] - x);
                    if (d < bestDist) { bestDist = d; best = i; }
                }
                selectedIdx = best;
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                invalidate();
                if (onPick != null) {
                    String lb = best < labels.length ? labels[best] : ("第" + (best + 1) + "天");
                    onPick.onPick(lb + " · 专注 " + vals[best] + " 分钟");
                }
                return true;
            }
            return ev.getActionMasked() == MotionEvent.ACTION_DOWN || super.onTouchEvent(ev);
        }

        TrendCurveChartView(Context c, int[] vals, String[] labels, int accent, int muted, int line) {
            super(c);
            this.vals = vals == null ? new int[0] : vals;
            this.labels = labels == null ? new String[0] : labels;
            int mx = 30;
            for (int v : this.vals) if (v > mx) mx = v;
            this.maxVal = mx;
            this.xs = new float[this.vals.length];
            this.ys = new float[this.vals.length];
            this.accent = accent; this.muted = muted; this.line = line;
            lineP.setStyle(Paint.Style.STROKE);
            lineP.setColor(accent);
            lineP.setStrokeWidth(5f);
            lineP.setStrokeCap(Paint.Cap.ROUND);
            fillP.setStyle(Paint.Style.FILL);
            dotP.setStyle(Paint.Style.FILL);
            axisP.setColor(line);
            axisP.setStrokeWidth(1.5f);
            txtP.setColor(muted);
            txtP.setFontFeatureSettings("tnum");
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0 || vals.length < 2) return;
            float padL = w * 0.11f, padR = w * 0.04f, padT = h * 0.15f, padB = h * 0.22f;
            float chartW = w - padL - padR, chartH = h - padT - padB;

            if (w != lastW || h != lastH || fillSh == null) {
                lastW = w; lastH = h;
                for (int i = 0; i < vals.length; i++) {
                    xs[i] = padL + chartW * ((float) i / (vals.length - 1));
                    ys[i] = padT + chartH * (1f - (float) vals[i] / maxVal);
                }
                curve.reset();
                curve.moveTo(xs[0], ys[0]);
                for (int i = 0; i < vals.length - 1; i++) {
                    float mx = (xs[i] + xs[i + 1]) / 2f;
                    curve.cubicTo(mx, ys[i], mx, ys[i + 1], xs[i + 1], ys[i + 1]);
                }
                area.reset();
                area.addPath(curve);
                area.lineTo(xs[vals.length - 1], padT + chartH);
                area.lineTo(xs[0], padT + chartH);
                area.close();
                fillSh = new LinearGradient(0, padT, 0, padT + chartH, withAlpha(accent, 78), withAlpha(accent, 4), Shader.TileMode.CLAMP);
            }

            txtP.setTextSize(Math.max(19f, h * 0.082f));
            txtP.setTextAlign(Paint.Align.RIGHT);
            for (int g = 0; g <= 2; g++) {
                float y = padT + chartH * (1f - g / 2f);
                canvas.drawLine(padL, y, w - padR, y, axisP);
                canvas.drawText(Math.round(maxVal * g / 2f) + "m", padL - 10f, y + txtP.getTextSize() * 0.35f, txtP);
            }

            fillP.setShader(fillSh);
            int clipSave = canvas.save();
            canvas.clipRect(0, 0, padL + (w - padL) * reveal, h);
            canvas.drawPath(area, fillP);
            canvas.drawPath(curve, lineP);
            canvas.restoreToCount(clipSave);

            txtP.setTextAlign(Paint.Align.CENTER);
            if (selectedIdx >= 0 && selectedIdx < vals.length) {
                canvas.drawLine(xs[selectedIdx], padT, xs[selectedIdx], padT + chartH, axisP);
                dotP.setColor(withAlpha(accent, 48));
                canvas.drawCircle(xs[selectedIdx], ys[selectedIdx], 15f, dotP);
                dotP.setColor(accent);
                canvas.drawCircle(xs[selectedIdx], ys[selectedIdx], 6.5f, dotP);
            }
            for (int i = 0; i < vals.length; i++) {
                if (vals[i] > 0) {
                    dotP.setColor(Color.WHITE);
                    canvas.drawCircle(xs[i], ys[i], 7f, dotP);
                    dotP.setColor(accent);
                    canvas.drawCircle(xs[i], ys[i], 4.5f, dotP);
                    txtP.setColor(accent);
                    canvas.drawText(String.valueOf(vals[i]), xs[i], ys[i] - 12f, txtP);
                }
                if (i == 0 || i == vals.length - 1 || i % 3 == 0 || i == selectedIdx) {
                    if (i < labels.length) {
                        txtP.setColor(i == selectedIdx ? accent : muted);
                        canvas.drawText(labels[i], xs[i], h - 8f, txtP);
                    }
                }
            }
            fillP.setShader(null);
        }
    }

    /** Multi-slice Distribution Donut Chart (Video 00:45 "专注时长分布") */
    static class DonutChartView extends View {
        final ArrayList<Map.Entry<String, Integer>> items;
        final int trackColor, ink, muted;
        final Paint arcP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint txtP = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF oval = new RectF();
        float reveal = 1f;
        ValueAnimator revealAnim;

        DonutChartView(Context c, Map<String, Integer> dist, int trackColor, int ink, int muted) {
            super(c);
            this.items = new ArrayList<>();
            if (dist != null) this.items.addAll(dist.entrySet());
            Collections.sort(this.items, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
            this.trackColor = trackColor; this.ink = ink; this.muted = muted;
            arcP.setStyle(Paint.Style.STROKE);
            arcP.setStrokeCap(Paint.Cap.BUTT);
            txtP.setTextAlign(Paint.Align.CENTER);
            txtP.setFontFeatureSettings("tnum");
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (revealAnim == null && !items.isEmpty()) {
                reveal = ValueAnimator.areAnimatorsEnabled() ? 0f : 1f;
                revealAnim = startReveal(this, 820, a -> { reveal = (Float) a.getAnimatedValue(); invalidate(); });
            }
        }

        @Override protected void onDetachedFromWindow() {
            if (revealAnim != null) { revealAnim.cancel(); reveal = 1f; }
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float s = Math.min(w, h);
            if (s <= 0) return;
            float stroke = Math.max(12f, s * 0.15f);
            float r = (s - stroke * 2f) / 2f;
            oval.set(w / 2f - r, h / 2f - r, w / 2f + r, h / 2f + r);
            arcP.setStrokeWidth(stroke);

            int total = 0;
            for (Map.Entry<String, Integer> e : items) total += e.getValue();
            arcP.setColor(trackColor);
            canvas.drawOval(oval, arcP);
            if (total <= 0) {
                txtP.setColor(muted);
                txtP.setTextSize(s * 0.13f);
                canvas.drawText("暂无专注", w / 2f, h / 2f + s * 0.04f, txtP);
                return;
            }
            float start = -90f;
            float limit = 360f * reveal;
            for (int i = 0; i < items.size(); i++) {
                float sw = 360f * items.get(i).getValue() / total;
                float drawn = Math.min(sw, Math.max(0f, limit - (start + 90f)));
                if (drawn > 0f) {
                    arcP.setColor(Themes.SET_COLORS[(i + 1) % Themes.SET_COLORS.length]);
                    canvas.drawArc(oval, start, Math.max(1.5f, drawn - 2f), false, arcP);
                }
                start += sw;
            }
            txtP.setColor(ink);
            txtP.setTypeface(Typeface.DEFAULT_BOLD);
            txtP.setTextSize(s * 0.17f);
            canvas.drawText(total + "m", w / 2f, h / 2f + s * 0.04f, txtP);
            txtP.setTypeface(Typeface.DEFAULT);
            txtP.setColor(muted);
            txtP.setTextSize(s * 0.10f);
            canvas.drawText("总专注", w / 2f, h / 2f + s * 0.17f, txtP);
        }
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((Math.max(0, Math.min(255, alpha))) << 24);
    }

    static int blend(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        int r = Math.round(Color.red(c1) * inv + Color.red(c2) * ratio);
        int g = Math.round(Color.green(c1) * inv + Color.green(c2) * ratio);
        int b = Math.round(Color.blue(c1) * inv + Color.blue(c2) * ratio);
        return Color.rgb(r, g, b);
    }

    interface OnIndexPick { void onPick(int idx); }

    static Drawable sheetSurfaceBg(Context c, Themes th, boolean liquidGlass, int radiusDp) {
        int rPx = dp(c, radiusDp);
        if (liquidGlass) {
            int fill = th.dark ? 0xF21E2834 : 0xF6FFFFFF;
            return new LiquidGlassDrawable(fill, th.glassStroke, rPx, dp(c, 1), th.dark, true);
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(rPx);
        bg.setColor(th.elevated);
        bg.setStroke(dp(c, 1), th.hairline);
        return bg;
    }

    /** Re-themes an open glass sheet shell in-place (prevents square background bleed on live theme switch) */
    static void refreshGlassSheetSurface(AlertDialog d, Activity act, Themes th, boolean liquidGlass) {
        if (d == null || act == null || th == null) return;
        Window w = d.getWindow();
        if (w == null) return;
        w.setDimAmount(th.dark ? 0.56f : 0.34f);
        View decor = w.getDecorView();
        if (decor != null) {
            View shell = decor.findViewWithTag("grow_glass_shell");
            if (shell != null) shell.setBackground(sheetSurfaceBg(act, th, liquidGlass, 26));
        }
    }

    /** Borderless 26dp Liquid Glass Floating Sheet with API 31+ backdrop blur, spring entrance & drag-to-dismiss grabber */
    static AlertDialog createGlassSheet(Activity act, Themes th, boolean liquidGlass, View content, boolean bottomGravity, boolean showGrabber) {
        final LinearLayout shell = new LinearLayout(act);
        shell.setTag("grow_glass_shell");
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(sheetSurfaceBg(act, th, liquidGlass, 26));
        shell.setClipToOutline(true);
        applyTintedShadow(shell, th, 16);

        final AlertDialog[] dlgRef = new AlertDialog[1];
        if (showGrabber) {
            FrameLayout grabberZone = new FrameLayout(act);
            View grabber = new View(act);
            GradientDrawable gb = new GradientDrawable();
            gb.setColor(withAlpha(th.muted, 110));
            gb.setCornerRadius(dp(act, 3));
            grabber.setBackground(gb);
            FrameLayout.LayoutParams gLp = new FrameLayout.LayoutParams(dp(act, 40), dp(act, 4), Gravity.CENTER);
            grabberZone.addView(grabber, gLp);
            shell.addView(grabberZone, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 24)));

            final float[] downRawY = {0f};
            final float dismissThreshold = dp(act, 72);
            grabberZone.setOnTouchListener((v, ev) -> {
                int action = ev.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    downRawY[0] = ev.getRawY();
                    shell.animate().cancel();
                    return true;
                } else if (action == MotionEvent.ACTION_MOVE) {
                    float dy = Math.max(0f, ev.getRawY() - downRawY[0]);
                    shell.setTranslationY(dy);
                    shell.setAlpha(Math.max(0.55f, 1f - dy / (dismissThreshold * 3.2f)));
                    return true;
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    float dy = Math.max(0f, ev.getRawY() - downRawY[0]);
                    if (action == MotionEvent.ACTION_UP && dy > dismissThreshold && dlgRef[0] != null) {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        dlgRef[0].dismiss();
                    } else {
                        shell.animate().translationY(0f).alpha(1f).setDuration(190).setInterpolator(CALM_EASE).start();
                    }
                    return true;
                }
                return false;
            });
        }
        shell.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (Build.VERSION.SDK_INT >= 30) {
            shell.setOnApplyWindowInsetsListener((v, ins) -> {
                Insets ime = ins.getInsets(WindowInsets.Type.ime());
                Insets bars = ins.getInsets(WindowInsets.Type.systemBars());
                int bot = Math.max(0, ime.bottom - bars.bottom);
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), bot);
                return ins;
            });
        }

        AlertDialog d = new AlertDialog.Builder(act).setView(shell).create();
        dlgRef[0] = d;
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(th.dark ? 0.56f : 0.34f);
            w.setGravity(bottomGravity ? Gravity.BOTTOM : Gravity.CENTER);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            if (liquidGlass && Build.VERSION.SDK_INT >= 31) {
                try {
                    WindowManager wm = act.getSystemService(WindowManager.class);
                    if (wm != null && wm.isCrossWindowBlurEnabled()) {
                        w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                        WindowManager.LayoutParams wlp = w.getAttributes();
                        wlp.setBlurBehindRadius(dp(act, 22));
                        w.setAttributes(wlp);
                    }
                } catch (Throwable ignored) {}
            }
        }
        d.setOnShowListener(dlg -> {
            Window sw = d.getWindow();
            if (sw != null) {
                int screenW = act.getResources().getDisplayMetrics().widthPixels;
                int margin = dp(act, bottomGravity ? 12 : 18);
                sw.setLayout(Math.max(dp(act, 280), screenW - margin * 2), ViewGroup.LayoutParams.WRAP_CONTENT);
                WindowManager.LayoutParams lp = sw.getAttributes();
                if (bottomGravity) lp.y = dp(act, 14);
                sw.setAttributes(lp);
            }
            if (ValueAnimator.areAnimatorsEnabled()) {
                shell.setTranslationY(dp(act, bottomGravity ? 34 : 16));
                shell.setAlpha(0f);
                shell.animate().translationY(0f).alpha(1f).setDuration(230).setInterpolator(CALM_EASE).start();
            }
        });
        return d;
    }

    /** Clean 1-Tap Frosted Glass Action Picker Sheet (replaces stock AlertDialog.setItems) */
    static AlertDialog createGlassMenu(Activity act, Themes th, boolean liquidGlass, String title, String[] items, int selectedIdx, OnIndexPick cb) {
        ScrollView sv = new ScrollView(act);
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(act, 18), dp(act, 8), dp(act, 18), dp(act, 16));
        sv.addView(box);

        if (title != null && !title.isEmpty()) {
            TextView tvTitle = new TextView(act);
            tvTitle.setText(title);
            tvTitle.setTextSize(16);
            tvTitle.setTextColor(th.ink);
            tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
            tvTitle.setIncludeFontPadding(false);
            tvTitle.setPadding(dp(act, 4), dp(act, 4), dp(act, 4), dp(act, 12));
            box.addView(tvTitle);
        }

        final AlertDialog[] holder = new AlertDialog[1];
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            boolean sel = idx == selectedIdx;
            boolean isDanger = items[i].contains("删除") || items[i].contains("放弃");
            TextView row = new TextView(act);
            row.setText(items[i] + (sel ? "   ✓" : ""));
            row.setTextSize(14.5f);
            row.setTextColor(isDanger ? th.urgent : (sel ? th.accent : th.ink));
            row.setTypeface(sel || isDanger ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            row.setIncludeFontPadding(false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable rbg = new GradientDrawable();
            rbg.setCornerRadius(dp(act, 14));
            rbg.setColor(isDanger ? th.urgentBg : (sel ? th.accentSoft : th.recessed));
            if (sel) rbg.setStroke(dp(act, 1), withAlpha(th.accent, 90));
            row.setBackground(rbg);
            row.setPadding(dp(act, 16), dp(act, 13), dp(act, 16), dp(act, 13));
            row.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (holder[0] != null) holder[0].dismiss();
                if (cb != null) cb.onPick(idx);
            });
            attachPressScale(row);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(act, 8));
            box.addView(row, lp);
        }

        AlertDialog d = createGlassSheet(act, th, liquidGlass, sv, true, true);
        holder[0] = d;
        return d;
    }

    static Drawable dockGlassBg(Context c, Themes th, boolean liquidGlass, int radiusDp) {
        int rPx = dp(c, radiusDp);
        if (liquidGlass) {
            int fill = th.dark ? 0xEA1D2733 : 0xF2FFFFFF;
            int stroke = th.dark ? 0x48FFFFFF : 0xFAFFFFFF;
            return new LiquidGlassDrawable(fill, stroke, rPx, dp(c, 1), th.dark, true);
        }
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(rPx);
        g.setColor(th.elevated);
        g.setStroke(dp(c, 1), th.hairline);
        return g;
    }

    static Drawable glassCardBg(Context c, Themes th, boolean liquidGlass, int radiusDp) {
        int rPx = dp(c, radiusDp);
        if (liquidGlass) {
            int pct = Store.getGlassOpacityPct(c);
            int alpha = Math.round((pct / 100f) * 255f);
            if (th.dark) alpha = Math.max(175, Math.min(242, alpha - 18));
            return new LiquidGlassDrawable(withAlpha(th.glassCard, alpha), th.glassStroke, rPx, dp(c, 1), th.dark, false);
        }
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(rPx);
        g.setColor(th.elevated);
        g.setStroke(dp(c, 1), th.hairline);
        return g;
    }
}
