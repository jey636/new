package cn.grow.personal;

import android.app.Dialog;
import android.graphics.Insets;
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
        scroll = new ScrollView(m);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        paper = new LinearLayout(m);
        paper.setOrientation(LinearLayout.VERTICAL);
        paper.setPadding(m.dp(10), m.dp(18), m.dp(10), m.dp(36));
        scroll.addView(paper);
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
        int line = paragraph.getLayout() == null ? 0 : paragraph.getLayout().getLineForVertical(scroll.getScrollY() - paragraph.getTop());
        int offset = paragraph.getLayout() == null ? 0 : paragraph.getLayout().getLineStart(line);
        boolean reading = scroll.getScrollY() >= paragraph.getTop();
        size = Math.max(15, Math.min(25, size + delta));
        Store.settingsDb(m).edit().putInt("readerSp", size).apply();
        applySize();
        TextView original = paragraph;
        if (reading) original.post(() -> {
            if (original != paragraph || original.getLayout() == null) return;
            int y = original.getLayout().getLineTop(original.getLayout().getLineForOffset(offset));
            scroll.scrollTo(0, original.getTop() + y);
        });
    }

    private void applySize() {
        paragraph.setTextSize(size * m.fontScale);
        enable(smaller, size > 15);
        enable(larger, size < 25);
    }

    private void display(int at) {
        if (at < 0 || at >= entries.size()) return;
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
        TextView stamp = m.text(paper, date + "     " + ex.optString("range"), 13, m.ACCENT, true);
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
    }
}
