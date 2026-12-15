package cn.grow.personal;

import android.graphics.Typeface;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.Locale;

/** An in-editor paragraph index. Only build it on demand, against the live text. */
final class JournalOutline extends LinearLayout {
    private final Main main;
    private final EditText body, query;
    private final TextView summary, empty;
    private final ListView list;
    private final Button toggle, options;
    private final ArrayList<Section> sections = new ArrayList<>(), visible = new ArrayList<>();
    private final BaseAdapter adapter;
    private final Runnable remember;
    private int current;

    private static final class Section {
        final int number, offset;
        final String line;
        Section(int number, int offset, String line) {
            this.number = number;
            this.offset = offset;
            this.line = line;
        }
    }

    JournalOutline(Main m, EditText body, Button toggle, Button options, Runnable remember) {
        super(m);
        this.main = m;
        this.body = body;
        this.toggle = toggle;
        this.options = options;
        this.remember = remember;
        setOrientation(VERTICAL);
        setVisibility(GONE);
        LinearLayout bar = new LinearLayout(m);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        addView(bar, m.vParams(4, 8));
        summary = m.text(bar, "", 14, m.INK, true);
        summary.setLayoutParams(new LayoutParams(0, -2, 1));
        m.styledButton(bar, "去文末", m.ACCENT_SOFT, m.ACCENT, 0, 12, 14, 10, v -> jump(body.length()));
        query = new EditText(m);
        query.setSingleLine(true);
        query.setHint("搜索段落内容");
        query.setContentDescription("搜索段落内容");
        query.setTextColor(m.INK);
        query.setHintTextColor(m.MUTED);
        query.setTextSize(15 * m.fontScale);
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        query.setBackground(m.round(m.RECESSED, m.HAIRLINE, 12));
        query.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
        addView(query, m.vParams(0, 10));
        list = new ListView(m);
        list.setDivider(null);
        adapter = new BaseAdapter() {
            public int getCount() { return visible.size(); }
            public Section getItem(int i) { return visible.get(i); }
            public long getItemId(int i) { return getItem(i).number; }
            public View getView(int i, View recycled, ViewGroup parent) {
                TextView row = recycled == null ? new TextView(main) : (TextView) recycled;
                Section part = getItem(i);
                boolean here = current == part.number;
                row.setTypeface(Typeface.DEFAULT, here ? Typeface.BOLD : Typeface.NORMAL);
                row.setTextColor(here ? m.ACCENT : m.INK);
                row.setTextSize(15 * m.fontScale);
                row.setSingleLine(true);
                row.setEllipsize(TextUtils.TruncateAt.END);
                row.setContentDescription("跳到第 " + part.number + " 段");
                row.setOnClickListener(v -> jump(part.offset));
                row.setPadding(m.dp(12), m.dp(15), m.dp(12), m.dp(15));
                row.setBackground(m.round(here ? m.ACCENT_SOFT : m.ELEVATED, 0, 12));
                String sample = part.line;
                int cut = sample.offsetByCodePoints(0, Math.min(70, sample.codePointCount(0, sample.length())));
                row.setText((here ? "当前  " : "") + String.format(Locale.ROOT, "%02d", part.number)
                    + "     " + sample.substring(0, cut));
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, i, id) -> jump(visible.get(i).offset));
        addView(list, new LayoutParams(-1, 0, 1));
        empty = m.text(this, "", 14, m.SUB, false);
        empty.setGravity(Gravity.CENTER);
        empty.setLayoutParams(new LayoutParams(-1, 0, 1));
        list.setEmptyView(empty);
        query.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { filter(); }
        });
        query.setOnEditorActionListener((v, action, e) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            if (!visible.isEmpty()) jump(visible.get(0).offset);
            return true;
        });
        toggle.setOnClickListener(v -> {
            if (getVisibility() == VISIBLE) closeIndex();
            else openIndex();
        });
    }

    private void filter() {
        String term = query.getText().toString().trim().toLowerCase(Locale.ROOT);
        visible.clear();
        for (Section s : sections)
            if (term.isEmpty() || s.line.toLowerCase(Locale.ROOT).contains(term)) visible.add(s);
        summary.setText((term.isEmpty() ? "段落  " : "匹配  ") + visible.size());
        empty.setText(sections.isEmpty() ? "写下第一段，这里就会出现目录" : "没有匹配的段落");
        adapter.notifyDataSetChanged();
        list.setSelection(term.isEmpty() ? Math.max(0, current - 2) : 0);
    }

    private void openIndex() {
        hideKeyboard();
        sections.clear();
        current = 0;
        String text = body.getText().toString();
        int caret = body.getSelectionStart();
        for (int start = 0, end; start < text.length(); start = end + 1) {
            end = text.indexOf('\n', start);
            if (end < 0) end = text.length();
            String line = text.substring(start, end).trim();
            if (line.isEmpty()) continue;
            sections.add(new Section(sections.size() + 1, start, line));
            if (start <= caret) current = sections.size();
        }
        body.setVisibility(GONE);
        options.setVisibility(GONE);
        toggle.setText("返回正文");
        setVisibility(VISIBLE);
        query.setText("");
        list.setFocusableInTouchMode(true);
        list.requestFocus();
    }

    private void hideKeyboard() {
        InputMethodManager imm = main.getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(body.getWindowToken(), 0);
    }

    void closeIndex() {
        hideKeyboard();
        setVisibility(GONE);
        options.setVisibility(VISIBLE);
        toggle.setText("段落");
        body.setVisibility(VISIBLE);
        body.requestFocus();
        sections.clear();
        visible.clear();
        adapter.notifyDataSetChanged();
    }

    private void jump(int offset) {
        closeIndex();
        body.setSelection(Math.min(offset, body.length()));
        body.post(() -> body.bringPointIntoView(Math.max(0, body.getSelectionStart())));
        remember.run();
    }
}
