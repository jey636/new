package cn.grow.personal;

import android.app.DatePickerDialog;
import android.app.Dialog;
import android.app.TimePickerDialog;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Daily Plan & Long-Term Planning Module (每日计划 · 长期规划).
 * Provides:
 * 1) Multi-day spatial time-block planning with daily intention, evening reflection,
 *    and live automatic schedule conflict detection against tasks and work alarms.
 * 2) Multi-horizon long-term goals (本周 / 本月 / 本季 / 年度 / 长期愿景) with milestones,
 *    progress tracking, countdowns, and 1-tap breakdown into today's daily plan.
 * 3) Spacious full-screen writing via SpaciousWriter — zero cramped input boxes.
 */
public class PlanCenter {

    private static String msTitle(JSONObject item) {
        if (item == null) return "";
        String s = item.optString("t", "").trim();
        return s.isEmpty() ? item.optString("title", "").trim() : s;
    }

    private static boolean msDone(JSONObject item) {
        return item != null && (item.optBoolean("d", false) || item.optBoolean("done", false));
    }

    private static String firstUndoneMilestone(JSONObject goal) {
        if (goal == null) return "";
        JSONArray ms = goal.optJSONArray("milestones");
        if (ms == null) return "";
        for (int i = 0; i < ms.length(); i++) {
            JSONObject it = ms.optJSONObject(i);
            if (it != null && !msDone(it)) {
                String t = msTitle(it);
                if (!t.isEmpty()) return t;
            }
        }
        return "";
    }

    private static String goalStatusLabel(String status) {
        if ("achieved".equals(status)) return "已达成";
        if ("paused".equals(status)) return "暂缓";
        return "进行中";
    }

    private static String planText(JSONObject plan) {
        String text = plan.optString("intention", "").trim();
        return text.isEmpty() ? plan.optString("focus", "").trim() : text;
    }

    static boolean hasAgenda(Main m) {
        String date = Store.todayDate();
        for (int day = 0; day < 2; day++) {
            JSONObject plan = Store.loadDailyPlan(m, Store.shiftDate(date, day));
            JSONArray blocks = plan.optJSONArray("blocks");
            if (!planText(plan).isEmpty() || (blocks != null && blocks.length() > 0)) return true;
        }
        return false;
    }

    private static void previewLine(Main m, LinearLayout parent, String label, String value, boolean current) {
        LinearLayout row = new LinearLayout(m);
        row.setGravity(Gravity.CENTER_VERTICAL);
        View mark = new View(m);
        mark.setBackground(m.round(current ? m.ACCENT : m.ELEVATED, m.ACCENT, 4));
        LinearLayout.LayoutParams dot = new LinearLayout.LayoutParams(m.dp(8), m.dp(8));
        dot.rightMargin = m.dp(7);
        row.addView(mark, dot);
        TextView rail = m.text(row, label, 12, current ? m.ACCENT : m.SUB, true);
        rail.setFontFeatureSettings("tnum");
        rail.setPadding(0, 0, m.dp(10), 0);
        TextView title = m.text(row, value, 14, m.INK, current);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        parent.addView(row, m.vParams(4, 2));
    }

    private static void drawAgenda(Main m, LinearLayout body, String date, boolean tomorrow) {
        JSONObject plan = Store.loadDailyPlan(m, date);
        JSONArray blocks = plan.optJSONArray("blocks");
        Calendar now = Calendar.getInstance();
        int minute = tomorrow ? -1 : now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        JSONObject active = null, next = null;
        int total = 0, done = 0;
        for (int i = 0; blocks != null && i < blocks.length(); i++) {
            JSONObject b = blocks.optJSONObject(i);
            if (b == null) continue;
            int start = b.optInt("startMin", -1), end = b.optInt("endMin", -1);
            if (start < 0 || end <= start || end > 1440) continue;
            total++;
            if (b.optBoolean("done")) { done++; continue; }
            if (start <= minute && minute < end && (active == null || end < active.optInt("endMin"))) active = b;
            if (start > minute && (next == null || start < next.optInt("startMin"))) next = b;
        }
        String text = planText(plan);
        List<Object> signature = Arrays.asList(date, total, done, String.valueOf(active), String.valueOf(next), text);
        if (signature.equals(body.getTag())) return;
        body.setTag(signature);
        body.removeAllViews();
        if (!text.isEmpty()) {
            String[] lines = text.split("[\\r\\n]+");
            for (int i = Math.max(0, lines.length - 2); i < lines.length; i++) {
                TextView line = m.text(body, lines[i].trim(), i == lines.length - 1 ? 16 : 14, m.INK, i == lines.length - 1);
                line.setMaxLines(lines.length == 1 ? 2 : 1);
                line.setEllipsize(TextUtils.TruncateAt.END);
                line.setPadding(0, m.dp(2), 0, m.dp(3));
            }
            if (lines.length > 2) m.text(body, "查看全部 " + lines.length + " 行  ›", 12, m.ACCENT, false);
        }
        if (active != null) previewLine(m, body, "现在  至 " + ScheduleConflict.formatMinOfDay(active.optInt("endMin")), active.optString("title"), true);
        if (next != null) previewLine(m, body, (tomorrow ? "首项  " : "接下来  ") + ScheduleConflict.formatMinOfDay(next.optInt("startMin")), next.optString("title"), false);
        if (total > 0 && active == null && next == null) {
            m.text(body, done == total ? "✓  已完成全部 " + total + " 个时间块" : "还有 " + (total - done) + " 个时间块待回顾", 13, m.ACCENT, true);
        }
        if (total == 0 && text.isEmpty()) {
            m.text(body, tomorrow ? "明天想先做什么？" : "今天想先做什么？", 15, m.INK, true);
            m.text(body, "写一句计划  ›", 12, m.ACCENT, false);
        }
        boolean empty = total == 0 && text.isEmpty();
        String day = tomorrow ? "明天" : "今天";
        body.setContentDescription((empty ? "快记" : "查看") + day + "规划");
        body.setOnClickListener(v -> {
            if (empty) QuickCapture.dailyPlan(m, tomorrow);
            else open(m, 0, date);
        });
    }

