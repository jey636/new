package cn.grow.personal;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import org.json.JSONException;
import java.util.*;

final class DayPlan {
    static int minutes(JSONObject t) {
        int mins = t.optInt("focusMins", 25);
        return mins > 0 ? Math.min(1440, mins) : 25;
    }

    static void open(Main m) {
        String day = Store.todayDate();
        ArrayList<JSONObject> tasks = TaskQueue.load(m, false);
        tasks.removeIf(t -> !m.filterSetId.isEmpty() && !m.filterSetId.equals(t.optString("setId")));
        if (tasks.isEmpty()) { m.todoFilter = TaskQueue.TODAY; m.home(); m.editTask(null); return; }
        Set<String> selected = new HashSet<>();
        for (JSONObject t : tasks)
            if (day.equals(t.optString("plannedDate"))) selected.add(t.optString("id"));
        Set<String> initial = new HashSet<>(selected);
        LinearLayout panel = new LinearLayout(m);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(m.dp(16), m.dp(8), m.dp(16), m.dp(16));
        m.text(panel, m.filterSetId.isEmpty() ? "今天想做哪些事？" : "从这个待办集安排今天", 19, m.INK, true);
        TextView summary = m.text(panel, "", 14, m.ACCENT, true);
        summary.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        summary.setPadding(0, m.dp(7), 0, m.dp(12));
        EditText search = new EditText(m);
        search.setSingleLine(true);
        search.setHint("按标题或主题查找");
        search.setContentDescription("搜索待办");
        search.setTextSize(14);
        search.setTextColor(m.INK);
        search.setHintTextColor(m.MUTED);
        search.setPadding(m.dp(12), m.dp(10), m.dp(12), m.dp(10));
        search.setBackground(m.round(m.RECESSED, m.HAIRLINE, 12));
        panel.addView(search, m.vParams(0, 6));
        ListView list = new ListView(m);
        list.setDivider(null);
        panel.addView(list, new LinearLayout.LayoutParams(-1, Math.min(m.dp(360), (int)(m.getResources().getDisplayMetrics().heightPixels * .42)), 1));
        TextView empty = m.text(panel, "没有匹配的待办", 14, m.SUB, false);
        empty.setPadding(0, m.dp(14), 0, m.dp(14));
        list.setEmptyView(empty);
        TextView help = m.text(panel, "每项按一次专注估算。调整计划会保留截止时间和提醒。", 12, m.MUTED, false);
        help.setPadding(0, m.dp(8), 0, m.dp(10));
        LinearLayout controls = new LinearLayout(m);
        panel.addView(controls, m.vParams(0, 0));
        AlertDialog dialog = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, panel, true, true);

        Button cancel = m.styledButton(controls, "取消", m.RECESSED, m.SUB, 0, 12, 10, 12, v -> dialog.dismiss());
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -2, 1);
        left.rightMargin = m.dp(10);
        cancel.setLayoutParams(left);
        Button apply = m.styledButton(controls, "保存计划", m.ACCENT, m.ON_ACCENT, 0, 12, 10, 12, v -> {
            Map<String, Boolean> changes = new HashMap<>();
            for (JSONObject t : tasks) {
                String id = t.optString("id");
                if (initial.contains(id) != selected.contains(id)) changes.put(id, selected.contains(id));
            }
            try {
                TaskQueue.applyPlan(m, day, changes);
                dialog.dismiss();
                m.todoFilter = TaskQueue.TODAY;
                m.justCompleted = null;
                m.activeScroll.scrollTo(0, 0);
                m.home();
            } catch (JSONException e) { m.note(e.getMessage()); }
        });
        apply.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 2));
        Runnable totals = () -> {
            int total = 0;
            for (JSONObject t : tasks) if (selected.contains(t.optString("id"))) total += minutes(t);
            summary.setText("已选 " + selected.size() + " 项  ·  预计 " + Store.formatDurationCn(total));
        };
        totals.run();
        ArrayList<JSONObject> shown = new ArrayList<>(tasks);
        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public JSONObject getItem(int i) { return shown.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View reuse, ViewGroup parent) {
                JSONObject task = getItem(i);
                String name = task.optString("title");
                boolean checked = selected.contains(task.optString("id"));
                CheckBox row = reuse == null ? new CheckBox(m) : (CheckBox)reuse;
                row.setButtonTintList(ColorStateList.valueOf(checked ? m.ACCENT : m.MUTED));
                row.setTextColor(m.INK);
                row.setTextSize(15);
                row.setMinHeight(m.dp(64));
                row.setPadding(m.dp(7), m.dp(8), m.dp(6), m.dp(8));
                row.setChecked(checked);
                row.setClickable(false);
                row.setFocusable(false);
                row.setBackground(m.round(checked ? m.ACCENT_SOFT : 0, 0, 12));
                String detail = minutes(task) + " 分钟";
                long due = task.optLong("end");
                boolean dated = task.optBoolean("hasDeadline", task.optJSONArray("leads") != null && task.optJSONArray("leads").length() > 0);
                boolean late = dated && due > 0 && due <= System.currentTimeMillis();
                if (dated && due > 0) detail += (late ? "  ·  已逾期 " : "  ·  截止 ") + Main.shortTime(due);
                String prior = task.optString("plannedDate");
                if (!prior.isEmpty() && prior.compareTo(day) < 0) detail += "  ·  之前未完成";
                CharSequence shortName = TextUtils.ellipsize(name, row.getPaint(), Math.max(m.dp(120), parent.getWidth() - m.dp(66)), TextUtils.TruncateAt.END);
                SpannableString label = new SpannableString(shortName + "\n" + detail);
                int start = shortName.length() + 1;
                label.setSpan(new android.text.style.RelativeSizeSpan(.81f), start, label.length(), 0);
                label.setSpan(new android.text.style.ForegroundColorSpan(late ? m.URGENT : m.SUB), start, label.length(), 0);
                row.setText(label);
                row.setContentDescription("安排 " + name);
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, row, position, id) -> {
            String key = shown.get(position).optString("id");
            if (!selected.add(key)) selected.remove(key);
            adapter.notifyDataSetChanged();
            totals.run();
        });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int i, int n, int after) {}
            public void onTextChanged(CharSequence s, int i, int before, int n) {}
            public void afterTextChanged(Editable value) {
                String term = value.toString().trim().toLowerCase(Locale.ROOT);
                shown.clear();
                for (JSONObject t : tasks) if ((t.optString("title") + " " + t.optString("topic")).toLowerCase(Locale.ROOT).contains(term)) shown.add(t);
                adapter.notifyDataSetChanged();
                list.setSelection(0);
            }
        });
        panel.setFocusableInTouchMode(true);
        panel.requestFocus();
        m.trackDialog(dialog);
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }
    }
}
