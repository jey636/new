package cn.grow.personal;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.*;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;

/** Only the grip owns the gesture. Layout bounds stay fixed while translations preview the drop. */
final class QueueDrag implements Runnable {
    private final Main owner;
    private final List<JSONObject> tasks;
    private final ArrayList<View> cards = new ArrayList<>();
    private final Rect viewport = new Rect();
    private final int slop;
    private final int[] xy = new int[2];
    private int origin = -1, target;
    private float downY, pointerY;
    private int initialScroll;
    private boolean moving;

    QueueDrag(Main owner, List<JSONObject> tasks) {
        this.owner = owner;
        this.tasks = tasks;
        slop = ViewConfiguration.get(owner).getScaledTouchSlop();
    }

    void bind(LinearLayout row, View card, JSONObject task, int scene) {
        int index = cards.size();
        cards.add(card);
        View handle = new View(owner) {
            final Paint dots = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                dots.setColor(isPressed() ? owner.ACCENT : owner.MUTED);
                float gap = owner.dp(6);
                for (int x = -1; x <= 1; x += 2)
                    for (int y = -1; y <= 1; y++)
                        canvas.drawCircle(getWidth() / 2f + x * gap / 2, getHeight() / 2f + y * gap, gap * .25f, dots);
            }
            @Override protected void onDetachedFromWindow() {
                if (index == origin) finish(false);
                super.onDetachedFromWindow();
            }
        };
        handle.setFocusable(true);
        handle.setContentDescription("拖动排序 " + task.optString("title"));
        handle.setOnClickListener(v -> TabTodo.showCardQuickActions(owner, task, scene));
        handle.setOnTouchListener((v, event) -> touch(v, index, event));
        row.addView(handle, new LinearLayout.LayoutParams(owner.dp(42), owner.dp(48)));
    }

    private boolean touch(View handle, int index, MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (origin >= 0 || tasks.size() < 2) return false;
            origin = target = index;
            downY = pointerY = e.getRawY();
            initialScroll = owner.activeScroll.getScrollY();
            handle.getParent().requestDisallowInterceptTouchEvent(true);
            handle.setPressed(true);
            return true;
        }
        if (origin != index) return true;
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN) {
            handle.setPressed(false);
            finish(false);
        } else if (action == MotionEvent.ACTION_MOVE) {
            pointerY = e.getRawY();
            if (!moving && Math.abs(pointerY - downY) > slop) {
                moving = true;
                View card = cards.get(index);
                card.setElevation(owner.dp(7));
                card.setBackground(owner.round(owner.ELEVATED, owner.ACCENT, 16));
                handle.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                owner.activeScroll.postOnAnimation(this);
            }
            if (moving) preview();
        } else if (action == MotionEvent.ACTION_UP) {
            handle.setPressed(false);
            boolean click = !moving && e.getX() >= 0 && e.getX() < handle.getWidth()
                && e.getY() >= 0 && e.getY() < handle.getHeight();
            if (moving) {
                pointerY = e.getRawY();
                preview();
            }
            boolean inside = e.getRawX() >= viewport.left && e.getRawX() < viewport.right
                && pointerY >= viewport.top && pointerY <= viewport.bottom;
            finish(moving && inside);
            if (click) handle.performClick();
        }
        return true;
    }

    @Override public void run() {
        if (!moving || origin < 0) return;
        int edge = owner.dp(48);
        int speed = pointerY < viewport.top + edge ? -1 : pointerY > viewport.bottom - edge ? 1 : 0;
        if (speed != 0) {
            owner.activeScroll.scrollBy(0, speed * owner.dp(5));
            preview();
        }
        owner.activeScroll.postOnAnimation(this);
    }

    private void preview() {
        owner.activeScroll.getLocationOnScreen(xy);
        viewport.set(xy[0], xy[1], xy[0] + owner.activeScroll.getWidth(), xy[1] + owner.activeScroll.getHeight());
        viewport.bottom -= owner.dp(74);
        View card = cards.get(origin);
        float shift = pointerY - downY + owner.activeScroll.getScrollY() - initialScroll;
        ((View)card.getParent()).getLocationOnScreen(xy);
        float y = pointerY - xy[1];
        int dest = origin;
        while (dest > 0 && y < cards.get(dest).getTop()) dest--;
        while (dest < cards.size() - 1 && y > cards.get(dest).getBottom()) dest++;
        card.setTranslationY(shift);
        if (target == dest) return;
        target = dest;
        card.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        int space = card.getHeight() + ((LinearLayout.LayoutParams)card.getLayoutParams()).bottomMargin;
        for (int i = 0; i < cards.size(); i++) {
            if (i == origin) continue;
            int delta = i < origin && i >= dest ? space : i > origin && i <= dest ? -space : 0;
            cards.get(i).animate().translationY(delta).setDuration(130).start();
        }
    }

    private void finish(boolean commit) {
        int from = origin;
        origin = -1;
        moving = false;
        owner.activeScroll.removeCallbacks(this);
        owner.activeScroll.requestDisallowInterceptTouchEvent(false);
        for (int i = 0; i < cards.size(); i++) {
            View card = cards.get(i);
            card.animate().cancel();
            card.setTranslationY(0);
            if (i == from) {
                card.setElevation(0);
                card.setBackground(CraftViews.glassCardBg(owner, owner.th, owner.liquidGlass, 16));
            }
        }
        if (commit && from != target) {
            try {
                TaskQueue.move(owner, tasks.get(from).getString("id"), target - from,
                    owner.todoFilter, owner.filterSetId, tasks);
                owner.home();
                if (target == 0) owner.activeScroll.scrollTo(0, 0);
            } catch (Exception ex) {
                owner.note(ex.getMessage());
                owner.home();
            }
        }
    }
}
