package cn.grow.personal;

import android.app.AlertDialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class TabProfile {


    static void renderProfileTab(Main m) {
        Store.GlobalStats g = Store.computeGlobalStats(m, 2);

        LinearLayout title = new LinearLayout(m);
        title.setGravity(Gravity.CENTER_VERTICAL);
        m.page.addView(title, m.vParams(0, 10));
        m.text(title, "我的", 24, m.INK, true).setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        Button localMusic = m.styledButton(title, "本地音乐", m.RECESSED, m.INK, 0, 14, 12, 10, v -> showMusicLibrarySheet(m));
        localMusic.setContentDescription("打开专注曲库");
        localMusic.setMinimumHeight(m.dp(44));

        Toolbox.button(m, title);

        LinearLayout hero = new LinearLayout(m);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(new Postcard(m.th, m.dp(18), false));
        hero.setPadding(m.dp(16), m.dp(13), m.dp(16), m.dp(11));
        m.page.addView(hero, m.vParams(0, 10));

        ArrayList<Store.BadgeInfo> medals = Store.evaluateBadges(g);
        int unlocked = 0;
        for (Store.BadgeInfo medal : medals) if (medal.unlocked) unlocked++;
        LinearLayout identity = new LinearLayout(m);
        identity.setGravity(Gravity.CENTER_VERTICAL);
        hero.addView(identity);
        TextView brand = m.text(identity, "向内生长", 18, m.INK, true);
        brand.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        TextView badge = m.text(identity, "勋章 " + unlocked + "/" + medals.size() + " ›", 12, m.SUB, true);
        badge.setBackground(m.round(m.RECESSED, 0, 10));
        badge.setPadding(m.dp(9), m.dp(4), m.dp(9), m.dp(4));
        hero.setOnClickListener(v -> showBadgesSheet(m, medals));
        hero.setContentDescription("查看勋章，已获得 " + unlocked + " 枚");

        TextView streak = m.text(hero, "专注 " + g.totalFocusDays + " 天   ·   连续 " + g.streakDays + " 天", 13, m.SUB, true);
        streak.setFontFeatureSettings("tnum");
        streak.setPadding(0, m.dp(5), 0, 0);
        TextView motto = m.text(hero, Store.getUserMotto(m) + "  ✎", 12.5f, m.MUTED, false);
        motto.setMinimumHeight(m.dp(40));
        motto.setGravity(Gravity.CENTER_VERTICAL);
        motto.setMaxLines(1);
        motto.setEllipsize(android.text.TextUtils.TruncateAt.END);
        motto.setContentDescription("编辑座右铭 " + Store.getUserMotto(m));
        motto.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        motto.setOnClickListener(v -> showMottoDialog(m));

        // 3-Column Quick Strip (未来倒计时 | 专注历史 | 备份恢复)
        LinearLayout quickCard = new LinearLayout(m);
        quickCard.setOrientation(LinearLayout.HORIZONTAL);
        quickCard.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
        quickCard.setPadding(m.dp(6), m.dp(8), m.dp(6), m.dp(8));
        m.page.addView(quickCard, m.vParams(0, 14));

        TabTodo.addQuickTile(m, quickCard, m.ACCENT, "clock", "未来倒计时", v -> TabTodo.showCountdownsDialog(m));
        TabTodo.addQuickTile(m, quickCard, m.ACCENT, "chart", "专注历史记录", v -> Toolbox.sessions(m));
        TabTodo.addQuickTile(m, quickCard, m.ACCENT, "backup", "数据导入", v -> m.showBackupMenu());

        if (Updater.STABLE.equals(m.getPackageName()) && !Store.settingsDb(m).getBoolean("migrated150", false)) {
            addSettingRow(m, glassGroup(m), 0xFF5856D6, "backup", "从旧版迁移",
                "保留旧应用，用 JSON 备份导入任务和手记", false, v -> m.showMigration());
        }

        // ---- GROUP 1: 外观 (Screenshot 1 Glass Group + 1-Tap Direct Inline Selectors) ----
        groupTitle(m, "外观");
        LinearLayout grpAppear = glassGroup(m);

        // 1.1 主题与外观调色台 (跟随系统 + 4 基底材质 + 7 强调色盘 + 交互式调色工作台)
        boolean followSys = Store.isFollowSystemTheme(m);
        String themeSub = (followSys ? "跟随系统 · " : "") + m.th.name
            + (Store.getCustomAccent(m) != 0 ? " · 自定义强调色" : "");
        addInlineHeader(m, grpAppear, 0xFF3B74EB, "palette", "主题", themeSub);
        LinearLayout swRow = new LinearLayout(m);
        swRow.setGravity(Gravity.CENTER_VERTICAL);
        grpAppear.addView(swRow, m.vParams(2, 10));
        TextView system = m.text(swRow, "随系统", 11.5f, followSys ? m.ON_ACCENT : m.SUB, true);
        system.setGravity(Gravity.CENTER);
        system.setSelected(followSys);
        system.setBackground(m.round(followSys ? m.ACCENT : m.RECESSED, 0, 10));
        system.setLayoutParams(new LinearLayout.LayoutParams(0, m.dp(48), 1));
        system.setOnClickListener(v -> {
            if (followSys) return;
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            Store.setFollowSystemTheme(m, true);
            m.applyTheme(Store.getThemeKey(m), false);
            m.home();
        });
        for (Themes item : Themes.ALL) {
            boolean on = !followSys && item == m.th;
            LinearLayout tile = new LinearLayout(m);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(m.dp(3), m.dp(3), m.dp(3), m.dp(3));
            tile.setSelected(on);
            tile.setContentDescription("主题 " + item.name);
            tile.setBackground(m.round(on ? m.ACCENT : item.swatch, on ? 0 : m.HAIRLINE, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.leftMargin = m.dp(5);
            swRow.addView(tile, lp);
            View print = new View(m);
            print.setBackground(new Postcard(item, m.dp(7), true));
            tile.addView(print, new LinearLayout.LayoutParams(-1, m.dp(20)));
            TextView label = m.text(tile, item.name.substring(0, 2), 11.5f, on ? m.ON_ACCENT : item.ink, on);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, m.dp(2), 0, 0);
            tile.setMinimumHeight(m.dp(48));
            tile.setOnClickListener(v -> {
                if (on) return;
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                m.applyTheme(item.key, true);
                m.home();
            });
            CraftViews.attachPressScale(tile);
        }
        addIndentedDivider(m, grpAppear);

        // 1.2 背景 (Inline 2-Pill Direct Switch: 流光 | 极简纸本)
        LinearLayout bgRow = addInlineHeader(m, grpAppear, 0xFFA259EB, "sparkle", "背景", "aurora".equals(m.bgStyle) ? "通透流光氛围" : "素雅极简纸本");
        addCompactSegmented(m, bgRow, new String[]{"流光", "纸本"}, "aurora".equals(m.bgStyle) ? 0 : 1, idx -> {
            m.bgStyle = idx == 0 ? "aurora" : "paper";
            Store.setBgStyle(m, m.bgStyle);
            m.home();
        });
        addIndentedDivider(m, grpAppear);

        // 1.3 字体大小 (Inline 3-Pill Direct Selector: 90% | 100% | 112%)
        int fIdx = m.fontScale < 0.95f ? 0 : (m.fontScale > 1.05f ? 2 : 1);
        LinearLayout fontRow = addInlineHeader(m, grpAppear, 0xFF3B82F6, "font", "字体大小", fontScaleLabel(m.fontScale));
        addCompactSegmented(m, fontRow, new String[]{"小", "标准", "大"}, fIdx, idx -> {
            float[] vals = {0.9f, 1.0f, 1.12f};
            m.fontScale = vals[idx];
            Store.setFontScale(m, m.fontScale);
            m.home();
        });
        addIndentedDivider(m, grpAppear);



        // 1.5 桌面小组件 & 1.6 液态玻璃 & 1.7 预测性返回
        boolean wgAdded = GrowWidget.isAdded(m);
        addSettingRow(m, grpAppear, m.ACCENT, "widget", "桌面小组件",
            wgAdded ? "已添加到主屏幕 · 实时同步专注与首要待办" : "点此一键固定到手机桌面",
            true, v -> GrowWidget.requestPinOrShowGuide(m));
        addToggleRow(m, grpAppear, m.ACCENT, "glass", "半透卡片质感", "柔和纸面层次与悬浮底栏", m.liquidGlass, true, on -> {
            m.liquidGlass = on;
            Store.setLiquidGlass(m, on);
            m.home();
        });
        addToggleRow(m, grpAppear, m.ACCENT, "back", "预测性返回手势", "边缘侧滑返回时预览上一级", m.predictiveBack, false, on -> {
            m.predictiveBack = on;
            Store.setPredictiveBack(m, on);
            m.syncBackCallback();
        });

        // ---- GROUP 2: 专注与工作复盘 ----
        groupTitle(m, "专注与工作复盘");
        LinearLayout grpFocus = glassGroup(m);
        addSettingRow(m, grpFocus, m.ACCENT, "chart", "一周工作耗神与替代对照", WorkAiKit.workAuditSummary(m), true,
            v -> WorkAiKit.showWorkAuditSheet(m));

        // 2.1 默认专注时长 (Clean single-line menu instead of 5 sprawling pills)
        int defMins = Store.getDefaultFocusMins(m);
        int[] minVals = {15, 25, 35, 45, 60};
        String[] minMenuLabels = {"15 分钟", "25 分钟", "35 分钟", "45 分钟", "60 分钟"};
        int minSel = 1;
        for (int i = 0; i < minVals.length; i++) if (minVals[i] == defMins) { minSel = i; break; }
        final int curMinSel = minSel;
        addSettingRow(m, grpFocus, m.ACCENT, "clock", "默认专注时长", defMins + " 分钟 · 新建待办与自由专注默认时长", true, v -> {
            AlertDialog menu = CraftViews.createGlassMenu(m, m.th, m.liquidGlass, "默认专注时长", minMenuLabels, curMinSel, which -> {
                Store.setDefaultFocusMins(m, minVals[which]);
                m.home();
            });
            m.trackDialog(menu);
            menu.show();
        });

        final String curSound = Store.getAmbientSound(m);
        LinearLayout sndHead = addInlineHeader(m, grpFocus, m.ACCENT, "sound", "专注音乐", AmbientAudio.labelOf(m, curSound) + "  ·  离线与本地曲库 ›");
        TextView previewBtn = m.text(sndHead, m.soundPreview != null ? "■ 停止" : "▶ 试听", 11.5f, m.soundPreview != null ? m.ON_ACCENT : m.ACCENT, true);
        previewBtn.setBackground(m.round(m.soundPreview != null ? m.ACCENT : m.ACCENT_SOFT, 0, 12));
        previewBtn.setPadding(m.dp(11), m.dp(5), m.dp(11), m.dp(5));
        previewBtn.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            if (m.soundPreview != null) m.stopSoundPreview();
            else m.previewSound(curSound);
            m.home();
        });
        CraftViews.attachPressScale(previewBtn);

        sndHead.setContentDescription("选择默认专注音乐");
        sndHead.setOnClickListener(v -> showMusicLibrarySheet(m));
        addIndentedDivider(m, grpFocus);

        // 2.25 定时工作与截止预警
        addSettingRow(m, grpFocus, m.ACCENT, "clock", "定时工作与截止提醒", WorkSchedule.summaryForProfile(m), true, v -> WorkSchedule.showCenterSheet(m));

        addSettingRow(m, grpFocus, m.ACCENT, "home", "自定义工作台", "调整待办页卡片和顺序", true, v -> HomeLayout.edit(m));
        String[] stTabLabels = {"今日", "待办集", "专注", "手记", "我的", "用机", "工作对照", "复盘"};
        int stTab = Math.max(0, Math.min(stTabLabels.length - 1, Store.getStartupTab(m)));
        addSettingRow(m, grpFocus, m.ACCENT, "home", "启动首屏", "默认进入「" + stTabLabels[stTab] + "」", true, v -> {
            AlertDialog menu = CraftViews.createGlassMenu(m, m.th, m.liquidGlass, "启动首屏", stTabLabels, stTab, which -> {
                Store.setStartupTab(m, which);
                m.home();
            });
            m.trackDialog(menu);
            menu.show();
        });

        // 2.4 系统通知与精确闹钟
        boolean remOk = m.notifyOn() && Alarms.exact(m);
        addSettingRow(m, grpFocus, m.ACCENT, "bell", "系统通知与精确闹钟", remOk ? "已就绪 · 准点送达" : "未完整开启 · 点此一键配置", false, v -> TabTodo.showPermissionSheet(m));

        // ---- GROUP 3: 应用与数据 ----
        groupTitle(m, "应用与数据");
        LinearLayout grpApp = glassGroup(m);

        String verStr = Updater.currentVersionName(m);
        addSettingRow(m, grpApp, 0xFF2F80ED, "update", "检查更新", "当前 v" + verStr + (Updater.STABLE.equals(m.getPackageName()) ? " · 仅安装兼容的新版本" : " · 体验版数据迁移"), true, v -> Updater.showUpdateSheet(m));

        // Interactive Cookie & Credential Quick-Paste / Manage Row
        LinearLayout ckRow = addInlineHeader(m, grpApp, 0xFFE68A2E, "key", "Cookie 与凭证", Updater.cookieSummary(m));
        ckRow.setPadding(0, m.dp(12), 0, m.dp(12));
        TextView pasteBtn = m.text(ckRow, "粘贴", 11.5f, m.ACCENT, true);
        pasteBtn.setBackground(m.round(m.ACCENT_SOFT, 0, 11));
        pasteBtn.setPadding(m.dp(10), m.dp(5), m.dp(10), m.dp(5));
        pasteBtn.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            if (Updater.pasteCredentialFromClipboard(m)) m.home();
        });
        CraftViews.attachPressScale(pasteBtn);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.setMargins(m.dp(6), 0, m.dp(6), 0);
        pasteBtn.setLayoutParams(pLp);

        TextView mgrBtn = m.text(ckRow, "管理 ›", 11.5f, m.SUB, true);
        mgrBtn.setBackground(m.round(m.RECESSED, 0, 11));
        mgrBtn.setPadding(m.dp(10), m.dp(5), m.dp(10), m.dp(5));
        mgrBtn.setOnClickListener(v -> Updater.showCredentialSheet(m));
        CraftViews.attachPressScale(mgrBtn);
        ckRow.setOnClickListener(v -> Updater.showCredentialSheet(m));
        addIndentedDivider(m, grpApp);

        addSettingRow(m, grpApp, m.ACCENT, "sparkle", "AI 与用机中心", "提醒时段 · 用机采集与本机复盘", true, v -> AssistPanel.options(m));
        addSettingRow(m, grpApp, 0xFF5856D6, "backup", "数据导入与备份", "CSV 任务表格 · 跨端 JSON 备份", true, v -> m.showBackupMenu());
        addSettingRow(m, grpApp, 0xFF6E7B8B, "info", "关于向内生长", "当前 v" + verStr + " · 纯本地数据 · 手动按需更新", false, v -> showAboutSheet(m));
    }

    static void showMusicLibrarySheet(Main m) {
        if (m.isFinishing() || m.isDestroyed()) return;
        ScrollView sv = new ScrollView(m);
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(18));
        sv.addView(box);

        LinearLayout panel = new LinearLayout(m);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(0, 0, 0, m.dp(10));
        AlertDialog dialog = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, panel, true, true);
        String[] selected = { Store.getAmbientSound(m) };
        Map<String, View> tracks = new LinkedHashMap<>();

        LinearLayout head = new LinearLayout(m);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(head);
        head.setPadding(m.dp(18), 0, m.dp(18), 0);
        TextView ht = m.text(head, "专注音乐", 18, m.INK, true);
        ht.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        Button prv = m.styledButton(head, "试听", m.ACCENT_SOFT, m.ACCENT, 0, 12, 10, 8, null);
        prv.setMinimumHeight(m.dp(44));
        Button save = m.styledButton(head, "设为默认", m.ACCENT, m.ON_ACCENT, 0, 12, 10, 8, v -> {
            if (!Store.saveDefaultSound(m, selected[0])) {
                Toast.makeText(m, "未能保存默认音乐，请检查存储空间后重试", Toast.LENGTH_SHORT).show();
                return;
            }
            dialog.dismiss();
        });
        save.setMinimumHeight(m.dp(44));
        ((LinearLayout.LayoutParams)save.getLayoutParams()).leftMargin = m.dp(8);
        TextView status = m.text(panel, "", 12, m.SUB, false);
        status.setPadding(m.dp(18), m.dp(6), m.dp(18), m.dp(6));
        panel.addView(sv, new LinearLayout.LayoutParams(-1, -2, 1));
        Runnable sync = () -> {
            boolean playing = m.soundPreview != null;
            prv.setText(playing ? "停止" : "试听");
            status.setText((playing ? "正在试听  ·  " : "已选择  ·  ") + AmbientAudio.labelOf(m, selected[0]));
            for (Map.Entry<String, View> track : tracks.entrySet()) {
                boolean on = selected[0].equals(track.getKey());
                View tile = track.getValue();
                if (tile.getBackground() != null && on == tile.isSelected()) continue;
                tile.setSelected(on);
                tile.setBackground(m.round(on ? m.ACCENT_SOFT : m.RECESSED, on ? m.ACCENT : 0, 13));
            }
        };
        java.util.function.Consumer<String> preview = key -> {
            if (m.soundPreview != null && key.equals(selected[0])) m.stopSoundPreview();
            else m.previewSound(key);
            selected[0] = key;
            sync.run();
        };
        prv.setOnClickListener(v -> preview.accept(selected[0]));
        m.text(box, "离线专注推荐 · " + AmbientAudio.RECORDINGS.length + " 首", 12.5f, m.SUB, true).setPadding(0, 0, 0, m.dp(8));
        addMusicGrid(m, box, AmbientAudio.SOUNDS, 0, AmbientAudio.RECORDINGS.length, false, tracks, preview);



        // Section 3: Local Phone Audio Import
        m.text(box, "手机本地音乐（MP3 / M4A / FLAC）", 12.5f, m.SUB, true).setPadding(0, m.dp(10), 0, m.dp(8));
        String localUri = Store.getCustomAudioUri(m);
        String localName = Store.getCustomAudioName(m);
        if (!localUri.isEmpty()) {
            Button locBtn = m.styledButton(box, "♪  " + (localName.isEmpty() ? "已导入音频" : localName),
                m.RECESSED, m.INK, 0, 12, 14, 10, v -> preview.accept(AmbientAudio.KEY_LOCAL));
            tracks.put(AmbientAudio.KEY_LOCAL, locBtn);
            locBtn.setLayoutParams(m.vParams(0, 8));
        }
        Button pickBtn = m.styledButton(box, localUri.isEmpty() ? "＋ 从手机选择本地音乐文件" : "更换手机本地音乐文件",
            m.ACCENT_SOFT, m.ACCENT, 0, 12, 14, 10, v -> {
                dialog.dismiss();
                m.pickCustomMusic();
            });
        pickBtn.setLayoutParams(m.vParams(0, 10));

        // Section 4: 8 Nature Soundscapes
        m.text(box, "沉浸自然环境音 · 8 种", 12.5f, m.SUB, true).setPadding(0, m.dp(4), 0, m.dp(8));
        addMusicGrid(m, box, AmbientAudio.SOUNDS, AmbientAudio.RECORDINGS.length, AmbientAudio.SOUNDS.length, false, tracks, preview);

        m.text(box, "离线曲目与授权\n" + AmbientAudio.CREDITS, 11, m.MUTED, false).setTextIsSelectable(true);
        sync.run();
        dialog.setOnDismissListener(d -> {
            m.stopSoundPreview();
            if (!m.isFinishing() && !m.isDestroyed() && m.tab == 4) m.home();
        });
        m.trackDialog(dialog);
        dialog.show();
    }

    private static void addMusicGrid(Main m, LinearLayout parent, String[][] source, int start, int end,
                                     boolean online, Map<String, View> tracks, java.util.function.Consumer<String> preview) {
        for (int i = start; i < end; i += 2) {
            LinearLayout row = new LinearLayout(m);
            row.setOrientation(LinearLayout.HORIZONTAL);
            parent.addView(row, m.vParams(0, 8));
            for (int c = 0; c < 2 && i + c < end; c++) {
                String[] item = source[i + c];
                String key = item[0];
                String sub = item.length >= 4 ? (item[2] + " · " + item[3] + (online ? " 在线" : "")) : item[2];
                LinearLayout tile = new LinearLayout(m);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setGravity(Gravity.CENTER_HORIZONTAL);
                tracks.put(key, tile);
                tile.setContentDescription("试听 " + item[1]);
                tile.setPadding(m.dp(10), m.dp(10), m.dp(10), m.dp(10));
                tile.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    preview.accept(key);
                });
                CraftViews.attachPressScale(tile);
                m.text(tile, item[1], 13.5f, m.INK, true).setGravity(Gravity.CENTER);
                m.text(tile, sub, 11, m.SUB, false).setPadding(0, m.dp(3), 0, 0);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c == 0) lp.setMargins(0, 0, m.dp(8), 0);
                row.addView(tile, lp);
            }
        }
    }

    static LinearLayout addInlineHeader(Main m, LinearLayout group, int iconColor, String glyph, String title, String sub) {
        LinearLayout row = new LinearLayout(m);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, m.dp(12), 0, m.dp(8));
        group.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        CraftViews.SquircleIconView ic = new CraftViews.SquircleIconView(m, CraftViews.blend(iconColor, 0xFF245957, .46f), glyph);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(m.dp(36), m.dp(36));
        icLp.setMargins(0, 0, m.dp(14), 0);
        row.addView(ic, icLp);

        LinearLayout mid = new LinearLayout(m);
        mid.setOrientation(LinearLayout.VERTICAL);
        row.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        m.text(mid, title, 15.5f, m.INK, false);
        m.text(mid, sub, 11.5f, m.MUTED, false).setPadding(0, m.dp(2), 0, 0);
        return row;
    }

    static void addCompactSegmented(Main m, LinearLayout parentRow, String[] options, int selected, CraftViews.OnIndexPick cb) {
        LinearLayout seg = new LinearLayout(m);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(m.round(m.RECESSED, 0, 12));
        seg.setPadding(m.dp(3), m.dp(3), m.dp(3), m.dp(3));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.setMargins(m.dp(8), 0, 0, 0);
        parentRow.addView(seg, sLp);

        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            boolean on = i == selected;
            TextView tv = m.text(seg, options[i], 11.5f, on ? m.ON_ACCENT : m.SUB, on);
            tv.setGravity(Gravity.CENTER);
            if (on) tv.setBackground(m.round(m.ACCENT, 0, 9));
            tv.setPadding(m.dp(10), m.dp(5), m.dp(10), m.dp(5));
            tv.setMinHeight(m.dp(40));
            tv.setMinWidth(m.dp(42));
            tv.setSelected(on);
            tv.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (idx != selected && cb != null) cb.onPick(idx);
            });
            CraftViews.attachPressScale(tv);
        }
    }

    static void addInlinePillStrip(Main m, LinearLayout group, String[] labels, int selected, CraftViews.OnIndexPick cb) {
        HorizontalScrollView hsv = new HorizontalScrollView(m);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(m);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(m.dp(50), 0, m.dp(4), m.dp(12));
        hsv.addView(row);
        group.addView(hsv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean on = i == selected;
            TextView pill = m.text(row, labels[i], 11.5f, on ? m.ON_ACCENT : m.SUB, on);
            pill.setGravity(Gravity.CENTER);
            pill.setSelected(on);
            pill.setBackground(m.round(on ? m.ACCENT : m.RECESSED, 0, 11));
            pill.setPadding(m.dp(11), m.dp(6), m.dp(11), m.dp(6));
            pill.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (pill.isSelected()) return;
                for (int j = 0; j < row.getChildCount(); j++) {
                    TextView option = (TextView) row.getChildAt(j);
                    boolean active = j == idx;
                    option.setSelected(active);
                    option.setTextColor(active ? m.ON_ACCENT : m.SUB);
                    option.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                    option.setBackground(m.round(active ? m.ACCENT : m.RECESSED, 0, 11));
                }
                if (cb != null) cb.onPick(idx);
            });
            CraftViews.attachPressScale(pill);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, m.dp(6), 0);
            pill.setLayoutParams(lp);
        }
    }

    static void groupTitle(Main m, String title) {
        TextView tv = m.text(m.page, title, 12.5f, m.MUTED, false);
        tv.setPadding(m.dp(12), m.dp(2), 0, m.dp(8));
    }

    static LinearLayout glassGroup(Main m) {
        LinearLayout card = new LinearLayout(m);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 24));
        card.setPadding(m.dp(16), m.dp(4), m.dp(16), m.dp(4));
        m.page.addView(card, m.vParams(0, 18));
        return card;
    }

    static void addSettingRow(Main m, LinearLayout group, int iconColor, String glyph, String title, String sub, boolean divider, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(m);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, m.dp(13), 0, m.dp(13));
        row.setOnClickListener(click);
        CraftViews.attachPressScale(row);
        group.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        CraftViews.SquircleIconView ic = new CraftViews.SquircleIconView(m, CraftViews.blend(iconColor, 0xFF245957, .46f), glyph);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(m.dp(36), m.dp(36));
        icLp.setMargins(0, 0, m.dp(14), 0);
        row.addView(ic, icLp);

        LinearLayout mid = new LinearLayout(m);
        mid.setOrientation(LinearLayout.VERTICAL);
        row.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        m.text(mid, title, 15.5f, m.INK, false);
        m.text(mid, sub, 12, m.MUTED, false).setPadding(0, m.dp(2), 0, 0);

        m.text(row, "›", 19, m.MUTED, false).setPadding(m.dp(8), 0, m.dp(2), 0);

        if (divider) addIndentedDivider(m, group);
    }

    interface BoolCb { void onChange(boolean v); }

    static void addToggleRow(Main m, LinearLayout group, int iconColor, String glyph, String title, String sub, boolean initial, boolean divider, BoolCb cb) {
        LinearLayout row = new LinearLayout(m);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, m.dp(13), 0, m.dp(13));
        group.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        CraftViews.SquircleIconView ic = new CraftViews.SquircleIconView(m, CraftViews.blend(iconColor, 0xFF245957, .46f), glyph);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(m.dp(36), m.dp(36));
        icLp.setMargins(0, 0, m.dp(14), 0);
        row.addView(ic, icLp);

        LinearLayout mid = new LinearLayout(m);
        mid.setOrientation(LinearLayout.VERTICAL);
        row.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        m.text(mid, title, 15.5f, m.INK, false);
        m.text(mid, sub, 12, m.MUTED, false).setPadding(0, m.dp(2), 0, 0);

        final boolean[] state = {initial};
        CraftViews.GlassSwitchView sw = new CraftViews.GlassSwitchView(m, initial, m.ACCENT, m.HAIRLINE);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(m.dp(48), m.dp(28));
        swLp.setMargins(m.dp(8), 0, 0, 0);
        row.addView(sw, swLp);
        View.OnClickListener toggle = v -> {
            state[0] = !state[0];
            sw.setChecked(state[0]);
            cb.onChange(state[0]);
        };
        row.setOnClickListener(toggle);
        sw.setOnClickListener(toggle);

        if (divider) addIndentedDivider(m, group);
    }

    static void addIndentedDivider(Main m, LinearLayout group) {
        View d = new View(m);
        d.setBackgroundColor(CraftViews.withAlpha(m.HAIRLINE, 140));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(1));
        lp.setMargins(m.dp(50), 0, 0, 0);
        group.addView(d, lp);
    }

    static String fontScaleLabel(float f) {
        if (f < 0.95f) return "紧凑 · 90%";
        if (f > 1.05f) return "舒展 · 112%";
        return "标准 · 100%";
    }


    static void showMottoDialog(Main m) {
        if (m.isFinishing() || m.isDestroyed()) return;
        SpaciousWriter.Config cfg = new SpaciousWriter.Config();
        cfg.headerLabel = "编辑个人寄语";
        cfg.saveLabel = "保存寄语";
        cfg.initialBody = Store.getUserMotto(m);
        cfg.bodyHint = "写一句陪你慢慢生长的话…";
        cfg.quickPrompts = new String[]{"今日心境", "长期信条", "温柔提醒"};
        cfg.draftKey = "user_motto";
        android.app.Dialog d = SpaciousWriter.open(m, m.th, m.fontScale, cfg, (tOut, bOut) -> {
            if (!bOut.isEmpty()) Store.setUserMotto(m, bOut);
            m.home();
        }, null);
        m.trackDialog(d);
    }

    static void showAboutSheet(Main m) {
        if (m.isFinishing() || m.isDestroyed()) return;
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(20), m.dp(12), m.dp(20), m.dp(18));

        String ver = Updater.currentVersionName(m);
        m.text(box, "关于向内生长 v" + ver, 17.5f, m.INK, true);
        m.text(box, "本地优先的个人专注、定时工作与任务截止提醒工具。\n\n• 专注、任务、手记与定时工作计划 100% 存储在手机本地，无需注册登录\n• 支持每日/工作日定时工作闹钟，以及任务临近截止的多次提前预警\n• 支持跨设备导出/导入 JSON 备份（与 Windows 桌面端完全互通）\n• 6 首离线曲目来自 craftonautJP 与 Open Lo-Fi（CC0），支持导入手机本地音频与 8 种自然环境音\n• 联网仅在手动「检查更新」时按需发起", 13.5f, m.SUB, false)
            .setPadding(0, m.dp(10), 0, m.dp(16));

        final AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, box, true, true);
        Button ok = m.styledButton(box, "知道了", m.ACCENT, m.ON_ACCENT, 0, 14, 14, 11, v -> d.dismiss());
        ok.setLayoutParams(m.vParams(0, 0));
        CraftViews.attachPressScale(ok);
        m.trackDialog(d);
        d.show();
    }

    static void showBadgesSheet(Main m, ArrayList<Store.BadgeInfo> medals) {
        if (m.isFinishing() || m.isDestroyed()) return;
        ScrollView sv = new ScrollView(m);
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(18));
        sv.addView(box);

        m.text(box, "专注里程碑勋章", 18, m.INK, true);
        m.text(box, "每一次安静投入，都会在时间里留下回响", 12, m.MUTED, false).setPadding(0, m.dp(4), 0, m.dp(12));

        for (Store.BadgeInfo b : medals) {
            LinearLayout row = new LinearLayout(m);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(m.round(b.unlocked ? m.ACCENT_SOFT : m.RECESSED, 0, 15));
            row.setPadding(m.dp(14), m.dp(12), m.dp(14), m.dp(12));
            box.addView(row, m.vParams(0, 8));

            TextView icon = m.text(row, b.unlocked ? "✦" : "○", 18, b.unlocked ? m.ACCENT : m.MUTED, true);
            icon.setPadding(0, 0, m.dp(12), 0);

            LinearLayout mid = new LinearLayout(m);
            mid.setOrientation(LinearLayout.VERTICAL);
            row.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            m.text(mid, b.name + (b.unlocked ? "  ✓ 已解锁" : ""), 14.5f, b.unlocked ? m.ACCENT : m.INK, true);
            m.text(mid, b.desc, 11.5f, m.MUTED, false).setPadding(0, m.dp(2), 0, 0);

            TextView prog = m.text(row, b.progressText, 11.5f, b.unlocked ? m.ACCENT : m.SUB, true);
            prog.setFontFeatureSettings("tnum");
        }

        final AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, true, true);
        Button close = m.styledButton(box, "收起", m.ACCENT, m.ON_ACCENT, 0, 14, 14, 11, v -> d.dismiss());
        close.setLayoutParams(m.vParams(6, 0));
        CraftViews.attachPressScale(close);
        m.trackDialog(d);
        d.show();
    }
}
