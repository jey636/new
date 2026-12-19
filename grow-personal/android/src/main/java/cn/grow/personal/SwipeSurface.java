package cn.grow.personal;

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

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int type = e.getActionMasked();
        if (type == MotionEvent.ACTION_DOWN) {
            x = e.getRawX();
            y = e.getRawY();
            ignore = action == null || x < owner.dp(24) || x > getResources().getDisplayMetrics().widthPixels - owner.dp(24)
                || (right != null && e.getX() > getWidth() - owner.dp(44));
            dragging = ready = false;
            offset = 0;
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
            offset = 0;
            invalidate();
            getParent().requestDisallowInterceptTouchEvent(false);
            if (type == MotionEvent.ACTION_UP && commit && isAttachedToWindow()) action.run(dx < 0 ? -1 : 1);
        } else {
            if (commit && !ready) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            ready = commit;
            offset = ignore ? 0 : Math.copySign(Math.min(Math.abs(dx), owner.dp(right == null ? 28 : 112)), dx);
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
            paint.setColor(ready ? owner.ON_ACCENT : owner.ACCENT);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(owner.dp(14) * owner.fontScale);
            String label = offset > 0 ? right : left;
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
