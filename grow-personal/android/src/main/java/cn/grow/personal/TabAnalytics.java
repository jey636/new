package cn.grow.personal;

import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TabAnalytics {
    // A small, non-interactive landscape stamp. All coordinates share a 72 x 56 design grid.
    static final class Stamp extends View {
        private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final int base, ink, sky, light;
        private final boolean lake;

        Stamp(Main m, boolean lake) {
            super(m);
            this.lake = lake;
            base = m.ELEVATED;
            ink = m.ACCENT;
            sky = m.ACCENT_SOFT;
            light = CraftViews.blend(m.AMBER_INK, 0xFFFFBE54, .7f);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth() / 72f, getHeight() / 56f);
            brush.setColor(sky);
            c.drawRect(0, 0, 72, 56, brush);
            c.save();
            c.clipRect(4, 4, 68, 52);
            brush.setColor(light);
            c.drawCircle(lake ? 23 : 48, 18, 9, brush);
            brush.setColor(CraftViews.blend(ink, sky, .62f));
            path.reset();
            path.moveTo(2, 35);
            path.lineTo(22, 18);
            path.lineTo(35, 28);
            path.lineTo(48, 21);
            path.lineTo(70, 35);
            path.lineTo(70, 54);
            path.lineTo(2, 54);
            path.close();
            c.drawPath(path, brush);
            brush.setColor(CraftViews.blend(ink, sky, .26f));
            path.reset();
            path.moveTo(2, 25);
            path.cubicTo(20, 26, 36, 48, 70, 30);
            path.lineTo(70, 54);
            path.lineTo(2, 54);
            path.close();
            c.drawPath(path, brush);
            if (lake) {
                brush.setColor(sky);
                c.drawRect(0, 36, 72, 52, brush);
                brush.setColor(light);
                c.drawRoundRect(15, 38, 30, 40, 1, 1, brush);
                c.drawRoundRect(19, 42, 26, 43.5f, 1, 1, brush);
            }
            brush.setColor(ink);
            for (int i = 0; i < 3; i++) {
                float x = (lake ? 46 : 9) + i * 8, y = (i == 1 ? 15 : 26) + i;
                path.reset();
                path.moveTo(x, y);
                path.lineTo(x + 6, y + 17);
                path.lineTo(x + 3, y + 17);
                path.lineTo(x + 8, y + 25);
                path.lineTo(x - 8, y + 25);
                path.lineTo(x - 3, y + 17);
                path.lineTo(x - 6, y + 17);
                path.close();
                c.drawPath(path, brush);
                c.drawRect(x - 1, y + 24, x + 1, 52, brush);
            }
            c.drawOval(0, 46, 84, 64, brush);
            c.restore();
            brush.setColor(base);
            for (int x = 4; x < 72; x += 8) {
                c.drawCircle(x, 0, 2, brush);
                c.drawCircle(x, 56, 2, brush);
            }
            for (int y = 4; y < 56; y += 8) {
                c.drawCircle(0, y, 2, brush);
                c.drawCircle(72, y, 2, brush);
            }
            c.restore();
        }
    }

    static void stamp(Main m, LinearLayout row, boolean lake) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(m.dp(54), m.dp(42));
        lp.rightMargin = m.dp(12);
        row.addView(new Stamp(m, lake), lp);
    }


    // Focus follows the same filtered queue as the timer.
    private static void focusStart(Main m) {
        String day=Store.todayDate();
        ArrayList<JSONObject> tasks=TaskQueue.load(m,false);
        tasks.removeIf(t->!TaskQueue.matches(t,m.todoFilter,m.filterSetId,day));
        if(tasks.isEmpty()){
            LinearLayout empty=frostedCard(m);
            m.text(empty,"当前清单没有待专注的任务",16,m.INK,true);
            Button add=m.styledButton(empty,"新建待办",m.ACCENT,m.ON_ACCENT,0,14,8,12,v->{
                m.goToPage(0);
                m.captureTask();
            });
            add.setLayoutParams(m.vParams(10,0));
            add.setMinimumHeight(m.dp(48));
            empty.setOnClickListener(v->add.performClick());
            return;
        }
        int current=0;
        if(m.singleTaskMode())for(int i=0;i<tasks.size();i++)
            if(m.deckTaskId.equals(tasks.get(i).optString("id"))){current=i;break;}
        JSONObject task=tasks.get(current);
        JSONObject next=tasks.size()>1?tasks.get((current+1)%tasks.size()):null;
        int mins=Math.max(1,task.optInt("focusMins",Store.getDefaultFocusMins(m)));
        LinearLayout card=frostedCard(m);
        String end=Main.clockOnly(System.currentTimeMillis()+mins*60000L);
        m.text(card,"当前重点   ·   "+mins+" 分钟   ·   预计 "+end+" 结束",12,m.SUB,true);
        TextView title=m.text(card,task.optString("title"),20,m.INK,true);
        title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLayoutParams(m.vParams(6,6));
        LinearLayout actions=new LinearLayout(m);
        card.addView(actions,m.vParams(4,0));
        Button start=m.styledButton(actions,"开始专注",m.ACCENT,m.ON_ACCENT,0,14,8,12,
            v->m.launchFocus(task,task.optInt("scene")));
        Button log=m.styledButton(actions,"补录专注",m.RECESSED,m.INK,0,12,6,12,
            v->TabTodo.showQuickLogFocusDialog(m,task));
        start.setMinimumHeight(m.dp(48));start.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1.5f));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        lp.setMarginStart(m.dp(8));log.setMinimumHeight(m.dp(48));log.setLayoutParams(lp);
        card.setOnClickListener(v->start.performClick());
        if(next!=null){
            Button later=m.styledButton(card,"下一项   "+next.optString("title")+"   ›",0,m.ACCENT,0,10,2,10,
                v->m.launchFocus(next,next.optInt("scene")));
            later.setContentDescription("直接专注下一项 "+next.optString("title"));
            later.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            later.setMaxLines(2);later.setEllipsize(TextUtils.TruncateAt.END);
            later.setMinimumHeight(m.dp(46));later.setLayoutParams(m.vParams(4,0));
        }
    }

    static void renderFocusTab(Main m) {
        LinearLayout header=new LinearLayout(m);
        header.setGravity(Gravity.CENTER_VERTICAL);
        m.page.addView(header,m.vParams(2,12));
        m.text(header,"专注概览",22,m.INK,true).setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        m.styledButton(header,"自由专注",m.ACCENT_SOFT,m.ACCENT,0,12,12,10,v->m.launchQuickFocus())
            .setMinimumHeight(m.dp(48));
        focusStart(m);
        Store.GlobalStats today=Store.computeGlobalStats(m,0);
        LinearLayout totals=frostedCard(m);
        m.text(totals,"今日已专注   ·   "+today.todayCount+" 次",13,m.SUB,true);
        m.text(totals,Store.formatSeconds(today.todaySec),24,m.INK,true).setLayoutParams(m.vParams(4,6));
        if(today.todayCount>0){
            totals.setOnClickListener(v->showDetail(m,today,null));
            AssistPanel.button(m,totals,"查看今日明细  ›",()->showDetail(m,today,null));
        }
        AssistPanel.button(m,m.page,"查看专注统计和趋势  ›",()->m.goToPage(8));
    }

    static void renderStatsTab(Main m) {
        Store.GlobalStats g = Store.computeGlobalStats(m, m.statsRangeMode);

        LinearLayout top = new LinearLayout(m);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        m.page.addView(top, m.vParams(2, 12));
        TextView h1 = m.text(top, "专注统计", 22, m.INK, true);
        h1.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        m.styledButton(top, "自由专注", m.ACCENT_SOFT, m.ACCENT, 0, 12, 12, 10, v->m.launchQuickFocus()).setMinimumHeight(m.dp(44));
        Button calBtn = m.styledButton(top, "月历记录 ›", m.RECESSED, m.SUB, 0, 14, 12, 6, v -> {
            m.tab = 3;
            m.journalCalendar = true;
            m.journalSearch = false;
            m.journalSessions = true;
            m.calMonthOffset = 0;
            clearJournalFilters(m);
            m.home();
        });
        calBtn.setMinimumHeight(m.dp(44));
        calBtn.setTextSize(13 * m.fontScale);

        LinearLayout seg = frostedCard(m);
        seg.setBackground(m.round(m.RECESSED, m.HAIRLINE, 14));
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setPadding(m.dp(3), m.dp(3), m.dp(3), m.dp(3));
        LinearLayout report = new LinearLayout(m);
        report.setOrientation(LinearLayout.VERTICAL);
        m.page.addView(report, m.vParams(0, 0));
        String[] ranges = {"今天", "近 7 天", "近 30 天"};
        java.util.function.Consumer<Store.GlobalStats> render = data -> {
            for (int i = 0; i < seg.getChildCount(); i++) {
                Button b = (Button) seg.getChildAt(i);
                boolean on = i == m.statsRangeMode;
                b.setSelected(on);
                b.setTextColor(on ? m.INK : m.SUB);
                b.setBackground(m.ripple(on ? m.ELEVATED : Color.TRANSPARENT, on ? m.HAIRLINE : 0, 11, 0x16000000));
            }
            report.removeAllViews();
            renderReport(m, report, data, seg);
        };
        for (int i = 0; i < ranges.length; i++) {
            final int idx = i;
            Button b = m.styledButton(seg, ranges[i], Color.TRANSPARENT, m.SUB, 0, 14, 6, 12, v -> {
                if (m.statsRangeMode == idx) return;
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                m.statsRangeMode = idx;
                render.accept(Store.computeGlobalStats(m, idx));
            });
            b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        render.accept(g);
        // Card 5: 近 12 日专注趋势曲线 (Interactive Smooth Bezier Curve)
        LinearLayout c5 = frostedCard(m);
        LinearLayout c5h = new LinearLayout(m);
        c5h.setOrientation(LinearLayout.HORIZONTAL);
        c5h.setGravity(Gravity.CENTER_VERTICAL);
        c5.addView(c5h);
        TextView t5 = m.text(c5h, "近 12 日趋势", 16, m.INK, true);
        t5.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView curveHint = m.text(c5, "点按或横滑，查看每天的专注时长", 12.5f, m.MUTED, false);
        CraftViews.TrendCurveChartView curve = new CraftViews.TrendCurveChartView(m, g.last12DaySec, g.last12DayLabels, m.ACCENT, m.MUTED, m.HAIRLINE);
        curveHint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        curve.setOnPick(msg -> { curveHint.setText(msg); curveHint.setTextColor(m.ACCENT); });
        c5.addView(curve, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(174)));
    }

    private static void renderReport(Main m, LinearLayout report, Store.GlobalStats g, LinearLayout seg) {
        SwipeSurface hero = swipeCard(m, report);
        hero.gestures(null, null, direction -> {
            int range = m.statsRangeMode - direction;
            if (range < 0 || range > 2) return;
            seg.getChildAt(range).performClick();
        });
        int delta = g.rangeSec - g.previousSec;
        String comparison = g.rangeLength == 1 ? "比昨天" : "比前 " + g.rangeLength + " 天";
        String diff = delta == 0 ? "持平" : (delta > 0 ? "多 " : "少 ") + Store.formatSeconds(Math.abs(delta));
        hero.setBackground(m.round(m.ELEVATED, m.HAIRLINE, 18));
        LinearLayout lead = new LinearLayout(m);
        lead.setGravity(Gravity.CENTER_VERTICAL);
        hero.addView(lead, m.vParams(0, 8));
        LinearLayout headline = new LinearLayout(m);
        headline.setOrientation(LinearLayout.VERTICAL);
        lead.addView(headline, new LinearLayout.LayoutParams(0, -2, 1));
        m.text(headline, (g.rangeLength == 1 ? Store.todayDate() : g.rangeStart.substring(5) + " — " + Store.todayDate().substring(5))
                + "    ·    " + comparison + diff, 12, m.SUB, false);
        TextView metric = m.text(headline, Store.formatSeconds(g.rangeSec), g.rangeSec >= 3600 ? 24 : 28, m.INK, true);
        metric.setPadding(0, m.dp(3), 0, 0);
        metric.setFontFeatureSettings("tnum");
        m.text(hero, "专注 " + g.rangeSessions.size() + " 次   ·   投入 " + g.rangeDays + " 天   ·   连续 " + g.streakDays + " 天", 13, m.INK, true);
        if (g.rangeSec > 0) hero.setOnClickListener(v -> showDetail(m, g, null));
        LinearLayout heroActs = new LinearLayout(m);
        heroActs.setOrientation(LinearLayout.HORIZONTAL);
        hero.addView(heroActs, m.vParams(12, 0));
        {
            Button startBtn = m.styledButton(heroActs, g.rangeSec == 0 ? "开始一次专注" : "查看明细  ›", m.ACCENT, m.ON_ACCENT, 0, 12, 4, 9,
                v -> { if (g.rangeSec == 0) m.launchQuickFocus(); else showDetail(m, g, null); });
            startBtn.setMinimumHeight(m.dp(46));
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, -2, 1f);
            slp.rightMargin = m.dp(8);
            startBtn.setLayoutParams(slp);
            CraftViews.attachPressScale(startBtn);
        }
        Button reflBtn = m.styledButton(heroActs, "写今日复盘", m.ACCENT_SOFT, m.ACCENT, 0, 12, 4, 9,
            v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                openDailyReflection(m, Store.todayDate());
            });
        reflBtn.setMinimumHeight(m.dp(46));
        reflBtn.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        CraftViews.attachPressScale(reflBtn);
        LinearLayout c3 = frostedCard(m, report);
        m.text(c3, "时间花在哪里", 16, m.INK, true);
        LinearLayout donutRow = new LinearLayout(m);
        donutRow.setOrientation(LinearLayout.HORIZONTAL);
        donutRow.setGravity(Gravity.CENTER_VERTICAL);
        c3.addView(donutRow, m.vParams(2, 4));
        CraftViews.DonutChartView donut = new CraftViews.DonutChartView(m, g.distByTitle, m.RECESSED, m.INK, m.MUTED);
        int diameter = m.dp(m.getResources().getConfiguration().screenWidthDp < 400 ? 96 : 124);
        donutRow.addView(donut, new LinearLayout.LayoutParams(diameter, diameter));

        LinearLayout legend = new LinearLayout(m);
        legend.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams legLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        legLp.setMargins(m.dp(14), 0, 0, 0);
        donutRow.addView(legend, legLp);

        if (g.distByTitle.isEmpty()) {
            m.text(legend, "暂无专注数据\n点待办卡片的「开始」即可记录专注时长", 12, m.MUTED, false);
        } else {
            ArrayList<Map.Entry<String, Integer>> entries = new ArrayList<>(g.distByTitle.entrySet());
            Collections.sort(entries, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
            for (int i = 0; i < Math.min(4, entries.size()); i++) {
                Map.Entry<String, Integer> e = entries.get(i);
                LinearLayout lr = new LinearLayout(m);
                lr.setOrientation(LinearLayout.HORIZONTAL);
                lr.setGravity(Gravity.CENTER_VERTICAL);
                lr.setPadding(0, m.dp(6), 0, m.dp(6));
                lr.setMinimumHeight(m.dp(49));
                lr.setBackground(m.ripple(Color.TRANSPARENT, 0, 8, 0x16808080));
                lr.setOnClickListener(v -> showDetail(m, g, e.getKey()));
                legend.addView(lr);
                View dot = new View(m);
                dot.setBackground(m.round(Themes.SET_COLORS[(i + 1) % Themes.SET_COLORS.length], 0, 5));
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(m.dp(9), m.dp(9));
                dLp.setMargins(0, 0, m.dp(6), 0);
                lr.addView(dot, dLp);
                LinearLayout description = new LinearLayout(m);
                description.setOrientation(LinearLayout.VERTICAL);
                lr.addView(description, new LinearLayout.LayoutParams(0, -2, 1));
                TextView lt = m.text(description, e.getKey(), 13, m.INK, true);
                lt.setSingleLine(true);
                lt.setEllipsize(android.text.TextUtils.TruncateAt.END);
                double share = 100.0 * e.getValue() / Math.max(1, g.rangeSec);
                String pct = share < 1 ? "<1%" : share > 99 && share < 100 ? ">99%" : Math.round(share) + "%";
                TextView lv = m.text(description, Store.formatSeconds(e.getValue()) + "  ·  " + pct, 12, m.SUB, false);
                lv.setPadding(0, m.dp(2), 0, 0);
                lv.setFontFeatureSettings("tnum");
                m.text(lr, " ›", 16, m.ACCENT, true);
            }
        }

        if (g.rangeSec > 0) {
            donut.setContentDescription("查看专注明细");
            donut.setOnClickListener(v -> showDetail(m, g, null));
            if (g.distByTitle.size() > 4) m.styledButton(c3, "查看全部 " + g.rangeSessions.size() + " 次专注  ›",
                m.ACCENT_SOFT, m.ACCENT, 0, 12, 12, 10, v -> showDetail(m, g, null)).setLayoutParams(m.vParams(6, 0));
        }
        // Card 4: 专注时段分布 (Interactive Rounded Vertical Bar Chart)
        LinearLayout c4 = frostedCard(m, report);
        LinearLayout c4h = new LinearLayout(m);
        c4h.setOrientation(LinearLayout.HORIZONTAL);
        c4h.setGravity(Gravity.CENTER_VERTICAL);
        c4.addView(c4h);
        TextView t4 = m.text(c4h, "专注时段分布", 16, m.INK, true);
        t4.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView barHint = m.text(c4, "点按或横滑，查看每个时段", 12.5f, m.MUTED, false);
        CraftViews.HourlyBarChartView bars = new CraftViews.HourlyBarChartView(m, g.hourlySec, m.ACCENT, m.RECESSED, m.MUTED, m.HAIRLINE);
        barHint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        bars.setOnPick(msg -> { barHint.setText(msg); barHint.setTextColor(m.ACCENT); });
        c4.addView(bars, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(170)));

        LinearLayout totals = frostedCard(m, report);
        m.text(totals, "累计专注", 14, m.INK, true);
        LinearLayout row = new LinearLayout(m);
        totals.addView(row, m.vParams(10, 2));
        statMetric(m, row, "次数", String.valueOf(g.totalCount), " 次");
        statMetric(m, row, "时长", g.totalSec < 60 ? Store.formatSeconds(g.totalSec) : formatHmCompact(g.totalMins), "");
        int avgSec = g.totalFocusDays > 0 ? g.totalSec / g.totalFocusDays : 0;
        statMetric(m, row, "专注日均", avgSec < 60 ? Store.formatSeconds(avgSec) : formatHmCompact(g.dailyAvgMins), "");

        LinearLayout workCard = frostedCard(m, report);
        m.text(workCard, "一周工作耗神与替代对照", 14, m.INK, true);
        m.text(workCard, WorkAiKit.workAuditSummary(m), 12, m.SUB, false).setPadding(0, m.dp(3), 0, m.dp(8));
        LinearLayout workBtns = new LinearLayout(m);
        workBtns.setOrientation(LinearLayout.HORIZONTAL);
        workCard.addView(workBtns);
        Button wb1 = m.styledButton(workBtns, "记录耗神 / 替代环节", m.ACCENT_SOFT, m.ACCENT, 0, 11, 8, 9, v -> WorkAiKit.showWorkAuditSheet(m));
        LinearLayout.LayoutParams w1Lp = new LinearLayout.LayoutParams(0, -2, 1f);
        w1Lp.rightMargin = m.dp(8);
        wb1.setLayoutParams(w1Lp);
        wb1.setMinimumHeight(m.dp(44));
        Button wb2 = m.styledButton(workBtns, "生成同事对照单", m.RECESSED, m.INK, 0, 11, 8, 9, v -> WorkAiKit.showColleaguePreviewSheet(m, Store.loadWorkAudit(m)));
        wb2.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        wb2.setMinimumHeight(m.dp(44));
    }

    private static void showDetail(Main m, Store.GlobalStats g, String title) {
        ArrayList<JSONObject> sessions = new ArrayList<>(g.rangeSessions);
        String subtitle = "";
        if (title != null) {
            sessions.removeIf(s -> !title.equals(s.optString("taskTitle", "专注")));
            int seconds = g.distByTitle.get(title);
            subtitle = Store.formatSeconds(seconds) + "  ·  占本期 " + Math.round(100f * seconds / Math.max(1, g.rangeSec)) + "%";
        }
        sessionSheet(m, title == null ? "专注明细" : title, subtitle, sessions, null);
    }

    static void taskHistory(Main m, JSONObject task) {
        String id = task.optString("id");
        ArrayList<JSONObject> sessions = Store.loadSessions(m);
        sessions.removeIf(s -> id.isEmpty() || !id.equals(s.optString("taskId")));
        int secs = 0;
        for (JSONObject s : sessions) secs += Store.seconds(s);
        String summary = sessions.isEmpty() ? "这项任务还没有专注记录" :
            "共 " + sessions.size() + " 次  ·  " + Store.formatSeconds(secs);
        sessionSheet(m, task.optString("title"), summary, sessions, task);
    }

    private static void sessionSheet(Main m, String title, String summary, List<JSONObject> sessions, JSONObject task) {
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(18), m.dp(12), m.dp(18), m.dp(16));
        AlertDialog sheet = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, box, true, true);
        TextView heading = m.text(box, title, 18, m.INK, true);
        heading.setMaxLines(2);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        if (!summary.isEmpty()) m.text(box, summary, 13, m.ACCENT, true).setPadding(0, m.dp(6), 0, m.dp(4));
        ScrollView scroll = new ScrollView(m);
        LinearLayout list = new LinearLayout(m);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1));
        for (JSONObject s : sessions) {
            String when = Main.shortTime(s.optLong("endMs"));
            int secs = Store.seconds(s);
            TextView item = m.text(list, s.optString("taskTitle", "专注") + "\n" + when + "   ·   " + Store.formatSeconds(secs) + "   ·   查看心得 ›", 14, m.INK, false);
            item.setBackground(m.ripple(m.RECESSED, 0, 14, 0x16000000));
            item.setPadding(m.dp(12), m.dp(10), m.dp(12), m.dp(10));
            item.setLayoutParams(m.vParams(10, 0));
            item.setOnClickListener(v -> { sheet.dismiss(); showSessionReflectionDialog(m, s); });
        }
        LinearLayout footer = new LinearLayout(m);
        box.addView(footer, m.vParams(12, 0));
        Button close = m.styledButton(footer, "关闭", m.ACCENT_SOFT, m.ACCENT, 0, 12, 12, 10, v -> sheet.dismiss());
        close.setMinimumHeight(m.dp(48));
        close.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        if (task != null) {
            Button add = m.styledButton(footer, "补录专注", m.ACCENT, m.ON_ACCENT, 0, 12, 12, 10, v -> {
                sheet.dismiss();
                TabTodo.showQuickLogFocusDialog(m, task);
            });
            add.setMinimumHeight(m.dp(48));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -2, 1);
            size.leftMargin = m.dp(8);
            add.setLayoutParams(size);
        }
        m.trackDialog(sheet);
        sheet.show();
    }

    static LinearLayout frostedCard(Main m) {
        return frostedCard(m, m.page);
    }

    static LinearLayout frostedCard(Main m, LinearLayout container) {
        return styleCard(m, container, new LinearLayout(m));
    }

    static SwipeSurface swipeCard(Main m, LinearLayout container) {
        SwipeSurface surface = new SwipeSurface(m);
        styleCard(m, container, surface);
        return surface;
    }

    private static LinearLayout styleCard(Main m, LinearLayout container, LinearLayout c) {
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
        c.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
        container.addView(c, m.vParams(0, 12));
        return c;
    }

    static void statMetric(Main m, LinearLayout row, String label, String val, String unit) {
        LinearLayout col = new LinearLayout(m);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        m.text(col, label, 11.5f, m.MUTED, false);
        TextView tv = m.text(col, val + unit, 19, m.ACCENT, true);
        tv.setFontFeatureSettings("tnum");
        tv.setPadding(0, m.dp(4), 0, 0);
    }

    static String formatHmCompact(int mins) {
        if (mins <= 0) return "0 分钟";
        int h = mins / 60, rem = mins % 60;
        if (h == 0) return rem + " 分钟";
        if (rem == 0) return h + " 小时";
        return h + "h " + rem + "m";
    }


    static void renderJournalTab(Main m) {
        LinearLayout top = new LinearLayout(m);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        m.page.addView(top, m.vParams(2, 10));
        TextView h1 = m.text(top, "经历手记", 24, m.INK, true);
        h1.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button newBtn = m.styledButton(top, Store.drafts(m).contains("new") ? "继续草稿" : "＋ 写手记", m.ACCENT, m.ON_ACCENT, 0, 14, 14, 11, v -> m.showExpDialog(null));
        newBtn.setTextSize(13 * m.fontScale);
        newBtn.setMinimumHeight(m.dp(44));
        CraftViews.attachPressScale(newBtn);

        ArrayList<JSONObject> sessions = Store.loadSessions(m);
        ArrayList<JSONObject> exps = Store.loadExperiences(m);
        LinearLayout paper = new LinearLayout(m);
        paper.setOrientation(LinearLayout.VERTICAL);
        paper.setBackground(m.round(m.ELEVATED, m.HAIRLINE, 20));
        paper.setPadding(m.dp(14), m.dp(12), m.dp(14), m.dp(12));
        m.page.addView(paper, m.vParams(2, 12));
        String selected = m.calSelectedDate.isEmpty() ? Store.todayDate() : m.calSelectedDate;
        LinearLayout dateRow = new LinearLayout(m);
        dateRow.setGravity(Gravity.CENTER_VERTICAL);
        paper.addView(dateRow, m.vParams(0, 0));
        TextView day = m.text(dateRow, dateHeading(selected), 13.5f, m.INK, true);
        day.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        boolean today = selected.equals(Store.todayDate());
        Button recall = m.styledButton(dateRow, today ? "今日回望" : "当日回望", m.RECESSED, m.INK,
            0, 12, 10, 8, v -> showReview(m, selected, sessions, exps));
        recall.setMinimumHeight(m.dp(44));
        boolean saved=DigestMemory.saved(m).contains(selected);
        if(saved || Store.usageDb(m).contains(selected)){
            JSONObject usage=PhoneUsage.read(m,selected);
            String info=usage.has("totalMinutes")?"用机 "+usage.optString("totalMinutes")+" 分钟":usage.has("date")?"用机已记录":"";
            if(saved)info+=(info.isEmpty()?"":"  ·  ")+"已归档日结";
            Button review=m.styledButton(paper,info+"  ›",m.ACCENT_SOFT,m.ACCENT,0,12,8,10,
                v->AssistPanel.memory(m,selected));
            review.setMinimumHeight(m.dp(44));review.setLayoutParams(m.vParams(6,0));
        }
        day.setFontFeatureSettings("tnum");
        dateRow.setOnClickListener(v -> recall.performClick());
        if (!m.journalSessions && !m.journalCalendar && !m.journalSearch && m.journalQuery.isEmpty())
            addQuickNote(m, paper, selected, today);

        LinearLayout tools = new LinearLayout(m);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        m.page.addView(tools, m.vParams(0, 8));
        Button stories = m.styledButton(tools, "手记本", Color.TRANSPARENT, m.journalSessions ? m.SUB : m.INK,
            0, 12, 5, 10, v -> {
                if (m.journalSessions) { m.journalSessions = false; m.home(); }
            });
        Button focus = m.styledButton(tools, "专注记录", Color.TRANSPARENT, m.journalSessions ? m.INK : m.SUB,
            0, 12, 5, 10, v -> {
                if (!m.journalSessions) { m.journalSessions = true; m.home(); }
            });
        stories.setSelected(!m.journalSessions);
        focus.setSelected(m.journalSessions);
        Button current = m.journalSessions ? focus : stories;
        current.setBackground(m.round(m.ACCENT_SOFT, 0, 11));
        current.setTextColor(m.ACCENT);
        tools.addView(new View(m), new LinearLayout.LayoutParams(0, 1, 1));
        Button calendar = m.styledButton(tools, "月历", m.journalCalendar ? m.ACCENT : m.ELEVATED,
            m.journalCalendar ? m.ON_ACCENT : m.SUB, 0, 11, 9, 10, v -> {
                m.journalCalendar = !m.journalCalendar;
                m.journalSearch = false;
                m.home();
            });
        calendar.setSelected(m.journalCalendar);
        Button search = m.styledButton(tools, "搜索", m.journalSearch ? m.ACCENT : Color.TRANSPARENT,
            m.journalSearch ? m.ON_ACCENT : m.SUB, 0, 11, 8, 10, v -> {
                m.journalSearch = !m.journalSearch;
                m.journalCalendar = false;
                m.home();
            });
        search.setSelected(m.journalSearch);
        for (Button tool : new Button[]{stories, focus, calendar, search}) {
            tool.setMinimumHeight(m.dp(44));
            tool.setMinimumWidth(m.dp(48));
        }
        if (m.journalCalendar) {
            HashSet<String> activeDates = new HashSet<>();
            for (JSONObject item : m.journalSessions ? sessions : exps) activeDates.add(journalDate(item));
            renderCalendarCard(m, activeDates);
        }
        if (m.journalSearch) {
            LinearLayout row = frostedCard(m);
            row.setPadding(m.dp(12), m.dp(4), m.dp(6), m.dp(4));
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            EditText field = new EditText(m);
            field.setBackground(null);
            field.setSingleLine(true);
            field.setHint(m.journalSessions ? "任务、心得、主题或日期" : "标题、正文、主题、日期或心境");
            field.setContentDescription("搜索内容");
            field.setHintTextColor(m.MUTED);
            field.setTextColor(m.INK);
            field.setTextSize(14 * m.fontScale);
            field.setText(m.journalQuery);
            field.setSelection(field.length());
            field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
            row.addView(field, new LinearLayout.LayoutParams(0, -2, 1));
            Button go = m.styledButton(row, "查找", m.ACCENT_SOFT, m.ACCENT, 0, 11, 13, 10, v -> {
                m.journalQuery = field.getText().toString().trim();
                m.journalSearch = false;
                m.journalLimit = 12;
                hideKeyboard(m, field);
                m.home();
            });
            go.setMinimumHeight(m.dp(44));
            field.setOnEditorActionListener((v, id, event) -> go.performClick());
            field.post(() -> {
                if (!field.isAttachedToWindow() || !field.requestFocus()) return;
                android.view.inputmethod.InputMethodManager keyboard = m.getSystemService(android.view.inputmethod.InputMethodManager.class);
                if (keyboard != null) keyboard.showSoftInput(field, 0);
            });
        }

        // Topic chips
        HorizontalScrollView hsv = new HorizontalScrollView(m);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout catRow = new LinearLayout(m);
        catRow.setOrientation(LinearLayout.HORIZONTAL);
        hsv.addView(catRow);
        m.page.addView(hsv, m.vParams(0, 12));

        LinkedHashSet<String> topics = new LinkedHashSet<>(Arrays.asList("全部", "觉察", "阅读", "行动", "身体", "节律"));
        for (JSONObject item : m.journalSessions ? sessions : exps) {
            String topic = item.optString("topic").trim();
            if (!topic.isEmpty()) topics.add(topic);
        }
        for (String c : topics) {
            boolean on = c.equals(m.journalTopic);
            Button cb = m.styledButton(catRow, c, on ? m.ACCENT : m.ELEVATED, on ? m.ON_ACCENT : m.SUB, on ? 0 : m.HAIRLINE, 12, 11, 6, v -> {
                m.journalLimit = 12;
                m.journalTopic = on ? "全部" : c;
                m.home();
            });
            cb.setSelected(on);
            cb.setTextSize(13 * m.fontScale);
            cb.setMinimumHeight(m.dp(40));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, m.dp(6), 0);
            cb.setLayoutParams(lp);
            if (on && !"全部".equals(c)) hsv.post(() -> hsv.scrollTo(
                cb.getLeft() - (hsv.getWidth() - cb.getWidth()) / 2, 0));
        }

        boolean filtered = !m.calSelectedDate.isEmpty() || !"全部".equals(m.journalTopic) || !m.journalQuery.isEmpty();
        if (filtered) {
            LinearLayout row = new LinearLayout(m);
            row.setGravity(Gravity.CENTER_VERTICAL);
            m.page.addView(row, m.vParams(0, 6));
            ArrayList<String> filters = new ArrayList<>();
            if (!m.calSelectedDate.isEmpty()) filters.add(m.calSelectedDate);
            if (!"全部".equals(m.journalTopic)) filters.add("#" + m.journalTopic);
            boolean separateQuery = !filters.isEmpty() && !m.journalQuery.isEmpty();
            if (!separateQuery && !m.journalQuery.isEmpty()) filters.add("「" + m.journalQuery + "」");
            TextView label = m.text(row, String.join(" · ", filters), 13, m.SUB, true);
            label.setMaxLines(2);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            if (separateQuery) {
                Button remove = m.styledButton(row, m.journalQuery + "  ×", m.ACCENT_SOFT, m.ACCENT, 0, 12, 10, 8, v -> {
                    m.journalQuery = "";
                    m.journalSearch = false;
                    m.journalLimit = 12;
                    m.home();
                });
                remove.setContentDescription("移除关键词 " + m.journalQuery);
                remove.setSingleLine(true);
                remove.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                remove.setMinimumHeight(m.dp(44));
                remove.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            }
            m.styledButton(row, "清除筛选", Color.TRANSPARENT, m.ACCENT, 0, 10, 8, 10, v -> clearFilters(m))
                .setMinimumHeight(m.dp(44));
        }
        renderJournalEntries(m, m.journalSessions ? sessions : exps, filtered, sessions, exps);
    }

    private static void addQuickNote(Main m, LinearLayout paper, String selected, boolean today) {
        LinearLayout quickWrite = new LinearLayout(m);
        quickWrite.setOrientation(LinearLayout.VERTICAL);
        quickWrite.setBackground(m.round(m.RECESSED, 0, 12));
        quickWrite.setPadding(m.dp(12), m.dp(9), m.dp(12), m.dp(9));
        paper.addView(quickWrite, m.vParams(8, 0));

        EditText quickInput = new EditText(m);
        quickInput.setBackground(null);
        quickInput.setText(m.quickNote);
        quickInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { m.quickNote = s.toString(); }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });
        quickInput.setMinLines(1);
        quickInput.setMaxLines(6);
        quickInput.setGravity(Gravity.TOP | Gravity.START);
        quickInput.setLineSpacing(m.dp(3), 1.2f);
        quickInput.setHint(today ? "随手记一条进展、卡点或想法…" : "补记当天的要点或想法…");
        quickInput.setContentDescription("随手记");
        quickInput.setHintTextColor(m.MUTED);
        quickInput.setTextColor(m.INK);
        quickInput.setTextSize(14.5f * m.fontScale);
        quickInput.setPadding(0, m.dp(2), 0, m.dp(8));
        quickWrite.addView(quickInput, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout qBar = new LinearLayout(m);
        qBar.setGravity(Gravity.CENTER_VERTICAL);
        quickWrite.addView(qBar);

        Button expandFull = m.styledButton(qBar, "全屏写作  ›", Color.TRANSPARENT, m.SUB, 0, 12, 11, 7, v -> {
            String draftTxt = quickInput.getText().toString().trim();
            hideKeyboard(m, quickInput);
            if (draftTxt.isEmpty()) {
                m.showExpDialog(null);
            } else {
                try {
                    String dStr = m.calSelectedDate.isEmpty() ? Store.todayDate() : m.calSelectedDate;
                    String tp = "全部".equals(m.journalTopic) ? "觉察" : m.journalTopic;
                    JSONObject seed = new JSONObject()
                        .put("id", "")
                        .put("taskId", "quick_" + System.currentTimeMillis())
                        .put("date", dStr)
                        .put("range", Store.formatRange(15))
                        .put("topic", tp)
                        .put("mood", "")
                        .put("title", "")
                        .put("body", draftTxt);
                    m.quickNote = "";
                    m.showExpDialog(seed);
                } catch (Exception ignored) { m.showExpDialog(null); }
            }
        });
        expandFull.setTextSize(12f * m.fontScale);
        expandFull.setMinimumHeight(m.dp(44));
        CraftViews.attachPressScale(expandFull);
        qBar.addView(new View(m), new LinearLayout.LayoutParams(0, 1, 1f));

        Button quickSave = m.styledButton(qBar, "记一笔", m.ACCENT, m.ON_ACCENT, 0, 12, 14, 7, v -> {
            String txt = quickInput.getText().toString().trim();
            if (txt.isEmpty()) { m.note("先写一句话吧"); return; }
            try {
                String dStr = m.calSelectedDate.isEmpty() ? Store.todayDate() : m.calSelectedDate;
                String tp = "全部".equals(m.journalTopic) ? "觉察" : m.journalTopic;
                JSONObject exp = new JSONObject()
                    .put("id", UUID.randomUUID().toString())
                    .put("createdAt", System.currentTimeMillis())
                    .put("date", dStr)
                    .put("range", Store.formatRange(15))
                    .put("topic", tp)
                    .put("mood", "")
                    .put("title", Main.headingFor(txt))
                    .put("body", txt)
                    .put("fromTask", "")
                    .put("photos", new JSONArray());
                if (!Store.saveExperience(m, exp)) { m.note("未能保存，请检查存储空间"); return; }
                m.quickNote = "";
                m.journalQuery = "";
                m.journalSearch = m.journalCalendar = m.journalSessions = false;
                hideKeyboard(m, quickInput);
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                m.note("已记入 " + dStr + " 的手记");
                m.home();
            } catch (Exception error) { m.note("保存失败，请重试"); }
        });
        quickSave.setMinimumHeight(m.dp(44));
        quickSave.setTextSize(13 * m.fontScale);
        CraftViews.attachPressScale(quickSave);
    }

    private static String journalDate(JSONObject item) {
        String date = item.optString("date");
        long end = item.optLong("endMs");
        return date.isEmpty() && end > 0 ? Store.dateOf(end) : date;
    }


    private static void renderJournalEntries(Main m, List<JSONObject> source, boolean filtered, List<JSONObject> sessions, List<JSONObject> stories) {
        Pattern query = m.journalQuery.isEmpty() ? null : Pattern.compile(m.journalQuery,
            Pattern.LITERAL | Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        ArrayList<JSONObject> entries = new ArrayList<>();
        for (JSONObject item : source) {
            String date = journalDate(item);
            String topic = item.optString("topic");
            if (!m.calSelectedDate.isEmpty() && !m.calSelectedDate.equals(date)) continue;
            if (!"全部".equals(m.journalTopic) && !m.journalTopic.equals(topic)) continue;
            if (query != null) {
                String content = m.journalSessions
                    ? String.join(" ", item.optString("taskTitle"), item.optString("reflection"), date, topic)
                    : String.join(" ", item.optString("title"), item.optString("body"), date, topic,
                        item.optString("fromTask"), item.optString("mood"));
                if (!query.matcher(content).find()) continue;
            }
            entries.add(item);
        }
        if (entries.isEmpty()) {
            emptyJournal(m, filtered, m.journalSessions ? "完成一段专注，时间和心得会留在这里。" : "从一句话或一张照片开始，留住今天。");
            return;
        }
        entries.sort((a, b) -> journalDate(b).compareTo(journalDate(a)));
        SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.US);

        int limit = Math.min(entries.size(), m.journalLimit);
        for (int start = 0; start < limit;) {
            String date = journalDate(entries.get(start));
            int end = start, seconds = 0;
            // Count the full matching day even when the next page starts partway through it.
            while (end < entries.size() && date.equals(journalDate(entries.get(end)))) {
                if (m.journalSessions) seconds += Store.seconds(entries.get(end));
                end++;
            }
            LinearLayout heading = new LinearLayout(m);
            heading.setGravity(Gravity.CENTER_VERTICAL);
            m.page.addView(heading, m.vParams(0, 5));
            heading.setMinimumHeight(m.dp(44));
            if (!date.isEmpty()) {
                heading.setContentDescription("回望 " + dateHeading(date));
                heading.setBackground(m.ripple(Color.TRANSPARENT, 0, 10, 0x1A808080));
                heading.setOnClickListener(v -> showReview(m, date, sessions, stories));
            }
            View mark = new View(m);
            mark.setBackground(m.round(m.AMBER_INK, 0, 5));
            LinearLayout.LayoutParams markLp = new LinearLayout.LayoutParams(m.dp(8), m.dp(8));
            markLp.setMargins(m.dp(4), 0, m.dp(8), 0);
            heading.addView(mark, markLp);
            TextView day = m.text(heading, dateHeading(date), 14, m.INK, true);
            day.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            String summary = m.journalSessions ? (end - start) + " 次 · " + Store.formatSeconds(seconds) : (end - start) + " 篇";
            m.text(heading, summary + (date.isEmpty() ? "" : "   ›"), 12, m.SUB, true).setFontFeatureSettings("tnum");
            for (int i = start; i < Math.min(end, limit); i++) {
                if (m.journalSessions) addSession(m, entries.get(i), hm, query);
                else addStory(m, entries, i, query);
            }
            start = end;
        }
        moreEntries(m, entries.size());
    }

    private static void addSession(Main m, JSONObject s, SimpleDateFormat hm, Pattern query) {
        LinearLayout row = new LinearLayout(m);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 14));
        row.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
        row.setOnClickListener(v -> showSessionReflectionDialog(m, s));
        CraftViews.attachPressScale(row);
        m.page.addView(row, m.vParams(0, 8));

        LinearLayout timeCol = new LinearLayout(m);
        timeCol.setOrientation(LinearLayout.VERTICAL);
        timeCol.setPadding(0, 0, m.dp(12), 0);
        row.addView(timeCol);
        TextView tStart = m.text(timeCol, hm.format(new Date(s.optLong("startMs"))), 11.5f, m.MUTED, false);
        tStart.setFontFeatureSettings("tnum");
        TextView tEnd = m.text(timeCol, hm.format(new Date(s.optLong("endMs"))), 11.5f, m.MUTED, false);
        tEnd.setFontFeatureSettings("tnum");

        View bar = new View(m);
        bar.setBackground(m.round(m.ACCENT, 0, 2));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(m.dp(3), m.dp(32));
        bLp.setMargins(0, 0, m.dp(12), 0);
        row.addView(bar, bLp);

        LinearLayout mid = new LinearLayout(m);
        mid.setOrientation(LinearLayout.VERTICAL);
        row.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String topic = s.optString("topic");
        if (!topic.isEmpty() && query != null && query.matcher(topic).find())
            highlight(m, m.text(mid, "#" + topic, 12, m.SUB, false), query);
        TextView title = m.text(mid, s.optString("taskTitle", "安静专注"), 14.5f, m.INK, true);
        highlight(m, title, query);
        String ref = s.optString("reflection");
        TextView note = m.text(mid, ref.isEmpty() ? "点按补充心得" : preview(ref, query, 42, 2),
            12.5f, ref.isEmpty() ? m.MUTED : m.SUB, false);
        if (!ref.isEmpty()) highlight(m, note, query);
        note.setPadding(0, m.dp(3), 0, 0);

        int secs = Store.seconds(s);
        TextView dur = m.text(row, Store.formatSeconds(secs), 12.5f, m.ACCENT, true);
        dur.setMaxWidth(m.dp(88));
        dur.setFontFeatureSettings("tnum");
    }

    private static void showReview(Main m, String date, List<JSONObject> sessions, List<JSONObject> entries) {
        ArrayList<JSONObject> completed = new ArrayList<>();
        for (JSONObject task : m.loadAllTasks()) {
            long stamp = task.optLong("completedAt");
            if (task.optBoolean("done") && stamp > 0 && date.equals(Store.dateOf(stamp))) completed.add(task);
        }
        completed.sort((a,b) -> Long.compare(b.optLong("completedAt"), a.optLong("completedAt")));
        int seconds = 0, notes = 0;
        for (JSONObject session : sessions) {
            if (date.equals(journalDate(session))) seconds += Store.seconds(session);
        }
        for (JSONObject entry : entries) if (date.equals(entry.optString("date"))) notes++;
        ScrollView scroll = new ScrollView(m);
        LinearLayout sheet = new LinearLayout(m);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(20));
        scroll.addView(sheet);
        m.text(sheet, dateHeading(date), 19, m.INK, true);
        String summary = "完成 " + completed.size() + " 项  ·  专注 " + Store.formatSeconds(seconds) + "  ·  手记 " + notes + " 篇";
        m.text(sheet, summary, 13, m.SUB, false).setPadding(0, m.dp(8), 0, m.dp(14));
        String question = !completed.isEmpty() ? "做完哪件事时，你最有成就感？" :
            seconds > 0 ? "这段专注里，你发现了什么？" : "这一天，有什么想留给自己？";
        m.text(sheet, question, 16, m.INK, true).setPadding(0, 0, 0, m.dp(8));
        AlertDialog dialog = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, scroll, true, true);
        for (JSONObject task : completed) {
            String title = task.optString("title");
            String label = Main.clockOnly(task.optLong("completedAt")) + "    " + title + "   ›";
            Button button = m.styledButton(sheet, label, m.RECESSED, m.INK, 0, 12, 14, 13, v -> {
                dialog.dismiss();
                m.showExpDialogForTask(task, date);
            });
            button.setContentDescription("回顾任务 " + title);
            button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            button.setLayoutParams(m.vParams(0, 7));
        }
        Button genRefl = m.styledButton(sheet, "✦ 一键生成当日复盘手记", m.ACCENT_SOFT, m.ACCENT, 0, 14, 10, 12,
            v -> { dialog.dismiss(); openDailyReflection(m, date); });
        genRefl.setLayoutParams(m.vParams(8, 0));
        CraftViews.attachPressScale(genRefl);
        boolean resume = Store.drafts(m).contains("new");
        m.styledButton(sheet, resume ? "继续草稿" : "写一篇空白手记", m.ACCENT, m.ON_ACCENT, 0, 14, 10, 13,
            v -> {
                dialog.dismiss();
                if (resume || date.equals(m.calSelectedDate) || date.equals(Store.todayDate()) && m.calSelectedDate.isEmpty()) {
                    m.showExpDialog(null);
                } else {
                    String previous = m.calSelectedDate;
                    m.calSelectedDate = date;
                    try { m.showExpDialog(null); } finally { m.calSelectedDate = previous; }
                }
            }).setLayoutParams(m.vParams(8, 0));
        m.styledButton(sheet, "关闭", Color.TRANSPARENT, m.SUB, 0, 12, 10, 12, v -> dialog.dismiss()).setLayoutParams(m.vParams(6, 0));
        m.trackDialog(dialog);
        dialog.show();
    }

    static void openDailyReflection(Main m, String date) {
        String target = (date == null || date.isEmpty()) ? Store.todayDate() : date;
        ArrayList<JSONObject> doneTasks = new ArrayList<>();
        for (JSONObject t : m.loadAllTasks()) {
            if (t.optBoolean("done") && t.optLong("completedAt") > 0 && target.equals(Store.dateOf(t.optLong("completedAt")))) {
                doneTasks.add(t);
            }
        }
        int focusSeconds = 0, focusCnt = 0;
        ArrayList<String> sessionLines = new ArrayList<>();
        for (JSONObject s : Store.loadSessions(m)) {
            if (target.equals(journalDate(s))) {
                int secs = Store.seconds(s);
                focusSeconds += secs;
                focusCnt++;
                String stTitle = s.optString("taskTitle", "安静专注").trim();
                if (!stTitle.isEmpty() && sessionLines.size() < 6) {
                    sessionLines.add("• " + stTitle + "（" + Store.formatSeconds(secs) + "）");
                }
            }
        }
        Store.GlobalStats gs = Store.computeGlobalStats(m, 0);
        StringBuilder sb = new StringBuilder();
        sb.append("一、今日专注脉络\n");
        sb.append("专注 ").append(Store.formatSeconds(focusSeconds))
            .append("（").append(focusCnt).append(" 次） · 已完成 ").append(doneTasks.size()).append(" 项待办");
        if (gs.streakDays > 0) sb.append(" · 连续坚持 ").append(gs.streakDays).append(" 天");
        sb.append("\n");
        for (String line : sessionLines) sb.append(line).append("\n");
        sb.append("\n二、今日完成清单\n");
        if (doneTasks.isEmpty()) {
            sb.append("• 暂无完成记录。\n");
        } else {
            for (JSONObject t : doneTasks) {
                sb.append("• ").append(t.optString("title")).append("\n");
            }
        }
        ArrayList<JSONObject> upcoming = WorkSchedule.upcomingDeadlines(m, 36L * 3600000L);
        if (!upcoming.isEmpty()) {
            sb.append("\n三、即将截止提醒\n");
            for (int i = 0; i < Math.min(3, upcoming.size()); i++) {
                JSONObject u = upcoming.get(i);
                sb.append("• ").append(u.optString("title")).append("（截止 ").append(Main.shortTime(u.optLong("end"))).append("）\n");
            }
        }
        sb.append("\n四、此刻觉察与明日留白\n");
        sb.append("今天最让我安稳的一刻是：");

        try {
            String shortDay = target.length() >= 10 ? target.substring(5) : target;
            JSONObject seed = new JSONObject()
                .put("id", "")
                .put("taskId", "daily_" + target)
                .put("date", target)
                .put("range", Store.formatRange(Math.max(15, focusSeconds / 60)))
                .put("topic", "觉察")
                .put("mood", "平和")
                .put("title", "今日复盘 · " + shortDay)
                .put("body", sb.toString());
            m.showExpDialog(seed);
        } catch (JSONException ignored) {
            m.showExpDialog(null);
        }
    }

    private static void hideKeyboard(Main m, View field) {
        android.view.inputmethod.InputMethodManager keyboard = m.getSystemService(android.view.inputmethod.InputMethodManager.class);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(field.getWindowToken(), 0);
    }

    static String dateHeading(String date) {
        try {
            java.time.LocalDate d = java.time.LocalDate.parse(date);
            java.time.LocalDate now = java.time.LocalDate.now();
            String pattern = d.getYear() == now.getYear() ? "M月d日  E" : "yyyy年M月d日  E";
            return (d.equals(now) ? "今天  ·  " : d.equals(now.minusDays(1)) ? "昨天  ·  " : "")
                + d.format(java.time.format.DateTimeFormatter.ofPattern(pattern, Locale.CHINA));
        } catch (java.time.DateTimeException invalid) { return date.isEmpty() ? "未注明日期" : date; }
    }

    private static void clearJournalFilters(Main m) {
        m.calSelectedDate = m.journalQuery = "";
        m.journalTopic = "全部";
        m.journalLimit = 12;
    }

    private static void clearFilters(Main m) {
        clearJournalFilters(m);
        m.journalCalendar = m.journalSearch = false;
        m.home();
    }

    private static void moreEntries(Main m, int count) {
        if (count <= m.journalLimit) return;
        m.styledButton(m.page, "再看 " + Math.min(count - m.journalLimit, 12) + " 条", m.ELEVATED, m.SUB, 0, 14, 10, 14,
            v -> { m.journalLimit += 12; m.home(); }).setLayoutParams(m.vParams(0, 10));
    }

    private static void emptyJournal(Main m, boolean filtered, String hint) {
        LinearLayout empty = frostedCard(m);
        empty.setGravity(Gravity.CENTER_HORIZONTAL);
        m.text(empty, filtered ? "没有符合条件的记录" : hint, 14, m.SUB, false).setGravity(Gravity.CENTER);
        if (filtered) m.styledButton(empty, "查看全部", m.ACCENT_SOFT, m.ACCENT, 0, 12, 16, 10, v -> clearFilters(m))
            .setLayoutParams(m.vParams(10, 0));
    }

    private static int previewEnd(String body, int start, int length, int lines) {
        int end = start;
        while (end < body.length() && length-- > 0) {
            int cp = body.codePointAt(end);
            if (cp == '\n' && --lines == 0) break;
            end += Character.charCount(cp);
        }
        return end;
    }

    // Keep the first hit visible even in a late paragraph. Move in code points to preserve emoji.
    private static String preview(String body, Pattern query, int length, int lines) {
        int start = 0, end = previewEnd(body, 0, length, lines);
        if (end == body.length()) return body;
        if (query != null) {
            Matcher hit = query.matcher(body);
            if (hit.find() && hit.end() > end) {
                start = hit.start();
                for (int i = 0; i < length / 4 && start > 0 && body.charAt(start - 1) != '\n'; i++)
                    start = body.offsetByCodePoints(start, -1);
                end = Math.max(hit.end(), previewEnd(body, start, length, lines));
            }
        }
        return (start > 0 ? "…" : "") + body.substring(start, end).trim() + (end < body.length() ? "…" : "");
    }

    private static void highlight(Main m, TextView label, Pattern query) {
        if (query == null) return;
        Matcher hit = query.matcher(label.getText());
        if (!hit.find()) return;
        SpannableString text = new SpannableString(label.getText());
        text.setSpan(new BackgroundColorSpan(m.ACCENT_SOFT), hit.start(), hit.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new ForegroundColorSpan(m.ACCENT), hit.start(), hit.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        label.setText(text);
    }

    private static void addStory(Main m, List<JSONObject> entries, int index, Pattern query) {
        JSONObject ex = entries.get(index);
        View.OnClickListener open = v -> JournalReader.open(m, entries, index);
        LinearLayout card = frostedCard(m);
        card.setBackground(m.round(m.ELEVATED, m.HAIRLINE, 16));
        LinearLayout head = new LinearLayout(m);
        head.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(head, m.vParams(0, 7));
        String mood = ex.optString("mood");
        String topic = ex.optString("topic");
        if (!mood.isEmpty()) {
            boolean warm = "笃定".equals(mood);
            boolean calm = "平和".equals(mood) || "专注".equals(mood);
            int pillBg = warm ? m.AMBER_BG : calm ? m.ACCENT_SOFT : m.RECESSED;
            int pillFg = warm ? m.AMBER_INK : calm ? m.ACCENT : m.SUB;
            TextView feeling = m.text(head, mood, 12, pillFg, true);
            highlight(m, feeling, query);
            feeling.setBackground(m.round(pillBg, 0, 9));
            feeling.setPadding(m.dp(9), m.dp(4), m.dp(9), m.dp(4));
            feeling.setMaxWidth(m.dp(96));
            feeling.setSingleLine(true);
        }
        TextView category = m.text(head, topic.isEmpty() ? "" : (mood.isEmpty() ? "#" : "  #") + topic, 12.5f, m.ACCENT, true);
        category.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        highlight(m, category, query);
        category.setSingleLine(true);
        category.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView time = m.text(head, ex.optString("range"), 12, m.SUB, false);
        time.setFontFeatureSettings("tnum");
        time.setMaxWidth(m.dp(120));
        time.setMaxLines(1);
        time.setEllipsize(android.text.TextUtils.TruncateAt.END);

        JSONArray photos = ex.optJSONArray("photos");
        if (photos != null && photos.length() > 0) {
            String fn = photos.optString(0);
            Bitmap cover = Store.loadPhoto(m, fn, 400);
            if (cover != null) {
                ImageView image = new ImageView(m);
                image.setImageBitmap(cover);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setBackground(m.round(m.RECESSED, 0, 13));
                image.setClipToOutline(true);
                image.setContentDescription("查看手记照片");
                image.setOnClickListener(v -> m.showPhotoLightbox(fn));
                LinearLayout.LayoutParams lp = m.vParams(3, 9);
                lp.height = m.dp(154);
                card.addView(image, lp);
            }
            ArrayList<String> rest = new ArrayList<>();
            for (int i = cover == null ? 0 : 1; i < photos.length(); i++) rest.add(photos.optString(i));
            if (!rest.isEmpty()) m.addPhotoThumbStrip(card, rest, false, null);
        }
        String title = ex.optString("title"), body = ex.optString("body");
        if (!title.isEmpty() && !title.equals(Main.headingFor(body))) {
            TextView name = m.text(card, title, 17, m.INK, true);
            highlight(m, name, query);
            name.setPadding(0, m.dp(4), 0, m.dp(5));
            name.setOnClickListener(open);
        }
        int count = body.codePointCount(0, body.length());
        String excerpt = preview(body, query, 88, 4);
        boolean clipped = !excerpt.equals(body);
        TextView paragraph = m.text(card, excerpt, 15, m.INK, false);
        highlight(m, paragraph, query);
        paragraph.setLineSpacing(m.dp(3), 1.25f);
        paragraph.setOnClickListener(open);
        String fromTask = ex.optString("fromTask");
        if (!fromTask.isEmpty()) {
            TextView source = m.text(card, "来自任务  " + fromTask, 12, m.SUB, false);
            highlight(m, source, query);
            source.setPadding(0, m.dp(8), 0, 0);
            String taskId = ex.optString("taskId");
            if (!taskId.isEmpty() && Alarms.db(m).contains(taskId)) {
                source.setText("来自任务  " + fromTask + "  ›");
                source.setTextColor(m.ACCENT);
                highlight(m, source, query);
                source.setMinHeight(m.dp(46));
                source.setGravity(Gravity.CENTER_VERTICAL);
                source.setLayoutParams(m.vParams(0, 0));
                source.setContentDescription("查看关联任务 " + fromTask);
                source.setOnClickListener(v -> {
                    try {
                        JSONObject task = new JSONObject(Alarms.db(m).getString(taskId, "{}"));
                        if (taskId.equals(task.optString("id"))) {
                            TabTodo.showTaskDetailModal(m, task, task.optInt("scene", 0));
                            return;
                        }
                    } catch (org.json.JSONException ignored) {}
                    m.note("原任务已移除，手记仍保留");
                });
            }
        }

        LinearLayout footer = new LinearLayout(m);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        View rule = new View(m);
        rule.setBackgroundColor(m.HAIRLINE);
        LinearLayout.LayoutParams lineLp = m.vParams(12, 7);
        lineLp.height = m.dp(1);
        card.addView(rule, lineLp);
        card.addView(footer, m.vParams(0, 0));
        TextView size = m.text(footer, count + " 字", 12, m.SUB, false);
        size.setFontFeatureSettings("tnum");
        size.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        Button read = m.styledButton(footer, "静读", m.ACCENT_SOFT, m.ACCENT, 0, 11, 12, 10, open);
        read.setMinimumHeight(m.dp(44));
        read.setMinimumWidth(m.dp(52));
        read.setContentDescription("阅读手记 " + title);
        if (clipped) {
            Button expand = m.styledButton(footer, "展开全文", Color.TRANSPARENT, m.ACCENT, 0, 10, 9, 10, v -> {
                boolean opening = !v.isSelected();
                v.setSelected(opening);
                paragraph.setTextSize((opening ? 18 : 16) * m.fontScale);
                paragraph.setText(opening ? body : excerpt);
                highlight(m, paragraph, query);
                paragraph.setTextIsSelectable(opening);
                paragraph.setOnClickListener(opening ? null : open);
                ((Button)v).setText(opening ? "收起正文" : "展开全文");
                if (opening) paragraph.post(() -> {
                    if (paragraph.isAttachedToWindow() && card.getTop() > m.activeScroll.getScrollY())
                        m.activeScroll.smoothScrollTo(0, card.getTop());
                });
                if (!opening) card.post(() -> {
                    if (card.isAttachedToWindow() && card.getTop() < m.activeScroll.getScrollY())
                        m.activeScroll.scrollTo(0, card.getTop());
                });
            });
            expand.setMinimumHeight(m.dp(44));
        }
        boolean draft = Store.drafts(m).contains("entry:" + ex.optString("id"));
        Button edit = m.styledButton(footer, draft ? "继续编辑" : "编辑", draft ? m.ACCENT : m.RECESSED,
            draft ? m.ON_ACCENT : m.SUB, 0, 11, 10, 10,
            v -> m.showExpDialog(ex));
        edit.setMinimumHeight(m.dp(44));
        edit.setMinimumWidth(m.dp(52));
        card.setOnClickListener(open);
        View.OnLongClickListener editEntry = v -> { m.showExpDialog(ex); return true; };
        card.setOnLongClickListener(editEntry);
        paragraph.setOnLongClickListener(v -> !paragraph.isTextSelectable() && editEntry.onLongClick(v));
    }

    /** Spacious full-screen reflection editor for any Focus Session row */
    static void showSessionReflectionDialog(Main m, JSONObject s) {
        if (m.isFinishing() || m.isDestroyed()) return;
        int secs = Store.seconds(s);
        SpaciousWriter.Config cfg = new SpaciousWriter.Config();
        cfg.headerLabel = "专注心得 · " + s.optString("taskTitle", "安静专注");
        cfg.saveLabel = "保存心得";
        cfg.subtitle = journalDate(s) + " · 专注 " + Store.formatSeconds(secs);
        cfg.initialBody = s.optString("reflection", "");
        cfg.bodyHint = "在宽敞纸页上自由记录这段专注的状态、收获与下一步思路…";
        cfg.quickPrompts = new String[]{"专注状态", "主要推进", "灵感碎片", "下次微调"};
        cfg.draftKey = "sess_refl_" + s.optString("id", String.valueOf(s.optLong("endMs")));
        Dialog d = SpaciousWriter.open(m, m.th, m.fontScale, cfg, (tOut, bOut) -> {
            try {
                JSONObject updated = new JSONObject(s.toString()).put("reflection", bOut);
                if (!Store.saveSession(m, updated)) { m.note("保存失败，请检查存储空间"); return; }
                m.note("已更新本次专注心得");
                m.home();
            } catch (Exception ignored) {}
        }, null);
        m.trackDialog(d);
    }

    /** Interactive Monthly Calendar Card (Video 00:59) */
    static void renderCalendarCard(Main m, HashSet<String> activeDates) {
        SwipeSurface card = swipeCard(m, m.page);
        card.gestures(null, null, direction -> {
            m.calMonthOffset -= direction;
            m.home();
        });

        // Month Header (< 2026年12月 >)
        LinearLayout mh = new LinearLayout(m);
        mh.setOrientation(LinearLayout.HORIZONTAL);
        mh.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(mh, m.vParams(0, 10));

        TextView prev = m.text(mh, "‹", 20, m.SUB, true);
        prev.setPadding(m.dp(8), m.dp(2), m.dp(12), m.dp(2));
        prev.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            m.calMonthOffset--;
            m.home();
        });
        CraftViews.attachPressScale(prev);

        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.DAY_OF_MONTH, 1);
        cal.add(Calendar.MONTH, m.calMonthOffset);
        int year = cal.get(Calendar.YEAR), month = cal.get(Calendar.MONTH);
        String today = Store.todayDate();

        LinearLayout centerBox = new LinearLayout(m);
        centerBox.setOrientation(LinearLayout.HORIZONTAL);
        centerBox.setGravity(Gravity.CENTER);
        mh.addView(centerBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView mLabel = m.text(centerBox, year + "年" + (month + 1) + "月", 15.5f, m.INK, true);
        mLabel.setFontFeatureSettings("tnum");
        mLabel.setContentDescription("手记月份");

        if (m.calMonthOffset != 0 || (!m.calSelectedDate.isEmpty() && !today.equals(m.calSelectedDate))) {
            TextView backToday = m.text(centerBox, "回今天", 11, m.ACCENT, true);
            backToday.setBackground(m.round(m.ACCENT_SOFT, 0, 10));
            backToday.setPadding(m.dp(8), m.dp(3), m.dp(8), m.dp(3));
            LinearLayout.LayoutParams btLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            btLp.setMargins(m.dp(8), 0, 0, 0);
            backToday.setLayoutParams(btLp);
            backToday.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                m.calMonthOffset = 0;
                m.calSelectedDate = "";
                m.home();
            });
            CraftViews.attachPressScale(backToday);
        }

        TextView next = m.text(mh, "›", 20, m.SUB, true);
        next.setPadding(m.dp(12), m.dp(2), m.dp(8), m.dp(2));
        next.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            m.calMonthOffset++;
            m.home();
        });
        CraftViews.attachPressScale(next);
        for (TextView arrow : new TextView[]{prev, next}) {
            arrow.setMinWidth(m.dp(44));
            arrow.setMinHeight(m.dp(44));
            arrow.setGravity(Gravity.CENTER);
        }

        m.text(card,"● 记录    ◆ 用机    ✓ 已归档日结",11,m.SUB,false).setLayoutParams(m.vParams(0,6));
        // Weekday headers
        LinearLayout wkRow = new LinearLayout(m);
        wkRow.setOrientation(LinearLayout.HORIZONTAL);
        card.addView(wkRow, m.vParams(0, 6));
        for (String w : new String[]{"一", "二", "三", "四", "五", "六", "日"}) {
            TextView tv = m.text(wkRow, w, 11.5f, m.MUTED, false);
            tv.setGravity(Gravity.CENTER);
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        int firstDow = cal.get(Calendar.DAY_OF_WEEK); // Sun=1, Mon=2..Sat=7
        int leadBlanks = (firstDow == Calendar.SUNDAY) ? 6 : (firstDow - Calendar.MONDAY);
        int daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH);

        int cellIdx = 0;
        LinearLayout row = null;
        int totalCells = ((leadBlanks + daysInMonth + 6) / 7) * 7;
        for (int i = 0; i < totalCells; i++) {
            if (i % 7 == 0) {
                row = new LinearLayout(m);
                row.setOrientation(LinearLayout.HORIZONTAL);
                card.addView(row, m.vParams(2, 2));
            }
            int dayNum = i - leadBlanks + 1;
            LinearLayout cell = new LinearLayout(m);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(0, m.dp(4), 0, m.dp(4));
            row.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (dayNum >= 1 && dayNum <= daysInMonth) {
                final String dateStr = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayNum);
                boolean isSel = dateStr.equals(m.calSelectedDate);
                boolean isToday = dateStr.equals(today);
                boolean hasAct = activeDates.contains(dateStr);

                TextView num = new TextView(m);
                num.setText(String.valueOf(dayNum));
                num.setTextSize(12.5f);
                num.setGravity(Gravity.CENTER);
                num.setFontFeatureSettings("tnum");
                if (isSel) {
                    num.setTextColor(m.ON_ACCENT);
                    num.setTypeface(Typeface.DEFAULT_BOLD);
                    num.setBackground(m.round(m.ACCENT, 0, 14));
                } else if (isToday) {
                    num.setTextColor(m.ACCENT);
                    num.setTypeface(Typeface.DEFAULT_BOLD);
                    num.setBackground(m.round(m.ACCENT_SOFT, 0, 14));
                } else {
                    num.setTextColor(m.INK);
                }
                cell.addView(num, new LinearLayout.LayoutParams(m.dp(28), m.dp(28)));

                boolean used=Store.usageDb(m).contains(dateStr);
                boolean saved=DigestMemory.saved(m).contains(dateStr);
                LinearLayout marks=new LinearLayout(m);
                marks.setGravity(Gravity.CENTER);
                cell.addView(marks,new LinearLayout.LayoutParams(-1,m.dp(14)));
                if(hasAct)m.text(marks,"●",9,m.ACCENT,true);
                if(used)m.text(marks,"◆",9,m.AMBER_INK,true);
                if(saved)m.text(marks,"✓",10,m.INK,true);
                cell.setContentDescription(dateStr+(hasAct?"，有记录":"")+(used?"，有用机":"")+(saved?"，有日结":""));
                cell.setSelected(isSel);

                cell.setOnClickListener(v -> {
                    m.calSelectedDate = isSel ? "" : dateStr;
                    m.journalCalendar = false;
                    m.journalLimit = 12;
                    m.home();
                });
            }
            cellIdx++;
        }
    }
}
