package cn.grow.personal;

import android.app.AlertDialog;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Toolbox {
    static void space(Main m, Button button) {
        button.setMinimumHeight(m.dp(44));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginStart(m.dp(6));
        button.setLayoutParams(lp);
    }

    static void button(Main m, LinearLayout header) {
        Button tools = m.styledButton(header, "工具", m.ACCENT_SOFT, m.ACCENT, 0, 14, 12, 9, v -> open(m));
        tools.setContentDescription("快捷菜单");
        space(m, tools);
    }

    static void sessions(Main m) {
        m.filterSetId = "";
        m.justCompleted = null;
        m.tab = 3;
        m.journalSessions = true;
        m.journalCalendar = m.journalSearch = false;
        m.calSelectedDate = m.journalQuery = "";
        m.journalTopic = "全部";
        m.journalLimit = 12;
        m.home();
    }

    static void open(Main m) { new Toolbox(m).show(); }

    private static final String PREF = "pinnedTools";
    private final Main m;
    private final Set<String> pinned;
    private final AlertDialog dialog;
    private final EditText input;
    private final ScrollView scroll;
    private final LinearLayout list;
    private String group, query;

    private Toolbox(Main m) {
        this.m = m;
        pinned = new HashSet<>(Store.settingsDb(m).getStringSet(PREF, Collections.emptySet()));
        LinearLayout panel = new LinearLayout(m);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(m.dp(16), m.dp(6), m.dp(16), m.dp(12));
        dialog = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, panel, true, true);
        LinearLayout header = new LinearLayout(m);
        header.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(header, m.vParams(0, 6));
        m.text(header, "AI 命令面板", 19, m.INK, true).setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        space(m, m.styledButton(header, "关闭", m.RECESSED, m.SUB, 0, 12, 12, 8, v -> dialog.dismiss()));
        LinearLayout search = new LinearLayout(m);
        search.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(search, m.vParams(0, 4));
        input = new EditText(m);
        input.setSingleLine(true);
        input.setTextColor(m.INK);
        input.setHintTextColor(m.MUTED);
        input.setHint("搜工具，或输入「把阅读改到明天」");
        input.setContentDescription("搜索工具");
        input.setTextSize(15 * m.fontScale);
        input.setBackground(m.round(m.RECESSED, m.HAIRLINE, 13));
        input.setPadding(m.dp(12), m.dp(12), m.dp(12), m.dp(12));
        search.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        Button clear = m.styledButton(search, "清空", m.ACCENT_SOFT, m.ACCENT, 0, 12, 10, 8, v -> input.setText(""));
        space(m, clear);
        clear.setVisibility(View.GONE);
        scroll = new ScrollView(m);
        list = new LinearLayout(m);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, Math.min(m.dp(456), m.getResources().getDisplayMetrics().heightPixels / 2), 1f));
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) {
                clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                render();
            }
        });
    }

    private void show() {
        render();
        m.trackDialog(dialog);
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
    }

    private void render() {
        list.removeAllViews();
        group = "";
        query = input.getText().toString().trim().toLowerCase(Locale.ROOT);
        String raw=input.getText().toString().trim();
        java.util.regex.Matcher move=java.util.regex.Pattern.compile("^(?:把|将)?(.+?)(?:改到|移到|顺延到|安排到|改期到)(今天|明天)$").matcher(raw);
        java.util.regex.Matcher search=java.util.regex.Pattern.compile("^(?:查历史|查手记|搜索手记|查找手记)[：: ]*(.+)$").matcher(raw);
        if(move.matches()){
            String name=move.group(1).trim(),today=Store.todayDate();
            String date="今天".equals(move.group(2))?today:DayPlan.tomorrow(today);
            if(!name.isEmpty())for(org.json.JSONObject task:TaskQueue.load(m,false)){
                if(!task.optString("title").toLowerCase(Locale.ROOT).contains(name.toLowerCase(Locale.ROOT)))continue;
                AssistPanel.button(m,list,task.optString("title")+" · "+task.optString("plannedDate","未安排")+" → "+date,
                    ()->{dialog.dismiss();ReviewSurface.propose(m,task,date);});
            }
        }else if(search.matches()){
            String term=search.group(1).trim();
            if(!term.isEmpty())AssistPanel.button(m,list,"查手记  ·  "+term,()->{
                dialog.dismiss();m.tab=3;m.journalSearch=true;m.journalCalendar=m.journalSessions=false;
                m.calSelectedDate="";m.journalTopic="全部";m.journalLimit=12;m.journalQuery=term;m.home();
            });
        }else if(raw.matches("(生成|查看|打开|做个)?(本周|这周|近七天|近7天|周)复盘")){
            AssistPanel.button(m,list,"查看近 7 天已确认日结",()->{dialog.dismiss();AssistPanel.weekly(m);});
        }
        if (!pinned.isEmpty()) tools(true);
        tools(false);
        if (list.getChildCount() == 0) m.text(list, "没有匹配的工具，试试「计划」或「导入」", 14, m.SUB, false);
        scroll.scrollTo(0, 0);
    }

    private void tools(boolean favorites) {
        catalog(m, (category, id, title, keywords, action) -> add(favorites, category, id, title, keywords, action));
    }

    static void shortcuts(Main m) {
        Set<String> favorites = Store.settingsDb(m).getStringSet(PREF, Collections.emptySet());
        if (favorites.isEmpty()) return;
        LinearLayout row = new LinearLayout(m);
        catalog(m, (category, id, title, keywords, action) -> {
            if (!favorites.contains(id)) return;
            Button tool = m.styledButton(row, title, m.ELEVATED, m.INK, m.HAIRLINE, 14, 12, 8, v -> action.run());
            tool.setContentDescription("快捷打开" + title);
            tool.setMinimumHeight(m.dp(46));
            tool.setOnLongClickListener(v -> { open(m); return true; });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMarginEnd(m.dp(6));
            tool.setLayoutParams(lp);
        });
        if (row.getChildCount() == 0) return;
        HorizontalScrollView strip = new HorizontalScrollView(m);
        strip.addView(row);
        m.page.addView(strip, m.vParams(1, 6));
    }

    private interface Catalog {
        void add(String category, String id, String title, String keywords, Runnable action);
    }

    private static void catalog(Main m, Catalog out) {
        String plan = "待办与计划", focus = "专注与记录", settings = "数据与设置";
        out.add(plan, "search", "查找待办", "搜索 任务", () -> TaskSearch.open(m));
        out.add(plan, "day", "排计划", "今天 明天 时间块 之前未完成 日程", () -> DayPlan.open(m));
        out.add(plan, "capture", "快记", "速记 添加待办", m::captureTask);
        out.add(plan, "task", "新建待办", "创建任务 习惯 提醒", () -> m.editTask(null));
        out.add(plan, "pool", "待领任务池", "领取 待办集", () -> {
            m.filterSetId = "";
            m.justCompleted = null;
            m.tab = 1;
            m.setsSubTab = 1;
            m.home();
        });
        out.add(plan, "quickPlan", "记计划", "今日 明天 快记 规划", () -> QuickCapture.dailyPlan(m));
        out.add(plan, "daily", "每日计划", "今日 安排", () -> PlanCenter.open(m, 0));
        out.add(plan, "long", "长期规划", "长期计划 目标", () -> PlanCenter.open(m, 1));
        out.add(plan, "schedule", "定时工作与截止预警", "提醒 闹钟 ddl", () -> WorkSchedule.showCenterSheet(m));
        out.add(plan, "countdown", "未来倒计时", "倒数日", () -> TabTodo.showCountdownsDialog(m));
        out.add(focus, "note", "写手记", "记录 日记 草稿 笔记", () -> m.showExpDialog(null));
        out.add(focus, "reflect", "今日复盘", "总结 回顾", () -> TabAnalytics.openDailyReflection(m, Store.todayDate()));
        out.add(focus, "work_audit", "工作耗神与替代对照", "一周 环节 软件 机器 同事 对照单 减负", () -> WorkAiKit.showWorkAuditSheet(m));
        out.add(focus, "start", "自由专注", "番茄钟 计时", m::launchQuickFocus);
        out.add(focus, "sessions", "专注记录", "历史 时长", () -> sessions(m));
        out.add(focus, "music", "音乐库", "声音 白噪音 背景音乐", () -> TabProfile.showMusicLibrarySheet(m));
        out.add(focus,"timeline","双轨复盘与 AI 日结","专注 用机 时间轴 总结",()->AssistPanel.memory(m,Store.todayDate()));
        out.add(settings,"assist","AI 与用机中心","提醒 设置 免打扰 语音 分享",()->AssistPanel.options(m));
        out.add(settings,"queue","待确认建议","审批 改期 顺延",()->ReviewSurface.pending(m));
        out.add(settings,"clean","导出清洗轻量 JSON","清洗 脱敏 json",()->PhoneUsage.export(m));
        out.add(settings,"pack","复制 AI 复盘包","日更 周复盘 对照单",()->PhoneUsage.copy(m,Store.todayDate()));
        out.add(settings, "data", "数据导入与备份", "恢复 还原 表格 导出 csv json", m::showBackupMenu);
        out.add(settings, "alarm", "提醒权限", "通知 闹钟 alarm", () -> TabTodo.showPermissionSheet(m));
        out.add(settings, "profile", "我的", "设置 主题 导入", () -> {m.tab=4;m.home();});
        out.add(plan, "sets", "待办集", "待领池", () -> {m.tab=1;m.home();});
        out.add(settings, "update", "检查更新", "版本 升级", () -> Updater.showUpdateSheet(m));
    }

    private void add(boolean favorites, String category, String id, String title, String keywords, Runnable action) {
        if (pinned.contains(id) != favorites || !(title + " " + keywords).toLowerCase(Locale.ROOT).contains(query)) return;
        String heading = favorites ? "已置顶" : category;
        if (!heading.equals(group)) {
            group = heading;
            TextView section = m.text(list, heading, 13, m.ACCENT, true);
            section.setPadding(m.dp(4), m.dp(10), 0, m.dp(7));
        }
        LinearLayout row = new LinearLayout(m);
        row.setGravity(Gravity.CENTER_VERTICAL);
        list.addView(row, m.vParams(0, 5));
        Button launch = m.styledButton(row, title, m.RECESSED, m.INK, 0, 13, 14, 10, v -> {
            dialog.dismiss();
            action.run();
        });
        launch.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        launch.setMinimumHeight(m.dp(48));
        launch.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        Button star = m.styledButton(row, favorites ? "★" : "☆", favorites ? m.ACCENT_SOFT : 0,
            favorites ? m.ACCENT : m.SUB, 0, 13, 0, 0, v -> {
                if (favorites) pinned.remove(id); else pinned.add(id);
                Store.settingsDb(m).edit().putStringSet(PREF, new HashSet<>(pinned)).apply();
                if (m.tab == 0) m.home();
                render();
                list.announceForAccessibility((favorites ? "已取消置顶" : "已置顶") + title);
            });
        star.setTextSize(21);
        star.setSelected(favorites);
        star.setContentDescription((favorites ? "取消置顶" : "置顶") + title);
        star.setLayoutParams(new LinearLayout.LayoutParams(m.dp(48), m.dp(48)));
    }
}
