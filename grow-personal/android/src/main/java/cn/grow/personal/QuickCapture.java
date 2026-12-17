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
