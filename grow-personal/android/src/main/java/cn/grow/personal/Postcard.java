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
        boolean night = paper.dark, autumn = paper == Themes.LINEN, mist = paper == Themes.XUAN;
        int sky = night ? 0xff183249 : autumn ? 0xfff7c399 : mist ? 0xffccdfe8 : 0xffb6dee0;
        int light = night ? 0xff456281 : autumn ? 0xffffdf9e : mist ? 0xfff4f2e6 : 0xffffebbc;
        int stone = night ? 0xff325370 : autumn ? 0xffc2754b : mist ? 0xff63829b : 0xff418a84;
        int pine = night ? 0xff0a2030 : autumn ? 0xff743d35 : mist ? 0xff203d55 : 0xff0b4e4b;
        ink.setShader(new LinearGradient(0, 0, 0, h * .7f, sky, light, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, ink);
        ink.setShader(null);
        int save = c.save();
        float unit = Math.min(h / 100f, w / (sample ? 106f : 215f));
        c.translate(w, h);
        c.scale(unit, unit);
        c.translate(-120, -100);
        float sun = sample ? (autumn ? 42 : mist ? 77 : 60) : 74;
        ink.setColor(0x39fff9d8);
        c.drawCircle(sun, 31, 21, ink);
        ink.setColor(night ? 0xffffefc9 : mist ? 0xffd77353 : 0xffffb34c);
        c.drawCircle(sun, 31, 14, ink);
        if (night) {
            ink.setColor(0xff233e59);
            c.drawCircle(sun + 5, 27, 12, ink);
            ink.setColor(0xffffefc9);
            for (int i = 0; i < 12; i++) c.drawCircle((i * 23) % 113, (i * 17) % 39, i % 4 == 0 ? .9f : .55f, ink);
        } else {
            ink.setColor(0xaafffbee);
            c.drawRoundRect(sun - 32, 34, sun - 1, 36, 1, 1, ink);
            c.drawRoundRect(sun + 6, 40, sun + 41, 41.5f, 1, 1, ink);
            for (int i = 0; i < 3; i++) {
                float x = 13 + 11 * i, y = i == 1 ? 17 : 24 + i;
                Path bird = new Path();
                bird.moveTo(x, y);
                bird.quadTo(x + 3, y, x + 4, y + 2);
                bird.quadTo(x + 6, y - 1, x + 9, y);
                bird.quadTo(x + 6, y + 1, x + 4, y + 4);
                bird.quadTo(x + 3, y + 2, x, y);
                ink.setColor(pine);
                c.drawPath(bird, ink);
            }
        }
        Path ridge = new Path();
        ridge.moveTo(-60, 78);
        ridge.lineTo(14, 45);
        ridge.lineTo(28, 48);
        ridge.lineTo(43, mist ? 23 : 36);
        ridge.lineTo(76, 56);
        ridge.lineTo(110, 31);
        ridge.lineTo(120, 36);
        hillside(c, ridge, CraftViews.blend(light, stone, .52f));
        ridge.moveTo(-60, 55);
        ridge.cubicTo(-7, 27, 26, 70, 53, 63);
        ridge.cubicTo(76, 57, 97, 38, 120, 46);
        hillside(c, ridge, stone);
        ridge.moveTo(-60, 77);
        ridge.quadTo(12, 46, 69, 75);
        ridge.quadTo(89, 82, 120, 68);
        hillside(c, ridge, CraftViews.blend(stone, pine, .47f));
        ridge.moveTo(-60, 83);
        ridge.cubicTo(-1, 69, 55, 100, 120, 61);
        hillside(c, ridge, pine);
        ink.setColor(night ? 0xff95c8cc : 0xffffdfa0);
        ridge.moveTo(46, 100);
        ridge.cubicTo(79, 84, 41, 77, 66, 69);
        ridge.cubicTo(46, 79, 90, 88, 65, 100);
        c.drawPath(ridge, ink);
        for (int i = 0; i < 6; i++) {
            float x = 79 + i * 8, y = 82 - i * 3;
            float size = (i == 2 || i == 5 ? 34 : i % 2 == 0 ? 17 : 25) * (autumn ? .8f : 1f);
            ink.setColor(pine);
            if (autumn) {
                c.drawRect(x - 1, y - size * .6f, x + 1, y, ink);
                ink.setColor(i % 2 == 0 ? 0xffb64825 : 0xffe67d36);
                c.drawOval(x - 6, y - size, x + 6, y - size * .24f, ink);
            } else {
                ridge.reset();
                ridge.moveTo(x, y - size);
                ridge.lineTo(x - size * .25f, y);
                ridge.lineTo(x + size * .25f, y);
                c.drawPath(ridge, ink);
            }
        }
        c.restoreToCount(save);
        if (!sample) {
            ink.setShader(new LinearGradient(Math.min(w * .46f, w - unit * 180), 0, w * .79f, 0,
                    paper.swatch, paper.swatch & 0xffffff, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, ink);
            ink.setShader(null);
        }
    }

    private void hillside(Canvas c, Path path, int color) {
        path.lineTo(120, 100);
        path.lineTo(-60, 100);
        ink.setColor(color);
        c.drawPath(path, ink);
        path.reset();
    }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public void setAlpha(int a) {}
    @Override public void setColorFilter(ColorFilter f) {}
}
