package cn.grow.personal;

import android.app.AlertDialog;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Tab 2 (统计数据 Dashboard: Video 00:45-00:53)
 * & Tab 3 (专注手记 Monthly Calendar + Focus Sessions & Experience Journal Timeline: Video 00:59).
 */
public class TabAnalytics {

    // ---- Tab 2: 统计数据 ----
    static void renderStatsTab(Main m) {
        Store.GlobalStats g = Store.computeGlobalStats(m, m.statsRangeMode);

        LinearLayout top = new LinearLayout(m);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        m.page.addView(top, m.vParams(2, 12));
        TextView h1 = m.text(top, "统计数据", 24, m.INK, true);
        h1.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button calBtn = m.styledButton(top, "月历记录 ›", m.ACCENT_SOFT, m.ACCENT, 0, 14, 12, 6, v -> {
            m.tab = 3;
            m.home();
        });
        calBtn.setTextSize(12);

        // Unified Hero Overview Card (Today + Cumulative in one calm Bento sheet, zero card-soup!)
        LinearLayout hero = frostedCard(m);
        LinearLayout hTop = new LinearLayout(m);
        hTop.setOrientation(LinearLayout.HORIZONTAL);
        hTop.setGravity(Gravity.CENTER_VERTICAL);
        hero.addView(hTop);
        TextView tToday = m.text(hTop, "今日专注 · " + Store.todayDate(), 13.5f, m.ACCENT, true);
        tToday.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView streakPill = m.text(hTop, "连续 " + g.streakDays + " 天", 11.5f, m.ACCENT, true);
        streakPill.setBackground(m.round(m.ACCENT_SOFT, 0, 11));
        streakPill.setPadding(m.dp(9), m.dp(4), m.dp(9), m.dp(4));
        streakPill.setFontFeatureSettings("tnum");

        LinearLayout todayBigRow = new LinearLayout(m);
        todayBigRow.setOrientation(LinearLayout.HORIZONTAL);
        todayBigRow.setGravity(Gravity.BOTTOM);
        hero.addView(todayBigRow, m.vParams(10, 12));
        TextView tvTodayBig = m.text(todayBigRow, formatHmCompact(g.todayMins), 26, m.INK, true);
        tvTodayBig.setFontFeatureSettings("tnum");
        TextView tvTodayCnt = m.text(todayBigRow, "  ·  今日 " + g.todayCount + " 次", 12.5f, m.MUTED, false);
        tvTodayCnt.setFontFeatureSettings("tnum");
        tvTodayCnt.setPadding(0, 0, 0, m.dp(3));

        View sep = new View(m);
        sep.setBackgroundColor(CraftViews.withAlpha(m.HAIRLINE, 150));
        hero.addView(sep, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(1)));

        LinearLayout r1 = new LinearLayout(m);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        hero.addView(r1, m.vParams(12, 2));
        statMetric(m, r1, "累计次数", String.valueOf(g.totalCount), "次");
        statMetric(m, r1, "累计时长", formatHmCompact(g.totalMins), "");
        statMetric(m, r1, "日均时长", formatHmCompact(g.dailyAvgMins), "");

