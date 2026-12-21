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
