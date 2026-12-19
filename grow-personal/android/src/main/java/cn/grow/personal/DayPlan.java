package cn.grow.personal;

import android.app.AlertDialog;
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

    static String tomorrow(String today) {
        return java.time.LocalDate.parse(today).plusDays(1).toString();
    }

    static boolean earlier(JSONObject t, String today) {
        String date = t.optString("plannedDate");
        if (t.optBoolean("done") || date.length() != 10 || date.compareTo(today) >= 0) return false;
        try { return java.time.LocalDate.parse(date).getYear() > 0; }
        catch (java.time.format.DateTimeParseException invalid) { return false; }
    }

    static String prefix(JSONObject t) {
        String day = t.optString("plannedDate");
        if (day.isEmpty()) return "";
        String today = Store.todayDate();
        if (today.equals(day)) return "今天 · ";
        if (tomorrow(today).equals(day)) return "明天 · ";
        return earlier(t, today) ? "之前未完成 · " : day + " · ";
    }

    static void pick(Main m, JSONObject task) {
        String day = Store.todayDate();
        String[] dates = {day, tomorrow(day), ""};
        String[] choices = {"今天", "明天", "不排期"};
        int selected = Arrays.asList(dates).indexOf(task.optString("plannedDate"));
        AlertDialog dialog = CraftViews.createGlassMenu(m, m.th, m.liquidGlass, "排期 · " + task.optString("title"),
            choices, selected, index -> {
                if (index == selected) return;
                try {
                    TaskQueue.applyPlan(m, day, Collections.singletonList(task),
                        Collections.singletonMap(task.getString("id"), dates[index]));
                    m.note(index == 2 ? "已取消排期" : "已安排到" + choices[index]);
                    m.home();
                } catch (JSONException e) { m.note(e.getMessage()); m.home(); }
            });
        m.trackDialog(dialog);
        dialog.show();
    }

    static void open(Main m) { open(m, false); }

    static void open(Main m, boolean review) {
        String day = Store.todayDate(), next = tomorrow(day);
        ArrayList<JSONObject> tasks = TaskQueue.load(m, false);
        Set<String> pending = new HashSet<>();
        if (review) {
            for (JSONObject t : tasks) {
                if (earlier(t, day) && (m.filterSetId.isEmpty() || m.filterSetId.equals(t.optString("setId"))))
                    pending.add(t.optString("id"));
            }
            if (pending.isEmpty()) { m.home(); m.note("之前的计划已经处理完了"); return; }
        } else tasks.removeIf(t -> !m.filterSetId.isEmpty() && !m.filterSetId.equals(t.optString("setId")));
        if (tasks.isEmpty()) { m.todoFilter = TaskQueue.TODAY; m.home(); m.editTask(null); return; }
        Map<String, String> draft = new HashMap<>();
        for (JSONObject t : tasks) draft.put(t.optString("id"), t.optString("plannedDate"));
        LinearLayout panel = new LinearLayout(m);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(m.dp(16), m.dp(8), m.dp(16), m.dp(16));
        LinearLayout heading = new LinearLayout(m);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(heading, m.vParams(0, 0));
        TextView title = m.text(heading, review ? "之前未完成" : m.filterSetId.isEmpty() ? "安排待办" : "安排这个待办集", 19, m.INK, true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        Button bulk = review ? m.styledButton(heading, "全部加入今天", m.ACCENT_SOFT, m.ACCENT, 0, 14, 10, 10, null) : null;
        if (review) bulk.setMinimumHeight(m.dp(44));
        LinearLayout totals = new LinearLayout(m);
        panel.addView(totals, m.vParams(12, 10));
        TextView[] stats = new TextView[2];
        String[] labels = {"今天", "明天"};
        String[] dates = {day, next};
        for (int i = 0; i < 2; i++) {
            TextView stat = stats[i] = m.text(totals, "", 14, m.ACCENT, true);
            stat.setPadding(m.dp(12), m.dp(10), m.dp(8), m.dp(10));
            stat.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i == 0) lp.rightMargin = m.dp(8);
            stat.setLayoutParams(lp);
        }
        EditText search = new EditText(m);
        search.setSingleLine(true);
        search.setHint("搜索标题、主题、备注或步骤");
        search.setContentDescription("搜索待办");
        search.setTextSize(14);
        search.setTextColor(m.INK);
        search.setHintTextColor(m.MUTED);
        search.setPadding(m.dp(12), m.dp(10), m.dp(12), m.dp(10));
        search.setBackground(m.round(m.RECESSED, m.HAIRLINE, 12));
        panel.addView(search, m.vParams(0, 6));
        ListView list = new ListView(m);
        list.setDivider(null);
        panel.addView(list, new LinearLayout.LayoutParams(-1, Math.min(m.dp(392), (int)(m.getResources().getDisplayMetrics().heightPixels * .42)), 1));
        TextView empty = m.text(panel, "没有匹配的待办", 14, m.SUB, false);
        empty.setPadding(0, m.dp(14), 0, m.dp(14));
        list.setEmptyView(empty);
        TextView help = m.text(panel, "", 12, m.SUB, false);
        help.setPadding(0, m.dp(8), 0, m.dp(10));
        LinearLayout controls = new LinearLayout(m);
        panel.addView(controls, m.vParams(0, 0));
        AlertDialog dialog = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, panel, true, true);
        Button cancel = m.styledButton(controls, "取消", m.RECESSED, m.SUB, 0, 12, 10, 12, v -> dialog.dismiss());
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -2, 1);
        left.rightMargin = m.dp(10);
        cancel.setLayoutParams(left);
        Button apply = m.styledButton(controls, "保存计划", m.ACCENT, m.ON_ACCENT, 0, 12, 10, 12, v -> {
            try {
                TaskQueue.applyPlan(m, day, tasks, draft);
                dialog.dismiss();
                boolean addedToday = review && pending.stream().anyMatch(id -> day.equals(draft.get(id)));
                if (!review) m.todoFilter = draft.containsValue(day) ? TaskQueue.TODAY : 0;
                else if (addedToday) m.todoFilter = TaskQueue.TODAY;
                m.justCompleted = null;
                m.activeScroll.scrollTo(0, 0);
                m.home();
            } catch (JSONException e) { m.note(e.getMessage()); }
        });
        apply.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 2));
        class Planner extends BaseAdapter {
            final ArrayList<JSONObject> shown = new ArrayList<>();
            int filter = -1;

            boolean conflicts(JSONObject t, String target) {
                return dated(t) && !target.isEmpty() && Store.dateOf(t.optLong("end")).compareTo(target) < 0;
            }

            boolean dated(JSONObject t) {
                return t.optLong("end") > 0 && t.optBoolean("hasDeadline",
                    t.optJSONArray("leads") != null && t.optJSONArray("leads").length() > 0);
            }

            void refresh() {
                int[] count = new int[2], mins = new int[2];
                int conflicts = 0, changed = 0, extra = 0;
                String term = search.getText().toString().trim().toLowerCase(Locale.ROOT);
                shown.clear();
                for (JSONObject t : tasks) {
                    String id = t.optString("id"), target = draft.get(id);
                    boolean edited = !target.equals(t.optString("plannedDate"));
                    if (edited) {
                        changed++;
                        if (day.equals(target)) extra += minutes(t);
                    }
                    for (int i = 0; i < 2; i++) if (dates[i].equals(target)) {
                        count[i]++;
                        mins[i] += minutes(t);
                        if ((!review || edited) && conflicts(t, target)) conflicts++;
                    }
                    if ((!review || pending.contains(id)) && (filter < 0 || dates[filter].equals(target)) &&
                        (term.isEmpty() || TaskSearch.searchable(t).contains(term))) shown.add(t);
                }
                for (int i = 0; i < 2; i++) {
                    TextView stat = stats[i];
                    stat.setText(labels[i] + "  " + count[i] + " 项\n" + Store.formatDurationCn(mins[i]));
                    stat.setSelected(i == filter);
                    if (review) {
                        stat.setContentDescription(labels[i] + "合计 " + count[i] + " 项 " + mins[i] + " 分钟");
                        stat.setBackground(m.round(m.RECESSED, 0, 14));
                        continue;
                    }
                    stat.setBackground(m.round(i == filter ? m.ACCENT : m.ACCENT_SOFT, 0, 14));
                    stat.setTextColor(i == filter ? m.ON_ACCENT : m.ACCENT);
                    stat.setContentDescription((i == filter ? "显示全部" : "只看") + labels[i] + "计划");
                }
                help.setTextColor(conflicts > 0 ? m.URGENT : m.SUB);
                help.setText(conflicts > 0 ? conflicts + " 项安排在截止日之后，原提醒不变。" : "点任务切换今天、明天或不排期。截止和提醒不变。");
                if (review) {
                    bulk.setText(term.isEmpty() ? "全部加入今天" : "加入匹配的 " + shown.size() + " 项到今天");
                    bulk.setEnabled(!shown.isEmpty());
                    apply.setEnabled(changed > 0);
                    apply.setAlpha(changed > 0 ? 1f : .55f);
                    String summary = changed == 0 ? "点任务切换今天、明天或原日期" :
                        "已调整 " + changed + " 项 · 今天增加 " + Store.formatDurationCn(extra);
                    help.setText(summary + (conflicts > 0 ? "\n" + conflicts + " 项晚于截止日，原提醒不变" : " · 截止和提醒不变"));
                }
                empty.setText(filter < 0 ? "没有匹配的待办" : "暂无匹配项，再点上方日期查看全部");
                notifyDataSetChanged();
            }

            @Override public int getCount() { return shown.size(); }
            @Override public JSONObject getItem(int i) { return shown.get(i); }
            @Override public long getItemId(int i) { return i; }


            @Override public View getView(int i, View reuse, ViewGroup parent) {
                JSONObject t = getItem(i);
                String name = t.optString("title"), id = t.optString("id"), target = draft.get(id);
                LinearLayout row = (LinearLayout)reuse;
                if (row == null) {
                    row = new LinearLayout(m);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(0, m.dp(9), 0, m.dp(9));
                    LinearLayout info = new LinearLayout(m);
                    info.setOrientation(LinearLayout.VERTICAL);
                    row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
                    TextView title = m.text(info, "", 15, m.INK, true);
                    title.setMaxLines(2);
                    title.setEllipsize(TextUtils.TruncateAt.END);
                    m.text(info, "", 12, m.SUB, false).setPadding(0, m.dp(4), 0, 0);
                    for (String label : labels) {
                        Button b = m.styledButton(row, label, m.RECESSED, m.SUB, 0, 12, 8, 10, null);
                        b.setMinimumWidth(m.dp(50));
                        b.setMinimumHeight(m.dp(44));
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                        lp.leftMargin = m.dp(6);
                        b.setLayoutParams(lp);
                    }
                }
                LinearLayout info = (LinearLayout)row.getChildAt(0);
                ((TextView)info.getChildAt(0)).setText(name);
                String restore = review ? t.optString("plannedDate") : "";
                row.setOnClickListener(v -> {
                    draft.put(id, day.equals(target) ? next : next.equals(target) ? restore : day);
                    refresh();
                });
                TextView detail = (TextView)info.getChildAt(1);
                String hint = minutes(t) + " 分钟";
                if (dated(t)) hint += " · " + Main.shortTime(t.optLong("end")) + " 截止";
                if (review) hint = "原定 " + restore.substring(5) + " · " + hint;
                else if (!target.isEmpty() && !day.equals(target) && !next.equals(target))
                    hint += target.compareTo(day) < 0 ? " · 之前未完成" : " · " + target;
                detail.setText(hint);
                detail.setTextColor(conflicts(t, target) || dated(t) && t.optLong("end") <= System.currentTimeMillis() ? m.URGENT : m.SUB);
                for (int j = 0; j < 2; j++) {
                    String date = dates[j];
                    Button b = (Button)row.getChildAt(j + 1);
                    boolean on = date.equals(target);
                    b.setSelected(on);
                    b.setContentDescription("安排" + labels[j] + " " + name);
                    b.setBackground(m.ripple(on ? m.ACCENT : m.RECESSED, 0, 12, 0x1A808080));
                    b.setTextColor(on ? m.ON_ACCENT : m.SUB);
                    b.setOnClickListener(v -> {
                        draft.put(id, on ? restore : date);
                        refresh();
                    });
                }
                return row;
            }
        }
        Planner planner = new Planner();
        list.setAdapter(planner);
        if (review) bulk.setOnClickListener(v -> {
            for (JSONObject t : planner.shown) draft.put(t.optString("id"), day);
            planner.refresh();
        });
        else for (int i = 0; i < 2; i++) {
            int idx = i;
            stats[i].setOnClickListener(v -> {
                planner.filter = planner.filter == idx ? -1 : idx;
                planner.refresh();
                list.setSelection(0);
            });
        }
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int i, int n, int after) {}
            public void onTextChanged(CharSequence s, int i, int before, int n) {}
            public void afterTextChanged(Editable value) {
                planner.refresh();
                list.setSelection(0);
            }
        });
        planner.refresh();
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
