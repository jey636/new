package cn.grow.personal;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.JSONObject;
import java.util.ArrayDeque;

/**
 * Full-Screen Borderless Archival-Paper Writing Studio (v1.5).
 * Eliminates cramped small-box editing across journal notes, task notes, substeps,
 * daily intentions, evening reflections, long-term goal visions, countdown memos, and mottos.
 */
public class SpaciousWriter {

    interface OnSave {
        void onSave(String title, String body);
    }

    static class Config {
        String headerLabel = "静心书写";
        String subtitle = "";
        String saveLabel = "保存";
        String cancelLabel = "返回";
        boolean showTitle = false;
        String initialTitle = "";
        String titleHint = "标题（可留空）";
        String initialBody = "";
        String bodyHint = "慢慢写，这里有一整页安静的纸…";
        String[] quickPrompts = null;
        String draftKey = null;
    }

    private static Bitmap sGrainTile;

    private static android.graphics.drawable.Drawable paperCanvasBg(Context c, Themes th) {
        GradientDrawable base = new GradientDrawable();
        base.setColor(th.canvas);
        try {
            if (sGrainTile == null) {
                Bitmap bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
                int seed = 0x51A7BEEF;
                for (int y = 0; y < 64; y++) {
                    for (int x = 0; x < 64; x++) {
                        seed = seed * 1664525 + 1013904223;
                        int v = (seed >>> 24) & 0xFF;
                        int lum = (v > 128) ? 255 : 0;
                        bmp.setPixel(x, y, Color.argb(6, lum, lum, lum));
                    }
                }
                sGrainTile = bmp;
            }
            BitmapDrawable grain = new BitmapDrawable(c.getResources(), sGrainTile);
            grain.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            return new LayerDrawable(new android.graphics.drawable.Drawable[]{base, grain});
        } catch (Throwable ignored) {
            return base;
        }
    }

    private static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    private static GradientDrawable pill(int fill, int stroke, int radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(radiusPx);
        if (stroke != 0) gd.setStroke(Math.max(1, radiusPx > 0 ? 2 : 1), stroke);
        return gd;
    }

    /** Zero-allocation character and paragraph count for smooth Chinese typing. */
    private static int[] countText(CharSequence s) {
        int chars = 0, paras = 0;
        boolean inPara = false;
        int len = s == null ? 0 : s.length();
        for (int i = 0; i < len; i++) {
            char ch = s.charAt(i);
            if (ch == '\n' || ch == '\r') {
                inPara = false;
            } else if (!Character.isWhitespace(ch)) {
                if (!Character.isLowSurrogate(ch) || i == 0 || !Character.isHighSurrogate(s.charAt(i-1))) chars++;
                if (!inPara) { paras++; inPara = true; }
            }
        }
        return new int[]{chars, paras};
    }

