package cn.grow.personal;

import android.animation.ValueAnimator;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Collections;
import java.util.List;
import java.util.Map;

final class TaskDeck extends LinearLayout {
    private final Main m;
    private final List<JSONObject> tasks;
    private final Map<String, Integer> minutes;
    private final int slop;
    private float x, y;
    private boolean dragging, ignore;

    TaskDeck(Main m, List<JSONObject> tasks, Map<String, Integer> minutes) {
        super(m);
        this.m = m;
        this.tasks = tasks;
        this.minutes = minutes;
        slop = ViewConfiguration.get(m).getScaledTouchSlop();
        setOrientation(VERTICAL);
        int index = Math.min(m.deckIndex, tasks.size() - 1);
        for (int i = 0; i < tasks.size(); i++) {
            if (m.deckTaskId.equals(tasks.get(i).optString("id"))) { index = i; break; }
        }
        show(index);
    }

    private Button nav(LinearLayout bar, String label, int delta) {
        Button b = m.styledButton(bar, label, m.RECESSED, m.ACCENT, 0, 14, 10, 8, v -> move(delta));
        b.setMinimumHeight(m.dp(44));
        b.setContentDescription(delta > 0 ? "下一项" : "上一项");
        b.setEnabled(valid(m.deckIndex + delta));
        if (!b.isEnabled()) b.setAlpha(.42f);
        return b;
    }

    private boolean valid(int i) { return i >= 0 && i < tasks.size(); }

    private void show(int index) {
        m.deckIndex = index;
        JSONObject task = tasks.get(index);
        m.deckTaskId = task.optString("id");
        removeAllViews();
        if (tasks.size() > 1) {
            LinearLayout bar = new LinearLayout(m);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            addView(bar, m.vParams(0, 10));
            nav(bar, "‹ 上一项", -1);
            TextView position = m.text(bar, (index + 1) + " / " + tasks.size(), 14, m.INK, true);
            position.setGravity(Gravity.CENTER);
            position.setFontFeatureSettings("tnum");
            position.setLayoutParams(new LayoutParams(0, -2, 1));
            nav(bar, "下一项 ›", 1);
        }
        TabTodo.addScenicTaskCard(m, this, task, true, minutes.getOrDefault(m.deckTaskId, 0));
        String today = Store.todayDate(), tomorrow = DayPlan.tomorrow(today);
        String current = task.optString("plannedDate");
        String date = current.isEmpty() ? "未安排" : current.equals(today) ? "今天" : current.equals(tomorrow) ? "明天" : current;
        m.text(this, "计划 · " + date + "  ·  截止和提醒不变", 12, m.SUB, false);
        LinearLayout row = new LinearLayout(m);
        addView(row, m.vParams(7, 0));
        String[] labels = {"今天", "明天", "不排期"};
        String[] targets = {today, tomorrow, ""};
        for (int i = 0; i < targets.length; i++) {
            String target = targets[i];
            boolean selected = current.equals(target);
            Button b = m.styledButton(row, labels[i], selected ? m.ACCENT_SOFT : m.ELEVATED,
                selected ? m.ACCENT : m.SUB, selected ? m.ACCENT : m.HAIRLINE, 14, 2, 9, v -> {
                    if (selected) return;
                    try {
                        TaskQueue.applyPlan(m, today, Collections.singletonList(task),
                            Collections.singletonMap(task.getString("id"), target));
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        m.home();
                    } catch (JSONException e) { m.note(e.getMessage()); m.home(); }
                });
            b.setContentDescription("单项安排" + labels[i]);
            b.setSelected(selected);
            b.setMinimumHeight(m.dp(44));
            LayoutParams p = new LayoutParams(0, -2, 1);
            if (i > 0) p.leftMargin = m.dp(8);
            b.setLayoutParams(p);
        }
    }

    private void move(int delta) {
        animate().cancel();
        if (delta != 0 && valid(m.deckIndex + delta)) {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            show(m.deckIndex + delta);
            announceForAccessibility((m.deckIndex + 1) + " / " + tasks.size() + "  " + tasks.get(m.deckIndex).optString("title"));
            setTranslationX(delta * m.dp(18));
        }
        if (ValueAnimator.areAnimatorsEnabled())
            animate().translationX(0).setDuration(160).setInterpolator(CraftViews.CALM_EASE).start();
        else setTranslationX(0);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            x = e.getRawX();
            y = e.getRawY();
            ignore = tasks.size() < 2;
            dragging = false;
        } else if (e.getPointerCount() != 1) ignore = true;
        else if (!ignore && e.getActionMasked() == MotionEvent.ACTION_MOVE) {
            float dx = Math.abs(e.getRawX() - x), dy = Math.abs(e.getRawY() - y);
            if (dx > slop && dx > dy * 1.5f) {
                dragging = true;
                animate().cancel();
                getParent().requestDisallowInterceptTouchEvent(true);
            } else if (dy > slop) ignore = true;
        }
        return dragging;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) return true;
        if (!dragging && !ignore) onInterceptTouchEvent(e);
        if (e.getPointerCount() > 1) ignore = true;
        float dx = e.getRawX() - x;
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (dragging) move(!ignore && action == MotionEvent.ACTION_UP && Math.abs(dx) >= m.dp(44)
                && Math.abs(dx) > Math.abs(e.getRawY() - y) * 1.5f ? (dx < 0 ? 1 : -1) : 0);
            dragging = false;
        } else if (dragging && !ignore && ValueAnimator.areAnimatorsEnabled()) {
            setTranslationX(Math.signum(dx) * Math.min(m.dp(40), Math.abs(dx) * .2f));
        }
        return true;
    }
}
