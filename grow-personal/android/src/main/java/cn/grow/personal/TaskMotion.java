package cn.grow.personal;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

final class TaskMotion extends View {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean done;
    private final int accent, onAccent;
    private boolean pending;
    private float fraction = 1f;
    private ValueAnimator motion;

    TaskMotion(Main m, boolean done, boolean animate) {
        super(m);
        this.done = done;
        accent = m.ACCENT;
        onAccent = m.ON_ACCENT;
        pending = animate;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!pending || !ValueAnimator.areAnimatorsEnabled()) return;
        pending = false;
        motion = ValueAnimator.ofFloat(0f, 1f);
        motion.setDuration(done ? 440 : 620);
        motion.addUpdateListener(a -> {
            fraction = (float) a.getAnimatedValue();
            invalidate();
        });
        motion.start();
    }

    @Override protected void onDetachedFromWindow() {
        if (motion != null) motion.cancel();
        motion = null;
        fraction = 1f;
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        float p = fraction;
        c.save();
        c.translate(getWidth() / 2f, getHeight() / 2f);
        float unit = Math.min(getWidth(), getHeight()) / 56f;
        c.scale(unit, unit);
        ink.setStrokeCap(Paint.Cap.ROUND);
        if (done) {
            ink.setColor(accent);
            c.drawCircle(-3, 0, 20f, ink);
            ink.setColor(onAccent);
            ink.setStrokeWidth(4f);
            float a = Math.min(1f, p * 3);
            c.drawLine(-13, 0, -13 + 7*a, 7*a, ink);
            if (p > 1f/3) {
                float b = (3*p-1)/2;
                c.drawLine(-6, 7, -6 + 13*b, 7 - 14*b, ink);
            }
        } else {
            float y = 20 - 24*p;
            c.save();
            c.clipRect(-38, -28, 38, 8);
            ink.setColor(0x28ffc292);
            c.drawCircle(2, y, 23, ink);
            ink.setColor(0xffffbb78);
            c.drawCircle(2, y, 16, ink);
            c.restore();
            ink.setStrokeWidth(2f);
            ink.setColor(0xffffdfac);
            c.drawLine(-24, 8, 26, 8, ink);
            c.drawLine(-13*p, 13, 16*p, 13, ink);
            c.drawLine(-5*p, 18, 8*p, 18, ink);
        }
        c.restore();
    }
}
