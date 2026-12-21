package cn.grow.personal;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** A panoramic print for the profile and the small theme samples. */
final class Postcard extends Drawable {
    private final Themes paper;
    private final float radius;
    private final boolean sample;
    private final Picture picture = new Picture();
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int lastW, lastH;

    Postcard(Themes paper, float radius, boolean sample) {
        this.paper = paper;
        this.radius = radius;
        this.sample = sample;
    }

    @Override public void draw(Canvas c) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        if (b.width() != lastW || b.height() != lastH) {
            Canvas page = picture.beginRecording(b.width(), b.height());
            try {
                paint(page, b.width(), b.height());
            } finally {
                picture.endRecording();
            }
            lastW = b.width();
            lastH = b.height();
        }
        int save = c.save();
        c.translate(b.left, b.top);
        c.drawPicture(picture);
        c.restoreToCount(save);
    }

    private void paint(Canvas c, float w, float h) {
        Path edge = new Path();
        edge.addRoundRect(0, 0, w, h, radius, radius, Path.Direction.CW);
        c.clipPath(edge);
        if (sample) {
            ink.setStyle(Paint.Style.FILL);
            ink.setColor(paper.canvas);
            c.drawRect(0, 0, w, h, ink);
            ink.setColor(paper.recessed);
            c.drawRect(0, h * 0.56f, w, h, ink);
            ink.setColor(paper.accent);
            float r = Math.max(3f, Math.min(w, h) * 0.16f);
            c.drawCircle(w * 0.72f, h * 0.36f, r, ink);
            return;
        }
        ink.setStyle(Paint.Style.FILL);
        ink.setColor(paper.elevated);
        c.drawRect(0, 0, w, h, ink);

        Path arc = new Path();
        arc.moveTo(w * 0.52f, h);
        arc.quadTo(w * 0.76f, h * 0.58f, w, h * 0.64f);
        arc.lineTo(w, h);
        arc.close();
        ink.setColor(CraftViews.withAlpha(paper.accent, paper.dark ? 28 : 18));
        c.drawPath(arc, ink);

        arc.reset();
        arc.moveTo(w * 0.68f, h);
        arc.quadTo(w * 0.85f, h * 0.74f, w, h * 0.78f);
        arc.lineTo(w, h);
        arc.close();
        ink.setColor(CraftViews.withAlpha(paper.accent, paper.dark ? 18 : 12));
        c.drawPath(arc, ink);

        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(Math.max(1f, radius * 0.06f));
        ink.setColor(paper.hairline);
        c.drawRoundRect(0.5f, 0.5f, w - 0.5f, h - 0.5f, radius, radius, ink);
        ink.setStyle(Paint.Style.FILL);
    }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public void setAlpha(int a) {}
    @Override public void setColorFilter(ColorFilter f) {}
}
