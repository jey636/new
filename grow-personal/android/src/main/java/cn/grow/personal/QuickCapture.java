package cn.grow.personal;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.List;
import org.json.JSONObject;
import org.json.JSONException;

final class QuickCapture {
    private static GradientDrawable fill(Activity a, int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(CraftViews.dp(a, 14));
        return bg;
    }

    static void inline(Main m) {
        String set = m.filterSetId;
        String day = m.todoFilter == TaskQueue.TODAY ? Store.todayDate() : "";
        SharedPreferences drafts = m.getSharedPreferences("capture_drafts", 0);
        String key = "inline:" + set;
        LinearLayout bar = new LinearLayout(m);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        android.content.res.Configuration cfg = m.getResources().getConfiguration();
        boolean compact = cfg.screenWidthDp < 360 || cfg.fontScale * m.fontScale > 1.1f;
        bar.setBackground(m.round(m.ELEVATED, m.HAIRLINE, 18));
        bar.setPadding(m.dp(4), m.dp(4), m.dp(4), m.dp(4));
        m.page.addView(bar, m.vParams(0, 5));
        EditText field = new EditText(m);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setBackground(null);
        field.setTextSize((compact ? 14 : 15) * m.fontScale);
        field.setTextColor(m.INK);
        field.setHintTextColor(m.SUB);
        field.setHint(!day.isEmpty() ? "添加到今天…" : set.isEmpty() ? "写下待办，回车添加" : "添加到这个待办集…");
        field.setContentDescription("首页快记");
        field.setPadding(m.dp(compact ? 8 : 12), m.dp(9), m.dp(5), m.dp(9));
        field.setMinimumHeight(m.dp(48));
        field.setText(drafts.getString(key, ""));
        field.setSelection(field.length());
        bar.addView(field, new LinearLayout.LayoutParams(0, -2, 1));

        Button plan = m.styledButton(bar, "记计划", m.ACCENT_SOFT, m.ACCENT, 0, 12, compact ? 8 : 12, 10, v -> {
            hideKeyboard(field);
            dailyPlan(m);
        });
        plan.setMinimumHeight(m.dp(48));
        Button details = m.styledButton(bar, "详情", 0, m.ACCENT, 0, 12, compact ? 7 : 10, 10, v -> {
            hideKeyboard(field);
            m.createFromQuickEntry(field.getText().toString(), key);
        });
        details.setMinimumHeight(m.dp(48));
        details.setContentDescription("补充时间与提醒");
        Button save = m.styledButton(bar, "", m.ACCENT, m.ON_ACCENT, 0, 14, compact ? 10 : 14, 10, null);
        save.setMinimumHeight(m.dp(48));
        Runnable refresh = () -> {
            boolean empty = field.length() == 0;
            if (save.getTag() != null && save.getTag().equals(empty)) return;
            save.setTag(empty);
            plan.setVisibility(empty ? View.VISIBLE : View.GONE);
            details.setVisibility(empty ? View.GONE : View.VISIBLE);
            save.setBackground(m.ripple(empty ? m.ACCENT_SOFT : m.ACCENT, 0, 14, 0x1A808080));
            save.setTextColor(empty ? m.ACCENT : m.ON_ACCENT);
            save.setText(empty ? "＋ 新建" : "添加");
            save.setContentDescription(empty ? "新建待办" : "添加待办");
        };
        refresh.run();
        field.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int i, int n, int after) {}
            public void onTextChanged(CharSequence s, int i, int before, int n) {}
            public void afterTextChanged(Editable value) {
                if (value.length() == 0) drafts.edit().remove(key).apply();
                else drafts.edit().putString(key, value.toString()).apply();
                refresh.run();
            }
        });
        save.setOnClickListener(v -> {
            if (!field.isAttachedToWindow() || !v.isEnabled()) return;
            if (field.length() == 0) {
                hideKeyboard(field);
                m.editTask(null);
                return;
            }
            try {
                TaskQueue.capture(m, field.getText().toString(), TaskQueue.Placement.END, "", set, day);
            } catch (JSONException e) {
                field.setError(e.getMessage());
                return;
            }
            v.setEnabled(false);
            drafts.edit().remove(key).apply();
            hideKeyboard(field);
            if (day.isEmpty()) m.todoFilter = 0;
            m.home();
            m.note(day.isEmpty() ? "已添加到清单末尾" : "已添加到今天");
        });
        field.setOnFocusChangeListener((v, focused) -> bar.setBackground(
            m.round(m.ELEVATED, focused ? m.ACCENT : m.HAIRLINE, 18)));
        field.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE && (event == null || event.getKeyCode() != KeyEvent.KEYCODE_ENTER)) return false;
            if (event != null && (event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() > 0)) return true;
            if (android.view.inputmethod.BaseInputConnection.getComposingSpanStart(field.getText()) >= 0) return false;
            if (field.length() == 0) hideKeyboard(field); else save.performClick();
            return true;
        });
    }

    static void dailyPlan(Main m) {
        boolean tomorrow = m.tab == 0 && Store.shiftDate(Store.todayDate(), 1).equals(m.previewDay);
        dailyPlan(m, tomorrow);
    }

    static void dailyPlan(Main m, boolean nextDay) {
        SharedPreferences drafts = m.getSharedPreferences("capture_drafts", 0);
        String key = "daily-plan";
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(18), m.dp(10), m.dp(18), m.dp(18));
        ScrollView scroll = new ScrollView(m);
        scroll.addView(box);
        AlertDialog dialog = CraftViews.createGlassSheet(m, m.th, Store.isLiquidGlass(m), scroll, true, true);
        LinearLayout head = new LinearLayout(m);
        head.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(head);
        m.text(head, "记计划", 18, m.INK, true).setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        Button close = m.styledButton(head, "关闭", 0, m.SUB, 0, 12, 12, 8, v -> dialog.dismiss());
        close.setMinimumHeight(m.dp(48));
        EditText input = new EditText(m);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setContentDescription("计划快记内容");
        input.setHint("想完成哪件事？");
        input.setHintTextColor(m.SUB);
        input.setTextColor(m.INK);
        input.setTextSize(16 * m.fontScale);
        input.setPadding(m.dp(14), m.dp(12), m.dp(14), m.dp(12));
        input.setMinimumHeight(m.dp(54));
        input.setBackground(m.round(m.RECESSED, m.HAIRLINE, 14));
        input.setText(drafts.getString(key, ""));
        input.setSelection(input.length());
        box.addView(input, m.vParams(4, 10));
        TextView hint = m.text(box, nextDay ? "回车记到明天，已有计划会保留" : "回车记到今天，已有计划会保留", 13, m.SUB, false);
        LinearLayout actions = new LinearLayout(m);
        box.addView(actions, m.vParams(12, 0));
        Button today = m.styledButton(actions, "记到今天", m.ACCENT, m.ON_ACCENT, 0, 14, 4, 10, null);
        Button tomorrow = m.styledButton(actions, "记到明天", m.ACCENT_SOFT, m.ACCENT, 0, 14, 4, 10, null);
        if (nextDay) {
            today.setBackground(m.ripple(m.ACCENT_SOFT, 0, 14, 0x1A808080));
            today.setTextColor(m.ACCENT);
            tomorrow.setBackground(m.ripple(m.ACCENT, 0, 14, 0x1A808080));
            tomorrow.setTextColor(m.ON_ACCENT);
        }
        Button review = m.styledButton(box, "查看计划", m.RECESSED, m.ACCENT, 0, 14, 8, 10, null);
        review.setLayoutParams(m.vParams(8, 0));
        review.setMinimumHeight(m.dp(48));
        review.setVisibility(View.GONE);
        for (Button target : new Button[]{today, tomorrow}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (target == tomorrow) lp.leftMargin = m.dp(10);
            target.setLayoutParams(lp);
            target.setMinimumHeight(m.dp(48));
            target.setOnClickListener(v -> {
                if (!dialog.isShowing() || !target.isEnabled()) return;
                String line = input.getText().toString().trim();
                if (line.isEmpty()) { input.setError("先写一句计划"); return; }
                String date = Store.shiftDate(Store.todayDate(), target == today ? 0 : 1);
                String label = target == today ? "今天" : "明天";
                if (Store.settingsDb(m).contains("sw_draft_plan_intent_" + date)) {
                    hint.setText(label + "有未保存的计划草稿。请先处理草稿，快记内容会保留。");
                    review.setText("查看" + label + "的计划");
                    review.setVisibility(View.VISIBLE);
                    review.setOnClickListener(open -> {
                        dialog.dismiss();
                        PlanCenter.open(m, 0, date);
                    });
                    return;
                }
                if (!Store.appendDailyIntention(m, date, line)) {
                    input.setError("未能保存，输入已保留");
                    return;
                }
                today.setEnabled(false);
                tomorrow.setEnabled(false);
                drafts.edit().remove(key).apply();
                dialog.dismiss();
                m.previewDay = date;
                m.home();
                m.note("已记入" + label + "的计划 · " + date.substring(5));
            });
        }
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) {
                if (s.length() == 0) drafts.edit().remove(key).apply();
                else drafts.edit().putString(key, s.toString()).apply();
            }
        });
        Button primary = nextDay ? tomorrow : today;
        input.setOnKeyListener((v, code, event) -> {
            if ((code != KeyEvent.KEYCODE_ENTER && code != KeyEvent.KEYCODE_NUMPAD_ENTER)
                    || !event.hasNoModifiers()) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                input.clearComposingText();
                primary.performClick();
            }
            return true;
        });
        input.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE || event != null) return false;
            input.clearComposingText();
            return primary.performClick();
        });
        if (dialog.getWindow() != null) dialog.getWindow().setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        m.trackDialog(dialog);
        dialog.show();
        input.requestFocus();
        input.post(() -> {
            InputMethodManager keyboard = m.getSystemService(InputMethodManager.class);
            if (keyboard != null && dialog.isShowing()) keyboard.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private static void hideKeyboard(EditText field) {
        InputMethodManager keyboard = field.getContext().getSystemService(InputMethodManager.class);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(field.getWindowToken(), 0);
        field.clearFocus();
    }

    static AlertDialog sheet(Activity a, Themes th, String currentId, String setId, String day, Runnable onSaved) {
        int gap = CraftViews.dp(a, 10);
        List<JSONObject> tasks = TaskQueue.load(a, false);
        int anchor = TaskQueue.anchor(tasks, currentId, setId, day);
        SharedPreferences drafts = a.getSharedPreferences("capture_drafts", 0);
        String key = "quick:" + setId;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(2*gap, gap, 2*gap, 2*gap);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(box);
        AlertDialog dialog = CraftViews.createGlassSheet(a, th, Store.isLiquidGlass(a), scroll, true, true);
        TextView heading = new TextView(a);
        heading.setText(!day.isEmpty() ? "添加到今天" : setId.isEmpty() ? "随手添加待办" : "添加到当前待办集");
        heading.setTextSize(18);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setTextColor(th.ink);
        box.addView(heading);
        TextView context = new TextView(a);
        context.setText(anchor >= 0 ? "接在「" + tasks.get(anchor).optString("title") + "」之后，或放到末尾" : "只写一件事，时间可以稍后安排");
        context.setTextColor(th.sub);
        context.setTextSize(13);
        context.setMaxLines(2);
        context.setEllipsize(TextUtils.TruncateAt.END);
        context.setPadding(0, gap, 0, gap);
        box.addView(context);

        EditText field = new EditText(a);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setMaxLines(4);
        field.setHorizontallyScrolling(false);
        field.setTextColor(th.ink);
        field.setTextSize(16);
        field.setContentDescription("快记标题");
        field.setHint("想起了什么？");
        field.setHintTextColor(th.muted);
        field.setBackground(fill(a, th.recessed));
        field.setPadding(gap, gap, gap, gap);
        field.setMinimumHeight(CraftViews.dp(a, 54));
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setText(drafts.getString(key, ""));
        field.setSelection(field.length());
        box.addView(field, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout actions = new LinearLayout(a);
        actions.setPadding(0, gap, 0, 0);
        box.addView(actions);
        boolean[] saved = {false};
        for (TaskQueue.Placement placement : TaskQueue.Placement.values()) {
            boolean next = placement == TaskQueue.Placement.NEXT;
            if (next && anchor < 0) break;
            Button button = new Button(a);
            button.setText(next ? "接着做" : "先记下");
            button.setTextColor(next ? th.accent : th.onAccent);
            button.setBackground(fill(a, next ? th.accentSoft : th.accent));
            button.setTextSize(15);
            button.setTypeface(Typeface.DEFAULT_BOLD);
            button.setMinWidth(0);
            button.setMinimumWidth(0);
            button.setOnClickListener(v -> {
                if (saved[0] || !dialog.isShowing()) return;
                try {
                    TaskQueue.capture(a, field.getText().toString(), placement, currentId, setId, day);
                } catch (JSONException e) {
                    field.setError(e.getMessage());
                    return;
                }
                saved[0] = true;
                drafts.edit().remove(key).apply();
                dialog.dismiss();
                onSaved.run();
                Toast.makeText(a, next ? "已排在当前待办之后" : "已记入待办", Toast.LENGTH_SHORT).show();
            });
            CraftViews.attachPressScale(button);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (next) lp.leftMargin = gap;
            actions.addView(button, lp);
        }
        field.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int i, int n, int after) {}
            public void onTextChanged(CharSequence s, int i, int before, int n) {}
            public void afterTextChanged(Editable text) {
                if (!saved[0]) drafts.edit().putString(key, text.toString()).apply();
            }
        });
        field.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE && (event == null || event.getKeyCode() != KeyEvent.KEYCODE_ENTER)) return false;
            if (event != null && (event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() > 0)) return true;
            if (android.view.inputmethod.BaseInputConnection.getComposingSpanStart(field.getText()) >= 0) return false;
            return actions.getChildAt(0).performClick();
        });
        if (dialog.getWindow() != null) dialog.getWindow().setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        field.requestFocus();
        field.post(() -> {
            InputMethodManager keyboard = a.getSystemService(InputMethodManager.class);
            if (keyboard != null && dialog.isShowing()) keyboard.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
        });
        return dialog;
    }
}
