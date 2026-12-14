package cn.grow.personal;

import android.app.AlertDialog;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;

final class TaskSearch {
    static String searchable(JSONObject task) {
        StringBuilder text = new StringBuilder(task.optString("title"));
        text.append(' ').append(task.optString("topic")).append(' ').append(task.optString("note"));
        JSONArray steps = task.optJSONArray("subtasks");
        if (steps != null) for (int i = 0; i < steps.length(); i++) {
            JSONObject step = steps.optJSONObject(i);
            if (step != null) text.append(' ').append(TaskSteps.title(step));
        }
        return text.toString().toLowerCase(Locale.ROOT);
    }

    static void open(Main m) {
        ArrayList<JSONObject> tasks = TaskQueue.load(m, false);
        tasks.removeIf(t -> !m.filterSetId.isEmpty() && !m.filterSetId.equals(t.optString("setId")));
        ArrayList<String> keys = new ArrayList<>();
        for (JSONObject task : tasks) keys.add(searchable(task));
        ArrayList<JSONObject> shown = new ArrayList<>(tasks);
        LinearLayout panel = new LinearLayout(m);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(m.dp(16), m.dp(8), m.dp(16), m.dp(10));
        LinearLayout head = new LinearLayout(m);
        head.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(head, m.vParams(0, 7));
        TextView label = m.text(head, m.filterSetId.isEmpty() ? "查找未完成的待办" : "在这个待办集中查找", 17, m.INK, true);
        label.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        AlertDialog dialog = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, panel, true, true);
        m.styledButton(head, "关闭", m.RECESSED, m.SUB, 0, 12, 12, 10, v -> dialog.dismiss());
        EditText input = new EditText(m);
        input.setSingleLine(true);
        input.setTextColor(m.INK);
        input.setHintTextColor(m.MUTED);
        input.setTextSize(15 * m.fontScale);
        input.setHint("标题、主题、备注或步骤");
        input.setContentDescription("输入待办关键词");
        input.setBackground(m.round(m.RECESSED, m.HAIRLINE, 12));
        input.setPadding(m.dp(12), m.dp(12), m.dp(12), m.dp(12));
        panel.addView(input, m.vParams(0, 6));
        ListView list = new ListView(m);
        list.setDivider(null);
        panel.addView(list, new LinearLayout.LayoutParams(-1, Math.min(m.dp(340), m.getResources().getDisplayMetrics().heightPixels / 3), 1f));
        TextView empty = m.text(panel, "没有匹配的待办", 14, m.SUB, false);
        empty.setGravity(Gravity.CENTER);
        empty.setMinHeight(m.dp(90));
        list.setEmptyView(empty);
        BaseAdapter adapter = new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public JSONObject getItem(int position) { return shown.get(position); }
            public long getItemId(int position) { return position; }
            public View getView(int position, View convert, ViewGroup parent) {
                TextView row = convert == null ? new TextView(m) : (TextView)convert;
                JSONObject task = getItem(position);
                String title = task.optString("title");
                String detail = task.optString("topic", "行动") + "   ·   " + DayPlan.minutes(task) + " 分钟";
                if (task.optBoolean("hasDeadline", true) && task.optLong("end") > 0) detail += "   ·   " + Main.shortTime(task.optLong("end")) + " 截止";
                if (Store.todayDate().equals(task.optString("plannedDate"))) detail = "今天   ·   " + detail;
                SpannableString name = new SpannableString(title + "\n" + detail);
                name.setSpan(new android.text.style.RelativeSizeSpan(.79f), title.length()+1, name.length(), 0);
                name.setSpan(new android.text.style.ForegroundColorSpan(m.SUB), title.length()+1, name.length(), 0);
                row.setText(name);
                row.setMaxLines(3);
                row.setEllipsize(TextUtils.TruncateAt.END);
                row.setTextColor(m.INK);
                row.setTextSize(15 * m.fontScale);
                row.setPadding(m.dp(8), m.dp(10), m.dp(6), m.dp(10));
                row.setLineSpacing(m.dp(3), 1);
                row.setContentDescription("打开待办 " + title);
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, row, i, id) -> {
            JSONObject task = shown.get(i);
            dialog.dismiss();
            TabTodo.showTaskDetailModal(m, task, task.optInt("scene"));
        });
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable value) {
                String term = value.toString().trim().toLowerCase(Locale.ROOT);
                shown.clear();
                for (int i = 0; i < keys.size(); i++) if (keys.get(i).contains(term)) shown.add(tasks.get(i));
                adapter.notifyDataSetChanged();
                list.setSelection(0);
            }
        });
        m.trackDialog(dialog);
        dialog.show();
        input.requestFocus();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
    }
}
