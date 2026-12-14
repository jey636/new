package cn.grow.personal;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.util.*;

/**
 * Full-Screen Immersive Focus Timer Activity (Video 00:29-00:41):
 * Scenic sky backdrop + daily calm quote + giant 230dp luminous ring +
 * offline synthesized white noise sheet + early finish / reflection capture.
 */
public class FocusActivity extends Activity {
    static final String[] QUOTES = {
        "千里之行，始于足下。",
        "把注意力轻轻放回此刻的呼吸与手头这一件事。",
        "不必一次做完，只需安静地走完这一段专注。",
        "慢一点，反而更容易听见内心的节律。",
        "专注，是给自己时间最温柔的尊重。"
    };

    static final int REQ_PICK_MUSIC = 201;
    String taskId, taskTitle, taskTopic;
    int focusMins = 25;
    int sceneIdx = 0;
    int quoteIdx = 0;
    int totalSec, remainSec;
    int elapsedCountUpSec = 0;
    long sessionStartMs = 0L;
    long targetEndElapsedMs = 0L;
    long countUpBaseElapsedMs = 0L;
    boolean countUpMode = false;
    boolean restMode = false;
    boolean running = false;
    boolean finished = false;
    boolean keepOn = true;
    boolean soundOn = false;
    String soundKey = "rain";
    String savedSessionId = null;

    FrameLayout root;
    CraftViews.ImmersiveRingView ring;
    LinearLayout adjustRow, restRow;
    TextView tvQuote, tvTitle, tvStatus, btnMode, btnPlay, btnKeep, btnSound;
    CraftViews.ActionGlyphView icKeep, icSound, icPlay;
    Handler handler;
    AlertDialog activeDialog;

