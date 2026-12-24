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
import java.io.IOException;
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
    static final String[] MOODS = {"平和", "笃定", "轻盈", "欣喜", "疲惫", "低落", "不安"};
    static final int REQ_PICK_EXP_PHOTO = 102;
    static final int REQ_EXPORT_BACKUP = 103;
    static final int REQ_IMPORT_BACKUP = 104;
    static final int REQ_IMPORT_CSV = 105;
    static final int REQ_PICK_MUSIC = 106;
    static volatile boolean crashHandlerInstalled = false;

    // App State
    boolean showingCrashReport = false;
    LinearLayout page;
    int tab = 0; // Keep legacy tab IDs for shortcuts and startup preferences.
    int todoFilter = 0;
    String previewDay = "";
    String deckTaskId = "";
    String shownLead = "";
    int deckIndex;
    int returnScroll = -1;
    boolean singleTaskMode() {
        return returnScroll >= 0 || Store.settingsDb(this).getBoolean("singleTaskMode", false);
    }

    void inspectTask(JSONObject task) {
        returnScroll = activeScroll.getScrollY();
        deckTaskId = task.optString("id");
        activeScroll.scrollTo(0, 0);
        home();
    }

    void leaveTask() {
        int y = returnScroll;
        returnScroll = -1;
        home();
        activeScroll.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                activeScroll.getViewTreeObserver().removeOnPreDrawListener(this);
                if (tab == 0 && returnScroll < 0) activeScroll.scrollTo(0, y);
                return true;
            }
        });
    }
    int setsSubTab = 0; // 0=待办集, 1=待领池
    int statsRangeMode = 0; // 0=日, 1=周, 2=月
    boolean journalCalendar, journalSearch, journalSessions;
    int journalLimit = 12;
    int calMonthOffset = 0;
    String calSelectedDate = "";
    String filterSetId = "";
    String journalTopic = "全部";
    String journalQuery = "";
    String bgStyle = "aurora";
    float fontScale = 1.0f;
    boolean liquidGlass = true;
    boolean predictiveBack = true;
    FocusAudio soundPreview;

    void stopSoundPreview() {
        if (soundPreview != null) soundPreview.stop();
        soundPreview = null;
    }

    void previewSound(String key) {
        if (soundPreview == null) {
            soundPreview = new FocusAudio(this, () -> {
                soundPreview = null;
                if (!isFinishing() && !isDestroyed()) home();
            });
        }
        soundPreview.play(key);
    }

    ArrayList<String> dlgPhotos = null;
    Runnable dlgPhotoRefresh = null;
    JSONObject justCompleted = null;
    String lastStepTask = "", lastStepSnapshot = "";
    int lastStepIndex = -1;

    ScrollView activeScroll = null;
    int lastScrollTab = 0;
    boolean queueChanged;
    FrameLayout shell;
    FrameLayout dockWrap;
    LinearLayout bottomStack;
    LinearLayout completion;
    String followingTask = "";
    LinearLayout dockRow;
    View dockPill;
    private static final int[] DOCK_TABS = {0, 2, 7, 6};
    private static final String[] DOCK_LABELS = {"今日", "专注", "复盘", "对照/我的"};
    final LinearLayout[] dockItems = new LinearLayout[DOCK_TABS.length];

    final TextView[] dockLabelsView = new TextView[DOCK_TABS.length];
    View scrim;
    TextView glassToast;
    int topSysInset = 0;
    Object backCallback;
    boolean backRegistered = false;
    String shellStyle = "", quickNote = "";
    Dialog activeDialog = null;
    final LinkedHashSet<Dialog> openDialogs = new LinkedHashSet<>();

    void registerDialog(Dialog d) {
        if (d == null) return;
        Iterator<Dialog> it = openDialogs.iterator();
        while (it.hasNext()) {
            Dialog existing = it.next();
            if (existing == null || !existing.isShowing()) it.remove();
        }
        openDialogs.add(d);
    }

    private final Runnable hideToastTask = () -> {
        if (glassToast != null) {
            glassToast.animate().alpha(0f).translationY(-dp(14)).setDuration(180)
                .setInterpolator(CraftViews.CALM_EASE)
                .withEndAction(() -> { if (glassToast != null) glassToast.setVisibility(View.GONE); })
                .start();
        }
    };

    static String time(long ms) { return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(ms)); }
    static String shortTime(long ms) { return new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date(ms)); }
    static String clockOnly(long ms) { return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(ms)); }
    static String fmtMMSS(int sec) { return String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60); }
    int dp(float n) { return CraftViews.dp(this, n); }
    void note(String s) {
        if (s == null || s.trim().isEmpty()) s = "操作未完成";
        if (shell == null || showingCrashReport || isFinishing() || isDestroyed()) {
            Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
            return;
        }
        if (glassToast == null) {
            glassToast = new TextView(this);
            glassToast.setGravity(Gravity.CENTER);
            glassToast.setIncludeFontPadding(false);
            glassToast.setTypeface(Typeface.DEFAULT_BOLD);
            glassToast.setMaxLines(2);
            glassToast.setEllipsize(TextUtils.TruncateAt.END);
            glassToast.setClickable(false);
            glassToast.setFocusable(false);
            glassToast.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            FrameLayout.LayoutParams tLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            tLp.setMargins(dp(24), topSysInset + dp(14), dp(24), 0);
            shell.addView(glassToast, tLp);
        }
        FrameLayout.LayoutParams tLp = (FrameLayout.LayoutParams) glassToast.getLayoutParams();
        tLp.topMargin = topSysInset + dp(14);
        glassToast.setLayoutParams(tLp);
        glassToast.setText("✦  " + s);
        glassToast.setTextSize(13f * fontScale);
        glassToast.setTextColor(INK);
        glassToast.setBackground(CraftViews.dockGlassBg(this, th, liquidGlass, 22));
        glassToast.setPadding(dp(18), dp(10), dp(18), dp(10));
        CraftViews.applyTintedShadow(glassToast, th, 10);
        glassToast.bringToFront();

        dateHandler.removeCallbacks(hideToastTask);
        glassToast.animate().cancel();
        glassToast.setVisibility(View.VISIBLE);
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            glassToast.setAlpha(0f);
            glassToast.setTranslationY(-dp(14));
            glassToast.animate().alpha(1f).translationY(0f).setDuration(190)
                .setInterpolator(CraftViews.CALM_EASE).start();
        } else {
            glassToast.setAlpha(1f);
            glassToast.setTranslationY(0f);
        }
        dateHandler.postDelayed(hideToastTask, 2300);
    }

    void trackDialog(Dialog d) {
        if (activeDialog != null && activeDialog.isShowing()) {
            try { activeDialog.dismiss(); } catch (Throwable ignored) {}
        }
        activeDialog = d;
        registerDialog(d);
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
        TextView v = text(s, sp, color, bold);
        parent.addView(v);
        return v;
    }

    TextView text(String s, float sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(sp * fontScale);
        v.setTextColor(color);
        v.setIncludeFontPadding(false);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    Button styledButton(String s, int bg, int fg, int stroke, int radiusDp, float textSp, boolean bold) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(fg);
        b.setTextSize(textSp * fontScale);
        if (bold) b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setIncludeFontPadding(false);
        b.setGravity(Gravity.CENTER);
        b.setBackground(ripple(bg, stroke, radiusDp, 0x1A000000));
        b.setStateListAnimator(null);
        b.setMinHeight(0); b.setMinimumHeight(0);
        b.setMinWidth(0); b.setMinimumWidth(0);
        return b;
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
            ACCENT_SOFT = CraftViews.blend(ELEVATED, customAcc, th.dark ? 0.22f : 0.12f);
            ACCENT = th.readableAccent(customAcc, ACCENT_SOFT);
            ON_ACCENT = th.onAccent;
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
            } else {
                View decor = w.getDecorView();
                int mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                int current = decor.getSystemUiVisibility();
                decor.setSystemUiVisibility(th.dark ? current & ~mask : current | mask);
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
            shell = null;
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
            tab = Math.max(0, Math.min(7, Store.getStartupTab(this)));
            loadThemeColors(Store.getThemeKey(this), false);
            Store.ensureStarterTasks(this);
            Alarms.channel(this);
            if(AssistReceiver.enabled(this))AssistReceiver.schedule(this);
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
            if (page != null) page.post(this::captureTask);
        }
    }

    private final android.os.Handler dateHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable nextDay = () -> {
        if (!showingCrashReport && (tab == 0 || tab == 2 || tab == 7 || tab == 5 || tab == 6 || tab == 8)) home();
        scheduleDayChange();
    };

    private void scheduleDayChange() {
        dateHandler.removeCallbacks(nextDay);
        java.util.Calendar next = java.util.Calendar.getInstance();
        next.add(java.util.Calendar.DATE, 1);
        next.set(java.util.Calendar.HOUR_OF_DAY, 0);
        next.set(java.util.Calendar.MINUTE, 0);
        next.set(java.util.Calendar.SECOND, 0);
        next.set(java.util.Calendar.MILLISECOND, 0);
        dateHandler.postDelayed(nextDay, Math.max(1000L, next.getTimeInMillis() - System.currentTimeMillis()));
    }

    @Override public void onResume() {
        super.onResume();
        if (showingCrashReport) return;
        scheduleDayChange();
        int missing = 0;
        try { missing = Alarms.restore(this); } catch (Throwable ignored) {}
        Intent in = getIntent();
        if (in != null && in.getBooleanExtra("openUsage",false)) {
            in.removeExtra("openUsage");
            tab = 5;
            calSelectedDate = filterSetId = "";
        }
        home();
        GrowWidget.refreshAll(this);
        if (in != null && in.getBooleanExtra("openNewTask", false)) {
            in.removeExtra("openNewTask");
            if (page != null) page.post(this::captureTask);
        }
        AssistPanel.accept(this,in);
        AssistReceiver.kick(this);
        try { report(missing); } catch (Throwable ignored) {}
    }

    @Override protected void onPause() {
        if (flushDraft != null) flushDraft.run();
        stopSoundPreview();
        dateHandler.removeCallbacks(nextDay);
        super.onPause();
    }

    android.speech.SpeechRecognizer recorder;
    @Override protected void onDestroy() {
        if(recorder!=null)recorder.destroy();
        dateHandler.removeCallbacks(hideToastTask);
        if (Build.VERSION.SDK_INT >= 34 && backRegistered && backCallback != null) {
            try {
                getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    (android.window.OnBackInvokedCallback) backCallback);
            } catch (Throwable ignored) {}
            backRegistered = false;
        }
        stopSoundPreview();
        if (activeDialog != null && activeDialog.isShowing()) {
            try { activeDialog.dismiss(); } catch (Throwable ignored) {}
        }
        activeDialog = null;
        for (Dialog dlg : new ArrayList<>(openDialogs)) {
            if (dlg != null && dlg.isShowing()) {
                try { dlg.dismiss(); } catch (Throwable ignored) {}
            }
        }
        openDialogs.clear();
        super.onDestroy();
    }

    // ---- Launch Full-Screen Immersive Focus ----
    void launchFocus(JSONObject t, int sceneIdx) {
        Intent i = new Intent(this, FocusActivity.class)
            .putExtra("filter", todoFilter)
            .putExtra("set", filterSetId)
            .putExtra("taskId", t.optString("id"))
            .putExtra("taskTitle", t.optString("title"))
            .putExtra("taskTopic", t.optString("topic", "专注"))
            .putExtra("focusMins", Math.max(1, t.optInt("focusMins", Store.getDefaultFocusMins(this))))
            .putExtra("scene", sceneIdx);
        startActivity(i);
    }

    void launchQuickFocus() {
        Intent i = new Intent(this, FocusActivity.class)
            .putExtra("filter", todoFilter)
            .putExtra("set", filterSetId)
            .putExtra("taskId", "quick_focus")
            .putExtra("taskTitle", "此刻自由专注")
            .putExtra("taskTopic", "专注")
            .putExtra("focusMins", Math.max(1, Store.getDefaultFocusMins(this)))
            .putExtra("scene", Math.abs((int) (System.currentTimeMillis() / 3600000L)) % Themes.SCENES.length);
        startActivity(i);
    }

    void home() {
        try { homeInner(); } catch (Throwable t) { showFallbackError("home", t); }
    }

    void homeInner() {
        if (tab != 4) stopSoundPreview();
        if (tab != 0 && tab != 2) returnScroll = -1;
        if (tab != 0) { justCompleted = null; shownLead = ""; }
        int prevTab = lastScrollTab;
        boolean tabChanged = (prevTab != tab);
        lastScrollTab = tab;
        if (shell == null) {
            shell = new FrameLayout(this);
            activeScroll = new ScrollView(this);
            activeScroll.setFillViewport(true);
            activeScroll.setClipToPadding(false);
            page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setFocusableInTouchMode(true);
            page.setPadding(dp(18), dp(12), dp(18), dp(108));
            activeScroll.addView(page, new FrameLayout.LayoutParams(-1, -2));
            shell.addView(activeScroll, new FrameLayout.LayoutParams(-1, -1));
            scrim = new View(this);
            shell.addView(scrim, new FrameLayout.LayoutParams(-1, dp(84), Gravity.BOTTOM));
            bottomStack = new LinearLayout(this);
            bottomStack.setOrientation(LinearLayout.VERTICAL);
            bottomStack.setClipChildren(false);
            completion = new LinearLayout(this);
            completion.setOrientation(LinearLayout.VERTICAL);
            completion.setVisibility(View.GONE);
            bottomStack.addView(completion, vParams(0, 8));
            dockWrap = new FrameLayout(this);
            bottomStack.addView(dockWrap, vParams(0, 0));
            shell.addView(bottomStack);
            bottomStack.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> syncCompletionSpace());
            shellStyle = "";
            setContentView(shell);
        }
        String style = th.key + ":" + ACCENT + ":" + bgStyle + ":" + liquidGlass + ":" + fontScale
            + ":" + Store.getGlassOpacityPct(this) + ":" + Store.dockSummaryLabel(this);
        if (!style.equals(shellStyle)) {
            shellStyle = style;
            updateChrome(shell, activeScroll);
        } else if (tabChanged) {
            syncDockSelection(true);
        }
        if (tabChanged) activeScroll.scrollTo(0, 0);
        completion.removeAllViews();
        completion.setVisibility(View.GONE);
        page.removeAllViews();
        if (dockIndex() == 2) sectionTabs(new int[]{7,3,5,8}, new String[]{"时间轴","手记","用机","统计"});
        if (dockIndex() == 3) sectionTabs(new int[]{6,4,1}, new String[]{"工作对照","我的","待办集"});
        if (tab == 0) TabTodo.renderTodoTab(this);
        else if (tab == 1) TabTodo.renderSetsTab(this);
        else if (tab == 2) TabAnalytics.renderFocusTab(this);
        else if (tab == 8) TabAnalytics.renderStatsTab(this);
        else if (tab == 7) ReviewSurface.overview(this);
        else if (tab == 3) TabAnalytics.renderJournalTab(this);
        else if (tab == 5) PhoneUsage.render(this);
        else if (tab == 6) {
            LinearLayout top = new LinearLayout(this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            page.addView(top,vParams(0,10));
            text(top,"近 7 天对照",21,INK,true).setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            Toolbox.button(this,top);
            int count = ReviewBackup.queue(this).getAll().size();
            if (count > 0) AssistPanel.button(this,page,"待确认建议  ·  "+count+"  ›",()->ReviewSurface.pending(this));
            text(page, WorkAiKit.workAuditSummary(this), 14, SUB, false).setLayoutParams(vParams(8,12));
            styledButton(page,"记录耗神与替代",ACCENT,ON_ACCENT,0,14,10,14,v->WorkAiKit.showWorkAuditSheet(this)).setLayoutParams(vParams(0,8));
            styledButton(page,"预览脱敏对照单",ACCENT_SOFT,ACCENT,0,14,10,14,v->WorkAiKit.showColleaguePreviewSheet(this,Store.loadWorkAudit(this))).setLayoutParams(vParams(0,8));
            WorkAiKit.suggestions(this);
            styledButton(page,"数据导入与备份",RECESSED,INK,0,14,10,14,v->showBackupMenu()).setLayoutParams(vParams(0,8));
        } else TabProfile.renderProfileTab(this);

        queueChanged = false;
        syncCompletionSpace();
        page.animate().cancel();
        page.setAlpha(1f);
        page.setTranslationX(0f);
        page.setScaleX(1f);
        page.setScaleY(1f);
        page.setTranslationY(0f);
        if (tabChanged && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            if (groupFor(prevTab) == dockIndex()) {
                CraftViews.reveal(page, dp(12));
            } else {
                page.setTranslationX(dp(24) * (dockIndex() > groupFor(prevTab) ? 1 : -1));
                page.animate().translationX(0f).setDuration(230)
                    .setInterpolator(CraftViews.CALM_EASE).start();
            }
        }
        syncBackCallback();
    }

    private void syncCompletionSpace() {
        boolean shown = completion.getVisibility() == View.VISIBLE && bottomStack.getVisibility() == View.VISIBLE;
        boolean reserveDock = shown || (tab == 3 && bottomStack.getVisibility() == View.VISIBLE);
        int height = reserveDock ? bottomStack.getHeight() + dp(14) : 0;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) activeScroll.getLayoutParams();
        if (lp.bottomMargin != height) {
            lp.bottomMargin = height;
            activeScroll.setLayoutParams(lp);
        }
        int bottom = dp(reserveDock ? 12 : 108);
        if (page.getPaddingBottom() != bottom) page.setPadding(dp(18), dp(12), dp(18), bottom);
    }

    private Drawable createDockActivePill() {
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(dp(26));
        pill.setColor(ACCENT_SOFT);
        pill.setStroke(dp(1), CraftViews.withAlpha(ACCENT, th.dark ? 72 : 36));
        return pill;
    }

    static int groupFor(int pageId) {
        switch (pageId) {
            case 2: return 1;
            case 3: case 5: case 7: case 8: return 2;
            case 1: case 4: case 6: return 3;
            default: return 0;
        }
    }

    private int dockIndex() { return groupFor(tab); }

    void goToPage(int target) {
        if (target == tab) {
            if (activeScroll != null) activeScroll.smoothScrollTo(0,0);
            return;
        }
        if(target!=2 && !(tab==2 && target==0)) filterSetId = "";
        justCompleted = null;
        if (target == 1) setsSubTab = 0;
        tab = target;
        home();
    }

    private void sectionTabs(int[] ids, String[] names) {
        LinearLayout row = new LinearLayout(this);
        row.setBackground(round(RECESSED,0,16));
        row.setPadding(dp(3),dp(3),dp(3),dp(3));
        page.addView(row,vParams(0,12));
        for (int i=0; i<ids.length; i++) {
            int id=ids[i];
            boolean selected = tab == id;
            Button button = styledButton(row,names[i],selected?ELEVATED:Color.TRANSPARENT,
                    selected?ACCENT:SUB,0,13,2,7,v->goToPage(id));
            button.setMinimumHeight(dp(44));
            button.setSelected(selected);
            button.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        }
    }

    private void syncDockSelection(boolean animate) {
        if (dockRow == null) return;
        for (int i = 0; i < dockItems.length; i++) {
            boolean on = (dockIndex() == i);
            if (dockItems[i] != null) dockItems[i].setSelected(on);

            if (dockLabelsView[i] != null) {
                dockLabelsView[i].setTextColor(on ? ACCENT : MUTED);
                dockLabelsView[i].setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            }
        }
        if (dockPill != null && dockItems[dockIndex()] != null) {
            final LinearLayout target = dockItems[dockIndex()];
            Runnable placePill = () -> {
                if (dockPill == null || target != dockItems[dockIndex()] || target.getWidth() <= 0) return;
                FrameLayout.LayoutParams pLp = (FrameLayout.LayoutParams) dockPill.getLayoutParams();
                if (pLp.width != target.getWidth() || pLp.height != target.getHeight()) {
                    pLp.width = target.getWidth();
                    pLp.height = target.getHeight();
                    dockPill.setLayoutParams(pLp);
                }
                dockPill.setVisibility(View.VISIBLE);
                if (animate && android.animation.ValueAnimator.areAnimatorsEnabled()) {
                    dockPill.animate().translationX(target.getLeft()).setDuration(250)
                        .setInterpolator(CraftViews.CALM_EASE).start();
                } else {
                    dockPill.animate().cancel();
                    dockPill.setTranslationX(target.getLeft());
                }
            };
            if (target.getWidth() > 0) placePill.run();
            else dockRow.post(placePill);
        }
    }

    private void updateChrome(FrameLayout root, ScrollView scroll) {
        root.setBackground(new CraftViews.AuroraBgDrawable(th, "aurora".equals(bgStyle)));
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{CANVAS & 0x00FFFFFF, CraftViews.withAlpha(CANVAS, 225), CANVAS}));
        dockWrap.removeAllViews();
        dockWrap.setBackground(CraftViews.dockGlassBg(this, th, liquidGlass, 31));
        CraftViews.applyTintedShadow(dockWrap, th, 12);
        dockWrap.setPadding(dp(6), dp(5), dp(6), dp(5));

        FrameLayout.LayoutParams dockLp = new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        dockLp.setMargins(dp(12),0,dp(12),dp(10));
        bottomStack.setLayoutParams(dockLp);
        dockPill=new View(this);
        dockPill.setBackground(createDockActivePill());
        dockPill.setVisibility(View.INVISIBLE);
        dockWrap.addView(dockPill,new FrameLayout.LayoutParams(0,0,Gravity.START|Gravity.CENTER_VERTICAL));
        dockRow=new LinearLayout(this);
        dockRow.setGravity(Gravity.CENTER_VERTICAL);
        dockWrap.addView(dockRow,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER_VERTICAL));
        String[] labels=DOCK_LABELS;
        for(int i=0;i<labels.length;i++){
            final int idx=i;
            boolean on=dockIndex()==idx;
            LinearLayout item=new LinearLayout(this);
            dockItems[i]=item;
            item.setSelected(on);
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(dp(48));
            TextView label=text(item,labels[i],13,on?ACCENT:MUTED,on);
            label.setContentDescription("底部导航 " + labels[i]);
            dockLabelsView[i]=label;
            label.setGravity(Gravity.CENTER);
            item.setOnClickListener(v->goToPage(DOCK_TABS[idx]));
            item.setOnLongClickListener(v->{
                if (idx==0) AssistPanel.quickVoice(this);
                else Toolbox.open(this);
                return true;
            });
            dockRow.addView(item,new LinearLayout.LayoutParams(0,-2,idx==3?1.45f:1f));
        }
        if (dockPill != null) {
            dockRow.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (dockPill != null && dockItems[dockIndex()] != null && dockItems[dockIndex()].getWidth() > 0) {
                    FrameLayout.LayoutParams pLp = (FrameLayout.LayoutParams) dockPill.getLayoutParams();
                    if (pLp.width != dockItems[dockIndex()].getWidth() || pLp.height != dockItems[dockIndex()].getHeight()) {
                        pLp.width = dockItems[dockIndex()].getWidth();
                        pLp.height = dockItems[dockIndex()].getHeight();
                        dockPill.setLayoutParams(pLp);
                        dockPill.setTranslationX(dockItems[dockIndex()].getLeft());
                        dockPill.setVisibility(View.VISIBLE);
                    }
                }
            });
            syncDockSelection(false);
        }

        root.setOnApplyWindowInsetsListener((v, in) -> {
            if (in == null) return null;
            try {
                int l, t, r, b, imeB = 0;
                if (Build.VERSION.SDK_INT >= 30) {
                    Insets sb = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    Insets ime = in.getInsets(WindowInsets.Type.ime());
                    l = sb.left; t = sb.top; r = sb.right; b = sb.bottom;
                    imeB = ime.bottom;
                } else {
                    l = in.getSystemWindowInsetLeft(); t = in.getSystemWindowInsetTop();
                    r = in.getSystemWindowInsetRight(); b = in.getSystemWindowInsetBottom();
                }
                topSysInset = t;
                int padBot = Math.max(b, imeB);
                if (scroll.getPaddingLeft() != l || scroll.getPaddingTop() != t
                        || scroll.getPaddingRight() != r || scroll.getPaddingBottom() != padBot) {
                    scroll.setPadding(l, t, r, padBot);
                }
                bottomStack.setVisibility(imeB > dp(80) ? View.GONE : View.VISIBLE);
                syncCompletionSpace();
                ViewGroup.LayoutParams rawLp = bottomStack.getLayoutParams();
                if (rawLp instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) rawLp;
                    int ml = dp(16) + l, mr = dp(16) + r, mb = dp(14) + b;
                    if (lp.leftMargin != ml || lp.rightMargin != mr || lp.bottomMargin != mb) {
                        lp.setMargins(ml, 0, mr, mb);
                        bottomStack.setLayoutParams(lp);
                    }
                }
            } catch (Throwable ignored) {}
            return in;
        });

        root.requestApplyInsets();
    }

    // ---- Tasks & Reminders ----
    ArrayList<JSONObject> loadAllTasks() {
        return TaskQueue.load(this, true);
    }

    void captureTask() {
        if (isFinishing() || isDestroyed()) return;
        AlertDialog sheet = QuickCapture.sheet(this, th, singleTaskMode() ? deckTaskId : "", filterSetId, todoFilter == TaskQueue.TODAY ? Store.todayDate() : "", () -> {
            if (todoFilter != TaskQueue.TODAY) todoFilter = 0;
            home();
        });
        trackDialog(sheet);
        sheet.show();
    }

    void toggleTaskDone(JSONObject t) {
        try {
            String raw = Alarms.db(this).getString(t.getString("id"), null);
            if (raw == null) { justCompleted = null; home(); return; }
            JSONObject copy = new JSONObject(raw);
            if (copy.optBoolean("done") != t.optBoolean("done")) { justCompleted = null; home(); return; }
            boolean nextDone = !copy.optBoolean("done");
            String nextId = "";
            if (nextDone && tab == 0) {
                String day = Store.todayDate();
                boolean passed = false;
                for (JSONObject item : TaskQueue.load(this, false)) {
                    if (!TaskQueue.matches(item, todoFilter, filterSetId, day)) continue;
                    if (item.optString("id").equals(copy.getString("id"))) { passed = true; continue; }
                    if (nextId.isEmpty() || passed) nextId = item.optString("id");
                    if (passed) break;
                }
            }
            copy.put("done", nextDone).put("completedAt", nextDone ? System.currentTimeMillis() : 0L);
            if (!Alarms.db(this).edit().putString(t.getString("id"), copy.toString()).commit()) throw new Exception("保存失败");
            if (nextDone) {
                Alarms.plan(this, copy, true);
                Alarms.cancelTaskNotifications(this, copy.optString("id"), copy);
                lastStepTask = "";
                justCompleted = copy;
                followingTask = nextId;
                if (singleTaskMode()) deckTaskId = nextId;
                page.performHapticFeedback(Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.LONG_PRESS);
            } else {
                if (copy.optJSONArray("leads") != null && copy.optJSONArray("leads").length() > 0) {
                    Alarms.plan(this, copy, false);
                }
                deckTaskId = copy.optString("id");
                justCompleted = null;
                completion.setTag(null);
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
                Alarms.cancelTaskNotifications(this, t.optString("id"), t);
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
        long now = System.currentTimeMillis();
        int mins = ScheduleConflict.safeDurationMins(p, "mins", 25);
        long startMs = "evening".equals(slot)
            ? Math.max(now + 15 * 60000L, ScheduleConflict.dayTimeMs(Store.todayDate(), 20 * 60))
            : now;
        claimPoolItem(p, slot, startMs, mins, true, false, p.optString("hint", ""), true);
    }

    void claimPoolItem(JSONObject p, String slot, long startMs, int mins, boolean enableReminder, boolean addToDailyPlan, String customNote, boolean jumpToHome) {
        try {
            long now = System.currentTimeMillis();
            int safeMins = Math.max(5, Math.min(480, mins <= 0 ? 25 : mins));
            long safeStart = Math.max(now, startMs);
            long end = safeStart + safeMins * 60000L;
            String plannedYmd = Store.dateOf(safeStart);
            JSONArray leads = new JSONArray();
            if (enableReminder) {
                JSONArray rawLeads = p.optJSONArray("leads");
                if (rawLeads != null) {
                    for (int i = 0; i < rawLeads.length(); i++) {
                        int lm = rawLeads.optInt(i);
                        if (lm > 0 && end - lm * 60000L > now) leads.put(lm);
                    }
                }
                if (leads.length() == 0 && end > now + 60000L) {
                    int fallbackLead = (end - 10 * 60000L > now) ? 10 : 1;
                    if (end - fallbackLead * 60000L > now) leads.put(fallbackLead);
                }
            }
            String id = UUID.randomUUID().toString();
            int nextScene = Math.floorMod(id.hashCode(), Themes.SCENES.length);
            String finalNote = customNote == null ? p.optString("hint", "") : customNote.trim();
            Calendar sc = Calendar.getInstance();
            sc.setTimeInMillis(safeStart);
            String finalSlot = (slot == null || slot.isEmpty())
                ? (sc.get(Calendar.HOUR_OF_DAY) >= 19 ? "evening" : "day")
                : slot;
            JSONObject row = new JSONObject()
                .put("id", id).put("title", p.optString("title"))
                .put("topic", p.optString("topic", "行动"))
                .put("slot", finalSlot)
                .put("poolId", p.optString("id", ""))
                .put("focused", false).put("note", finalNote)
                .put("end", end).put("done", false).put("leads", leads)
                .put("focusMins", safeMins).put("isHabit", false).put("habitGoalMins", 0)
                .put("scene", nextScene).put("hasDeadline", true)
                .put("setId", "").put("createdAt", now).put("sortOrder", 0).put("plannedDate", plannedYmd);
            SharedPreferences tasks = Alarms.db(this);
            if (!tasks.edit().putString(id, row.toString()).commit()) {
                tasks.edit().remove(id).apply();
                note("未能领取，请检查存储空间后重试");
                return;
            }
            boolean alarmSaved = true;
            if (enableReminder && leads.length() > 0) {
                try { Alarms.plan(this, row, false); }
                catch (Exception failure) { alarmSaved = false; }
            }
            int sMin = sc.get(Calendar.HOUR_OF_DAY) * 60 + sc.get(Calendar.MINUTE);
            boolean planSaved = !addToDailyPlan || Store.addDailyPlanWindow(this, plannedYmd,
                sMin, safeMins, p.optString("title"), finalNote, "", id);
            GrowWidget.refreshAll(this);
            if (jumpToHome) {
                filterSetId = "";
                todoFilter = 0;
                tab = 0;
            }
            home();
            String result = planSaved && addToDailyPlan ? "已加入待办和每日计划" : "已加入待办";
            if (!planSaved) result += "，时间块未保存，请手动排入计划";
            if (!alarmSaved) result += "，提醒登记失败，请重新打开应用";
            note(result);
        } catch (Exception e) { note(e.getMessage()); }
    }

    void showAddPoolDialog() {
        if (isFinishing() || isDestroyed()) return;
        ScrollView sv = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(10), dp(20), dp(18));
        sv.addView(form);

        text(form, "新增灵感微行动", 17, INK, true).setPadding(0, 0, 0, dp(12));
        text(form, "微行动名称", 13, SUB, true);
        EditText etTitle = new EditText(this);
        etTitle.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        etTitle.setMaxLines(3); etTitle.setHorizontallyScrolling(false);
        etTitle.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        etTitle.setTextColor(INK); etTitle.setHintTextColor(MUTED);
        etTitle.setHint("例如：安静阅读十页");
        etTitle.setBackground(round(RECESSED, HAIRLINE, 12));
        etTitle.setPadding(dp(12), dp(10), dp(12), dp(10));
        form.addView(etTitle, vParams(6, 12));

        text(form, "轻提示 / 备忘（可选）", 13, SUB, true);
        final String[] hintHolder = {""};
        TextView hintCard = new TextView(this);
        hintCard.setTextSize(13.5f * fontScale);
        hintCard.setBackground(round(RECESSED, HAIRLINE, 12));
        hintCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        Runnable syncHint = () -> {
            if (hintHolder[0].isEmpty()) {
                hintCard.setText("⤢ 给自己写一句温和的提醒（点击全屏书写） ›");
                hintCard.setTextColor(MUTED);
            } else {
                hintCard.setText(hintHolder[0]);
                hintCard.setTextColor(INK);
            }
        };
        syncHint.run();
        hintCard.setOnClickListener(v -> {
            SpaciousWriter.Config cfg = new SpaciousWriter.Config();
            cfg.headerLabel = "微行动轻提示";
            cfg.saveLabel = "完成编辑";
            cfg.initialBody = hintHolder[0];
            cfg.bodyHint = "写下开始这件微行动前，最想对自己说的一句话…";
            cfg.quickPrompts = new String[]{"起步动作", "温和提醒", "完成标准"};
            cfg.draftKey = "new_pool_hint";
            SpaciousWriter.open(this, th, fontScale, cfg, (tOut, bOut) -> {
                hintHolder[0] = bOut;
                syncHint.run();
            }, null);
        });
        form.addView(hintCard, vParams(6, 14));

        LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        form.addView(acts);

        final AlertDialog d = CraftViews.createGlassSheet(this, th, liquidGlass, sv, true, true);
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
                    .put("leads", new JSONArray().put(10)).put("hint", hintHolder[0].trim()));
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
    void addMinuteChoice(LinearLayout parent, String label, int[] selection, int[] values) {
        Button row = styledButton(parent, "", RECESSED, INK, HAIRLINE, 12, 14, 9, null);
        row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));
        row.setLayoutParams(vParams(2, 8));
        String[] names = new String[values.length];
        for (int i = 0; i < values.length; i++) names[i] = values[i] + " 分钟";
        Runnable refresh = () -> row.setText(label + "    " + selection[0] + " 分钟  ›");
        refresh.run();
        row.setOnClickListener(v -> {
            int checked = -1;
            for (int i = 0; i < values.length; i++) if (values[i] == selection[0]) checked = i;
            CraftViews.createGlassMenu(this, th, liquidGlass, label, names, checked, which -> {
                selection[0] = values[which];
                refresh.run();
            }).show();
        });
    }

    void editTask(JSONObject old) { editTask(old, false); }

    void editTask(JSONObject old, boolean defaultDeadlineOn) {
        editTask(old, defaultDeadlineOn, null, null);
    }

    void createFromQuickEntry(String initialTitle, String draftKey) {
        editTask(null, false, initialTitle, draftKey);
    }

    private void editTask(JSONObject old, boolean defaultDeadlineOn, String initialTitle, String draftKey) {
        editTask(old,defaultDeadlineOn,initialTitle,draftKey,false);
    }
    void suggestTomorrow(JSONObject old) { editTask(old,true,null,null,true); }
    private void editTask(JSONObject old, boolean defaultDeadlineOn, String initialTitle, String draftKey, boolean tomorrowSuggestion) {
        if (isFinishing() || isDestroyed()) return;
        ScrollView formScroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(18));
        form.setFocusableInTouchMode(true);
        formScroll.addView(form);

        text(form, old == null ? "新建待办 / 习惯" : "编辑待办 / 习惯", 17.5f, INK, true).setPadding(0, 0, 0, dp(12));
        text(form, "待办 / 习惯名称", 13, SUB, true);
        EditText title = new EditText(this);
        title.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        title.setMaxLines(3);
        title.setHorizontallyScrolling(false);
        title.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        title.setHint("例如：深度阅读、准备周报、每日英语");
        title.setHintTextColor(MUTED); title.setTextColor(INK); title.setTextSize(15);
        title.setBackground(round(RECESSED, HAIRLINE, 12));
        title.setPadding(dp(14), dp(11), dp(14), dp(11));
        if (old != null) title.setText(old.optString("title"));
        else if (initialTitle != null) {
            title.setText(initialTitle);
            title.setSelection(title.length());
        }
        form.addView(title, vParams(6, 12));

        final int[] selMins = {old != null ? Math.max(1, old.optInt("focusMins", 25)) : Store.getDefaultFocusMins(this)};
        addMinuteChoice(form, "单次专注", selMins, new int[]{10, 15, 25, 35, 45, 60});

        // Habit mode toggle + daily goal
        final boolean[] isHabit = {old != null && old.optBoolean("isHabit", false)};
        final int[] habitGoal = {old != null ? Math.max(30, old.optInt("habitGoalMins", 60)) : 60};
        LinearLayout habitRow = new LinearLayout(this);
        habitRow.setOrientation(LinearLayout.HORIZONTAL);
        habitRow.setGravity(Gravity.CENTER_VERTICAL);
        form.addView(habitRow, vParams(0, 8));
        TextView hLbl = text(habitRow, "习惯模式", 14, INK, false);
        hLbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CraftViews.GlassSwitchView habitSw = new CraftViews.GlassSwitchView(this, isHabit[0], 0xFF4CD964, HAIRLINE);
        habitRow.addView(habitSw, new LinearLayout.LayoutParams(dp(44), dp(26)));

        LinearLayout goalWrap = new LinearLayout(this);
        goalWrap.setOrientation(LinearLayout.HORIZONTAL);
        goalWrap.setVisibility(isHabit[0] ? View.VISIBLE : View.GONE);
        form.addView(goalWrap, vParams(0, 12));
        addMinuteChoice(goalWrap, "每日目标", habitGoal, new int[]{60, 120, 300, 720});
        habitRow.setMinimumHeight(dp(48));
        habitRow.setFocusable(true);
        habitRow.setContentDescription("习惯模式");
        habitSw.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (Build.VERSION.SDK_INT >= 30) habitRow.setStateDescription(isHabit[0] ? "已开启" : "已关闭");
        habitRow.setOnClickListener(v -> {
            isHabit[0] = !isHabit[0];
            habitSw.setChecked(isHabit[0]);
            goalWrap.setVisibility(isHabit[0] ? View.VISIBLE : View.GONE);
            if (Build.VERSION.SDK_INT >= 30) habitRow.setStateDescription(isHabit[0] ? "已开启" : "已关闭");
        });

        // Optional OS Deadline Reminder Toggle ("定时功能")
        final boolean[] hasRem = {defaultDeadlineOn || (old != null && old.optBoolean("hasDeadline", old.optJSONArray("leads") != null && old.optJSONArray("leads").length() > 0))};
        LinearLayout remHead = new LinearLayout(this);
        remHead.setOrientation(LinearLayout.HORIZONTAL);
        remHead.setGravity(Gravity.CENTER_VERTICAL);
        form.addView(remHead, vParams(2, 8));
        TextView rLbl = text(remHead, "定时提醒", 14, INK, false);
        rLbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CraftViews.GlassSwitchView remSw = new CraftViews.GlassSwitchView(this, hasRem[0], 0xFF4CD964, HAIRLINE);
        remHead.addView(remSw, new LinearLayout.LayoutParams(dp(44), dp(26)));

        LinearLayout remBox = new LinearLayout(this);
        remBox.setOrientation(LinearLayout.VERTICAL);
        remBox.setVisibility(hasRem[0] ? View.VISIBLE : View.GONE);
        form.addView(remBox, vParams(0, 8));

        final TaskReminderEditor reminders = new TaskReminderEditor(this, remBox, old, hasRem[0]);
        if(tomorrowSuggestion)reminders.proposeTomorrow();
        remHead.setMinimumHeight(dp(48));
        remHead.setFocusable(true);
        remHead.setContentDescription("定时提醒");
        remSw.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (Build.VERSION.SDK_INT >= 30) remHead.setStateDescription(hasRem[0] ? "已开启" : "已关闭");
        remHead.setOnClickListener(v -> {
            hasRem[0] = !hasRem[0];
            remSw.setChecked(hasRem[0]);
            remBox.setVisibility(hasRem[0] ? View.VISIBLE : View.GONE);
            if (Build.VERSION.SDK_INT >= 30) remHead.setStateDescription(hasRem[0] ? "已开启" : "已关闭");
        });

        Button moreButton = styledButton(form, "更多设置  ›", RECESSED, SUB, 0, 12, 14, 9, null);
        moreButton.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        moreButton.setMinimumHeight(dp(48));
        moreButton.setLayoutParams(vParams(4, 6));
        moreButton.setContentDescription("更多设置");
        LinearLayout more = new LinearLayout(this);
        more.setOrientation(LinearLayout.VERTICAL);
        more.setVisibility(View.GONE);
        form.addView(more, vParams(4, 4));
        moreButton.setOnClickListener(v -> {
            boolean open = more.getVisibility() != View.VISIBLE;
            more.setVisibility(open ? View.VISIBLE : View.GONE);
            moreButton.setText(open ? "收起更多设置  ⌃" : "更多设置  ›");
            if (Build.VERSION.SDK_INT >= 30) moreButton.setStateDescription(open ? "已展开" : "已收起");
        });

        final String[] taskNoteHolder = {old != null ? old.optString("note", "") : ""};
        LinearLayout subHead = new LinearLayout(this);
        subHead.setGravity(Gravity.CENTER_VERTICAL);
        more.addView(subHead);
        TextView subLbl = text(subHead, "子步骤清单（每行一条，可选）", 13, SUB, true);
        subLbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button fullSubBtn = styledButton(subHead, "⤢ 全屏编辑", ACCENT_SOFT, ACCENT, 0, 10, 10, 5, null);
        fullSubBtn.setTextSize(11.5f * fontScale);

        EditText etSubs = new EditText(this);
        etSubs.setContentDescription("子步骤内容");
        etSubs.setMinLines(3);
        etSubs.setMaxLines(10);
        etSubs.setGravity(Gravity.TOP | Gravity.START);
        etSubs.setHint("例如：\n阅读第 3 章并画重点\n整理 3 张读书卡片");
        etSubs.setHintTextColor(MUTED); etSubs.setTextColor(INK); etSubs.setTextSize(13.5f);
        etSubs.setBackground(round(RECESSED, HAIRLINE, 12));
        etSubs.setPadding(dp(12), dp(10), dp(12), dp(10));
        final HashMap<String, ArrayDeque<Boolean>> oldSubDone = new HashMap<>();
        if (old != null && old.optJSONArray("subtasks") != null) {
            JSONArray sa = old.optJSONArray("subtasks");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < sa.length(); i++) {
                JSONObject item = sa.optJSONObject(i);
                if (item == null) continue;
                String stTxt = TaskSteps.title(item);
                if (stTxt.isEmpty()) continue;
                oldSubDone.computeIfAbsent(stTxt, key -> new ArrayDeque<>()).add(TaskSteps.checked(item));
                if (sb.length() > 0) sb.append("\n");
                sb.append(stTxt);
            }
            etSubs.setText(sb.toString());
        }
        final String taskDraftSuffix = old != null ? old.optString("id", "edit") : "new";
        fullSubBtn.setOnClickListener(v -> {
            SpaciousWriter.Config cfg = new SpaciousWriter.Config();
            cfg.headerLabel = "编辑子步骤（每行一条）";
            cfg.saveLabel = "完成";
            cfg.initialBody = etSubs.getText().toString();
            cfg.bodyHint = "每行写一个步骤，最多 20 条…";
            cfg.draftKey = "task_subs_" + taskDraftSuffix;
            SpaciousWriter.open(this, th, fontScale, cfg, (tOut, bOut) -> etSubs.setText(bOut), null);
        });
        more.addView(etSubs, vParams(6, 10));

        Button noteFullBtn = styledButton(more, "", RECESSED, SUB, 0, 12, 14, 10, null);
        noteFullBtn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        noteFullBtn.setLayoutParams(vParams(0, 12));
        Runnable syncNoteLabel = () -> {
            String nv = taskNoteHolder[0].trim();
            noteFullBtn.setText(nv.isEmpty() ? "⤢ 编写任务备注（全屏舒展纸页） ›" : "⤢ 任务备注：" + (nv.length() > 24 ? nv.substring(0, 24) + "…" : nv) + " ›");
        };
        syncNoteLabel.run();
        noteFullBtn.setOnClickListener(v -> {
            SpaciousWriter.Config cfg = new SpaciousWriter.Config();
            cfg.headerLabel = "任务备注";
            cfg.saveLabel = "完成编辑";
            cfg.initialBody = taskNoteHolder[0];
            cfg.bodyHint = "记录任务背景、资料链接、关键要点，不受方格限制…";
            cfg.draftKey = "task_edit_note_" + taskDraftSuffix;
            SpaciousWriter.open(this, th, fontScale, cfg, (tOut, bOut) -> {
                taskNoteHolder[0] = bOut;
                syncNoteLabel.run();
            }, null);
        });

        final int[] selScene = {old == null ? 0 : old.optInt("scene",0)};
        // Optional Todo Set Selector
        ArrayList<JSONObject> sets = Store.loadSets(this);
        final String[] selSetId = {old != null ? old.optString("setId", filterSetId) : filterSetId};
        if (!sets.isEmpty()) {
            text(more, "归属待办集（可选）", 13, SUB, true);
            HorizontalScrollView setScroll = new HorizontalScrollView(this);
            setScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout setRow = new LinearLayout(this);
            setRow.setOrientation(LinearLayout.HORIZONTAL);
            setScroll.addView(setRow);
            more.addView(setScroll, vParams(6, 12));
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
                JSONArray leadsOut = hasRem[0] ? reminders.valuesForSave() : new JSONArray();
                long end = reminders.deadline();
                JSONArray subsOut = new JSONArray();
                String rawSubs = etSubs.getText().toString();
                Map<String, ArrayDeque<Boolean>> remaining = new HashMap<>();
                oldSubDone.forEach((label, states) -> remaining.put(label, new ArrayDeque<>(states)));
                for (String line : rawSubs.split("\\r?\\n")) {
                    String step = line.trim();
                    if (!step.isEmpty()) {
                        if (subsOut.length() >= 20) throw new Exception("子步骤最多 20 条，请精简后保存");
                        boolean wasD = remaining.containsKey(step) && Boolean.TRUE.equals(remaining.get(step).poll());
                        subsOut.put(new JSONObject().put("t", step).put("d", wasD));
                    }
                }
                String id = old == null ? UUID.randomUUID().toString() : old.getString("id");
                JSONObject row = (old == null ? new JSONObject() : new JSONObject(old.toString()))
                    .put("id", id).put("end", end).put("title", name).put("done", old != null && old.optBoolean("done"))
                    .put("slot", old == null ? "day" : old.optString("slot", "day")).put("topic", old != null ? old.optString("topic", "专注") : "专注")
                    .put("focused", old != null && old.optBoolean("focused"))
                    .put("note", taskNoteHolder[0].trim())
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
                SharedPreferences tasks = Alarms.db(this);
                String previous = tasks.getString(id, null);
                if(tomorrowSuggestion && (!old.toString().equals(previous) || old.optBoolean("done")))
                    throw new Exception("任务已变化，请重新查看");
                if (old == null && todoFilter == TaskQueue.TODAY) row.put("plannedDate", Store.todayDate());
                if (id.equals(lastStepTask)) lastStepTask = "";
                boolean commitAttempted = false;
                try {
                    if (old != null) Alarms.plan(this, old, true);
                    if (hasRem[0]) Alarms.plan(this, row, false);
                    commitAttempted = true;
                    if (!tasks.edit().putString(id, row.toString()).commit()) throw new Exception("保存失败");
                } catch (Exception failure) {
                    if (commitAttempted) {
                        SharedPreferences.Editor undo = tasks.edit();
                        if (previous == null) undo.remove(id); else undo.putString(id, previous);
                        if (!undo.commit()) failure.addSuppressed(new IOException("无法恢复本机任务"));
                    }
                    try { Alarms.plan(this, row, true); }
                    catch (Exception cleanup) { failure.addSuppressed(cleanup); }
                    if (old != null) {
                        try { Alarms.plan(this, old, false); }
                        catch (Exception restore) { failure.addSuppressed(restore); }
                    }
                    throw failure;
                }
                GrowWidget.refreshAll(this);
                if (!filterSetId.isEmpty() && !filterSetId.equals(selSetId[0])) filterSetId = "";
                if (old == null && todoFilter != TaskQueue.TODAY) todoFilter = 0;
                if (old == null) deckTaskId = id;
                if (draftKey != null) getSharedPreferences("capture_drafts", 0).edit().remove(draftKey).apply();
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
        showExpDialogForTask(t, Store.todayDate());
    }

    void showExpDialogForTask(JSONObject t, String date) {
        try {
            JSONObject draft = new JSONObject()
                .put("id", "")
                .put("date", date)
                .put("range", t.optLong("completedAt") > 0 ? clockOnly(t.optLong("completedAt")) : clockOnly(System.currentTimeMillis()))
                .put("topic", t.optString("topic", "行动"))
                .put("mood", "")
                .put("title", (t.optBoolean("done") ? "完成了「" : "进展 · 「") + t.optString("title") + "」")
                .put("body", "")
                .put("fromTask", t.optString("title")).put("taskId", t.optString("id"));
            showExpDialog(draft);
        } catch (Exception ignored) { showExpDialog(null); }
    }

    void pickPhoto(int reqCode) {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
            startActivityForResult(i, reqCode);
        } catch (Exception e) { note("无法打开系统相册"); }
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
        if (flushDraft == null && !(activeDialog instanceof JournalReader)) trackDialog(d);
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

    Runnable flushDraft;

    static String headingFor(String body) {
        body = body.trim();
        int end = body.indexOf('\n');
        String line = (end < 0 ? body : body.substring(0, end)).trim();
        return line.codePointCount(0, line.length()) > 24 ? line.substring(0, line.offsetByCodePoints(0, 24)) + "…" : line;
    }

    void showExpDialog(JSONObject original) {
        if (isFinishing() || isDestroyed()) return;
        String entryId = original == null ? "" : original.optString("id");
        boolean isRealEdit = !entryId.isEmpty();
        String key = isRealEdit ? "entry:" + entryId : original == null ? "new" : "task:" + original.optString("taskId", original.optString("fromTask"));
        SharedPreferences drafts = Store.drafts(this);
        JSONObject restored = null;
        try {
            if (drafts.contains(key)) restored = new JSONObject(drafts.getString(key, ""));
        } catch (JSONException ignored) {}
        final JSONObject old = restored == null ? original : restored;
        Dialog dialog = new Dialog(this, th.dark ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout editor = new LinearLayout(this);
        editor.setOrientation(LinearLayout.VERTICAL);
        editor.setPadding(dp(18), dp(10), dp(18), dp(12));
        editor.setBackgroundColor(ELEVATED);
        dialog.setContentView(editor);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            window.setBackgroundDrawable(new ColorDrawable(ELEVATED));
            if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false);
        }
        editor.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bar = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                Insets ime = insets.getInsets(WindowInsets.Type.ime());
                view.setPadding(dp(20) + bar.left, dp(8) + bar.top, dp(20) + bar.right, dp(10) + Math.max(bar.bottom, ime.bottom));
            } else {
                view.setPadding(dp(20) + insets.getSystemWindowInsetLeft(), dp(8) + insets.getSystemWindowInsetTop(),
                    dp(20) + insets.getSystemWindowInsetRight(), dp(10) + insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        editor.addView(header);
        styledButton(header, "‹ 返回", RECESSED, SUB, 0, 14, 12, 11, v -> dialog.dismiss());
        TextView status = text(header, restored != null ? "已恢复草稿" : isRealEdit ? "编辑手记" : "写手记", 13, SUB, true);
        status.setGravity(Gravity.CENTER);
        status.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        Button saveBtn = styledButton(header, "保存手记", ACCENT, ON_ACCENT, 0, 14, 14, 11, null);
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        TextView count = text(toolbar, "", 12, MUTED, false);
        count.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        ScrollView sv = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        sv.addView(form);
        boolean[] closed = {false}, dirty = {false};
        Runnable changed = () -> {
            if (closed[0] || flushDraft == null) return;
            dirty[0] = true;
            status.setText("编辑中");
            editor.removeCallbacks(flushDraft);
            editor.postDelayed(flushDraft, 450);
        };
        final String[] selTopic = {old != null ? old.optString("topic", "觉察") : ("全部".equals(journalTopic) ? "觉察" : journalTopic)};
        final String[] selMood = {old != null ? old.optString("mood") : ""};

        text(form, "日期与时间段", 13, SUB, true);
        LinearLayout dtRow = new LinearLayout(this);
        dtRow.setOrientation(LinearLayout.HORIZONTAL);
        form.addView(dtRow, vParams(6, 10));

        EditText etDate = new EditText(this);
        etDate.setSingleLine(true); etDate.setTextColor(INK);
        etDate.setText(old != null ? old.optString("date", Store.todayDate()) : (calSelectedDate.isEmpty() ? Store.todayDate() : calSelectedDate));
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

        if (original!=null && (original.optString("taskId").startsWith("daily_") ||
                original.optString("title").startsWith("今日复盘"))) PhoneUsage.reviewCard(this,form,etDate);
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
            tBtns[i] = styledButton(tRow, "#" + TOPICS[i], RECESSED, SUB, 0, 9, 10, 5, v -> { selTopic[0] = TOPICS[idx]; syncT.run(); changed.run(); });
            tBtns[i].setTextSize(12);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(6), 0);
            tBtns[i].setLayoutParams(lp);
        }
        syncT.run();

        LinearLayout moodRow = new LinearLayout(this);
        moodRow.setOrientation(LinearLayout.HORIZONTAL);
        HorizontalScrollView moodScroll = new HorizontalScrollView(this);
        moodScroll.setHorizontalScrollBarEnabled(false);
        moodScroll.addView(moodRow);
        form.addView(moodScroll, vParams(0, 10));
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
            mBtns[i] = styledButton(moodRow, MOODS[i], RECESSED, SUB, 0, 9, 12, 5, v -> { selMood[0] = MOODS[idx].equals(selMood[0]) ? "" : MOODS[idx]; syncM.run(); changed.run(); });
            mBtns[i].setTextSize(11.5f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(6), 0);
            mBtns[i].setLayoutParams(lp);
        }
        syncM.run();


        EditText etTitle = new EditText(this);
        etTitle.setTextColor(INK); etTitle.setHintTextColor(MUTED);
        etTitle.setHint("标题（可选）");
        etTitle.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        etTitle.setMaxLines(4);
        etTitle.setHorizontallyScrolling(false);
        etTitle.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        etTitle.setTextSize(21 * fontScale);
        etTitle.setTypeface(Typeface.DEFAULT_BOLD);
        etTitle.setText(old != null ? old.optString("title") : "");
        etTitle.setBackground(null);
        etTitle.setPadding(dp(6), dp(10), dp(6), dp(8));
        editor.addView(etTitle, vParams(4, 2));


        EditText etBody = new EditText(this);
        etBody.setContentDescription("手记正文"); etBody.setTextColor(INK); etBody.setHintTextColor(MUTED);
        etBody.setGravity(Gravity.TOP | Gravity.START);
        etBody.setHint("记录这一段专注与内心的微小变化…");
        etBody.setText(old != null ? old.optString("body") : "");
        etBody.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etBody.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        etBody.setTextSize(17 * fontScale);
        etBody.setVerticalScrollBarEnabled(true);
        etBody.setLineSpacing(dp(5), 1.24f);
        etBody.setBackground(null);
        if (restored != null) etBody.setSelection(Math.min(etBody.length(), Math.max(0, restored.optInt("cursor", etBody.length()))));
        etBody.setPadding(dp(6), dp(10), dp(6), dp(24));
        editor.addView(etBody, new LinearLayout.LayoutParams(-1, 0, 1f));
        editor.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        sv.setVisibility(View.GONE);
        Button outlineBtn = styledButton(toolbar, "段落", RECESSED, SUB, 0, 12, 12, 10, null);
        outlineBtn.setMinimumHeight(dp(44));
        LinearLayout.LayoutParams outlineLp = new LinearLayout.LayoutParams(-2, -2);
        outlineLp.setMarginEnd(dp(6));
        outlineBtn.setLayoutParams(outlineLp);
        Button options = styledButton(toolbar, "日期 · 主题 · 照片", ACCENT_SOFT, ACCENT, 0, 12, 8, 10, null);
        options.setMinimumHeight(dp(44));
        JournalOutline outline = new JournalOutline(this, etBody, outlineBtn, options, () -> {
            if (dirty[0] || drafts.contains(key)) changed.run();
        });
        editor.addView(outline, new LinearLayout.LayoutParams(-1, 0, 1f));
        editor.addView(toolbar, vParams(6, 0));
        dialog.setOnKeyListener((d, code, e) -> {
            if (code != KeyEvent.KEYCODE_BACK || (outline.getVisibility() != View.VISIBLE && sv.getVisibility() != View.VISIBLE)) return false;
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) {
                if (outline.getVisibility() == View.VISIBLE) outline.closeIndex();
                else options.performClick();
            }
            return true;
        });
        options.setOnClickListener(v -> {
            boolean show = sv.getVisibility() != View.VISIBLE;
            sv.setVisibility(show ? View.VISIBLE : View.GONE);
            etBody.setVisibility(show ? View.GONE : View.VISIBLE);
            outlineBtn.setVisibility(show ? View.GONE : View.VISIBLE);
            options.setText(show ? "返回正文" : "日期 · 主题 · 照片");
            if (show) {
                android.view.inputmethod.InputMethodManager imm = getSystemService(android.view.inputmethod.InputMethodManager.class);
                if (imm != null) imm.hideSoftInputFromWindow(editor.getWindowToken(), 0);
            } else etBody.requestFocus();
        });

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
        final boolean[] initialPhotoRender = {true};
        dlgPhotoRefresh = () -> {
            phBox.removeAllViews();
            if (!initialPhotoRender[0]) changed.run();
            addPhotoThumbStrip(phBox, dlgPhotos, true, () -> { if (dlgPhotoRefresh != null) dlgPhotoRefresh.run(); });
        };
        dlgPhotoRefresh.run();
        initialPhotoRender[0] = false;

        Runnable updateCount = () -> {
            Editable content = etBody.getText();
            count.setText(Character.codePointCount(content, 0, content.length()) + " 字" + (dlgPhotos == null || dlgPhotos.isEmpty() ? "" : " · " + dlgPhotos.size() + " 图"));
        };
        Runnable persistDraft = () -> {
            if (closed[0] || !dirty[0]) return;
            try {
                JSONObject draft = new JSONObject().put("title", etTitle.getText().toString())
                    .put("body", etBody.getText().toString()).put("cursor", etBody.getSelectionStart())
                    .put("date", etDate.getText().toString()).put("range", etRange.getText().toString())
                    .put("topic", selTopic[0]).put("mood", selMood[0]).put("photos", new JSONArray(dlgPhotos));
                drafts.edit().putString(key, draft.toString()).apply();
                dirty[0] = false;
                status.setText("本地草稿");
                updateCount.run();
            } catch (Exception e) { status.setText("暂存失败"); }
        };
        flushDraft = persistDraft;
        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int n, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int n) {}
            @Override public void afterTextChanged(Editable s) { updateCount.run(); changed.run(); }
        };
        for (EditText field : new EditText[]{etBody, etTitle, etDate, etRange}) field.addTextChangedListener(watcher);
        updateCount.run();
        dialog.setOnDismissListener(d -> {
            editor.removeCallbacks(persistDraft);
            persistDraft.run();
            if (flushDraft == persistDraft) {
                flushDraft = null;
                dlgPhotos = null;
                dlgPhotoRefresh = null;
                if (!isFinishing() && !isDestroyed()) home();
            }
        });
        Runnable clearDraft = () -> {
            closed[0] = true;
            editor.removeCallbacks(persistDraft);
            drafts.edit().remove(key).apply();
            dialog.dismiss();
            Store.cleanupUnusedPhotos(this);
        };
        styledButton(form, "放弃本次草稿", RECESSED, SUB, 0, 12, 10, 10, v ->
            CraftViews.createGlassMenu(this, th, liquidGlass, "放弃本次未保存的修改？",
                new String[]{"放弃草稿", "继续写"}, -1, choice -> { if (choice == 0) clearDraft.run(); }).show()
        ).setLayoutParams(vParams(8, 8));
        if (isRealEdit) {
            styledButton(form, "删除手记", URGENT_BG, URGENT, 0, 12, 10, 10, v ->
                CraftViews.createGlassMenu(this, th, liquidGlass, "删除这篇手记和它的草稿？",
                    new String[]{"确认删除", "取消"}, -1, choice -> {
                        if (choice != 0) return;
                        if (!Store.deleteExperience(this, entryId)) { note("删除失败"); return; }
                        clearDraft.run();
                        note("已删除手记");
                    }).show()
            ).setLayoutParams(vParams(0, 8));
        }
        saveBtn.setOnClickListener(v -> {
            String bd = etBody.getText().toString();
            boolean noBody = bd.trim().isEmpty();
            if (noBody && (dlgPhotos == null || dlgPhotos.isEmpty())) { note("请先写下一句内容或附一张照片"); return; }
            if (noBody) bd = "留下一帧此刻画面";
            String tt = etTitle.getText().toString().trim();
            if (tt.isEmpty()) tt = headingFor(bd);
            try {
                JSONArray phOut = new JSONArray();
                if (dlgPhotos != null) for (String p : dlgPhotos) phOut.put(p);
                JSONObject exp = new JSONObject()
                    .put("id", isRealEdit ? entryId : UUID.randomUUID().toString())
                    .put("createdAt", isRealEdit ? original.optLong("createdAt", System.currentTimeMillis()) : System.currentTimeMillis())
                    .put("date", etDate.getText().toString().trim().isEmpty() ? Store.todayDate() : etDate.getText().toString().trim())
                    .put("range", etRange.getText().toString().trim().isEmpty() ? Store.formatRange(30) : etRange.getText().toString().trim())
                    .put("topic", selTopic[0]).put("mood", selMood[0])
                    .put("title", tt).put("body", bd)
                    .put("fromTask", original != null ? original.optString("fromTask", "") : "")
                    .put("taskId", original != null && !original.optString("fromTask").isEmpty() ? original.optString("taskId") : "")
                    .put("photos", phOut);
                if (!Store.saveExperience(this, exp)) { note("未能保存，请检查存储空间。正文仍在编辑器中。"); return; }
                if (tab == 3) {
                    journalSessions = journalSearch = journalCalendar = false;
                    journalQuery = "";
                    if (!calSelectedDate.isEmpty()) calSelectedDate = exp.optString("date");
                    if (!"全部".equals(journalTopic)) journalTopic = selTopic[0];
                    activeScroll.scrollTo(0, 0);
                }
                clearDraft.run();
                note("已保存手记");
            } catch (Exception e) { note("未能保存，请重试"); }
        });
        trackDialog(dialog);
        dialog.show();
        window.setLayout(-1, -1);
        etBody.requestFocus();
    }

    // ---- Backup & Permissions ----
    void showMigration() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(12), dp(20), dp(18));
        scroll.addView(box);
        text(box, "把旧记录带过来", 19, INK, true);
        text(box, "1   打开旧版或预览版，保存手记草稿。在「我的 → 数据导入」导出完整备份（JSON）到下载目录。超过 2 MiB 的照片请另存。", 14, SUB, false)
            .setPadding(0, dp(14), 0, dp(12));
        text(box, "2   回到这里选择备份，预览后再确认。已有计划的日期会跳过。旧应用和备份都会保留。", 14, SUB, false)
            .setPadding(0, 0, 0, dp(12));
        text(box, "3   核对任务、手记和照片，检查通知及闹钟权限。1.3 的定时工作需重新添加，确认后再停用旧版提醒。", 14, SUB, false)
            .setPadding(0, 0, 0, dp(18));
        AlertDialog dialog = CraftViews.createGlassSheet(this, th, liquidGlass, scroll, true, true);
        styledButton(box, "选择 JSON 备份", ACCENT, ON_ACCENT, 0, 14, 14, 10, v -> {
            dialog.dismiss();
            startImport(REQ_IMPORT_BACKUP);
        }).setLayoutParams(vParams(0, 8));
        styledButton(box, "无需迁移，隐藏入口", RECESSED, SUB, 0, 14, 14, 10, v -> {
            dialog.dismiss();
            Store.settingsDb(this).edit().putBoolean("migrated150", true).apply();
            home();
            note("以后仍可从「数据导入」恢复备份");
        }).setLayoutParams(vParams(0, 0));
        trackDialog(dialog);
        dialog.show();
    }

    void showBackupMenu() {
        if (isFinishing() || isDestroyed()) return;
        String[] opts = {"导入任务表格（CSV）", "导入完整备份（JSON）", "导出完整备份（JSON）", PhoneUsage.COPY, PhoneUsage.EXPORT, "AI 与用机中心（本机）"};
        AlertDialog d = CraftViews.createGlassMenu(this, th, liquidGlass, "数据导入与备份", opts, -1, which -> {
            if (which == 5) AssistPanel.options(this);
            else if (which == 4) PhoneUsage.export(this);
            else if (which == 3) PhoneUsage.copy(this, Store.todayDate());
            else if (which == 2) startExportBackup();
            else startImport(which == 0 ? REQ_IMPORT_CSV : REQ_IMPORT_BACKUP);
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

    void startImport(int request) {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            startActivityForResult(i, request);
        } catch (Exception e) { note("无法打开系统文件选择器"); }
    }

    void showImportPreview(String summary, Runnable accept) {
        boolean canImport = accept != null;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(18));
        text(box, "导入前预览", 17, INK, true);
        ScrollView scroll = new ScrollView(this);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout details = new LinearLayout(this);
        scroll.addView(details);
        text(details, summary, 14, SUB, false).setPadding(0, dp(8), 0, dp(16));
        LinearLayout actions = new LinearLayout(this);
        box.addView(actions);
        AlertDialog dialog = CraftViews.createGlassSheet(this, th, liquidGlass, box, true, true);
        Button cancel = styledButton(actions, canImport ? "取消" : "关闭", RECESSED, SUB, 0, 14, 14, 10, v -> dialog.dismiss());
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (canImport) left.setMargins(0, 0, dp(10), 0);
        cancel.setLayoutParams(left);
        if (canImport) {
            Button confirm = styledButton(actions, "确认导入", ACCENT, ON_ACCENT, 0, 14, 14, 10, v -> {
                dialog.dismiss();
                accept.run();
            });
            confirm.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        }
        trackDialog(dialog);
        dialog.show();
    }

    private void previewTaskCsv(Uri uri) {
        new Thread(() -> {
            try {
                CsvTaskImport.Plan plan = CsvTaskImport.inspect(getApplicationContext(), uri);
                StringBuilder summary = new StringBuilder("新增 ").append(plan.tasks.size())
                    .append(" 条任务 · 重复 ").append(plan.duplicates).append(" 条");
                for (int i = 0; i < Math.min(plan.tasks.size(), 3); i++) {
                    JSONObject task = plan.tasks.get(i);
                    summary.append("\n\n").append(task.getString("title"));
                    if (task.optBoolean("hasDeadline")) summary.append("\n").append(time(task.getLong("end")));
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    showImportPreview(summary.toString(), plan.tasks.isEmpty() ? null : () -> importTaskCsv(plan));
                });
            } catch (Exception failure) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) showImportPreview(failure.getMessage(), null);
                });
            }
        }, "grow-csv-preview").start();
    }

    private void importTaskCsv(CsvTaskImport.Plan plan) {
        new Thread(() -> {
            try {
                CsvTaskImport.Result result = CsvTaskImport.commit(getApplicationContext(), plan);
                GrowWidget.refreshAll(getApplicationContext());
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    String message = "已导入 " + result.added + " 条任务，跳过 " + result.duplicates + " 条重复";
                    if (result.scheduled > 0) message += "，已设置 " + result.scheduled + " 次提醒";
                    if (result.pendingSchedules > 0) message += "，" + result.pendingSchedules + " 条提醒登记失败，请重新打开应用";
                    note(message);
                    home();
                });
            } catch (Exception failure) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) showImportPreview(failure.getMessage(), null);
                });
            }
        }, "grow-csv-import").start();
    }

    void pickCustomMusic() {
        try {
            Intent in = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            in.addCategory(Intent.CATEGORY_OPENABLE);
            in.setType("audio/*");
            in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(in, REQ_PICK_MUSIC);
        } catch (Exception e) {
            note("未找到可用的音频文件选择器");
        }
    }

    @Override protected void onActivityResult(int reqCode, int resCode, Intent data) {
        super.onActivityResult(reqCode, resCode, data);
        if (resCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (reqCode == PhoneUsage.REQUEST) {
            PhoneUsage.output(this,0,Store.todayDate(),uri);
            return;
        }
        if (reqCode == REQ_PICK_MUSIC) {
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) {}
            String name = Store.queryDisplayName(this, uri);
            Store.setCustomAudio(this, uri.toString(), name);
            Store.setAmbientSound(this, AmbientAudio.KEY_LOCAL);
            if (soundPreview != null) previewSound(AmbientAudio.KEY_LOCAL);
            note("已设为默认专注音乐：" + name);
            home();
            return;
        }
        if (reqCode == REQ_EXPORT_BACKUP) {
            try {
                HashSet<String> missing = new HashSet<>();
                String json = Store.buildBackupJson(this, missing);
                try (java.io.OutputStream os = getContentResolver().openOutputStream(uri, "wt")) {
                    if (os == null) throw new Exception("无法写入目标文件");
                    os.write(json.getBytes("UTF-8"));
                }
                if (missing.isEmpty()) note("备份已成功导出");
                else CraftViews.createGlassMenu(this, th, liquidGlass,
                    "已导出备份，但有 " + missing.size() + " 张照片超过 2 MiB 或不可读。请保留原应用并另存照片。",
                    new String[]{"知道了"}, -1, choice -> {}).show();
            } catch (Exception e) { note("导出失败：" + e.getMessage()); }
            return;
        }
        if (reqCode == REQ_IMPORT_CSV) {
            previewTaskCsv(uri);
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
                showImportPreview(plan.summary, () -> {
                    try {
                        int count = Store.commitBackupImport(this, plan);
                        Store.settingsDb(this).edit().putBoolean("migrated150", true).apply();
                        note("已导入 " + plan.newTasks.size() + " 项待办、" + plan.newExps.size() + " 篇手记、"
                            + plan.newDailyPlans.size() + " 天计划、" + plan.newLongGoals.size() + " 项目标"
                            + (plan.newUsage.isEmpty() ? "" : "、" + plan.newUsage.size() + " 天用机")
                            + (plan.newWorkAudit.isEmpty() ? "" : "、" + plan.newWorkAudit.size() + " 条工作对照")
                            + "，登记 " + count + " 次提醒");
                        home();
                    } catch (java.io.IOException failure) {
                        showImportPreview("恢复中断，部分数据可能已保存。重新导入会跳过已有记录。\n" + failure.getMessage(), null);
                    }
                });
            } catch (Exception e) { note(e.getMessage()); }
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

    void snoozeTaskDeadline(JSONObject old, int plusMins) {
        if (old == null) return;
        try {
            String id = old.getString("id");
            long now = System.currentTimeMillis();
            long target = Math.max(now, old.optLong("end", now)) + Math.max(1, plusMins) * 60000L;
            JSONArray oldLeads = old.optJSONArray("leads");
            JSONArray validLeads = new JSONArray();
            if (oldLeads != null) {
                for (int k = 0; k < oldLeads.length(); k++) {
                    int mVal = oldLeads.optInt(k);
                    if (target - mVal * 60000L > now) validLeads.put(mVal);
                }
            }
            if (validLeads.length() == 0) {
                validLeads.put(5);
                if (target - 5 * 60000L <= now) target = now + 15 * 60000L;
            }
            JSONObject updated = new JSONObject(old.toString())
                .put("hasDeadline", true)
                .put("end", target)
                .put("leads", validLeads)
                .put("done", false);
            Alarms.plan(this, old, true);
            Alarms.plan(this, updated, false);
            Alarms.db(this).edit().putString(id, updated.toString()).commit();
            Alarms.cancelTaskNotifications(this, id, old);
            GrowWidget.refreshAll(this);
            note("截止时间已顺延至 " + shortTime(target));
            home();
        } catch (Exception e) { note("顺延失败：" + e.getMessage()); }
    }

    void moveTaskOrder(JSONObject target, int delta) {
        try {
            int nextIdx = TaskQueue.move(this, target.getString("id"), delta, todoFilter, filterSetId);
            home();
            if (nextIdx == 0) activeScroll.scrollTo(0, 0);
        } catch (Exception e) { note(e.getMessage()); }
    }

    boolean canGoBackInternally() {
        if (showingCrashReport) return false;
        if (tab == 0 && (returnScroll >= 0 || justCompleted != null)) return true;
        if (tab == 3 && (journalCalendar || journalSearch)) return true;
        if (filterSetId != null && !filterSetId.isEmpty()) return true;
        if (tab == 0 && todoFilter != 0) return true;
        return tab != 0;
    }

    void syncBackCallback() {
        if (Build.VERSION.SDK_INT < 34) return;
        try {
            boolean want = predictiveBack && canGoBackInternally();
            if (want && !backRegistered) {
                if (backCallback == null) {
                    backCallback = new android.window.OnBackAnimationCallback() {
                        @Override public void onBackProgressed(android.window.BackEvent e) {
                            if (page == null) return;
                            float p = Math.max(0f, Math.min(1f, e.getProgress()));
                            float scale = 1f - 0.045f * p;
                            page.setScaleX(scale);
                            page.setScaleY(scale);
                            float sign = e.getSwipeEdge() == android.window.BackEvent.EDGE_LEFT ? 1f : -1f;
                            page.setTranslationX(sign * dp(18) * p);
                            page.setAlpha(1f - 0.16f * p);
                        }
                        @Override public void onBackCancelled() {
                            if (page == null) return;
                            page.animate().scaleX(1f).scaleY(1f).translationX(0f).alpha(1f)
                                .setDuration(180).setInterpolator(CraftViews.CALM_EASE).start();
                        }
                        @Override public void onBackInvoked() {
                            if (page != null) {
                                page.setScaleX(1f);
                                page.setScaleY(1f);
                                page.setTranslationX(0f);
                                page.setAlpha(1f);
                            }
                            onBackPressed();
                        }
                    };
                }
                getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    (android.window.OnBackInvokedCallback) backCallback);
                backRegistered = true;
            } else if (!want && backRegistered && backCallback != null) {
                getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    (android.window.OnBackInvokedCallback) backCallback);
                backRegistered = false;
            }
        } catch (Throwable ignored) {}
    }

    @Override public void onBackPressed() {
        if (!showingCrashReport) {
            if (tab == 0 && justCompleted != null) { justCompleted = null; home(); return; }
            if (tab == 0 && returnScroll >= 0) { leaveTask(); return; }
            if (tab == 3 && (journalCalendar || journalSearch)) {
                journalCalendar = journalSearch = false;
                home();
                return;
            }
            if (tab == 2) { goToPage(0); return; }
            if (filterSetId != null && !filterSetId.isEmpty()) {
                filterSetId = "";
                tab = 1;
                home();
                return;
            }
            if (tab == 0 && todoFilter != 0) {
                todoFilter = 0;
                home();
                return;
            }
            if (tab != 0) {
                tab = DOCK_TABS[dockIndex()] == tab ? 0 : DOCK_TABS[dockIndex()];
                home();
                return;
            }
        }
        super.onBackPressed();
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] results) {
        super.onRequestPermissionsResult(r, p, results);
        if(r==643 && results.length>0 && results[0]==0)AssistPanel.voice(this);
        if (!showingCrashReport) home();
    }
}
