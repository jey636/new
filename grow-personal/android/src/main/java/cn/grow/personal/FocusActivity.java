package cn.grow.personal;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.util.*;

/**
 * Full-Screen Immersive Focus Timer Activity (Video 00:29-00:41):
 * Scenic sky backdrop + daily calm quote + giant 230dp luminous ring +
 * offline/online/local focus music and soundscapes + early finish / reflection capture.
 */
public class FocusActivity extends Activity {
    static final int REQ_PICK_MUSIC = 201;
    static final String[] QUOTES = {
        "千里之行，始于足下。",
        "把注意力轻轻放回此刻的呼吸与手头这一件事。",
        "不必一次做完，只需安静地走完这一段专注。",
        "慢一点，反而更容易听见内心的节律。",
        "专注，是给自己时间最温柔的尊重。"
    };

    String taskId, taskTitle, taskTopic;
    int focusMins = 25;
    int sceneIdx = 0;
    int quoteIdx = 0;
    int totalSec, remainSec;
    int elapsedCountUpSec = 0;
    long sessionStartMs = 0L;
    long activeMs, resumedAt;
    TextView upcoming;
    JSONObject nextTask;
    long targetEndElapsedMs = 0L;
    long countUpBaseElapsedMs = 0L;
    boolean countUpMode = false;
    boolean restMode = false;
    boolean running = false;
    boolean finished = false;
    boolean keepOn = true;
    boolean soundOn = false;
    boolean breathGuideOn = false;
    long breathStartElapsedMs = 0L;
    String soundKey;
    FocusAudio focusAudio;
    Runnable refreshSoundSheet;
    JSONObject savedSession;
    PendingIntent backgroundAlert;
    boolean away;
    String completionSummary;

    FrameLayout root;
    CraftViews.ImmersiveRingView ring;
    LinearLayout adjustRow, restRow;
    TextView tvQuote, tvTitle, tvStatus, tvBreathCue, btnBreath, btnMode, btnPlay, btnKeep, btnSound;
    CraftViews.ActionGlyphView icKeep, icSound, icPlay;
    Handler handler;
    Dialog activeDialog;

