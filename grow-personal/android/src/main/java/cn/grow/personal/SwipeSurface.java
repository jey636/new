package cn.grow.personal;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;

/** Horizontal gestures yield to vertical scrolling, drag grips, long presses and edge navigation. */
class SwipeSurface extends LinearLayout {
    interface Action { void run(int direction); }
    private final Main owner;
    private final int slop;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Action action;
    private String right, left;
    private float x, y, offset;
    private int direction;
    private ValueAnimator rebound;
    private float fraction;
    private boolean dragging, ignore, ready;

    SwipeSurface(Main m) {
        super(m);
        owner = m;
        slop = ViewConfiguration.get(m).getScaledTouchSlop();
    }

    void gestures(String right, String left, Action action) {
        this.right = right;
        this.left = left;
        this.action = action;
        setClickable(true);
    }

    private void reset() {
        if (rebound != null) {
            rebound.cancel();
            rebound = null;
        }
        offset = fraction = 0;
        ready = false;
        invalidate();
    }

    private void settle() {
        if (offset == 0 || !ValueAnimator.areAnimatorsEnabled()) { reset(); return; }
        float from = offset, progress = fraction;
        ready = false;
        rebound = ValueAnimator.ofFloat(1f, 0f);
        rebound.setDuration(165);
        rebound.setInterpolator(CraftViews.CALM_EASE);
        rebound.addUpdateListener(a -> {
            float part = (float) a.getAnimatedValue();
            offset = from * part;
            fraction = progress * part;
            invalidate();
        });
        rebound.start();
    }

    @Override protected void onDetachedFromWindow() {
        reset();
        super.onDetachedFromWindow();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int type = e.getActionMasked();
        if (type == MotionEvent.ACTION_DOWN) {
            x = e.getRawX();
            y = e.getRawY();
            ignore = action == null || x < owner.dp(24) || x > getResources().getDisplayMetrics().widthPixels - owner.dp(24)
                || (right != null && e.getX() > getWidth() - owner.dp(44));
            dragging = false;
            reset();
        }
        if (e.getPointerCount() > 1) ignore = true;
        float dx = e.getRawX() - x, dy = Math.abs(e.getRawY() - y);
        if (type == MotionEvent.ACTION_MOVE && !dragging && !ignore) {
            if (dy > slop && dy * 1.6f >= Math.abs(dx)
                || e.getEventTime() - e.getDownTime() >= ViewConfiguration.getLongPressTimeout()) ignore = true;
            else if (Math.abs(dx) > slop && Math.abs(dx) > dy * 1.6f) {
                dragging = true;
                direction = dx < 0 ? -1 : 1;
                getParent().requestDisallowInterceptTouchEvent(true);
                MotionEvent cancel = MotionEvent.obtain(e);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
            }
        }
        if (!dragging) return super.dispatchTouchEvent(e);
        float threshold = right == null ? owner.dp(44) : Math.max(owner.dp(84), Math.min(owner.dp(148), getWidth() * .30f));
        boolean commit = !ignore && dx * direction >= threshold && Math.abs(dx) > dy * 1.6f;
        if (type == MotionEvent.ACTION_UP || type == MotionEvent.ACTION_CANCEL) {
            dragging = false;
            getParent().requestDisallowInterceptTouchEvent(false);
            if (type == MotionEvent.ACTION_UP && commit && isAttachedToWindow()) {
                reset();
                action.run(direction);
            } else settle();
        } else {
            if (commit && !ready) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            ready = commit;
            float distance = ignore ? 0 : Math.max(0, dx * direction);
            fraction = Math.min(1f, distance / threshold);
            float limit = owner.dp(right == null ? 34 : 126);
            offset = direction * limit * distance / (distance + threshold * .42f);
            invalidate();
        }
        return true;
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        if (offset == 0) { super.dispatchDraw(canvas); return; }
        canvas.save();
        if (right != null) {
            float a = offset > 0 ? 0 : getWidth() + offset;
            float b = offset > 0 ? offset : getWidth();
            canvas.save();
            canvas.clipRect(a, 0, b, getHeight());
            paint.setColor(ready ? owner.ACCENT : owner.ACCENT_SOFT);
            canvas.drawRect(a, 0, b, getHeight(), paint);
            if (!ready) {
                paint.setColor(owner.ACCENT);
                float line = (b - a) * fraction;
                canvas.drawRect(offset > 0 ? a : b - line, getHeight() - owner.dp(3),
                    offset > 0 ? a + line : b, getHeight(), paint);
            }
            paint.setColor(ready ? owner.ON_ACCENT : owner.ACCENT);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(owner.dp(14) * owner.fontScale);
            String label = offset > 0 ? right : left;
            if (ready) label = offset > 0 ? "松手完成" : "松手排期";
            if (paint.measureText(label) + owner.dp(6) > b - a) label = offset > 0 ? right : left;
            if (paint.measureText(label) + owner.dp(6) <= b - a)
                canvas.drawText(label, (a + b) / 2, (getHeight() - paint.ascent() - paint.descent()) / 2, paint);
            canvas.restore();
            canvas.clipRect(Math.max(offset, 0), 0, getWidth() + Math.min(offset, 0), getHeight());
        }
        canvas.translate(offset, 0);
        super.dispatchDraw(canvas);
        canvas.restore();
    }
}
