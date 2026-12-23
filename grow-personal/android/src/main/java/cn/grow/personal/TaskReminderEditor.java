package cn.grow.personal;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Build;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.TreeSet;

final class TaskReminderEditor {
    private final Main activity;
    private final Calendar due = Calendar.getInstance();
    private final TreeSet<Integer> leads = new TreeSet<>(Collections.reverseOrder());
    private final Button deadlineRow;
    private final Button reminderRow;
    private boolean userSelected;

    TaskReminderEditor(Main activity, LinearLayout container, JSONObject task, boolean enabled) {
        this.activity = activity;
        if (task != null && task.optLong("end") > 0 && (enabled || task.optLong("end") > due.getTimeInMillis())) {
            due.setTimeInMillis(task.optLong("end"));
        } else {
            due.add(Calendar.HOUR_OF_DAY, 2);
            roundToMinute(due);
        }
        JSONArray saved = task == null ? null : task.optJSONArray("leads");
        if (saved != null) {
            for (int i = 0; i < saved.length(); i++) leads.add(saved.optInt(i));
        }
        userSelected = !leads.isEmpty() || (enabled && saved != null);
        if (!userSelected) chooseDefault();
        deadlineRow = formRow(container, "结束时间", v -> chooseDeadline());
        reminderRow = formRow(container, "提前提醒", v -> chooseReminders());
        refresh();
    }

    private Button formRow(LinearLayout box, String name, View.OnClickListener listener) {
        Button row = activity.styledButton(box, name, activity.RECESSED, activity.INK, activity.HAIRLINE, 12, 14, 9, listener);
        row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(activity.dp(48));
        row.setLayoutParams(activity.vParams(2, 4));
        row.setContentDescription(name);
        return row;
    }

    long deadline() { return due.getTimeInMillis(); }

    JSONArray valuesForSave() {
        String error = errorFor(leads);
        if (error != null) {
            refresh();
            throw new IllegalArgumentException(error);
        }
        return new JSONArray(leads);
    }

    private String errorFor(Collection<Integer> chosen) {
        if (chosen.size() > 8) return "最多选择 8 次提醒";
        long now = System.currentTimeMillis();
        ArrayList<String> past = new ArrayList<>();
        for (int n : chosen) {
            if (n < 1 || n > 999999) return "提前分钟数需为 1 至 999999";
            if (at(n) <= now) past.add(Alarms.leadLabel(n));
        }
        return past.isEmpty() ? null : "已错过提前 " + TextUtils.join("、", past) + " 的提醒，请调整";
    }

    private long at(int minutes) { return deadline() - minutes * 60000L; }

    private void chooseDefault() {
        leads.clear();
        leads.add(at(10) > System.currentTimeMillis() ? 10 : 1);
    }

    private void refresh() {
        String until = Main.time(deadline());
        ArrayList<String> labels = new ArrayList<>();
        for (int n : leads) labels.add(Alarms.leadLabel(n));
        String summary = labels.isEmpty() ? "无" : TextUtils.join("、", labels);
        String issue = errorFor(leads);
        deadlineRow.setText("结束时间    " + until + "  ›");
        reminderRow.setText("提前提醒    " + summary + "  ›" + (issue == null ? "" : "\n" + issue));
        reminderRow.setTextColor(issue == null ? activity.INK : activity.URGENT);
        if (Build.VERSION.SDK_INT >= 30) {
            deadlineRow.setStateDescription(until);
            reminderRow.setStateDescription(issue == null ? summary : issue);
        } else {
            deadlineRow.setContentDescription("结束时间，" + until);
            reminderRow.setContentDescription("提前提醒，" + (issue == null ? summary : issue));
        }
    }

    private static void roundToMinute(Calendar value) {
        value.set(Calendar.SECOND, 0);
        value.set(Calendar.MILLISECOND, 0);
    }

    void proposeTomorrow() {
        Calendar tomorrow = Calendar.getInstance();
        tomorrow.add(Calendar.DAY_OF_YEAR, 1);
        tomorrow.set(Calendar.HOUR_OF_DAY,due.get(Calendar.HOUR_OF_DAY));
        tomorrow.set(Calendar.MINUTE,due.get(Calendar.MINUTE));
        setDeadline(tomorrow);
    }

    private void setDeadline(Calendar chosen) {
        roundToMinute(chosen);
        due.setTimeInMillis(chosen.getTimeInMillis());
        if (!userSelected) chooseDefault();
        refresh();
    }

    private void chooseDeadline() {
        Calendar evening = Calendar.getInstance();
        evening.set(Calendar.HOUR_OF_DAY, 20);
        evening.set(Calendar.MINUTE, 0);
        roundToMinute(evening);
        boolean tomorrow = evening.getTimeInMillis() <= System.currentTimeMillis();
        if (tomorrow) evening.add(Calendar.DATE, 1);
        String[] choices = {"+5分钟", "+30分钟", "+1小时", "+2小时",
            tomorrow ? "明晚20:00" : "今晚20:00", "明早9:00", "自选日期时间"};
        CraftViews.createGlassMenu(activity, activity.th, activity.liquidGlass, "结束时间", choices, -1, index -> {
            if (index == 6) { pickDateTime(); return; }
            if (index == 4) { setDeadline(evening); return; }
            Calendar chosen = Calendar.getInstance();
            if (index == 5) {
                chosen.add(Calendar.DATE, 1);
                chosen.set(Calendar.HOUR_OF_DAY, 9);
                chosen.set(Calendar.MINUTE, 0);
            } else {
                int[] minutes = {5, 30, 60, 120};
                chosen.add(Calendar.MINUTE, minutes[index]);
            }
            setDeadline(chosen);
        }).show();
    }