    final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running || isFinishing() || isDestroyed()) return;
            syncClockFromElapsed();
            updateBreathCue();
            if (running && handler != null) handler.postDelayed(this, 500);
        }
    };

    void updateBreathCue() {
        if (tvBreathCue == null) return;
        if (!breathGuideOn || finished || !running) {
            tvBreathCue.setVisibility(View.GONE);
            return;
        }
        long elapsed = Math.max(0L, SystemClock.elapsedRealtime() - breathStartElapsedMs);
        long phaseMs = elapsed % 14000L;
        String cue;
        float alpha;
        if (phaseMs < 4000L) {
            int sec = 4 - (int) (phaseMs / 1000L);
            cue = "吸气 " + sec + "s · 缓慢沉入";
            alpha = 0.74f + 0.26f * (phaseMs / 4000f);
        } else if (phaseMs < 8000L) {
            int sec = 4 - (int) ((phaseMs - 4000L) / 1000L);
            cue = "屏息 " + sec + "s · 稳住当下";
            alpha = 1.0f;
        } else {
            int sec = 6 - (int) ((phaseMs - 8000L) / 1000L);
            cue = "缓呼 " + sec + "s · 放下杂念";
            alpha = 1.0f - 0.26f * ((phaseMs - 8000L) / 6000f);
        }
        tvBreathCue.setVisibility(View.VISIBLE);
        tvBreathCue.setText(cue);
        tvBreathCue.setAlpha(alpha);
    }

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
                focusAudio.stop();
                soundOn = false;
                restMode = false;
                finished = true;
                if (!away) AmbientAudio.playCompletionBell();
                if (ring != null) ring.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                Toast.makeText(this, "休息结束，神清气爽", Toast.LENGTH_SHORT).show();
                syncUI();
            } else {
                completeSession();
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
        focusAudio = new FocusAudio(this, () -> {
            soundOn = false;
            syncUI();
            if (refreshSoundSheet != null) refreshSoundSheet.run();
        });
        quoteIdx = Math.abs((int) (System.currentTimeMillis() / 60000L)) % QUOTES.length;

        if (keepOn) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT < 35) {
            try {
                getWindow().setStatusBarColor(0xFF203B4B);
                getWindow().setNavigationBarColor(0xFF172F3D);
            } catch (Throwable ignored) {}
        }

        buildUI();
        // Auto-start countdown cleanly just like tapping "开始" in Video 00:29 -> 00:30
        startTimer();
    }

    void trackDialog(Dialog d) {
        if (activeDialog != null && activeDialog.isShowing()) {
            try { activeDialog.dismiss(); } catch (Throwable ignored) {}
        }
        activeDialog = d;
    }

    void buildUI() {
        root = new FrameLayout(this);
        root.setBackground(new CraftViews.FullSceneDrawable(Themes.sceneAt(sceneIdx)));

        LinearLayout frame = new LinearLayout(this);
        frame.setOrientation(LinearLayout.VERTICAL);
        root.addView(frame, new FrameLayout.LayoutParams(-1, -1));
        ScrollView viewport = new ScrollView(this);
        viewport.setFillViewport(true);
        viewport.setVerticalScrollBarEnabled(false);
        frame.addView(viewport, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        viewport.addView(col, new ScrollView.LayoutParams(-1, -2));
        boolean compact = getResources().getConfiguration().screenWidthDp < 380;
        int inset = dp(compact ? 10 : 20);
        frame.setPadding(inset, dp(12), inset, dp(10));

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
            if (wasRunning) syncClockFromElapsed();
            if (finished) return;
            if (wasRunning) pauseTimer();
            countUpMode = !countUpMode;
            if (countUpMode) {
                elapsedCountUpSec = activeSeconds();
            } else {
                remainSec = Math.max(1, totalSec - activeSeconds());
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
        sceneBtn.setContentDescription("选择专注画卷");
        sceneBtn.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            AlertDialog picker = CraftViews.scenePicker(this, Themes.byKey(Store.getThemeKey(this)),
                    Store.isLiquidGlass(this), sceneIdx, selected -> {
                sceneIdx = selected;
                sceneBtn.setText("画卷 · " + Themes.sceneAt(sceneIdx).name);
                if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
                    View veil = new View(this);
                    veil.setBackground(root.getBackground());
                    veil.setClickable(false);
                    veil.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    root.setBackground(new CraftViews.FullSceneDrawable(Themes.sceneAt(sceneIdx)));
                    root.addView(veil, 0, new FrameLayout.LayoutParams(-1, -1));
                    veil.animate().alpha(0f).setDuration(320).setInterpolator(CraftViews.CALM_EASE)
                        .withEndAction(() -> root.removeView(veil)).start();
                } else {
                    root.setBackground(new CraftViews.FullSceneDrawable(Themes.sceneAt(sceneIdx)));
                }
            });
            trackDialog(picker);
            picker.show();
        });
        CraftViews.attachPressScale(sceneBtn);
        sceneBtn.setSingleLine(true);
        sceneBtn.setEllipsize(android.text.TextUtils.TruncateAt.END);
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
        tvTitle.setMaxLines(2);
        tvTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tvTitle.setTextSize(18);
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tvTitle.setGravity(Gravity.CENTER);
        tvTitle.setPadding(dp(12), dp(20), dp(12), dp(4));
        col.addView(tvTitle);

        Intent source = getIntent();
        nextTask = TaskQueue.next(this, taskId, source.getIntExtra("filter", 0),
                source.hasExtra("set") ? source.getStringExtra("set") : "");
        {
            upcoming = glassChip("");
            upcoming.setVisibility(nextTask == null ? View.GONE : View.VISIBLE);
            upcoming.setMaxLines(2);
            upcoming.setEllipsize(android.text.TextUtils.TruncateAt.END);
            upcoming.setMinHeight(dp(44));
            upcoming.setOnClickListener(v -> previewNext());
            LinearLayout.LayoutParams nextLp = new LinearLayout.LayoutParams(-1, -2);
            nextLp.setMargins(dp(12), dp(6), dp(12), dp(4));
            col.addView(upcoming, nextLp);
        }

        tvStatus = new TextView(this);
        tvStatus.setText("进行中");
        tvStatus.setTextSize(13);
        tvStatus.setTextColor(0xDDFFFFFF);
        tvStatus.setGravity(Gravity.CENTER);
        tvStatus.setPadding(dp(10), dp(4), dp(10), dp(4));
        tvStatus.setMinHeight(dp(40));
        tvStatus.setOnClickListener(v -> {
            if (!finished && !restMode && !countUpMode) showDurationQuickPicker();
        });
        col.addView(tvStatus);

        tvBreathCue = new TextView(this);
        tvBreathCue.setTextSize(12.5f);
        tvBreathCue.setTextColor(0xF2FFFFFF);
        tvBreathCue.setFontFeatureSettings("tnum");
        tvBreathCue.setGravity(Gravity.CENTER);
        tvBreathCue.setPadding(dp(14), dp(5), dp(14), dp(5));
        GradientDrawable cueBg = new GradientDrawable();
        cueBg.setColor(0x28FFFFFF);
        cueBg.setCornerRadius(dp(14));
        tvBreathCue.setBackground(cueBg);
        tvBreathCue.setVisibility(View.GONE);
        LinearLayout.LayoutParams cueLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cueLp.setMargins(0, dp(8), 0, 0);
        col.addView(tvBreathCue, cueLp);

        // Live ±5m Quick Time-Adjust Pills + 4-4-6 Breath Guide Toggle
        adjustRow = new LinearLayout(this);
        adjustRow.setOrientation(LinearLayout.HORIZONTAL);
        adjustRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams adjLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        adjLp.setMargins(0, dp(14), 0, 0);
        col.addView(adjustRow, adjLp);

        TextView btnMinus5 = glassChip("− 5 分");
        btnMinus5.setOnClickListener(v -> adjustCountdownMinutes(-5));
        CraftViews.attachPressScale(btnMinus5);
        LinearLayout.LayoutParams m5Lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        m5Lp.setMargins(0, 0, dp(8), 0);
        adjustRow.addView(btnMinus5, m5Lp);

        TextView btnPlus5 = glassChip("＋ 5 分");
        btnPlus5.setOnClickListener(v -> adjustCountdownMinutes(5));
        CraftViews.attachPressScale(btnPlus5);
        LinearLayout.LayoutParams p5Lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p5Lp.setMargins(0, 0, dp(8), 0);
        adjustRow.addView(btnPlus5, p5Lp);

        btnBreath = glassChip("呼吸 · 关");
        btnBreath.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            breathGuideOn = !breathGuideOn;
            breathStartElapsedMs = SystemClock.elapsedRealtime();
            btnBreath.setText(breathGuideOn ? "呼吸 · 4-4-6" : "呼吸 · 关");
            updateBreathCue();
            Toast.makeText(this, breathGuideOn ? "已开启 4-4-6 静心呼吸引导" : "已关闭呼吸引导", Toast.LENGTH_SHORT).show();
        });
        CraftViews.attachPressScale(btnBreath);
        adjustRow.addView(btnBreath);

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
        bar.setBackground(new CraftViews.LiquidGlassDrawable(0x2AFFFFFF, 0x52FFFFFF, dp(28), dp(1), true, true));
        bar.setElevation(dp(8));
        bar.setPadding(dp(2), dp(6), dp(2), dp(6));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.setMargins(dp(4), 0, dp(4), dp(8));
        frame.addView(bar, bLp);
        viewport.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            int height = b - t;
            quoteBox.setVisibility(height < dp(685) ? View.GONE : View.VISIBLE);
            int size = Math.max(dp(140), Math.min(dp(236), height - dp(305)));
            if (rLp.height != size) {
                rLp.height = rLp.width = size;
                ring.setLayoutParams(rLp);
            }
        });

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
        btnSound = dockIconAction(bar, icSound, "音乐", v -> showAmbientSoundSheet());

        dockIconAction(bar, new CraftViews.ActionGlyphView(this, "pen", Color.WHITE), "快记", v -> {
            if (isFinishing() || isDestroyed()) return;
            int filter = source.getIntExtra("filter", 0);
            String setId = source.hasExtra("set") ? source.getStringExtra("set") : "";
            AlertDialog sheet = QuickCapture.sheet(this, Themes.byKey(Store.getThemeKey(this)), taskId, setId,
                    filter == TaskQueue.TODAY ? Store.todayDate() : "", () -> {
                nextTask = TaskQueue.next(this, taskId, filter, setId);
                upcoming.setVisibility(nextTask == null ? View.GONE : View.VISIBLE);
                syncUI();
            });
            trackDialog(sheet);
            sheet.show();
        });

        icPlay = new CraftViews.ActionGlyphView(this, "pause", Color.WHITE);
        btnPlay = dockIconAction(bar, icPlay, "暂停", v -> {
            if (finished) showReflectionDialog();
            else if (running) pauseTimer();
            else startTimer();
        });

        dockIconAction(bar, new CraftViews.ActionGlyphView(this, "reset", Color.WHITE), "重置", v -> {
            if (restMode || finished || sessionStartMs == 0L) {
                resetTimer();
                return;
            }
            AlertDialog confirm = CraftViews.createGlassMenu(this, Themes.byKey(Store.getThemeKey(this)),
                    Store.isLiquidGlass(this), "重置前保留这段专注吗？",
                    new String[]{"记录并重置", "放弃并重置", "继续专注"}, -1, which -> {
                if (finished || which == 2) return;
                if (which == 0) {
                    completeSession();
                    if (savedSession == null) return;
                }
                resetTimer();
            });
            trackDialog(confirm);
            confirm.show();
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
                int pl = inset + l, pt = dp(12) + t, pr = inset + r, pb = dp(10) + b;
                if (frame.getPaddingLeft() != pl || frame.getPaddingTop() != pt
                        || frame.getPaddingRight() != pr || frame.getPaddingBottom() != pb) {
                    frame.setPadding(pl, pt, pr, pb);
                }
            } catch (Throwable ignored) {}
            return in;
        });

        setContentView(root);
        root.requestApplyInsets();
        syncUI();
    }

    void previewNext() {
        if (nextTask == null || isFinishing()) return;
        int mins = Math.max(1, nextTask.optInt("focusMins", Store.getDefaultFocusMins(this)));
        String detail = nextTask.optString("title") + "\n" + nextTask.optString("topic", "专注") + "  ·  " + mins + " 分钟";
        if (nextTask.optBoolean("hasDeadline", true) && nextTask.optLong("end") > 0)
            detail += "\n截止 " + Main.time(nextTask.optLong("end"));
        boolean canStart = finished && savedSession != null;
        String[] actions = canStart ? new String[]{"开始下一项", "关闭"} : new String[]{"关闭"};
        AlertDialog dialog = CraftViews.createGlassMenu(this, Themes.byKey(Store.getThemeKey(this)),
                Store.isLiquidGlass(this), "接下来\n" + detail, actions, -1, choice -> {
            if (!canStart || choice != 0) return;
            Intent next = new Intent(getIntent())
                .putExtra("taskId", nextTask.optString("id"))
                .putExtra("taskTitle", nextTask.optString("title"))
                .putExtra("taskTopic", nextTask.optString("topic", "专注"))
                .putExtra("focusMins", mins)
                .putExtra("scene", nextTask.optInt("scene", 0));
            startActivity(next);
            finish();
        });
        trackDialog(dialog);
        dialog.show();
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
        item.setPadding(dp(1), dp(6), dp(1), dp(6));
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
        if (finished) return;
        int nextRemain = Math.max(60, Math.min(180 * 60, remainSec + deltaMins * 60));
        int appliedDelta = nextRemain - remainSec;
        remainSec = nextRemain;
        totalSec = Math.max(remainSec, totalSec + appliedDelta);
        focusMins = Math.max(1, Math.round(totalSec / 60f));
        if (running) targetEndElapsedMs = SystemClock.elapsedRealtime() + remainSec * 1000L - activeMillis() % 1000L;
        if (ring != null) ring.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        syncUI();
    }

    void resetTimer() {
        pauseTimer();
        finished = restMode = false;
        savedSession = null;
        tvQuote.setText(QUOTES[quoteIdx]);
        ring.setContentDescription(null);
        sessionStartMs = activeMs = 0L;
        totalSec = remainSec = focusMins * 60;
        elapsedCountUpSec = 0;
        btnMode.setText(countUpMode ? "正计时" : "倒计时");
        syncUI();
    }

    void startRestTimer() {
        finished = false;
        restMode = true;
        countUpMode = false;
        btnMode.setText("倒计时");
        totalSec = 5 * 60;
        remainSec = totalSec;
        startTimer();
    }

    long activeMillis() {
        if (!running || restMode) return activeMs;
        long now = SystemClock.elapsedRealtime();
        return activeMs + Math.max(0L, (countUpMode ? now : Math.min(now, targetEndElapsedMs)) - resumedAt);
    }

    int activeSeconds() { return (int) (activeMillis() / 1000L); }

    void startTimer() {
        if (finished || running) return;
        resumedAt = SystemClock.elapsedRealtime();
        if (sessionStartMs == 0L && !restMode) sessionStartMs = System.currentTimeMillis();
        if (countUpMode && !restMode) {
            countUpBaseElapsedMs = resumedAt - activeMs;
        } else {
            targetEndElapsedMs = resumedAt + remainSec * 1000L - (restMode ? 0L : activeMs % 1000L);
        }
        running = true;
        if (soundOn) focusAudio.play(soundKey);
        if (ring != null) ring.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (handler != null) {
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, 500);
        }
        syncUI();
    }

    void pauseTimer() {
        if (running) {
            activeMs = activeMillis();
            if (countUpMode && !restMode) {
                elapsedCountUpSec = (int) Math.max(0L, (SystemClock.elapsedRealtime() - countUpBaseElapsedMs) / 1000L);
            } else if (targetEndElapsedMs > 0L) {
                long leftMs = Math.max(0L, targetEndElapsedMs - SystemClock.elapsedRealtime());
                remainSec = (int) Math.min(totalSec, (leftMs + 999L) / 1000L);
            }
        }
        running = false;
        focusAudio.pause();
        if (ring != null) ring.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (handler != null) handler.removeCallbacks(tick);
        syncUI();
    }

    @Override protected void onStop() {
        super.onStop();
        away = true;
        if (!isFinishing() && running && !finished && (!countUpMode || restMode)) {
            backgroundAlert = Alarms.scheduleFocusEnd(this, targetEndElapsedMs, taskTitle, restMode);
        }
    }

    private void cancelBackgroundAlert() {
        if (backgroundAlert == null) return;
        AlarmManager alarms = getSystemService(AlarmManager.class);
        if (alarms != null) alarms.cancel(backgroundAlert);
        backgroundAlert.cancel();
        backgroundAlert = null;
    }

    @Override protected void onResume() {
        super.onResume();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (away && nm != null) nm.cancel("focus", 5);
        cancelBackgroundAlert();
        away = false;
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
        if (upcoming != null && nextTask != null) {
            String label = (finished && savedSession != null ? "开始下一项  ›  " : "接下来  ·  ") + nextTask.optString("title");
            if (!label.contentEquals(upcoming.getText())) upcoming.setText(label);
        }
        ring.setBreathing(running && !finished);
        if (adjustRow != null) adjustRow.setVisibility(!finished && !countUpMode && !restMode ? View.VISIBLE : View.GONE);
        if (restRow != null) restRow.setVisibility(finished ? View.VISIBLE : View.GONE);
        if (finished) {
            ring.setState(1f, "已完成", "点击此处填写心得");
            ring.setContentDescription("专注完成");
            tvStatus.setText(savedSession != null ? completionSummary : "专注记录保存失败，请检查存储空间");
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
        if (finished && refreshSoundSheet != null && activeDialog != null) activeDialog.dismiss();
        ((View) btnSound.getParent()).setEnabled(!finished);
        ((View) btnSound.getParent()).setAlpha(finished ? 0.5f : 1f);
        int sndColor = soundOn && running ? 0xFFA6F5C4 : Color.WHITE;
        btnSound.setText(soundOn ? (running ? "播放中" : "已选曲") : "音乐");
        btnSound.setTextColor(sndColor);
        ((View) btnSound.getParent()).setContentDescription(soundOn ? "专注音乐 · " + AmbientAudio.labelOf(this, soundKey) : "选择专注音乐");
        if (icSound != null) icSound.update("sound", sndColor);
        updateBreathCue();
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
            long left = totalSec * 1000L - activeMillis();
            if (left <= 0) { completeSession(); return; }
            remainSec = (int) ((left + 999L) / 1000L);
            if (running) targetEndElapsedMs = SystemClock.elapsedRealtime() + left;
            syncUI();
        });
        trackDialog(d);
        d.show();
    }

    void completeSession() {
        if (finished) return;
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        long overrun = !countUpMode && running ? Math.max(0L, SystemClock.elapsedRealtime() - targetEndElapsedMs) : 0;
        pauseTimer();
        focusAudio.stop();
        soundOn = false;
        finished = true;
        if (!away) AmbientAudio.playCompletionBell();
        if (ring != null) ring.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        int elapsedSec = Math.max(1, activeSeconds());
        long endMs = System.currentTimeMillis() - overrun;
        long startMs = sessionStartMs > 0 ? sessionStartMs : (endMs - elapsedSec * 1000L);
        JSONObject saved = Store.recordFocusSession(this, taskId, taskTitle, taskTopic, startMs, endMs, elapsedSec, "");
        savedSession = saved;
        Store.GlobalStats stats = Store.computeGlobalStats(this, 0);
        String duration = Store.formatSeconds(elapsedSec);
        completionSummary = "本次 " + duration + "  ·  今天第 " + stats.todayCount + " 次  ·  连续 " + stats.streakDays + " 天";
        if (saved != null && !Store.todayDate().equals(saved.optString("date"))) completionSummary = "本次 " + duration + "  ·  " + saved.optString("date");
        GrowWidget.refreshAll(this);
        syncUI();
        if (saved != null) {
            tvQuote.setText("完成了一段专注。今天已累计 " + Store.formatSeconds(stats.todaySec) + "。");
            if (!away) {
                tvStatus.announceForAccessibility("专注完成。" + completionSummary);
                tvStatus.setScaleX(0.93f);
                tvStatus.setScaleY(0.93f);
                tvStatus.animate().scaleX(1f).scaleY(1f).setDuration(280).start();
            }
        }
    }

    void setSoundEnabled(boolean enabled) {
        soundOn = enabled && !finished;
        if (!soundOn) focusAudio.stop();
        else if (running) focusAudio.play(soundKey);
        syncUI();
        if (refreshSoundSheet != null) refreshSoundSheet.run();
    }

    void showAmbientSoundSheet() {
        if (isFinishing() || isDestroyed() || finished) return;
        Themes th = Themes.byKey(Store.getThemeKey(this));
        boolean lg = Store.isLiquidGlass(this);
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(18));
        sv.addView(box);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView hTitle = new TextView(this);
        hTitle.setText("专注音乐");
        hTitle.setTextSize(17);
        hTitle.setTextColor(th.ink);
        hTitle.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(hTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        CraftViews.GlassSwitchView sw = new CraftViews.GlassSwitchView(this, soundOn, th.accent, th.hairline);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(dp(48), dp(28));
        head.addView(sw, swLp);
        TextView hint = new TextView(this);
        hint.setTextSize(12);
        hint.setTextColor(th.muted);
        hint.setPadding(0, dp(4), 0, dp(14));
        box.addView(hint);

        LinearLayout nature = new LinearLayout(this);
        nature.setOrientation(LinearLayout.VERTICAL);
        TextView expand = new TextView(this);
        expand.setTextSize(14);
        expand.setTextColor(th.sub);
        expand.setGravity(Gravity.CENTER_VERTICAL);
        expand.setMinHeight(dp(46));
        expand.setOnClickListener(v -> {
            nature.setVisibility(nature.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            boolean visible = nature.getVisibility() == View.VISIBLE;
            expand.setText(visible ? "收起环境音  −" : "更多环境音  ＋");
            expand.setContentDescription(visible ? "收起环境音" : "展开环境音");
        });
        TextView[] tiles = new TextView[AmbientAudio.SOUNDS.length];
        for (int i = 0; i < tiles.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            LinearLayout.LayoutParams rowLayout = new LinearLayout.LayoutParams(-1, -2);
            rowLayout.bottomMargin = dp(6);
            (i < AmbientAudio.RECORDINGS.length ? box : nature).addView(row, rowLayout);
            for (int column = 0; column < 2 && i + column < tiles.length; column++) {
                String[] sound = AmbientAudio.SOUNDS[i + column];
                TextView tile = new TextView(this);
                tiles[i + column] = tile;
                if (i < AmbientAudio.RECORDINGS.length) {
                    String detail = sound[2] + "   " + sound[3];
                    android.text.SpannableString title = new android.text.SpannableString(sound[1] + "\n" + detail);
                    int start = sound[1].length() + 1;
                    title.setSpan(new android.text.style.RelativeSizeSpan(0.8f), start, title.length(), 0);
                    title.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, start - 1, 0);
                    tile.setText(title);
                } else tile.setText(sound[1]);
                tile.setContentDescription(sound[1]);
                tile.setTextSize(14);
                tile.setGravity(Gravity.CENTER);
                tile.setMinHeight(dp(46));
                tile.setLineSpacing(dp(4), 1f);
                tile.setPadding(dp(4), dp(8), dp(4), dp(8));
                tile.setOnClickListener(v -> {
                    if (finished) return;
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    boolean turnOff = soundOn && soundKey.equals(sound[0]);
                    soundKey = sound[0];
                    Store.setAmbientSound(this, soundKey);
                    setSoundEnabled(!turnOff);
                });
                CraftViews.attachPressScale(tile);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (column == 0) lp.rightMargin = dp(8);
                row.addView(tile, lp);
            }
        }
        box.addView(expand);
        box.addView(nature);
        boolean isNature = AmbientAudio.recordingOf(soundKey) == 0 && !AmbientAudio.isExtended(soundKey);
        nature.setVisibility(isNature ? View.VISIBLE : View.GONE);
        expand.setText(isNature ? "收起环境音  −" : "更多环境音  ＋");
        expand.setContentDescription(isNature ? "收起环境音" : "展开环境音");

        // Collapsible Online Curated Streams + Local Phone Music Import
        LinearLayout extBox = new LinearLayout(this);
        extBox.setOrientation(LinearLayout.VERTICAL);
        TextView expandExt = new TextView(this);
        expandExt.setTextSize(14);
        expandExt.setTextColor(th.sub);
        expandExt.setGravity(Gravity.CENTER_VERTICAL);
        expandExt.setMinHeight(dp(44));
        expandExt.setOnClickListener(v -> {
            extBox.setVisibility(extBox.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            boolean visible = extBox.getVisibility() == View.VISIBLE;
            expandExt.setText(visible ? "收起网络与本地音乐  −" : "网络精选 & 本地音乐  ＋");
            expandExt.setContentDescription(visible ? "收起网络与本地音乐" : "展开网络与本地音乐");
        });
        TextView extSub = new TextView(this);
        extSub.setText("5 首网络器乐作品（断网自动切回离线圆舞曲）");
        extSub.setTextSize(11.5f);
        extSub.setTextColor(th.muted);
        extSub.setPadding(0, 0, 0, dp(8));
        extBox.addView(extSub);

        TextView[] onlineTiles = new TextView[AmbientAudio.ONLINE_TRACKS.length];
        for (int i = 0; i < onlineTiles.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            LinearLayout.LayoutParams rowLayout = new LinearLayout.LayoutParams(-1, -2);
            rowLayout.bottomMargin = dp(8);
            extBox.addView(row, rowLayout);
            for (int column = 0; column < 2 && i + column < onlineTiles.length; column++) {
                String[] track = AmbientAudio.ONLINE_TRACKS[i + column];
                TextView tile = new TextView(this);
                onlineTiles[i + column] = tile;
                String detail = track[2] + "   " + track[3] + " · 在线";
                android.text.SpannableString title = new android.text.SpannableString(track[1] + "\n" + detail);
                int start = track[1].length() + 1;
                title.setSpan(new android.text.style.RelativeSizeSpan(0.78f), start, title.length(), 0);
                title.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, start - 1, 0);
                tile.setText(title);
                tile.setContentDescription(track[1]);
                tile.setTextSize(13.5f);
                tile.setGravity(Gravity.CENTER);
                tile.setMinHeight(dp(46));
                tile.setLineSpacing(dp(4), 1f);
                tile.setPadding(dp(8), dp(10), dp(8), dp(10));
                tile.setOnClickListener(v -> {
                    if (finished) return;
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    boolean turnOff = soundOn && soundKey.equals(track[0]);
                    soundKey = track[0];
                    Store.setAmbientSound(this, soundKey);
                    setSoundEnabled(!turnOff);
                });
                CraftViews.attachPressScale(tile);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (column == 0) lp.rightMargin = dp(8);
                row.addView(tile, lp);
            }
        }

        final TextView localTile = new TextView(this);
        localTile.setTextSize(13.5f);
        localTile.setGravity(Gravity.CENTER);
        localTile.setMinHeight(dp(44));
        localTile.setPadding(dp(12), dp(10), dp(12), dp(10));
        localTile.setOnClickListener(v -> {
            if (finished) return;
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            if (Store.getCustomAudioUri(this).isEmpty()) {
                pickLocalMusic();
                return;
            }
            boolean turnOff = soundOn && AmbientAudio.KEY_LOCAL.equals(soundKey);
            soundKey = AmbientAudio.KEY_LOCAL;
            Store.setAmbientSound(this, soundKey);
            setSoundEnabled(!turnOff);
        });
        CraftViews.attachPressScale(localTile);
        LinearLayout.LayoutParams ltLp = new LinearLayout.LayoutParams(-1, -2);
        ltLp.bottomMargin = dp(8);
        extBox.addView(localTile, ltLp);

        TextView importBtn = new TextView(this);
        importBtn.setText("＋ 从手机导入本地音乐（MP3 / M4A / FLAC）");
        importBtn.setTextSize(12.5f);
        importBtn.setTextColor(th.accent);
        importBtn.setTypeface(Typeface.DEFAULT_BOLD);
        importBtn.setGravity(Gravity.CENTER);
        GradientDrawable impBg = new GradientDrawable();
        impBg.setColor(th.accentSoft);
        impBg.setCornerRadius(dp(12));
        importBtn.setBackground(impBg);
        importBtn.setPadding(dp(12), dp(10), dp(12), dp(10));
        importBtn.setOnClickListener(v -> pickLocalMusic());
        CraftViews.attachPressScale(importBtn);
        LinearLayout.LayoutParams impLp = new LinearLayout.LayoutParams(-1, -2);
        impLp.bottomMargin = dp(6);
        extBox.addView(importBtn, impLp);

        box.addView(expandExt);
        box.addView(extBox);
        boolean isExt = AmbientAudio.isExtended(soundKey);
        extBox.setVisibility(isExt ? View.VISIBLE : View.GONE);
        expandExt.setText(isExt ? "收起网络与本地音乐  −" : "网络精选 & 本地音乐  ＋");
        expandExt.setContentDescription(isExt ? "收起网络与本地音乐" : "展开网络与本地音乐");

        sw.setOnClickListener(v -> setSoundEnabled(!soundOn));
        refreshSoundSheet = () -> {
            sw.setChecked(soundOn);
            sw.setContentDescription(soundOn ? "关闭音乐" : "开启音乐");
            String status = running ? "正在播放" : "继续计时后播放";
            hint.setText(soundOn ? status + " · " + AmbientAudio.labelOf(this, soundKey) : (running ? "点选曲目，即可循环播放" : "选好曲目，继续计时后播放"));
            for (int i = 0; i < tiles.length; i++) {
                boolean selected = soundOn && soundKey.equals(AmbientAudio.SOUNDS[i][0]);
                TextView tile = tiles[i];
                if (tile.getBackground() != null && tile.isSelected() == selected) continue;
                tile.setSelected(selected);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(14));
                bg.setColor(selected ? th.accentSoft : th.recessed);
                if (selected) bg.setStroke(dp(1.5f), th.accent);
                tile.setBackground(bg);
                tile.setTextColor(selected ? th.accent : th.ink);
            }
            for (int i = 0; i < onlineTiles.length; i++) {
                boolean selected = soundOn && soundKey.equals(AmbientAudio.ONLINE_TRACKS[i][0]);
                TextView tile = onlineTiles[i];
                if (tile.getBackground() != null && tile.isSelected() == selected) continue;
                tile.setSelected(selected);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(14));
                bg.setColor(selected ? th.accentSoft : th.recessed);
                if (selected) bg.setStroke(dp(1.5f), th.accent);
                tile.setBackground(bg);
                tile.setTextColor(selected ? th.accent : th.ink);
            }
            String localUri = Store.getCustomAudioUri(this);
            String localName = Store.getCustomAudioName(this);
            boolean hasLocal = !localUri.isEmpty();
            localTile.setVisibility(hasLocal ? View.VISIBLE : View.GONE);
            if (hasLocal) {
                boolean lSel = soundOn && AmbientAudio.KEY_LOCAL.equals(soundKey);
                localTile.setText("♪ 本地音乐 · " + (localName.isEmpty() ? "已导入音频" : localName));
                localTile.setSelected(lSel);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(14));
                bg.setColor(lSel ? th.accentSoft : th.recessed);
                if (lSel) bg.setStroke(dp(1.5f), th.accent);
                localTile.setBackground(bg);
                localTile.setTextColor(lSel ? th.accent : th.ink);
            }
        };
        refreshSoundSheet.run();

        // Ambient sound independent volume slider
        LinearLayout volRow = new LinearLayout(this);
        volRow.setOrientation(LinearLayout.HORIZONTAL);
        volRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams vLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vLp.setMargins(0, dp(8), 0, dp(14));
        box.addView(volRow, 2, vLp);

        TextView volLbl = new TextView(this);
        volLbl.setText("音量  " + focusAudio.volumePercent() + "%");
        volLbl.setMinWidth(dp(72));
        volLbl.setTextSize(12.5f);
        volLbl.setTextColor(th.sub);
        volRow.addView(volLbl);

        SeekBar sb = new SeekBar(this);
        sb.setContentDescription("音乐音量");
        sb.setMinimumHeight(dp(44));
        sb.setSplitTrack(false);
        sb.setPadding(dp(16), 0, dp(16), 0);
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(th.accent));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(th.accent));
        sb.setMax(100);
        sb.setProgress(focusAudio.volumePercent());
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                focusAudio.setVolume(progress);
                volLbl.setText("音量  " + progress + "%");
                Store.settingsDb(FocusActivity.this).edit().putInt("focusVolume", progress).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sbLp.setMargins(dp(10), 0, 0, 0);
        volRow.addView(sb, sbLp);

        final AlertDialog d = CraftViews.createGlassSheet(this, th, lg, sv, true, true);
        TextView doneBtn = new TextView(this);
        d.setOnDismissListener(dialog -> refreshSoundSheet = null);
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
        head.addView(doneBtn, new LinearLayout.LayoutParams(-2, -2));
        ((LinearLayout.LayoutParams) doneBtn.getLayoutParams()).leftMargin = dp(12);

        trackDialog(d);
        d.show();
    }

    void pickLocalMusic() {
        try {
            Intent in = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            in.addCategory(Intent.CATEGORY_OPENABLE);
            in.setType("audio/*");
            in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(in, REQ_PICK_MUSIC);
        } catch (Exception e) {
            Toast.makeText(this, "未找到可用的音频文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onActivityResult(int reqCode, int resCode, Intent data) {
        super.onActivityResult(reqCode, resCode, data);
        if (reqCode == REQ_PICK_MUSIC && resCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) {}
            String name = Store.queryDisplayName(this, uri);
            Store.setCustomAudio(this, uri.toString(), name);
            soundKey = AmbientAudio.KEY_LOCAL;
            Store.setAmbientSound(this, soundKey);
            setSoundEnabled(true);
            Toast.makeText(this, "已导入本地音乐：" + name, Toast.LENGTH_SHORT).show();
        }
    }

    void showStopOptionsDialog() {
        if (isFinishing() || isDestroyed()) return;
        Themes th = Themes.byKey(Store.getThemeKey(this));
        boolean lg = Store.isLiquidGlass(this);
        if (restMode) {
            AlertDialog d = CraftViews.createGlassMenu(this, th, lg, "正在休息中", new String[]{"跳过当前休息计时", "继续休息"}, -1, which -> {
                if (which == 0) {
                    pauseTimer();
                    focusAudio.stop();
                    soundOn = false;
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
        if (finished) return;
        String[] opts = {"提前完成计时（记入本次专注）", "放弃当前计时", "继续专注"};
        AlertDialog d = CraftViews.createGlassMenu(this, th, lg, "已专注 " + Store.formatSeconds(activeSeconds()) + " · 结束并统计？", opts, -1, which -> {
            if (running) syncClockFromElapsed();
            if (finished) return;
            if (which == 0) {
                completeSession();
            } else if (which == 1) {
                pauseTimer();
                focusAudio.stop();
                finish();
            }
        });
        trackDialog(d);
        d.show();
    }

    void showReflectionDialog() {
        if (isFinishing() || isDestroyed()) return;
        Themes th = Themes.byKey(Store.getThemeKey(this));
        float fontScale = Store.getFontScale(this);
        SpaciousWriter.Config cfg = new SpaciousWriter.Config();
        cfg.headerLabel = "填写本次专注心得";
        cfg.saveLabel = "保存心得";
        cfg.cancelLabel = "先不写";
        cfg.subtitle = "记下刚才专注时的感受与收获，将自动同步归档到「手记」与日历记录";
        cfg.bodyHint = "例如：前十分钟略微浮躁，进入状态后非常顺畅…";
        cfg.quickPrompts = new String[]{"专注状态", "主要收获", "灵感碎片", "下一步"};
        cfg.draftKey = "focus_refl_" + (taskId == null || taskId.isEmpty() ? "quick" : taskId);
        Dialog d = SpaciousWriter.open(this, th, fontScale, cfg, (tOut, txt) -> {
            if (txt.isEmpty()) {
                Toast.makeText(this, "未填写心得，已结束本次专注", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            try {
                long end = savedSession == null ? System.currentTimeMillis() : savedSession.getLong("endMs");
                long start = savedSession == null ? sessionStartMs : savedSession.getLong("startMs");
                if (savedSession != null) {
                    savedSession.put("reflection", txt);
                    if (!Store.saveSession(this, savedSession)) throw new java.io.IOException();
                }
                java.text.SimpleDateFormat hm = new java.text.SimpleDateFormat("HH:mm", Locale.US);
                String range = hm.format(new Date(start)) + "-" + hm.format(new Date(end));
                JSONObject exp = new JSONObject()
                    .put("id", UUID.randomUUID().toString())
                    .put("createdAt", end)
                    .put("date", Store.dateOf(end))
                    .put("range", range)
                    .put("topic", taskTopic)
                    .put("mood", "笃定")
                    .put("title", txt.length() > 24 ? txt.substring(0, 24) + "…" : txt)
                    .put("body", txt)
                    .put("fromTask", taskTitle)
                    .put("taskId", taskId == null || "quick_focus".equals(taskId) ? "" : taskId)
                    .put("photos", new org.json.JSONArray());
                if (!Store.saveExperience(this, exp)) throw new java.io.IOException();
                Toast.makeText(this, "心得已保存到经历手记", Toast.LENGTH_SHORT).show();
            } catch (org.json.JSONException | java.io.IOException error) {
                Toast.makeText(this, "保存失败，请检查存储空间后重试", Toast.LENGTH_SHORT).show();
            }
            finish();
        }, this::finish);
        trackDialog(d);
    }

    void handleExitRequest() {
        if (finished) {
            focusAudio.stop();
            finish();
        } else {
            showStopOptionsDialog();
        }
    }

    @Override public void onBackPressed() { handleExitRequest(); }

    @Override protected void onDestroy() {
        if (isFinishing()) cancelBackgroundAlert();
        if (handler != null) handler.removeCallbacks(tick);
        if (focusAudio != null) focusAudio.stop();
        if (activeDialog != null && activeDialog.isShowing()) {
            try { activeDialog.dismiss(); } catch (Throwable ignored) {}
        }
        activeDialog = null;
        super.onDestroy();
    }
}
