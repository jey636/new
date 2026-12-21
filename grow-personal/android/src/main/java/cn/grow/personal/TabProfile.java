package cn.grow.personal;

import android.app.AlertDialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/**
 * Tab 4 (我的 — Luminous Aurora Frosted Grouped Cards + Colored Squircle Icons + 1-Tap Direct Inline Controls).
 */
public class TabProfile {


    static void renderProfileTab(Main m) {
        Store.GlobalStats g = Store.computeGlobalStats(m, 2);

        LinearLayout title = new LinearLayout(m);
        title.setGravity(Gravity.CENTER_VERTICAL);
        m.page.addView(title, m.vParams(0, 10));
        m.text(title, "我的", 24, m.INK, true).setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        Button library = m.styledButton(title, "♫ 曲库", m.ACCENT_SOFT, m.ACCENT, 0, 14, 14, 9, v -> showMusicLibrarySheet(m));
        library.setContentDescription("打开专注曲库");
        library.setMinimumHeight(m.dp(44));
        Toolbox.space(m, library);
        Toolbox.button(m, title);

        // Hero Profile Card
        LinearLayout hero = new LinearLayout(m);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 24));
        hero.setPadding(m.dp(18), m.dp(16), m.dp(18), m.dp(16));
        m.page.addView(hero, m.vParams(0, 14));

        LinearLayout hTop = new LinearLayout(m);
        hTop.setOrientation(LinearLayout.HORIZONTAL);
        hTop.setGravity(Gravity.CENTER_VERTICAL);
        hero.addView(hTop);

        CraftViews.SquircleIconView avatar = new CraftViews.SquircleIconView(m, m.ACCENT, "sparkle");
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(m.dp(50), m.dp(50));
        aLp.setMargins(0, 0, m.dp(14), 0);
        hTop.addView(avatar, aLp);

        LinearLayout hInfo = new LinearLayout(m);
        hInfo.setOrientation(LinearLayout.VERTICAL);
        hTop.addView(hInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        m.text(hInfo, "向内生长", 17.5f, m.INK, true);

        HorizontalScrollView badgeScroll = new HorizontalScrollView(m);
        badgeScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout badges = new LinearLayout(m);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        badgeScroll.addView(badges);
        hInfo.addView(badgeScroll, m.vParams(5, 0));
        addMiniPill(m, badges, "共专注 " + g.totalFocusDays + " 天", m.ACCENT_SOFT, m.ACCENT);
        addMiniPill(m, badges, "连续 " + g.streakDays + " 天", m.RECESSED, m.SUB);
        ArrayList<Store.BadgeInfo> medalList = Store.evaluateBadges(g);
        int unlockedCnt = 0;
        for (Store.BadgeInfo bi : medalList) if (bi.unlocked) unlockedCnt++;
        TextView medalPill = m.text(badges, "✦ 勋章 " + unlockedCnt + "/" + medalList.size() + " ›", 11, m.AMBER_INK, true);
        medalPill.setBackground(m.round(m.AMBER_BG, 0, 10));
        medalPill.setPadding(m.dp(8), m.dp(3), m.dp(8), m.dp(3));
        medalPill.setOnClickListener(v -> showBadgesSheet(m, medalList));
        CraftViews.attachPressScale(medalPill);

        String motto = Store.getUserMotto(m);
        TextView tvMotto = m.text(hero, motto + "  ✎", 12.5f, m.MUTED, false);
        tvMotto.setPadding(0, m.dp(12), 0, 0);
        tvMotto.setOnClickListener(v -> showMottoDialog(m));

        // 3-Column Quick Strip (未来倒计时 | 专注历史 | 备份恢复)
        LinearLayout quickCard = new LinearLayout(m);
        quickCard.setOrientation(LinearLayout.HORIZONTAL);
        quickCard.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 22));
        quickCard.setPadding(m.dp(8), m.dp(12), m.dp(8), m.dp(12));
        m.page.addView(quickCard, m.vParams(0, 18));

        TabTodo.addQuickTile(m, quickCard, 0xFF34C759, "clock", "未来倒计时", v -> TabTodo.showCountdownsDialog(m));
        TabTodo.addQuickTile(m, quickCard, 0xFF3E7BFA, "chart", "专注历史记录", v -> Toolbox.sessions(m));
        TabTodo.addQuickTile(m, quickCard, 0xFF5856D6, "backup", "数据导入", v -> m.showBackupMenu());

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
        LinearLayout themeHead = addInlineHeader(m, grpAppear, 0xFF3B74EB, "palette", "主题与调色", themeSub);
        TextView btnStudio = m.text(themeHead, "调色台 ›", 11.5f, m.ACCENT, true);
        btnStudio.setBackground(m.round(m.ACCENT_SOFT, 0, 11));
        btnStudio.setPadding(m.dp(10), m.dp(5), m.dp(10), m.dp(5));
        btnStudio.setOnClickListener(v -> showThemeStudioSheet(m));
        CraftViews.attachPressScale(btnStudio);

        HorizontalScrollView swScroll = new HorizontalScrollView(m);
        swScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout swRow = new LinearLayout(m);
        swRow.setOrientation(LinearLayout.HORIZONTAL);
        swRow.setPadding(m.dp(50), 0, m.dp(4), m.dp(8));
        swScroll.addView(swRow);
        grpAppear.addView(swScroll);

        // "随系统" pill first (exact Screenshot 1 "跟随系统" capability!)
        TextView sysPill = m.text(swRow, "随系统", 11.5f, followSys ? m.ON_ACCENT : m.SUB, followSys);
        sysPill.setGravity(Gravity.CENTER);
        sysPill.setBackground(m.round(followSys ? m.ACCENT : m.RECESSED, 0, 11));
        sysPill.setPadding(m.dp(10), m.dp(6), m.dp(10), m.dp(6));
        sysPill.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            Store.setFollowSystemTheme(m, true);
            m.applyTheme(Store.getThemeKey(m), false);
            m.home();
        });
        CraftViews.attachPressScale(sysPill);
        LinearLayout.LayoutParams sysLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sysLp.setMargins(0, 0, m.dp(6), 0);
        sysPill.setLayoutParams(sysLp);

        for (Themes item : Themes.ALL) {
            boolean on = !followSys && item.key.equals(m.th.key);
            TextView pill = m.text(swRow, item.name.substring(0, 2), 11.5f, on ? item.onAccent : m.SUB, on);
            pill.setGravity(Gravity.CENTER);
            pill.setBackground(m.round(on ? item.accent : item.swatch, on ? item.accent : m.HAIRLINE, 11));
            pill.setPadding(m.dp(10), m.dp(6), m.dp(10), m.dp(6));
            pill.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                m.applyTheme(item.key, true);
                m.home();
            });
            CraftViews.attachPressScale(pill);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.setMargins(0, 0, m.dp(6), 0);
            pill.setLayoutParams(slp);
        }

        // Inline 7-Dot Custom Accent Color Strip right below theme chips
        HorizontalScrollView accScroll = new HorizontalScrollView(m);
        accScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout accRow = new LinearLayout(m);
        accRow.setOrientation(LinearLayout.HORIZONTAL);
        accRow.setGravity(Gravity.CENTER_VERTICAL);
        accRow.setPadding(m.dp(50), 0, m.dp(4), m.dp(13));
        accScroll.addView(accRow);
        grpAppear.addView(accScroll);

        int curCustomAcc = Store.getCustomAccent(m);
        for (int i = 0; i < Themes.ACCENT_COLORS.length; i++) {
            final int col = Themes.ACCENT_COLORS[i];
            boolean sel = curCustomAcc == col;
            TextView dot = m.text(accRow, i == 0 ? "默认" : (sel ? "✓" : ""), 10.5f,
                i == 0 ? (sel ? m.ON_ACCENT : m.SUB) : Color.WHITE, true);
            dot.setGravity(Gravity.CENTER);
            int fill = i == 0 ? (sel ? m.th.accent : m.RECESSED) : col;
            dot.setBackground(m.round(fill, sel && i > 0 ? m.INK : 0, 12));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(i == 0 ? m.dp(40) : m.dp(24), m.dp(24));
            dlp.setMargins(0, 0, m.dp(7), 0);
            dot.setLayoutParams(dlp);
            dot.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                Store.setCustomAccent(m, col);
                m.applyTheme(Store.getThemeKey(m), false);
                m.home();
            });
            CraftViews.attachPressScale(dot);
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

        // 1.4 底部导航与图标 (Screenshot 1 Green Dock Row + 1-Tap Icon Pack Strip + Per-Tab Icon Customizer!)
        LinearLayout dockHead = addInlineHeader(m, grpAppear, 0xFF45C466, "dock", "底部导航与图标", Store.dockSummaryLabel(m));
        TextView btnDockCustom = m.text(dockHead, "逐项换图标 ›", 11.5f, m.ACCENT, true);
        btnDockCustom.setBackground(m.round(m.ACCENT_SOFT, 0, 11));
        btnDockCustom.setPadding(m.dp(10), m.dp(5), m.dp(10), m.dp(5));
        btnDockCustom.setOnClickListener(v -> showDockCustomizerSheet(m));
        CraftViews.attachPressScale(btnDockCustom);

        int activePack = detectActiveDockPack(m);
        addInlinePillStrip(m, grpAppear, Store.DOCK_PACK_NAMES, activePack, idx -> {
            Store.applyDockPresetPack(m, idx);
            m.home();
        });
        addIndentedDivider(m, grpAppear);

        // 1.5 桌面小组件 (Exact Screenshot 1 row + 1-Tap Pin to Home Screen!) & 1.6 液态玻璃 & 1.7 预测性返回
        boolean wgAdded = GrowWidget.isAdded(m);
        addSettingRow(m, grpAppear, 0xFFF0983B, "widget", "桌面小组件",
            wgAdded ? "已添加到主屏幕 · 实时同步专注与首要待办" : "还没添加 · 点此一键固定到手机桌面",
            true, v -> GrowWidget.requestPinOrShowGuide(m));
        addToggleRow(m, grpAppear, 0xFF63B8FF, "glass", "液态玻璃", "折射感毛玻璃卡片与悬浮底栏", m.liquidGlass, true, on -> {
            m.liquidGlass = on;
            Store.setLiquidGlass(m, on);
            m.home();
        });
        addToggleRow(m, grpAppear, 0xFF4BB8A9, "back", "预测性返回手势", "边缘侧滑返回时跟手缩放预览上一级", m.predictiveBack, false, on -> {
            m.predictiveBack = on;
            Store.setPredictiveBack(m, on);
            m.syncBackCallback();
        });

        // ---- GROUP 2: 专注与提醒 (All 1-Tap Direct Inline Pills!) ----
        groupTitle(m, "专注与提醒");
        LinearLayout grpFocus = glassGroup(m);

        // 2.1 默认专注时长 (Direct 1-Tap 5-Pill Strip)
        int defMins = Store.getDefaultFocusMins(m);
        addInlineHeader(m, grpFocus, 0xFF43B86A, "clock", "默认专注时长", "新建待办与快速专注的默认时长");
        int[] minVals = {15, 25, 35, 45, 60};
        String[] minLabels = {"15分", "25分", "35分", "45分", "60分"};
        int minSel = 1;
        for (int i = 0; i < minVals.length; i++) if (minVals[i] == defMins) { minSel = i; break; }
        addInlinePillStrip(m, grpFocus, minLabels, minSel, idx -> {
            Store.setDefaultFocusMins(m, minVals[idx]);
        });
        addIndentedDivider(m, grpFocus);

        final String curSound = Store.getAmbientSound(m);
        LinearLayout sndHead = addInlineHeader(m, grpFocus, 0xFFED9A3B, "sound", "专注音乐", AmbientAudio.labelOf(m, curSound) + "  ·  离线推荐与更多 ›");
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
        addSettingRow(m, grpFocus, 0xFF2B8A6E, "clock", "定时工作与截止提醒", WorkSchedule.summaryForProfile(m), true, v -> WorkSchedule.showCenterSheet(m));

        addSettingRow(m, grpFocus, 0xFF5C6CE6, "home", "自定义工作台", "调整待办页卡片和顺序", true, v -> HomeLayout.edit(m));
        int stTab = Math.max(0, Math.min(3, Store.getStartupTab(m)));
        addInlineHeader(m, grpFocus, 0xFF5C6CE6, "home", "启动首屏", "下次打开应用时默认进入");
        addInlinePillStrip(m, grpFocus, new String[]{"待办", "待办集", "统计", "手记"}, stTab, idx -> {
            Store.setStartupTab(m, idx);
        });
        addIndentedDivider(m, grpFocus);

        // 2.4 系统通知与精确闹钟
        boolean remOk = m.notifyOn() && Alarms.exact(m);
        addSettingRow(m, grpFocus, 0xFFEF8F2E, "bell", "系统通知与精确闹钟", remOk ? "已就绪 · 准点送达" : "未完整开启 · 点此一键配置", false, v -> TabTodo.showPermissionSheet(m));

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

        // Section 2: 5 Curated Online Focus Tracks
        m.text(box, "网络精选纯音乐 · 5 首（在线直连 · 断网自动回退）", 12.5f, m.SUB, true).setPadding(0, m.dp(10), 0, m.dp(8));
        addMusicGrid(m, box, AmbientAudio.ONLINE_TRACKS, 0, AmbientAudio.ONLINE_TRACKS.length, true, tracks, preview);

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

        CraftViews.SquircleIconView ic = new CraftViews.SquircleIconView(m, iconColor, glyph);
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

    static void addMiniPill(Main m, LinearLayout parent, String txt, int bg, int fg) {
        TextView tv = m.text(parent, txt, 11, fg, true);
        tv.setBackground(m.round(bg, 0, 10));
        tv.setPadding(m.dp(8), m.dp(3), m.dp(8), m.dp(3));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, m.dp(6), 0);
        tv.setLayoutParams(lp);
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

        CraftViews.SquircleIconView ic = new CraftViews.SquircleIconView(m, iconColor, glyph);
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

        CraftViews.SquircleIconView ic = new CraftViews.SquircleIconView(m, iconColor, glyph);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(m.dp(36), m.dp(36));
        icLp.setMargins(0, 0, m.dp(14), 0);
        row.addView(ic, icLp);

        LinearLayout mid = new LinearLayout(m);
        mid.setOrientation(LinearLayout.VERTICAL);
        row.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        m.text(mid, title, 15.5f, m.INK, false);
        m.text(mid, sub, 12, m.MUTED, false).setPadding(0, m.dp(2), 0, 0);

        final boolean[] state = {initial};
        CraftViews.GlassSwitchView sw = new CraftViews.GlassSwitchView(m, initial, 0xFF4CD964, m.HAIRLINE);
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

    static void showThemePicker(Main m) {
        showThemeStudioSheet(m);
    }

    /** Full Interactive Appearance & Theme Studio Sheet (Live Preview + System Mode + Base Palette + Accent Ink + Glass Opacity Slider) */
    static void showThemeStudioSheet(Main m) {
        if (m.isFinishing() || m.isDestroyed()) return;
        ScrollView sv = new ScrollView(m);
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(18));
        sv.addView(box);

        AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, true, true);
        fillThemeStudio(m, box, d);
        d.setOnDismissListener(dialog -> {
            if (!m.isFinishing() && !m.isDestroyed()) m.home();
        });
        m.trackDialog(d);
        d.show();
    }

    private static void fillThemeStudio(Main m, LinearLayout box, AlertDialog d) {
        m.text(box, "外观主题工作台", 18, m.INK, true);
        m.text(box, "实时调整深浅模式、纸本/流光材质、强调色与毛玻璃浓度", 12, m.MUTED, false)
            .setPadding(0, m.dp(4), 0, m.dp(12));

        // Live Preview Card inside Studio
        final LinearLayout previewCard = new LinearLayout(m);
        previewCard.setOrientation(LinearLayout.HORIZONTAL);
        previewCard.setGravity(Gravity.CENTER_VERTICAL);
        previewCard.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
        previewCard.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
        box.addView(previewCard, m.vParams(0, 14));

        LinearLayout pLeft = new LinearLayout(m);
        pLeft.setOrientation(LinearLayout.VERTICAL);
        previewCard.addView(pLeft, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        m.text(pLeft, "当前视觉预览 · " + m.th.name, 14.5f, m.INK, true);
        final TextView pSub = m.text(pLeft, "毛玻璃浓度 " + Store.getGlassOpacityPct(m) + "% · 液态流光渲染", 11.5f, m.MUTED, false);
        pSub.setPadding(0, m.dp(3), 0, 0);

        TextView pBadge = m.text(previewCard, "开始专注", 12, m.ON_ACCENT, true);
        pBadge.setBackground(m.round(m.ACCENT, 0, 12));
        pBadge.setPadding(m.dp(12), m.dp(7), m.dp(12), m.dp(7));

        Runnable reopenStudio = () -> {
            m.home();
            CraftViews.refreshGlassSheetSurface(d, m, m.th, m.liquidGlass);
            box.removeAllViews();
            fillThemeStudio(m, box, d);
        };

        // 1. 深浅跟随模式
        m.text(box, "深浅色模式", 13, m.SUB, true).setPadding(0, 0, 0, m.dp(6));
        LinearLayout modeRow = new LinearLayout(m);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(modeRow, m.vParams(0, 12));
        boolean followSys = Store.isFollowSystemTheme(m);
        String[] modeLabels = {"跟随系统", "手动浅色", "深色静夜"};
        int curMode = followSys ? 0 : (m.th.dark ? 2 : 1);
        for (int i = 0; i < 3; i++) {
            final int mi = i;
            boolean on = curMode == mi;
            Button mb = m.styledButton(modeRow, modeLabels[i], on ? m.ACCENT : m.RECESSED, on ? m.ON_ACCENT : m.SUB, 0, 12, 10, 8, v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (mi == 0) {
                    Store.setFollowSystemTheme(m, true);
                    m.applyTheme(Store.getThemeKey(m), false);
                } else if (mi == 1) {
                    String k = "night".equals(Store.getThemeKey(m)) ? "aurora" : Store.getThemeKey(m);
                    m.applyTheme(k, true);
                } else {
                    m.applyTheme("night", true);
                }
                reopenStudio.run();
            });
            mb.setTextSize(12);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 2) mlp.setMargins(0, 0, m.dp(7), 0);
            mb.setLayoutParams(mlp);
            CraftViews.attachPressScale(mb);
        }

        // 2. 四套基底材质
        m.text(box, "基底色彩材质", 13, m.SUB, true).setPadding(0, 0, 0, m.dp(6));
        LinearLayout baseRow = new LinearLayout(m);
        baseRow.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(baseRow, m.vParams(0, 12));
        for (int i = 0; i < Themes.ALL.length; i++) {
            final Themes item = Themes.ALL[i];
            boolean on = !followSys && item.key.equals(m.th.key);
            Button tb = m.styledButton(baseRow, item.name, on ? item.accent : item.swatch, on ? item.onAccent : m.INK,
                on ? 0 : m.HAIRLINE, 12, 6, 9, v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    m.applyTheme(item.key, true);
                    reopenStudio.run();
                });
            tb.setTextSize(11.5f);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < Themes.ALL.length - 1) tlp.setMargins(0, 0, m.dp(6), 0);
            tb.setLayoutParams(tlp);
            CraftViews.attachPressScale(tb);
        }

        // 3. 全局强调色盘
        m.text(box, "全局强调色", 13, m.SUB, true).setPadding(0, 0, 0, m.dp(6));
        HorizontalScrollView acHsv = new HorizontalScrollView(m);
        acHsv.setHorizontalScrollBarEnabled(false);
        LinearLayout acRow = new LinearLayout(m);
        acRow.setOrientation(LinearLayout.HORIZONTAL);
        acHsv.addView(acRow);
        box.addView(acHsv, m.vParams(0, 14));
        int curAcc = Store.getCustomAccent(m);
        for (int i = 0; i < Themes.ACCENT_COLORS.length; i++) {
            final int col = Themes.ACCENT_COLORS[i];
            boolean sel = curAcc == col;
            int bgCol = i == 0 ? (sel ? m.th.accent : m.RECESSED) : col;
            int fgCol = (i == 0 && !sel) ? m.SUB : Color.WHITE;
            Button ab = m.styledButton(acRow, (sel ? "✓ " : "") + Themes.ACCENT_NAMES[i], bgCol, fgCol, 0, 12, 11, 7, v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                Store.setCustomAccent(m, col);
                m.applyTheme(Store.getThemeKey(m), false);
                reopenStudio.run();
            });
            ab.setTextSize(11.5f);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.setMargins(0, 0, m.dp(6), 0);
            ab.setLayoutParams(alp);
            CraftViews.attachPressScale(ab);
        }

        // 4. 毛玻璃通透度实时滑块
        LinearLayout glHead = new LinearLayout(m);
        glHead.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(glHead, m.vParams(0, 4));
        TextView glTitle = m.text(glHead, "卡片毛玻璃浓度", 13, m.SUB, true);
        glTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView glVal = m.text(glHead, Store.getGlassOpacityPct(m) + "%", 12.5f, m.ACCENT, true);
        glVal.setFontFeatureSettings("tnum");

        SeekBar sbGlass = new SeekBar(m);
        sbGlass.setMax(33); // 65..98
        sbGlass.setProgress(Store.getGlassOpacityPct(m) - 65);
        sbGlass.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                int pct = 65 + progress;
                glVal.setText(pct + "%");
                pSub.setText("毛玻璃浓度 " + pct + "% · 液态流光渲染");
                if (fromUser) {
                    Store.setGlassOpacityPct(m, pct);
                    previewCard.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 18));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(sbGlass, m.vParams(0, 14));

        LinearLayout foot = new LinearLayout(m);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(foot);

        Button resetBtn = m.styledButton(foot, "恢复默认外观", m.RECESSED, m.SUB, 0, 14, 12, 10, v -> {
            Store.setFollowSystemTheme(m, false);
            Store.setCustomAccent(m, 0);
            Store.setGlassOpacityPct(m, 91);
            m.bgStyle = "aurora";
            Store.setBgStyle(m, "aurora");
            m.liquidGlass = true;
            Store.setLiquidGlass(m, true);
            m.applyTheme("aurora", true);
            d.dismiss();
            m.note("已恢复流光默认外观");
        });
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rLp.setMargins(0, 0, m.dp(10), 0);
        resetBtn.setLayoutParams(rLp);

        Button okBtn = m.styledButton(foot, "完成", m.ACCENT, m.ON_ACCENT, 0, 14, 14, 10, v -> d.dismiss());
        okBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        CraftViews.attachPressScale(okBtn);

    }

    static int detectActiveDockPack(Main m) {
        int v0 = Store.getDockIconVariant(m, 0);
        for (int i = 1; i < 5; i++) {
            if (Store.getDockIconVariant(m, i) != v0) return -1;
        }
        return v0;
    }

    /** Interactive 26dp Frosted Glass Sheet to customize Bottom Navigation Layout, Render Style, and Per-Tab Icons */
    static void showDockCustomizerSheet(Main m) {
        if (m.isFinishing() || m.isDestroyed()) return;
        ScrollView sv = new ScrollView(m);
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(18));
        sv.addView(box);

        AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, true, true);
        fillDockCustomizer(m, box, d);
        d.setOnDismissListener(dialog -> {
            if (!m.isFinishing() && !m.isDestroyed()) m.home();
        });
        m.trackDialog(d);
        d.show();
    }

    private static void fillDockCustomizer(Main m, LinearLayout box, AlertDialog d) {
        m.text(box, "底部导航与图标定制", 18, m.INK, true);
        m.text(box, "自由更换底栏 5 个标签的图标造型、质感与排列方式", 12, m.MUTED, false)
            .setPadding(0, m.dp(4), 0, m.dp(12));

        int curStyle = Store.getDockRenderStyle(m);
        int curLayout = Store.getDockLayoutMode(m);
        String[] tabNames = {"待办", "待办集", "统计", "手记", "我的"};

        // Live Mini Dock Preview Bar
        LinearLayout previewDock = new LinearLayout(m);
        previewDock.setOrientation(LinearLayout.HORIZONTAL);
        previewDock.setGravity(Gravity.CENTER_VERTICAL);
        previewDock.setBackground(CraftViews.glassCardBg(m, m.th, m.liquidGlass, 26));
        previewDock.setPadding(m.dp(6), m.dp(6), m.dp(6), m.dp(6));
        box.addView(previewDock, m.vParams(0, 14));

        for (int i = 0; i < 5; i++) {
            boolean on = (i == m.tab);
            boolean horiz = (curLayout == 1 && on);
            LinearLayout pi = new LinearLayout(m);
            pi.setOrientation(horiz ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            pi.setGravity(Gravity.CENTER);
            pi.setPadding(m.dp(4), m.dp(7), m.dp(4), m.dp(7));
            if (on) pi.setBackground(m.round(m.ACCENT_SOFT, 0, 20));
            CraftViews.DockIconView dic = new CraftViews.DockIconView(
                m, i, Store.getDockIconVariant(m, i), curStyle, on, on ? m.ACCENT : m.MUTED);
            LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(m.dp(20), m.dp(20));
            if (horiz) icLp.setMargins(0, 0, m.dp(5), 0);
            pi.addView(dic, icLp);
            if (curLayout == 0 || horiz) {
                TextView pl = m.text(pi, tabNames[i], horiz ? 11.5f : 10f, on ? m.ACCENT : m.MUTED, on);
                pl.setGravity(Gravity.CENTER);
                if (!horiz) pl.setPadding(0, m.dp(2), 0, 0);
            }
            previewDock.addView(pi, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT,
                curLayout == 1 ? (on ? 1.45f : 0.88f) : 1f));
        }

        Runnable reopen = () -> {
            m.home();
            CraftViews.refreshGlassSheetSurface(d, m, m.th, m.liquidGlass);
            box.removeAllViews();
            fillDockCustomizer(m, box, d);
        };

        // 1. Icon Render Texture (极简线性 | 饱满实心 | 双色琉璃)
        m.text(box, "图标渲染质感", 13, m.SUB, true).setPadding(0, 0, 0, m.dp(6));
        LinearLayout styleRow = new LinearLayout(m);
        styleRow.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(styleRow, m.vParams(0, 12));
        for (int i = 0; i < Store.DOCK_STYLE_NAMES.length; i++) {
            final int si = i;
            boolean on = curStyle == si;
            Button b = m.styledButton(styleRow, Store.DOCK_STYLE_NAMES[i], on ? m.ACCENT : m.RECESSED,
                on ? m.ON_ACCENT : m.SUB, 0, 12, 8, 8, v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    Store.setDockRenderStyle(m, si);
                    reopen.run();
                });
            b.setTextSize(12);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 2) lp.setMargins(0, 0, m.dp(7), 0);
            b.setLayoutParams(lp);
            CraftViews.attachPressScale(b);
        }

        // 2. Dock Layout Style (经典上下 | 灵动横排 | 极简纯图标)
        m.text(box, "底栏排版方式", 13, m.SUB, true).setPadding(0, 0, 0, m.dp(6));
        LinearLayout layoutRow = new LinearLayout(m);
        layoutRow.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(layoutRow, m.vParams(0, 14));
        for (int i = 0; i < Store.DOCK_LAYOUT_NAMES.length; i++) {
            final int li = i;
            boolean on = curLayout == li;
            Button b = m.styledButton(layoutRow, Store.DOCK_LAYOUT_NAMES[i], on ? m.ACCENT : m.RECESSED,
                on ? m.ON_ACCENT : m.SUB, 0, 12, 8, 8, v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    Store.setDockLayoutMode(m, li);
                    reopen.run();
                });
            b.setTextSize(12);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 2) lp.setMargins(0, 0, m.dp(7), 0);
            b.setLayoutParams(lp);
            CraftViews.attachPressScale(b);
        }

        // 3. Per-Tab Individual Icon Picker (5 Tabs x 4 Live Vector Preview Tiles!)
        m.text(box, "单独更换各栏图标（轻点即换）", 13, m.SUB, true).setPadding(0, 0, 0, m.dp(8));
        for (int tIdx = 0; tIdx < 5; tIdx++) {
            final int tabIdx = tIdx;
            int curVar = Store.getDockIconVariant(m, tabIdx);

            LinearLayout tGroup = new LinearLayout(m);
            tGroup.setOrientation(LinearLayout.VERTICAL);
            tGroup.setBackground(m.round(m.RECESSED, 0, 15));
            tGroup.setPadding(m.dp(12), m.dp(10), m.dp(12), m.dp(10));
            box.addView(tGroup, m.vParams(0, 8));

            m.text(tGroup, "「" + tabNames[tabIdx] + "」图标", 12.5f, m.INK, true).setPadding(m.dp(2), 0, 0, m.dp(7));

            LinearLayout optRow = new LinearLayout(m);
            optRow.setOrientation(LinearLayout.HORIZONTAL);
            tGroup.addView(optRow);

            for (int vIdx = 0; vIdx < 4; vIdx++) {
                final int var = vIdx;
                boolean sel = (curVar == var);
                LinearLayout tile = new LinearLayout(m);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setGravity(Gravity.CENTER);
                tile.setBackground(m.round(sel ? m.ACCENT_SOFT : m.ELEVATED, sel ? m.ACCENT : m.HAIRLINE, 12));
                tile.setPadding(m.dp(4), m.dp(8), m.dp(4), m.dp(7));
                tile.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    Store.setDockIconVariant(m, tabIdx, var);
                    reopen.run();
                });
                CraftViews.attachPressScale(tile);

                CraftViews.DockIconView prevIc = new CraftViews.DockIconView(
                    m, tabIdx, var, curStyle, sel, sel ? m.ACCENT : m.SUB);
                tile.addView(prevIc, new LinearLayout.LayoutParams(m.dp(21), m.dp(21)));

                TextView vLbl = m.text(tile, Store.DOCK_VARIANT_NAMES[tabIdx][var], 10.5f, sel ? m.ACCENT : m.SUB, sel);
                vLbl.setGravity(Gravity.CENTER);
                vLbl.setPadding(0, m.dp(4), 0, 0);

                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (vIdx < 3) tLp.setMargins(0, 0, m.dp(6), 0);
                optRow.addView(tile, tLp);
            }
        }

        LinearLayout foot = new LinearLayout(m);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(foot, m.vParams(6, 0));

        Button resetBtn = m.styledButton(foot, "恢复默认底栏", m.RECESSED, m.SUB, 0, 14, 12, 10, v -> {
            Store.setDockRenderStyle(m, 2);
            Store.setDockLayoutMode(m, 0);
            Store.applyDockPresetPack(m, 0);
            reopen.run();
            m.note("已恢复默认底部图标");
        });
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rLp.setMargins(0, 0, m.dp(10), 0);
        resetBtn.setLayoutParams(rLp);

        Button okBtn = m.styledButton(foot, "完成", m.ACCENT, m.ON_ACCENT, 0, 14, 14, 10, v -> d.dismiss());
        okBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        CraftViews.attachPressScale(okBtn);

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
        m.text(box, "本地优先的个人专注、定时工作与任务截止提醒工具。\n\n• 专注、任务、手记与定时工作计划 100% 存储在手机本地，无需注册登录\n• 支持每日/工作日定时工作闹钟，以及任务临近截止的多次提前预警\n• 支持跨设备导出/导入 JSON 备份（与 Windows 桌面端完全互通）\n• 6 首离线曲目来自 craftonautJP 与 Open Lo-Fi（CC0），5 首网络精选曲目来自 Incompetech（CC-BY 4.0），支持导入手机本地音频与 8 种自然环境音\n• 联网仅在手动「检查更新」或播放网络精选曲目时按需发起", 13.5f, m.SUB, false)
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