    final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running || isFinishing() || isDestroyed()) return;
            syncClockFromElapsed();
            if (running && handler != null) handler.postDelayed(this, 500);
        }
    };

    void syncClockFromElapsed() {
        if (!running || finished) return;
        if (countUpMode && !restMode) {
            int nextElapsed = (int) Math.max(0L, (SystemClock.elapsedRealtime() - countUpBaseElapsedMs) / 1000L);
            if (nextElapsed != elapsedCountUpSec) {
                elapsedCountUpSec = nextElapsed;
                syncUI();
            }
            return;
        }
        long leftMs = targetEndElapsedMs - SystemClock.elapsedRealtime();
        if (leftMs <= 0L) {
            remainSec = 0;
            if (restMode) {
                pauseTimer();
                restMode = false;
                finished = true;
                AmbientAudio.playCompletionBell();
                if (ring != null) ring.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                Toast.makeText(this, "休息结束，神清气爽", Toast.LENGTH_SHORT).show();
                syncUI();
            } else {
                completeSession(totalSec);
            }
            return;
        }
        int nextSec = (int) Math.min(totalSec, (leftMs + 999L) / 1000L);
        if (nextSec != remainSec) {
            remainSec = nextSec;
            syncUI();
        }
    }

    int dp(float v) { return CraftViews.dp(this, v); }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handler = new Handler(Looper.getMainLooper());
        Intent in = getIntent();
        taskId = in.getStringExtra("taskId");
        taskTitle = in.getStringExtra("taskTitle");
        taskTopic = in.getStringExtra("taskTopic");
        if (taskTitle == null || taskTitle.isEmpty()) taskTitle = "安静专注";
        if (taskTopic == null || taskTopic.isEmpty()) taskTopic = "专注";
        focusMins = Math.max(1, in.getIntExtra("focusMins", Store.getDefaultFocusMins(this)));
        sceneIdx = Math.max(0, in.getIntExtra("scene", 0));
        totalSec = focusMins * 60;
        remainSec = totalSec;
        keepOn = Store.isKeepScreenOn(this);
        soundKey = Store.getAmbientSound(this);
        quoteIdx = Math.abs((int) (System.currentTimeMillis() / 60000L)) % QUOTES.length;

        if (keepOn) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT < 35) {
            try {
                getWindow().setStatusBarColor(Color.TRANSPARENT);
                getWindow().setNavigationBarColor(Color.TRANSPARENT);
            } catch (Throwable ignored) {}
        }

        buildUI();
        // Auto-start countdown cleanly just like tapping "开始" in Video 00:29 -> 00:30
        startTimer();
    }

    void trackDialog(AlertDialog d) {
        if (activeDialog != null && activeDialog.isShowing()) {
            try { activeDialog.dismiss(); } catch (Throwable ignored) {}
        }
        activeDialog = d;
    }

    void buildUI() {
        root = new FrameLayout(this);
        root.setBackground(new CraftViews.FullSceneDrawable(Themes.sceneAt(sceneIdx)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(24), dp(18), dp(24), dp(24));
        root.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Top Bar
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        col.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView backBtn = glassChip("‹  返回");
        backBtn.setOnClickListener(v -> handleExitRequest());
        CraftViews.attachPressScale(backBtn);
        top.addView(backBtn);

        View sp = new View(this);
        top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));

        btnMode = glassChip("倒计时");
        btnMode.setOnClickListener(v -> {
            if (finished || restMode) return;
            boolean wasRunning = running;
            if (wasRunning) pauseTimer();
            countUpMode = !countUpMode;
            if (countUpMode) {
                elapsedCountUpSec = Math.max(0, totalSec - remainSec);
            } else {
                remainSec = Math.max(60, totalSec - elapsedCountUpSec);
            }
            btnMode.setText(countUpMode ? "正计时" : "倒计时");
            Toast.makeText(this, countUpMode ? "已切换为正计时（自由心流模式）" : "已切换为倒计时模式", Toast.LENGTH_SHORT).show();
            if (wasRunning) startTimer();
            else syncUI();
        });
        CraftViews.attachPressScale(btnMode);
        LinearLayout.LayoutParams modeLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        modeLp.setMargins(0, 0, dp(8), 0);
        top.addView(btnMode, modeLp);

        TextView sceneBtn = glassChip("画卷 · " + Themes.sceneAt(sceneIdx).name);
        sceneBtn.setOnClickListener(v -> {
            sceneIdx = (sceneIdx + 1) % Themes.SCENES.length;
            root.setBackground(new CraftViews.FullSceneDrawable(Themes.sceneAt(sceneIdx)));
            sceneBtn.setText("画卷 · " + Themes.sceneAt(sceneIdx).name);
        });
        CraftViews.attachPressScale(sceneBtn);
        top.addView(sceneBtn);

        // Inspirational Quote (Video 00:29)
        LinearLayout quoteBox = new LinearLayout(this);
        quoteBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qLp.setMargins(dp(8), dp(28), dp(8), dp(12));
        col.addView(quoteBox, qLp);

        TextView qMark = new TextView(this);
        qMark.setText("“");
        qMark.setTextSize(32);
        qMark.setTextColor(0xBBFFFFFF);
        qMark.setTypeface(Typeface.SERIF, Typeface.BOLD);
        quoteBox.addView(qMark);

        tvQuote = new TextView(this);
        tvQuote.setText(QUOTES[quoteIdx]);
        tvQuote.setTextSize(15);
        tvQuote.setTextColor(0xEEFFFFFF);
        tvQuote.setLineSpacing(dp(4), 1f);
        tvQuote.setOnClickListener(v -> {
            quoteIdx = (quoteIdx + 1) % QUOTES.length;
            tvQuote.setText(QUOTES[quoteIdx]);
        });
        quoteBox.addView(tvQuote);

        // Flexible center area
        View topSpring = new View(this);
        col.addView(topSpring, new LinearLayout.LayoutParams(1, 0, 1f));

        // Giant 236dp Luminous Ring
        ring = new CraftViews.ImmersiveRingView(this);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(dp(236), dp(236));
        ring.setOnClickListener(v -> {
            if (finished) showReflectionDialog();
            else if (running) pauseTimer();
            else startTimer();
        });
        col.addView(ring, rLp);

        tvTitle = new TextView(this);
        tvTitle.setText(taskTitle);
        tvTitle.setTextSize(18);
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tvTitle.setGravity(Gravity.CENTER);
        tvTitle.setPadding(dp(12), dp(20), dp(12), dp(4));
        col.addView(tvTitle);

        tvStatus = new TextView(this);
        tvStatus.setText("进行中");
        tvStatus.setTextSize(13);
        tvStatus.setTextColor(0xDDFFFFFF);
        tvStatus.setGravity(Gravity.CENTER);
        tvStatus.setPadding(dp(10), dp(4), dp(10), dp(4));
        tvStatus.setOnClickListener(v -> {
            if (!finished && !restMode && !countUpMode) showDurationQuickPicker();
        });
        col.addView(tvStatus);

        // Live ±5m Quick Time-Adjust Pills (visible during active countdown)
        adjustRow = new LinearLayout(this);
        adjustRow.setOrientation(LinearLayout.HORIZONTAL);
        adjustRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams adjLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        adjLp.setMargins(0, dp(14), 0, 0);
        col.addView(adjustRow, adjLp);

        TextView btnMinus5 = glassChip("− 5 分钟");
        btnMinus5.setOnClickListener(v -> adjustCountdownMinutes(-5));
        CraftViews.attachPressScale(btnMinus5);
        LinearLayout.LayoutParams m5Lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        m5Lp.setMargins(0, 0, dp(10), 0);
        adjustRow.addView(btnMinus5, m5Lp);

        TextView btnPlus5 = glassChip("＋ 5 分钟");
        btnPlus5.setOnClickListener(v -> adjustCountdownMinutes(5));
        CraftViews.attachPressScale(btnPlus5);
        adjustRow.addView(btnPlus5);

        // Post-Focus Rest / Reflection Quick Pills (visible when finished or resting)
        restRow = new LinearLayout(this);
        restRow.setOrientation(LinearLayout.HORIZONTAL);
        restRow.setGravity(Gravity.CENTER);
        restRow.setVisibility(View.GONE);
        LinearLayout.LayoutParams rrLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rrLp.setMargins(0, dp(14), 0, 0);
        col.addView(restRow, rrLp);

        TextView btnRest = glassChip("☕ 休息 5 分钟");
        btnRest.setOnClickListener(v -> startRestTimer());
        CraftViews.attachPressScale(btnRest);
        LinearLayout.LayoutParams rsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rsLp.setMargins(0, 0, dp(10), 0);
        restRow.addView(btnRest, rsLp);

        TextView btnWriteRef = glassChip("✎ 写一句心得");
        btnWriteRef.setOnClickListener(v -> showReflectionDialog());
        CraftViews.attachPressScale(btnWriteRef);
        restRow.addView(btnWriteRef);

        View botSpring = new View(this);
        col.addView(botSpring, new LinearLayout.LayoutParams(1, 0, 1.2f));

        // Bottom Frosted Control Capsule (pure vector icons stacked cleanly over centered labels)
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        GradientDrawable barBg = new GradientDrawable();
        barBg.setColor(0x28FFFFFF);
        barBg.setCornerRadius(dp(28));
        barBg.setStroke(dp(1), 0x45FFFFFF);
        bar.setBackground(barBg);
        bar.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.setMargins(dp(4), 0, dp(4), dp(8));
        col.addView(bar, bLp);

        icKeep = new CraftViews.ActionGlyphView(this, keepOn ? "sun" : "moon", Color.WHITE);
        btnKeep = dockIconAction(bar, icKeep, keepOn ? "常亮" : "自动", v -> {
            keepOn = !keepOn;
            Store.setKeepScreenOn(this, keepOn);
            if (keepOn) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            icKeep.update(keepOn ? "sun" : "moon", Color.WHITE);
            btnKeep.setText(keepOn ? "常亮" : "自动");
            Toast.makeText(this, keepOn ? "已开启专注屏幕常亮" : "已关闭屏幕常亮", Toast.LENGTH_SHORT).show();
        });

        icSound = new CraftViews.ActionGlyphView(this, "sound", Color.WHITE);
        btnSound = dockIconAction(bar, icSound, "白噪音", v -> showAmbientSoundSheet());

        icPlay = new CraftViews.ActionGlyphView(this, "pause", Color.WHITE);
        btnPlay = dockIconAction(bar, icPlay, "暂停", v -> {
            if (finished) showReflectionDialog();
            else if (running) pauseTimer();
            else startTimer();
        });

        dockIconAction(bar, new CraftViews.ActionGlyphView(this, "reset", Color.WHITE), "重置", v -> {
            finished = false;
            restMode = false;
            savedSessionId = null;
            sessionStartMs = 0L;
            pauseTimer();
            totalSec = focusMins * 60;
            remainSec = totalSec;
            elapsedCountUpSec = 0;
            syncUI();
        });

        dockIconAction(bar, new CraftViews.ActionGlyphView(this, "stop", Color.WHITE), "结束", v -> {
            if (finished) finish();
            else showStopOptionsDialog();
        });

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
                int pl = dp(24) + l, pt = dp(18) + t, pr = dp(24) + r, pb = dp(24) + b;
                if (col.getPaddingLeft() != pl || col.getPaddingTop() != pt
                        || col.getPaddingRight() != pr || col.getPaddingBottom() != pb) {
                    col.setPadding(pl, pt, pr, pb);
                }
            } catch (Throwable ignored) {}
            return in;
        });

        setContentView(root);
        root.requestApplyInsets();
        syncUI();
    }

    TextView glassChip(String label) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(12.5f);
        tv.setTextColor(Color.WHITE);
        tv.setIncludeFontPadding(false);
        tv.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x2EFFFFFF);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), 0x45FFFFFF);
        tv.setBackground(bg);
        tv.setPadding(dp(12), dp(7), dp(12), dp(7));
        return tv;
    }

    TextView dockIconAction(LinearLayout parent, CraftViews.ActionGlyphView icon, String label, View.OnClickListener click) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setPadding(dp(4), dp(6), dp(4), dp(6));
        item.setOnClickListener(click);
        CraftViews.attachPressScale(item);
        item.addView(icon, new LinearLayout.LayoutParams(dp(19), dp(19)));

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(11);
        tv.setTextColor(Color.WHITE);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setIncludeFontPadding(false);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(3), 0, 0);
        item.addView(tv, lp);

        parent.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return tv;
    }

    void adjustCountdownMinutes(int deltaMins) {
        if (finished || countUpMode || restMode) return;
        if (running) syncClockFromElapsed();
        int nextRemain = Math.max(60, Math.min(180 * 60, remainSec + deltaMins * 60));
        int appliedDelta = nextRemain - remainSec;
        remainSec = nextRemain;
        totalSec = Math.max(remainSec, totalSec + appliedDelta);
        focusMins = Math.max(1, Math.round(totalSec / 60f));
        if (running) targetEndElapsedMs = SystemClock.elapsedRealtime() + remainSec * 1000L;
        if (ring != null) ring.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        syncUI();
    }

    void startRestTimer() {
        finished = false;
        restMode = true;
        countUpMode = false;
        totalSec = 5 * 60;
        remainSec = totalSec;
        startTimer();
    }

    void startTimer() {
        if (finished) return;
        if (sessionStartMs == 0L && !restMode) sessionStartMs = System.currentTimeMillis();
        if (countUpMode && !restMode) {
            countUpBaseElapsedMs = SystemClock.elapsedRealtime() - elapsedCountUpSec * 1000L;
        } else {
            targetEndElapsedMs = SystemClock.elapsedRealtime() + remainSec * 1000L;
        }
        running = true;
        if (ring != null) ring.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (handler != null) {
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, 500);
        }
        syncUI();
    }

    void pauseTimer() {
        if (running) {
            if (countUpMode && !restMode) {
                elapsedCountUpSec = (int) Math.max(0L, (SystemClock.elapsedRealtime() - countUpBaseElapsedMs) / 1000L);
            } else if (targetEndElapsedMs > 0L) {
                long leftMs = Math.max(0L, targetEndElapsedMs - SystemClock.elapsedRealtime());
                remainSec = (int) Math.min(totalSec, (leftMs + 999L) / 1000L);
            }
        }
        running = false;
        if (ring != null) ring.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (handler != null) handler.removeCallbacks(tick);
        syncUI();
    }

    @Override protected void onResume() {
        super.onResume();
        if (running && !finished) {
            syncClockFromElapsed();
            if (running && handler != null) {
                handler.removeCallbacks(tick);
                handler.postDelayed(tick, 500);
            }
        }
    }

    void syncUI() {
        if (ring == null) return;
        ring.setBreathing(running && !finished);
        if (adjustRow != null) adjustRow.setVisibility(!finished && !countUpMode && !restMode ? View.VISIBLE : View.GONE);
        if (restRow != null) restRow.setVisibility(finished ? View.VISIBLE : View.GONE);
        if (finished) {
            ring.setState(1f, "已完成", "点击此处填写心得");
            tvStatus.setText("太棒了 · 本次专注已记入统计与日历");
            btnPlay.setText("写心得");
            if (icPlay != null) icPlay.update("pen", Color.WHITE);
        } else if (restMode) {
            float pct = 1f - ((float) remainSec / Math.max(1, totalSec));
            ring.setState(pct, Main.fmtMMSS(remainSec), running ? "休息中" : "已暂停休息");
            tvStatus.setText("放松双肩与双眼 · 点右下角结束可跳过休息");
            btnPlay.setText(running ? "暂停" : "继续");
            if (icPlay != null) icPlay.update(running ? "pause" : "play", Color.WHITE);
        } else if (countUpMode) {
            float pct = Math.min(1f, (float) (elapsedCountUpSec % 3600) / 3600f);
            ring.setState(Math.max(0.04f, pct), Main.fmtMMSS(elapsedCountUpSec), running ? "心流正计时" : "轻点继续");
            tvStatus.setText(running ? "正计时进行中 · 随时点结束归档" : "已暂停 · 轻点圆环继续");
            btnPlay.setText(running ? "暂停" : "继续");
            if (icPlay != null) icPlay.update(running ? "pause" : "play", Color.WHITE);
        } else {
            float pct = 1f - ((float) remainSec / Math.max(1, totalSec));
            ring.setState(pct, Main.fmtMMSS(remainSec), running ? "" : "轻点继续");
            tvStatus.setText(running ? ("进行中 · 目标 " + focusMins + " 分钟 ▾") : ("已暂停 · 目标 " + focusMins + " 分钟 ▾"));
            btnPlay.setText(running ? "暂停" : "继续");
            if (icPlay != null) icPlay.update(running ? "pause" : "play", Color.WHITE);
        }
        int sndColor = soundOn ? 0xFFA6F5C4 : Color.WHITE;
        btnSound.setText(soundOn ? AmbientAudio.labelOf(soundKey).split(" ")[0] : "白噪音");
        btnSound.setTextColor(sndColor);
        if (icSound != null) icSound.update("sound", sndColor);
    }

    void showDurationQuickPicker() {
        if (isFinishing() || isDestroyed()) return;
        Themes th = Themes.byKey(Store.getThemeKey(this));
        boolean lg = Store.isLiquidGlass(this);
        int[] mins = {10, 15, 25, 35, 45, 60};
        String[] labels = {"10 分钟（轻启动）", "15 分钟", "25 分钟（经典番茄）", "35 分钟", "45 分钟（深度心流）", "60 分钟"};
        int sel = -1;
        for (int i = 0; i < mins.length; i++) if (mins[i] == focusMins) { sel = i; break; }
        AlertDialog d = CraftViews.createGlassMenu(this, th, lg, "调整本次目标时长", labels, sel, which -> {
            focusMins = mins[which];
            totalSec = focusMins * 60;
            remainSec = totalSec;
            if (running) targetEndElapsedMs = SystemClock.elapsedRealtime() + remainSec * 1000L;
            syncUI();
        });
        trackDialog(d);
        d.show();
    }

    void completeSession(int elapsedSec) {
        pauseTimer();
        AmbientAudio.stop();
        soundOn = false;
        finished = true;
        AmbientAudio.playCompletionBell();
        if (ring != null) ring.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        long endMs = System.currentTimeMillis();
        long startMs = sessionStartMs > 0 ? sessionStartMs : (endMs - elapsedSec * 1000L);
        JSONObject saved = Store.recordFocusSession(this, taskId, taskTitle, taskTopic, startMs, endMs, Math.max(60, elapsedSec), "");
        if (saved != null) savedSessionId = saved.optString("id");
        GrowWidget.refreshAll(this);
        syncUI();
    }

    void showAmbientSoundSheet() {
        if (isFinishing() || isDestroyed()) return;
        Themes th = Themes.byKey(Store.getThemeKey(this));
        boolean lg = Store.isLiquidGlass(this);
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(18));
        sv.addView(box);

        // Header switch row (Video 00:35 "开启背景音")
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView hTitle = new TextView(this);
        hTitle.setText("专注轻音乐与白噪音");
        hTitle.setTextSize(17);
        hTitle.setTextColor(th.ink);
        hTitle.setTypeface(Typeface.DEFAULT_BOLD);
        hTitle.setIncludeFontPadding(false);
        head.addView(hTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        CraftViews.GlassSwitchView sw = new CraftViews.GlassSwitchView(this, soundOn, 0xFF4CD964, th.hairline);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(dp(48), dp(28));
        head.addView(sw, swLp);
        sw.setOnClickListener(v -> {
            soundOn = !soundOn;
            sw.setChecked(soundOn);
            if (soundOn) AmbientAudio.start(this, soundKey);
            else AmbientAudio.stop();
            syncUI();
        });

        TextView hint = new TextView(this);
        hint.setText("5 首网络精选轻音乐（CC-BY）+ 12 种离线乐曲/白噪音，断网自动回退离线钢琴");
        hint.setTextSize(12);
        hint.setTextColor(th.muted);
        hint.setPadding(0, dp(4), 0, dp(10));
        box.addView(hint);

        final TextView[] netTiles = new TextView[AmbientAudio.ONLINE_TRACKS.length];
        final TextView[] tiles = new TextView[AmbientAudio.SOUNDS.length];
        Runnable syncTiles = () -> {
            for (int i = 0; i < AmbientAudio.ONLINE_TRACKS.length; i++) {
                boolean sel = AmbientAudio.ONLINE_TRACKS[i][0].equals(soundKey) && soundOn;
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(14));
                bg.setColor(sel ? th.accentSoft : th.recessed);
                if (sel) bg.setStroke(dp(1.5f), th.accent);
                netTiles[i].setBackground(bg);
                netTiles[i].setTextColor(sel ? th.accent : th.ink);
            }
            for (int i = 0; i < AmbientAudio.SOUNDS.length; i++) {
                boolean sel = AmbientAudio.SOUNDS[i][0].equals(soundKey) && soundOn;
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(14));
                bg.setColor(sel ? th.accentSoft : th.recessed);
                if (sel) bg.setStroke(dp(1.5f), th.accent);
                tiles[i].setBackground(bg);
                tiles[i].setTextColor(sel ? th.accent : th.ink);
            }
        };

        TextView netLbl = new TextView(this);
        netLbl.setText("网络精选曲库（边缓冲边循环播放）");
        netLbl.setTextSize(12.5f);
        netLbl.setTextColor(th.accent);
        netLbl.setTypeface(Typeface.DEFAULT_BOLD);
        netLbl.setPadding(0, 0, 0, dp(8));
        box.addView(netLbl);

        for (int rowIdx = 0; rowIdx < AmbientAudio.ONLINE_TRACKS.length; rowIdx += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.setMargins(0, 0, 0, dp(8));
            box.addView(row, rLp);
            for (int c = 0; c < 2 && rowIdx + c < AmbientAudio.ONLINE_TRACKS.length; c++) {
                final int idx = rowIdx + c;
                TextView tile = new TextView(this);
                tile.setText(AmbientAudio.ONLINE_TRACKS[idx][1] + "\n" + AmbientAudio.ONLINE_TRACKS[idx][2]);
                tile.setTextSize(13);
                tile.setIncludeFontPadding(false);
                tile.setPadding(dp(14), dp(11), dp(14), dp(11));
                tile.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    soundKey = AmbientAudio.ONLINE_TRACKS[idx][0];
                    Store.setAmbientSound(this, soundKey);
                    soundOn = AmbientAudio.start(this, soundKey);
                    sw.setChecked(soundOn);
                    syncTiles.run();
                    syncUI();
                    Toast.makeText(this, "正在缓冲播放：" + AmbientAudio.ONLINE_TRACKS[idx][1], Toast.LENGTH_SHORT).show();
                });
                CraftViews.attachPressScale(tile);
                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c == 0 && rowIdx + 1 < AmbientAudio.ONLINE_TRACKS.length) tLp.setMargins(0, 0, dp(8), 0);
                row.addView(tile, tLp);
                netTiles[idx] = tile;
            }
        }

        TextView offLbl = new TextView(this);
        offLbl.setText("离线合成轻音乐与自然白噪音");
        offLbl.setTextSize(12.5f);
        offLbl.setTextColor(th.sub);
        offLbl.setTypeface(Typeface.DEFAULT_BOLD);
        offLbl.setPadding(0, dp(4), 0, dp(8));
        box.addView(offLbl);

        for (int rowIdx = 0; rowIdx < AmbientAudio.SOUNDS.length; rowIdx += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.setMargins(0, 0, 0, dp(8));
            box.addView(row, rLp);
            for (int c = 0; c < 2 && rowIdx + c < AmbientAudio.SOUNDS.length; c++) {
                final int idx = rowIdx + c;
                TextView tile = new TextView(this);
                tile.setText(AmbientAudio.SOUNDS[idx][1] + "\n" + AmbientAudio.SOUNDS[idx][2]);
                tile.setTextSize(13);
                tile.setPadding(dp(14), dp(12), dp(14), dp(12));
                tile.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    soundKey = AmbientAudio.SOUNDS[idx][0];
                    Store.setAmbientSound(this, soundKey);
                    soundOn = true;
                    sw.setChecked(true);
                    AmbientAudio.start(soundKey);
                    syncTiles.run();
                    syncUI();
                });
                CraftViews.attachPressScale(tile);
                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c == 0) tLp.setMargins(0, 0, dp(8), 0);
                row.addView(tile, tLp);
                tiles[idx] = tile;
            }
        }
        syncTiles.run();

        // Local Music Row (play imported MP3/M4A/FLAC or pick from phone)
        String customName = Store.getCustomMusicName(this);
        boolean hasCustom = !Store.getCustomMusicUri(this).isEmpty();
        LinearLayout localRow = new LinearLayout(this);
        localRow.setOrientation(LinearLayout.HORIZONTAL);
        localRow.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable locBg = new GradientDrawable();
        locBg.setCornerRadius(dp(14));
        boolean customSel = hasCustom && "custom".equals(soundKey) && soundOn;
        locBg.setColor(customSel ? th.accentSoft : th.recessed);
        if (customSel) locBg.setStroke(dp(1.5f), th.accent);
        localRow.setBackground(locBg);
        localRow.setPadding(dp(14), dp(10), dp(10), dp(10));
        LinearLayout.LayoutParams locLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        locLp.setMargins(0, dp(2), 0, dp(8));
        box.addView(localRow, locLp);

        TextView tvLocal = new TextView(this);
        tvLocal.setText(hasCustom ? ("本地音乐 · " + (customName.isEmpty() ? "已选曲目" : customName)) : "导入手机本地音乐（MP3 / M4A / FLAC）");
        tvLocal.setTextSize(13);
        tvLocal.setTextColor(customSel ? th.accent : th.ink);
        tvLocal.setTypeface(customSel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tvLocal.setSingleLine(true);
        tvLocal.setIncludeFontPadding(false);
        localRow.addView(tvLocal, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (hasCustom) {
            localRow.setOnClickListener(v -> {
                soundKey = "custom";
                Store.setAmbientSound(this, "custom");
                soundOn = AmbientAudio.start(this, "custom");
                sw.setChecked(soundOn);
                syncTiles.run();
                syncUI();
                if (!soundOn) Toast.makeText(this, "无法读取该音乐文件，请重新导入", Toast.LENGTH_SHORT).show();
            });
        }

        TextView pickBtn = new TextView(this);
        pickBtn.setText(hasCustom ? "更换曲目" : "选择文件");
        pickBtn.setTextSize(12);
        pickBtn.setTextColor(th.accent);
        pickBtn.setTypeface(Typeface.DEFAULT_BOLD);
        pickBtn.setIncludeFontPadding(false);
        GradientDrawable pbBg = new GradientDrawable();
        pbBg.setColor(th.accentSoft);
        pbBg.setCornerRadius(dp(10));
        pickBtn.setBackground(pbBg);
        pickBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        pickBtn.setOnClickListener(v -> {
            try {
                Intent pi = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("audio/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                startActivityForResult(pi, REQ_PICK_MUSIC);
            } catch (Throwable e) {
                Toast.makeText(this, "无法打开音频文件选择器", Toast.LENGTH_SHORT).show();
            }
        });
        CraftViews.attachPressScale(pickBtn);
        localRow.addView(pickBtn);

        // Ambient sound independent volume slider
        LinearLayout volRow = new LinearLayout(this);
        volRow.setOrientation(LinearLayout.HORIZONTAL);
        volRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams vLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vLp.setMargins(0, dp(8), 0, dp(14));
        box.addView(volRow, vLp);

        TextView volLbl = new TextView(this);
        volLbl.setText("背景音量");
        volLbl.setTextSize(12.5f);
        volLbl.setTextColor(th.sub);
        volRow.addView(volLbl);

        SeekBar sb = new SeekBar(this);
        sb.setMax(90);
        sb.setProgress(Math.max(0, Math.min(90, Math.round((AmbientAudio.getGain() - 0.05f) * 100f))));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (fromUser) AmbientAudio.setGain(0.05f + progress / 100f);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sbLp.setMargins(dp(10), 0, 0, 0);
        volRow.addView(sb, sbLp);

        final AlertDialog d = CraftViews.createGlassSheet(this, th, lg, sv, true, true);
        TextView doneBtn = new TextView(this);
        doneBtn.setText("收起");
        doneBtn.setTextSize(14);
        doneBtn.setTextColor(th.onAccent);
        doneBtn.setTypeface(Typeface.DEFAULT_BOLD);
        doneBtn.setGravity(Gravity.CENTER);
        GradientDrawable doneBg = new GradientDrawable();
        doneBg.setColor(th.accent);
        doneBg.setCornerRadius(dp(14));
        doneBtn.setBackground(doneBg);
        doneBtn.setPadding(dp(14), dp(11), dp(14), dp(11));
        doneBtn.setOnClickListener(v -> d.dismiss());
        CraftViews.attachPressScale(doneBtn);
        box.addView(doneBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        trackDialog(d);
        d.show();
    }

    void showStopOptionsDialog() {
        if (isFinishing() || isDestroyed()) return;
        Themes th = Themes.byKey(Store.getThemeKey(this));
        boolean lg = Store.isLiquidGlass(this);
        if (restMode) {
            AlertDialog d = CraftViews.createGlassMenu(this, th, lg, "正在休息中", new String[]{"跳过当前休息计时", "继续休息"}, -1, which -> {
                if (which == 0) {
                    pauseTimer();
                    restMode = false;
                    finished = true;
                    syncUI();
                }
            });
            trackDialog(d);
            d.show();
            return;
        }
        if (running) syncClockFromElapsed();
        int elapsed = countUpMode ? elapsedCountUpSec : Math.max(0, totalSec - remainSec);
        String[] opts = {"提前完成计时（记入本次专注）", "放弃当前计时", "继续专注"};
        AlertDialog d = CraftViews.createGlassMenu(this, th, lg, "结束本次专注？", opts, -1, which -> {
            if (which == 0) {
                completeSession(Math.max(60, elapsed));
            } else if (which == 1) {
                pauseTimer();
                AmbientAudio.stop();
                finish();
            }
        });
        trackDialog(d);
        d.show();
    }

    void showReflectionDialog() {
        if (isFinishing() || isDestroyed()) return;
        Themes th = Themes.byKey(Store.getThemeKey(this));
        boolean lg = Store.isLiquidGlass(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(18));

        TextView title = new TextView(this);
        title.setText("填写本次专注心得");
        title.setTextSize(17.5f);
        title.setTextColor(th.ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(title);

        TextView lbl = new TextView(this);
        lbl.setText("记下一句刚才专注时的感受或收获，将同步归档到「手记」与日历记录：");
        lbl.setTextSize(12.5f);
        lbl.setTextColor(th.sub);
        lbl.setPadding(0, dp(6), 0, 0);
        box.addView(lbl);

        EditText et = new EditText(this);
        et.setMinLines(3);
        et.setGravity(Gravity.TOP | Gravity.START);
        et.setHint("例如：前十分钟略微浮躁，进入状态后非常顺畅…");
        et.setTextColor(th.ink);
        et.setHintTextColor(th.muted);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(th.recessed);
        bg.setCornerRadius(dp(12));
        et.setBackground(bg);
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(10), 0, dp(14));
        box.addView(et, lp);

        LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(acts);

        final AlertDialog d = CraftViews.createGlassSheet(this, th, lg, box, true, true);

        TextView skip = new TextView(this);
        skip.setText("先不写");
        skip.setTextSize(13.5f);
        skip.setTextColor(th.sub);
        skip.setTypeface(Typeface.DEFAULT_BOLD);
        skip.setGravity(Gravity.CENTER);
        GradientDrawable sbg = new GradientDrawable();
        sbg.setColor(th.recessed);
        sbg.setCornerRadius(dp(14));
        skip.setBackground(sbg);
        skip.setPadding(dp(14), dp(11), dp(14), dp(11));
        skip.setOnClickListener(v -> { d.dismiss(); finish(); });
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sLp.setMargins(0, 0, dp(10), 0);
        acts.addView(skip, sLp);

        TextView save = new TextView(this);
        save.setText("保存心得");
        save.setTextSize(13.5f);
        save.setTextColor(th.onAccent);
        save.setTypeface(Typeface.DEFAULT_BOLD);
        save.setGravity(Gravity.CENTER);
        GradientDrawable okbg = new GradientDrawable();
        okbg.setColor(th.accent);
        okbg.setCornerRadius(dp(14));
        save.setBackground(okbg);
        save.setPadding(dp(14), dp(11), dp(14), dp(11));
        save.setOnClickListener(v -> {
            String txt = et.getText().toString().trim();
            if (!txt.isEmpty()) {
                try {
                    if (savedSessionId != null) {
                        String raw = Store.sessionsDb(this).getString(savedSessionId, null);
                        if (raw != null) {
                            JSONObject s = new JSONObject(raw).put("reflection", txt);
                            Store.saveSession(this, s);
                        }
                    }
                    JSONObject exp = new JSONObject()
                        .put("id", UUID.randomUUID().toString())
                        .put("createdAt", System.currentTimeMillis())
                        .put("date", Store.todayDate())
                        .put("range", Store.formatRange(Math.max(1, (totalSec - remainSec) / 60)))
                        .put("topic", taskTopic)
                        .put("mood", "笃定")
                        .put("title", txt.length() > 24 ? txt.substring(0, 24) + "…" : txt)
                        .put("body", txt)
                        .put("fromTask", taskTitle)
                        .put("photos", new org.json.JSONArray());
                    Store.saveExperience(this, exp);
                    Toast.makeText(this, "心得已记入专注历史与经历手记", Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) {}
            }
            d.dismiss();
            finish();
        });
        CraftViews.attachPressScale(save);
        acts.addView(save, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));

        trackDialog(d);
        d.show();
    }

    void handleExitRequest() {
        if (finished || !running) {
            AmbientAudio.stop();
            finish();
        } else {
            showStopOptionsDialog();
        }
    }

    @Override protected void onActivityResult(int reqCode, int resCode, Intent data) {
        super.onActivityResult(reqCode, resCode, data);
        if (reqCode == REQ_PICK_MUSIC && resCode == RESULT_OK && data != null && data.getData() != null) {
            android.net.Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) {}
            String name = AmbientAudio.queryDisplayName(this, uri);
            Store.setCustomMusic(this, uri.toString(), name);
            soundKey = "custom";
            Store.setAmbientSound(this, "custom");
            soundOn = AmbientAudio.start(this, "custom");
            if (activeDialog != null && activeDialog.isShowing()) {
                try { activeDialog.dismiss(); } catch (Throwable ignored) {}
            }
            syncUI();
            Toast.makeText(this, soundOn ? ("正在循环播放：" + name) : "读取音乐失败", Toast.LENGTH_SHORT).show();
        }
    }

    @Override public void onBackPressed() { handleExitRequest(); }

    @Override protected void onDestroy() {
        if (handler != null) handler.removeCallbacks(tick);
        AmbientAudio.stop();
        if (activeDialog != null && activeDialog.isShowing()) {
            try { activeDialog.dismiss(); } catch (Throwable ignored) {}
        }
        activeDialog = null;
        super.onDestroy();
    }
}
