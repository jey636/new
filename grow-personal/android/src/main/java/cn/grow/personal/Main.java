package cn.grow.personal;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.*;

public class Main extends Activity {
    // Active Theme Palette
    Themes th = Themes.AURORA;
    int CANVAS = Themes.AURORA.canvas, RECESSED = Themes.AURORA.recessed, ELEVATED = Themes.AURORA.elevated,
        HAIRLINE = Themes.AURORA.hairline, INK = Themes.AURORA.ink, SUB = Themes.AURORA.sub, MUTED = Themes.AURORA.muted;
    int ACCENT = Themes.AURORA.accent, ACCENT_SOFT = Themes.AURORA.accentSoft, ON_ACCENT = Themes.AURORA.onAccent,
        URGENT = Themes.AURORA.urgent, URGENT_BG = Themes.AURORA.urgentBg, EVENING = Themes.AURORA.evening,
        AMBER_BG = Themes.AURORA.amberBg, AMBER_INK = Themes.AURORA.amberInk;

    static final int[] PRESET_LEADS = {1, 3, 10, 30, 60, 1440};
    static final String[] TOPICS = {"行动", "阅读", "觉察", "身体", "节律"};
    static final String[] MOODS = {"平和", "笃定", "轻盈"};
    static final int REQ_PICK_EXP_PHOTO = 102;
    static final int REQ_EXPORT_BACKUP = 103;
    static final int REQ_IMPORT_BACKUP = 104;
    static final int REQ_PICK_MUSIC = 105;
    static volatile boolean crashHandlerInstalled = false;

    // App State
    boolean showingCrashReport = false;
    LinearLayout page;
    Calendar due;
    Button when;
    int tab = 0; // 0=待办, 1=待办集, 2=统计, 3=手记, 4=我的
    int todoFilter = 0; // 0=全部, 1=习惯, 2=带提醒
    int setsSubTab = 0; // 0=待办集, 1=待领池
    int statsRangeMode = 0; // 0=日, 1=周, 2=月
    int calMonthOffset = 0;
    String calSelectedDate = "";
    String filterSetId = "";
    String journalTopic = "全部";
    String journalQuery = "";
    boolean journalSearchOpen = false;
    String bgStyle = "aurora";
    float fontScale = 1.0f;
    boolean liquidGlass = true;
    boolean predictiveBack = true;
    boolean soundPreviewing = false;

    ArrayList<String> dlgPhotos = null;
    Runnable dlgPhotoRefresh = null;
    JSONObject justCompleted = null;

    ScrollView activeScroll = null;
    int lastScrollTab = 0;
    int lastScrollY = 0;
    AlertDialog activeDialog = null;

