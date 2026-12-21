package cn.grow.personal;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

/**
 * Tab 0 (待办 Scenic Cards + Rich Task/Habit Detail Modal + Quick Menu + Future Countdowns)
 * & Tab 1 (待办集 Color-Coded Sets + Micro-Action Pool).
 */
public class TabTodo {

    static void renderTodoTab(Main m) {
        ArrayList<JSONObject> records = m.loadAllTasks();
        ArrayList<JSONObject> active = new ArrayList<>();
        ArrayList<JSONObject> doneList = new ArrayList<>();
        int pending = 0, pendingMins = 0;
        int plannedDone = 0, cntAll = 0, cntHabit = 0, cntRem = 0, todayDone = 0, planned = 0, minutesLeft = 0;
        String today = Store.todayDate();
        for (JSONObject t : records) {
            if (m.filterSetId != null && !m.filterSetId.isEmpty() && !m.filterSetId.equals(t.optString("setId"))) continue;
            if (t.optBoolean("done")) {
                doneList.add(t);
                if (today.equals(t.optString("plannedDate"))) plannedDone++;
                if (t.optLong("completedAt") > 0 && today.equals(Store.dateOf(t.optLong("completedAt")))) todayDone++;
            } else {
                boolean isH = t.optBoolean("isHabit", false);
                JSONArray ls = t.optJSONArray("leads");
                boolean isR = ls != null && ls.length() > 0 && t.optBoolean("hasDeadline", true);
                cntAll++;
                if (DayPlan.earlier(t, today)) { pending++; pendingMins += DayPlan.minutes(t); }
                if (isH) cntHabit++;
                if (isR) cntRem++;
                if (today.equals(t.optString("plannedDate"))) {
                    planned++;
                    minutesLeft += DayPlan.minutes(t);
                }
                if (TaskQueue.matches(t, m.todoFilter, m.filterSetId, today)) active.add(t);
            }
        }

        Store.GlobalStats gs = Store.computeGlobalStats(m, 0);
        LinearLayout top = new LinearLayout(m);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        m.page.addView(top, m.vParams(0, 9));

        LinearLayout titleBox = new LinearLayout(m);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        top.addView(titleBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        boolean slim = m.getResources().getConfiguration().screenWidthDp < 365 || m.fontScale > 1.12f;
        String[] scopes = {"全部", "习惯", "提醒", "今天"};
        String heading = m.todoFilter == 0 ? "待办" : scopes[m.todoFilter] + "待办";
        if (m.filterSetId != null && !m.filterSetId.isEmpty()) {
            for (JSONObject s : Store.loadSets(m)) {
                if (m.filterSetId.equals(s.optString("id"))) { heading = s.optString("name", "待办"); break; }
            }
        }
        TextView h1 = m.text(titleBox, heading, 24, m.INK, true);
        h1.setMaxLines(1);
        h1.setEllipsize(TextUtils.TruncateAt.END);
        if (m.filterSetId != null && !m.filterSetId.isEmpty()) {
            TextView clr = m.text(titleBox, "‹ 返回全部待办", 11.5f, m.ACCENT, true);
            clr.setOnClickListener(v -> { m.filterSetId = ""; m.todoFilter = 0; m.justCompleted = null; m.home(); });
        } else {
            TextView summary = m.text(titleBox, slim
                ? active.size() + " 待做 · " + todayDone + " 完成"
                : m.todoFilter == 0
                ? Store.shortDateLabel() + "  ·  完成 " + todayDone + " 项"
                : active.size() + " 项待做  ·  今日完成 " + todayDone + " 项", 12, m.SUB, false);
            summary.setMaxLines(1);
            summary.setEllipsize(TextUtils.TruncateAt.END);
            titleBox.setOnClickListener(v -> { m.tab = 2; m.home(); });
            titleBox.setContentDescription("查看今日统计，完成 " + todayDone + " 项，专注 " + Store.formatSeconds(gs.todaySec));
        }

        boolean dayView = m.todoFilter == TaskQueue.TODAY;
        boolean singleMode = m.singleTaskMode();
        boolean listMode = !singleMode && Store.settingsDb(m).getBoolean("taskListMode", false);
        Button find = m.styledButton(top, "查找", Color.TRANSPARENT, m.INK, 0, 14, 10, 9, v -> TaskSearch.open(m));
        find.setMinimumHeight(m.dp(44));
        find.setContentDescription("查找待办");
        Toolbox.space(m, find);
        if (!singleMode && m.filterSetId.isEmpty()) {
            Button layoutButton = m.styledButton(top, "布局", Color.TRANSPARENT, m.SUB, 0, 14, 9, 9, v -> HomeLayout.edit(m));
            layoutButton.setMinimumHeight(m.dp(44));
            layoutButton.setContentDescription("自定义工作台");
            Toolbox.space(m, layoutButton);
        }
        Toolbox.button(m, top);

        if (m.justCompleted != null) showFinishBar(m, active, todayDone, dayView);
        if (m.returnScroll < 0) Toolbox.shortcuts(m);
        LinearLayout actions = new LinearLayout(m);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        m.page.addView(actions, m.vParams(0, 8));
        if (m.returnScroll >= 0) {
            boolean fromList = Store.settingsDb(m).getBoolean("taskListMode", false);
            Button back = m.styledButton(actions, fromList ? "‹ 返回清单" : "‹ 返回重点", m.RECESSED, m.ACCENT, 0, 14, 12, 10, v -> m.leaveTask());
            back.setMinimumHeight(m.dp(44));
            back.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        } else addModes(m, actions, slim, singleMode, listMode);

        if (singleMode) {
            Button create = m.styledButton(actions, slim ? "新建" : "＋ 新建", m.ACCENT, m.ON_ACCENT, 0, 14, 10, 9, v -> m.editTask(null));
            create.setContentDescription("新建待办");
            Toolbox.space(m, create);
        } else {
            Button focus = m.styledButton(actions, "自由专注", m.ELEVATED, m.ACCENT, m.HAIRLINE, 14, 11, 9, v -> m.launchQuickFocus());
            focus.setMinimumHeight(m.dp(44));
        }

        if (!singleMode) QuickCapture.inline(m);
        if (m.returnScroll < 0 && (!m.notifyOn() || !Alarms.exact(m))) {
            Button permPill = m.styledButton(m.page, "提醒权限未开启  ·  去设置  ›", m.URGENT_BG, m.URGENT, 0, 12, 10, 9, v -> showPermissionSheet(m));
            permPill.setLayoutParams(m.vParams(0, 10));
        }

        LinearLayout filterRow = new LinearLayout(m);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setGravity(Gravity.CENTER_VERTICAL);
        android.content.res.Configuration cfg = m.getResources().getConfiguration();
        float scale = cfg.fontScale * m.fontScale;
        boolean stack = cfg.screenWidthDp < 320 || scale > 1.2f;
        boolean compact = cfg.screenWidthDp < 372 || scale > 1.05f || cntAll > 99;
        LinearLayout toolbar = new LinearLayout(m);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        if (m.returnScroll < 0) m.page.addView(toolbar, m.vParams(0, 8));
        if (stack) toolbar.setOrientation(LinearLayout.VERTICAL);
        toolbar.addView(filterRow, new LinearLayout.LayoutParams(stack ? -1 : 0, -2, stack ? 0f : 1f));
        Button plan = m.styledButton(toolbar, "排计划", Color.TRANSPARENT, m.ACCENT, 0, 13, compact ? 6 : 10, 9, v -> DayPlan.open(m));
        if (stack) plan.setLayoutParams(m.vParams(6, 0));
        plan.setMinimumHeight(m.dp(44));
        String[] fltNames = {
            cntAll > 0 ? ("全部 " + cntAll) : "全部",
            cntHabit > 0 ? ("习惯 " + cntHabit) : "习惯",
            cntRem > 0 ? ("提醒 " + cntRem) : "提醒",
            "今天 " + planned
        };
        for (int fi : new int[]{0, TaskQueue.TODAY, 1, 2}) {
            boolean on = m.todoFilter == fi;
            String label = fltNames[fi];
            if (compact && (fi == 1 || fi == 2 || cntAll > 9 || scale > 1.05f)) label = label.split(" ")[0];
            Button fb = m.styledButton(filterRow, label,
                Color.TRANSPARENT, on ? m.ACCENT : m.SUB, 0, 12, 1, 6, v -> {
                    if (on && fi == 0) return;
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    m.justCompleted = null;
                    m.todoFilter = on ? 0 : fi;
                    m.deckTaskId = "";
                    m.deckIndex = 0;
                    m.activeScroll.scrollTo(0, 0);
                    m.home();
                });
            if (on) {
                android.graphics.drawable.LayerDrawable underline = new android.graphics.drawable.LayerDrawable(
                    new android.graphics.drawable.Drawable[]{fb.getBackground(), m.round(m.ACCENT, 0, 2)});
                underline.setLayerGravity(1, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                underline.setLayerSize(1, m.dp(28), m.dp(3));
                fb.setBackground(underline);
            } else fb.setTypeface(Typeface.DEFAULT);
            fb.setSelected(on);
            if (fi == TaskQueue.TODAY) fb.setContentDescription("今天的计划");
            if (fi == 0) fb.setContentDescription("全部待办");
            if (fi == 1 || fi == 2) fb.setContentDescription(fltNames[fi]);
            fb.setTextSize(13 * m.fontScale);
            fb.setMinimumHeight(m.dp(44));
            CraftViews.attachPressScale(fb);
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(0, -2, 1f);
            flp.setMargins(0, 0, stack && fi == 2 ? 0 : m.dp(compact ? 4 : 6), 0);
            fb.setLayoutParams(flp);
        }



        if (pending > 0 && (m.todoFilter == 0 || dayView) && m.returnScroll < 0) {
            LinearLayout resume = new LinearLayout(m);
            resume.setGravity(Gravity.CENTER_VERTICAL);
            resume.setPadding(m.dp(14), m.dp(10), m.dp(14), m.dp(10));
            resume.setMinimumHeight(m.dp(52));
            resume.setBackground(m.ripple(m.ACCENT_SOFT, 0, 16, 0x1A808080));
            resume.setOnClickListener(v -> DayPlan.open(m, true));
            String label = "之前未完成 " + pending + " 项";
            resume.setContentDescription(label + "，重新安排");
            LinearLayout detail = new LinearLayout(m);
            detail.setOrientation(LinearLayout.VERTICAL);
            resume.addView(detail, new LinearLayout.LayoutParams(0, -2, 1));
            m.text(detail, label, 14, m.INK, true);
            m.text(detail, "预计 " + Store.formatDurationCn(pendingMins), 12, m.SUB, false);
            m.text(resume, "重新安排  ›", 13, m.ACCENT, true);
            m.page.addView(resume, m.vParams(0, 10));
        }
        if (m.returnScroll < 0 && dayView && planned > 0) {
            m.text(m.page, "今天还剩 " + planned + " 项  ·  预计 " + Store.formatDurationCn(minutesLeft), 13, m.SUB, true)
                .setPadding(m.dp(3), 0, 0, m.dp(9));
        }

        // Approaching-Deadline Alert Strip (only shown when tasks are overdue or due within 24h)
        if (m.returnScroll < 0 && m.filterSetId.isEmpty()) {
            ArrayList<JSONObject> urgentDue = WorkSchedule.upcomingDeadlines(m, 24L * 3600000L);
            urgentDue.removeIf(t -> !TaskQueue.matches(t, m.todoFilter, m.filterSetId, today));
            if (!urgentDue.isEmpty()) {
                JSONObject topDue = urgentDue.get(0);
                long nowMs = System.currentTimeMillis();
                long leftMs = topDue.optLong("end") - nowMs;
                boolean isLate = leftMs <= 0;
                LinearLayout dueStrip = new LinearLayout(m);
                dueStrip.setOrientation(LinearLayout.HORIZONTAL);
                dueStrip.setGravity(Gravity.CENTER_VERTICAL);
                dueStrip.setBackground(m.round(isLate ? m.URGENT_BG : m.AMBER_BG, 0, 15));
                dueStrip.setPadding(m.dp(14), m.dp(10), m.dp(10), m.dp(10));
                dueStrip.setOnClickListener(v -> WorkSchedule.showCenterSheet(m));
                CraftViews.attachPressScale(dueStrip);
                m.page.addView(dueStrip, m.vParams(0, 10));

                LinearLayout dInfo = new LinearLayout(m);
                dInfo.setOrientation(LinearLayout.VERTICAL);
                dueStrip.addView(dInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                String headTxt = (isLate ? "工作任务已超时 · " : "工作任务即将截止 · ")
                    + WorkSchedule.formatRemaining(topDue.optLong("end"), nowMs);
                TextView dh = m.text(dInfo, headTxt, 12.5f, isLate ? m.URGENT : m.AMBER_INK, true);
                dh.setFontFeatureSettings("tnum");
                String subTxt = "「" + topDue.optString("title") + "」"
                    + (urgentDue.size() > 1 ? (" · 另有 " + (urgentDue.size() - 1) + " 项即将截止") : (" · 截止 " + Main.shortTime(topDue.optLong("end"))));
                TextView ds = m.text(dInfo, subTxt, 11.5f, m.SUB, false);
                ds.setMaxLines(1);
                ds.setEllipsize(TextUtils.TruncateAt.END);
                ds.setPadding(0, m.dp(2), m.dp(6), 0);

                Button goBtn = m.styledButton(dueStrip, "立即专注", isLate ? m.URGENT : m.ACCENT, m.ON_ACCENT, 0, 11, 10, 6, v -> {
                    m.launchFocus(topDue, topDue.optInt("scene", 0));
                });
                goBtn.setTextSize(11.5f);
                CraftViews.attachPressScale(goBtn);
            }
            if (m.todoFilter == 2) {
                LinearLayout wsCard = new LinearLayout(m);
                wsCard.setOrientation(LinearLayout.HORIZONTAL);
                wsCard.setGravity(Gravity.CENTER_VERTICAL);
                wsCard.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 15));
                wsCard.setPadding(m.dp(14), m.dp(11), m.dp(12), m.dp(11));
                wsCard.setOnClickListener(v -> WorkSchedule.showCenterSheet(m));
                CraftViews.attachPressScale(wsCard);
                m.page.addView(wsCard, m.vParams(0, 10));

                LinearLayout wInfo = new LinearLayout(m);
                wInfo.setOrientation(LinearLayout.VERTICAL);
                wsCard.addView(wInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                m.text(wInfo, "定时工作闹钟 & 截止预警中心", 13.5f, m.INK, true);
                m.text(wInfo, WorkSchedule.summaryForProfile(m), 11.5f, m.MUTED, false).setPadding(0, m.dp(2), 0, 0);
                m.text(wsCard, "设置 ›", 12, m.ACCENT, true);
            }
        }
        HomeLayout layout = new HomeLayout(m);
        Map<HomeLayout.Block, Runnable> sections = new EnumMap<>(HomeLayout.Block.class);
        if (!singleMode && m.filterSetId.isEmpty() && (m.todoFilter == 0 || dayView)) {
            final int finishedToday = todayDone, left = cntAll, scheduled = planned, finishedPlan = plannedDone;
            sections.put(HomeLayout.Block.PLAN, () -> m.page.addView(PlanCenter.buildHomePreviewCard(m), m.vParams(0, 10)));
            sections.put(HomeLayout.Block.STATS, () -> addTodayStats(m, gs, finishedToday, left, scheduled, finishedPlan));
            sections.put(HomeLayout.Block.COUNTDOWN, () -> addCountdown(m));
            sections.put(HomeLayout.Block.POOL, () -> addPool(m, records));
        }
        layout.render(true, sections);
        if (active.isEmpty()) {
            LinearLayout empty = new LinearLayout(m);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
            empty.setPadding(m.dp(20), m.dp(28), m.dp(20), m.dp(24));
            m.page.addView(empty, m.vParams(6, 12));
            boolean finished = dayView && plannedDone > 0;
            m.text(empty, finished ? "今天的 " + plannedDone + " 项计划都完成了" : dayView ? "今天还没有待办" : cntAll > 0 ? "当前筛选下没有待办" : "此刻手头很清净", 16, m.INK, true).setGravity(Gravity.CENTER);
            TextView es = m.text(empty, finished ? "到这里就好。可以写一句今天的收获。" : dayView ? "可以再选一件，也可以留点空闲。" : cntAll > 0 ? "切回全部，看看其他安排。" : "写下接下来想做的一件小事。", 13, m.SUB, false);
            es.setGravity(Gravity.CENTER);
            es.setPadding(0, m.dp(6), 0, m.dp(14));
            boolean filtered = cntAll > 0;
            Button emptyAction = m.styledButton(empty, finished ? "写一篇手记" : filtered && dayView ? "挑选待办" : filtered ? "查看全部" : "＋ 新建一条待办", m.ACCENT, m.ON_ACCENT, 0, 14, 18, 9, v -> {
                if (finished) m.showExpDialog(null);
                else if (filtered && dayView) DayPlan.open(m);
                else if (filtered) { m.todoFilter = 0; m.home(); }
                else m.editTask(null);
            });
            empty.setOnClickListener(v -> emptyAction.performClick());
        } else {
            Map<String, Integer> secondsById = new HashMap<>();
            for (JSONObject session : gs.rangeSessions) {
                int seconds = Math.max(0, session.optInt("durationSec", 60));
                secondsById.merge(session.optString("taskId"), seconds, Integer::sum);
            }
            int start = listMode ? 0 : 1;
            if (singleMode) {
                m.page.addView(new TaskDeck(m, active, secondsById), m.vParams(0, 12));
            } else if (!listMode) {
                JSONObject lead = active.get(0);
                SwipeSurface surface = new SwipeSurface(m);
                bindTask(m, surface, lead);
                m.page.addView(surface, m.vParams(0, 0));
                addScenicTaskCard(m, surface, lead, false, secondsById.getOrDefault(lead.optString("id"), 0));
            }

            boolean folded = !listMode && Store.settingsDb(m).getBoolean("foldQueue", false);
            if (!singleMode && active.size() > start && !listMode) {
                LinearLayout next = new LinearLayout(m);
                next.setGravity(Gravity.CENTER_VERTICAL);
                next.setMinimumHeight(m.dp(48));
                next.setBackground(m.ripple(folded ? m.RECESSED : 0, 0, 14, 0x16808080));
                next.setPadding(m.dp(8), m.dp(4), m.dp(8), m.dp(4));
                m.page.addView(next, m.vParams(0, 6));
                TextView label = m.text(next, folded ? "下一项  ·  " + active.get(1).optString("title")
                    : "接下来  " + (active.size() - 1), 15, m.INK, true);
                label.setSingleLine(true);
                label.setEllipsize(TextUtils.TruncateAt.END);
                label.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
                m.text(next, folded ? "展开 " + (active.size() - 1) + " 项  ﹀" : slim ? "收起  ︿" : "右滑完成 · 左滑排期    ︿", 12, m.SUB, false);
                if (folded) addNextFocus(m, next, active.get(1));
                next.setContentDescription(folded ? "展开接下来的待办" : "收起接下来的待办");
                next.setOnClickListener(v -> {
                    Store.settingsDb(m).edit().putBoolean("foldQueue", !folded).apply();
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    m.home();
                });
            }
            if (!singleMode && active.size() > start && !folded) {
                LinearLayout rows = new LinearLayout(m);
                rows.setOrientation(LinearLayout.VERTICAL);
                QueueDrag drag = listMode && active.size() > 1 ? new QueueDrag(m, active) : null;
                if (drag != null) {
                    LinearLayout guide = new LinearLayout(m);
                    guide.setGravity(Gravity.CENTER_VERTICAL);
                    m.page.addView(guide, m.vParams(0, 8));
                    m.text(guide, "执行顺序", 13, m.INK, true).setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
                    m.text(guide, "右滑完成 · 左滑排期", 12, m.SUB, false);
                }
                if (!listMode) rows.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
                else rows.setClipChildren(false);
                m.page.addView(rows, m.vParams(0, 6));
                for (int i = start; i < active.size(); i++) {
                    JSONObject task = active.get(i);
                    if (!listMode && i > start) {
                        View divider = new View(m);
                        divider.setBackgroundColor(m.HAIRLINE);
                        LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(-1, 1);
                        line.setMargins(m.dp(48), 0, m.dp(14), 0);
                        rows.addView(divider, line);
                    }
                    LinearLayout group = rows;
                    if (listMode) {
                        group = new LinearLayout(m);
                        group.setOrientation(LinearLayout.VERTICAL);
                        group.setBackground(i == 0 ? m.round(m.ELEVATED, m.ACCENT, 16)
                            : CraftViews.glassCardBg(m, m.th, m.liquidGlass, 16));
                        rows.addView(group, m.vParams(0, 8));
                    }
                    addRow(m, group, task, i, secondsById.getOrDefault(task.optString("id"), 0), drag);
                }
            }
        }

        layout.render(false, sections);
        // Settled Done Section
        if (dayView) doneList.removeIf(t -> !today.equals(t.optString("plannedDate")));
        if (m.todoFilter == 1) doneList.removeIf(t -> !t.optBoolean("isHabit"));
        if (m.todoFilter == 2) doneList.removeIf(t -> !t.optBoolean("hasDeadline", true)
            || t.optJSONArray("leads") == null || t.optJSONArray("leads").length() == 0);
        if (m.returnScroll < 0 && !doneList.isEmpty()) {
            LinearLayout doneHead = new LinearLayout(m);
            doneHead.setOrientation(LinearLayout.HORIZONTAL);
            doneHead.setGravity(Gravity.CENTER_VERTICAL);
            m.page.addView(doneHead, m.vParams(14, 8));
            m.text(doneHead, "已完成 · " + doneList.size(), 12.5f, m.MUTED, true);

            LinearLayout archive = new LinearLayout(m);
            archive.setOrientation(LinearLayout.VERTICAL);
            archive.setVisibility(View.GONE);
            m.page.addView(archive, m.vParams(0, 0));
            doneHead.addView(new View(m), new LinearLayout.LayoutParams(0, 1, 1f));
            TextView expand = m.text(doneHead, "展开  ﹀", 13, m.SUB, true);
            doneHead.setMinimumHeight(m.dp(44));
            doneHead.setOnClickListener(v -> {
                boolean opening = archive.getVisibility() != View.VISIBLE;
                if (opening && archive.getChildCount() == 0) addCompleted(m, archive, doneList);
                archive.setVisibility(opening ? View.VISIBLE : View.GONE);
                expand.setText(opening ? "收起  ︿" : "展开  ﹀");
            });
        }
    }

    static void addNextFocus(Main m, LinearLayout parent, JSONObject next) {
        FrameLayout play = new FrameLayout(m);
        play.setContentDescription("直接专注 " + next.optString("title"));
        play.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            m.launchFocus(next, next.optInt("scene", 0));
        });
        CraftViews.ActionGlyphView glyph = new CraftViews.ActionGlyphView(m, "play", m.ON_ACCENT);
        glyph.setBackground(m.round(m.ACCENT, 0, 17));
        play.addView(glyph, new FrameLayout.LayoutParams(m.dp(34), m.dp(34), Gravity.CENTER));
        CraftViews.attachPressScale(play);
        parent.addView(play, new LinearLayout.LayoutParams(m.dp(48), m.dp(48)));
    }

