package cn.grow.personal;

import android.app.Dialog;
import android.graphics.Insets;
import android.content.res.ColorStateList;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Build;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

final class JournalReader extends Dialog {
    private final Main m;
    private final List<JSONObject> entries;
    private final TextView position;
    private final ScrollView scroll;
    private final SeekBar progress;
    private final LinearLayout paper;
    private final Button prev, next, smaller, larger;
    private TextView paragraph;
    private int index, size;

    static void open(Main m, List<JSONObject> entries, int start) {
        JournalReader reader = new JournalReader(m, entries, start);
        m.trackDialog(reader);
        reader.show();
        reader.getWindow().setLayout(-1, -1);
    }

    private JournalReader(Main main, List<JSONObject> filtered, int start) {
        super(main, main.th.dark ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar);
        m = main;
        entries = filtered;
        size = Math.max(15, Math.min(25, Store.settingsDb(m).getInt("readerSp", 19)));
        LinearLayout root = new LinearLayout(m);
        root.setBackgroundColor(m.ELEVATED);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(m.dp(14), m.dp(8), m.dp(14), m.dp(10));
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 35) root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(m.dp(14)+bars.left, m.dp(8)+bars.top, m.dp(14)+bars.right, m.dp(10)+bars.bottom);
            return insets;
        });
        LinearLayout top = new LinearLayout(m);
        top.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(top, m.vParams(0, 8));
        m.styledButton(top, "‹ 返回", m.RECESSED, m.SUB, 0, 14, 12, 12, v -> dismiss());
        position = m.text(top, "", 13, m.SUB, true);
        position.setGravity(Gravity.CENTER);
        position.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        m.styledButton(top, "编辑", m.ACCENT_SOFT, m.ACCENT, 0, 14, 14, 12, v -> {
            dismiss();
            m.showExpDialog(entries.get(index));
        });
        progress = new SeekBar(m);
        progress.setContentDescription("阅读进度");
        progress.setMax(1000);
        progress.setProgressTintList(ColorStateList.valueOf(m.ACCENT));
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(m.HAIRLINE));
        progress.setThumbTintList(ColorStateList.valueOf(m.ACCENT));
        scroll = new ScrollView(m);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        paper = new LinearLayout(m);
        paper.setOrientation(LinearLayout.VERTICAL);
        int inset = Math.max(m.dp(10), (m.getResources().getDisplayMetrics().widthPixels - m.dp(690)) / 2);
        paper.setPadding(inset, m.dp(18), inset, m.dp(36));
        scroll.addView(paper);
        root.addView(progress, new LinearLayout.LayoutParams(-1, m.dp(44)));
        progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int value, boolean user) {
                if (user) scroll.scrollTo(0, Math.round(scrollRange() * (value / 1000f)));
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        scroll.setOnScrollChangeListener((view, x, y, oldX, oldY) -> syncProgress());
        paper.addOnLayoutChangeListener((v, l, t, r, b, pl, pt, pr, pb) -> syncProgress());
        LinearLayout bar = new LinearLayout(m);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(bar, m.vParams(8, 0));
        prev = control(bar, "上一篇", () -> display(index - 1));
        smaller = control(bar, "A−", () -> resize(-2));
        smaller.setContentDescription("缩小正文字号");
        larger = control(bar, "A＋", () -> resize(2));
        larger.setContentDescription("放大正文字号");
        next = control(bar, "下一篇", () -> display(index + 1));
        display(start);
    }

    private int scrollRange() {
        return Math.max(0, paper.getHeight() - scroll.getHeight());
    }

    private void syncProgress() {
        int range = scrollRange();
        progress.setEnabled(range > 0);
        progress.setAlpha(range > 0 ? 1f : .45f);
        progress.setProgress(range == 0 ? 1000 : Math.round(scroll.getScrollY() * 1000f / range));
    }

    @Override protected void onStop() {
        remember();
        super.onStop();
    }

    private void remember() {
        if (paragraph == null || paragraph.getLayout() == null || scrollRange() == 0) return;
        String id = entries.get(index).optString("id");
        if (id.isEmpty()) return;
        SharedPreferences.Editor edit = Store.settingsDb(m).edit();
        if (scroll.getScrollY() > paragraph.getTop() && scroll.getScrollY() < scrollRange()) {
            int line = paragraph.getLayout().getLineForVertical(scroll.getScrollY() - paragraph.getTop() - paragraph.getTotalPaddingTop());
            int offset = paragraph.getLayout().getLineStart(line);
            edit.putString("readingEntry", id).putInt("readingOffset", offset).apply();
        } else if (id.equals(Store.settingsDb(m).getString("readingEntry", ""))) {
            edit.remove("readingEntry").remove("readingOffset").apply();
        }
    }

    private void jumpTo(int offset) {
        TextView original = paragraph;
        original.post(() -> {
            if (original != paragraph || original.getLayout() == null || offset < 0 || offset >= original.length()) return;
            int y = original.getLayout().getLineTop(original.getLayout().getLineForOffset(offset));
            scroll.scrollTo(0, original.getTop() + original.getTotalPaddingTop() + y);
        });
    }

    private Button control(LinearLayout bar, String label, Runnable click) {
        Button b = m.styledButton(bar, label, m.RECESSED, m.INK, 0, 12, 2, 10, v -> click.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(m.dp(3), 0, m.dp(3), 0);
        b.setLayoutParams(lp);
        b.setMinimumHeight(m.dp(46));
        return b;
    }

    private void enable(Button button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : .38f);
    }

    private void resize(int delta) {
        int line = paragraph.getLayout() == null ? 0 : paragraph.getLayout().getLineForVertical(scroll.getScrollY() - paragraph.getTop() - paragraph.getTotalPaddingTop());
        int offset = paragraph.getLayout() == null ? 0 : paragraph.getLayout().getLineStart(line);
        boolean reading = scroll.getScrollY() >= paragraph.getTop();
        size = Math.max(15, Math.min(25, size + delta));
        Store.settingsDb(m).edit().putInt("readerSp", size).apply();
        applySize();
        if (reading) jumpTo(offset);
    }

    private void applySize() {
        paragraph.setTextSize(size * m.fontScale);
        enable(smaller, size > 15);
        enable(larger, size < 25);
    }

    private void display(int at) {
        if (at < 0 || at >= entries.size()) return;
        remember();
        index = at;
        JSONObject ex = entries.get(index);
        paper.removeAllViews();
        position.setText((index + 1) + " / " + entries.size());
        enable(prev, index > 0);
        enable(next, index + 1 < entries.size());
        String body = ex.optString("body");
        String title = ex.optString("title");
        String date = ex.optString("date");
        String topic = ex.optString("topic"), mood = ex.optString("mood");
        LinearLayout dateLine = new LinearLayout(m);
        dateLine.setGravity(Gravity.CENTER_VERTICAL);
        paper.addView(dateLine, m.vParams(0, 3));
        TabAnalytics.stamp(m, dateLine, false);
        TextView stamp = m.text(dateLine, date + "     " + ex.optString("range"), 13, m.ACCENT, true);
        stamp.setFontFeatureSettings("tnum");
        if (!title.isEmpty() && !title.equals(Main.headingFor(body))) {
            TextView heading = m.text(paper, title, 26, m.INK, true);
            heading.setTypeface(Typeface.SERIF, Typeface.BOLD);
            heading.setPadding(0, m.dp(14), 0, 0);
        }
        List<String> info = new ArrayList<>();
        if (!topic.isEmpty()) info.add("#" + topic);
        if (!mood.isEmpty()) info.add(mood);
        info.add(body.codePointCount(0, body.length()) + " 字");
        m.text(paper, String.join("   ·   ", info), 13, m.SUB, false).setPadding(0, m.dp(10), 0, m.dp(19));
        android.view.View accent = new android.view.View(m);
        accent.setBackground(m.round(m.ACCENT, 0, 2));
        paper.addView(accent, new LinearLayout.LayoutParams(m.dp(35), m.dp(3)));
        paragraph = m.text(paper, body, size, m.INK, false);
        paragraph.setPadding(0, m.dp(18), 0, m.dp(18));
        paragraph.setLineSpacing(m.dp(5), 1.24f);
        paragraph.setTypeface(Typeface.SERIF);
        paragraph.setTextIsSelectable(true);
        applySize();
        JSONArray photos = ex.optJSONArray("photos");
        if (photos != null && photos.length() > 0) {
            ArrayList<String> names = new ArrayList<>();
            for (int i = 0; i < photos.length(); i++) names.add(photos.optString(i));
            m.addPhotoThumbStrip(paper, names, false, null);
        }
        String source = ex.optString("fromTask");
        if (!source.isEmpty()) m.text(paper, "来自任务  " + source, 13, m.SUB, false);
        scroll.scrollTo(0, 0);
        SharedPreferences prefs = Store.settingsDb(m);
        String id = ex.optString("id");
        if (!id.isEmpty() && id.equals(prefs.getString("readingEntry", ""))) jumpTo(prefs.getInt("readingOffset", -1));
    }
}