    static View buildHomePreviewCard(Main m) {
        JSONObject topGoal = null;
        for (JSONObject g : Store.loadLongGoals(m)) {
            if ("active".equals(Store.goalStatus(g))) { topGoal = g; break; }
        }
        LinearLayout card = new LinearLayout(m);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
        card.setPadding(m.dp(12), m.dp(6), m.dp(12), m.dp(8));
        CraftViews.applyTintedShadow(card, m.th, 2);
        LinearLayout head = new LinearLayout(m);
        head.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(head, m.vParams(0, 4));
        LinearLayout body = new LinearLayout(m);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(m.dp(12), m.dp(8), m.dp(8), m.dp(8));
        body.setGravity(Gravity.CENTER_VERTICAL);
        body.setMinimumHeight(m.dp(56));
        body.setBackground(m.ripple(m.ACCENT_SOFT, 0, 13, 0x16808080));
        card.addView(body, m.vParams(0, 0));
        String today = Store.todayDate(), tomorrow = Store.shiftDate(today, 1);
        Button[] days = new Button[2];
        for (int i = 0; i < days.length; i++) {
            days[i] = m.styledButton(head, i == 0 ? "今天" : "明天", 0, m.INK, 0, 12, 10, 8, null);
            days[i].setContentDescription(i == 0 ? "预览今天计划" : "预览明天计划");
            days[i].setMinimumHeight(m.dp(48));
        }
        Button more = m.styledButton(head, "每日计划  ›", 0, m.ACCENT, 0, 12, 6, 8, null);
        more.setMinimumHeight(m.dp(48));
        more.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        more.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        Runnable refresh = () -> {
            boolean future = tomorrow.equals(m.previewDay);
            String date = future ? tomorrow : today;
            for (int i = 0; i < days.length; i++) {
                boolean selected = (i == 1) == future;
                days[i].setSelected(selected);
                days[i].setTextColor(selected ? m.ON_ACCENT : m.SUB);
                days[i].setBackground(m.ripple(selected ? m.ACCENT : 0, 0, 12, 0x20808080));
            }
            more.setContentDescription("打开每日计划 " + date);
            more.setOnClickListener(v -> open(m, 0, date));
            drawAgenda(m, body, date, future);
        };
        days[0].setOnClickListener(v -> { m.previewDay = today; refresh.run(); });
        days[1].setOnClickListener(v -> { m.previewDay = tomorrow; refresh.run(); });
        refresh.run();
        body.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            final Runnable tick = new Runnable() {
                public void run() {
                    if (!body.isAttachedToWindow()) return;
                    if (body.isShown() && body.hasWindowFocus() && !tomorrow.equals(m.previewDay)) {
                        drawAgenda(m, body, today, false);
                    }
                    body.postDelayed(this, 60000L - System.currentTimeMillis() % 60000L);
                }
            };
            public void onViewAttachedToWindow(View v) {
                v.postDelayed(tick, 60000L - System.currentTimeMillis() % 60000L);
            }
            public void onViewDetachedFromWindow(View v) { v.removeCallbacks(tick); }
        });
        if (topGoal == null) {
            TextView goal = m.text(card, "长期规划  ›", 13, m.SUB, true);
            goal.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            goal.setMinHeight(m.dp(48));
            goal.setOnClickListener(v -> open(m, 1));
        }
        if (topGoal != null) {
            View midHair = new View(m);
            midHair.setBackgroundColor(m.HAIRLINE);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
            hlp.topMargin = m.dp(8);
            hlp.bottomMargin = m.dp(8);
            card.addView(midHair, hlp);

            LinearLayout goalZone = new LinearLayout(m);
            goalZone.setOrientation(LinearLayout.VERTICAL);
            CraftViews.attachPressScale(goalZone);
            goalZone.setMinimumHeight(m.dp(48));
            goalZone.setGravity(Gravity.CENTER_VERTICAL);
            goalZone.setOnClickListener(v -> open(m, 1));
            goalZone.setContentDescription("长期规划 " + topGoal.optString("title"));

            int pct = Store.computeGoalProgressPct(topGoal);
            LinearLayout gRow = new LinearLayout(m);
            gRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView gChip = m.text(Store.goalHorizonLabel(topGoal.optString("horizon")), 10.5f, m.ACCENT, true);
            gChip.setBackground(m.round(m.ACCENT_SOFT, 0, 8));
            gChip.setPadding(m.dp(7), m.dp(2), m.dp(7), m.dp(2));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = m.dp(7);
            gRow.addView(gChip, clp);

            TextView gTitle = m.text(topGoal.optString("title"), 12.5f, m.SUB, false);
            gTitle.setMaxLines(1);
            gTitle.setEllipsize(TextUtils.TruncateAt.END);
            gRow.addView(gTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView gPct = m.text(pct + "% ›", 11.5f, m.ACCENT, true);
            gPct.setFontFeatureSettings("tnum");
            gRow.addView(gPct);
            goalZone.addView(gRow);

            ProgressBar pb = new ProgressBar(m, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(100);
            pb.setProgress(pct);
            pb.setProgressTintList(android.content.res.ColorStateList.valueOf(m.ACCENT));
            pb.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(m.RECESSED));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(3));
            plp.topMargin = m.dp(5);
            goalZone.addView(pb, plp);
            card.addView(goalZone);
        }

        return card;
    }

    /** Full-screen calm editorial workspace for Daily Plans & Long-Term Goals */
    static void open(Main m, int initialMode) {
        open(m, initialMode, Store.todayDate());
    }

    static void open(Main m, int initialMode, String date) {
        if (m.isFinishing() || m.isDestroyed()) return;
        final Dialog dlg = new Dialog(m, m.th.dark ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(m.CANVAS));
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            if (Build.VERSION.SDK_INT < 35) {
                w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                w.setStatusBarColor(m.CANVAS);
                w.setNavigationBarColor(m.CANVAS);
            }
        }

        final int[] mode = {initialMode == 1 ? 1 : 0};
        final String[] selDate = {date};
        final String[] selHorizon = {"all"};

        final int pH = m.dp(18);
        final int pTop = m.dp(10);
        final int pBot = m.dp(16);

        LinearLayout root = new LinearLayout(m);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(m.CANVAS);
        root.setPadding(pH, pTop, pH, pBot);
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(pH + bars.left, pTop + bars.top, pH + bars.right, pBot + bars.bottom);
            } else {
                v.setPadding(pH + ins.getSystemWindowInsetLeft(), pTop + ins.getSystemWindowInsetTop(),
                    pH + ins.getSystemWindowInsetRight(), pBot + ins.getSystemWindowInsetBottom());
            }
            return ins;
        });

        // Top navigation bar
        LinearLayout topBar = new LinearLayout(m);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        Button btnBack = m.styledButton("‹ 返回", m.RECESSED, m.SUB, 0, 18, 13.5f, false);
        btnBack.setPadding(m.dp(14), m.dp(8), m.dp(14), m.dp(8));
        btnBack.setOnClickListener(v -> dlg.dismiss());
        topBar.addView(btnBack);

        TextView headTitle = m.text("规划工作台", 17f, m.INK, true);
        headTitle.setGravity(Gravity.CENTER);
        topBar.addView(headTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Button btnPrimaryTop = m.styledButton("＋ 时间块", m.ACCENT, m.ON_ACCENT, 0, 18, 13f, true);
        btnPrimaryTop.setPadding(m.dp(14), m.dp(8), m.dp(14), m.dp(8));
        topBar.addView(btnPrimaryTop);
        root.addView(topBar, m.vParams(0, 12));

        // Segmented switch: 每日计划 | 长期规划
        final LinearLayout segBar = new LinearLayout(m);
        segBar.setBackground(m.round(m.RECESSED, 0, 16));
        segBar.setPadding(m.dp(4), m.dp(4), m.dp(4), m.dp(4));
        root.addView(segBar, m.vParams(0, 12));

        ScrollView sv = new ScrollView(m);
        sv.setClipToPadding(false);
        final LinearLayout body = new LinearLayout(m);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, 0, 0, m.dp(28));
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final Runnable[] renderRef = new Runnable[1];
        renderRef[0] = () -> {
            segBar.removeAllViews();
            String[] segTitles = {"每日计划", "长期规划"};
            for (int i = 0; i < 2; i++) {
                final int idx = i;
                boolean on = mode[0] == i;
                Button sb = m.styledButton(segTitles[i], on ? m.ELEVATED : Color.TRANSPARENT, on ? m.INK : m.SUB, 0, 13, 13.5f, on);
                sb.setPadding(m.dp(10), m.dp(9), m.dp(10), m.dp(9));
                sb.setOnClickListener(v -> {
                    mode[0] = idx;
                    renderRef[0].run();
                });
                segBar.addView(sb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }

            if (mode[0] == 0) {
                btnPrimaryTop.setText("＋ 时间块");
                btnPrimaryTop.setOnClickListener(v -> showBlockEditor(m, selDate[0], null, null, renderRef[0]));
            } else {
                btnPrimaryTop.setText("＋ 新建规划");
                btnPrimaryTop.setOnClickListener(v -> showGoalEditor(m, null, renderRef[0]));
            }

            body.removeAllViews();
            if (mode[0] == 0) {
                renderDailyPlanView(m, body, selDate, renderRef[0]);
            } else {
                renderLongGoalsView(m, body, selHorizon, selDate, mode, renderRef[0]);
            }
        };

        renderRef[0].run();
        dlg.setContentView(root);
        dlg.setOnDismissListener(d -> {
            if (mode[0] == 0 && m.tab == 0) m.previewDay = selDate[0];
            if (!m.isFinishing() && !m.isDestroyed()) m.home();
        });
        m.trackDialog(dlg);
        dlg.show();
        if (w != null && Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController wic = w.getInsetsController();
            if (wic != null) {
                int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                wic.setSystemBarsAppearance(m.th.dark ? 0 : light, light);
            }
        }
        if (w != null) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    /** Inline view for Tab 1 (待办集) 3rd sub-tab "规划蓝图" */
    static void renderInlineTab(Main m, LinearLayout container) {
        final String[] selDate = {Store.todayDate()};
        final String[] selHorizon = {"all"};
        final int[] dummyMode = {1};

        LinearLayout hero = new LinearLayout(m);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
        hero.setPadding(m.dp(15), m.dp(13), m.dp(15), m.dp(13));
        CraftViews.applyTintedShadow(hero, m.th, 2);

        LinearLayout hTxt = new LinearLayout(m);
        hTxt.setOrientation(LinearLayout.VERTICAL);
        hTxt.addView(m.text("每日计划 & 长期规划", 15.5f, m.INK, true));
        hTxt.addView(m.text("时间块排程、冲突自动检测与年度/季度里程碑", 12f, m.SUB, false), m.vParams(3, 0));
        hero.addView(hTxt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button openFull = m.styledButton("全屏工作台", m.ACCENT, m.ON_ACCENT, 0, 14, 12.5f, true);
        openFull.setPadding(m.dp(13), m.dp(8), m.dp(13), m.dp(8));
        openFull.setOnClickListener(v -> open(m, 0));
        hero.addView(openFull);
        container.addView(hero, m.vParams(0, 12));

        // Dedicated refreshable body so inline date/horizon changes keep state
        final LinearLayout inlineBody = new LinearLayout(m);
        inlineBody.setOrientation(LinearLayout.VERTICAL);
        container.addView(inlineBody, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            inlineBody.removeAllViews();
            renderDailyPlanView(m, inlineBody, selDate, () -> rebuild[0].run());

            View sep = new View(m);
            sep.setBackgroundColor(m.HAIRLINE);
            inlineBody.addView(sep, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, m.dp(1))));

            LinearLayout gHead = new LinearLayout(m);
            gHead.setGravity(Gravity.CENTER_VERTICAL);
            gHead.addView(m.text("长期规划蓝图", 15f, m.INK, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button addG = m.styledButton("＋ 新建长期规划", m.ACCENT_SOFT, m.ACCENT, 0, 14, 12f, true);
            addG.setPadding(m.dp(12), m.dp(7), m.dp(12), m.dp(7));
            addG.setOnClickListener(v -> showGoalEditor(m, null, () -> rebuild[0].run()));
            gHead.addView(addG);
            inlineBody.addView(gHead, m.vParams(16, 8));

            renderLongGoalsView(m, inlineBody, selHorizon, selDate, dummyMode, () -> rebuild[0].run());
        };
        rebuild[0].run();
    }

    private static void pickPlanTasks(Main m, String day, String text, Button opener) {
        List<String> choices = TaskQueue.planChoices(m, day, text);
        LinearLayout sheet = new LinearLayout(m);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(m.dp(16), 0, m.dp(16), m.dp(16));
        android.app.AlertDialog dialog = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sheet, true, true);
        m.text(sheet, "选出要做的事", 19, m.INK, true);
        m.text(sheet, day + "  ·  保留原文，不设提醒", 13, m.SUB, false).setPadding(0, m.dp(5), 0, m.dp(6));
        TextView hint = m.text(sheet, choices.isEmpty() ? "没有可加入的行。当天同名待办和超过 100 字的行已跳过。"
            : "每行一项，已跳过重复和超过 100 字的行", 12, m.SUB, false);
        hint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ListView list = new ListView(m);
        list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        list.setDividerHeight(0);
        list.setAdapter(new ArrayAdapter<String>(m, android.R.layout.simple_list_item_multiple_choice, choices) {
            @Override public View getView(int index, View recycled, ViewGroup parent) {
                CheckedTextView row = (CheckedTextView) super.getView(index, recycled, parent);
                row.setTextColor(m.INK);
                row.setTextSize(15 * m.fontScale);
                row.setSingleLine(false);
                row.setMinimumHeight(m.dp(52));
                row.setCheckMarkTintList(android.content.res.ColorStateList.valueOf(m.ACCENT));
                row.setPadding(m.dp(6), m.dp(8), m.dp(6), m.dp(8));
                return row;
            }
        });
        int height = Math.min(m.getResources().getConfiguration().screenHeightDp / 2, Math.min(5, choices.size()) * 72);
        sheet.addView(list, new LinearLayout.LayoutParams(-1, m.dp(height), 1f));
        LinearLayout footer = new LinearLayout(m);
        sheet.addView(footer, m.vParams(10, 0));
        Button cancel = m.styledButton(footer, choices.isEmpty() ? "知道了" : "取消", m.RECESSED, m.INK, 0, 14, 16, 10, v -> dialog.dismiss());
        cancel.setMinimumHeight(m.dp(48));
        if (!choices.isEmpty()) {
            Button add = m.styledButton(footer, "请选择计划", m.ACCENT, m.ON_ACCENT, 0, 14, 8, 10, null);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -2, 1);
            size.leftMargin = m.dp(8);
            add.setLayoutParams(size);
            add.setMinimumHeight(m.dp(48));
            add.setEnabled(false);
            add.setAlpha(0.5f);
            list.setOnItemClickListener((parent, row, i, id) -> {
                int count = list.getCheckedItemCount();
                add.setEnabled(count > 0);
                add.setAlpha(count > 0 ? 1f : 0.5f);
                add.setText(count > 0 ? "加入 " + count + " 项待办" : "请选择计划");
            });
            add.setOnClickListener(v -> {
                if (!dialog.isShowing() || !v.isEnabled()) return;
                v.setEnabled(false);
                List<String> selected = new ArrayList<>();
                for (int i = 0; i < choices.size(); i++) if (list.isItemChecked(i)) selected.add(choices.get(i));
                try {
                    int count = TaskQueue.addPlanTasks(m, day, selected);
                    opener.setText(count == 0 ? "当天已有这些待办" : "✓ 已加入 " + count + " 项待办  ·  继续选择");
                    opener.announceForAccessibility(opener.getText());
                    dialog.dismiss();
                } catch (org.json.JSONException error) {
                    hint.setText(error.getMessage());
                    v.setEnabled(true);
                }
            });
        }
        m.registerDialog(dialog);
        dialog.show();
    }

    private static void renderDailyPlanView(Main m, LinearLayout container, String[] selDate, Runnable onRefresh) {
        String today = Store.todayDate();
        String yesterday = Store.shiftDate(today, -1);
        String tomorrow = Store.shiftDate(today, 1);

        // Date selector row
        LinearLayout dateRow = new LinearLayout(m);
        dateRow.setGravity(Gravity.CENTER_VERTICAL);
        String[][] presets = {
            {"昨天", yesterday},
            {"今天", today},
            {"明天", tomorrow}
        };
        for (String[] p : presets) {
            boolean on = p[1].equals(selDate[0]);
            Button db = m.styledButton(p[0], on ? m.ACCENT : m.RECESSED, on ? m.ON_ACCENT : m.SUB, 0, 14, 12.5f, on);
            db.setPadding(m.dp(5), m.dp(7), m.dp(5), m.dp(7));
            db.setMinimumHeight(m.dp(48));
            db.setSelected(on);
            db.setOnClickListener(v -> { selDate[0] = p[1]; onRefresh.run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.rightMargin = m.dp(4);
            dateRow.addView(db, lp);
        }
        boolean customDate = !yesterday.equals(selDate[0]) && !today.equals(selDate[0]) && !tomorrow.equals(selDate[0]);
        String pickLabel = customDate ? (selDate[0].length() >= 10 ? selDate[0].substring(5) : selDate[0]) : "选日期 ▾";
        Button pickBtn = m.styledButton(pickLabel, customDate ? m.ACCENT : m.RECESSED, customDate ? m.ON_ACCENT : m.SUB, 0, 14, 12.5f, customDate);
        pickBtn.setPadding(m.dp(4), m.dp(7), m.dp(4), m.dp(7));
        pickBtn.setSelected(customDate);
        pickBtn.setMinimumHeight(m.dp(48));
        pickBtn.setFontFeatureSettings("tnum");
        pickBtn.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            try {
                Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(selDate[0]);
                if (d != null) cal.setTime(d);
            } catch (Exception ignored) {}
            new DatePickerDialog(m, (view, y, mo, day) -> {
                selDate[0] = String.format(Locale.US, "%04d-%02d-%02d", y, mo + 1, day);
                onRefresh.run();
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
        });
        dateRow.addView(pickBtn, new LinearLayout.LayoutParams(0, -2, 1.55f));
        container.addView(dateRow, m.vParams(0, 12));

        final JSONObject dp = Store.loadDailyPlan(m, selDate[0]);

        // 1. Daily Intention Card (recessed quiet editorial wash -> tap opens SpaciousWriter!)
        LinearLayout intentCard = new LinearLayout(m);
        intentCard.setOrientation(LinearLayout.VERTICAL);
        intentCard.setBackground(m.round(m.RECESSED, 0, 16));
        intentCard.setPadding(m.dp(16), m.dp(13), m.dp(16), m.dp(13));
        CraftViews.attachPressScale(intentCard);

        LinearLayout iHead = new LinearLayout(m);
        iHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView iHeadTxt = m.text("核心意图 · " + selDate[0], 12f, m.ACCENT, true);
        iHeadTxt.setFontFeatureSettings("tnum");
        iHead.addView(iHeadTxt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        iHead.addView(m.text("⤢ 全屏书写 ›", 11.5f, m.MUTED, false));
        intentCard.addView(iHead);

        String intention = planText(dp);
        TextView tvIntent = m.text(intention.isEmpty() ? "轻点这里，在舒展纸页上写下这一天最重要的方向与节奏…" : intention,
            14.5f, intention.isEmpty() ? m.MUTED : m.INK, !intention.isEmpty());
        tvIntent.setLineSpacing(m.dp(3), 1.25f);
        intentCard.addView(tvIntent, m.vParams(6, 0));

        intentCard.setOnClickListener(v -> {
            SpaciousWriter.Config cfg = new SpaciousWriter.Config();
            cfg.headerLabel = "每日意图 · " + selDate[0];
            cfg.saveLabel = "保存意图";
            cfg.subtitle = "用几句话定下这一天的重心，不用被小方格束缚。";
            cfg.bodyHint = "例如：\n1. 今天最值得专注推进的一件事是什么？\n2. 希望保持怎样的身心节奏？\n3. 有哪些可以放心放下的杂事？";
            cfg.initialBody = dp.optString("intention", "").trim().isEmpty() ? planText(dp) : dp.optString("intention");
            cfg.quickPrompts = new String[]{"今日核心", "重要三件事", "留白提醒", "身心状态"};
            cfg.draftKey = "plan_intent_" + selDate[0];
            SpaciousWriter.open(m, m.th, m.fontScale, cfg, (tOut, bOut) -> {
                try {
                    dp.put("intention", bOut);
                    if (dp.has("focus")) dp.put("focus", bOut);
                    if (!Store.saveDailyPlan(m, dp)) { m.note("未能保存每日计划"); return; }
                    m.note("已保存每日意图");
                    onRefresh.run();
                } catch (Exception ignored) {}
            }, null);
        });
        container.addView(intentCard, m.vParams(0, intention.isEmpty() ? 12 : 4));
        if (!intention.isEmpty()) {
            Button choose = m.styledButton(container, "选几行加入待办  ›", m.ACCENT_SOFT, m.ACCENT, 0, 14, 10, 10, null);
            choose.setContentDescription("从计划选择待办");
            choose.setLayoutParams(m.vParams(0, 12));
            choose.setMinimumHeight(m.dp(48));
            choose.setOnClickListener(v -> pickPlanTasks(m, selDate[0], intention, choose));
        }

        // 2. Time-Block Timeline Section
        JSONArray blocks = dp.optJSONArray("blocks");
        int blockCount = blocks == null ? 0 : blocks.length();
        int totalMins = 0, doneCount = 0;
        if (blocks != null) {
            for (int i = 0; i < blocks.length(); i++) {
                JSONObject b = blocks.optJSONObject(i);
                if (b != null) {
                    totalMins += Math.max(0, b.optInt("endMin", 0) - b.optInt("startMin", 0));
                    if (b.optBoolean("done", false)) doneCount++;
                }
            }
        }

        LinearLayout tlHead = new LinearLayout(m);
        tlHead.setGravity(Gravity.CENTER_VERTICAL);
        String tlTitle = totalMins > 0
            ? String.format(Locale.US, "时间块（%d/%d · %s）", doneCount, blockCount, Store.formatDurationCn(totalMins))
            : "时间块安排";
        TextView tvTl = m.text(tlTitle, 13.5f, m.INK, true);
        tvTl.setFontFeatureSettings("tnum");
        tlHead.addView(tvTl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnImportTask = m.styledButton("从待办引入", m.RECESSED, m.SUB, 0, 12, 12f, true);
        btnImportTask.setPadding(m.dp(10), m.dp(6), m.dp(10), m.dp(6));
        btnImportTask.setOnClickListener(v -> showPickTaskForPlan(m, selDate[0], onRefresh));
        LinearLayout.LayoutParams impLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        impLp.rightMargin = m.dp(6);
        tlHead.addView(btnImportTask, impLp);

        Button btnAddBlock = m.styledButton("＋ 添加", m.ACCENT_SOFT, m.ACCENT, 0, 12, 12f, true);
        btnAddBlock.setPadding(m.dp(11), m.dp(6), m.dp(11), m.dp(6));
        btnAddBlock.setOnClickListener(v -> showBlockEditor(m, selDate[0], null, null, onRefresh));
        tlHead.addView(btnAddBlock);
        container.addView(tlHead, m.vParams(4, 6));

        if (blockCount > 0) {
            ProgressBar dayPb = new ProgressBar(m, null, android.R.attr.progressBarStyleHorizontal);
            dayPb.setMax(blockCount);
            dayPb.setProgress(doneCount);
            dayPb.setProgressTintList(android.content.res.ColorStateList.valueOf(m.ACCENT));
            dayPb.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(m.RECESSED));
            container.addView(dayPb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(3)));
        }

        // Quick 1-tap rhythm presets (when day has room, finds waking-hours free slot automatically)
        if (blockCount < 3) {
            HorizontalScrollView pScroll = new HorizontalScrollView(m);
            pScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout pRow = new LinearLayout(m);
            String[][] quickBlocks = {
                {"晨间启动", "30", "510"},
                {"深度工作", "60", "570"},
                {"午后推进", "45", "870"},
                {"晚间复盘", "25", "1230"}
            };
            for (String[] qb : quickBlocks) {
                Button qBtn = m.styledButton("＋ " + qb[0] + " " + qb[1] + "m", m.RECESSED, m.SUB, 0, 12, 11.5f, false);
                qBtn.setFontFeatureSettings("tnum");
                qBtn.setPadding(m.dp(10), m.dp(6), m.dp(10), m.dp(6));
                qBtn.setOnClickListener(v -> {
                    int dur = Integer.parseInt(qb[1]);
                    int prefMin = Integer.parseInt(qb[2]);
                    long prefMs = ScheduleConflict.dayTimeMs(selDate[0], prefMin);
                    long startSeed = today.equals(selDate[0]) ? Math.max(System.currentTimeMillis(), prefMs) : prefMs;
                    long free = ScheduleConflict.findNextFreeSlot(m, startSeed, dur, null, null);
                    if (free <= 0) { m.note(ScheduleConflict.NO_SLOT); return; }
                    Calendar fc = Calendar.getInstance();
                    fc.setTimeInMillis(free);
                    String dstYmd = Store.dateOf(free);
                    int sM = fc.get(Calendar.HOUR_OF_DAY) * 60 + fc.get(Calendar.MINUTE);
                    if (!Store.addDailyPlanBlock(m, dstYmd, sM, sM + dur, qb[0], "", "", "")) {
                        m.note("未能保存时间块，请检查存储空间"); return;
                    }
                    m.note("已按空闲时段排入「" + qb[0] + "」" + ScheduleConflict.formatDayLabel(dstYmd) + " " + ScheduleConflict.formatMinOfDay(sM));
                    selDate[0] = dstYmd;
                    onRefresh.run();
                });
                LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(-2, -2);
                qlp.rightMargin = m.dp(6);
                pRow.addView(qBtn, qlp);
            }
            pScroll.addView(pRow);
            container.addView(pScroll, m.vParams(6, 8));
        }

        // Build lookup map for linked Long-Term Goals
        HashMap<String, String> goalNames = new HashMap<>();
        for (JSONObject g : Store.loadLongGoals(m)) goalNames.put(g.optString("id"), g.optString("title"));

        if (blockCount == 0) {
            LinearLayout empty = new LinearLayout(m);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setBackground(m.round(m.RECESSED, 0, 16));
            empty.setPadding(m.dp(16), m.dp(18), m.dp(16), m.dp(18));
            empty.addView(m.text("这一天还没有排入时间块", 14f, m.SUB, true));
            empty.addView(m.text("点上方快捷节奏，或「＋ 添加 / 从待办引入」，系统会自动核对日程冲突。", 12.5f, m.MUTED, false), m.vParams(4, 0));
            empty.setOnClickListener(v -> showBlockEditor(m, selDate[0], null, null, onRefresh));
            container.addView(empty, m.vParams(2, 12));
        } else {
            boolean isToday = today.equals(selDate[0]);
            Calendar nowCal = Calendar.getInstance();
            int nowMin = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE);
            int lastDaypart = -1; // 0=上午(<720), 1=下午(720..1079), 2=晚间(>=1080)
            String[] dpLabels = {"上午", "下午", "晚间"};
            ScheduleConflict.Timeline timeline = new ScheduleConflict.Timeline(m, selDate[0]);

            for (int i = 0; i < blocks.length(); i++) {
                final JSONObject blk = blocks.optJSONObject(i);
                if (blk == null) continue;
                final boolean done = blk.optBoolean("done", false);
                int sMin = blk.optInt("startMin", 540);
                int eMin = blk.optInt("endMin", sMin + 45);
                int dpIdx = sMin < 720 ? 0 : (sMin < 1080 ? 1 : 2);
                if (dpIdx != lastDaypart) {
                    lastDaypart = dpIdx;
                    LinearLayout dpHead = new LinearLayout(m);
                    dpHead.setGravity(Gravity.CENTER_VERTICAL);
                    dpHead.addView(m.text(dpLabels[dpIdx], 12f, m.MUTED, true));
                    View hl = new View(m);
                    hl.setBackgroundColor(m.HAIRLINE);
                    LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, 1, 1f);
                    hlp.leftMargin = m.dp(10);
                    dpHead.addView(hl, hlp);
                    container.addView(dpHead, m.vParams(i == 0 ? 8 : 14, 4));
                }

                ScheduleConflict.Item first = done ? null : timeline.firstOverlap(blk);
                boolean isNowActive = isToday && !done && nowMin >= sMin && nowMin < eMin;
                boolean isSoon = isToday && !done && sMin > nowMin && (sMin - nowMin) <= 30;
                boolean hasConf = first != null;

                // Borderless paper timeline: lift ONLY active or conflicting blocks into a card!
                LinearLayout row = new LinearLayout(m);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.TOP);
                if (isNowActive || hasConf) {
                    row.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 15));
                    row.setPadding(m.dp(12), m.dp(11), m.dp(10), m.dp(11));
                } else {
                    row.setPadding(m.dp(4), m.dp(10), m.dp(4), m.dp(10));
                }
                CraftViews.attachPressScale(row);

                // Left time column
                LinearLayout timeCol = new LinearLayout(m);
                timeCol.setOrientation(LinearLayout.VERTICAL);
                TextView tvS = m.text(ScheduleConflict.formatMinOfDay(sMin), 13.5f, done ? m.MUTED : (isNowActive ? m.ACCENT : m.INK), !done);
                tvS.setFontFeatureSettings("tnum");
                TextView tvE = m.text(ScheduleConflict.formatMinOfDay(eMin), 11.5f, m.MUTED, false);
                tvE.setFontFeatureSettings("tnum");
                timeCol.addView(tvS);
                timeCol.addView(tvE, m.vParams(2, 0));
                LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(m.dp(48), ViewGroup.LayoutParams.WRAP_CONTENT);
                tclp.rightMargin = m.dp(10);
                row.addView(timeCol, tclp);

                // Vertical hairline accent rail (calm amber on conflict, accent when active)
                View rail = new View(m);
                rail.setBackgroundColor(done ? m.HAIRLINE : (hasConf ? m.AMBER_INK : (isNowActive ? m.ACCENT : m.HAIRLINE)));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(m.dp(isNowActive || hasConf ? 3 : 2), ViewGroup.LayoutParams.MATCH_PARENT);
                rlp.rightMargin = m.dp(11);
                row.addView(rail, rlp);

                // Middle content
                LinearLayout info = new LinearLayout(m);
                info.setOrientation(LinearLayout.VERTICAL);
                if (isNowActive || isSoon) {
                    TextView livePill = m.text(isNowActive ? "● 进行中" : "即将开始", 11f, m.ACCENT, true);
                    info.addView(livePill, m.vParams(0, 2));
                }
                TextView titleTv = m.text(blk.optString("title"), 14.5f, done ? m.MUTED : m.INK, !done);
                if (done) titleTv.setPaintFlags(titleTv.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                info.addView(titleTv);

                String note = blk.optString("note", "").trim();
                if (!note.isEmpty()) {
                    TextView nTv = m.text(note, 12.5f, m.SUB, false);
                    nTv.setMaxLines(2);
                    nTv.setEllipsize(TextUtils.TruncateAt.END);
                    info.addView(nTv, m.vParams(3, 0));
                }

                String gid = blk.optString("goalId", "");
                if (!gid.isEmpty() && goalNames.containsKey(gid)) {
                    TextView gTag = m.text("◎ 长期规划：" + goalNames.get(gid), 11f, m.ACCENT, false);
                    info.addView(gTag, m.vParams(4, 0));
                }

                if (hasConf) {
                    TextView cWarn = m.text("与「" + first.title + "」重叠 " + first.overlapMins + " 分钟 · 点此调整", 11.5f, m.AMBER_INK, true);
                    cWarn.setFontFeatureSettings("tnum");
                    cWarn.setBackground(m.round(m.AMBER_BG, 0, 8));
                    cWarn.setPadding(m.dp(8), m.dp(3), m.dp(8), m.dp(3));
                    info.addView(cWarn, m.vParams(5, 0));
                }
                row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                // Right crisp 16dp rounded-square checkbox
                FrameLayout chkWrap = new FrameLayout(m);
                TextView chk = new TextView(m);
                chk.setGravity(Gravity.CENTER);
                chk.setText(done ? "✓" : "");
                chk.setTextSize(11f);
                chk.setTextColor(m.ON_ACCENT);
                chk.setBackground(m.round(done ? m.ACCENT : Color.TRANSPARENT, done ? m.ACCENT : m.HAIRLINE, 4));
                chkWrap.addView(chk, new FrameLayout.LayoutParams(m.dp(17), m.dp(17), Gravity.CENTER));
                chkWrap.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    try {
                        blk.put("done", !done);
                        if (!Store.saveDailyPlan(m, dp)) { m.note("未能保存每日计划"); return; }
                        onRefresh.run();
                    } catch (Exception ignored) {}
                });
                row.addView(chkWrap, new LinearLayout.LayoutParams(m.dp(38), m.dp(38)));

                row.setOnClickListener(v -> showBlockEditor(m, selDate[0], blk, null, onRefresh));
                container.addView(row, m.vParams(isNowActive || hasConf ? 4 : 0, isNowActive || hasConf ? 6 : 2));
                if (!isNowActive && !hasConf && i + 1 < blocks.length()) {
                    JSONObject nxt = blocks.optJSONObject(i + 1);
                    int nextDp = nxt == null ? -1 : (nxt.optInt("startMin", 540) < 720 ? 0 : (nxt.optInt("startMin", 540) < 1080 ? 1 : 2));
                    if (nextDp == dpIdx) {
                        View subLine = new View(m);
                        subLine.setBackgroundColor(m.HAIRLINE);
                        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
                        slp.leftMargin = m.dp(62);
                        container.addView(subLine, slp);
                    }
                }
            }
        }

        // 3. Evening Reflection Card + 1-tap Export to Journal
        LinearLayout refCard = new LinearLayout(m);
        refCard.setOrientation(LinearLayout.VERTICAL);
        refCard.setBackground(m.round(m.RECESSED, 0, 16));
        refCard.setPadding(m.dp(15), m.dp(12), m.dp(15), m.dp(12));
        CraftViews.attachPressScale(refCard);
        String refText = dp.optString("reflection", "").trim();

        LinearLayout refHead = new LinearLayout(m);
        refHead.setGravity(Gravity.CENTER_VERTICAL);
        refHead.addView(m.text("晚间复盘与留白", 12f, m.SUB, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView toJournal = m.text("写入经历手记 ›", 11.5f, m.ACCENT, true);
        toJournal.setPadding(m.dp(8), m.dp(2), m.dp(2), m.dp(2));
        final int reviewMinutes = totalMins;
        toJournal.setOnClickListener(v -> {
            try {
                StringBuilder sb = new StringBuilder();
                if (!intention.isEmpty()) sb.append("【今日意图】\n").append(intention).append("\n\n");
                if (blocks != null && blocks.length() > 0) {
                    sb.append("【时间块足迹】\n");
                    for (int i = 0; i < blocks.length(); i++) {
                        JSONObject b = blocks.optJSONObject(i);
                        if (b == null) continue;
                        sb.append(b.optBoolean("done", false) ? "✓ " : "○ ")
                            .append(ScheduleConflict.formatMinOfDay(b.optInt("startMin"))).append("–")
                            .append(ScheduleConflict.formatMinOfDay(b.optInt("endMin"))).append(" ")
                            .append(b.optString("title")).append("\n");
                    }
                    sb.append("\n");
                }
                if (!refText.isEmpty()) sb.append("【晚间复盘】\n").append(refText);
                String shortD = selDate[0].length() >= 10 ? selDate[0].substring(5) : selDate[0];
                JSONObject seed = new JSONObject()
                    .put("id", "")
                    .put("taskId", "plan_" + selDate[0])
                    .put("date", selDate[0])
                    .put("range", Store.formatRange(Math.max(15, reviewMinutes)))
                    .put("topic", "节律")
                    .put("mood", "平和")
                    .put("title", "每日计划复盘 · " + shortD)
                    .put("body", sb.toString().trim());
                m.showExpDialog(seed);
            } catch (Exception ignored) { m.showExpDialog(null); }
        });
        refHead.addView(toJournal);
        refCard.addView(refHead);

        TextView tvRef = m.text(refText.isEmpty() ? "结束一天时，点此在全屏纸页记录今日收获与明天微调…" : refText,
            13.5f, refText.isEmpty() ? m.MUTED : m.INK, false);
        tvRef.setLineSpacing(m.dp(3), 1.24f);
        refCard.addView(tvRef, m.vParams(5, 0));
        refCard.setOnClickListener(v -> {
            SpaciousWriter.Config cfg = new SpaciousWriter.Config();
            cfg.headerLabel = "晚间复盘 · " + selDate[0];
            cfg.saveLabel = "保存复盘";
            cfg.bodyHint = "今天哪些安排顺畅落地？有哪些值得肯定或明天调整？";
            cfg.initialBody = dp.optString("reflection", "");
            cfg.quickPrompts = new String[]{"今日完成", "意外收获", "明日微调"};
            cfg.draftKey = "plan_refl_" + selDate[0];
            SpaciousWriter.open(m, m.th, m.fontScale, cfg, (tOut, bOut) -> {
                try {
                    dp.put("reflection", bOut);
                    if (!Store.saveDailyPlan(m, dp)) { m.note("未能保存每日计划"); return; }
                    m.note("已保存晚间复盘");
                    onRefresh.run();
                } catch (Exception ignored) {}
            }, null);
        });
        container.addView(refCard, m.vParams(10, 12));
    }

    private static void renderLongGoalsView(Main m, LinearLayout container, String[] selHorizon, String[] selDate, int[] mode, Runnable onRefresh) {
        // Horizon filter strip
        HorizontalScrollView hsv = new HorizontalScrollView(m);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout hRow = new LinearLayout(m);
        String[] keys = new String[Store.GOAL_HORIZON_KEYS.length + 1];
        String[] labels = new String[Store.GOAL_HORIZON_LABELS.length + 1];
        keys[0] = "all"; labels[0] = "全部";
        for (int i = 0; i < Store.GOAL_HORIZON_KEYS.length; i++) {
            keys[i + 1] = Store.GOAL_HORIZON_KEYS[i];
            labels[i + 1] = Store.GOAL_HORIZON_LABELS[i];
        }
        for (int i = 0; i < keys.length; i++) {
            final String k = keys[i];
            boolean on = k.equals(selHorizon[0]);
            Button hb = m.styledButton(labels[i], on ? m.ACCENT : m.RECESSED, on ? m.ON_ACCENT : m.SUB, 0, 14, 12f, on);
            hb.setPadding(m.dp(12), m.dp(6), m.dp(12), m.dp(6));
            hb.setOnClickListener(v -> { selHorizon[0] = k; onRefresh.run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = m.dp(7);
            hRow.addView(hb, lp);
        }
        hsv.addView(hRow);
        container.addView(hsv, m.vParams(0, 12));

        ArrayList<JSONObject> goals = Store.loadLongGoals(m);
        ArrayList<JSONObject> shown = new ArrayList<>();
        for (JSONObject g : goals) {
            if ("all".equals(selHorizon[0]) || selHorizon[0].equals(g.optString("horizon"))) shown.add(g);
        }

        if (shown.isEmpty()) {
            LinearLayout empty = new LinearLayout(m);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setBackground(m.round(m.RECESSED, 0, 18));
            empty.setPadding(m.dp(18), m.dp(20), m.dp(18), m.dp(20));
            empty.addView(m.text("还没有长期规划", 15f, m.INK, true));
            empty.addView(m.text("写下你的本周、本月、本季或年度目标与里程碑，每天的时间块都能直接关联到这里，让长期成长看得见。", 13f, m.SUB, false), m.vParams(6, 12));
            Button cta = m.styledButton("＋ 写下第一个长期规划", m.ACCENT, m.ON_ACCENT, 0, 14, 13.5f, true);
            cta.setPadding(m.dp(16), m.dp(10), m.dp(16), m.dp(10));
            cta.setOnClickListener(v -> showGoalEditor(m, null, onRefresh));
            empty.addView(cta);
            container.addView(empty, m.vParams(0, 12));
            return;
        }

        for (final JSONObject g : shown) {
            final String status = Store.goalStatus(g);
            boolean dim = !"active".equals(status);
            int pct = Store.computeGoalProgressPct(g);
            JSONArray ms = g.optJSONArray("milestones");
            int mTotal = ms == null ? 0 : ms.length();
            int mDone = 0;
            ArrayList<JSONObject> nextUndone = new ArrayList<>();
            if (ms != null) {
                for (int i = 0; i < ms.length(); i++) {
                    JSONObject item = ms.optJSONObject(i);
                    if (item == null) continue;
                    if (msDone(item)) mDone++;
                    else if (nextUndone.size() < 2) nextUndone.add(item);
                }
            }

            LinearLayout card = new LinearLayout(m);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
            card.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
            CraftViews.applyTintedShadow(card, m.th, 2);
            CraftViews.attachPressScale(card);

            LinearLayout top = new LinearLayout(m);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView hChip = m.text(Store.goalHorizonLabel(g.optString("horizon")), 11f, dim ? m.MUTED : m.ACCENT, true);
            hChip.setBackground(m.round(dim ? m.RECESSED : m.ACCENT_SOFT, 0, 9));
            hChip.setPadding(m.dp(8), m.dp(3), m.dp(8), m.dp(3));
            top.addView(hChip);

            if (!"active".equals(status)) {
                TextView stChip = m.text(goalStatusLabel(status), 10.5f, "achieved".equals(status) ? m.ACCENT : m.SUB, true);
                stChip.setBackground(m.round("achieved".equals(status) ? m.ACCENT_SOFT : m.RECESSED, 0, 8));
                stChip.setPadding(m.dp(7), m.dp(2), m.dp(7), m.dp(2));
                LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(-2, -2);
                stp.leftMargin = m.dp(6);
                top.addView(stChip, stp);
            }

            View sp = new View(m);
            top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));

            String td = g.optString("targetDate", "").trim();
            if (!td.isEmpty()) {
                TextView cd = m.text(daysLeftText(td) + " ›", 11.5f, m.MUTED, false);
                cd.setFontFeatureSettings("tnum");
                top.addView(cd);
            } else {
                top.addView(m.text("›", 15f, m.MUTED, false));
            }
            card.addView(top);

            TextView titleTv = m.text(g.optString("title"), 16f, dim ? m.MUTED : m.INK, true);
            card.addView(titleTv, m.vParams(8, 0));

            String why = g.optString("why", "").trim();
            if (!why.isEmpty()) {
                TextView whyTv = m.text(why, 13f, m.SUB, false);
                whyTv.setMaxLines(2);
                whyTv.setEllipsize(TextUtils.TruncateAt.END);
                card.addView(whyTv, m.vParams(4, 0));
            }

            // Progress bar + numeric summary
            LinearLayout pRow = new LinearLayout(m);
            pRow.setGravity(Gravity.CENTER_VERTICAL);
            String mTxt = mTotal > 0
                ? String.format(Locale.US, "里程碑 %d/%d", mDone, mTotal)
                : "暂未拆解里程碑";
            TextView tvMs = m.text(mTxt, 11.5f, m.MUTED, false);
            tvMs.setFontFeatureSettings("tnum");
            pRow.addView(tvMs, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView tvPct = m.text(pct + "%", 12.5f, dim ? m.MUTED : m.ACCENT, true);
            tvPct.setFontFeatureSettings("tnum");
            pRow.addView(tvPct);
            card.addView(pRow, m.vParams(10, 4));

            ProgressBar pb = new ProgressBar(m, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(100);
            pb.setProgress(pct);
            pb.setProgressTintList(android.content.res.ColorStateList.valueOf(dim ? m.MUTED : m.ACCENT));
            pb.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(m.RECESSED));
            card.addView(pb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(4)));

            // Inline check-off for up to 2 upcoming undone milestones right on the card!
            if (!nextUndone.isEmpty() && "active".equals(status)) {
                LinearLayout msPreview = new LinearLayout(m);
                msPreview.setOrientation(LinearLayout.VERTICAL);
                for (final JSONObject mItem : nextUndone) {
                    LinearLayout mr = new LinearLayout(m);
                    mr.setGravity(Gravity.CENTER_VERTICAL);
                    mr.setPadding(0, m.dp(6), 0, m.dp(2));
                    TextView box = new TextView(m);
                    box.setGravity(Gravity.CENTER);
                    box.setBackground(m.round(Color.TRANSPARENT, m.HAIRLINE, 4));
                    LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(m.dp(15), m.dp(15));
                    blp.rightMargin = m.dp(9);
                    mr.addView(box, blp);
                    TextView mt = m.text(msTitle(mItem), 12.5f, m.INK, false);
                    mt.setMaxLines(1);
                    mt.setEllipsize(TextUtils.TruncateAt.END);
                    mr.addView(mt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    mr.setOnClickListener(v -> {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        try {
                            mItem.put("d", true);
                            mItem.put("done", true);
                            if (!Store.saveLongGoal(m, g)) { m.note("未能保存长期规划"); return; }
                            m.note("已完成里程碑「" + msTitle(mItem) + "」");
                            onRefresh.run();
                        } catch (Exception ignored) {}
                    });
                    msPreview.addView(mr);
                }
                card.addView(msPreview, m.vParams(6, 0));
            }

            // Quiet single action: smart breakdown to Today (Time Block OR Todo)
            if ("active".equals(status)) {
                LinearLayout actRow = new LinearLayout(m);
                Button toToday = m.styledButton("拆解到今日 ›", m.ACCENT_SOFT, m.ACCENT, 0, 12, 12f, true);
                toToday.setPadding(m.dp(12), m.dp(7), m.dp(12), m.dp(7));
                toToday.setOnClickListener(v -> showGoalBreakdownMenu(m, g, () -> {
                    selDate[0] = Store.todayDate();
                    mode[0] = 0;
                    onRefresh.run();
                }));
                actRow.addView(toToday);
                card.addView(actRow, m.vParams(10, 0));
            }

            card.setOnClickListener(v -> showGoalDetail(m, g, onRefresh));
            container.addView(card, m.vParams(0, 10));
        }
    }

    /** Smart breakdown: turns next undone milestone (or goal) into Today's Time Block OR Today's Todo */
    private static void showGoalBreakdownMenu(Main m, JSONObject goal, Runnable onAddedToPlan) {
        String nextMs = firstUndoneMilestone(goal);
        String actionTitle = nextMs.isEmpty() ? ("推进「" + goal.optString("title") + "」") : nextMs;
        String[] opts = {
            "排入今日时间块（自动避开冲突）",
            "生成今日待办任务（可开启番茄专注）"
        };
        android.app.AlertDialog menu = CraftViews.createGlassMenu(m, m.th, m.liquidGlass,
            "拆解到今日 · " + actionTitle, opts, -1, which -> {
                if (which == 0) {
                    showBlockEditor(m, Store.todayDate(), null, goal, onAddedToPlan);
                } else if (which == 1) {
                    try {
                        long now = System.currentTimeMillis();
                        String id = UUID.randomUUID().toString();
                        int sceneIdx = Math.floorMod(id.hashCode(), Themes.SCENES.length);
                        String noteTxt = "来自长期规划「" + goal.optString("title") + "」"
                            + (goal.optString("why", "").trim().isEmpty() ? "" : ("\n初心：" + goal.optString("why").trim()));
                        JSONObject row = new JSONObject()
                            .put("id", id)
                            .put("title", actionTitle)
                            .put("topic", "行动")
                            .put("slot", "day")
                            .put("focused", false)
                            .put("note", noteTxt)
                            .put("end", 0L)
                            .put("done", false)
                            .put("leads", new JSONArray())
                            .put("focusMins", 25)
                            .put("isHabit", false)
                            .put("habitGoalMins", 0)
                            .put("scene", sceneIdx)
                            .put("hasDeadline", false)
                            .put("setId", "")
                            .put("goalId", goal.optString("id"))
                            .put("createdAt", now)
                            .put("sortOrder", 0)
                            .put("plannedDate", Store.todayDate());
                        if (!Alarms.db(m).edit().putString(id, row.toString()).commit()) {
                            m.note("未能保存待办，请检查存储空间"); return;
                        }
                        GrowWidget.refreshAll(m);
                        m.note("已将「" + actionTitle + "」加入今日待办");
                        m.home();
                    } catch (Exception ignored) {}
                }
            });
        m.registerDialog(menu);
        menu.show();
    }

    // Keep the original block identity, linked goal, notes and completed state when a time slot changes.
    static boolean replaceBlock(Main m, String from, String to, JSONObject replacement) throws org.json.JSONException {
        String id = replacement.getString("id");
        if (id.isEmpty()) return false;
        JSONObject source = Store.loadDailyPlan(m, from);
        JSONArray blocks = source.getJSONArray("blocks");
        for (int i = 0; i < blocks.length(); i++) {
            if (!id.equals(blocks.getJSONObject(i).optString("id"))) continue;
            if (from.equals(to)) {
                blocks.put(i, replacement);
                return Store.saveDailyPlan(m, source);
            }
            JSONObject target = Store.loadDailyPlan(m, to);
            JSONArray dest = target.getJSONArray("blocks");
            for (int j = 0; j < dest.length(); j++) {
                if (id.equals(dest.getJSONObject(j).optString("id"))) return false;
            }
            blocks.remove(i);
            dest.put(replacement);
            return Store.saveDailyPlans(m, source, target);
        }
        return false;
    }

    /** Add or Edit a Daily Plan Time Block with live ScheduleConflict detection */
    static void showBlockEditor(Main m, String ymd, JSONObject oldBlock, JSONObject prefillGoal, Runnable onSaved) {
        if (m.isFinishing() || m.isDestroyed()) return;
        final String blockId = oldBlock == null ? "" : oldBlock.optString("id", "");
        long now = System.currentTimeMillis();
        long freeStart = oldBlock == null ? ScheduleConflict.findNextFreeSlot(m,
            Math.max(now, ScheduleConflict.dayTimeMs(ymd, 9 * 60)), 45, null, blockId) : -1L;
        Calendar freeCal = Calendar.getInstance();
        freeCal.setTimeInMillis(freeStart);
        int defaultStart = freeStart > 0 && (Store.dateOf(freeStart).equals(ymd) || prefillGoal != null)
            ? (freeCal.get(Calendar.HOUR_OF_DAY) * 60 + freeCal.get(Calendar.MINUTE))
            : 9 * 60;

        final int[] startMin = {oldBlock == null ? defaultStart : oldBlock.optInt("startMin", defaultStart)};
        final int[] durMins = {oldBlock == null ? 45 : Math.max(5, oldBlock.optInt("endMin", startMin[0] + 45) - startMin[0])};
        final String[] noteHolder = {oldBlock == null ? "" : oldBlock.optString("note", "")};
        final String[] goalId = {oldBlock != null ? oldBlock.optString("goalId", "") : (prefillGoal != null ? prefillGoal.optString("id", "") : "")};
        final String taskId = oldBlock == null ? "" : oldBlock.optString("taskId", "");

        ScrollView sv = new ScrollView(m);
        LinearLayout form = new LinearLayout(m);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(m.dp(20), m.dp(8), m.dp(20), m.dp(18));
        sv.addView(form);

        form.addView(m.text(oldBlock == null ? "添加每日计划时间块 · " + ymd : "编辑计划时间块 · " + ymd, 17f, m.INK, true), m.vParams(0, 10));

        final EditText etTitle = new EditText(m);
        etTitle.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        etTitle.setMaxLines(3);
        etTitle.setHorizontallyScrolling(false);
        etTitle.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        etTitle.setHint("这一时段准备专注做什么？");
        if (oldBlock != null) etTitle.setText(oldBlock.optString("title", ""));
        else if (prefillGoal != null) {
            String nextMs = firstUndoneMilestone(prefillGoal);
            etTitle.setText(nextMs.isEmpty() ? ("推进「" + prefillGoal.optString("title") + "」") : nextMs);
        }
        etTitle.setTextSize(15.5f * m.fontScale);
        etTitle.setTextColor(m.INK);
        etTitle.setHintTextColor(m.MUTED);
        etTitle.setBackground(m.round(m.RECESSED, m.HAIRLINE, 12));
        etTitle.setPadding(m.dp(14), m.dp(12), m.dp(14), m.dp(12));
        form.addView(etTitle, m.vParams(0, 12));

        // Time pickers row
        LinearLayout timeRow = new LinearLayout(m);
        final Button btnStart = m.styledButton("", m.RECESSED, m.INK, m.HAIRLINE, 12, 13.5f, true);
        btnStart.setPadding(m.dp(12), m.dp(10), m.dp(12), m.dp(10));
        btnStart.setFontFeatureSettings("tnum");
        final Button btnDur = m.styledButton("", m.RECESSED, m.INK, m.HAIRLINE, 12, 13.5f, true);
        btnDur.setPadding(m.dp(12), m.dp(10), m.dp(12), m.dp(10));
        btnDur.setFontFeatureSettings("tnum");
        LinearLayout.LayoutParams t1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f);
        t1.rightMargin = m.dp(8);
        timeRow.addView(btnStart, t1);
        timeRow.addView(btnDur, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        form.addView(timeRow, m.vParams(0, 10));

        // Live conflict detection container
        final LinearLayout conflictBox = new LinearLayout(m);
        conflictBox.setOrientation(LinearLayout.VERTICAL);
        form.addView(conflictBox, m.vParams(0, 10));

        final String[] targetYmd = {prefillGoal != null && freeStart > 0 ? Store.dateOf(freeStart) : ymd};
        final Runnable[] refreshCheck = new Runnable[1];
        refreshCheck[0] = () -> {
            int endM = startMin[0] + durMins[0];
            String dayPrefix = targetYmd[0].equals(ymd) ? "" : (targetYmd[0].length() >= 10 ? targetYmd[0].substring(5) + " " : "");
            btnStart.setText("开始  " + dayPrefix + ScheduleConflict.formatMinOfDay(startMin[0]) + " ▾");
            btnDur.setText("时长  " + durMins[0] + " 分钟 ▾");
            conflictBox.removeAllViews();
            if (endM > 1440) {
                conflictBox.addView(m.text("此时间块跨越午夜，请提前开始或缩短时长。", 13f, m.AMBER_INK, true));
                return;
            }
            long blkStartMs = ScheduleConflict.dayTimeMs(targetYmd[0], startMin[0]);
            long blkEndMs = ScheduleConflict.dayTimeMs(targetYmd[0], endM);
            ScheduleConflict.Report rep = ScheduleConflict.check(m, blkStartMs, blkEndMs, taskId, blockId);
            renderConflictBanner(m, conflictBox, rep, freeMs -> {
                Calendar fc = Calendar.getInstance();
                fc.setTimeInMillis(freeMs);
                targetYmd[0] = Store.dateOf(freeMs);
                startMin[0] = Math.min(23 * 60 + 55, fc.get(Calendar.HOUR_OF_DAY) * 60 + fc.get(Calendar.MINUTE));
                refreshCheck[0].run();
            });
        };

        btnStart.setOnClickListener(v -> {
            new TimePickerDialog(m, (tp, h, min) -> {
                startMin[0] = h * 60 + min;
                refreshCheck[0].run();
            }, startMin[0] / 60, startMin[0] % 60, true).show();
        });
        btnDur.setOnClickListener(v -> {
            final int[] opts = {15, 25, 30, 45, 60, 90, 120};
            String[] labels = {"15 分钟", "25 分钟", "30 分钟", "45 分钟", "1 小时", "1.5 小时", "2 小时"};
            int sel = 3;
            for (int i = 0; i < opts.length; i++) if (opts[i] == durMins[0]) sel = i;
            CraftViews.createGlassMenu(m, m.th, m.liquidGlass, "选择计划时长", labels, sel, idx -> {
                durMins[0] = opts[idx];
                refreshCheck[0].run();
            }).show();
        });
        refreshCheck[0].run();

        // Optional linked Long-Term Goal picker
        final ArrayList<JSONObject> goals = Store.loadLongGoals(m);
        if (!goals.isEmpty()) {
            final Button btnGoal = m.styledButton("", m.RECESSED, m.SUB, 0, 12, 13f, false);
            btnGoal.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            btnGoal.setPadding(m.dp(14), m.dp(10), m.dp(14), m.dp(10));
            Runnable syncGoalText = () -> {
                String gTitle = "不关联长期规划";
                for (JSONObject g : goals) if (g.optString("id").equals(goalId[0])) { gTitle = "◎ " + g.optString("title"); break; }
                btnGoal.setText("关联长期规划：" + gTitle + "  ›");
            };
            syncGoalText.run();
            btnGoal.setOnClickListener(v -> {
                String[] gItems = new String[goals.size() + 1];
                gItems[0] = "不关联";
                int selIdx = 0;
                for (int i = 0; i < goals.size(); i++) {
                    gItems[i + 1] = Store.goalHorizonLabel(goals.get(i).optString("horizon")) + " · " + goals.get(i).optString("title");
                    if (goals.get(i).optString("id").equals(goalId[0])) selIdx = i + 1;
                }
                CraftViews.createGlassMenu(m, m.th, m.liquidGlass, "关联到长期规划", gItems, selIdx, idx -> {
                    goalId[0] = idx == 0 ? "" : goals.get(idx - 1).optString("id");
                    syncGoalText.run();
                }).show();
            });
            form.addView(btnGoal, m.vParams(0, 10));
        }

        // Spacious full-screen note button (NO cramped box!)
        final Button btnNote = m.styledButton("", m.RECESSED, m.SUB, 0, 12, 13f, false);
        btnNote.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        btnNote.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
        Runnable syncNoteBtn = () -> {
            String n = noteHolder[0].trim();
            btnNote.setText(n.isEmpty() ? "⤢ 填写详细计划说明（全屏舒展书写） ›" : "⤢ 计划说明：" + (n.length() > 24 ? n.substring(0, 24) + "…" : n) + " ›");
        };
        syncNoteBtn.run();
        btnNote.setOnClickListener(v -> {
            SpaciousWriter.Config cfg = new SpaciousWriter.Config();
            cfg.headerLabel = "计划时间块说明";
            cfg.saveLabel = "完成编辑";
            cfg.initialBody = noteHolder[0];
            cfg.bodyHint = "写下这一时段的具体步骤、准备材料或完成标准…";
            cfg.draftKey = "plan_blk_" + (blockId.isEmpty() ? ymd : blockId);
            SpaciousWriter.open(m, m.th, m.fontScale, cfg, (tOut, bOut) -> {
                noteHolder[0] = bOut;
                syncNoteBtn.run();
            }, null);
        });
        form.addView(btnNote, m.vParams(0, 14));

        // Footer buttons
        LinearLayout foot = new LinearLayout(m);
        final android.app.AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, true, true);
        if (oldBlock != null) {
            Button del = m.styledButton("删除", m.URGENT_BG, m.URGENT, 0, 14, 13.5f, true);
            del.setPadding(m.dp(12), m.dp(11), m.dp(12), m.dp(11));
            del.setOnClickListener(v -> {
                JSONObject dp = Store.loadDailyPlan(m, ymd);
                JSONArray arr = dp.optJSONArray("blocks");
                JSONArray next = new JSONArray();
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject item = arr.optJSONObject(i);
                        if (item != null && !blockId.equals(item.optString("id"))) next.put(item);
                    }
                }
                try { dp.put("blocks", next); } catch (Exception e) { m.note("删除失败"); return; }
                if (!Store.saveDailyPlan(m, dp)) { m.note("未能删除时间块"); return; }
                d.dismiss();
                if (onSaved != null) onSaved.run();
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.rightMargin = m.dp(8);
            foot.addView(del, dlp);
        }

        Button cancel = m.styledButton("取消", m.RECESSED, m.SUB, 0, 14, 13.5f, false);
        cancel.setPadding(m.dp(12), m.dp(11), m.dp(12), m.dp(11));
        cancel.setOnClickListener(v -> d.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = m.dp(8);
        foot.addView(cancel, clp);

        Button save = m.styledButton(oldBlock == null ? "加入每日计划" : "保存修改", m.ACCENT, m.ON_ACCENT, 0, 14, 14f, true);
        save.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
        save.setOnClickListener(v -> {
            String title = etTitle.getText().toString().trim();
            if (title.isEmpty()) { m.note("请填写时间块标题"); return; }
            int eMin = startMin[0] + durMins[0];
            if (eMin > 1440) {
                m.note("此时间块跨越午夜，请提前开始或缩短时长"); return;
            }
            try {
                boolean saved;
                if (oldBlock == null) {
                    saved = Store.addDailyPlanBlock(m, targetYmd[0], startMin[0], eMin, title, noteHolder[0], goalId[0], taskId);
                } else {
                    JSONObject changed = new JSONObject(oldBlock.toString())
                        .put("startMin", startMin[0]).put("endMin", eMin).put("title", title)
                        .put("note", noteHolder[0]).put("goalId", goalId[0]);
                    saved = replaceBlock(m, ymd, targetYmd[0], changed);
                }
                if (!saved) { m.note("未能保存时间块，请检查存储空间"); return; }
            } catch (Exception e) { m.note("时间块保存失败，请重试"); return; }
            d.dismiss();
            m.note("已更新" + ScheduleConflict.formatDayLabel(targetYmd[0]) + "的每日计划");
            if (onSaved != null) onSaved.run();
        });
        foot.addView(save, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f));
        form.addView(foot);
        m.registerDialog(d);
        d.show();
    }

    /** Pick an active task to schedule into a daily time block */
    private static void showPickTaskForPlan(Main m, String ymd, Runnable onRefresh) {
        if (m.isFinishing() || m.isDestroyed()) return;
        ArrayList<JSONObject> active = new ArrayList<>();
        for (JSONObject t : m.loadAllTasks()) if (!t.optBoolean("done", false)) active.add(t);
        if (active.isEmpty()) { m.note("当前没有进行中的待办可引入"); return; }
        String[] titles = new String[active.size()];
        for (int i = 0; i < active.size(); i++) {
            JSONObject t = active.get(i);
            titles[i] = t.optString("title") + "（约 " + t.optInt("focusMins", 25) + " 分钟）";
        }
        android.app.AlertDialog pickMenu = CraftViews.createGlassMenu(m, m.th, m.liquidGlass, "选择待办排入时间块", titles, -1, idx -> {
            JSONObject t = active.get(idx);
            int dur = ScheduleConflict.safeDurationMins(t, "focusMins", 25);
            long free = ScheduleConflict.findNextFreeSlot(m, ScheduleConflict.dayTimeMs(ymd, 9 * 60),
                dur, t.optString("id"), "");
            if (free <= 0L) { m.note(ScheduleConflict.NO_SLOT); return; }
            Calendar fc = Calendar.getInstance();
            fc.setTimeInMillis(free);
            String date = Store.dateOf(free);
            int sMin = fc.get(Calendar.HOUR_OF_DAY) * 60 + fc.get(Calendar.MINUTE);
            if (!Store.addDailyPlanBlock(m, date, sMin, sMin + dur, t.optString("title"),
                    t.optString("note", ""), t.optString("goalId", ""), t.optString("id"))) {
                m.note("未能保存时间块，请检查存储空间"); return;
            }
            m.note("已排入" + ScheduleConflict.formatDayLabel(date) + " " + ScheduleConflict.formatMinOfDay(sMin)
                + "–" + ScheduleConflict.formatMinOfDay(sMin + dur));
            if (onRefresh != null) onRefresh.run();
        });
        m.registerDialog(pickMenu);
        pickMenu.show();
    }

    /** Detail sheet for a Long-Term Goal with status lifecycle, invested-time tally & borderless milestones */
    static void showGoalDetail(Main m, final JSONObject goal, Runnable onChanged) {
        if (m.isFinishing() || m.isDestroyed()) return;
        final Dialog dlg = new Dialog(m, m.th.dark ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(m.CANVAS));
            if (Build.VERSION.SDK_INT < 35) {
                w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                w.setStatusBarColor(m.CANVAS);
                w.setNavigationBarColor(m.CANVAS);
            }
        }

        final int pH = m.dp(18), pTop = m.dp(10), pBot = m.dp(16);
        LinearLayout root = new LinearLayout(m);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(m.CANVAS);
        root.setPadding(pH, pTop, pH, pBot);
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(pH + bars.left, pTop + bars.top, pH + bars.right, pBot + bars.bottom);
            } else {
                v.setPadding(pH + ins.getSystemWindowInsetLeft(), pTop + ins.getSystemWindowInsetTop(),
                    pH + ins.getSystemWindowInsetRight(), pBot + ins.getSystemWindowInsetBottom());
            }
            return ins;
        });

        ScrollView sv = new ScrollView(m);
        final LinearLayout content = new LinearLayout(m);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, 0, 0, m.dp(24));
        sv.addView(content);

        LinearLayout topBar = new LinearLayout(m);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        Button back = m.styledButton("‹ 返回", m.RECESSED, m.SUB, 0, 18, 13.5f, false);
        back.setPadding(m.dp(14), m.dp(8), m.dp(14), m.dp(8));
        back.setOnClickListener(v -> dlg.dismiss());
        topBar.addView(back);
        topBar.addView(new View(m), new LinearLayout.LayoutParams(0, 1, 1f));
        Button editBtn = m.styledButton("编辑规划", m.RECESSED, m.INK, 0, 18, 13f, true);
        editBtn.setPadding(m.dp(14), m.dp(8), m.dp(14), m.dp(8));
        topBar.addView(editBtn);
        root.addView(topBar, m.vParams(0, 12));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final Runnable[] renderGoal = new Runnable[1];
        renderGoal[0] = () -> {
            content.removeAllViews();
            int pct = Store.computeGoalProgressPct(goal);
            String curStatus = Store.goalStatus(goal);
            TextView hChip = m.text(Store.goalHorizonLabel(goal.optString("horizon"))
                + (goal.optString("targetDate").isEmpty() ? "" : " · 目标 " + goal.optString("targetDate") + "（" + daysLeftText(goal.optString("targetDate")) + "）"),
                12f, m.ACCENT, true);
            hChip.setFontFeatureSettings("tnum");
            content.addView(hChip);

            TextView title = m.text(goal.optString("title"), 22f, m.INK, true);
            content.addView(title, m.vParams(6, 8));

            // Status lifecycle pills (进行中 / 暂缓 / 已达成)
            LinearLayout stRow = new LinearLayout(m);
            String[][] stOpts = {{"active", "进行中"}, {"paused", "暂缓"}, {"achieved", "已达成"}};
            for (String[] so : stOpts) {
                boolean on = so[0].equals(curStatus);
                Button sb = m.styledButton(so[1], on ? m.ACCENT_SOFT : m.RECESSED, on ? m.ACCENT : m.SUB, on ? m.ACCENT : 0, 11, 11.5f, on);
                sb.setPadding(m.dp(10), m.dp(5), m.dp(10), m.dp(5));
                sb.setOnClickListener(v -> {
                    try {
                        goal.put("status", so[0]);
                        goal.put("archived", "achieved".equals(so[0]));
                        if (!Store.saveLongGoal(m, goal)) { m.note("未能保存长期规划"); return; }
                        renderGoal[0].run();
                    } catch (Exception ignored) {}
                });
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
                slp.rightMargin = m.dp(7);
                stRow.addView(sb, slp);
            }
            content.addView(stRow, m.vParams(0, 10));

            ProgressBar pb = new ProgressBar(m, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(100);
            pb.setProgress(pct);
            pb.setProgressTintList(android.content.res.ColorStateList.valueOf(m.ACCENT));
            pb.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(m.RECESSED));
            content.addView(pb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(5)));

            // Invested-time tally across daily plans
            String gid = goal.optString("id");
            int linkedBlocks = 0, linkedMins = 0;
            if (!gid.isEmpty()) {
                for (JSONObject plan : Store.loadAllDailyPlans(m)) {
                    JSONArray blks = plan.optJSONArray("blocks");
                    if (blks == null) continue;
                    for (int i = 0; i < blks.length(); i++) {
                        JSONObject b = blks.optJSONObject(i);
                        if (b != null && gid.equals(b.optString("goalId"))) {
                            linkedBlocks++;
                            linkedMins += Math.max(0, b.optInt("endMin", 0) - b.optInt("startMin", 0));
                        }
                    }
                }
            }
            String pctLine = "当前达成进度 " + pct + "%"
                + (linkedBlocks > 0 ? ("  ·  已关联 " + linkedBlocks + " 个时间块（" + Store.formatDurationCn(linkedMins) + "）") : "");
            TextView pctTv = m.text(pctLine, 12.5f, m.SUB, false);
            pctTv.setFontFeatureSettings("tnum");
            content.addView(pctTv, m.vParams(5, 14));

            // Vision & Notes (recessed paper wash -> tap edits in SpaciousWriter!)
            LinearLayout noteCard = new LinearLayout(m);
            noteCard.setOrientation(LinearLayout.VERTICAL);
            noteCard.setBackground(m.round(m.RECESSED, 0, 16));
            noteCard.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
            CraftViews.attachPressScale(noteCard);
            LinearLayout nh = new LinearLayout(m);
            nh.addView(m.text("愿景与执行路径", 13f, m.ACCENT, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            nh.addView(m.text("⤢ 全屏编辑 ›", 11.5f, m.MUTED, false));
            noteCard.addView(nh);
            String why = goal.optString("why", "").trim();
            String note = goal.optString("note", "").trim();
            String combined = (why.isEmpty() ? "" : "初心：" + why + (note.isEmpty() ? "" : "\n\n")) + note;
            TextView tvBody = m.text(combined.isEmpty() ? "轻点这里，在全屏纸页中写下为什么做这件事、阶段策略与关键行动…" : combined,
                14.5f, combined.isEmpty() ? m.MUTED : m.INK, false);
            tvBody.setLineSpacing(m.dp(4), 1.26f);
            noteCard.addView(tvBody, m.vParams(8, 0));
            noteCard.setOnClickListener(v -> {
                SpaciousWriter.Config cfg = new SpaciousWriter.Config();
                cfg.headerLabel = "规划路径 · " + goal.optString("title");
                cfg.saveLabel = "保存路径";
                cfg.showTitle = true;
                cfg.titleHint = "一句话初心（为什么重要）";
                cfg.initialTitle = goal.optString("why", "");
                cfg.initialBody = goal.optString("note", "");
                cfg.bodyHint = "自由写下阶段路径、关键方法、可能遇到的阻力与应对…";
                cfg.quickPrompts = new String[]{"阶段策略", "每周投入", "关键障碍", "达成标志"};
                cfg.draftKey = "goal_path_" + gid;
                SpaciousWriter.open(m, m.th, m.fontScale, cfg, (tOut, bOut) -> {
                    try {
                        goal.put("why", tOut);
                        goal.put("note", bOut);
                        if (!Store.saveLongGoal(m, goal)) { m.note("未能保存长期规划"); return; }
                        renderGoal[0].run();
                    } catch (Exception ignored) {}
                }, null);
            });
            content.addView(noteCard, m.vParams(0, 14));

            // Borderless Milestones checklist
            LinearLayout msHead = new LinearLayout(m);
            msHead.setGravity(Gravity.CENTER_VERTICAL);
            msHead.addView(m.text("关键里程碑", 14.5f, m.INK, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button editMs = m.styledButton("⤢ 编辑里程碑", m.ACCENT_SOFT, m.ACCENT, 0, 12, 12f, true);
            editMs.setPadding(m.dp(11), m.dp(6), m.dp(11), m.dp(6));
            editMs.setOnClickListener(v -> {
                StringBuilder existing = new StringBuilder();
                JSONArray arr = goal.optJSONArray("milestones");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject item = arr.optJSONObject(i);
                        String mt = msTitle(item);
                        if (!mt.isEmpty()) {
                            if (existing.length() > 0) existing.append('\n');
                            existing.append(mt);
                        }
                    }
                }
                SpaciousWriter.Config cfg = new SpaciousWriter.Config();
                cfg.headerLabel = "编辑里程碑（每行一项）";
                cfg.saveLabel = "保存里程碑";
                cfg.subtitle = "每行写一个清晰的里程碑节点，同名节点的已完成状态会自动保留。";
                cfg.initialBody = existing.toString();
                cfg.bodyHint = "例如：\n完成核心模块调研与方案定稿\n上线第一版并收集真实反馈\n整理复盘并形成长期方法论";
                cfg.draftKey = "goal_ms_" + gid;
                SpaciousWriter.open(m, m.th, m.fontScale, cfg, (tOut, bOut) -> {
                    try {
                        HashMap<String, ArrayDeque<Boolean>> prevDone = new HashMap<>();
                        JSONArray oldArr = goal.optJSONArray("milestones");
                        if (oldArr != null) {
                            for (int i = 0; i < oldArr.length(); i++) {
                                JSONObject it = oldArr.optJSONObject(i);
                                if (it != null) prevDone.computeIfAbsent(msTitle(it), key -> new ArrayDeque<>()).addLast(msDone(it));
                            }
                        }
                        JSONArray next = new JSONArray();
                        for (String line : bOut.split("\\r?\\n")) {
                            String s = line.trim();
                            if (!s.isEmpty()) {
                                ArrayDeque<Boolean> states = prevDone.get(s);
                                boolean wasDone = states != null && Boolean.TRUE.equals(states.pollFirst());
                                next.put(new JSONObject().put("t", s).put("d", wasDone).put("title", s).put("done", wasDone));
                            }
                        }
                        goal.put("milestones", next);
                        if (!Store.saveLongGoal(m, goal)) { m.note("未能保存长期规划"); return; }
                        renderGoal[0].run();
                    } catch (Exception ignored) {}
                }, null);
            });
            msHead.addView(editMs);
            content.addView(msHead, m.vParams(0, 6));

            JSONArray msArr = goal.optJSONArray("milestones");
            if (msArr == null || msArr.length() == 0) {
                TextView emptyMs = m.text("暂无里程碑，点右上角「编辑里程碑」每行写一个节点即可。", 13f, m.MUTED, false);
                emptyMs.setPadding(m.dp(4), m.dp(6), m.dp(4), m.dp(12));
                content.addView(emptyMs);
            } else {
                for (int i = 0; i < msArr.length(); i++) {
                    final JSONObject item = msArr.optJSONObject(i);
                    if (item == null) continue;
                    final boolean done = msDone(item);
                    LinearLayout row = new LinearLayout(m);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(m.dp(4), m.dp(11), m.dp(4), m.dp(11));

                    TextView chk = new TextView(m);
                    chk.setGravity(Gravity.CENTER);
                    chk.setText(done ? "✓" : "");
                    chk.setTextSize(11f);
                    chk.setTextColor(m.ON_ACCENT);
                    chk.setBackground(m.round(done ? m.ACCENT : Color.TRANSPARENT, done ? m.ACCENT : m.HAIRLINE, 4));
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(m.dp(17), m.dp(17));
                    clp.rightMargin = m.dp(12);
                    row.addView(chk, clp);

                    TextView txt = m.text(msTitle(item), 14.5f, done ? m.MUTED : m.INK, !done);
                    if (done) txt.setPaintFlags(txt.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                    row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    row.setOnClickListener(v -> {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        try {
                            item.put("d", !done);
                            item.put("done", !done);
                            if (!Store.saveLongGoal(m, goal)) { m.note("未能保存长期规划"); return; }
                            renderGoal[0].run();
                        } catch (Exception ignored) {}
                    });
                    content.addView(row);
                    if (i + 1 < msArr.length()) {
                        View hr = new View(m);
                        hr.setBackgroundColor(m.HAIRLINE);
                        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
                        hlp.leftMargin = m.dp(33);
                        content.addView(hr, hlp);
                    }
                }
            }

            // Bottom actions (single solid CTA + quiet delete)
            LinearLayout acts = new LinearLayout(m);
            Button toToday = m.styledButton("拆解到今日计划 / 待办", m.ACCENT, m.ON_ACCENT, 0, 14, 14f, true);
            toToday.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
            toToday.setOnClickListener(v -> showGoalBreakdownMenu(m, goal, () -> {
                renderGoal[0].run();
            }));
            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f);
            lp1.rightMargin = m.dp(8);
            acts.addView(toToday, lp1);

            Button delBtn = m.styledButton("删除", m.URGENT_BG, m.URGENT, 0, 14, 13.5f, true);
            delBtn.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
            delBtn.setOnClickListener(v -> {
                android.app.AlertDialog cm = CraftViews.createGlassMenu(m, m.th, m.liquidGlass,
                    "确认删除长期规划「" + goal.optString("title") + "」？",
                    new String[]{"确认删除", "取消"}, -1, idx -> {
                        if (idx != 0) return;
                        if (!Store.deleteLongGoal(m, gid)) { m.note("删除失败，请重试"); return; }
                        dlg.dismiss();
                        m.note("已删除该长期规划");
                    });
                m.registerDialog(cm);
                cm.show();
            });
            acts.addView(delBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));
            content.addView(acts, m.vParams(18, 8));
        };

        editBtn.setOnClickListener(v -> showGoalEditor(m, goal, renderGoal[0]));
        renderGoal[0].run();
        dlg.setContentView(root);
        dlg.setOnDismissListener(d -> {
            if (onChanged != null && !m.isFinishing() && !m.isDestroyed()) onChanged.run();
        });
        m.registerDialog(dlg);
        dlg.show();
        if (w != null && Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController wic = w.getInsetsController();
            if (wic != null) {
                int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                wic.setSystemBarsAppearance(m.th.dark ? 0 : light, light);
            }
        }
        if (w != null) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    /** Create or Edit a Long-Term Goal */
    static void showGoalEditor(Main m, JSONObject oldGoal, Runnable onSaved) {
        if (m.isFinishing() || m.isDestroyed()) return;
        final String[] horizon = {oldGoal == null ? "month" : oldGoal.optString("horizon", "month")};
        final String[] targetDate = {oldGoal == null ? Store.shiftDate(Store.todayDate(), 30) : oldGoal.optString("targetDate", "")};
        final String[] whyHolder = {oldGoal == null ? "" : oldGoal.optString("why", "")};
        final String[] noteHolder = {oldGoal == null ? "" : oldGoal.optString("note", "")};

        ScrollView sv = new ScrollView(m);
        LinearLayout form = new LinearLayout(m);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(m.dp(20), m.dp(8), m.dp(20), m.dp(18));
        sv.addView(form);

        form.addView(m.text(oldGoal == null ? "新建长期规划" : "编辑长期规划", 17.5f, m.INK, true), m.vParams(0, 10));

        final EditText etTitle = new EditText(m);
        etTitle.setHint("规划名称，例如：完成年度专业进阶 / 养成晨跑习惯");
        if (oldGoal != null) etTitle.setText(oldGoal.optString("title", ""));
        etTitle.setTextSize(15.5f * m.fontScale);
        etTitle.setTextColor(m.INK);
        etTitle.setHintTextColor(m.MUTED);
        etTitle.setBackground(m.round(m.RECESSED, m.HAIRLINE, 12));
        etTitle.setPadding(m.dp(14), m.dp(12), m.dp(14), m.dp(12));
        form.addView(etTitle, m.vParams(0, 12));

        form.addView(m.text("规划周期", 12.5f, m.SUB, true), m.vParams(0, 6));
        final HorizontalScrollView hScroll = new HorizontalScrollView(m);
        hScroll.setHorizontalScrollBarEnabled(false);
        final LinearLayout hRow = new LinearLayout(m);
        hScroll.addView(hRow);
        final Runnable[] renderH = new Runnable[1];
        renderH[0] = () -> {
            hRow.removeAllViews();
            for (int i = 0; i < Store.GOAL_HORIZON_KEYS.length; i++) {
                final String k = Store.GOAL_HORIZON_KEYS[i];
                boolean on = k.equals(horizon[0]);
                Button b = m.styledButton(Store.GOAL_HORIZON_LABELS[i], on ? m.ACCENT : m.RECESSED, on ? m.ON_ACCENT : m.SUB, 0, 12, 12.5f, on);
                b.setPadding(m.dp(12), m.dp(7), m.dp(12), m.dp(7));
                b.setOnClickListener(v -> { horizon[0] = k; renderH[0].run(); });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.rightMargin = m.dp(7);
                hRow.addView(b, lp);
            }
        };
        renderH[0].run();
        form.addView(hScroll, m.vParams(0, 12));

        final Button btnDate = m.styledButton("", m.RECESSED, m.INK, m.HAIRLINE, 12, 13.5f, false);
        btnDate.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        btnDate.setPadding(m.dp(14), m.dp(10), m.dp(14), m.dp(10));
        btnDate.setFontFeatureSettings("tnum");
        Runnable syncDate = () -> btnDate.setText("目标日期    " + (targetDate[0].isEmpty() ? "暂不限定" : targetDate[0]) + "  ›");
        syncDate.run();
        btnDate.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            try {
                Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(targetDate[0]);
                if (d != null) cal.setTime(d);
            } catch (Exception ignored) {}
            new DatePickerDialog(m, (view, y, mo, day) -> {
                targetDate[0] = String.format(Locale.US, "%04d-%02d-%02d", y, mo + 1, day);
                syncDate.run();
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
        });
        form.addView(btnDate, m.vParams(0, 10));

        final Button btnWrite = m.styledButton("", m.RECESSED, m.SUB, 0, 12, 13f, false);
        btnWrite.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        btnWrite.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
        Runnable syncWrite = () -> {
            boolean hasText = !whyHolder[0].trim().isEmpty() || !noteHolder[0].trim().isEmpty();
            btnWrite.setText(hasText ? "⤢ 已填写初心与路径（点此全屏修改） ›" : "⤢ 填写初心与详细规划路径（全屏纸页） ›");
        };
        syncWrite.run();
        btnWrite.setOnClickListener(v -> {
            SpaciousWriter.Config cfg = new SpaciousWriter.Config();
            cfg.headerLabel = "长期规划初心与路径";
            cfg.saveLabel = "完成编辑";
            cfg.showTitle = true;
            cfg.titleHint = "一句话初心（为什么这件事重要）";
            cfg.initialTitle = whyHolder[0];
            cfg.initialBody = noteHolder[0];
            cfg.bodyHint = "在舒展纸页上写下你的长期策略、节奏和预期收获…";
            cfg.quickPrompts = new String[]{"长期愿景", "拆解思路", "每周节奏"};
            cfg.draftKey = "goal_edit_" + (oldGoal == null ? "new" : oldGoal.optString("id", "edit"));
            SpaciousWriter.open(m, m.th, m.fontScale, cfg, (tOut, bOut) -> {
                whyHolder[0] = tOut;
                noteHolder[0] = bOut;
                syncWrite.run();
            }, null);
        });
        form.addView(btnWrite, m.vParams(0, 14));

        LinearLayout foot = new LinearLayout(m);
        final android.app.AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, true, true);
        Button cancel = m.styledButton("取消", m.RECESSED, m.SUB, 0, 14, 13.5f, false);
        cancel.setPadding(m.dp(12), m.dp(11), m.dp(12), m.dp(11));
        cancel.setOnClickListener(v -> d.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = m.dp(8);
        foot.addView(cancel, clp);

        Button save = m.styledButton(oldGoal == null ? "创建长期规划" : "保存规划", m.ACCENT, m.ON_ACCENT, 0, 14, 14f, true);
        save.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
        save.setOnClickListener(v -> {
            String title = etTitle.getText().toString().trim();
            if (title.isEmpty()) { m.note("请填写规划名称"); return; }
            try {
                JSONObject g = oldGoal == null ? new JSONObject() : oldGoal;
                if (g.optString("id").isEmpty()) g.put("id", "goal_" + UUID.randomUUID().toString().substring(0, 8));
                g.put("title", title);
                g.put("horizon", horizon[0]);
                g.put("targetDate", targetDate[0]);
                g.put("why", whyHolder[0].trim());
                g.put("note", noteHolder[0].trim());
                if (g.optJSONArray("milestones") == null) g.put("milestones", new JSONArray());
                if (!g.has("createdAt")) g.put("createdAt", System.currentTimeMillis());
                if (!Store.saveLongGoal(m, g)) { m.note("未能保存长期规划"); return; }
                d.dismiss();
                m.note("已保存长期规划");
                if (onSaved != null) onSaved.run();
            } catch (Exception ignored) {}
        });
        foot.addView(save, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f));
        form.addView(foot);
        m.registerDialog(d);
        d.show();
    }

    /** Shared Schedule Conflict Banner rendered inside PlanCenter & Task Claim Detail Page */
    interface OnPickFreeSlot {
        void onPick(long freeStartMs);
    }

    static void renderConflictBanner(Main m, LinearLayout parent, ScheduleConflict.Report rep, OnPickFreeSlot onPickFree) {
        if (rep == null) return;
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(14), m.dp(12), m.dp(14), m.dp(12));

        if (!rep.hasConflicts()) {
            box.setBackground(m.round(m.ACCENT_SOFT, 0, 14));
            TextView ok = m.text("✓ 该时段暂无其他安排（" + rep.dateText() + " " + rep.windowText() + "）", 13f, m.ACCENT, true);
            ok.setFontFeatureSettings("tnum");
            box.addView(ok);
            String loadHint = rep.dayPlannedMins >= 360
                ? String.format(Locale.US, "已核对待办、每日计划与定时提醒；当日已排 %s，建议适当留白。", Store.formatDurationCn(rep.dayPlannedMins))
                : "已自动核对所有待办截止窗口、每日计划时间块与定时工作提醒，可放心安排。";
            box.addView(m.text(loadHint, 11.5f, m.SUB, false), m.vParams(3, 0));
        } else {
            box.setBackground(m.round(m.AMBER_BG, 0, 14));
            TextView warn = m.text("⚠ 检测到 " + rep.conflicts.size() + " 项日程重叠（" + rep.dateText() + " " + rep.windowText() + "）", 13f, m.AMBER_INK, true);
            warn.setFontFeatureSettings("tnum");
            box.addView(warn);
            int limit = Math.min(3, rep.conflicts.size());
            for (int i = 0; i < limit; i++) {
                ScheduleConflict.Item it = rep.conflicts.get(i);
                TextView row = m.text("• [" + it.source + "] " + it.title + "（" + it.timeRangeText() + "，重叠 " + it.overlapMins + " 分钟）", 12f, m.AMBER_INK, false);
                row.setFontFeatureSettings("tnum");
                box.addView(row, m.vParams(4, 0));
            }
            if (rep.conflicts.size() > limit) {
                box.addView(m.text("… 等共 " + rep.conflicts.size() + " 项冲突安排", 11.5f, m.AMBER_INK, false), m.vParams(3, 0));
            }
            if (onPickFree != null && rep.suggestedFreeStartMs > 0L) {
                long sugEnd = rep.suggestedFreeStartMs + rep.durationMins() * 60000L;
                SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.US);
                String sugDay = ScheduleConflict.formatDayLabel(Store.dateOf(rep.suggestedFreeStartMs));
                String sugLabel = "一键改至空闲时段（" + sugDay + " " + hm.format(new Date(rep.suggestedFreeStartMs)) + "–" + hm.format(new Date(sugEnd)) + "）";
                Button fixBtn = m.styledButton(sugLabel, m.ELEVATED, m.ACCENT, 0, 11, 12f, true);
                fixBtn.setFontFeatureSettings("tnum");
                fixBtn.setPadding(m.dp(12), m.dp(8), m.dp(12), m.dp(8));
                fixBtn.setOnClickListener(v -> onPickFree.onPick(rep.suggestedFreeStartMs));
                box.addView(fixBtn, m.vParams(8, 0));
            } else if (onPickFree != null) {
                box.addView(m.text(ScheduleConflict.NO_SLOT, 12f, m.AMBER_INK, false), m.vParams(6, 0));
            }
        }
        parent.addView(box);
    }

    private static String daysLeftText(String ymd) {
        try {
            long target = ScheduleConflict.dayStartMs(ymd);
            long today = ScheduleConflict.dayStartMs(Store.todayDate());
            long days = Math.round((target - today) / 86400000.0);
            if (days > 0) return "还有 " + days + " 天";
            if (days == 0) return "就是今天";
            return "已过 " + (-days) + " 天";
        } catch (Exception e) {
            return ymd;
        }
    }
}