    private static void showFinishBar(Main m, List<JSONObject> active, int todayDone, boolean dayView) {
        JSONObject finished = m.justCompleted;
        LinearLayout bar = m.completion;
        bar.setVisibility(View.VISIBLE);
        bar.setBackground(m.round(m.ELEVATED, m.HAIRLINE, 20));
        bar.setPadding(m.dp(10), m.dp(8), m.dp(10), m.dp(8));
        bar.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout header = new LinearLayout(m);
        header.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(header);
        LinearLayout caption = new LinearLayout(m);
        caption.setOrientation(LinearLayout.VERTICAL);
        header.addView(caption, new LinearLayout.LayoutParams(0, -2, 1));
        TextView title = m.text(caption, "✓  已完成「" + finished.optString("title") + "」", 14, m.INK, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        String status = active.isEmpty() ? (dayView ? "今天的计划已完成" : "当前清单已完成") : "还剩 " + active.size() + " 项";
        TextView progress = m.text(caption, "今日完成 " + todayDone + " 项  ·  " + status, 12, m.SUB, false);
        progress.setMaxLines(2);
        caption.setMinimumHeight(m.dp(44));
        caption.setGravity(Gravity.CENTER_VERTICAL);
        caption.setOnClickListener(v -> m.showExpDialogForTask(finished));
        Button undo = m.styledButton(header, "撤销", m.RECESSED, m.INK, 0, 12, 10, 8, v -> m.toggleTaskDone(finished));
        undo.setMinimumHeight(m.dp(44));
        Button close = m.styledButton(header, "×", 0, m.SUB, 0, 12, 4, 4, v -> {
            m.justCompleted = null;
            m.home();
        });
        close.setTextSize(21);
        close.setContentDescription("收起完成提示");
        close.setLayoutParams(new LinearLayout.LayoutParams(m.dp(44), m.dp(44)));
        LinearLayout choices = new LinearLayout(m);
        bar.addView(choices, m.vParams(5, 0));
        Button write = m.styledButton(choices, "写心得", m.ACCENT_SOFT, m.ACCENT, 0, 12, 12, 8,
            v -> m.showExpDialogForTask(finished));
        write.setMinimumHeight(m.dp(46));
        if (active.isEmpty()) {
            write.setLayoutParams(m.vParams(0, 0));
        } else {
            JSONObject match = active.get(0);
            for (JSONObject t : active) if (t.optString("id").equals(m.followingTask)) { match = t; break; }
            final JSONObject next = match;
            Button start = m.styledButton(choices, "▶  下一项  " + next.optString("title"), m.ACCENT, m.ON_ACCENT, 0, 12, 10, 8, v -> {
                v.setEnabled(false);
                m.justCompleted = null;
                m.launchFocus(next, next.optInt("scene", 0));
            });
            start.setContentDescription("专注下一项 " + next.optString("title"));
            start.setSingleLine(true);
            start.setEllipsize(TextUtils.TruncateAt.END);
            start.setMinimumHeight(m.dp(46));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -2, 1);
            size.leftMargin = m.dp(6);
            start.setLayoutParams(size);
        }
        if (android.animation.ValueAnimator.areAnimatorsEnabled() && !finished.optString("id").equals(bar.getTag())) {
            bar.setTranslationY(m.dp(14));
            bar.animate().translationY(0).setDuration(175).setInterpolator(CraftViews.CALM_EASE).start();
        }
        bar.setTag(finished.optString("id"));
    }

