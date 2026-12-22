package cn.grow.personal;

import android.app.AlertDialog;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.*;
import java.util.*;

final class HomeLayout {
    enum Block {
        PLAN("每日与长期规划"), STATS("今日进度"), COUNTDOWN("倒计时"), POOL("待领任务");
        final String label;
        Block(String label) { this.label = label; }
    }

    private static final String KEY = "homeBlocksV1";
    private final List<Block> order = new ArrayList<>();
    private final Set<Block> hidden = EnumSet.noneOf(Block.class);
    private Block first;

    HomeLayout(Main m) {
        Object saved = Store.settingsDb(m).getAll().get(KEY);
        if (saved instanceof String) {
            for (String token : ((String) saved).split(",")) {
                if (token.length() < 2) continue;
                try {
                    Block block = Block.valueOf(token.substring(1));
                    if (order.contains(block)) continue;
                    order.add(block);
                    if (token.startsWith("-")) hidden.add(block);
                    if (token.startsWith("^") && first == null) first = block;
                } catch (IllegalArgumentException ignored) {}
            }
        }
        for (Block b : Block.values()) if (!order.contains(b)) order.add(b);
        if (saved == null && PlanCenter.hasAgenda(m)) first = Block.PLAN;
    }

    private String encode() {
        List<String> items = new ArrayList<>();
        for (Block b : order) items.add((hidden.contains(b) ? "-" : b == first ? "^" : "+") + b.name());
        return TextUtils.join(",", items);
    }

    void render(boolean beforeTasks, Map<Block, Runnable> sections) {
        for (Block b : order) {
            Runnable draw = sections.get(b);
            if (draw != null && !hidden.contains(b) && (b == first) == beforeTasks) draw.run();
        }
    }

    static void edit(Main m) { new HomeLayout(m).show(m); }

    private void preset(Main m, int choice) {
        order.clear();
        Collections.addAll(order, Block.values());
        hidden.clear();
        first = choice == 2 ? Block.PLAN : null;
        if (choice == 1) hidden.addAll(order);
        paint(m);
    }

    private LinearLayout rows;
    private Button[] presets;
    private void show(Main m) {
        LinearLayout panel = new LinearLayout(m);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(m.dp(16), m.dp(4), m.dp(16), m.dp(12));
        AlertDialog dialog = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, panel, true, true);
        m.text(panel, "自定义工作台", 20, m.INK, true);
        m.text(panel, "点名称显示或隐藏，置顶的卡片会排在任务前。", 13, m.SUB, false)
            .setPadding(0, m.dp(6), 0, m.dp(10));
        LinearLayout bar = new LinearLayout(m);
        panel.addView(bar, m.vParams(0, 9));
        presets = new Button[3];
        String[] titles = {"默认布局", "仅看任务", "计划优先"};
        for (int i = 0; i < titles.length; i++) {
            int choice = i;
            Button b = m.styledButton(bar, titles[i], m.RECESSED, m.INK, 0, 12, 2, 8, v -> preset(m, choice));
            b.setMinimumHeight(m.dp(46));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) size.leftMargin = m.dp(5);
            b.setLayoutParams(size);
            presets[i] = b;
        }
        ScrollView scroller = new ScrollView(m);
        rows = new LinearLayout(m);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroller.addView(rows);
        panel.addView(scroller, new LinearLayout.LayoutParams(-1, -2, 1));
        LinearLayout footer = new LinearLayout(m);
        panel.addView(footer, m.vParams(10, 0));
        Button cancel = m.styledButton(footer, "取消", m.RECESSED, m.SUB, 0, 14, 20, 10, v -> dialog.dismiss());
        cancel.setMinimumHeight(m.dp(48));
        Button apply = m.styledButton(footer, "应用布局", m.ACCENT, m.ON_ACCENT, 0, 14, 12, 10, v -> {
            Store.settingsDb(m).edit().putString(KEY, encode()).apply();
            dialog.dismiss();
            if (m.tab == 0) m.activeScroll.scrollTo(0, 0);
            m.home();
        });
        LinearLayout.LayoutParams saveSize = new LinearLayout.LayoutParams(0, -2, 1);
        saveSize.leftMargin = m.dp(8);
        apply.setLayoutParams(saveSize);
        apply.setMinimumHeight(m.dp(48));
        paint(m);
        m.trackDialog(dialog);
        dialog.show();
    }

    private void paint(Main m) {
        boolean original = order.equals(Arrays.asList(Block.values()));
        int choice = hidden.size() == order.size() ? 1 : !hidden.isEmpty() || !original ? -1 :
            first == Block.PLAN ? 2 : first == null ? 0 : -1;
        for (int i = 0; i < presets.length; i++) {
            boolean on = choice == i;
            presets[i].setSelected(on);
            presets[i].setBackground(m.ripple(on ? m.ACCENT_SOFT : m.RECESSED, on ? m.ACCENT : 0, 12, 0x22808080));
        }
        rows.removeAllViews();
        for (Block b : order) {
            int index = order.indexOf(b);
            boolean visible = !hidden.contains(b), pinned = b == first;
            LinearLayout row = new LinearLayout(m);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(m.round(m.RECESSED, 0, 14));
            rows.addView(row, m.vParams(3, 3));
            Button label = m.styledButton(row, (visible ? "✓  " : "○  ") + b.label, 0, visible ? m.INK : m.SUB, 0, 12, 7, 10, v -> {
                if (visible) hidden.add(b); else hidden.remove(b);
                if (pinned) first = null;
                paint(m);
            });
            label.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            label.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            label.setMinimumHeight(m.dp(52));
            label.setSelected(visible);
            label.setContentDescription((visible ? "隐藏" : "显示") + b.label);
            Button pin = m.styledButton(row, pinned ? "已置顶" : "置顶", pinned ? m.ACCENT_SOFT : 0,
                pinned ? m.ACCENT : m.SUB, 0, 11, 4, 8, v -> {
                    first = pinned ? null : b;
                    hidden.remove(b);
                    paint(m);
                });
            pin.setMinimumHeight(m.dp(48));
            pin.setMinimumWidth(m.dp(48));
            pin.setContentDescription((pinned ? "取消置顶" : "置顶") + b.label);
            pin.setSelected(pinned);
            for (int step : new int[]{-1, 1}) {
                int dest = index + step;
                Button move = m.styledButton(row, step < 0 ? "↑" : "↓", 0, m.INK, 0, 10, 0, 8, v -> {
                    Collections.swap(order, index, dest);
                    paint(m);
                });
                move.setTextSize(19);
                move.setContentDescription((step < 0 ? "上移" : "下移") + b.label);
                move.setLayoutParams(new LinearLayout.LayoutParams(m.dp(44), m.dp(48)));
                move.setEnabled(dest >= 0 && dest < order.size());
                if (!move.isEnabled()) move.setAlpha(.25f);
            }
        }
    }
}