    static Dialog open(Activity act, Themes th, float fontScale, Config cfg, OnSave onSave, Runnable onCancel) {
        if (act == null || act.isFinishing() || act.isDestroyed()) return null;
        int themeRes = th.dark ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar;
        final Dialog dlg = new Dialog(act, themeRes);
        final Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(paperCanvasBg(act, th));
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
            if (Build.VERSION.SDK_INT >= 30) {
                w.setDecorFitsSystemWindows(false);
            }
            if (Build.VERSION.SDK_INT < 35) {
                w.setStatusBarColor(th.canvas);
                w.setNavigationBarColor(th.canvas);
            }
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController wic = w.getInsetsController();
                if (wic != null) {
                    int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    wic.setSystemBarsAppearance(th.dark ? 0 : light, light);
                }
            }
        }

        final LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(paperCanvasBg(act, th));
        root.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Edge-to-edge + IME inset handling across API 26–35
        final int padH = 0;
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((v, ins) -> {
                Insets bars = ins.getInsets(WindowInsets.Type.systemBars());
                Insets ime = ins.getInsets(WindowInsets.Type.ime());
                v.setPadding(padH, bars.top, padH, Math.max(bars.bottom, ime.bottom));
                return WindowInsets.CONSUMED;
            });
        } else {
            root.setFitsSystemWindows(true);
        }

        final String origTitle = cfg.initialTitle == null ? "" : cfg.initialTitle;
        final String origBody = cfg.initialBody == null ? "" : cfg.initialBody;
        String startTitle = origTitle;
        String startBody = origBody;
        boolean restoredFromDraft = false;

        if (cfg.draftKey != null && !cfg.draftKey.isEmpty()) {
            String rawDraft = Store.settingsDb(act).getString("sw_draft_" + cfg.draftKey, null);
            if (rawDraft != null && !rawDraft.isEmpty()) {
                try {
                    if (rawDraft.startsWith("{")) {
                        JSONObject dj = new JSONObject(rawDraft);
                        String dt = dj.optString("title", origTitle);
                        String db = dj.optString("body", origBody);
                        if (!dt.equals(origTitle) || !db.equals(origBody)) {
                            startTitle = dt;
                            startBody = db;
                            restoredFromDraft = true;
                        }
                    } else if (!rawDraft.equals(origBody)) {
                        startBody = rawDraft;
                        restoredFromDraft = true;
                    }
                } catch (Exception ignored) {
                    if (!rawDraft.equals(origBody)) {
                        startBody = rawDraft;
                        restoredFromDraft = true;
                    }
                }
            }
        }

        // Top calm editorial bar
        LinearLayout topBar = new LinearLayout(act);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(act, 14), dp(act, 10), dp(act, 14), dp(act, 8));

        TextView btnBack = new TextView(act);
        btnBack.setText("‹ " + (cfg.cancelLabel == null ? "返回" : cfg.cancelLabel));
        btnBack.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * fontScale);
        btnBack.setTextColor(th.sub);
        btnBack.setPadding(dp(act, 6), dp(act, 8), dp(act, 12), dp(act, 8));
        btnBack.setClickable(true);
        topBar.addView(btnBack);

        LinearLayout midHead = new LinearLayout(act);
        midHead.setOrientation(LinearLayout.VERTICAL);
        midHead.setGravity(Gravity.CENTER);
        TextView tvHead = new TextView(act);
        tvHead.setText(cfg.headerLabel == null ? "静心书写" : cfg.headerLabel);
        tvHead.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * fontScale);
        tvHead.setTextColor(th.ink);
        tvHead.setTypeface(null, Typeface.BOLD);
        tvHead.setSingleLine(true);
        tvHead.setFontFeatureSettings("tnum");
        midHead.addView(tvHead);

        final TextView tvStat = new TextView(act);
        tvStat.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * fontScale);
        tvStat.setTextColor(th.muted);
        tvStat.setFontFeatureSettings("tnum");
        midHead.addView(tvStat);
        topBar.addView(midHead, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnSave = new TextView(act);
        btnSave.setText(cfg.saveLabel == null ? "保存" : cfg.saveLabel);
        btnSave.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * fontScale);
        btnSave.setTextColor(th.onAccent);
        btnSave.setTypeface(null, Typeface.BOLD);
        btnSave.setBackground(pill(th.accent, 0, dp(act, 16)));
        btnSave.setPadding(dp(act, 16), dp(act, 7), dp(act, 16), dp(act, 7));
        btnSave.setClickable(true);
        topBar.addView(btnSave);
        root.addView(topBar);

        if (cfg.subtitle != null && !cfg.subtitle.trim().isEmpty()) {
            TextView tvSub = new TextView(act);
            tvSub.setText(cfg.subtitle.trim());
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * fontScale);
            tvSub.setTextColor(th.accent);
            tvSub.setBackground(pill(th.accentSoft, 0, dp(act, 10)));
            tvSub.setPadding(dp(act, 12), dp(act, 6), dp(act, 12), dp(act, 6));
            tvSub.setFontFeatureSettings("tnum");
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.setMargins(dp(act, 18), 0, dp(act, 18), dp(act, 6));
            root.addView(tvSub, slp);
        }

        // Scroll-reactive top hairline (hidden at scrollY == 0 for pure paper continuity)
        final View topLine = new View(act);
        topLine.setBackgroundColor(th.hairline);
        topLine.setAlpha(0f);
        root.addView(topLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(act, 1))));

        // Full-height borderless archival writing area
        final ScrollView scroll = new ScrollView(act);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setClipToPadding(false);
        scroll.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
            float a = Math.min(1f, sy / (float) Math.max(1, dp(act, 24)));
            if (Math.abs(topLine.getAlpha() - a) > 0.02f) topLine.setAlpha(a);
        });
        LinearLayout paper = new LinearLayout(act);
        paper.setOrientation(LinearLayout.VERTICAL);
        paper.setPadding(dp(act, 22), dp(act, 14), dp(act, 22), dp(act, 24));
        scroll.addView(paper, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Optional draft-restored quiet banner
        final LinearLayout draftBanner = new LinearLayout(act);
        draftBanner.setOrientation(LinearLayout.HORIZONTAL);
        draftBanner.setGravity(Gravity.CENTER_VERTICAL);
        draftBanner.setBackground(pill(th.accentSoft, 0, dp(act, 10)));
        draftBanner.setPadding(dp(act, 12), dp(act, 6), dp(act, 12), dp(act, 6));
        draftBanner.setVisibility(restoredFromDraft ? View.VISIBLE : View.GONE);
        TextView draftMsg = new TextView(act);
        draftMsg.setText("已恢复上次未保存草稿");
        draftMsg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * fontScale);
        draftMsg.setTextColor(th.accent);
        draftBanner.addView(draftMsg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView draftRevert = new TextView(act);
        draftRevert.setText("恢复原文");
        draftRevert.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * fontScale);
        draftRevert.setTextColor(th.ink);
        draftRevert.setTypeface(null, Typeface.BOLD);
        draftRevert.setPadding(dp(act, 8), dp(act, 2), dp(act, 2), dp(act, 2));
        draftBanner.addView(draftRevert);
        LinearLayout.LayoutParams dLP = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLP.bottomMargin = dp(act, 10);
        paper.addView(draftBanner, dLP);

        final EditText etTitle;
        if (cfg.showTitle) {
            etTitle = new EditText(act);
            etTitle.setBackground(null);
            etTitle.setHint(cfg.titleHint == null ? "标题（可留空）" : cfg.titleHint);
            etTitle.setText(startTitle);
            etTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f * fontScale);
            etTitle.setTextColor(th.ink);
            etTitle.setHintTextColor(th.muted);
            etTitle.setTypeface(null, Typeface.BOLD);
            etTitle.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            etTitle.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            etTitle.setMaxLines(4);
            etTitle.setHorizontallyScrolling(false);
            etTitle.setPadding(0, dp(act, 4), 0, dp(act, 10));
            paper.addView(etTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            View midLine = new View(act);
            midLine.setBackgroundColor(th.hairline);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(act, 1)));
            mlp.bottomMargin = dp(act, 14);
            paper.addView(midLine, mlp);
        } else {
            etTitle = null;
        }

        final int[] writerSp = {Math.max(14, Math.min(24, Store.settingsDb(act).getInt("writerSp", 17)))};
        final EditText etBody = new EditText(act);
        etBody.setContentDescription("书写正文");
        etBody.setBackground(null);
        etBody.setHint(cfg.bodyHint == null ? "慢慢写，这里有一整页安静的纸…" : cfg.bodyHint);
        etBody.setText(startBody);
        etBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, writerSp[0] * fontScale);
        etBody.setTextColor(th.ink);
        etBody.setHintTextColor(th.muted);
        etBody.setGravity(Gravity.TOP | Gravity.START);
        etBody.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        etBody.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        etBody.setLineSpacing(dp(act, 6), 1.32f);
        etBody.setVerticalScrollBarEnabled(true);
        etBody.setMinHeight(dp(act, 300));
        etBody.setPadding(0, dp(act, 2), 0, dp(act, 48));
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                GradientDrawable cur = new GradientDrawable();
                cur.setSize(dp(act, 2), dp(act, 22));
                cur.setColor(th.accent);
                etBody.setTextCursorDrawable(cur);
            } catch (Throwable ignored) {}
        }
        paper.addView(etBody, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Lightweight undo history stack
        final ArrayDeque<String> undoStack = new ArrayDeque<>();
        final String[] lastSnap = {startBody};
        final boolean[] applyingUndo = {false};

        final Runnable pushUndo = () -> {
            String cur = etBody.getText().toString();
            if (!cur.equals(lastSnap[0])) {
                undoStack.addLast(lastSnap[0]);
                while (undoStack.size() > 18) undoStack.removeFirst();
                lastSnap[0] = cur;
            }
        };

        // Optional quick prompt chips bar above keyboard
        if (cfg.quickPrompts != null && cfg.quickPrompts.length > 0) {
            HorizontalScrollView chipsScroll = new HorizontalScrollView(act);
            chipsScroll.setHorizontalScrollBarEnabled(false);
            chipsScroll.setBackgroundColor(th.canvas);
            chipsScroll.setPadding(dp(act, 14), dp(act, 4), dp(act, 14), dp(act, 4));
            LinearLayout chipRow = new LinearLayout(act);
            chipRow.setOrientation(LinearLayout.HORIZONTAL);
            for (String pr : cfg.quickPrompts) {
                if (pr == null || pr.trim().isEmpty()) continue;
                TextView chip = new TextView(act);
                chip.setText("＋ " + pr.trim());
                chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * fontScale);
                chip.setTextColor(th.accent);
                chip.setBackground(pill(th.accentSoft, 0, dp(act, 14)));
                chip.setPadding(dp(act, 11), dp(act, 5), dp(act, 11), dp(act, 5));
                chip.setOnClickListener(v -> {
                    pushUndo.run();
                    Editable ed = etBody.getText();
                    int pos = etBody.getSelectionStart();
                    if (pos < 0 || pos > ed.length()) pos = ed.length();
                    String prefix = (pos > 0 && ed.charAt(pos - 1) != '\n') ? "\n" : "";
                    String ins = prefix + pr.trim() + "：";
                    ed.insert(pos, ins);
                    int nextPos = Math.min(ed.length(), pos + ins.length());
                    etBody.setSelection(nextPos);
                    etBody.requestFocus();
                });
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.rightMargin = dp(act, 8);
                chipRow.addView(chip, clp);
            }
            chipsScroll.addView(chipRow);
            root.addView(chipsScroll);
        }

        // Bottom ergonomic utility bar (A- / A+ / Undo / Hide IME)
        View botLine = new View(act);
        botLine.setBackgroundColor(th.hairline);
        root.addView(botLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(act, 1))));

        LinearLayout utilBar = new LinearLayout(act);
        utilBar.setOrientation(LinearLayout.HORIZONTAL);
        utilBar.setGravity(Gravity.CENTER_VERTICAL);
        utilBar.setBackgroundColor(th.canvas);
        utilBar.setPadding(dp(act, 14), dp(act, 6), dp(act, 14), dp(act, 6));

        TextView btnFontDown = new TextView(act);
        btnFontDown.setText("A−");
        btnFontDown.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f * fontScale);
        btnFontDown.setTextColor(th.sub);
        btnFontDown.setBackground(pill(th.recessed, 0, dp(act, 10)));
        btnFontDown.setPadding(dp(act, 10), dp(act, 5), dp(act, 10), dp(act, 5));

        TextView btnFontUp = new TextView(act);
        btnFontUp.setText("A＋");
        btnFontUp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f * fontScale);
        btnFontUp.setTextColor(th.sub);
        btnFontUp.setBackground(pill(th.recessed, 0, dp(act, 10)));
        btnFontUp.setPadding(dp(act, 10), dp(act, 5), dp(act, 10), dp(act, 5));

        final TextView btnUndo = new TextView(act);
        btnUndo.setText("撤销");
        btnUndo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f * fontScale);
        btnUndo.setTextColor(th.muted);
        btnUndo.setBackground(pill(th.recessed, 0, dp(act, 10)));
        btnUndo.setPadding(dp(act, 10), dp(act, 5), dp(act, 10), dp(act, 5));

        TextView btnHideIme = new TextView(act);
        btnHideIme.setText("收起键盘");
        btnHideIme.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f * fontScale);
        btnHideIme.setTextColor(th.sub);
        btnHideIme.setPadding(dp(act, 10), dp(act, 5), dp(act, 6), dp(act, 5));

        LinearLayout.LayoutParams uGap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uGap.rightMargin = dp(act, 8);
        utilBar.addView(btnFontDown, uGap);
        utilBar.addView(btnFontUp, uGap);
        utilBar.addView(btnUndo, uGap);
        utilBar.addView(new View(act), new LinearLayout.LayoutParams(0, 1, 1f));
        utilBar.addView(btnHideIme);
        root.addView(utilBar);

        btnFontDown.setOnClickListener(v -> {
            writerSp[0] = Math.max(14, writerSp[0] - 1);
            etBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, writerSp[0] * fontScale);
            Store.settingsDb(act).edit().putInt("writerSp", writerSp[0]).apply();
        });
        btnFontUp.setOnClickListener(v -> {
            writerSp[0] = Math.min(24, writerSp[0] + 1);
            etBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, writerSp[0] * fontScale);
            Store.settingsDb(act).edit().putInt("writerSp", writerSp[0]).apply();
        });
        btnHideIme.setOnClickListener(v -> {
            InputMethodManager imm = (InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(etBody.getWindowToken(), 0);
            etBody.clearFocus();
        });

        final String[] draftBadge = {""};
        final Runnable updateStat = () -> {
            int[] cnt = countText(etBody.getText());
            tvStat.setText(cnt[0] + " 字 · " + cnt[1] + " 段" + draftBadge[0]);
            boolean canUndo = !undoStack.isEmpty() || !lastSnap[0].contentEquals(etBody.getText());
            btnUndo.setEnabled(canUndo);
            btnUndo.setTextColor(canUndo ? th.accent : th.muted);
        };
        updateStat.run();

        final Handler h = new Handler(Looper.getMainLooper());
        final Runnable persistDraft = () -> {
            if (cfg.draftKey != null && !cfg.draftKey.isEmpty()) {
                try {
                    String curT = etTitle == null ? "" : etTitle.getText().toString();
                    String curB = etBody.getText().toString();
                    if (curT.equals(origTitle) && curB.equals(origBody)) {
                        Store.settingsDb(act).edit().remove("sw_draft_" + cfg.draftKey).apply();
                        draftBadge[0] = "";
                    } else {
                        JSONObject dj = new JSONObject().put("title", curT).put("body", curB);
                        Store.settingsDb(act).edit().putString("sw_draft_" + cfg.draftKey, dj.toString()).apply();
                        draftBadge[0] = " · 已存草稿";
                    }
                    updateStat.run();
                } catch (Exception ignored) {}
            }
        };
        final Runnable debouncedUndoSnap = () -> {
            if (!applyingUndo[0]) pushUndo.run();
            updateStat.run();
        };

        btnUndo.setOnClickListener(v -> {
            h.removeCallbacks(debouncedUndoSnap);
            pushUndo.run();
            if (undoStack.isEmpty()) return;
            String prev = undoStack.removeLast();
            applyingUndo[0] = true;
            lastSnap[0] = prev;
            etBody.setText(prev);
            etBody.setSelection(prev.length());
            applyingUndo[0] = false;
            updateStat.run();
        });

        draftRevert.setOnClickListener(v -> {
            pushUndo.run();
            if (etTitle != null) etTitle.setText(origTitle);
            etBody.setText(origBody);
            etBody.setSelection(origBody.length());
            if (cfg.draftKey != null && !cfg.draftKey.isEmpty()) {
                Store.settingsDb(act).edit().remove("sw_draft_" + cfg.draftKey).apply();
            }
            draftBadge[0] = "";
            draftBanner.setVisibility(View.GONE);
            updateStat.run();
        });

        TextWatcher watcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(Editable s) {
                updateStat.run();
                if (!applyingUndo[0]) {
                    h.removeCallbacks(debouncedUndoSnap);
                    h.postDelayed(debouncedUndoSnap, 650);
                }
                if (cfg.draftKey != null && !cfg.draftKey.isEmpty()) {
                    h.removeCallbacks(persistDraft);
                    h.postDelayed(persistDraft, 400);
                }
            }
        };
        etBody.addTextChangedListener(watcher);
        if (etTitle != null) etTitle.addTextChangedListener(watcher);

        final boolean[] handled = {false};
        final android.app.AlertDialog[] confirmRef = {null};

        final Runnable doSave = () -> {
            h.removeCallbacks(persistDraft);
            h.removeCallbacks(debouncedUndoSnap);
            if (cfg.draftKey != null && !cfg.draftKey.isEmpty()) {
                Store.settingsDb(act).edit().remove("sw_draft_" + cfg.draftKey).apply();
            }
            String titleOut = etTitle == null ? "" : etTitle.getText().toString().trim();
            String bodyOut = etBody.getText().toString();
            handled[0] = true;
            dlg.dismiss();
            if (onSave != null) onSave.onSave(titleOut, bodyOut);
        };

        final Runnable attemptBack = () -> {
            if (act.isFinishing() || act.isDestroyed()) return;
            String curT = etTitle == null ? "" : etTitle.getText().toString().trim();
            String curB = etBody.getText().toString();
            boolean dirty = !curT.equals(origTitle.trim()) || !curB.equals(origBody);
            if (!dirty) {
                persistDraft.run();
                h.removeCallbacks(persistDraft);
                h.removeCallbacks(debouncedUndoSnap);
                if (!handled[0]) {
                    handled[0] = true;
                    dlg.dismiss();
                    if (onCancel != null) onCancel.run();
                }
                return;
            }
            // Flush draft before showing confirmation so nothing can ever be lost
            if (cfg.draftKey != null && !cfg.draftKey.isEmpty()) persistDraft.run();
            boolean hasDraft = cfg.draftKey != null && !cfg.draftKey.isEmpty();
            String[] opts = hasDraft
                ? new String[]{"保存并离开", "暂存草稿离开", "放弃本次修改", "继续书写"}
                : new String[]{"保存并离开", "放弃本次修改", "继续书写"};
            boolean lg = act instanceof Main ? ((Main) act).liquidGlass : true;
            if (confirmRef[0] != null && confirmRef[0].isShowing()) {
                try { confirmRef[0].dismiss(); } catch (Throwable ignored) {}
            }
            android.app.AlertDialog confirm = CraftViews.createGlassMenu(act, th, lg, "有尚未保存的内容", opts, -1, idx -> {
                if (idx == 0) {
                    doSave.run();
                } else if (hasDraft && idx == 1) {
                    h.removeCallbacks(persistDraft);
                    h.removeCallbacks(debouncedUndoSnap);
                    persistDraft.run();
                    if (!handled[0]) {
                        handled[0] = true;
                        dlg.dismiss();
                        if (onCancel != null) onCancel.run();
                    }
                } else if ((hasDraft && idx == 2) || (!hasDraft && idx == 1)) {
                    h.removeCallbacks(persistDraft);
                    h.removeCallbacks(debouncedUndoSnap);
                    if (hasDraft) Store.settingsDb(act).edit().remove("sw_draft_" + cfg.draftKey).apply();
                    if (!handled[0]) {
                        handled[0] = true;
                        dlg.dismiss();
                        if (onCancel != null) onCancel.run();
                    }
                }
            });
            confirmRef[0] = confirm;
            confirm.show();
        };

        dlg.setCancelable(false);
        dlg.setOnDismissListener(di -> {
            if (!handled[0]) persistDraft.run();
            h.removeCallbacks(persistDraft);
            h.removeCallbacks(debouncedUndoSnap);
            if (confirmRef[0] != null && confirmRef[0].isShowing()) {
                try { confirmRef[0].dismiss(); } catch (Throwable ignored) {}
            }
            confirmRef[0] = null;
        });
        dlg.setOnKeyListener((di, keyCode, ev) -> {
            if (keyCode == KeyEvent.KEYCODE_BACK && ev.getAction() == KeyEvent.ACTION_UP) {
                attemptBack.run();
                return true;
            }
            return false;
        });
        btnBack.setOnClickListener(v -> attemptBack.run());
        btnSave.setOnClickListener(v -> doSave.run());

        dlg.setContentView(root);
        if (act instanceof Main) ((Main) act).registerDialog(dlg);
        dlg.show();
        if (w != null) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        root.requestApplyInsets();
        etBody.post(() -> {
            if (act.isFinishing() || act.isDestroyed() || !dlg.isShowing()) return;
            etBody.requestFocus();
            etBody.setSelection(etBody.getText().length());
            InputMethodManager imm = (InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(etBody, InputMethodManager.SHOW_IMPLICIT);
        });
        return dlg;
    }
}