    private static void addTodayStats(Main m, Store.GlobalStats gs, int todayDone, int cntAll, int planned, int plannedDone) {
        LinearLayout todayStrip = new LinearLayout(m);
        todayStrip.setOrientation(LinearLayout.HORIZONTAL);
        todayStrip.setGravity(Gravity.CENTER_VERTICAL);
        todayStrip.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
        todayStrip.setPadding(m.dp(15), m.dp(11), m.dp(11), m.dp(11));
        m.page.addView(todayStrip, m.vParams(0, 12));

        int totalPlan = plannedDone + planned;
        if (totalPlan > 0 && m.getResources().getConfiguration().screenWidthDp >= 360 && m.fontScale <= 1.1f) {
            float fraction = (float) plannedDone / totalPlan;
            CraftViews.HabitRingView ring = new CraftViews.HabitRingView(m, fraction,
                Math.round(fraction * 100) + "%", m.ACCENT, m.ACCENT_SOFT, m.INK);
            ring.setContentDescription("查看今天的计划，已完成 " + plannedDone + " 项，共 " + totalPlan + " 项");
            ring.setOnClickListener(v -> { m.todoFilter = TaskQueue.TODAY; m.activeScroll.scrollTo(0, 0); m.home(); });
            LinearLayout.LayoutParams ringSize = new LinearLayout.LayoutParams(m.dp(46), m.dp(46));
            ringSize.rightMargin = m.dp(9);
            todayStrip.addView(ring, ringSize);
        }
        LinearLayout tInfo = new LinearLayout(m);
        tInfo.setOrientation(LinearLayout.VERTICAL);
        tInfo.setPadding(0, 0, m.dp(8), 0);
        tInfo.setOnClickListener(v -> { m.tab = 2; m.home(); });
        todayStrip.addView(tInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView progress = m.text(tInfo, totalPlan > 0 ? "今日计划  " + plannedDone + " / " + totalPlan : "今日完成 " + todayDone + "  ·  待办 " + cntAll, 14.5f, m.INK, true);
        progress.setFontFeatureSettings("tnum");
        String minutes = Store.formatSeconds(gs.todaySec);
        m.text(tInfo, "专注 " + minutes + "  ·  " + gs.todayCount + " 次  ›", 12, m.SUB, false)
            .setPadding(0, m.dp(4), 0, 0);
        tInfo.setContentDescription("查看今日统计，完成 " + todayDone + " 项，已专注 " + minutes);
        m.text(todayStrip, "统计  ›", 13, m.ACCENT, true);
        todayStrip.setOnClickListener(v -> { m.tab = 2; m.home(); });
    }

    private static void addCountdown(Main m) {
        ArrayList<JSONObject> cds = Store.loadCountdowns(m);
        if (!cds.isEmpty()) {
            JSONObject nextCd = cds.get(0);
            long diffDays = (nextCd.optLong("targetMs", 0L) - System.currentTimeMillis() + 86399999L) / 86400000L;
            LinearLayout cdStrip = new LinearLayout(m);
            cdStrip.setOrientation(LinearLayout.HORIZONTAL);
            cdStrip.setGravity(Gravity.CENTER_VERTICAL);
            cdStrip.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 14));
            cdStrip.setPadding(m.dp(14), m.dp(10), m.dp(14), m.dp(10));
            cdStrip.setOnClickListener(v -> showCountdownsDialog(m));
            m.page.addView(cdStrip, m.vParams(0, 10));

            TextView cdTitle = m.text(cdStrip, "✦ " + nextCd.optString("title"), 13, m.INK, true);
            cdTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            String dayStr = diffDays > 0 ? ("还有 " + diffDays + " 天") : (diffDays == 0 ? "就是今天" : ("已过 " + (-diffDays) + " 天"));
            TextView cdDays = m.text(cdStrip, dayStr, 12.5f, m.ACCENT, true);
            cdDays.setFontFeatureSettings("tnum");
        }
    }

    private static void addPool(Main m, ArrayList<JSONObject> records) {
        ArrayList<JSONObject> pool = Store.loadPool(m);
        if (!pool.isEmpty()) {
            LinearLayout pHead = new LinearLayout(m);
            pHead.setOrientation(LinearLayout.HORIZONTAL);
            pHead.setGravity(Gravity.CENTER_VERTICAL);
            m.page.addView(pHead, m.vParams(14, 7));
            TextView pTitle = m.text(pHead, "待领任务  ·  " + pool.size(), 13f, m.SUB, true);
            pTitle.setFontFeatureSettings("tnum");
            pTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView pMore = m.text(pHead, "全部待领 ›", 12f, m.ACCENT, true);
            pMore.setPadding(m.dp(8), m.dp(4), m.dp(2), m.dp(4));
            pMore.setOnClickListener(v -> { m.tab = 1; m.setsSubTab = 1; m.home(); });

            LinearLayout poolCard = new LinearLayout(m);
            poolCard.setOrientation(LinearLayout.VERTICAL);
            poolCard.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
            m.page.addView(poolCard, m.vParams(0, 6));

            int limit = Math.min(3, pool.size());
            for (int i = 0; i < limit; i++) {
                final JSONObject item = pool.get(i);
                if (i > 0) {
                    View div = new View(m);
                    div.setBackgroundColor(m.HAIRLINE);
                    LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, 1);
                    dlp.setMargins(m.dp(15), 0, m.dp(15), 0);
                    poolCard.addView(div, dlp);
                }
                LinearLayout prow = new LinearLayout(m);
                prow.setOrientation(LinearLayout.HORIZONTAL);
                prow.setGravity(Gravity.CENTER_VERTICAL);
                prow.setPadding(m.dp(15), m.dp(12), m.dp(14), m.dp(12));
                prow.setOnClickListener(v -> showPoolTaskDetailModal(m, item));
                CraftViews.attachPressScale(prow);
                poolCard.addView(prow);

                LinearLayout pInfo = new LinearLayout(m);
                pInfo.setOrientation(LinearLayout.VERTICAL);
                prow.addView(pInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView pt = m.text(pInfo, item.optString("title"), 14.5f, m.INK, true);
                pt.setMaxLines(1);
                pt.setEllipsize(TextUtils.TruncateAt.END);
                String hint = item.optString("hint", "").trim();
                String subMeta = "#" + item.optString("topic", "行动") + " · 约 " + ScheduleConflict.safeDurationMins(item, "mins", 25) + " 分钟"
                    + (hint.isEmpty() ? "" : " · " + hint);
                TextView ps = m.text(pInfo, subMeta, 11.5f, m.MUTED, false);
                ps.setFontFeatureSettings("tnum");
                ps.setMaxLines(1);
                ps.setEllipsize(TextUtils.TruncateAt.END);
                ps.setPadding(0, m.dp(3), m.dp(8), 0);

                boolean claimedToday = findTodayClaimedTask(m, records, item.optString("id", ""), item.optString("title", "")) != null;
                if (claimedToday) {
                    TextView doneTag = m.text(prow, "今日已领", 11f, m.ACCENT, true);
                    doneTag.setBackground(m.round(m.ACCENT_SOFT, 0, 10));
                    doneTag.setPadding(m.dp(8), m.dp(4), m.dp(8), m.dp(4));
                    LinearLayout.LayoutParams dtp = new LinearLayout.LayoutParams(-2, -2);
                    dtp.rightMargin = m.dp(6);
                    doneTag.setLayoutParams(dtp);
                }
                m.text(prow, "›", 16f, m.MUTED, false);
            }
        }
    }

    private static void bindTask(Main m, SwipeSurface surface, JSONObject task) {
        surface.gestures("✓ 完成", "排期", direction -> {
            if (direction > 0) m.toggleTaskDone(task);
            else DayPlan.pick(m, task);
        });
    }

    private static void addModes(Main m, LinearLayout actions, boolean slim, boolean singleMode, boolean listMode) {
        LinearLayout modes = new LinearLayout(m);
        modes.setBackground(m.round(m.RECESSED, m.HAIRLINE, 15));
        modes.setPadding(m.dp(3), m.dp(3), m.dp(3), m.dp(3));
        LinearLayout.LayoutParams modeSize = new LinearLayout.LayoutParams(0, -2, 1f);
        modeSize.rightMargin = m.dp(6);
        actions.addView(modes, modeSize);
        for (String label : new String[]{"重点", "清单", "单项"}) {
            boolean toList = "清单".equals(label);
            boolean toSingle = "单项".equals(label);
            boolean selected = toSingle ? singleMode : !singleMode && toList == listMode;
            Button mode = m.styledButton(modes, label, selected ? m.ACCENT : Color.TRANSPARENT,
                selected ? m.ON_ACCENT : m.SUB, 0, 12, slim ? 5 : 10, 8, v -> {
                    if (selected) return;
                    Store.settingsDb(m).edit().putBoolean("taskListMode", toList).putBoolean("singleTaskMode", toSingle).apply();
                    m.justCompleted = null;
                    if (toSingle) {
                        m.deckTaskId = "";
                        m.deckIndex = 0;
                    }
                    m.activeScroll.scrollTo(0, 0);
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    m.home();
                });
            mode.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            mode.setSelected(selected);
            mode.setContentDescription((selected ? "当前" : "切换到") + label + "视图");
            mode.setMinimumHeight(m.dp(44));
        }
    }

    private static void addRow(Main m, LinearLayout parent, JSONObject task, int index, int todaySec, QueueDrag drag) {
        String title = task.optString("title");
        int scene = task.optInt("scene", index);
        boolean due = task.optBoolean("hasDeadline", task.optJSONArray("leads") != null && task.optJSONArray("leads").length() > 0)
            && task.optLong("end") > 0;
        SwipeSurface row = new SwipeSurface(m);
        bindTask(m, row, task);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(m.dp(2), m.dp(8), m.dp(5), m.dp(8));
        parent.addView(row, m.vParams(0, 0));
        FrameLayout check = new FrameLayout(m);
        check.setContentDescription("标记完成 " + title);
        check.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            m.toggleTaskDone(task);
        });
        CraftViews.attachPressScale(check);
        View circle = new View(m);
        circle.setBackground(m.round(m.ACCENT_SOFT, m.ACCENT, 9));
        check.addView(circle, new FrameLayout.LayoutParams(m.dp(24), m.dp(24), Gravity.CENTER));
        row.addView(check, new LinearLayout.LayoutParams(m.dp(48), -1));

        LinearLayout info = new LinearLayout(m);
        info.setOrientation(LinearLayout.VERTICAL);
        row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        row.setOnClickListener(v -> m.inspectTask(task));
        info.setOnClickListener(v -> m.inspectTask(task));
        info.setOnLongClickListener(v -> { showCardQuickActions(m, task, scene); return true; });
        info.setMinimumHeight(m.dp(48));
        info.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = m.text(info, title, index == 0 ? 18 : 16, m.INK, true);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        String meta = task.optString("topic", "行动");
        if (drag != null && index <= 1) {
            TextView first = m.text(info, index == 0 ? "当前重点" : "下一项", 11.5f, m.ACCENT, true);
            info.removeView(first);
            info.addView(first, 0);
            first.setPadding(0, 0, 0, m.dp(3));
        }
        if (m.todoFilter != TaskQueue.TODAY) meta = DayPlan.prefix(task) + meta;
        if (task.optBoolean("isHabit")) meta += "  ·  习惯";
        TaskSteps progress = new TaskSteps(task);
        if (progress.total > 0) meta += "  ·  步骤 " + progress.completed + "/" + progress.total;
        if (todaySec > 0) meta += "  ·  已专注 " + Store.formatSeconds(todaySec);
        TextView detail = m.text(info, meta, 12, m.SUB, false);
        detail.setPadding(0, m.dp(4), 0, 0);
        detail.setMaxLines(1);
        detail.setEllipsize(TextUtils.TruncateAt.END);
        if (due) {
            DeadlineBadge badge = new DeadlineBadge(m, task.optLong("end"));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-2, -2);
            size.topMargin = m.dp(5);
            info.addView(badge, size);
            badge.setOnClickListener(v -> m.editTask(task));
        }

        FrameLayout play = new FrameLayout(m);
        play.setContentDescription("开始专注 " + title);
        play.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            m.launchFocus(task, scene);
        });
        CraftViews.attachPressScale(play);
        CraftViews.ActionGlyphView glyph = new CraftViews.ActionGlyphView(m, "play", m.ACCENT);
        glyph.setBackground(m.round(m.ACCENT_SOFT, 0, 16));
        play.addView(glyph, new FrameLayout.LayoutParams(m.dp(32), m.dp(32), Gravity.CENTER));
        row.addView(play, new LinearLayout.LayoutParams(m.dp(48), -1));
        if (drag != null) {
            drag.bind(row, parent, task, scene);
        } else {
            Button pin = m.styledButton(row, index == 0 ? "•••" : "置顶", Color.TRANSPARENT, m.SUB, 0, 12, 3, 8, v -> {
                if (index == 0) showCardQuickActions(m, task, scene);
                else m.moveTaskOrder(task, -Integer.MAX_VALUE);
            });
            pin.setContentDescription((index == 0 ? "任务操作 " : "设为首项 ") + title);
            pin.setMinimumWidth(m.dp(44));
            pin.setMinimumHeight(m.dp(48));
            pin.setOnLongClickListener(v -> { showCardQuickActions(m, task, scene); return true; });
        }
        addStepControl(m, parent, task, progress, true);
    }

    private static void addStepControl(Main m, LinearLayout card, JSONObject t, TaskSteps progress, boolean compact) {
        if (progress.total > 0) {
            LinearLayout line = new LinearLayout(m);
            line.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams size = m.vParams(compact ? 0 : 5, compact ? 10 : 0);
            if (compact) {
                size.setMargins(m.dp(46), 0, m.dp(14), m.dp(10));
                line.setBackground(m.round(m.ACCENT_SOFT, 0, 12));
                line.setPadding(m.dp(10), 0, m.dp(6), 0);
            }
            card.addView(line, size);
            final int index = progress.next;
            JSONArray steps = progress.items;
            boolean all = index < 0;
            String next = all ? "" : TaskSteps.title(steps.optJSONObject(index));
            TextView hint = m.text(line, all ? "✓  步骤已全部完成" : "□  下一步  " + next, compact ? 13 : 14, m.INK, false);
            hint.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            hint.setGravity(Gravity.CENTER_VERTICAL);
            hint.setMinHeight(m.dp(44));
            hint.setMaxLines(2);
            hint.setEllipsize(TextUtils.TruncateAt.END);
            line.setOnClickListener(v -> {
                if (all) showChecklist(m, t);
                else hint.performClick();
            });
            if (!all) {
                hint.setContentDescription("完成步骤 " + next);
                hint.setOnClickListener(v -> {
                    if (setStep(m, t, index, true)) {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        m.lastStepTask = t.optString("id");
                        m.lastStepIndex = index;
                        m.lastStepSnapshot = steps.toString();
                        m.home();
                    }
                });
            }
            Button list = m.styledButton(line, "全部 ›", Color.TRANSPARENT, m.ACCENT,
                0, 10, 8, 8, v -> showChecklist(m, t));
            list.setMinimumHeight(m.dp(44));
            list.setContentDescription("全部步骤 " + t.optString("title"));
            int previous = m.lastStepIndex;
            if (m.lastStepTask.equals(t.optString("id")) && m.lastStepSnapshot.equals(steps.toString()) &&
                    steps.optJSONObject(previous) != null &&
                    TaskSteps.checked(steps.optJSONObject(previous))) {
                Button undo = m.styledButton(line, "撤回", Color.TRANSPARENT, m.ACCENT, 0, 10, 9, 8, v -> {
                    if (setStep(m, t, previous, false)) {
                        m.lastStepTask = "";
                        m.home();
                    }
                });
                undo.setContentDescription("撤回步骤 " + TaskSteps.title(steps.optJSONObject(previous)));
                undo.setMinimumHeight(m.dp(42));
            }
        }
    }

    private static void addCompleted(Main m, LinearLayout archive, List<JSONObject> doneList) {
        for (JSONObject t : doneList) {
            LinearLayout row = new LinearLayout(m);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 14));
            row.setPadding(m.dp(14), m.dp(11), m.dp(12), m.dp(11));
            archive.addView(row, m.vParams(0, 8));

            TextView chk = m.text(row, "✓", 12, m.ON_ACCENT, true);
            chk.setGravity(Gravity.CENTER);
            chk.setBackground(m.round(m.ACCENT, 0, 6));
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(m.dp(44), m.dp(44));
            cLp.setMargins(0, 0, m.dp(10), 0);
            chk.setLayoutParams(cLp);
            chk.setContentDescription("恢复待办 " + t.optString("title"));
            chk.setOnClickListener(v -> m.toggleTaskDone(t));
            row.setOnClickListener(v -> m.showExpDialogForTask(t));

            TextView tt = m.text(row, t.optString("title"), 14, m.MUTED, false);
            tt.setPaintFlags(tt.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            tt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button noteBtn = m.styledButton(row, "写心得", m.ACCENT_SOFT, m.ACCENT, 0, 10, 10, 5, v -> m.showExpDialogForTask(t));
            noteBtn.setTextSize(13 * m.fontScale);
            noteBtn.setMinimumHeight(m.dp(44));
        }
    }

    static void addTopIconBtn(Main m, LinearLayout parent, String glyphKind, String desc, View.OnClickListener click) {
        FrameLayout btn = new FrameLayout(m);
        btn.setContentDescription(desc);
        btn.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
        btn.setOnClickListener(click);
        CraftViews.attachPressScale(btn);
        CraftViews.ActionGlyphView ic = new CraftViews.ActionGlyphView(m, glyphKind, m.INK);
        btn.addView(ic, new FrameLayout.LayoutParams(m.dp(17), m.dp(17), Gravity.CENTER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(m.dp(36), m.dp(36));
        lp.setMargins(m.dp(6), 0, 0, 0);
        parent.addView(btn, lp);
    }

    private static class DeadlineBadge extends TextView implements Runnable {
        private final Main owner;
        private final long end;
        DeadlineBadge(Main m, long end) {
            super(m);
            owner = m;
            this.end = end;
            setText(Main.shortTime(end) + " 截止");
            setTextSize(12 * m.fontScale);
            setFontFeatureSettings("tnum");
            setTypeface(Typeface.DEFAULT_BOLD);
            setPadding(m.dp(9), m.dp(5), m.dp(9), m.dp(5));
        }
        @Override protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            removeCallbacks(this);
            if (visibility == VISIBLE && owner != null) run();
        }
        @Override protected void onDetachedFromWindow() {
            removeCallbacks(this);
            super.onDetachedFromWindow();
        }
        @Override public void run() {
            long left = end - System.currentTimeMillis();
            boolean urgent = left <= 3600000L;
            boolean late = left <= 0;
            String label = late ? "已过期  " + Main.shortTime(end)
                : urgent ? "剩 " + ((left + 59999L) / 60000L) + " 分钟  ·  " + Main.clockOnly(end)
                : Main.shortTime(end) + " 截止";
            setText(label);
            setTextColor(late ? owner.URGENT : urgent ? owner.AMBER_INK : owner.INK);
            setBackground(owner.round(late ? owner.URGENT_BG : urgent ? owner.AMBER_BG : owner.ELEVATED, 0, 10));
            if (!late) postDelayed(this, urgent ? (left - 1) % 60000L + 1 : left - 3600000L);
        }
    }

    static android.graphics.drawable.Drawable contrastScene(Main m, Themes.Scene scene, int radius) {
        GradientDrawable veil = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xE512273D, 0xC2132E44, 0x8C122C40});
        veil.setCornerRadius(m.dp(radius));
        return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
            new CraftViews.ScenicCardDrawable(scene, m.dp(radius)), veil
        });
    }

    static void pickScene(Main m, int selected, java.util.function.IntConsumer choose) {
        if (m.isFinishing() || m.isDestroyed()) return;
        CraftViews.scenePicker(m, m.th, m.liquidGlass, selected, choose).show();
    }

    private static boolean saveScene(Main m, JSONObject task, int selected) {
        try {
            String id = task.getString("id");
            SharedPreferences db = Alarms.db(m);
            String raw = db.getString(id, null);
            if (raw == null) {
                m.note("待办已不存在");
                return false;
            }
            JSONObject current = new JSONObject(raw).put("scene", selected);
            if (!db.edit().putString(id, current.toString()).commit()) {
                db.edit().putString(id, raw).apply();
                m.note("未能保存画卷，请检查存储空间");
                return false;
            }
            task.put("scene", selected);
            m.home();
            return true;
        } catch (JSONException e) {
            m.note("未能更换画卷，请重新打开待办");
            return false;
        }
    }

    static JSONObject findTodayClaimedTask(Main m, List<JSONObject> records, String poolId, String title) {
        String today = Store.todayDate();
        String normTitle = title == null ? "" : title.trim();
        for (JSONObject t : records) {
            if (t == null || t.optBoolean("done", false)) continue;
            String pDate = t.optString("plannedDate", "");
            long created = t.optLong("createdAt", 0L);
            boolean isToday = today.equals(pDate) || (created > 0L && today.equals(Store.dateOf(created)));
            if (!isToday) continue;
            if (poolId != null && !poolId.isEmpty() && poolId.equals(t.optString("poolId", ""))) return t;
            if (!normTitle.isEmpty() && normTitle.equals(t.optString("title", "").trim())) return t;
        }
        return null;
    }

    private static boolean setStep(Main m, JSONObject task, int index, boolean done) {
        try {
            String id = task.getString("id");
            SharedPreferences db = Alarms.db(m);
            JSONObject current = new JSONObject(db.getString(id, "{}"));
            JSONArray before = task.getJSONArray("subtasks");
            if (current.optBoolean("done") || !before.toString().equals(current.getJSONArray("subtasks").toString())) {
                m.note("任务已变动，请重新打开");
                m.home();
                return false;
            }
            TaskSteps.mark(current.getJSONArray("subtasks").getJSONObject(index), done);
            if (!db.edit().putString(id, current.toString()).commit()) {
                current.put("subtasks", before);
                db.edit().putString(id, current.toString()).commit();
                m.note("未能保存步骤，请检查存储空间");
                return false;
            }
            TaskSteps.mark(before.getJSONObject(index), done);
            GrowWidget.refreshAll(m);
            return true;
        } catch (JSONException e) {
            m.note("未能保存步骤，请重试");
            return false;
        }
    }

    static void addScenicTaskCard(Main m, LinearLayout target, JSONObject t, boolean single, int todaySec) {
        int sceneIdx = t.optInt("scene", 0);
        Themes.Scene scene = Themes.sceneAt(sceneIdx);
        boolean habit = t.optBoolean("isHabit");
        int minutes = Math.max(1, t.optInt("focusMins", Store.getDefaultFocusMins(m)));
        int goal = habit && t.optInt("habitGoalMins") > 0 ? t.optInt("habitGoalMins") : minutes;
        String title = t.optString("title");
        JSONArray leads = t.optJSONArray("leads");
        int alerts = leads == null ? 0 : leads.length();
        boolean dated = t.optBoolean("hasDeadline", alerts > 0) && t.optLong("end") > 0;
        android.content.res.Configuration cfg = m.getResources().getConfiguration();
        float scale = cfg.fontScale * m.fontScale;
        boolean narrow = cfg.screenWidthDp < 360 || scale > 1.15f;
        int pad = m.dp(narrow ? 12 : 16);
        int gap = m.dp(narrow ? 5 : 8);
        LinearLayout card = new LinearLayout(m);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(m.round(m.ELEVATED, m.HAIRLINE, 22));
        card.setClipToOutline(true);
        CraftViews.applyTintedShadow(card, m.th, 5);
        card.setOnClickListener(v -> showTaskDetailModal(m, t, sceneIdx));
        if (!single) card.setContentDescription("当前重点，右滑完成，左滑排期");
        card.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            showCardQuickActions(m, t, sceneIdx);
            return true;
        });
        target.addView(card, m.vParams(0, 11));

        // The card clips both layers. Leave the artwork at x=.79, y=.47 in full colour.
        LinearLayout cover = new LinearLayout(m);
        cover.setOrientation(LinearLayout.VERTICAL);
        int shade = CraftViews.blend(0xFF091D20, m.ACCENT, .12f);
        GradientDrawable veil = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{CraftViews.withAlpha(shade, 224), CraftViews.withAlpha(shade, 204),
                CraftViews.withAlpha(shade, 190), CraftViews.withAlpha(shade, 170),
                CraftViews.withAlpha(shade, 0), CraftViews.withAlpha(shade, 0)});
        cover.setBackground(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
            new CraftViews.ScenicCardDrawable(scene, 0), veil
        }));
        cover.setPadding(pad, m.dp(3), m.dp(6), m.dp(4));
        card.addView(cover, m.vParams(0, 0));
        LinearLayout header = new LinearLayout(m);
        header.setGravity(Gravity.CENTER_VERTICAL);
        cover.addView(header, m.vParams(0, 0));
        String topic = (habit ? "习惯 · " : "") + t.optString("topic", "专注");
        TextView category = m.text(header, "当前重点  ·  " + topic, 12.5f,
            CraftViews.blend(0xFFFFDB94, Color.WHITE, .28f), true);
        category.setMaxLines(1);
        category.setEllipsize(TextUtils.TruncateAt.END);
        category.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        category.setGravity(Gravity.CENTER_VERTICAL);
        category.setMinHeight(m.dp(44));
        category.setShadowLayer(m.dp(3), 0, m.dp(1), 0xBB07191F);
        FrameLayout more = new FrameLayout(m);
        CraftViews.ActionGlyphView icon = new CraftViews.ActionGlyphView(m, "more", Color.WHITE);
        icon.setBackground(m.round(0x860B2225, 0, 16));
        more.addView(icon, new FrameLayout.LayoutParams(m.dp(32), m.dp(32), Gravity.CENTER));
        more.setContentDescription("任务操作 " + title);
        more.setOnClickListener(v -> showCardQuickActions(m, t, sceneIdx));
        header.addView(more, new LinearLayout.LayoutParams(m.dp(44), m.dp(44)));

        LinearLayout titleRow = new LinearLayout(m);
        titleRow.setWeightSum(1f);
        cover.addView(titleRow, m.vParams(0, 0));
        TextView name = m.text(titleRow, title, narrow ? 20 : 26, Color.WHITE, true);
        name.setLayoutParams(new LinearLayout.LayoutParams(0, -2, narrow ? .66f : .63f));
        name.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
        name.setGravity(Gravity.CENTER_VERTICAL);
        name.setMinHeight(m.dp(44));
        name.setShadowLayer(m.dp(3), 0, m.dp(1), 0x9A0B2332);
        name.setOnClickListener(v -> m.editTask(t));
        name.setMaxLines(single ? 4 : 2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setLineSpacing(m.dp(2), 1);

        LinearLayout links = new LinearLayout(m);
        links.setGravity(Gravity.CENTER_VERTICAL);
        cover.addView(links, m.vParams(0, 0));
        Button scenery = m.styledButton(links, "画卷  " + scene.name + "  ›", Color.TRANSPARENT,
            Color.WHITE, 0, 12, 0, 6, v -> pickScene(m, sceneIdx, selected -> saveScene(m, t, selected)));
        scenery.setTextSize(12 * m.fontScale);
        scenery.setShadowLayer(m.dp(3), 0, m.dp(1), 0xBB07191F);
        scenery.setMinimumHeight(m.dp(44));
        scenery.setContentDescription("更换画卷 " + scene.name);
        category.setOnClickListener(v -> scenery.performClick());
        if (!single) {
            String scheduled = t.optString("plannedDate");
            String today = Store.todayDate();
            String when = scheduled.isEmpty() ? "排期" : today.equals(scheduled) ? "今天" :
                DayPlan.tomorrow(today).equals(scheduled) ? "明天" : scheduled;
            Button date = m.styledButton(links, when + "  ›", 0x990B2225, Color.WHITE, 0, 14, 10, 6,
                v -> DayPlan.pick(m, t));
            date.setContentDescription("安排日期 " + title);
            date.setMinimumHeight(m.dp(44));
            date.setBackground(new android.graphics.drawable.InsetDrawable(date.getBackground(), 0, m.dp(5), 0, m.dp(5)));
            LinearLayout.LayoutParams dateSize = new LinearLayout.LayoutParams(-2, -2);
            dateSize.leftMargin = m.dp(12);
            date.setLayoutParams(dateSize);
        }
        LinearLayout paper = new LinearLayout(m);
        paper.setOrientation(LinearLayout.VERTICAL);
        paper.setPadding(pad, m.dp(3), pad, pad);
        card.addView(paper, m.vParams(0, 0));
        if (dated) {
            DeadlineBadge badge = new DeadlineBadge(m, t.optLong("end"));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.topMargin = m.dp(8);
            paper.addView(badge, lp);
            badge.setOnClickListener(v -> m.editTask(t));
        }
        TaskSteps progress = new TaskSteps(t);
        int total = progress.total, done = progress.completed;
        String meta = habit ? "今日 " + Store.formatSeconds(todaySec) + " / " + goal + " 分钟" :
            todaySec > 0 ? "今日已专注 " + Store.formatSeconds(todaySec) : "";
        if (total > 0) meta += (meta.isEmpty() ? "" : "  ·  ") + "步骤 " + done + "/" + total;
        if (dated && alerts > 0) meta += (meta.isEmpty() ? "" : "  ·  ") + alerts + " 次提前提醒";
        if (!meta.isEmpty()) m.text(paper, meta, 12, m.SUB, true).setPadding(0, m.dp(7), 0, 0);
        if (habit || total > 0) {
            ProgressBar bar = new ProgressBar(m, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(habit ? goal * 60 : total);
            bar.setProgress(habit ? todaySec : done);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(m.ACCENT));
            bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(m.RECESSED));
            LinearLayout.LayoutParams track = new LinearLayout.LayoutParams(-1, m.dp(6));
            track.topMargin = m.dp(6);
            paper.addView(bar, track);
        }
        if (progress.total > 0) {
            addStepControl(m, paper, t, progress, false);
        } else if (!t.optString("note").trim().isEmpty()) {
            TextView hint = m.text(paper, t.optString("note").trim(), 14, m.SUB, false);
            hint.setPadding(0, m.dp(7), 0, 0);
            hint.setMaxLines(single ? 4 : 2);
            hint.setEllipsize(TextUtils.TruncateAt.END);
        }
        LinearLayout actions = new LinearLayout(m);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        paper.addView(actions, m.vParams(total > 0 ? 4 : 9, 0));
        boolean stack = cfg.screenWidthDp < 310 || scale > 1.25f || minutes > 999;
        if (stack) actions.setOrientation(LinearLayout.VERTICAL);
        Button start = m.styledButton(actions, "专注 " + minutes + (narrow ? "分" : " 分钟"), m.ACCENT,
            m.ON_ACCENT, 0, 14, 3, 10, v -> m.launchFocus(t, sceneIdx));
        start.setContentDescription("开始专注 " + title);
        start.setMinimumHeight(m.dp(48));
        start.setTextSize((narrow ? 14 : 15) * m.fontScale);
        start.setFontFeatureSettings("tnum");
        LinearLayout.LayoutParams startSize = stack ? m.vParams(0, 6) : new LinearLayout.LayoutParams(0, -2, 1.4f);
        if (!stack) startSize.rightMargin = gap;
        start.setLayoutParams(startSize);
        LinearLayout secondary = actions;
        if (stack) {
            secondary = new LinearLayout(m);
            actions.addView(secondary, m.vParams(0, 0));
        }
        Button write = m.styledButton(secondary, Store.drafts(m).contains("task:" + t.optString("id")) ? "继续写" : "记进展",
            m.RECESSED, m.INK, 0, 14, 2, 10, v -> m.showExpDialogForTask(t));
        write.setMinimumHeight(m.dp(48));
        write.setContentDescription("记录进展 " + title);
        LinearLayout.LayoutParams writeSize = new LinearLayout.LayoutParams(0, -2, .9f);
        writeSize.rightMargin = gap;
        write.setLayoutParams(writeSize);
        Button doneBtn = m.styledButton(secondary, "✓  完成", m.ACCENT_SOFT,
            m.ACCENT, 0, 14, 3, 10, v -> m.toggleTaskDone(t));
        doneBtn.setMinimumHeight(m.dp(48));
        doneBtn.setTextSize(14 * m.fontScale);
        doneBtn.setContentDescription("标记完成 " + title);
        doneBtn.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        CraftViews.attachPressScale(start);
        CraftViews.attachPressScale(write);
        CraftViews.attachPressScale(doneBtn);
    }

    private static void showChecklist(Main m, JSONObject task) {
        if (m.isFinishing() || m.isDestroyed()) return;
        LinearLayout content = new LinearLayout(m);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(m.dp(16), m.dp(8), m.dp(16), m.dp(14));
        LinearLayout header = new LinearLayout(m);
        header.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(header, m.vParams(0, 6));
        TextView title = m.text(header, task.optString("title"), 17, m.INK, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        ScrollView scroll = new ScrollView(m);
        content.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1));
        LinearLayout body = new LinearLayout(m);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        boolean[] dirty = {false};
        addChecklist(m, body, task, () -> dirty[0] = true);
        AlertDialog dialog = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, content, true, true);
        Button back = m.styledButton(header, "收起", m.ACCENT_SOFT, m.ACCENT, 0, 12, 14, 10, v -> dialog.dismiss());
        back.setMinimumHeight(m.dp(44));
        dialog.setOnDismissListener(d -> {
            if (dirty[0] && !m.isFinishing() && !m.isDestroyed()) m.home();
        });
        m.trackDialog(dialog);
        dialog.show();
    }

    private static void addChecklist(Main m, LinearLayout body, JSONObject t, Runnable changed) {
        JSONArray subs = t.optJSONArray("subtasks");
        LinearLayout subCard = new LinearLayout(m);
        subCard.setOrientation(LinearLayout.VERTICAL);
        subCard.setBackground(m.round(m.RECESSED, 0, 16));
        subCard.setPadding(m.dp(14), m.dp(14), m.dp(14), m.dp(10));
        body.addView(subCard, m.vParams(0, 10));

        final TextView subHead = m.text(subCard, "子步骤清单", 13.5f, m.ACCENT, true);
        subHead.setPadding(0, 0, 0, m.dp(6));

        ProgressBar track = new ProgressBar(m, null, android.R.attr.progressBarStyleHorizontal);
        track.setProgressTintList(android.content.res.ColorStateList.valueOf(m.ACCENT));
        track.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(m.HAIRLINE));
        subCard.addView(track, new LinearLayout.LayoutParams(-1, m.dp(6)));

        Runnable refreshSubHead = () -> {
            TaskSteps tally = new TaskSteps(t);
            track.setMax(tally.total);
            track.setProgress(tally.completed);
            subHead.setText("子步骤清单 · " + tally.completed + "/" + tally.total);
        };
        refreshSubHead.run();

        for (int i = 0; i < subs.length(); i++) {
            final int sIdx = i;
            final JSONObject item = subs.optJSONObject(i);
            if (TaskSteps.title(item).isEmpty()) continue;

            LinearLayout sRow = new LinearLayout(m);
            sRow.setOrientation(LinearLayout.HORIZONTAL);
            sRow.setGravity(Gravity.CENTER_VERTICAL);
            sRow.setMinimumHeight(m.dp(48));
            sRow.setPadding(0, m.dp(9), 0, m.dp(9));
            sRow.setBackground(m.ripple(Color.TRANSPARENT, 0, 8, 0x1A808080));
            sRow.setFocusable(true);
            subCard.addView(sRow);

            final TextView boxView = m.text(sRow, "", 11, m.ON_ACCENT, true);
            boxView.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(m.dp(18), m.dp(18));
            bLp.setMargins(0, 0, m.dp(10), 0);
            boxView.setLayoutParams(bLp);

            final TextView stLbl = m.text(sRow, TaskSteps.title(item), 13.5f, m.INK, false);
            stLbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Runnable syncRow = () -> {
                boolean dOn = TaskSteps.checked(item);
                sRow.setContentDescription("第" + (sIdx + 1) + "步 " + TaskSteps.title(item) + (dOn ? " 已完成" : " 未完成"));
                boxView.setText(dOn ? "✓" : "");
                boxView.setBackground(m.round(dOn ? m.ACCENT : m.ELEVATED, dOn ? 0 : m.HAIRLINE, 5));
                stLbl.setTextColor(dOn ? m.MUTED : m.INK);
                if (dOn) stLbl.setPaintFlags(stLbl.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                else stLbl.setPaintFlags(stLbl.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
            };
            syncRow.run();

            sRow.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (setStep(m, t, sIdx, !TaskSteps.checked(item))) {
                    m.lastStepTask = "";
                    syncRow.run();
                    refreshSubHead.run();
                    changed.run();
                }
            });
        }
    }

    static void showTaskDetailModal(Main m, JSONObject t, int sceneIdx) {
        if (m.isFinishing() || m.isDestroyed()) return;
        Store.TaskStats st = Store.computeTaskStats(m, t.optString("id"));
        Themes.Scene sc = Themes.sceneAt(sceneIdx);
        int focusMins = Math.max(1, t.optInt("focusMins", 25));
        boolean isHabit = t.optBoolean("isHabit", false);
        int habitGoal = t.optInt("habitGoalMins") > 0 ? t.optInt("habitGoalMins") : focusMins;

        ScrollView sv = new ScrollView(m);
        LinearLayout root = new LinearLayout(m);
        root.setOrientation(LinearLayout.VERTICAL);
        sv.addView(root);

        // Scenic Header Banner with Screenshot 2 Seamless Bottom Mist Fade into Frosted Glass Body
        FrameLayout headWrap = new FrameLayout(m);
        headWrap.setBackground(contrastScene(m, sc, 0));
        root.addView(headWrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int sheetFill = m.liquidGlass ? (m.th.dark ? 0xF21E2834 : 0xF5FFFFFF) : m.ELEVATED;
        View mistFade = new View(m);
        mistFade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{sheetFill & 0x00FFFFFF, CraftViews.withAlpha(sheetFill, 145), sheetFill}));
        headWrap.addView(mistFade, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(34), Gravity.BOTTOM));

        LinearLayout head = new LinearLayout(m);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(m.dp(18), m.dp(20), m.dp(18), m.dp(28));
        headWrap.addView(head, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout hRow = new LinearLayout(m);
        hRow.setOrientation(LinearLayout.HORIZONTAL);
        hRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView hTitle = m.text(head, t.optString("title"), 21, Color.WHITE, true);
        hTitle.setLayoutParams(m.vParams(0, 10));
        head.addView(hRow, m.vParams(0, 0));
        hTitle.setShadowLayer(4f, 0f, 1.5f, 0x55000000);

        final AlertDialog[] holder = new AlertDialog[1];
        final int[] curScene = {sceneIdx};

        TextView btnAlarm = miniScenicChip(m, "定时", v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            if (holder[0] != null) holder[0].dismiss();
            WorkSchedule.showCenterSheet(m);
        });
        CraftViews.attachPressScale(btnAlarm);
        LinearLayout.LayoutParams alLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alLp.setMargins(0, 0, m.dp(5), 0);
        hRow.addView(btnAlarm, alLp);

        TextView btnScene = miniScenicChip(m, "画卷 · " + Themes.sceneAt(curScene[0]).name, null);
        btnScene.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            pickScene(m, curScene[0], selected -> {
                if (!saveScene(m, t, selected)) return;
                curScene[0] = selected;
                Themes.Scene chosen = Themes.sceneAt(selected);
                headWrap.setBackground(contrastScene(m, chosen, 0));
                btnScene.setText("画卷 · " + chosen.name);
            });
        });
        CraftViews.attachPressScale(btnScene);
        btnScene.setMaxLines(2);
        btnScene.setEllipsize(TextUtils.TruncateAt.END);
        hRow.addView(btnScene, new LinearLayout.LayoutParams(0, -2, 1));

        TextView btnDone = miniScenicChip(m, t.optBoolean("done") ? "恢复待办" : "完成", v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            if (holder[0] != null) holder[0].dismiss();
            m.toggleTaskDone(t);
        });
        CraftViews.attachPressScale(btnDone);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.setMargins(m.dp(5), 0, 0, 0);
        hRow.addView(btnDone, dLp);

        m.text(head, focusMins + " 分钟 · #" + t.optString("topic", "专注") + (isHabit ? " · 习惯模式" : ""), 12, 0xF0FFFFFF, false)
            .setPadding(0, m.dp(6), 0, 0);

        // Content container (clean airy spacing directly over frosted sheet)
        LinearLayout body = new LinearLayout(m);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(m.dp(15), m.dp(2), m.dp(15), m.dp(16));
        root.addView(body);

        ArrayList<JSONObject> related = Store.loadExperiences(m);
        related.removeIf(entry -> !t.optString("id").equals(entry.optString("taskId")) || entry.optString("taskId").isEmpty());
        LinearLayout notes = new LinearLayout(m);
        notes.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(notes, m.vParams(0, 10));
        Button writeProgress = m.styledButton(notes, t.optBoolean("done") ? "写心得" : "记进展", m.ACCENT_SOFT, m.ACCENT, 0, 14, 10, 10,
            v -> m.showExpDialogForTask(t));
        writeProgress.setMinimumHeight(m.dp(46));
        writeProgress.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        if (!related.isEmpty()) {
            Button history = m.styledButton(notes, "相关手记 " + related.size() + "  ›", m.RECESSED, m.INK, 0, 14, 10, 10, v -> {
                if (holder[0] != null) holder[0].dismiss();
                JournalReader.open(m, related, 0);
            });
            history.setMinimumHeight(m.dp(46));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -2, 1);
            size.leftMargin = m.dp(8);
            history.setLayoutParams(size);
        }
        LinearLayout r1 = new LinearLayout(m);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        body.addView(r1, m.vParams(0, 10));

        Button bEdit = m.styledButton(r1, "编辑", m.RECESSED, m.ACCENT, 0, 18, 10, 10, v -> {
            if (holder[0] != null) holder[0].dismiss();
            m.editTask(t);
        });
        bEdit.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CraftViews.attachPressScale(bEdit);

        Button bSort = m.styledButton(r1, "排序 | 顺延", m.RECESSED, m.INK, 0, 18, 10, 10, v -> {
            if (holder[0] != null) holder[0].dismiss();
            AlertDialog sm = CraftViews.createGlassMenu(m, m.th, m.liquidGlass, "调整位置或顺延",
                new String[]{"↑  上移一条", "↓  下移一条", "⏱  顺延 +30 分钟", "🌙  顺延至今晚 (+3小时)"}, -1, w -> {
                    if (w == 0) m.moveTaskOrder(t, -1);
                    else if (w == 1) m.moveTaskOrder(t, 1);
                    else if (w == 2) m.snoozeTask(t, 30, false);
                    else if (w == 3) m.snoozeTask(t, 180, true);
                });
            m.trackDialog(sm);
            sm.show();
        });
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f);
        uLp.setMargins(m.dp(8), 0, m.dp(8), 0);
        bSort.setLayoutParams(uLp);
        CraftViews.attachPressScale(bSort);
        if (t.optBoolean("done")) bSort.setVisibility(View.GONE);

        Button bDel = m.styledButton(r1, "删除", m.URGENT_BG, m.URGENT, 0, 18, 10, 10, v -> {
            if (holder[0] != null) holder[0].dismiss();
            m.confirmDelete(t);
        });
        bDel.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CraftViews.attachPressScale(bDel);

        // 2 Feature Tiles: 专注历史记录 | 数据统计 (Screenshot 2 row 2)
        LinearLayout r2 = new LinearLayout(m);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        body.addView(r2, m.vParams(0, 10));

        LinearLayout bHist = m.iconPillButton(r2, "list", "专注历史记录", m.RECESSED, m.INK, 0, 16, 12, 12, 13f, v -> {
            if (holder[0] != null) holder[0].dismiss();
            TabAnalytics.taskHistory(m, t);
        });
        bHist.setContentDescription("查看本任务专注记录");
        bHist.setMinimumHeight(m.dp(48));
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        hLp.setMargins(0, 0, m.dp(8), 0);
        bHist.setLayoutParams(hLp);
        CraftViews.attachPressScale(bHist);

        LinearLayout bStat = m.iconPillButton(r2, "pie", "数据统计", m.RECESSED, m.INK, 0, 16, 12, 12, 13f, v -> {
            if (holder[0] != null) holder[0].dismiss();
            m.tab = 2;
            m.home();
        });
        bStat.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CraftViews.attachPressScale(bStat);

        // Live Schedule Conflict Detection for this task's scheduled window
        ScheduleConflict.Report taskConflict = ScheduleConflict.checkExistingTask(m, t);
        if (taskConflict != null) {
            LinearLayout conflictWrap = new LinearLayout(m);
            conflictWrap.setOrientation(LinearLayout.VERTICAL);
            boolean splitPlan = taskConflict.hasConflicts() && ScheduleConflict.hasSplitBlock(m, t.optString("id"), taskConflict);
            PlanCenter.renderConflictBanner(m, conflictWrap, taskConflict, splitPlan ? null : freeStartMs -> {
                try {
                    long nowMs = System.currentTimeMillis();
                    String tid = t.getString("id");
                    SharedPreferences db = Alarms.db(m);
                    JSONObject current = new JSONObject(db.getString(tid, "{}"));
                    if (current.optBoolean("done") || !tid.equals(current.optString("id"))
                            || current.optLong("end") != t.optLong("end") || freeStartMs < nowMs) {
                        m.note("安排已变化，请重新打开任务"); return;
                    }
                    long nextEnd = freeStartMs + taskConflict.durationMins() * 60000L;
                    String nextYmd = Store.dateOf(freeStartMs);
                    JSONObject block = ScheduleConflict.matchingBlock(m, tid, taskConflict.startMs, taskConflict.endMs);
                    if (ScheduleConflict.check(m, freeStartMs, nextEnd, tid,
                            block == null ? null : block.optString("id")).hasConflicts()) {
                        m.note("该时段已有新安排，请重新选择"); return;
                    }
                    JSONObject updated = new JSONObject(current.toString()).put("plannedDate", nextYmd);
                    JSONArray leads = current.optJSONArray("leads");
                    boolean deadline = current.optBoolean("hasDeadline", leads != null && leads.length() > 0);
                    if (!deadline && block == null) { m.note("原时间块已变化，请重新打开任务"); return; }
                    if (deadline) updated.put("end", nextEnd);
                    Calendar fc = Calendar.getInstance();
                    fc.setTimeInMillis(freeStartMs);
                    int sMin = fc.get(Calendar.HOUR_OF_DAY) * 60 + fc.get(Calendar.MINUTE);
                    updated.put("slot", sMin >= 19 * 60 ? "evening" : "day");
                    JSONObject moved = block == null ? null : new JSONObject(block.toString())
                        .put("startMin", sMin).put("endMin", sMin + taskConflict.durationMins());
                    if (!db.edit().putString(tid, updated.toString()).commit()) {
                        db.edit().putString(tid, current.toString()).commit();
                        m.note("未能保存任务，请检查存储空间"); return;
                    }
                    if (moved != null && !PlanCenter.replaceBlock(m, Store.dateOf(taskConflict.startMs), nextYmd, moved)) {
                        db.edit().putString(tid, current.toString()).commit();
                        m.note("未能移动计划，请重新打开任务"); return;
                    }
                    boolean alarmsOk = true;
                    if (deadline && leads != null && leads.length() > 0) {
                        try {
                            Alarms.plan(m, current, true);
                            Alarms.plan(m, updated, false);
                        } catch (Exception e) { alarmsOk = false; }
                    }
                    GrowWidget.refreshAll(m);
                    if (holder[0] != null) holder[0].dismiss();
                    m.note(!alarmsOk ? "已调整时段，但提醒未能重排，请检查权限"
                        : moved != null ? "已同步调整任务与每日计划" : "已调整任务时段");
                    m.home();
                } catch (Exception e) { m.note("调整失败，请重新打开任务"); }
            });
            if (splitPlan) conflictWrap.addView(m.text("此任务跨两天，调整时请在每日计划中分别核对两个时间块。", 12f, m.SUB, false));
            body.addView(conflictWrap, m.vParams(0, 10));
        }

        // Spacious Note Block (tap opens Full-Screen SpaciousWriter!)
        final String memo = t.optString("note").trim();
        LinearLayout noteBox = new LinearLayout(m);
        noteBox.setOrientation(LinearLayout.VERTICAL);
        noteBox.setBackground(m.round(m.RECESSED, 0, 16));
        noteBox.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
        CraftViews.attachPressScale(noteBox);
        LinearLayout noteHead = new LinearLayout(m);
        noteHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView nhLbl = m.text(noteHead, "任务备注", 12f, m.ACCENT, true);
        nhLbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        m.text(noteHead, "⤢ 全屏编辑 ›", 11.5f, m.MUTED, false);
        noteBox.addView(noteHead);
        TextView noteTv = m.text(noteBox, memo.isEmpty() ? "轻点在全屏纸页写下背景细节、思路或资料…" : memo,
            13.5f, memo.isEmpty() ? m.MUTED : m.INK, false);
        noteTv.setLineSpacing(m.dp(3), 1.24f);
        noteTv.setPadding(0, m.dp(5), 0, 0);
        noteBox.setOnClickListener(v -> {
            SpaciousWriter.Config cfg = new SpaciousWriter.Config();
            cfg.headerLabel = "任务备注 · " + t.optString("title");
            cfg.saveLabel = "保存备注";
            cfg.initialBody = t.optString("note", "");
            cfg.bodyHint = "在宽敞纸页上自由记录任务背景、准备事项、参考要点…";
            cfg.draftKey = "task_note_" + t.optString("id");
            SpaciousWriter.open(m, m.th, m.fontScale, cfg, (tOut, bOut) -> {
                try {
                    JSONObject copy = new JSONObject(t.toString()).put("note", bOut);
                    Alarms.db(m).edit().putString(copy.getString("id"), copy.toString()).commit();
                    if (holder[0] != null) holder[0].dismiss();
                    m.note("已更新任务备注");
                    m.home();
                } catch (Exception ignored) {}
            }, null);
        });
        body.addView(noteBox, m.vParams(0, 10));

        if (new TaskSteps(t).total > 0) addChecklist(m, body, t, m::home);

        // 周热力图 Card (Interactive: tap any day dot to inspect exact focus minutes!)
        LinearLayout heatCard = new LinearLayout(m);
        heatCard.setOrientation(LinearLayout.VERTICAL);
        heatCard.setBackground(m.round(m.RECESSED, 0, 16));
        heatCard.setPadding(m.dp(14), m.dp(12), m.dp(14), m.dp(12));
        body.addView(heatCard, m.vParams(0, 10));

        LinearLayout heatHead = new LinearLayout(m);
        heatHead.setOrientation(LinearLayout.HORIZONTAL);
        heatHead.setGravity(Gravity.CENTER_VERTICAL);
        heatCard.addView(heatHead);
        TextView heatTitle = m.text(heatHead, "周热力图", 13.5f, m.ACCENT, true);
        heatTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView heatHint = m.text(heatHead, "轻点圆点查看当日时长", 11, m.MUTED, false);

        CraftViews.WeekHeatmapView hm = new CraftViews.WeekHeatmapView(m, st.weekSec, m.ACCENT, m.ELEVATED, m.MUTED);
        hm.setOnPick(msg -> {
            heatHint.setText(msg);
            heatHint.setTextColor(m.ACCENT);
        });
        LinearLayout.LayoutParams hmLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(48));
        hmLp.setMargins(0, m.dp(8), 0, 0);
        heatCard.addView(hm, hmLp);

        // Quick manual focus check-in + schedule into Daily Plan buttons
        LinearLayout quickRow = new LinearLayout(m);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        body.addView(quickRow, m.vParams(0, 10));

        Button bManualLog = m.styledButton(quickRow, "＋ 补录离线专注", m.ACCENT_SOFT, m.ACCENT, 0, 14, 10, 10, v -> {
            if (holder[0] != null) holder[0].dismiss();
            showQuickLogFocusDialog(m, t);
        });
        LinearLayout.LayoutParams mlLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlLp.rightMargin = m.dp(8);
        bManualLog.setLayoutParams(mlLp);

        Button bToPlan = m.styledButton(quickRow, "◎ 排入每日计划", m.RECESSED, m.INK, 0, 14, 10, 10, v -> {
            if (holder[0] != null) holder[0].dismiss();
            String ymd = t.optString("plannedDate", "").trim();
            if (ymd.isEmpty()) ymd = Store.todayDate();
            String tid = t.optString("id");
            JSONObject existingPlan = Store.loadDailyPlan(m, ymd);
            JSONArray existingBlks = existingPlan.optJSONArray("blocks");
            if (existingBlks != null) {
                for (int i = 0; i < existingBlks.length(); i++) {
                    JSONObject blk = existingBlks.optJSONObject(i);
                    if (blk != null && tid.equals(blk.optString("taskId")) && !blk.optBoolean("done", false)) {
                        m.note("该任务已在 " + ymd + " 计划中，正在打开规划工作台");
                        PlanCenter.open(m, 0);
                        return;
                    }
                }
            }
            int dur = ScheduleConflict.safeDurationMins(t, "focusMins", 25);
            long freeStart = ScheduleConflict.findNextFreeSlot(m, Math.max(System.currentTimeMillis(), ScheduleConflict.dayTimeMs(ymd, 9 * 60)), dur, tid, null);
            if (freeStart <= 0L) { m.note(ScheduleConflict.NO_SLOT); return; }
            Calendar fc = Calendar.getInstance();
            fc.setTimeInMillis(freeStart);
            String targetYmd = Store.dateOf(freeStart);
            int sMin = fc.get(Calendar.HOUR_OF_DAY) * 60 + fc.get(Calendar.MINUTE);
            if (!Store.addDailyPlanBlock(m, targetYmd, sMin, sMin + dur, t.optString("title"),
                    t.optString("note", ""), t.optString("goalId", ""), tid)) {
                m.note("未能保存时间块，请检查存储空间"); return;
            }
            m.note("已排入空闲时段 " + ScheduleConflict.formatDayLabel(targetYmd) + " " + ScheduleConflict.formatMinOfDay(sMin) + "–" + ScheduleConflict.formatMinOfDay(Math.min(1440, sMin + dur)));
            m.home();
        });
        bToPlan.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (t.optBoolean("done")) bToPlan.setVisibility(View.GONE);

        // Cumulative Stats + Reminder + Habit Cycle Card (Screenshot 2 bottom card)
        LinearLayout infoCard = new LinearLayout(m);
        infoCard.setOrientation(LinearLayout.VERTICAL);
        infoCard.setBackground(m.round(m.RECESSED, 0, 18));
        infoCard.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
        body.addView(infoCard, m.vParams(0, 6));

        m.text(infoCard, "累计专注", 13, m.ACCENT, true);
        LinearLayout cumRow = new LinearLayout(m);
        cumRow.setOrientation(LinearLayout.HORIZONTAL);
        infoCard.addView(cumRow, m.vParams(8, 12));

        addBigMetric(m, cumRow, st.totalCount + " 次", "专注次数");
        addBigMetric(m, cumRow, Store.formatSeconds(st.totalSec), "累计时长");

        m.text(infoCard, "定时提醒", 13, m.ACCENT, true);
        JSONArray leads = t.optJSONArray("leads");
        boolean hasRem = leads != null && leads.length() > 0 && t.optBoolean("hasDeadline", true);
        if (hasRem) {
            ArrayList<String> nodes = new ArrayList<>();
            long endMs = t.optLong("end");
            for (int i = 0; i < leads.length(); i++) nodes.add(Main.clockOnly(endMs - leads.optInt(i) * 60000L));
            m.text(infoCard, "提醒节点：" + TextUtils.join(" → ", nodes) + " → " + Main.shortTime(endMs) + " 截止", 12.5f, m.SUB, false)
                .setPadding(0, m.dp(4), 0, m.dp(12));
        } else if (t.optBoolean("hasDeadline") && t.optLong("end") > 0) {
            m.text(infoCard, "截止 " + Main.time(t.optLong("end")) + " · 未设置提前提醒", 12.5f, m.SUB, false)
                .setPadding(0, m.dp(4), 0, m.dp(12));
        } else {
            m.text(infoCard, "未设置定时提醒（点上方「编辑」可开启准点系统提醒）", 12.5f, m.MUTED, false)
                .setPadding(0, m.dp(4), 0, m.dp(12));
        }

        // Habit / Today Progress Ring
        m.text(infoCard, isHabit ? "习惯周期 今天" : "今日专注进度", 13, m.ACCENT, true);
        LinearLayout ringRow = new LinearLayout(m);
        ringRow.setOrientation(LinearLayout.HORIZONTAL);
        ringRow.setGravity(Gravity.CENTER_VERTICAL);
        infoCard.addView(ringRow, m.vParams(10, 12));

        int goal = isHabit ? habitGoal : focusMins;
        float pct = Math.min(1f, st.todaySec / (60f * Math.max(1, goal)));
        addSmallMetric(m, ringRow, "已完成", Store.formatSeconds(st.todaySec));

        LinearLayout centerRingBox = new LinearLayout(m);
        centerRingBox.setOrientation(LinearLayout.VERTICAL);
        centerRingBox.setGravity(Gravity.CENTER_HORIZONTAL);
        ringRow.addView(centerRingBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        m.text(centerRingBox, isHabit ? "习惯完成度" : "今日完成度", 11.5f, m.MUTED, false).setPadding(0, 0, 0, m.dp(4));
        CraftViews.HabitRingView hr = new CraftViews.HabitRingView(m, pct, Math.round(pct * 100) + "%", m.ACCENT, m.ELEVATED, m.INK);
        centerRingBox.addView(hr, new LinearLayout.LayoutParams(m.dp(62), m.dp(62)));

        addSmallMetric(m, ringRow, "总目标", goal + " 分钟");

        // Streak & creation date rows (Screenshot 2 bottom)
        addKeyValRow(m, infoCard, "总共坚持天数", st.totalDays + " 天");
        addKeyValRow(m, infoCard, "连续坚持天数", st.streakDays + " 天");
        addKeyValRow(m, infoCard, "创建日期", Store.dateCnOf(t.optLong("createdAt", System.currentTimeMillis())));

        // Screenshot 2 Milestone Achievement Banner Card
        LinearLayout badgeBanner = new LinearLayout(m);
        badgeBanner.setOrientation(LinearLayout.VERTICAL);
        boolean earnedMedal = st.totalSec >= 3600;
        badgeBanner.setBackground(m.round(earnedMedal ? m.ACCENT_SOFT : m.RECESSED, 0, 16));
        badgeBanner.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
        body.addView(badgeBanner, m.vParams(4, 2));
        m.text(badgeBanner, Store.taskBadgeBannerText(st.totalSec / 60), 12.5f, earnedMedal ? m.ACCENT : m.SUB, earnedMedal);

        // Direct in-sheet bottom action bar (no stock AlertDialog footer)
        LinearLayout sheetFoot = new LinearLayout(m);
        sheetFoot.setOrientation(LinearLayout.HORIZONTAL);
        sheetFoot.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(sheetFoot, m.vParams(12, 2));

        Button closeBtn = m.styledButton(sheetFoot, "收起", m.RECESSED, m.SUB, 0, 16, 18, 11, v -> {
            if (holder[0] != null) holder[0].dismiss();
        });
        LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clLp.setMargins(0, 0, m.dp(10), 0);
        closeBtn.setLayoutParams(clLp);
        CraftViews.attachPressScale(closeBtn);

        LinearLayout goFocusBtn = m.iconPillButton(sheetFoot, "play", "开始专注", m.ACCENT, m.ON_ACCENT, 0, 16, 18, 11, 13.5f, v -> {
            if (holder[0] != null) holder[0].dismiss();
            m.launchFocus(t, curScene[0]);
        });
        goFocusBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CraftViews.attachPressScale(goFocusBtn);
        if (t.optBoolean("done")) goFocusBtn.setVisibility(View.GONE);

        AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, false, false);
        holder[0] = d;
        m.trackDialog(d);
        d.show();
    }

    /**
     * Direct Claimable Task Detail Sheet (点击待领任务直达详情页 + 自动日程冲突检测 + 引导领取/不领取).
     * Automatically scans active tasks, daily plan time blocks, and work schedule alarms for the selected time window.
     */
    static void showPoolTaskDetailModal(Main m, final JSONObject poolItem) {
        if (m.isFinishing() || m.isDestroyed() || poolItem == null) return;
        final AlertDialog[] holder = new AlertDialog[1];

        final int[] selMins = {ScheduleConflict.safeDurationMins(poolItem, "mins", 25)};
        long now = System.currentTimeMillis();
        final long[] selStartMs = {now};
        final boolean[] addDailyBlock = {true};
        final boolean[] enableRem = {true};
        final String[] customNote = {poolItem.optString("hint", "")};
        final boolean[] conflictShown = {false};
        final String pid = poolItem.optString("id", "");

        ScrollView sv = new ScrollView(m);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout root = new LinearLayout(m);
        root.setOrientation(LinearLayout.VERTICAL);
        sv.addView(root);

        // 1. Scenic Editorial Header (seamless mist fade matching showTaskDetailModal)
        int sceneIdx = Math.floorMod((poolItem.optString("title") + pid).hashCode(), Themes.SCENES.length);
        Themes.Scene scene = Themes.sceneAt(sceneIdx);
        FrameLayout headWrap = new FrameLayout(m);
        headWrap.setBackground(contrastScene(m, scene, 0));
        root.addView(headWrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int sheetFill = m.liquidGlass ? (m.th.dark ? 0xF21E2834 : 0xF5FFFFFF) : m.ELEVATED;
        View mistFade = new View(m);
        mistFade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{sheetFill & 0x00FFFFFF, CraftViews.withAlpha(sheetFill, 145), sheetFill}));
        headWrap.addView(mistFade, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(34), Gravity.BOTTOM));

        LinearLayout head = new LinearLayout(m);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(m.dp(18), m.dp(20), m.dp(18), m.dp(28));
        headWrap.addView(head, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout topRow = new LinearLayout(m);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(topRow);
        TextView tagPill = miniScenicChip(m, "待领任务 · #" + poolItem.optString("topic", "行动"), null);
        topRow.addView(tagPill);
        topRow.addView(new View(m), new LinearLayout.LayoutParams(0, 1, 1f));

        if (!pid.isEmpty()) {
            TextView rmChip = miniScenicChip(m, "移出待领池", v -> {
                AlertDialog cm = CraftViews.createGlassMenu(m, m.th, m.liquidGlass,
                    "从待领池移出「" + poolItem.optString("title") + "」？",
                    new String[]{"确认移出", "暂不移出"}, -1, w -> {
                        if (w != 0) return;
                        ArrayList<JSONObject> list = Store.loadPool(m);
                        list.removeIf(it -> pid.equals(it.optString("id")));
                        Store.savePool(m, list);
                        if (holder[0] != null) holder[0].dismiss();
                        m.note("已从待领池移出");
                        m.home();
                    });
                m.registerDialog(cm);
                cm.show();
            });
            topRow.addView(rmChip);
        }

        TextView hTitle = m.text(head, poolItem.optString("title"), 21f, Color.WHITE, true);
        hTitle.setPadding(0, m.dp(10), 0, m.dp(4));
        hTitle.setShadowLayer(4f, 0f, 1.5f, 0x55000000);
        final TextView hSub = m.text(head, "", 12.5f, 0xE6FFFFFF, false);
        hSub.setFontFeatureSettings("tnum");

        // 2. Body
        LinearLayout body = new LinearLayout(m);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(m.dp(16), m.dp(4), m.dp(16), m.dp(18));
        root.addView(body);

        // Gentle notice if already claimed today
        JSONObject claimedTodayTask = findTodayClaimedTask(m, m.loadAllTasks(), pid, poolItem.optString("title", ""));
        if (claimedTodayTask != null) {
            TextView dupBanner = m.text(body, "今天已领取过该项（仍在待办中）；若需再安排一段，可直接选择新时段。", 12f, m.ACCENT, false);
            dupBanner.setBackground(m.round(m.ACCENT_SOFT, 0, 12));
            dupBanner.setPadding(m.dp(12), m.dp(8), m.dp(12), m.dp(8));
            dupBanner.setLayoutParams(m.vParams(0, 10));
        }

        // Task Hint / Customizable Note (tap opens full-screen SpaciousWriter!)
        LinearLayout noteCard = new LinearLayout(m);
        noteCard.setOrientation(LinearLayout.VERTICAL);
        noteCard.setBackground(m.round(m.RECESSED, 0, 16));
        noteCard.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
        CraftViews.attachPressScale(noteCard);
        LinearLayout nh = new LinearLayout(m);
        nh.setGravity(Gravity.CENTER_VERTICAL);
        m.text(nh, "任务说明与备忘", 12f, m.ACCENT, true).setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        m.text(nh, "⤢ 全屏补充 ›", 11.5f, m.MUTED, false);
        noteCard.addView(nh);
        final TextView tvNote = m.text(noteCard, "", 13.5f, m.INK, false);
        tvNote.setLineSpacing(m.dp(3), 1.24f);
        tvNote.setPadding(0, m.dp(5), 0, 0);
        Runnable syncNote = () -> {
            String n = customNote[0].trim();
            tvNote.setText(n.isEmpty() ? "轻点在全屏纸页补充你的执行要点或准备清单…" : n);
            tvNote.setTextColor(n.isEmpty() ? m.MUTED : m.INK);
        };
        syncNote.run();
        noteCard.setOnClickListener(v -> {
            SpaciousWriter.Config cfg = new SpaciousWriter.Config();
            cfg.headerLabel = "补充任务说明 · " + poolItem.optString("title");
            cfg.saveLabel = "完成补充";
            cfg.initialBody = customNote[0];
            cfg.bodyHint = "领取前可先记下准备事项、拆分思路或目标要求…";
            cfg.quickPrompts = new String[]{"起步动作", "准备材料", "完成标准"};
            cfg.draftKey = "pool_note_" + (pid.isEmpty() ? String.valueOf(Math.floorMod(poolItem.optString("title").hashCode(), 999999)) : pid);
            SpaciousWriter.open(m, m.th, m.fontScale, cfg, (tOut, bOut) -> {
                customNote[0] = bOut;
                syncNote.run();
            }, null);
        });
        body.addView(noteCard, m.vParams(0, 12));

        // 3. Duration Picker
        m.text(body, "预计投入时长", 12.5f, m.SUB, true).setPadding(m.dp(2), 0, 0, m.dp(6));
        HorizontalScrollView durScroll = new HorizontalScrollView(m);
        durScroll.setHorizontalScrollBarEnabled(false);
        final LinearLayout durRow = new LinearLayout(m);
        durScroll.addView(durRow);
        body.addView(durScroll, m.vParams(0, 12));

        // 4. Time Window Picker
        m.text(body, "计划执行时段（自动检测日程冲突）", 12.5f, m.SUB, true).setPadding(m.dp(2), 0, 0, m.dp(6));
        HorizontalScrollView slotScroll = new HorizontalScrollView(m);
        slotScroll.setHorizontalScrollBarEnabled(false);
        final LinearLayout slotRow = new LinearLayout(m);
        slotScroll.addView(slotRow);
        body.addView(slotScroll, m.vParams(0, 10));

        // 5. LIVE Automatic Schedule Conflict Detection Box
        final LinearLayout conflictBox = new LinearLayout(m);
        conflictBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(conflictBox, m.vParams(0, 12));

        // 6. Options: Sync to Daily Plan & Enable Alarm
        LinearLayout optCard = new LinearLayout(m);
        optCard.setOrientation(LinearLayout.VERTICAL);
        optCard.setBackground(m.round(m.RECESSED, 0, 16));
        optCard.setPadding(m.dp(14), m.dp(4), m.dp(14), m.dp(4));
        body.addView(optCard, m.vParams(0, 14));

        LinearLayout optPlanRow = new LinearLayout(m);
        optPlanRow.setGravity(Gravity.CENTER_VERTICAL);
        optPlanRow.setMinimumHeight(m.dp(44));
        m.text(optPlanRow, "同步写入每日计划时间块", 13.5f, m.INK, false)
            .setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final CraftViews.GlassSwitchView swPlan = new CraftViews.GlassSwitchView(m, addDailyBlock[0], m.ACCENT, m.HAIRLINE);
        optPlanRow.addView(swPlan, new LinearLayout.LayoutParams(m.dp(44), m.dp(26)));
        optPlanRow.setOnClickListener(v -> {
            addDailyBlock[0] = !addDailyBlock[0];
            swPlan.setChecked(addDailyBlock[0]);
        });
        optCard.addView(optPlanRow);

        View optDiv = new View(m);
        optDiv.setBackgroundColor(m.HAIRLINE);
        optCard.addView(optDiv, new LinearLayout.LayoutParams(-1, 1));

        LinearLayout optRemRow = new LinearLayout(m);
        optRemRow.setGravity(Gravity.CENTER_VERTICAL);
        optRemRow.setMinimumHeight(m.dp(44));
        m.text(optRemRow, "开启准点系统提醒", 13.5f, m.INK, false)
            .setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final CraftViews.GlassSwitchView swRem = new CraftViews.GlassSwitchView(m, enableRem[0], m.ACCENT, m.HAIRLINE);
        optRemRow.addView(swRem, new LinearLayout.LayoutParams(m.dp(44), m.dp(26)));
        optRemRow.setOnClickListener(v -> {
            enableRem[0] = !enableRem[0];
            swRem.setChecked(enableRem[0]);
        });
        optCard.addView(optRemRow);

        // 7. Guided Claim Decision Footer (暂不领取 vs 确认领取)
        LinearLayout foot = new LinearLayout(m);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        body.addView(foot);

        Button btnDecline = m.styledButton(foot, "暂不领取", m.RECESSED, m.SUB, 0, 15, 14, 12, v -> {
            if (holder[0] != null) holder[0].dismiss();
            m.note("已留在待领池，随时可再来查看领取");
        });
        LinearLayout.LayoutParams decLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        decLp.rightMargin = m.dp(10);
        btnDecline.setLayoutParams(decLp);
        CraftViews.attachPressScale(btnDecline);

        final Button btnClaim = m.styledButton(foot, "✓ 确认领取", m.ACCENT, m.ON_ACCENT, 0, 15, 14, 12, null);
        btnClaim.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.55f));
        CraftViews.attachPressScale(btnClaim);

        final int[] durOpts = {10, 15, 20, 25, 35, 45, 60, 90};
        final int[] activePreset = {0}; // 0=now, 1=+30m, 2=free, 3=eve, 4=tomorrow, 5=custom

        final Runnable[] refreshConflict = new Runnable[1];
        refreshConflict[0] = () -> {
            long curNow = System.currentTimeMillis();
            if (activePreset[0] == 0 && selStartMs[0] < curNow) selStartMs[0] = curNow;
            long endMs = selStartMs[0] + selMins[0] * 60000L;
            java.text.SimpleDateFormat hm = new java.text.SimpleDateFormat("HH:mm", Locale.US);
            String dayTag = ScheduleConflict.formatDayLabel(Store.dateOf(selStartMs[0]));
            hSub.setText("约 " + selMins[0] + " 分钟 · 计划 " + dayTag + " " + hm.format(new Date(selStartMs[0])) + " – " + hm.format(new Date(endMs)));

            // Refresh duration chips (tonal soft selection to keep single solid CTA discipline)
            durRow.removeAllViews();
            for (int dm : durOpts) {
                boolean on = dm == selMins[0];
                Button db = m.styledButton(durRow, dm + " 分钟", on ? m.ACCENT_SOFT : m.RECESSED, on ? m.ACCENT : m.SUB, on ? m.ACCENT : 0, 12, 11, 7, v -> {
                    selMins[0] = dm;
                    refreshConflict[0].run();
                });
                db.setTextSize(12f * m.fontScale);
                db.setFontFeatureSettings("tnum");
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
                dlp.rightMargin = m.dp(7);
                db.setLayoutParams(dlp);
            }

            // Refresh time slot presets
            slotRow.removeAllViews();
            long todayEveMs = ScheduleConflict.dayTimeMs(Store.todayDate(), 20 * 60);
            String eveLabel = todayEveMs > curNow ? "今晚 20:00" : "明晚 20:00";
            String customLabel = activePreset[0] == 5
                ? (dayTag + " " + hm.format(new Date(selStartMs[0])) + " ▾")
                : "自选时段 ▾";
            String[] slotNames = {"现在开始", "30 分钟后", "下一个空闲", eveLabel, "明早 09:00", customLabel};
            for (int i = 0; i < slotNames.length; i++) {
                final int idx = i;
                boolean on = activePreset[0] == i;
                Button sb = m.styledButton(slotRow, slotNames[i], on ? m.ACCENT_SOFT : m.RECESSED, on ? m.ACCENT : m.SUB, on ? m.ACCENT : 0, 12, 11, 7, v -> {
                    long cur = System.currentTimeMillis();
                    if (idx == 0) {
                        activePreset[0] = 0;
                        selStartMs[0] = cur; refreshConflict[0].run();
                    } else if (idx == 1) {
                        activePreset[0] = 1; selStartMs[0] = cur + 30L * 60000L;
                        refreshConflict[0].run();
                    } else if (idx == 2) {
                        long free = ScheduleConflict.findNextFreeSlot(m, cur, selMins[0], null, null);
                        if (free <= 0L) { m.note(ScheduleConflict.NO_SLOT); return; }
                        activePreset[0] = 2;
                        selStartMs[0] = free;
                        refreshConflict[0].run();
                    } else if (idx == 3) {
                        activePreset[0] = 3;
                        long eve = ScheduleConflict.dayTimeMs(Store.todayDate(), 20 * 60);
                        selStartMs[0] = eve > cur ? eve : ScheduleConflict.dayTimeMs(Store.shiftDate(Store.todayDate(), 1), 20 * 60);
                        refreshConflict[0].run();
                    } else if (idx == 4) {
                        activePreset[0] = 4;
                        selStartMs[0] = ScheduleConflict.dayTimeMs(Store.shiftDate(Store.todayDate(), 1), 9 * 60);
                        refreshConflict[0].run();
                    } else {
                        Calendar cal = Calendar.getInstance();
                        cal.setTimeInMillis(selStartMs[0]);
                        DatePickerDialog dpd = new DatePickerDialog(m, (dpv, y, mo, day) -> {
                            new TimePickerDialog(m, (tpv, hh, mm) -> {
                                Calendar pick = Calendar.getInstance();
                                pick.set(y, mo, day, hh, mm, 0);
                                pick.set(Calendar.MILLISECOND, 0);
                                long pickedMs = pick.getTimeInMillis();
                                long nowPick = System.currentTimeMillis();
                                if (pickedMs < nowPick) {
                                    pickedMs = nowPick;
                                    m.note("所选时间已过，已自动调整为现在开始");
                                }
                                activePreset[0] = 5;
                                selStartMs[0] = pickedMs;
                                refreshConflict[0].run();
                            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show();
                        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
                        dpd.getDatePicker().setMinDate(ScheduleConflict.dayStartMs(Store.todayDate()));
                        dpd.show();
                    }
                });
                sb.setTextSize(12f * m.fontScale);
                sb.setFontFeatureSettings("tnum");
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
                slp.rightMargin = m.dp(7);
                sb.setLayoutParams(slp);
            }

            // Run live automatic schedule conflict detection
            conflictBox.removeAllViews();
            ScheduleConflict.Report rep = ScheduleConflict.check(m, selStartMs[0], endMs, null, null);
            PlanCenter.renderConflictBanner(m, conflictBox, rep, freeStartMs -> {
                activePreset[0] = 2;
                selStartMs[0] = freeStartMs;
                refreshConflict[0].run();
            });

            int rip = m.th.dark ? 0x22FFFFFF : 0x1A000000;
            conflictShown[0] = rep.hasConflicts();
            if (rep.hasConflicts()) {
                btnClaim.setText("仍按此时段领取");
                btnClaim.setBackground(m.ripple(m.AMBER_BG, 0, 15, rip));
                btnClaim.setTextColor(m.AMBER_INK);
            } else {
                btnClaim.setText("✓ 确认领取到计划");
                btnClaim.setBackground(m.ripple(m.ACCENT, 0, 15, rip));
                btnClaim.setTextColor(m.ON_ACCENT);
            }
        };

        btnClaim.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            long nowClaim = System.currentTimeMillis();
            long finalStart = activePreset[0] == 0 ? nowClaim : selStartMs[0];
            if (finalStart < nowClaim) {
                activePreset[0] = 0;
                refreshConflict[0].run();
                m.note("所选时间已过，请重新确认时段"); return;
            }
            if (!conflictShown[0] && ScheduleConflict.check(m, finalStart,
                    finalStart + selMins[0] * 60000L, null, null).hasConflicts()) {
                refreshConflict[0].run();
                m.note("出现新的时间冲突，请确认安排"); return;
            }
            if (holder[0] != null) holder[0].dismiss();
            m.claimPoolItem(poolItem, "", finalStart, selMins[0], enableRem[0], addDailyBlock[0], customNote[0], true);
        });

        refreshConflict[0].run();
        AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, false, false);
        holder[0] = d;
        m.trackDialog(d);
        d.show();
    }

    /** Long-Press Quick Action Sheet on Scenic Todo Cards (26dp Frosted Glass Bottom Sheet) */
    static void showCardQuickActions(Main m, JSONObject t, int sceneIdx) {
        if (m.isFinishing() || m.isDestroyed()) return;
        Map<String, Runnable> actions = new LinkedHashMap<>();
        actions.put("开始专注", () -> m.launchFocus(t, sceneIdx));
        actions.put("安排日期", () -> DayPlan.pick(m, t));
        if (t.optBoolean("hasDeadline", true) && t.optLong("end") > 0) {
            actions.put("顺延截止时间", () -> {
                AlertDialog sub = CraftViews.createGlassMenu(m, m.th, m.liquidGlass, "顺延截止时间",
                    new String[]{"顺延 15 分钟", "顺延 30 分钟"}, -1, i -> m.snoozeTask(t, i == 0 ? 15 : 30, false));
                m.trackDialog(sub);
                sub.show();
            });
        }
        actions.put("调整顺序", () -> {
            AlertDialog sub = CraftViews.createGlassMenu(m, m.th, m.liquidGlass, "调整顺序",
                new String[]{"移到第一项", "上移一条", "下移一条"}, -1,
                i -> m.moveTaskOrder(t, i == 0 ? -Integer.MAX_VALUE : i == 1 ? -1 : 1));
            m.trackDialog(sub);
            sub.show();
        });
        actions.put("编辑任务", () -> m.editTask(t));
        actions.put("补录专注", () -> showQuickLogFocusDialog(m, t));
        actions.put("选择画卷", () -> pickScene(m, sceneIdx, selected -> saveScene(m, t, selected)));
        actions.put("标记完成", () -> m.toggleTaskDone(t));
        actions.put("删除任务", () -> m.confirmDelete(t));
        String[] labels = actions.keySet().toArray(new String[0]);
        AlertDialog d = CraftViews.createGlassMenu(m, m.th, m.liquidGlass, t.optString("title"),
            labels, -1, i -> actions.get(labels[i]).run());
        m.trackDialog(d);
        d.show();
    }

    /** Manual quick check-in for offline focus/habit minutes (26dp Frosted Glass Menu) */
    static void showQuickLogFocusDialog(Main m, JSONObject t) {
        if (m.isFinishing() || m.isDestroyed()) return;
        String[] labels = {"10 分钟", "15 分钟", "25 分钟（经典番茄）", "35 分钟", "45 分钟", "60 分钟"};
        int[] mins = {10, 15, 25, 35, 45, 60};
        AlertDialog d = CraftViews.createGlassMenu(m, m.th, m.liquidGlass, "补录专注时长 · " + t.optString("title"), labels, -1, which -> {
            int mv = mins[which];
            long endMs = System.currentTimeMillis();
            long startMs = endMs - mv * 60000L;
            if (Store.recordFocusSession(m, t.optString("id"), t.optString("title"), t.optString("topic", "专注"), startMs, endMs, mv * 60, "") == null) {
                m.note("未能保存专注记录，请检查存储空间");
                return;
            }
            GrowWidget.refreshAll(m);
            m.note("已补录 " + mv + " 分钟，热力图与统计已更新");
            m.home();
        });
        m.trackDialog(d);
        d.show();
    }

    static TextView miniScenicChip(Main m, String txt, View.OnClickListener click) {
        TextView tv = new TextView(m);
        tv.setText(txt);
        tv.setTextSize(11.5f);
        tv.setTextColor(Color.WHITE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x33FFFFFF);
        bg.setCornerRadius(m.dp(12));
        tv.setBackground(bg);
        tv.setPadding(m.dp(10), m.dp(5), m.dp(10), m.dp(5));
        tv.setMinHeight(m.dp(44));
        tv.setGravity(Gravity.CENTER);
        tv.setOnClickListener(click);
        return tv;
    }

    static void addBigMetric(Main m, LinearLayout row, String val, String label) {
        LinearLayout col = new LinearLayout(m);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView tv = m.text(col, val, 19, m.ACCENT, true);
        tv.setFontFeatureSettings("tnum");
        m.text(col, label, 11.5f, m.MUTED, false);
    }

    static void addSmallMetric(Main m, LinearLayout row, String label, String val) {
        LinearLayout col = new LinearLayout(m);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        m.text(col, label, 11.5f, m.MUTED, false);
        TextView tv = m.text(col, val, 17, m.ACCENT, true);
        tv.setFontFeatureSettings("tnum");
        tv.setPadding(0, m.dp(4), 0, 0);
    }

    static void addKeyValRow(Main m, LinearLayout parent, String k, String v) {
        LinearLayout row = new LinearLayout(m);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, m.dp(5), 0, m.dp(5));
        parent.addView(row);
        TextView tk = m.text(row, k, 13, m.SUB, false);
        tk.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView tv = m.text(row, v, 13, m.INK, true);
        tv.setFontFeatureSettings("tnum");
    }

    // ---- Tab 1: 待办集 & 灵感待领池 (Video 00:06-00:08) ----
    static void renderSetsTab(Main m) {
        LinearLayout top = new LinearLayout(m);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        m.page.addView(top, m.vParams(2, 12));

        TextView h1 = m.text(top, "待办集", 24, m.INK, true);
        h1.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        String topBtnTxt = m.setsSubTab == 0 ? "＋ 新建待办集" : (m.setsSubTab == 1 ? "＋ 新增微行动" : "＋ 新建规划");
        Button addBtn = m.styledButton(top, topBtnTxt,
            m.ACCENT_SOFT, m.ACCENT, 0, 14, 12, 7,
            v -> {
                if (m.setsSubTab == 0) showAddSetDialog(m);
                else if (m.setsSubTab == 1) m.showAddPoolDialog();
                else PlanCenter.showGoalEditor(m, null, () -> m.home());
            });
        addBtn.setTextSize(12);

        // Segmented pill switch: 我的待办集 | 灵感待领池 | 规划蓝图
        LinearLayout seg = new LinearLayout(m);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 14));
        seg.setPadding(m.dp(4), m.dp(4), m.dp(4), m.dp(4));
        m.page.addView(seg, m.vParams(0, 14));

        String[] segNames = {"我的待办集", "灵感待领池", "规划蓝图"};
        for (int i = 0; i < segNames.length; i++) {
            final int idx = i;
            boolean on = m.setsSubTab == idx;
            Button sb = m.styledButton(seg, segNames[i], on ? m.ACCENT : Color.TRANSPARENT, on ? m.ON_ACCENT : m.SUB, 0, 11, 8, 8, v -> {
                m.setsSubTab = idx;
                m.home();
            });
            sb.setTextSize(12.5f);
            sb.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        if (m.setsSubTab == 0) {
            ArrayList<JSONObject> sets = Store.loadSets(m);
            ArrayList<JSONObject> allTasks = m.loadAllTasks();
            if (sets.isEmpty()) {
                LinearLayout empty = new LinearLayout(m);
                empty.setOrientation(LinearLayout.VERTICAL);
                empty.setGravity(Gravity.CENTER_HORIZONTAL);
                empty.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
                empty.setPadding(m.dp(20), m.dp(32), m.dp(20), m.dp(26));
                m.page.addView(empty, m.vParams(4, 12));
                m.text(empty, "当前没有待办集", 15.5f, m.INK, true).setGravity(Gravity.CENTER);
                TextView es = m.text(empty, "用待办集把相关任务归类（例如：考试备考、读书计划、健康习惯），点右上角 ＋ 创建一个。", 12.5f, m.MUTED, false);
                es.setGravity(Gravity.CENTER);
                es.setPadding(0, m.dp(6), 0, m.dp(14));
                empty.setOnClickListener(v -> showAddSetDialog(m));
                m.styledButton(empty, "＋ 添加待办集", m.ACCENT, m.ON_ACCENT, 0, 14, 18, 9, v -> showAddSetDialog(m));
            } else {
                for (JSONObject s : sets) {
                    String sid = s.optString("id");
                    int color = s.optInt("color", Themes.SET_COLORS[1]);
                    int count = 0, done = 0;
                    JSONObject next = null;
                    for (JSONObject t : allTasks) {
                        if (!sid.equals(t.optString("setId"))) continue;
                        count++;
                        if (t.optBoolean("done")) done++;
                        else if (next == null) next = t;
                    }
                    LinearLayout card = TabAnalytics.frostedCard(m);
                    LinearLayout head = new LinearLayout(m);
                    head.setGravity(Gravity.CENTER_VERTICAL);
                    card.addView(head, m.vParams(0, 6));
                    TextView badge = m.text(head, String.valueOf(count), 13.5f, Color.WHITE, true);
                    badge.setGravity(Gravity.CENTER);
                    badge.setFontFeatureSettings("tnum");
                    badge.setBackground(m.round(color, 0, 11));
                    LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(m.dp(34), m.dp(34));
                    bLp.setMargins(0, 0, m.dp(11), 0);
                    badge.setLayoutParams(bLp);
                    TextView label = m.text(head, s.optString("name"), 17.5f, m.INK, true);
                    label.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
                    label.setMaxLines(2);
                    label.setEllipsize(TextUtils.TruncateAt.END);
                    m.text(head, done + " / " + count + " 已完成", 12, m.SUB, true);
                    Button manage = m.styledButton(head, "管理", Color.TRANSPARENT, m.ACCENT, 0, 12, 10, 10, v -> manageSet(m, s));
                    manage.setContentDescription("管理待办集 " + s.optString("name"));
                    ProgressBar bar = new ProgressBar(m, null, android.R.attr.progressBarStyleHorizontal);
                    bar.setMax(Math.max(1, count));
                    bar.setProgress(done);
                    bar.setProgressTintList(android.content.res.ColorStateList.valueOf(color));
                    bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(m.RECESSED));
                    bar.setContentDescription("完成进度 " + done + "/" + count);
                    card.addView(bar, new LinearLayout.LayoutParams(-1, m.dp(9)));
                    String summary = next != null ? "下一项   " + next.optString("title")
                        : count > 0 ? "✓  这一组全部完成" : "还没有任务，可以新建或从待办中选择";
                    TextView line = m.text(card, summary, 13, m.SUB, false);
                    line.setPadding(0, m.dp(9), 0, m.dp(12));
                    line.setSingleLine(true);
                    line.setEllipsize(TextUtils.TruncateAt.END);
                    card.setOnClickListener(v -> openSet(m, sid));
                    card.setOnLongClickListener(v -> { manageSet(m, s); return true; });
                    LinearLayout actions = new LinearLayout(m);
                    card.addView(actions);
                    Button add = m.styledButton(actions, "＋ 新建任务", m.ACCENT, m.ON_ACCENT, 0, 12, 8, 11,
                        v -> { openSet(m, sid); m.editTask(null); });
                    LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(0, -2, 1f);
                    addLp.setMargins(0, 0, m.dp(8), 0);
                    add.setLayoutParams(addLp);
                    m.styledButton(actions, "选择已有任务", m.ACCENT_SOFT, m.ACCENT, 0, 12, 8, 11,
                        v -> chooseMembers(m, s)).setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
                }
            }
        } else if (m.setsSubTab == 1) {
            // Curated Claiming Pool — Tap any card directly opens Task Detail + Automatic Conflict Check
            TextView tip = m.text(m.page, "轻点任意待领任务直达详情页，自动核对目标时段是否有其他安排，再从容决定领取或暂留。", 12.5f, m.SUB, false);
            tip.setBackground(m.round(m.RECESSED, 0, 14));
            tip.setPadding(m.dp(14), m.dp(10), m.dp(14), m.dp(10));
            tip.setLayoutParams(m.vParams(0, 12));

            ArrayList<JSONObject> pool = Store.loadPool(m);
            ArrayList<JSONObject> allTasksNow = m.loadAllTasks();
            for (final JSONObject p : pool) {
                LinearLayout card = new LinearLayout(m);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
                card.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
                CraftViews.applyTintedShadow(card, m.th, 2);
                CraftViews.attachPressScale(card);
                card.setOnClickListener(v -> showPoolTaskDetailModal(m, p));
                m.page.addView(card, m.vParams(0, 10));

                LinearLayout metaRow = new LinearLayout(m);
                metaRow.setGravity(Gravity.CENTER_VERTICAL);
                TextView pMeta = m.text(metaRow, "#" + p.optString("topic", "行动") + " · 约 " + ScheduleConflict.safeDurationMins(p, "mins", 25) + " 分钟", 11.5f, m.ACCENT, true);
                pMeta.setFontFeatureSettings("tnum");
                pMeta.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (findTodayClaimedTask(m, allTasksNow, p.optString("id", ""), p.optString("title", "")) != null) {
                    TextView claimedTag = m.text(metaRow, "今日已领", 11f, m.ACCENT, true);
                    claimedTag.setBackground(m.round(m.ACCENT_SOFT, 0, 9));
                    claimedTag.setPadding(m.dp(8), m.dp(3), m.dp(8), m.dp(3));
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
                    clp.rightMargin = m.dp(8);
                    claimedTag.setLayoutParams(clp);
                }
                m.text(metaRow, "查看与领取 ›", 11.5f, m.MUTED, false);
                card.addView(metaRow);

                m.text(card, p.optString("title"), 16f, m.INK, true).setPadding(0, m.dp(6), 0, m.dp(3));
                String hint = p.optString("hint");
                if (!hint.isEmpty()) m.text(card, hint, 12.5f, m.SUB, false);
            }
        } else {
            PlanCenter.renderInlineTab(m, m.page);
        }
    }

    private static void openSet(Main m, String id) {
        m.filterSetId = id;
        m.todoFilter = 0;
        m.justCompleted = null;
        m.tab = 0;
        m.home();
    }

    private static void manageSet(Main m, JSONObject group) {
        String id = group.optString("id");
        AlertDialog menu = CraftViews.createGlassMenu(m, m.th, m.liquidGlass, group.optString("name"),
            new String[]{"打开全部任务", "修改名称和颜色", "删除待办集"}, -1, which -> {
                if (which == 0) openSet(m, id);
                else if (which == 1) editSet(m, group);
                else {
                    AlertDialog confirm = CraftViews.createGlassMenu(m, m.th, m.liquidGlass,
                        "保留所有任务、专注记录和提醒，删除这个待办集？", new String[]{"删除待办集", "取消"}, -1, w -> {
                            if (w != 0) return;
                            if (!Store.deleteSet(m, id)) { m.note("未能删除，请重试"); return; }
                            if (id.equals(m.filterSetId)) m.filterSetId = "";
                            m.home();
                        });
                    m.trackDialog(confirm);
                    confirm.show();
                }
            });
        m.trackDialog(menu);
        menu.show();
    }

    private static void chooseMembers(Main m, JSONObject group) {
        String id = group.optString("id");
        ArrayList<JSONObject> tasks = m.loadAllTasks();
        if (tasks.isEmpty()) { m.note("还没有任务，请先新建"); return; }
        HashMap<String, String> groups = new HashMap<>();
        for (JSONObject set : Store.loadSets(m)) groups.put(set.optString("id"), set.optString("name"));
        String[] labels = new String[tasks.size()];
        boolean[] checked = new boolean[tasks.size()];
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.get(i);
            String owner = task.optString("setId");
            checked[i] = id.equals(owner);
            labels[i] = (task.optBoolean("done") ? "✓ " : "") + task.optString("title")
                + (task.optBoolean("hasDeadline") ? " · " + Main.shortTime(task.optLong("end")) : "")
                + (!checked[i] && groups.containsKey(owner) ? "（从「" + groups.get(owner) + "」移入）" : "");
        }
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(16), m.dp(10), m.dp(16), m.dp(14));
        m.text(box, "选择任务 · " + group.optString("name"), 17, m.INK, true);
        ScrollView scroller = new ScrollView(m);
        LinearLayout list = new LinearLayout(m);
        list.setOrientation(LinearLayout.VERTICAL);
        scroller.addView(list);
        box.addView(scroller, new LinearLayout.LayoutParams(-1, Math.min(m.dp(360), m.getResources().getDisplayMetrics().heightPixels / 2)));
        for (int i = 0; i < tasks.size(); i++) {
            final int idx = i;
            CheckBox item = new CheckBox(m);
            item.setText(labels[i]);
            item.setTextColor(m.INK);
            item.setChecked(checked[i]);
            item.setButtonTintList(android.content.res.ColorStateList.valueOf(m.ACCENT));
            item.setMinimumHeight(m.dp(48));
            item.setOnCheckedChangeListener((v, value) -> checked[idx] = value);
            list.addView(item, m.vParams(3, 3));
        }
        AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, box, true, true);
        m.styledButton(box, "保存归类", m.ACCENT, m.ON_ACCENT, 0, 12, 10, 12, v -> {
            try {
                android.content.SharedPreferences db = Alarms.db(m);
                android.content.SharedPreferences.Editor edit = db.edit();
                for (int i = 0; i < tasks.size(); i++) {
                    JSONObject before = tasks.get(i);
                    if (id.equals(before.optString("setId")) == checked[i]) continue;
                    String tid = before.getString("id");
                    if (!db.contains(tid)) continue;
                    JSONObject current = new JSONObject(db.getString(tid, "{}"));
                    current.put("setId", checked[i] ? id : "");
                    edit.putString(tid, current.toString());
                }
                if (!edit.commit()) { m.note("保存失败，请检查存储空间"); return; }
                d.dismiss();
                m.home();
            } catch (JSONException err) { m.note("任务数据无法读取"); }
        }).setLayoutParams(m.vParams(8, 0));
        m.trackDialog(d);
        d.show();
    }

    static void showAddSetDialog(Main m) { editSet(m, null); }

    static void editSet(Main m, JSONObject old) {
        if (m.isFinishing() || m.isDestroyed()) return;
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(16));
        m.text(box, old == null ? "新建待办集" : "修改待办集", 17, m.INK, true).setPadding(0, 0, 0, m.dp(10));

        EditText et = new EditText(m);
        et.setSingleLine(true);
        if (old != null) et.setText(old.optString("name"));
        et.setHint("请输入待办集名称（如：读书、考研、日常习惯）");
        et.setTextColor(m.INK);
        et.setHintTextColor(m.MUTED);
        et.setBackground(m.round(m.RECESSED, m.HAIRLINE, 12));
        et.setPadding(m.dp(12), m.dp(11), m.dp(12), m.dp(11));
        box.addView(et, m.vParams(0, 14));

        final int[] picked = {old == null ? Themes.SET_COLORS[1] : old.optInt("color", Themes.SET_COLORS[1])};
        final View[] dots = new View[Themes.SET_COLORS.length];
        Runnable syncDots = () -> {
            for (int i = 0; i < Themes.SET_COLORS.length; i++) {
                boolean on = Themes.SET_COLORS[i] == picked[0];
                dots[i].setBackground(m.round(Themes.SET_COLORS[i], on ? m.INK : 0, 16));
            }
        };

        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(m);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER);
            box.addView(row, m.vParams(0, 10));
            for (int c = 0; c < 5; c++) {
                final int idx = r * 5 + c;
                View dot = new View(m);
                dot.setOnClickListener(v -> { picked[0] = Themes.SET_COLORS[idx]; syncDots.run(); });
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(m.dp(32), m.dp(32));
                dlp.setMargins(m.dp(8), 0, m.dp(8), 0);
                row.addView(dot, dlp);
                dots[idx] = dot;
            }
        }
        syncDots.run();

        final AlertDialog[] holder = new AlertDialog[1];
        LinearLayout foot = new LinearLayout(m);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(foot, m.vParams(8, 2));
        Button cBtn = m.styledButton(foot, "取消", m.RECESSED, m.SUB, 0, 14, 16, 10, v -> { if (holder[0] != null) holder[0].dismiss(); });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.setMargins(0, 0, m.dp(10), 0);
        cBtn.setLayoutParams(cLp);
        Button okBtn = m.styledButton(foot, old == null ? "确定创建" : "保存修改", m.ACCENT, m.ON_ACCENT, 0, 14, 16, 10, v -> {
            String name = et.getText().toString().trim();
            if (name.isEmpty()) { m.note("请输入待办集名称"); return; }
            try {
                JSONObject item = new JSONObject()
                    .put("id", old == null ? "set_" + UUID.randomUUID().toString().substring(0, 8) : old.getString("id"))
                    .put("name", name)
                    .put("color", picked[0])
                    .put("createdAt", old == null ? System.currentTimeMillis() : old.optLong("createdAt"));
                if (!Store.saveSet(m, item)) { m.note("保存失败"); return; }
                if (holder[0] != null) holder[0].dismiss();
                m.note(old == null ? "已创建待办集「" + name + "」" : "已更新待办集");
                m.home();
            } catch (Exception error) { m.note("保存失败"); }
        });
        okBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, box, true, true);
        holder[0] = d;
        m.trackDialog(d);
        d.show();
    }

    static void addQuickTile(Main m, LinearLayout row, int color, String glyph, String label, View.OnClickListener click) {
        LinearLayout col = new LinearLayout(m);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(m.dp(4), m.dp(6), m.dp(4), m.dp(6));
        col.setOnClickListener(click);
        CraftViews.attachPressScale(col);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CraftViews.SquircleIconView ic = new CraftViews.SquircleIconView(m, color, glyph);
        col.addView(ic, new LinearLayout.LayoutParams(m.dp(40), m.dp(40)));
        TextView tv = m.text(col, label, 12, m.INK, false);
        tv.setPadding(0, m.dp(6), 0, 0);
    }

    /** Video 00:13-00:18 Future Countdowns Modal (未来倒计时) */
    static void showCountdownsDialog(Main m) {
        if (m.isFinishing() || m.isDestroyed()) return;
        ScrollView sv = new ScrollView(m);
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(18), m.dp(10), m.dp(18), m.dp(16));
        sv.addView(box);
        m.text(box, "未来倒计时", 17, m.INK, true).setPadding(m.dp(2), 0, 0, m.dp(10));

        final AlertDialog[] holder = new AlertDialog[1];
        ArrayList<JSONObject> list = Store.loadCountdowns(m);
        if (list.isEmpty()) {
            m.text(box, "这里适合放置长期的目标、考试或重要日子，朝着目标一步步前进。", 13, m.MUTED, false)
                .setPadding(m.dp(4), m.dp(10), m.dp(4), m.dp(14));
        } else {
            long now = System.currentTimeMillis();
            for (int i = 0; i < list.size(); i++) {
                JSONObject item = list.get(i);
                long diffDays = (item.optLong("targetMs", now) - now + 86399999L) / 86400000L;
                LinearLayout card = new LinearLayout(m);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setBackground(contrastScene(m, Themes.sceneAt(i + 2), 14));
                card.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
                box.addView(card, m.vParams(0, 10));

                LinearLayout left = new LinearLayout(m);
                left.setOrientation(LinearLayout.VERTICAL);
                card.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                m.text(left, item.optString("title"), 16, Color.WHITE, true);
                String note = item.optString("note");
                m.text(left, item.optString("targetDate") + (note.isEmpty() ? "" : (" · " + note)), 11.5f, 0xE6FFFFFF, false)
                    .setPadding(0, m.dp(4), 0, 0);

                LinearLayout right = new LinearLayout(m);
                right.setOrientation(LinearLayout.VERTICAL);
                right.setGravity(Gravity.END);
                card.addView(right);
                TextView days = m.text(right, diffDays >= 0 ? (diffDays + " 天") : ("已过 " + (-diffDays) + " 天"), 18, Color.WHITE, true);
                days.setFontFeatureSettings("tnum");
                TextView del = m.text(right, "删除", 11, 0xCCFFFFFF, false);
                del.setPadding(0, m.dp(4), 0, 0);
                del.setOnClickListener(v -> {
                    Store.deleteCountdown(m, item.optString("id"));
                    if (holder[0] != null) holder[0].dismiss();
                    m.home();
                    showCountdownsDialog(m);
                });
            }
        }

        Button addCdBtn = m.styledButton(box, "＋ 添加未来倒计时", m.ACCENT, m.ON_ACCENT, 0, 14, 16, 11, v -> {
            if (holder[0] != null) holder[0].dismiss();
            showAddCountdownDialog(m);
        });
        addCdBtn.setLayoutParams(m.vParams(6, 2));

        AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, true, true);
        holder[0] = d;
        m.trackDialog(d);
        d.show();
    }

    static void showAddCountdownDialog(Main m) {
        if (m.isFinishing() || m.isDestroyed()) return;
        ScrollView sv = new ScrollView(m);
        LinearLayout form = new LinearLayout(m);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(16));
        sv.addView(form);
        m.text(form, "添加未来倒计时", 16.5f, m.INK, true).setPadding(0, 0, 0, m.dp(10));

        EditText etName = new EditText(m);
        etName.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        etName.setMaxLines(3);
        etName.setHorizontallyScrolling(false);
        etName.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        etName.setHint("名称，如「重要考试」「项目上线」");
        etName.setTextColor(m.INK); etName.setHintTextColor(m.MUTED);
        etName.setBackground(m.round(m.RECESSED, m.HAIRLINE, 12));
        etName.setPadding(m.dp(12), m.dp(11), m.dp(12), m.dp(11));
        form.addView(etName, m.vParams(0, 10));

        final String[] cdNoteHolder = {""};
        TextView noteBtn = new TextView(m);
        noteBtn.setTextSize(13.5f * m.fontScale);
        noteBtn.setBackground(m.round(m.RECESSED, m.HAIRLINE, 12));
        noteBtn.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
        Runnable syncCdNote = () -> {
            String nv = cdNoteHolder[0].trim();
            noteBtn.setText(nv.isEmpty() ? "⤢ 写一句给未来自己的备注（全屏纸页，可选） ›" : nv);
            noteBtn.setTextColor(nv.isEmpty() ? m.MUTED : m.INK);
        };
        syncCdNote.run();
        noteBtn.setOnClickListener(v -> {
            SpaciousWriter.Config cfg = new SpaciousWriter.Config();
            cfg.headerLabel = "未来倒计时备注";
            cfg.saveLabel = "完成编辑";
            cfg.initialBody = cdNoteHolder[0];
            cfg.bodyHint = "写下这个日子对你的意义、阶段目标或一句鼓励…";
            cfg.draftKey = "new_countdown_note";
            SpaciousWriter.open(m, m.th, m.fontScale, cfg, (tOut, bOut) -> {
                cdNoteHolder[0] = bOut;
                syncCdNote.run();
            }, null);
        });
        form.addView(noteBtn, m.vParams(0, 12));

        final Calendar target = Calendar.getInstance();
        target.add(Calendar.DAY_OF_MONTH, 30);
        target.set(Calendar.HOUR_OF_DAY, 23); target.set(Calendar.MINUTE, 59); target.set(Calendar.SECOND, 0);

        Button dateBtn = m.styledButton(form, "目标日期：" + Store.dateOf(target.getTimeInMillis()) + "  ›", m.ACCENT_SOFT, m.ACCENT, 0, 12, 12, 10, null);
        dateBtn.setFontFeatureSettings("tnum");
        dateBtn.setOnClickListener(v -> new DatePickerDialog(m, (p, y, mo, dy) -> {
            target.set(y, mo, dy);
            dateBtn.setText("目标日期：" + Store.dateOf(target.getTimeInMillis()) + "  ›");
        }, target.get(Calendar.YEAR), target.get(Calendar.MONTH), target.get(Calendar.DAY_OF_MONTH)).show());

        final AlertDialog[] holder = new AlertDialog[1];
        Button saveBtn = m.styledButton(form, "确认添加", m.ACCENT, m.ON_ACCENT, 0, 14, 16, 11, v -> {
            String name = etName.getText().toString().trim();
            if (name.isEmpty()) { m.note("请输入倒计时名称"); return; }
            try {
                JSONObject item = new JSONObject()
                    .put("id", "cd_" + UUID.randomUUID().toString().substring(0, 8))
                    .put("title", name)
                    .put("note", cdNoteHolder[0].trim())
                    .put("targetDate", Store.dateOf(target.getTimeInMillis()))
                    .put("targetMs", target.getTimeInMillis())
                    .put("createdAt", System.currentTimeMillis());
                Store.saveCountdown(m, item);
                if (holder[0] != null) holder[0].dismiss();
                m.note("已添加未来倒计时");
                m.home();
            } catch (Exception ignored) {}
        });
        saveBtn.setLayoutParams(m.vParams(14, 2));

        AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, true, true);
        holder[0] = d;
        m.trackDialog(d);
        d.show();
    }

    static void showPermissionSheet(Main m) {
        if (m.isFinishing() || m.isDestroyed()) return;
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(16));
        m.text(box, "准点提醒必开权限", 16.5f, m.INK, true).setPadding(0, 0, 0, m.dp(12));
        boolean notify = m.notifyOn(), exact = Alarms.exact(m);
        m.text(box, notify ? "✓ 系统通知权限已开启" : "● 系统通知权限未开启（提醒将无法显示）", 13.5f, notify ? m.ACCENT : m.URGENT, true)
            .setPadding(0, 0, 0, m.dp(8));
        if (!notify) m.styledButton(box, "立即开启通知", m.URGENT, m.ON_ACCENT, 0, 12, 14, 10, v -> m.askNotify()).setLayoutParams(m.vParams(0, 12));
        m.text(box, exact ? "✓ 精确闹钟权限已允许" : "● 精确闹钟权限未允许（省电时可能延迟）", 13.5f, exact ? m.ACCENT : m.AMBER_INK, true)
            .setPadding(0, 0, 0, m.dp(8));
        if (!exact) m.styledButton(box, "允许精确闹钟", m.AMBER_INK, m.ON_ACCENT, 0, 12, 14, 10, v -> m.openExactSettings()).setLayoutParams(m.vParams(0, 8));

        AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, box, true, true);
        m.trackDialog(d);
        d.show();
    }
}