        // Card 3: 专注时长分布 (日 / 周 / 月 + Donut Chart)
        LinearLayout c3 = frostedCard(m);
        m.text(c3, "专注时长分布", 14, m.ACCENT, true);
        LinearLayout seg = new LinearLayout(m);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(m.round(m.RECESSED, 0, 10));
        seg.setPadding(m.dp(3), m.dp(3), m.dp(3), m.dp(3));
        c3.addView(seg, m.vParams(10, 12));
        String[] rangeNames = {"日", "周", "月"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            boolean on = m.statsRangeMode == idx;
            Button b = m.styledButton(seg, rangeNames[i], on ? m.ELEVATED : Color.TRANSPARENT, on ? m.ACCENT : m.SUB, 0, 8, 8, 5, v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                m.statsRangeMode = idx;
                m.home();
            });
            b.setTextSize(12);
            CraftViews.attachPressScale(b);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        LinearLayout donutRow = new LinearLayout(m);
        donutRow.setOrientation(LinearLayout.HORIZONTAL);
        donutRow.setGravity(Gravity.CENTER_VERTICAL);
        c3.addView(donutRow, m.vParams(2, 4));
        CraftViews.DonutChartView donut = new CraftViews.DonutChartView(m, g.distByTitle, m.RECESSED, m.INK, m.MUTED);
        donutRow.addView(donut, new LinearLayout.LayoutParams(m.dp(124), m.dp(124)));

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
            int totalDist = 0;
            for (Map.Entry<String, Integer> e : entries) totalDist += e.getValue();
            for (int i = 0; i < Math.min(4, entries.size()); i++) {
                Map.Entry<String, Integer> e = entries.get(i);
                int pct = totalDist > 0 ? Math.round(e.getValue() * 100f / totalDist) : 0;
                LinearLayout lr = new LinearLayout(m);
                lr.setOrientation(LinearLayout.HORIZONTAL);
                lr.setGravity(Gravity.CENTER_VERTICAL);
                lr.setPadding(0, m.dp(4), 0, m.dp(4));
                legend.addView(lr);
                View dot = new View(m);
                dot.setBackground(m.round(Themes.SET_COLORS[(i + 1) % Themes.SET_COLORS.length], 0, 5));
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(m.dp(9), m.dp(9));
                dLp.setMargins(0, 0, m.dp(7), 0);
                lr.addView(dot, dLp);
                TextView lt = m.text(lr, e.getKey(), 12, m.INK, false);
                lt.setSingleLine(true);
                lt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView lv = m.text(lr, e.getValue() + "m · " + pct + "%", 11.5f, m.ACCENT, true);
                lv.setFontFeatureSettings("tnum");
            }
        }

        // Card 4: 专注时段分布 (Interactive Rounded Vertical Bar Chart)
        LinearLayout c4 = frostedCard(m);
        LinearLayout c4h = new LinearLayout(m);
        c4h.setOrientation(LinearLayout.HORIZONTAL);
        c4h.setGravity(Gravity.CENTER_VERTICAL);
        c4.addView(c4h);
        TextView t4 = m.text(c4h, "专注时段分布", 14, m.ACCENT, true);
        t4.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView barHint = m.text(c4h, "轻点柱体查看时段", 11.5f, m.MUTED, false);
        CraftViews.HourlyBarChartView bars = new CraftViews.HourlyBarChartView(m, g.hourlyMins, m.ACCENT, m.RECESSED, m.MUTED, m.HAIRLINE);
        bars.setOnPick(msg -> { barHint.setText(msg); barHint.setTextColor(m.ACCENT); });
        c4.addView(bars, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(170)));

        // Card 5: 近 12 日专注趋势曲线 (Interactive Smooth Bezier Curve)
        LinearLayout c5 = frostedCard(m);
        LinearLayout c5h = new LinearLayout(m);
        c5h.setOrientation(LinearLayout.HORIZONTAL);
        c5h.setGravity(Gravity.CENTER_VERTICAL);
        c5.addView(c5h);
        TextView t5 = m.text(c5h, "近期专注趋势", 14, m.ACCENT, true);
        t5.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView curveHint = m.text(c5h, "轻点节点查看当日", 11.5f, m.MUTED, false);
        CraftViews.TrendCurveChartView curve = new CraftViews.TrendCurveChartView(m, g.last12DayMins, g.last12DayLabels, m.ACCENT, m.MUTED, m.HAIRLINE);
        curve.setOnPick(msg -> { curveHint.setText(msg); curveHint.setTextColor(m.ACCENT); });
        c5.addView(curve, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(174)));
    }

    static LinearLayout frostedCard(Main m) {
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
        c.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
        m.page.addView(c, m.vParams(0, 12));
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

    // ---- Tab 3: 月历专注历史 + 经历手记时间轴 (Video 00:59 + Flow 2/3) ----
    static void renderJournalTab(Main m) {
        LinearLayout top = new LinearLayout(m);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        m.page.addView(top, m.vParams(2, 10));
        TextView h1 = m.text(top, "专注手记", 24, m.INK, true);
        h1.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button toggleSearchBtn = m.styledButton(top, m.journalSearchOpen || !m.journalQuery.isEmpty() ? "收起搜索" : "搜索",
            m.RECESSED, m.SUB, 0, 14, 11, 7, v -> {
                m.journalSearchOpen = !m.journalSearchOpen;
                if (!m.journalSearchOpen) m.journalQuery = "";
                m.home();
            });
        toggleSearchBtn.setTextSize(12);
        LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tsLp.setMargins(0, 0, m.dp(6), 0);
        toggleSearchBtn.setLayoutParams(tsLp);
        CraftViews.attachPressScale(toggleSearchBtn);

        Button newBtn = m.styledButton(top, "完整手记", m.ACCENT_SOFT, m.ACCENT, 0, 14, 12, 7, v -> m.showExpDialog(null));
        newBtn.setTextSize(12);
        CraftViews.attachPressScale(newBtn);

        // 1-Tap Quick-Write Strip directly on the page (crisp vector pen icon + inline save)
        LinearLayout quickWrite = new LinearLayout(m);
        quickWrite.setOrientation(LinearLayout.HORIZONTAL);
        quickWrite.setGravity(Gravity.CENTER_VERTICAL);
        quickWrite.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
        quickWrite.setPadding(m.dp(13), m.dp(7), m.dp(8), m.dp(7));
        m.page.addView(quickWrite, m.vParams(0, 12));

        CraftViews.ActionGlyphView penIc = new CraftViews.ActionGlyphView(m, "pen", m.ACCENT);
        LinearLayout.LayoutParams penLp = new LinearLayout.LayoutParams(m.dp(16), m.dp(16));
        penLp.setMargins(0, 0, m.dp(9), 0);
        quickWrite.addView(penIc, penLp);

        EditText quickInput = new EditText(m);
        quickInput.setBackground(null);
        quickInput.setSingleLine(true);
        quickInput.setIncludeFontPadding(false);
        quickInput.setHint("随手记一句此刻心得或闪念…");
        quickInput.setHintTextColor(m.MUTED);
        quickInput.setTextColor(m.INK);
        quickInput.setTextSize(13.5f);
        quickInput.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        quickWrite.addView(quickInput);

        Button quickSave = m.styledButton(quickWrite, "记一笔", m.ACCENT, m.ON_ACCENT, 0, 12, 12, 6, v -> {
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
                    .put("mood", "平和")
                    .put("title", txt.length() > 24 ? txt.substring(0, 24) + "…" : txt)
                    .put("body", txt)
                    .put("fromTask", "")
                    .put("photos", new JSONArray());
                Store.saveExperience(m, exp);
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                m.note("已记入今日手记");
                m.home();
            } catch (Exception ignored) {}
        });
        quickSave.setTextSize(12);
        CraftViews.attachPressScale(quickSave);

        ArrayList<JSONObject> sessions = Store.loadSessions(m);
        ArrayList<JSONObject> exps = Store.loadExperiences(m);
        HashSet<String> activeDates = new HashSet<>();
        for (JSONObject s : sessions) activeDates.add(s.optString("date"));
        for (JSONObject e : exps) activeDates.add(e.optString("date"));

        // Interactive Monthly Calendar Card (Video 00:59)
        renderCalendarCard(m, activeDates);

        // On-demand Search input row (hidden by default for airy editorial calm)
        if (m.journalSearchOpen || !m.journalQuery.isEmpty()) {
            LinearLayout searchRow = new LinearLayout(m);
            searchRow.setOrientation(LinearLayout.HORIZONTAL);
            searchRow.setGravity(Gravity.CENTER_VERTICAL);
            searchRow.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 14));
            searchRow.setPadding(m.dp(12), m.dp(6), m.dp(8), m.dp(6));
            m.page.addView(searchRow, m.vParams(0, 10));

            EditText searchInput = new EditText(m);
            searchInput.setBackground(null);
            searchInput.setSingleLine(true);
            searchInput.setIncludeFontPadding(false);
            searchInput.setHint("按关键词、日期或任务名搜索手记…");
            searchInput.setHintTextColor(m.MUTED);
            searchInput.setTextColor(m.INK);
            searchInput.setTextSize(13.5f);
            searchInput.setText(m.journalQuery);
            searchInput.setSelection(m.journalQuery.length());
            searchInput.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            searchRow.addView(searchInput);

            Button searchBtn = m.styledButton(searchRow, m.journalQuery.isEmpty() ? "搜索" : "清除", m.RECESSED, m.SUB, 0, 10, 10, 5, v -> {
                if (m.journalQuery.isEmpty()) m.journalQuery = searchInput.getText().toString().trim();
                else m.journalQuery = "";
                m.home();
            });
            searchBtn.setTextSize(11.5f);
        }

        // Topic chips
        HorizontalScrollView hsv = new HorizontalScrollView(m);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout catRow = new LinearLayout(m);
        catRow.setOrientation(LinearLayout.HORIZONTAL);
        hsv.addView(catRow);
        m.page.addView(hsv, m.vParams(0, 12));

        for (String c : new String[]{"全部", "觉察", "阅读", "行动", "身体", "节律"}) {
            boolean on = c.equals(m.journalTopic);
            Button cb = m.styledButton(catRow, c, on ? m.ACCENT : m.ELEVATED, on ? m.ON_ACCENT : m.SUB, on ? 0 : m.HAIRLINE, 12, 11, 6, v -> {
                m.journalTopic = c;
                m.home();
            });
            cb.setTextSize(12);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, m.dp(6), 0);
            cb.setLayoutParams(lp);
        }

        // Active date / filter summary banner
        if (!m.calSelectedDate.isEmpty() || !"全部".equals(m.journalTopic) || !m.journalQuery.isEmpty()) {
            LinearLayout fRow = new LinearLayout(m);
            fRow.setOrientation(LinearLayout.HORIZONTAL);
            fRow.setGravity(Gravity.CENTER_VERTICAL);
            m.page.addView(fRow, m.vParams(0, 8));
            String fTxt = m.calSelectedDate.isEmpty() ? "当前筛选结果" : ("正在查看 " + m.calSelectedDate + " 的专注与手记");
            TextView ft = m.text(fRow, fTxt, 12, m.SUB, true);
            ft.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView clr = m.text(fRow, "查看全部", 12, m.ACCENT, true);
            clr.setOnClickListener(v -> { m.calSelectedDate = ""; m.journalTopic = "全部"; m.journalQuery = ""; m.home(); });
        }

        // 1. Focus Sessions for selected date (or recent 5 when unfiltered)
        ArrayList<JSONObject> shownSess = new ArrayList<>();
        String q = m.journalQuery.toLowerCase(Locale.ROOT);
        for (JSONObject s : sessions) {
            if (!m.calSelectedDate.isEmpty() && !m.calSelectedDate.equals(s.optString("date"))) continue;
            if (!q.isEmpty()) {
                String hay = (s.optString("taskTitle") + " " + s.optString("reflection") + " " + s.optString("date")).toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            shownSess.add(s);
            if (m.calSelectedDate.isEmpty() && q.isEmpty() && shownSess.size() >= 4) break;
        }
        if (!shownSess.isEmpty()) {
            m.text(m.page, "专注时间轴", 13, m.SUB, true).setPadding(m.dp(2), m.dp(2), 0, m.dp(6));
            SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.US);
            for (JSONObject s : shownSess) {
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
                m.text(mid, s.optString("taskTitle", "安静专注"), 14.5f, m.INK, true);
                String ref = s.optString("reflection");
                m.text(mid, ref.isEmpty() ? "点击补充本次专注心得 ✎" : ref, 12, ref.isEmpty() ? m.MUTED : m.SUB, false)
                    .setPadding(0, m.dp(2), 0, 0);

                int mins = Math.max(1, Math.round(s.optInt("durationSec", 60) / 60f));
                TextView dur = m.text(row, mins + " 分钟", 12.5f, m.ACCENT, true);
                dur.setFontFeatureSettings("tnum");
            }
        }

        // 2. Experience Journal Entries (with Photos & Lightbox)
        ArrayList<JSONObject> shownExps = new ArrayList<>();
        for (JSONObject ex : exps) {
            if (!m.calSelectedDate.isEmpty() && !m.calSelectedDate.equals(ex.optString("date"))) continue;
            if (!"全部".equals(m.journalTopic) && !m.journalTopic.equals(ex.optString("topic"))) continue;
            if (!q.isEmpty()) {
                String hay = (ex.optString("title") + " " + ex.optString("body") + " " + ex.optString("topic") + " " + ex.optString("date") + " " + ex.optString("fromTask")).toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            shownExps.add(ex);
        }

        m.text(m.page, "经历手记 · " + shownExps.size(), 13, m.SUB, true).setPadding(m.dp(2), m.dp(8), 0, m.dp(6));
        if (shownExps.isEmpty()) {
            LinearLayout empty = frostedCard(m);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            m.text(empty, "当前日期或筛选下暂无手记", 14, m.INK, true).setGravity(Gravity.CENTER);
            m.text(empty, "点右上角「＋ 写手记」记录此刻心得与照片", 12, m.MUTED, false).setPadding(0, m.dp(4), 0, 0);
            return;
        }

        for (JSONObject ex : shownExps) {
            LinearLayout card = frostedCard(m);
            card.setOnClickListener(v -> m.showExpDialog(ex));
            CraftViews.attachPressScale(card);
            TextView meta = m.text(card, ex.optString("date") + " · " + ex.optString("range") + " · #" + ex.optString("topic") + " · " + ex.optString("mood", "平和"), 11.5f, m.ACCENT, true);
            meta.setFontFeatureSettings("tnum");
            String t = ex.optString("title");
            if (!t.isEmpty()) {
                TextView tvT = m.text(card, t, 15.5f, m.INK, true);
                tvT.setPadding(0, m.dp(4), 0, m.dp(2));
            }
            m.text(card, ex.optString("body"), 13.5f, m.SUB, false).setPadding(0, m.dp(2), 0, 0);
            JSONArray phArr = ex.optJSONArray("photos");
            if (phArr != null && phArr.length() > 0) {
                ArrayList<String> phList = new ArrayList<>();
                for (int i = 0; i < phArr.length(); i++) phList.add(phArr.optString(i));
                m.addPhotoThumbStrip(card, phList, false, null);
            }
            String fromTask = ex.optString("fromTask");
            if (!fromTask.isEmpty()) {
                m.text(card, "✓ 沉淀自：" + fromTask, 11.5f, m.MUTED, false).setPadding(0, m.dp(5), 0, 0);
            }
        }
    }

    /** Video 00:59 inline tap-to-write reflection on any Focus Session row */
    static void showSessionReflectionDialog(Main m, JSONObject s) {
        if (m.isFinishing() || m.isDestroyed()) return;
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(18));

        m.text(box, "专注心得 · " + s.optString("taskTitle", "安静专注"), 17, m.INK, true);
        int mins = Math.max(1, Math.round(s.optInt("durationSec", 60) / 60f));
        m.text(box, s.optString("date") + " · 专注 " + mins + " 分钟", 12, m.MUTED, false).setPadding(0, m.dp(4), 0, m.dp(10));

        EditText et = new EditText(m);
        et.setMinLines(3);
        et.setGravity(Gravity.TOP | Gravity.START);
        et.setHint("写下这一段专注的收获或状态…");
        et.setText(s.optString("reflection"));
        et.setSelection(et.getText().length());
        et.setTextColor(m.INK);
        et.setHintTextColor(m.MUTED);
        et.setBackground(m.round(m.RECESSED, m.HAIRLINE, 12));
        et.setPadding(m.dp(12), m.dp(10), m.dp(12), m.dp(10));
        box.addView(et, m.vParams(0, 14));

        LinearLayout acts = new LinearLayout(m);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(acts);

        final AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, box, true, true);
        Button cancel = m.styledButton(acts, "取消", m.RECESSED, m.SUB, 0, 14, 14, 10, v -> d.dismiss());
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.setMargins(0, 0, m.dp(10), 0);
        cancel.setLayoutParams(cLp);

        Button save = m.styledButton(acts, "保存心得", m.ACCENT, m.ON_ACCENT, 0, 14, 14, 10, v -> {
            try {
                JSONObject updated = new JSONObject(s.toString()).put("reflection", et.getText().toString().trim());
                Store.saveSession(m, updated);
                d.dismiss();
                m.note("已更新本次专注心得");
                m.home();
            } catch (Exception ignored) {}
        });
        save.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        CraftViews.attachPressScale(save);

        m.trackDialog(d);
        d.show();
    }

    /** Interactive Monthly Calendar Card (Video 00:59) */
    static void renderCalendarCard(Main m, HashSet<String> activeDates) {
        LinearLayout card = frostedCard(m);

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

                View dot = new View(m);
                dot.setBackground(m.round(hasAct ? m.ACCENT : Color.TRANSPARENT, 0, 3));
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(m.dp(4), m.dp(4));
                dLp.setMargins(0, m.dp(2), 0, 0);
                cell.addView(dot, dLp);

                cell.setOnClickListener(v -> {
                    m.calSelectedDate = isSel ? "" : dateStr;
                    m.home();
                });
            }
            cellIdx++;
        }
    }
}