    private void pickDateTime() {
        Calendar chosen = (Calendar) due.clone();
        new DatePickerDialog(activity, (datePicker, year, month, day) -> {
            chosen.set(year, month, day);
            new TimePickerDialog(activity, (timePicker, hour, minute) -> {
                chosen.set(Calendar.HOUR_OF_DAY, hour);
                chosen.set(Calendar.MINUTE, minute);
                setDeadline(chosen);
            }, chosen.get(Calendar.HOUR_OF_DAY), chosen.get(Calendar.MINUTE), true).show();
        }, chosen.get(Calendar.YEAR), chosen.get(Calendar.MONTH), chosen.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void chooseReminders() {
        TreeSet<Integer> draft = new TreeSet<>(leads);
        TreeSet<Integer> options = new TreeSet<>();
        options.addAll(draft);
        for (int n : Main.PRESET_LEADS) options.add(n);
        Context context = activity;
        LinearLayout sheet = new LinearLayout(context);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setFocusableInTouchMode(true);
        sheet.setPadding(activity.dp(18), activity.dp(6), activity.dp(18), activity.dp(12));
        activity.text(sheet, "提前提醒", 17, activity.INK, true).setPadding(0, 0, 0, activity.dp(8));
        ScrollView scroll = new ScrollView(context);
        sheet.addView(scroll, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, activity.dp(6));
        box.setFocusableInTouchMode(true);
        scroll.addView(box);
        LinearLayout choices = new LinearLayout(context);
        choices.setOrientation(LinearLayout.VERTICAL);
        box.addView(choices);
        LinearLayout custom = new LinearLayout(context);
        custom.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(custom);
        EditText input = new EditText(context);
        input.setHint("自定义分钟");
        input.setHintTextColor(activity.MUTED);
        input.setTextColor(activity.INK);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        custom.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button add = activity.styledButton(custom, "添加", activity.ACCENT_SOFT, activity.ACCENT, 0, 12, 14, 9, null);
        add.setMinimumHeight(activity.dp(48));
        TextView feedback = activity.text(box, "", 13, activity.SUB, false);
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        Runnable render = () -> {
            choices.removeAllViews();
            for (int n : options) {
                boolean missed = at(n) <= System.currentTimeMillis();
                if (missed && !draft.contains(n)) continue;
                LinearLayout line = new LinearLayout(context);
                line.setGravity(Gravity.CENTER_VERTICAL);
                choices.addView(line);
                CheckBox check = new CheckBox(context);
                check.setText(Alarms.leadLabel(n));
                check.setMinHeight(activity.dp(48));
                check.setChecked(draft.contains(n));
                check.setTextColor(activity.INK);
                check.setButtonTintList(new ColorStateList(
                    new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                    new int[]{activity.ACCENT, activity.MUTED}));
                line.addView(check, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                TextView when = new TextView(context);
                when.setText(missed ? "已错过" : Main.shortTime(at(n)));
                when.setTextColor(missed ? activity.URGENT : activity.SUB);
                line.addView(when);
                when.setOnClickListener(v -> check.performClick());
                check.setOnClickListener(v -> {
                    if (check.isChecked()) {
                        if (draft.size() >= 8 || at(n) <= System.currentTimeMillis()) {
                            check.setChecked(false);
                            if (at(n) <= System.currentTimeMillis()) choices.removeView(line);
                            feedback.setText(draft.size() >= 8 ? "最多选择 8 次提醒" : "该提醒时刻已过");
                            return;
                        }
                        draft.add(n);
                    } else {
                        draft.remove(n);
                        if (at(n) <= System.currentTimeMillis()) choices.removeView(line);
                    }
                    feedback.setText("已选 " + draft.size() + " 次提醒");
                });
            }
            feedback.setText("已选 " + draft.size() + " 次提醒");
        };
        render.run();
        add.setOnClickListener(v -> {
            String raw = input.getText().toString().trim();
            if (!raw.matches("[1-9][0-9]{0,5}")) { input.setError("请输入 1 至 999999 的整数分钟"); return; }
            int n = Integer.parseInt(raw);
            if (draft.contains(n)) { input.setError("此提醒已选"); return; }
            if (draft.size() >= 8) { input.setError("最多选择 8 次提醒"); return; }
            if (at(n) <= System.currentTimeMillis()) { input.setError("此提醒时刻已过，请减少分钟数"); return; }
            options.add(n);
            draft.add(n);
            input.setText("");
            InputMethodManager ime = activity.getSystemService(InputMethodManager.class);
            if (ime != null) ime.hideSoftInputFromWindow(input.getWindowToken(), 0);
            sheet.requestFocus();
            render.run();
        });
        LinearLayout actions = new LinearLayout(context);
        sheet.addView(actions, activity.vParams(8, 0));
        AlertDialog dialog = CraftViews.createGlassSheet(activity, activity.th, activity.liquidGlass, sheet, true, true);
        Button cancel = activity.styledButton(actions, "取消", activity.RECESSED, activity.SUB, 0, 12, 14, 10,
            v -> dialog.dismiss());
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        left.setMargins(0, 0, activity.dp(8), 0);
        cancel.setLayoutParams(left);
        cancel.setMinimumHeight(activity.dp(48));
        Button confirm = activity.styledButton(actions, "确定", activity.ACCENT, activity.ON_ACCENT, 0, 12, 14, 10, null);
        confirm.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        confirm.setMinimumHeight(activity.dp(48));
        confirm.setOnClickListener(v -> {
            if (input.length() > 0) { input.setError("请点添加，或清空此项"); return; }
            String error = errorFor(draft);
            if (error != null) { feedback.setText(error); return; }
            leads.clear();
            leads.addAll(draft);
            userSelected = true;
            refresh();
            dialog.dismiss();
        });
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }
        dialog.show();
    }
}