    static String time(long ms) { return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(ms)); }
    static String shortTime(long ms) { return new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date(ms)); }
    static String clockOnly(long ms) { return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(ms)); }
    static String fmtMMSS(int sec) { return String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60); }
    int dp(float n) { return CraftViews.dp(this, n); }
    void note(String s) {
        if (s == null || s.trim().isEmpty()) s = "操作未完成";
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    void trackDialog(AlertDialog d) {
        if (activeDialog != null && activeDialog.isShowing()) {
            try { activeDialog.dismiss(); } catch (Throwable ignored) {}
        }
        activeDialog = d;
    }

    Drawable round(int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    Drawable ripple(int fill, int stroke, int radiusDp, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), round(fill, stroke, radiusDp), null);
    }

    TextView text(ViewGroup parent, String s, float sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(sp * fontScale);
        v.setTextColor(color);
        v.setIncludeFontPadding(false);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        parent.addView(v);
        return v;
    }

    Button styledButton(ViewGroup parent, String s, int bg, int fg, int stroke, int radiusDp, int padH, int padV, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(fg);
        b.setTextSize(13 * fontScale);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setIncludeFontPadding(false);
        b.setGravity(Gravity.CENTER);
        b.setBackground(ripple(bg, stroke, radiusDp, 0x1A000000));
        b.setStateListAnimator(null);
        b.setMinHeight(0); b.setMinimumHeight(0);
        b.setMinWidth(0); b.setMinimumWidth(0);
        b.setPadding(dp(padH), dp(padV), dp(padH), dp(padV));
        if (click != null) b.setOnClickListener(click);
        parent.addView(b);
        return b;
    }

    /** Strictly baseline-aligned vector icon + text pill button (zero Unicode symbol font mismatch) */
    LinearLayout iconPillButton(ViewGroup parent, String glyphKind, String label, int bg, int fg, int stroke, int radiusDp, int padH, int padV, float textSp, View.OnClickListener click) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(ripple(bg, stroke, radiusDp, 0x1A000000));
        box.setPadding(dp(padH), dp(padV), dp(padH), dp(padV));
        if (click != null) box.setOnClickListener(click);

        CraftViews.ActionGlyphView ic = new CraftViews.ActionGlyphView(this, glyphKind, fg);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(15), dp(15));
        icLp.setMargins(0, 0, dp(6), 0);
        box.addView(ic, icLp);

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(fg);
        tv.setTextSize(textSp * fontScale);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setIncludeFontPadding(false);
        tv.setSingleLine(true);
        box.addView(tv);

        parent.addView(box);
        return box;
    }

    LinearLayout.LayoutParams vParams(int topDp, int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(topDp), 0, dp(bottomDp));
        return lp;
    }

    String resolveEffectiveThemeKey(String rawKey) {
        if (Store.isFollowSystemTheme(this)) {
            int uiMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            if (uiMode == Configuration.UI_MODE_NIGHT_YES) return "night";
            return "night".equals(rawKey) ? "aurora" : rawKey;
        }
        return rawKey;
    }

    void loadThemeColors(String key, boolean persist) {
        if (persist) {
            Store.setFollowSystemTheme(this, false);
            Store.setThemeKey(this, key);
        }
        th = Themes.byKey(resolveEffectiveThemeKey(key));
        CANVAS = th.canvas; RECESSED = th.recessed; ELEVATED = th.elevated; HAIRLINE = th.hairline;
        INK = th.ink; SUB = th.sub; MUTED = th.muted;
        ACCENT = th.accent; ACCENT_SOFT = th.accentSoft; ON_ACCENT = th.onAccent;
        int customAcc = Store.getCustomAccent(this);
        if (customAcc != 0) {
            ACCENT = customAcc;
            ACCENT_SOFT = CraftViews.blend(ELEVATED, customAcc, th.dark ? 0.28f : 0.14f);
            ON_ACCENT = Color.WHITE;
        }
        URGENT = th.urgent; URGENT_BG = th.urgentBg; EVENING = th.evening;
        AMBER_BG = th.amberBg; AMBER_INK = th.amberInk;
    }

    void styleSystemBars() {
        try {
            Window w = getWindow();
            if (w == null) return;
            if (Build.VERSION.SDK_INT < 35) {
                w.setStatusBarColor(CANVAS);
                w.setNavigationBarColor(CANVAS);
            }
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController c = w.getInsetsController();
                if (c != null) {
                    int flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    c.setSystemBarsAppearance(th.dark ? 0 : flags, flags);
                }
            }
        } catch (Throwable ignored) {}
    }

    void applyTheme(String key, boolean persist) {
        loadThemeColors(key, persist);
        styleSystemBars();
    }

    // ---- Crash Hardening (Android 15-17 / Honor MagicOS) ----
    static SharedPreferences crashDb(Context c) { return c.getApplicationContext().getSharedPreferences("crash_log", 0); }

    static String formatCrashTrace(String stage, Throwable t) {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.println("Stage: " + stage);
        pw.println("SDK: " + Build.VERSION.SDK_INT + " (" + Build.MANUFACTURER + " " + Build.MODEL + ")");
        if (t != null) t.printStackTrace(pw);
        else pw.println("(null throwable)");
        pw.flush();
        return sw.toString();
    }

    static void saveCrashTrace(Context c, String stage, Throwable t) {
        try {
            crashDb(c).edit().putString("last_trace", formatCrashTrace(stage, t)).commit();
        } catch (Throwable ignored) {}
    }

    static synchronized void installUncaughtCrashHandler(Context c) {
        if (crashHandlerInstalled) return;
        final Context appCtx = c.getApplicationContext();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            saveCrashTrace(appCtx, "uncaught@" + thread.getName(), throwable);
            if (prev != null) prev.uncaughtException(thread, throwable);
        });
        crashHandlerInstalled = true;
    }

    int safeDp(int n) {
        try { return dp(n); } catch (Throwable e) { return n * 3; }
    }

    void showCrashScreen(String heading, final String trace, boolean fromPreviousCrash) {
        try {
            showingCrashReport = true;
            ScrollView sv = new ScrollView(this);
            sv.setBackgroundColor(0xFFF3F6FC);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(safeDp(20), safeDp(48), safeDp(20), safeDp(28));
            sv.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView titleView = new TextView(this);
            titleView.setText(heading);
            titleView.setTextSize(20);
            titleView.setTextColor(0xFFD94B4B);
            titleView.setTypeface(Typeface.DEFAULT_BOLD);
            box.addView(titleView);

            TextView subView = new TextView(this);
            subView.setText("请复制下方报错信息反馈修复：");
            subView.setTextSize(13);
            subView.setTextColor(0xFF4F5D73);
            subView.setPadding(0, safeDp(6), 0, safeDp(12));
            box.addView(subView);

            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams btnsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            btnsLp.setMargins(0, 0, 0, safeDp(14));
            box.addView(btns, btnsLp);

            Button copyBtn = new Button(this);
            copyBtn.setText("复制报错信息");
            copyBtn.setAllCaps(false);
            copyBtn.setOnClickListener(v -> {
                try {
                    android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("GrowCrash", trace));
                        note("已复制报错信息");
                    }
                } catch (Throwable ignored) {}
            });
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cLp.setMargins(0, 0, safeDp(8), 0);
            btns.addView(copyBtn, cLp);

            Button retryBtn = new Button(this);
            retryBtn.setText(fromPreviousCrash ? "清除记录并进入" : "重试加载");
            retryBtn.setAllCaps(false);
            retryBtn.setOnClickListener(v -> {
                try { crashDb(this).edit().remove("last_trace").commit(); } catch (Throwable ignored) {}
                showingCrashReport = false;
                tab = 0;
                home();
            });
            btns.addView(retryBtn);

            TextView tv = new TextView(this);
            tv.setText(trace);
            tv.setTextSize(11.5f);
            tv.setTextColor(0xFF1D2432);
            tv.setTypeface(Typeface.MONOSPACE);
            tv.setTextIsSelectable(true);
            tv.setBackgroundColor(Color.WHITE);
            tv.setPadding(safeDp(12), safeDp(12), safeDp(12), safeDp(12));
            box.addView(tv);
            setContentView(sv);
        } catch (Throwable ignored) {}
    }

    void showFallbackError(String stage, Throwable err) {
        String trace = formatCrashTrace(stage, err);
        saveCrashTrace(this, stage, err);
        showCrashScreen("向内生长启动遇到异常", trace, false);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        installUncaughtCrashHandler(this);
        try {
            String prevCrash = crashDb(this).getString("last_trace", null);
            if (prevCrash != null && !prevCrash.trim().isEmpty()) {
                showCrashScreen("检测到上次启动异常", prevCrash, true);
                return;
            }
            bgStyle = Store.getBgStyle(this);
            fontScale = Store.getFontScale(this);
            liquidGlass = Store.isLiquidGlass(this);
            predictiveBack = Store.isPredictiveBack(this);
            tab = Math.max(0, Math.min(4, Store.getStartupTab(this)));
            loadThemeColors(Store.getThemeKey(this), false);
            Store.ensureStarterTasks(this);
            Alarms.channel(this);
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
            }
        } catch (Throwable t) {
            showFallbackError("onCreate", t);
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && !showingCrashReport) styleSystemBars();
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (!showingCrashReport && Store.isFollowSystemTheme(this)) {
            applyTheme(Store.getThemeKey(this), false);
            home();
        }
    }

    @Override public void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra("openNewTask", false)) {
            intent.removeExtra("openNewTask");
            tab = 0;
            home();
            if (page != null) page.post(() -> editTask(null));
        }
    }

    @Override public void onResume() {
        super.onResume();
        if (showingCrashReport) return;
        int missing = 0;
        try { missing = Alarms.restore(this); } catch (Throwable ignored) {}
        home();
        GrowWidget.refreshAll(this);
        Intent in = getIntent();
        if (in != null && in.getBooleanExtra("openNewTask", false)) {
            in.removeExtra("openNewTask");
            if (page != null) page.post(() -> editTask(null));
        }
        try { report(missing); } catch (Throwable ignored) {}
    }

    @Override protected void onPause() {
        if (soundPreviewing) {
            AmbientAudio.stop();
            soundPreviewing = false;
        }
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (soundPreviewing) {
            AmbientAudio.stop();
            soundPreviewing = false;
        }
        if (activeDialog != null && activeDialog.isShowing()) {
            try { activeDialog.dismiss(); } catch (Throwable ignored) {}
        }
        activeDialog = null;
        super.onDestroy();
    }

    // ---- Launch Full-Screen Immersive Focus ----
    void launchFocus(JSONObject t, int sceneIdx) {
        Intent i = new Intent(this, FocusActivity.class)
            .putExtra("taskId", t.optString("id"))
            .putExtra("taskTitle", t.optString("title"))
            .putExtra("taskTopic", t.optString("topic", "专注"))
            .putExtra("focusMins", Math.max(1, t.optInt("focusMins", Store.getDefaultFocusMins(this))))
            .putExtra("scene", sceneIdx);
        startActivity(i);
    }

    void launchQuickFocus() {
        Intent i = new Intent(this, FocusActivity.class)
            .putExtra("taskId", "quick_focus")
            .putExtra("taskTitle", "此刻自由专注")
            .putExtra("taskTopic", "专注")
            .putExtra("focusMins", Math.max(1, Store.getDefaultFocusMins(this)))
            .putExtra("scene", Math.abs((int) (System.currentTimeMillis() / 3600000L)) % Themes.SCENES.length);
        startActivity(i);
    }

    // ---- Main V2 5-Tab Shell (Aurora Background + Liquid Glass Floating Bottom Dock) ----
    void home() {
        try { homeInner(); } catch (Throwable t) { showFallbackError("home", t); }
    }

    void homeInner() {
        boolean tabChanged = (lastScrollTab != tab);
        if (activeScroll != null && !tabChanged) lastScrollY = activeScroll.getScrollY();
        else lastScrollY = 0;
        final int restoreY = lastScrollY;
        lastScrollTab = tab;

        FrameLayout root = new FrameLayout(this);
        root.setBackground(new CraftViews.AuroraBgDrawable(th, "aurora".equals(bgStyle)));

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        activeScroll = scroll;

        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(12), dp(18), dp(108));
        scroll.addView(page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Soft 82dp Bottom Gradient Scrim
        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{CANVAS & 0x00FFFFFF, CraftViews.withAlpha(CANVAS, 225), CANVAS}));
        root.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(82), Gravity.BOTTOM));

        // Floating Liquid Glass 5-Tab Pill Dock (Screenshot 1 + Video fusion!)
        LinearLayout dockWrap = new LinearLayout(this);
        dockWrap.setOrientation(LinearLayout.HORIZONTAL);
        dockWrap.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable dockBg = CraftViews.glassCardBg(this, th, liquidGlass, 31);
        if (liquidGlass) {
            dockBg.setColor(th.dark ? 0xE61D2733 : 0xF0FFFFFF);
            dockBg.setStroke(dp(1), th.dark ? 0x44FFFFFF : 0xFAFFFFFF);
        }
        dockWrap.setBackground(dockBg);
        dockWrap.setElevation(dp(12));
        dockWrap.setPadding(dp(6), dp(5), dp(6), dp(5));

        int dockStyle = Store.getDockRenderStyle(this);
        int dockLayout = Store.getDockLayoutMode(this); // 0=经典上下, 1=灵动横排, 2=极简纯图标

        FrameLayout.LayoutParams dockLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        dockLp.setMargins(dp(16), 0, dp(16), dp(14));
        dockWrap.setMinimumHeight(dp(dockLayout == 2 ? 56 : 62));
        root.addView(dockWrap, dockLp);

        String[] dockLabels = {"待办", "待办集", "统计", "手记", "我的"};
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            boolean on = (tab == idx);
            boolean horizActive = (dockLayout == 1 && on);
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(horizActive ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            if (dockLayout == 2) item.setPadding(dp(4), dp(11), dp(4), dp(11));
            else if (horizActive) item.setPadding(dp(10), dp(10), dp(10), dp(10));
            else if (dockLayout == 1) item.setPadding(dp(4), dp(10), dp(4), dp(10));
            else item.setPadding(dp(2), dp(6), dp(2), dp(6));

            if (on) {
                GradientDrawable pill = new GradientDrawable();
                pill.setCornerRadius(dp(26));
                pill.setColor(liquidGlass ? (th.dark ? 0x2EFFFFFF : ACCENT_SOFT) : ACCENT_SOFT);
                if (liquidGlass) pill.setStroke(dp(1), th.dark ? 0x33FFFFFF : 0x99FFFFFF);
                item.setBackground(pill);
            }
            item.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (tab != idx) {
                    tab = idx;
                    home();
                }
            });
            CraftViews.attachPressScale(item);
            float weight = (dockLayout == 1) ? (on ? 1.52f : 0.87f) : 1f;
            dockWrap.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight));

            int iconDp = dockLayout == 2 ? 23 : (horizActive ? 20 : 21);
            CraftViews.DockIconView ic = new CraftViews.DockIconView(
                this, idx, Store.getDockIconVariant(this, idx), dockStyle, on, on ? ACCENT : MUTED);
            LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(iconDp), dp(iconDp));
            if (horizActive) icLp.setMargins(0, 0, dp(6), 0);
            item.addView(ic, icLp);

            if (dockLayout == 0 || horizActive) {
                TextView lbl = new TextView(this);
                lbl.setText(dockLabels[idx]);
                lbl.setTextSize(horizActive ? 12f : 10.5f);
                lbl.setTextColor(on ? ACCENT : MUTED);
                lbl.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                lbl.setIncludeFontPadding(false);
                lbl.setGravity(Gravity.CENTER);
                lbl.setSingleLine(true);
                LinearLayout.LayoutParams lblLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (!horizActive) lblLp.setMargins(0, dp(3), 0, 0);
                item.addView(lbl, lblLp);
            }
        }

        root.setOnApplyWindowInsetsListener((v, in) -> {
            if (in == null) return null;
            try {
                int l, t, r, b;
                if (Build.VERSION.SDK_INT >= 30) {
                    Insets sb = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    l = sb.left; t = sb.top; r = sb.right; b = sb.bottom;
                } else {
                    l = in.getSystemWindowInsetLeft(); t = in.getSystemWindowInsetTop();
                    r = in.getSystemWindowInsetRight(); b = in.getSystemWindowInsetBottom();
                }
                if (scroll.getPaddingLeft() != l || scroll.getPaddingTop() != t
                        || scroll.getPaddingRight() != r || scroll.getPaddingBottom() != b) {
                    scroll.setPadding(l, t, r, b);
                }
                ViewGroup.LayoutParams rawLp = dockWrap.getLayoutParams();
                if (rawLp instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) rawLp;
                    int ml = dp(16) + l, mr = dp(16) + r, mb = dp(14) + b;
                    if (lp.leftMargin != ml || lp.rightMargin != mr || lp.bottomMargin != mb) {
                        lp.setMargins(ml, 0, mr, mb);
                        dockWrap.setLayoutParams(lp);
                    }
                }
            } catch (Throwable ignored) {}
            return in;
        });

        setContentView(root);
        root.post(this::styleSystemBars);
        root.requestApplyInsets();

        if (tab == 0) TabTodo.renderTodoTab(this);
        else if (tab == 1) TabTodo.renderSetsTab(this);
        else if (tab == 2) TabAnalytics.renderStatsTab(this);
        else if (tab == 3) TabAnalytics.renderJournalTab(this);
        else TabProfile.renderProfileTab(this);

        if (restoreY > 0) scroll.post(() -> scroll.scrollTo(0, restoreY));
        else if (tabChanged) {
            page.setAlpha(0f);
            page.setTranslationY(dp(8));
            page.animate().alpha(1f).translationY(0f).setDuration(150).start();
        }
    }

    // ---- Tasks & Reminders ----
    ArrayList<JSONObject> loadAllTasks() {
        ArrayList<JSONObject> records = new ArrayList<>();
        try {
            for (Object raw : Alarms.db(this).getAll().values()) {
                if (raw == null) continue;
                try { records.add(new JSONObject(raw.toString())); } catch (JSONException ignored) {}
            }
            Collections.sort(records, (a, b) -> {
                int c = Boolean.compare(a.optBoolean("done"), b.optBoolean("done"));
                if (c != 0) return c;
                c = Integer.compare(a.optInt("sortOrder", 999), b.optInt("sortOrder", 999));
                if (c != 0) return c;
                return Long.compare(a.optLong("createdAt", 0L), b.optLong("createdAt", 0L));
            });
        } catch (Exception ignored) {}
        return records;
    }

    void toggleTaskDone(JSONObject t) {
        try {
            boolean nextDone = !t.optBoolean("done");
            JSONObject copy = new JSONObject(t.toString()).put("done", nextDone);
            if (!Alarms.db(this).edit().putString(t.getString("id"), copy.toString()).commit()) throw new Exception("保存失败");
            if (nextDone) {
                Alarms.plan(this, t, true);
                justCompleted = copy;
                note("已落袋，未触发的系统提醒已清理");
            } else {
                if (copy.optJSONArray("leads") != null && copy.optJSONArray("leads").length() > 0) {
                    Alarms.plan(this, copy, false);
                }
                justCompleted = null;
                note("已恢复待办");
            }
            GrowWidget.refreshAll(this);
            home();
        } catch (Exception e) { note(e.getMessage()); }
    }

    void snoozeTask(JSONObject old, int deltaMins, boolean toEvening) {
        try {
            long now = System.currentTimeMillis();
            long base = Math.max(now, old.optLong("end", now));
            long target = toEvening ? (now + 180 * 60000L) : (base + deltaMins * 60000L);
            JSONArray oldLeads = old.optJSONArray("leads");
            JSONArray validLeads = new JSONArray();
            if (oldLeads != null) {
                for (int i = 0; i < oldLeads.length(); i++) {
                    int m = oldLeads.optInt(i);
                    if (target - m * 60000L > now) validLeads.put(m);
                }
            }
            if (validLeads.length() == 0 && old.optBoolean("hasDeadline", false)) {
                validLeads.put(5);
                if (target - 5 * 60000L <= now) target = now + 15 * 60000L;
            }
            JSONObject updated = new JSONObject(old.toString()).put("end", target).put("leads", validLeads).put("done", false);
            Alarms.plan(this, old, true);
            if (validLeads.length() > 0) Alarms.plan(this, updated, false);
            Alarms.db(this).edit().putString(updated.getString("id"), updated.toString()).commit();
            GrowWidget.refreshAll(this);
            note("已顺延 " + deltaMins + " 分钟" + (validLeads.length() > 0 ? "，系统提醒已同步重排" : ""));
            home();
        } catch (Exception e) { note(e.getMessage()); }
    }

    void confirmDelete(JSONObject t) {
        if (isFinishing() || isDestroyed()) return;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(12), dp(20), dp(18));

        text(box, "删除待办", 17, INK, true);
        TextView msg = text(box, "确定删除「" + t.optString("title") + "」？相关未触发的系统提醒也会一并取消。", 13.5f, SUB, false);
        msg.setPadding(0, dp(8), 0, dp(16));

        LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(acts);

        final AlertDialog d = CraftViews.createGlassSheet(this, th, liquidGlass, box, true, true);
        Button cancel = styledButton(acts, "取消", RECESSED, SUB, 0, 14, 14, 11, v -> d.dismiss());
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.setMargins(0, 0, dp(10), 0);
        cancel.setLayoutParams(cLp);
        CraftViews.attachPressScale(cancel);

        Button del = styledButton(acts, "确认删除", URGENT_BG, URGENT, 0, 14, 14, 11, v -> {
            try {
                Alarms.plan(this, t, true);
                Alarms.db(this).edit().remove(t.getString("id")).commit();
                GrowWidget.refreshAll(this);
                d.dismiss();
                home();
            } catch (Exception e) { note(e.getMessage()); }
        });
        del.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CraftViews.attachPressScale(del);

        trackDialog(d);
        d.show();
    }

    void claimPoolItem(JSONObject p, String slot) {
        try {
            long now = System.currentTimeMillis();
            int mins = Math.max(5, p.optInt("mins", 25));
            long end = now + Math.max(45, mins + 20) * 60000L;
            JSONArray leads = new JSONArray();
            JSONArray rawLeads = p.optJSONArray("leads");
            if (rawLeads != null) {
                for (int i = 0; i < rawLeads.length(); i++) {
                    int lm = rawLeads.optInt(i);
                    if (end - lm * 60000L > now) leads.put(lm);
                }
            }
            String id = UUID.randomUUID().toString();
            int nextScene = Math.abs(id.hashCode()) % Themes.SCENES.length;
            JSONObject row = new JSONObject()
                .put("id", id).put("title", p.optString("title"))
                .put("topic", p.optString("topic", "行动"))
                .put("slot", slot).put("focused", false).put("note", p.optString("hint", ""))
                .put("end", end).put("done", false).put("leads", leads)
                .put("focusMins", mins).put("isHabit", false).put("habitGoalMins", 0)
                .put("scene", nextScene).put("hasDeadline", leads.length() > 0)
                .put("setId", "").put("createdAt", now).put("sortOrder", 0);
            if (leads.length() > 0) Alarms.plan(this, row, false);
            Alarms.db(this).edit().putString(id, row.toString()).commit();
            GrowWidget.refreshAll(this);
            tab = 0;
            note("已领入待办并生成风景卡片");
            home();
        } catch (Exception e) { note(e.getMessage()); }
    }

    void showAddPoolDialog() {
        if (isFinishing() || isDestroyed()) return;
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(10), dp(20), dp(18));

        text(form, "新增灵感微行动", 17, INK, true).setPadding(0, 0, 0, dp(12));
        text(form, "微行动名称", 13, SUB, true);
        EditText etTitle = new EditText(this);
        etTitle.setSingleLine(true); etTitle.setTextColor(INK); etTitle.setHintTextColor(MUTED);
        etTitle.setHint("例如：安静阅读十页");
        etTitle.setBackground(round(RECESSED, HAIRLINE, 12));
        etTitle.setPadding(dp(12), dp(10), dp(12), dp(10));
        form.addView(etTitle, vParams(6, 12));

        text(form, "轻提示（可选）", 13, SUB, true);
        EditText etHint = new EditText(this);
        etHint.setSingleLine(true); etHint.setTextColor(INK); etHint.setHintTextColor(MUTED);
        etHint.setHint("给自己一句温和的话");
        etHint.setBackground(round(RECESSED, HAIRLINE, 12));
        etHint.setPadding(dp(12), dp(10), dp(12), dp(10));
        form.addView(etHint, vParams(6, 14));

        LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        form.addView(acts);

        final AlertDialog d = CraftViews.createGlassSheet(this, th, liquidGlass, form, true, true);
        Button cancel = styledButton(acts, "取消", RECESSED, SUB, 0, 14, 14, 10, v -> d.dismiss());
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.setMargins(0, 0, dp(10), 0);
        cancel.setLayoutParams(cLp);

        Button save = styledButton(acts, "保存微行动", ACCENT, ON_ACCENT, 0, 14, 14, 10, v -> {
            String t = etTitle.getText().toString().trim();
            if (t.isEmpty()) { note("请填写名称"); return; }
            try {
                ArrayList<JSONObject> list = Store.loadPool(this);
                list.add(0, new JSONObject()
                    .put("id", "p_" + UUID.randomUUID().toString().substring(0, 8))
                    .put("title", t).put("topic", "觉察").put("mins", 25)
                    .put("leads", new JSONArray().put(10)).put("hint", etHint.getText().toString().trim()));
                Store.savePool(this, list);
                d.dismiss();
                home();
            } catch (JSONException ignored) {}
        });
        save.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        CraftViews.attachPressScale(save);

        trackDialog(d);
        d.show();
    }

    // ---- Upgraded V2 Task & Habit Creation / Edit Dialog ----
    static ArrayList<Integer> parseLeadsList(String raw) {
        ArrayList<Integer> list = new ArrayList<>();
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.isEmpty()) return list;
        for (String s : trimmed.split("[,，、;；\\s]+")) {
            if (s.isEmpty()) continue;
            if (!s.matches("[1-9][0-9]{0,5}")) return null;
            int n = Integer.parseInt(s);
            if (!list.contains(n)) list.add(n);
        }
        return list;
    }

    void editTask(JSONObject old) {
        if (isFinishing() || isDestroyed()) return;
        ScrollView formScroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(18));
        formScroll.addView(form);

        text(form, old == null ? "新建待办 / 习惯" : "编辑待办 / 习惯", 17.5f, INK, true).setPadding(0, 0, 0, dp(12));
        text(form, "待办 / 习惯名称", 13, SUB, true);
        EditText title = new EditText(this);
        title.setSingleLine(true);
        title.setHint("例如：深度阅读、准备周报、每日英语");
        title.setHintTextColor(MUTED); title.setTextColor(INK); title.setTextSize(15);
        title.setBackground(round(RECESSED, HAIRLINE, 12));
        title.setPadding(dp(14), dp(11), dp(14), dp(11));
        if (old != null) title.setText(old.optString("title"));
        form.addView(title, vParams(6, 12));

        text(form, "子步骤清单（每行一条，可选）", 13, SUB, true);
        EditText etSubs = new EditText(this);
        etSubs.setMinLines(2);
        etSubs.setMaxLines(5);
        etSubs.setGravity(Gravity.TOP | Gravity.START);
        etSubs.setHint("例如：\n阅读第 3 章并画重点\n整理 3 张读书卡片");
        etSubs.setHintTextColor(MUTED); etSubs.setTextColor(INK); etSubs.setTextSize(13.5f);
        etSubs.setBackground(round(RECESSED, HAIRLINE, 12));
        etSubs.setPadding(dp(12), dp(9), dp(12), dp(9));
        final HashMap<String, Boolean> oldSubDone = new HashMap<>();
        if (old != null && old.optJSONArray("subtasks") != null) {
            JSONArray sa = old.optJSONArray("subtasks");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < sa.length(); i++) {
                JSONObject item = sa.optJSONObject(i);
                if (item == null) continue;
                String stTxt = item.optString("t").trim();
                if (stTxt.isEmpty()) continue;
                oldSubDone.put(stTxt, item.optBoolean("d", false));
                if (sb.length() > 0) sb.append("\n");
                sb.append(stTxt);
            }
            etSubs.setText(sb.toString());
        }
        form.addView(etSubs, vParams(6, 12));

        // Focus Duration presets
        text(form, "单次专注时长（分钟）", 13, SUB, true);
        final int[] selMins = {old != null ? Math.max(1, old.optInt("focusMins", 25)) : Store.getDefaultFocusMins(this)};
        int[] minPresets = {10, 15, 25, 35, 45, 60};
        HorizontalScrollView minScroll = new HorizontalScrollView(this);
        minScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout minRow = new LinearLayout(this);
        minRow.setOrientation(LinearLayout.HORIZONTAL);
        minScroll.addView(minRow);
        form.addView(minScroll, vParams(6, 12));
        final Button[] minBtns = new Button[minPresets.length];
        Runnable syncMins = () -> {
            for (int i = 0; i < minPresets.length; i++) {
                boolean on = minPresets[i] == selMins[0];
                minBtns[i].setTextColor(on ? ON_ACCENT : SUB);
                minBtns[i].setBackground(ripple(on ? ACCENT : RECESSED, 0, 10, 0x1A000000));
            }
        };
        for (int i = 0; i < minPresets.length; i++) {
            final int mVal = minPresets[i];
            minBtns[i] = styledButton(minRow, mVal + "m", RECESSED, SUB, 0, 10, 12, 6, v -> { selMins[0] = mVal; syncMins.run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(6), 0);
            minBtns[i].setLayoutParams(lp);
        }
        syncMins.run();

        // Habit mode toggle + daily goal
        final boolean[] isHabit = {old != null && old.optBoolean("isHabit", false)};
        final int[] habitGoal = {old != null ? Math.max(30, old.optInt("habitGoalMins", 60)) : 60};
        LinearLayout habitRow = new LinearLayout(this);
        habitRow.setOrientation(LinearLayout.HORIZONTAL);
        habitRow.setGravity(Gravity.CENTER_VERTICAL);
        form.addView(habitRow, vParams(0, 8));
        TextView hLbl = text(habitRow, "开启习惯模式（追踪每日目标与坚持天数）", 13, INK, false);
        hLbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CraftViews.GlassSwitchView habitSw = new CraftViews.GlassSwitchView(this, isHabit[0], 0xFF4CD964, HAIRLINE);
        habitRow.addView(habitSw, new LinearLayout.LayoutParams(dp(44), dp(26)));

        LinearLayout goalWrap = new LinearLayout(this);
        goalWrap.setOrientation(LinearLayout.HORIZONTAL);
        goalWrap.setVisibility(isHabit[0] ? View.VISIBLE : View.GONE);
        form.addView(goalWrap, vParams(0, 12));
        int[] goalPresets = {60, 120, 300, 720};
        final Button[] goalBtns = new Button[goalPresets.length];
        Runnable syncGoals = () -> {
            for (int i = 0; i < goalPresets.length; i++) {
                boolean on = goalPresets[i] == habitGoal[0];
                goalBtns[i].setTextColor(on ? ON_ACCENT : SUB);
                goalBtns[i].setBackground(ripple(on ? ACCENT : RECESSED, 0, 10, 0x1A000000));
            }
        };
        for (int i = 0; i < goalPresets.length; i++) {
            final int gv = goalPresets[i];
            goalBtns[i] = styledButton(goalWrap, "目标 " + gv + "m", RECESSED, SUB, 0, 10, 10, 5, v -> { habitGoal[0] = gv; syncGoals.run(); });
            goalBtns[i].setTextSize(11.5f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(6), 0);
            goalBtns[i].setLayoutParams(lp);
        }
        syncGoals.run();
        habitSw.setOnClickListener(v -> {
            isHabit[0] = !isHabit[0];
            habitSw.setChecked(isHabit[0]);
            goalWrap.setVisibility(isHabit[0] ? View.VISIBLE : View.GONE);
        });

        // Scenic Card Art Selector
        text(form, "风景画卷背景", 13, SUB, true);
        final int[] selScene = {old != null ? old.optInt("scene", 0) : Math.abs((int) System.currentTimeMillis()) % Themes.SCENES.length};
        HorizontalScrollView scScroll = new HorizontalScrollView(this);
        scScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout scRow = new LinearLayout(this);
        scRow.setOrientation(LinearLayout.HORIZONTAL);
        scScroll.addView(scRow);
        form.addView(scScroll, vParams(6, 12));
        final TextView[] scChips = new TextView[Themes.SCENES.length];
        Runnable syncSc = () -> {
            for (int i = 0; i < Themes.SCENES.length; i++) {
                boolean on = i == selScene[0];
                scChips[i].setBackground(new CraftViews.ScenicCardDrawable(Themes.SCENES[i], dp(10)));
                scChips[i].setText((on ? "✓ " : "") + Themes.SCENES[i].name);
            }
        };
        for (int i = 0; i < Themes.SCENES.length; i++) {
            final int idx = i;
            TextView tv = new TextView(this);
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(11.5f);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setPadding(dp(11), dp(8), dp(11), dp(8));
            tv.setOnClickListener(v -> { selScene[0] = idx; syncSc.run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(6), 0);
            scRow.addView(tv, lp);
            scChips[i] = tv;
        }
        syncSc.run();

        // Optional Todo Set Selector
        ArrayList<JSONObject> sets = Store.loadSets(this);
        final String[] selSetId = {old != null ? old.optString("setId", filterSetId) : filterSetId};
        if (!sets.isEmpty()) {
            text(form, "归属待办集（可选）", 13, SUB, true);
            HorizontalScrollView setScroll = new HorizontalScrollView(this);
            setScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout setRow = new LinearLayout(this);
            setRow.setOrientation(LinearLayout.HORIZONTAL);
            setScroll.addView(setRow);
            form.addView(setScroll, vParams(6, 12));
            final Button[] sBtns = new Button[sets.size() + 1];
            Runnable syncSets = () -> {
                for (int i = 0; i < sBtns.length; i++) {
                    String sid = i == 0 ? "" : sets.get(i - 1).optString("id");
                    boolean on = sid.equals(selSetId[0]);
                    sBtns[i].setTextColor(on ? ON_ACCENT : SUB);
                    sBtns[i].setBackground(ripple(on ? ACCENT : RECESSED, 0, 10, 0x1A000000));
                }
            };
            sBtns[0] = styledButton(setRow, "不归类", RECESSED, SUB, 0, 10, 10, 5, v -> { selSetId[0] = ""; syncSets.run(); });
            sBtns[0].setTextSize(11.5f);
            LinearLayout.LayoutParams zLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            zLp.setMargins(0, 0, dp(6), 0);
            sBtns[0].setLayoutParams(zLp);
            for (int i = 0; i < sets.size(); i++) {
                final String sid = sets.get(i).optString("id");
                sBtns[i + 1] = styledButton(setRow, sets.get(i).optString("name"), RECESSED, SUB, 0, 10, 10, 5, v -> { selSetId[0] = sid; syncSets.run(); });
                sBtns[i + 1].setTextSize(11.5f);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 0, dp(6), 0);
                sBtns[i + 1].setLayoutParams(lp);
            }
            syncSets.run();
        }

        // Optional OS Deadline Reminder Toggle ("定时功能")
        final boolean[] hasRem = {old != null && old.optBoolean("hasDeadline", old.optJSONArray("leads") != null && old.optJSONArray("leads").length() > 0)};
        LinearLayout remHead = new LinearLayout(this);
        remHead.setOrientation(LinearLayout.HORIZONTAL);
        remHead.setGravity(Gravity.CENTER_VERTICAL);
        form.addView(remHead, vParams(2, 8));
        TextView rLbl = text(remHead, "开启定时系统提醒（准点通知送达）", 13, INK, false);
        rLbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CraftViews.GlassSwitchView remSw = new CraftViews.GlassSwitchView(this, hasRem[0], 0xFF4CD964, HAIRLINE);
        remHead.addView(remSw, new LinearLayout.LayoutParams(dp(44), dp(26)));

        LinearLayout remBox = new LinearLayout(this);
        remBox.setOrientation(LinearLayout.VERTICAL);
        remBox.setVisibility(hasRem[0] ? View.VISIBLE : View.GONE);
        form.addView(remBox, vParams(0, 8));

        due = Calendar.getInstance();
        if (old != null && old.optLong("end", 0L) > System.currentTimeMillis()) due.setTimeInMillis(old.optLong("end"));
        else due.add(Calendar.HOUR_OF_DAY, 2);
        due.set(Calendar.SECOND, 0); due.set(Calendar.MILLISECOND, 0);

        final TextView preview = new TextView(this);
        final EditText offsets = new EditText(this);
        Runnable updatePreview = () -> {
            when.setText(time(due.getTimeInMillis()) + "   ›");
            ArrayList<Integer> parsed = parseLeadsList(offsets.getText().toString());
            if (parsed == null || parsed.isEmpty()) {
                preview.setText("请填写 1 至 8 个正整数提前分钟（如 60, 10）");
                preview.setTextColor(AMBER_INK);
                return;
            }
            Collections.sort(parsed, Collections.reverseOrder());
            long endMs = due.getTimeInMillis(), nowMs = System.currentTimeMillis();
            ArrayList<String> fireTimes = new ArrayList<>();
            boolean past = false;
            for (int n : parsed) {
                long at = endMs - n * 60000L;
                if (at <= nowMs) past = true;
                fireTimes.add(shortTime(at));
            }
            preview.setText(past ? "有提醒时间已过，请调晚结束时间或调小提前分钟" : ("提醒节点：" + TextUtils.join(" → ", fireTimes)));
            preview.setTextColor(past ? AMBER_INK : ACCENT);
        };

        // 1-Tap Quick Deadline Presets right above date/time picker
        HorizontalScrollView qDueScroll = new HorizontalScrollView(this);
        qDueScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout qDueRow = new LinearLayout(this);
        qDueRow.setOrientation(LinearLayout.HORIZONTAL);
        qDueScroll.addView(qDueRow);
        remBox.addView(qDueScroll, vParams(2, 6));
        String[] quickDueNames = {"+30分", "+1小时", "+2小时", "今晚20:00", "明早9:00"};
        for (int i = 0; i < quickDueNames.length; i++) {
            final int qi = i;
            Button qb = styledButton(qDueRow, quickDueNames[i], ACCENT_SOFT, ACCENT, 0, 10, 10, 5, v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                Calendar c = Calendar.getInstance();
                c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
                if (qi == 0) c.add(Calendar.MINUTE, 30);
                else if (qi == 1) c.add(Calendar.HOUR_OF_DAY, 1);
                else if (qi == 2) c.add(Calendar.HOUR_OF_DAY, 2);
                else if (qi == 3) {
                    c.set(Calendar.HOUR_OF_DAY, 20); c.set(Calendar.MINUTE, 0);
                    if (c.getTimeInMillis() <= System.currentTimeMillis() + 60000L) c.add(Calendar.DAY_OF_YEAR, 1);
                } else {
                    c.add(Calendar.DAY_OF_YEAR, 1); c.set(Calendar.HOUR_OF_DAY, 9); c.set(Calendar.MINUTE, 0);
                }
                due.setTimeInMillis(c.getTimeInMillis());
                if (qi == 0) offsets.setText("10");
                updatePreview.run();
            });
            qb.setTextSize(11.5f);
            CraftViews.attachPressScale(qb);
            LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            qlp.setMargins(0, 0, dp(6), 0);
            qb.setLayoutParams(qlp);
        }

        when = styledButton(remBox, time(due.getTimeInMillis()) + "   ›", RECESSED, INK, HAIRLINE, 12, 12, 10, v ->
            new DatePickerDialog(this, (picker, y, mo, d) -> {
                due.set(y, mo, d);
                new TimePickerDialog(this, (clock, h, min) -> {
                    due.set(Calendar.HOUR_OF_DAY, h); due.set(Calendar.MINUTE, min);
                    due.set(Calendar.SECOND, 0); due.set(Calendar.MILLISECOND, 0);
                    updatePreview.run();
                }, due.get(Calendar.HOUR_OF_DAY), due.get(Calendar.MINUTE), true).show();
            }, due.get(Calendar.YEAR), due.get(Calendar.MONTH), due.get(Calendar.DAY_OF_MONTH)).show()
        );
        when.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        when.setLayoutParams(vParams(4, 8));

        offsets.setSingleLine(true);
        offsets.setHint("提前分钟，如：60, 10");
        offsets.setTextColor(INK); offsets.setHintTextColor(MUTED);
        offsets.setBackground(round(RECESSED, HAIRLINE, 10));
        offsets.setPadding(dp(12), dp(9), dp(12), dp(9));
        JSONArray oldLeads = old == null ? null : old.optJSONArray("leads");
        offsets.setText(oldLeads == null || oldLeads.length() == 0 ? "30, 10" : oldLeads.toString().replace("[", "").replace("]", "").replace(",", ", "));
        offsets.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { updatePreview.run(); }
        });
        remBox.addView(offsets, vParams(0, 6));
        preview.setTextSize(12);
        remBox.addView(preview, vParams(0, 4));
        updatePreview.run();

        remSw.setOnClickListener(v -> {
            hasRem[0] = !hasRem[0];
            remSw.setChecked(hasRem[0]);
            remBox.setVisibility(hasRem[0] ? View.VISIBLE : View.GONE);
        });

        LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        form.addView(acts, vParams(12, 2));

        final AlertDialog dialog = CraftViews.createGlassSheet(this, th, liquidGlass, formScroll, true, true);
        Button cancelBtn = styledButton(acts, "取消", RECESSED, SUB, 0, 14, 14, 11, v -> dialog.dismiss());
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.setMargins(0, 0, dp(10), 0);
        cancelBtn.setLayoutParams(cLp);
        CraftViews.attachPressScale(cancelBtn);

        Button saveBtn = styledButton(acts, old == null ? "创建待办" : "保存修改", ACCENT, ON_ACCENT, 0, 14, 14, 11, v -> {
            try {
                String name = title.getText().toString().trim();
                if (name.isEmpty() || name.length() > 100) throw new Exception("名称需为 1 至 100 字");
                JSONArray leadsOut = new JSONArray();
                long end = due.getTimeInMillis();
                if (hasRem[0]) {
                    ArrayList<Integer> parsed = parseLeadsList(offsets.getText().toString());
                    if (parsed == null || parsed.isEmpty() || parsed.size() > 8) throw new Exception("请填写 1 至 8 个正整数提前分钟");
                    for (int n : parsed) {
                        if (end - n * 60000L <= System.currentTimeMillis()) throw new Exception("所选提醒时间已过，请调整结束时间");
                        leadsOut.put(n);
                    }
                }
                JSONArray subsOut = new JSONArray();
                String rawSubs = etSubs.getText().toString();
                for (String line : rawSubs.split("\\r?\\n")) {
                    String step = line.trim();
                    if (!step.isEmpty() && subsOut.length() < 20) {
                        boolean wasD = oldSubDone.containsKey(step) && Boolean.TRUE.equals(oldSubDone.get(step));
                        subsOut.put(new JSONObject().put("t", step).put("d", wasD));
                    }
                }
                String id = old == null ? UUID.randomUUID().toString() : old.getString("id");
                JSONObject row = new JSONObject()
                    .put("id", id).put("end", end).put("title", name).put("done", false)
                    .put("slot", "day").put("topic", old != null ? old.optString("topic", "专注") : "专注")
                    .put("focused", old != null && old.optBoolean("focused"))
                    .put("note", old != null ? old.optString("note", "") : "")
                    .put("leads", leadsOut)
                    .put("subtasks", subsOut)
                    .put("focusMins", selMins[0])
                    .put("isHabit", isHabit[0])
                    .put("habitGoalMins", isHabit[0] ? habitGoal[0] : 0)
                    .put("scene", selScene[0])
                    .put("hasDeadline", hasRem[0])
                    .put("setId", selSetId[0])
                    .put("createdAt", old != null ? old.optLong("createdAt", System.currentTimeMillis()) : System.currentTimeMillis())
                    .put("sortOrder", old != null ? old.optInt("sortOrder", 0) : 0);
                if (old != null) Alarms.plan(this, old, true);
                if (hasRem[0]) Alarms.plan(this, row, false);
                if (!Alarms.db(this).edit().putString(id, row.toString()).commit()) throw new Exception("保存失败");
                GrowWidget.refreshAll(this);
                dialog.dismiss();
                home();
            } catch (Exception err) { note(err.getMessage()); }
        });
        saveBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f));
        CraftViews.attachPressScale(saveBtn);

        trackDialog(dialog);
        dialog.show();
    }

    // ---- Experience Journal & Local Photos ----
    void showExpDialogForTask(JSONObject t) {
        try {
            JSONObject draft = new JSONObject()
                .put("id", "")
                .put("date", Store.todayDate())
                .put("range", Store.formatRange(Math.max(10, t.optInt("focusMins", 25))))
                .put("topic", t.optString("topic", "行动"))
                .put("mood", "笃定")
                .put("title", "完成了「" + t.optString("title") + "」")
                .put("body", "")
                .put("fromTask", t.optString("title"));
            showExpDialog(draft);
        } catch (Exception ignored) { showExpDialog(null); }
    }

    void pickPhoto(int reqCode) {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
            startActivityForResult(i, reqCode);
        } catch (Exception e) { note("无法打开系统相册"); }
    }

    void pickLocalMusic() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("audio/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i, REQ_PICK_MUSIC);
        } catch (Exception e) { note("无法打开系统音频选择器"); }
    }

    void showPhotoLightbox(String fileName) {
        if (isFinishing() || isDestroyed()) return;
        Bitmap bmp = Store.loadPhoto(this, fileName, 1280);
        if (bmp == null) { note("图片文件不存在"); return; }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(12), dp(12), dp(14));
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(bmp);
        iv.setAdjustViewBounds(true);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setBackground(round(0xFF141816, 0, 16));
        iv.setClipToOutline(true);
        box.addView(iv, vParams(0, 12));
        final AlertDialog d = CraftViews.createGlassSheet(this, th, liquidGlass, box, false, false);
        Button close = styledButton(box, "关闭预览", RECESSED, SUB, 0, 14, 14, 10, v -> d.dismiss());
        close.setLayoutParams(vParams(0, 0));
        d.setOnDismissListener(dlg -> bmp.recycle());
        trackDialog(d);
        d.show();
    }

    void addPhotoThumbStrip(ViewGroup parent, ArrayList<String> names, boolean removable, Runnable onRemoved) {
        if (names == null || names.isEmpty()) return;
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        hsv.addView(row);
        parent.addView(hsv, vParams(8, 4));
        for (final String fn : new ArrayList<>(names)) {
            FrameLayout tile = new FrameLayout(this);
            tile.setBackground(round(RECESSED, HAIRLINE, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(64), dp(64));
            lp.setMargins(0, 0, dp(8), 0);
            row.addView(tile, lp);

            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Bitmap thumb = Store.loadPhoto(this, fn, 160);
            if (thumb != null) iv.setImageBitmap(thumb);
            iv.setOnClickListener(v -> showPhotoLightbox(fn));
            tile.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            if (removable) {
                TextView rm = new TextView(this);
                rm.setText("×"); rm.setTextSize(11); rm.setTextColor(Color.WHITE); rm.setGravity(Gravity.CENTER);
                rm.setBackground(round(0xAA000000, 0, 9));
                FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.TOP | Gravity.END);
                rlp.setMargins(0, dp(2), dp(2), 0);
                rm.setOnClickListener(v -> { names.remove(fn); if (onRemoved != null) onRemoved.run(); });
                tile.addView(rm, rlp);
            }
        }
    }

    void showExpDialog(JSONObject old) {
        if (isFinishing() || isDestroyed()) return;
        boolean isRealEdit = old != null && !old.optString("id").isEmpty();
        ScrollView sv = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(18));
        sv.addView(form);

        text(form, isRealEdit ? "阅读 / 编辑手记" : "写一条经历手记", 17.5f, INK, true).setPadding(0, 0, 0, dp(10));

        final String[] selTopic = {old != null ? old.optString("topic", "觉察") : "觉察"};
        final String[] selMood = {old != null ? old.optString("mood", "平和") : "平和"};

        text(form, "日期与时间段", 13, SUB, true);
        LinearLayout dtRow = new LinearLayout(this);
        dtRow.setOrientation(LinearLayout.HORIZONTAL);
        form.addView(dtRow, vParams(6, 10));

        EditText etDate = new EditText(this);
        etDate.setSingleLine(true); etDate.setTextColor(INK);
        etDate.setText(old != null ? old.optString("date", Store.todayDate()) : Store.todayDate());
        etDate.setBackground(round(RECESSED, HAIRLINE, 10));
        etDate.setPadding(dp(10), dp(9), dp(10), dp(9));
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        dLp.setMargins(0, 0, dp(8), 0);
        dtRow.addView(etDate, dLp);

        EditText etRange = new EditText(this);
        etRange.setSingleLine(true); etRange.setTextColor(INK);
        etRange.setText(old != null ? old.optString("range", Store.formatRange(30)) : Store.formatRange(30));
        etRange.setBackground(round(RECESSED, HAIRLINE, 10));
        etRange.setPadding(dp(10), dp(9), dp(10), dp(9));
        dtRow.addView(etRange, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        text(form, "主题与心境", 13, SUB, true);
        HorizontalScrollView tScroll = new HorizontalScrollView(this);
        tScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout tRow = new LinearLayout(this);
        tRow.setOrientation(LinearLayout.HORIZONTAL);
        tScroll.addView(tRow);
        form.addView(tScroll, vParams(6, 8));
        final Button[] tBtns = new Button[TOPICS.length];
        Runnable syncT = () -> {
            for (int i = 0; i < TOPICS.length; i++) {
                boolean on = TOPICS[i].equals(selTopic[0]);
                tBtns[i].setTextColor(on ? ON_ACCENT : SUB);
                tBtns[i].setBackground(ripple(on ? ACCENT : RECESSED, 0, 9, 0x1A000000));
            }
        };
        for (int i = 0; i < TOPICS.length; i++) {
            final int idx = i;
            tBtns[i] = styledButton(tRow, "#" + TOPICS[i], RECESSED, SUB, 0, 9, 10, 5, v -> { selTopic[0] = TOPICS[idx]; syncT.run(); });
            tBtns[i].setTextSize(12);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(6), 0);
            tBtns[i].setLayoutParams(lp);
        }
        syncT.run();

        LinearLayout moodRow = new LinearLayout(this);
        moodRow.setOrientation(LinearLayout.HORIZONTAL);
        form.addView(moodRow, vParams(0, 10));
        final Button[] mBtns = new Button[MOODS.length];
        Runnable syncM = () -> {
            for (int i = 0; i < MOODS.length; i++) {
                boolean on = MOODS[i].equals(selMood[0]);
                mBtns[i].setTextColor(on ? ACCENT : SUB);
                mBtns[i].setBackground(ripple(on ? ACCENT_SOFT : RECESSED, 0, 9, 0x1A000000));
            }
        };
        for (int i = 0; i < MOODS.length; i++) {
            final int idx = i;
            mBtns[i] = styledButton(moodRow, MOODS[i], RECESSED, SUB, 0, 9, 12, 5, v -> { selMood[0] = MOODS[idx]; syncM.run(); });
            mBtns[i].setTextSize(11.5f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(6), 0);
            mBtns[i].setLayoutParams(lp);
        }
        syncM.run();

        text(form, "标题（可选）", 13, SUB, true);
        EditText etTitle = new EditText(this);
        etTitle.setSingleLine(true); etTitle.setTextColor(INK); etTitle.setHintTextColor(MUTED);
        etTitle.setHint("留空将自动取正文首句");
        etTitle.setText(old != null ? old.optString("title") : "");
        etTitle.setBackground(round(RECESSED, HAIRLINE, 10));
        etTitle.setPadding(dp(12), dp(10), dp(12), dp(10));
        form.addView(etTitle, vParams(6, 10));

        text(form, "内容与心得", 13, SUB, true);
        EditText etBody = new EditText(this);
        etBody.setMinLines(4); etBody.setTextColor(INK); etBody.setHintTextColor(MUTED);
        etBody.setGravity(Gravity.TOP | Gravity.START);
        etBody.setHint("记录这一段专注与内心的微小变化…");
        etBody.setText(old != null ? old.optString("body") : "");
        etBody.setBackground(round(RECESSED, HAIRLINE, 10));
        etBody.setPadding(dp(12), dp(10), dp(12), dp(10));
        form.addView(etBody, vParams(6, 10));

        LinearLayout phHead = new LinearLayout(this);
        phHead.setOrientation(LinearLayout.HORIZONTAL);
        phHead.setGravity(Gravity.CENTER_VERTICAL);
        form.addView(phHead, vParams(0, 4));
        TextView phLbl = text(phHead, "本地照片附件", 13, SUB, true);
        phLbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button addPhBtn = styledButton(phHead, "＋ 添加照片", ACCENT_SOFT, ACCENT, 0, 9, 10, 5, v -> pickPhoto(REQ_PICK_EXP_PHOTO));
        addPhBtn.setTextSize(11.5f);

        LinearLayout phBox = new LinearLayout(this);
        phBox.setOrientation(LinearLayout.VERTICAL);
        form.addView(phBox, vParams(0, 10));

        dlgPhotos = new ArrayList<>();
        if (old != null && old.optJSONArray("photos") != null) {
            JSONArray a = old.optJSONArray("photos");
            for (int i = 0; i < a.length(); i++) {
                String fn = a.optString(i);
                if (!fn.isEmpty()) dlgPhotos.add(fn);
            }
        }
        dlgPhotoRefresh = () -> {
            phBox.removeAllViews();
            addPhotoThumbStrip(phBox, dlgPhotos, true, () -> { if (dlgPhotoRefresh != null) dlgPhotoRefresh.run(); });
        };
        dlgPhotoRefresh.run();

        LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        form.addView(acts, vParams(6, 2));

        final AlertDialog dialog = CraftViews.createGlassSheet(this, th, liquidGlass, sv, true, true);
        dialog.setOnDismissListener(d -> { dlgPhotos = null; dlgPhotoRefresh = null; });

        if (isRealEdit) {
            Button delBtn = styledButton(acts, "删除", URGENT_BG, URGENT, 0, 14, 12, 10, v -> {
                Store.deleteExperience(this, old.optString("id"));
                Store.cleanupUnusedPhotos(this);
                dialog.dismiss();
                note("已删除经历手记");
                home();
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.setMargins(0, 0, dp(8), 0);
            delBtn.setLayoutParams(dlp);
        }

        Button cancelBtn = styledButton(acts, "取消", RECESSED, SUB, 0, 14, 14, 10, v -> dialog.dismiss());
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.setMargins(0, 0, dp(8), 0);
        cancelBtn.setLayoutParams(cLp);

        Button saveBtn = styledButton(acts, "保存手记", ACCENT, ON_ACCENT, 0, 14, 14, 10, v -> {
            String bd = etBody.getText().toString().trim();
            if (bd.isEmpty() && (dlgPhotos == null || dlgPhotos.isEmpty())) { note("请先写下一句内容或附一张照片"); return; }
            if (bd.isEmpty()) bd = "留下一帧此刻画面";
            String tt = etTitle.getText().toString().trim();
            if (tt.isEmpty()) tt = bd.length() > 24 ? bd.substring(0, 24) + "…" : bd;
            try {
                JSONArray phOut = new JSONArray();
                if (dlgPhotos != null) for (String p : dlgPhotos) phOut.put(p);
                JSONObject exp = new JSONObject()
                    .put("id", isRealEdit ? old.optString("id") : UUID.randomUUID().toString())
                    .put("createdAt", isRealEdit ? old.optLong("createdAt", System.currentTimeMillis()) : System.currentTimeMillis())
                    .put("date", etDate.getText().toString().trim().isEmpty() ? Store.todayDate() : etDate.getText().toString().trim())
                    .put("range", etRange.getText().toString().trim().isEmpty() ? Store.formatRange(30) : etRange.getText().toString().trim())
                    .put("topic", selTopic[0]).put("mood", selMood[0])
                    .put("title", tt).put("body", bd)
                    .put("fromTask", old != null ? old.optString("fromTask", "") : "")
                    .put("photos", phOut);
                Store.saveExperience(this, exp);
                Store.cleanupUnusedPhotos(this);
                dialog.dismiss();
                note("已保存经历手记");
                home();
            } catch (JSONException e) { note("保存失败"); }
        });
        saveBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        CraftViews.attachPressScale(saveBtn);

        trackDialog(dialog);
        dialog.show();
    }

    // ---- Backup & Permissions ----
    void showBackupMenu() {
        if (isFinishing() || isDestroyed()) return;
        String[] opts = {"导出完整备份（JSON，兼容 Windows 端）", "从备份文件导入（先预览、不覆盖现有数据）"};
        AlertDialog d = CraftViews.createGlassMenu(this, th, liquidGlass, "本地备份与跨端恢复", opts, -1, which -> {
            if (which == 0) startExportBackup();
            else startImportBackup();
        });
        trackDialog(d);
        d.show();
    }

    void startExportBackup() {
        try {
            String fn = "grow-personal-backup-" + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()) + ".json";
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json").putExtra(Intent.EXTRA_TITLE, fn);
            startActivityForResult(i, REQ_EXPORT_BACKUP);
        } catch (Exception e) { note("无法打开系统文件保存器"); }
    }

    void startImportBackup() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            startActivityForResult(i, REQ_IMPORT_BACKUP);
        } catch (Exception e) { note("无法打开系统文件选择器"); }
    }

    @Override protected void onActivityResult(int reqCode, int resCode, Intent data) {
        super.onActivityResult(reqCode, resCode, data);
        if (resCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (reqCode == REQ_EXPORT_BACKUP) {
            try {
                String json = Store.buildBackupJson(this);
                try (java.io.OutputStream os = getContentResolver().openOutputStream(uri)) {
                    if (os == null) throw new Exception("无法写入目标文件");
                    os.write(json.getBytes("UTF-8"));
                }
                note("备份已成功导出");
            } catch (Exception e) { note("导出失败：" + e.getMessage()); }
            return;
        }
        if (reqCode == REQ_IMPORT_BACKUP) {
            try {
                java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                try (java.io.InputStream is = getContentResolver().openInputStream(uri)) {
                    if (is == null) throw new Exception("无法读取所选文件");
                    byte[] buf = new byte[8192]; int n;
                    while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
                }
                final Store.BackupPlan plan = Store.inspectBackupJson(this, bos.toString("UTF-8"));
                LinearLayout pBox = new LinearLayout(this);
                pBox.setOrientation(LinearLayout.VERTICAL);
                pBox.setPadding(dp(20), dp(10), dp(20), dp(18));
                text(pBox, "导入前预览", 17, INK, true);
                text(pBox, plan.summary, 13.5f, SUB, false).setPadding(0, dp(8), 0, dp(16));
                LinearLayout pActs = new LinearLayout(this);
                pActs.setOrientation(LinearLayout.HORIZONTAL);
                pBox.addView(pActs);
                final AlertDialog d = CraftViews.createGlassSheet(this, th, liquidGlass, pBox, true, true);
                Button cBtn = styledButton(pActs, "取消", RECESSED, SUB, 0, 14, 14, 10, v -> d.dismiss());
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                cLp.setMargins(0, 0, dp(10), 0);
                cBtn.setLayoutParams(cLp);
                Button okBtn = styledButton(pActs, "确认导入", ACCENT, ON_ACCENT, 0, 14, 14, 10, v -> {
                    int remCnt = Store.commitBackupImport(this, plan);
                    d.dismiss();
                    note("导入完成：任务 +" + plan.newTasks.size() + " · 专注 +" + plan.newSessions.size() + " · 提醒 " + remCnt + " 次");
                    home();
                });
                okBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
                trackDialog(d);
                d.show();
            } catch (Exception e) { note(e.getMessage()); }
            return;
        }
        if (reqCode == REQ_PICK_MUSIC) {
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) {}
            String name = AmbientAudio.queryDisplayName(this, uri);
            Store.setCustomMusic(this, uri.toString(), name);
            Store.setAmbientSound(this, "custom");
            note("已导入本地专注音乐：" + name);
            home();
            return;
        }
        if (reqCode == REQ_PICK_EXP_PHOTO && dlgPhotos != null) {
            String saved = Store.importPhoto(this, uri);
            if (saved != null) {
                dlgPhotos.add(saved);
                if (dlgPhotoRefresh != null) dlgPhotoRefresh.run();
                note("已附入本地照片");
            } else note("读取照片失败");
        }
    }

    boolean notifyOn() {
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm == null) return false;
            NotificationChannel ch = nm.getNotificationChannel(Alarms.CHANNEL);
            return nm.areNotificationsEnabled() && (ch == null || ch.getImportance() != NotificationManager.IMPORTANCE_NONE);
        } catch (Exception e) { return false; }
    }

    void askNotify() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        } else openNotifySettings();
    }

    void openNotifySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                .putExtra(Settings.EXTRA_CHANNEL_ID, Alarms.CHANNEL));
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())); }
            catch (Exception e2) { note("请在系统设置中开启应用通知权限"); }
        }
    }

    void openExactSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())));
        } catch (Exception e) { note("请在系统设置中允许闹钟和提醒"); }
    }

    void report(int missing) {
        SharedPreferences state = getSharedPreferences("state", 0);
        boolean exact = Alarms.exact(this), was = state.getBoolean("exact", exact);
        state.edit().putBoolean("exact", exact).apply();
        String msg = null;
        if (was && !exact) msg = "「闹钟和提醒」权限已关闭，系统已清除原先登记的准点提醒。未到期的提醒已改用可能延迟的方式重新登记。";
        else if (missing > 0) msg = "有 " + missing + " 个未到期提醒不在系统中，已自动重新登记。";
        if (msg != null && !isFinishing() && !isDestroyed()) {
            LinearLayout rBox = new LinearLayout(this);
            rBox.setOrientation(LinearLayout.VERTICAL);
            rBox.setPadding(dp(20), dp(12), dp(20), dp(18));
            text(rBox, "提醒已恢复", 17, INK, true);
            text(rBox, msg, 13.5f, SUB, false).setPadding(0, dp(8), 0, dp(16));
            final AlertDialog d = CraftViews.createGlassSheet(this, th, liquidGlass, rBox, true, true);
            Button ok = styledButton(rBox, "知道了", ACCENT, ON_ACCENT, 0, 14, 14, 10, v -> d.dismiss());
            ok.setLayoutParams(vParams(0, 0));
            trackDialog(d);
            d.show();
        }
    }

    void moveTaskOrder(JSONObject target, int delta) {
        try {
            ArrayList<JSONObject> active = new ArrayList<>();
            for (JSONObject r : loadAllTasks()) {
                if (!r.optBoolean("done")) active.add(r);
            }
            String tid = target.optString("id");
            int idx = -1;
            for (int i = 0; i < active.size(); i++) {
                if (tid.equals(active.get(i).optString("id"))) { idx = i; break; }
            }
            if (idx < 0) return;
            int nextIdx = Math.max(0, Math.min(active.size() - 1, idx + delta));
            if (nextIdx == idx) { note(delta < 0 ? "已在最顶部" : "已在最底部"); return; }
            JSONObject moved = active.remove(idx);
            active.add(nextIdx, moved);
            SharedPreferences.Editor ed = Alarms.db(this).edit();
            for (int i = 0; i < active.size(); i++) {
                JSONObject item = active.get(i);
                item.put("sortOrder", i);
                ed.putString(item.getString("id"), item.toString());
            }
            ed.commit();
            home();
        } catch (Exception e) { note(e.getMessage()); }
    }

    @Override public void onBackPressed() {
        if (!showingCrashReport) {
            if (filterSetId != null && !filterSetId.isEmpty()) {
                filterSetId = "";
                home();
                return;
            }
            if (tab == 0 && todoFilter != 0) {
                todoFilter = 0;
                home();
                return;
            }
            if (tab != 0) {
                tab = 0;
                home();
                return;
            }
        }
        super.onBackPressed();
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] results) {
        super.onRequestPermissionsResult(r, p, results);
        if (!showingCrashReport) home();
    }
}
