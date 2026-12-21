package cn.grow.personal;

import android.animation.ValueAnimator;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Collections;
import java.util.List;
import java.util.Map;

final class TaskDeck extends SwipeSurface {
    private final Main m;
    private final List<JSONObject> tasks;
    private final Map<String, Integer> seconds;

    TaskDeck(Main m, List<JSONObject> tasks, Map<String, Integer> seconds) {
        super(m);
        this.m = m;
        this.tasks = tasks;
        this.seconds = seconds;
        if (tasks.size() > 1) gestures(null, null, direction -> move(-direction));
        setOrientation(VERTICAL);
        int index = Math.min(m.deckIndex, tasks.size() - 1);
        for (int i = 0; i < tasks.size(); i++) {
            if (m.deckTaskId.equals(tasks.get(i).optString("id"))) { index = i; break; }
        }
        show(index);
    }

    private void nav(LinearLayout bar, String label, int delta) {
        Button b = m.styledButton(bar, label, m.RECESSED, m.ACCENT, 0, 14, 10, 8, v -> move(delta));
        b.setMinimumHeight(m.dp(44));
        b.setContentDescription(delta > 0 ? "下一项" : "上一项");
        b.setEnabled(delta > 0 || valid(m.deckIndex + delta));
        if (!b.isEnabled()) b.setAlpha(.42f);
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
        TabTodo.addScenicTaskCard(m, this, task, true, seconds.getOrDefault(m.deckTaskId, 0));
        if (tasks.size() > 1) {
            int following = (index + 1) % tasks.size();
            JSONObject next = tasks.get(following);
            String name = next.optString("title");
            LinearLayout preview = new LinearLayout(m);
            preview.setBackground(m.ripple(m.ELEVATED, m.HAIRLINE, 17, 0x16808080));
            preview.setGravity(Gravity.CENTER_VERTICAL);
            preview.setPadding(m.dp(14), m.dp(6), m.dp(5), m.dp(6));
            preview.setMinimumHeight(m.dp(48));
            preview.setContentDescription("查看下一项 " + name);
            preview.setOnClickListener(v -> move(1));
            addView(preview, m.vParams(0, 10));
            LinearLayout summary = new LinearLayout(m);
            summary.setOrientation(VERTICAL);
            preview.addView(summary, new LayoutParams(0, -2, 1));
            TextView title = m.text(summary, "下一项  ·  " + name, 14, m.INK, true);
            title.setMaxLines(2);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            int minutes = Math.max(1, next.optInt("focusMins", Store.getDefaultFocusMins(m)));
            m.text(summary, minutes + " 分钟  ›", 12, m.SUB, false).setPadding(0, m.dp(3), 0, 0);
            TabTodo.addNextFocus(m, preview, next);
        }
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
        int dest = (m.deckIndex + delta) % tasks.size();
        if (dest != m.deckIndex && valid(dest)) {
            show(dest);
            announceForAccessibility((m.deckIndex + 1) + " / " + tasks.size() + "  " + tasks.get(m.deckIndex).optString("title"));
            setTranslationX(delta * m.dp(18));
        }
        if (ValueAnimator.areAnimatorsEnabled())
            animate().translationX(0).setDuration(160).setInterpolator(CraftViews.CALM_EASE).start();
        else setTranslationX(0);
    }
}
