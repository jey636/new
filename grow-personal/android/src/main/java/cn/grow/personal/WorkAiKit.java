package cn.grow.personal;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.UUID;

/**
 * Practical Workplace Toolkit:
 * 7-Day Work Drain vs Software/Machine Replacement Ledger + Whitelist Colleague Comparison Sheet.
 */
public class WorkAiKit {

    static String workAuditSummary(Context c) {
        String today = Store.todayDate();
        String start = Store.shiftDate(today, -6);
        int drains = 0, replaced = 0;
        for (JSONObject it : Store.loadWorkAudit(c)) {
            String d = it.optString("date", "");
            if (d.compareTo(start) < 0 || d.compareTo(today) > 0) continue;
            if ("replaced".equals(it.optString("kind"))) replaced++;
            else drains++;
        }
        if (drains == 0 && replaced == 0) return "记录一周最耗神与被软件替代的环节，生成同事对照单";
        return "近 7 天耗神 " + drains + " 项 · 软件/机器替代 " + replaced + " 项 · 可导出同事对照单";
    }

    static void suggestions(Main m){
        String day=Store.todayDate();
        LinearLayout holder=new LinearLayout(m);
        holder.setOrientation(LinearLayout.VERTICAL);
        m.page.addView(holder,m.vParams(0,0));
        Context app=m.getApplicationContext();
        AssistReceiver.WORK.execute(()->{
            try{
                java.util.List<WorkCandidates.Pick> picks=WorkCandidates.find(app,day);
                m.runOnUiThread(()->{
                    if(m.isFinishing()||m.isDestroyed()||holder.getParent()!=m.page||m.tab!=6
                            ||!day.equals(Store.todayDate())||picks.isEmpty())return;
                    m.text(holder,"哪些环节值得简化？",16,m.INK,true).setLayoutParams(m.vParams(16,2));
                    m.text(holder,"近 7 天的未完任务。点一项预填，确认后才记账。",12,m.SUB,false);
                    for(WorkCandidates.Pick p:picks){
                        LinearLayout card=TabAnalytics.frostedCard(m,holder);
                        m.text(card,p.stage+"   ›",16,m.INK,true);
                        m.text(card,p.reason(),12,m.SUB,false).setLayoutParams(m.vParams(4,0));
                        card.setContentDescription("核对耗神候选 "+p.stage+"，"+p.reason());
                        card.setFocusable(true);
                        card.setOnClickListener(v->showWorkAuditSheet(m,p));
                    }
                });
            }catch(Exception error){
                m.runOnUiThread(()->{
                    if(!m.isFinishing()&&!m.isDestroyed()&&holder.getParent()==m.page&&m.tab==6)
                        m.text(holder,"候选暂时不可用，仍可手动记账。",13,m.SUB,false);
                });
            }
        });
    }

    static void showWorkAuditSheet(Main m) { showWorkAuditSheet(m,null); }

    private static void showWorkAuditSheet(Main m,WorkCandidates.Pick pick) {
        if (m.isFinishing() || m.isDestroyed()) return;
        ScrollView sv = new ScrollView(m);
        final LinearLayout root = new LinearLayout(m);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(m.dp(18), m.dp(8), m.dp(18), m.dp(20));
        sv.addView(root);

        final AlertDialog dlg = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, true, true);
        final String[] kindState = {"draining"};
        final int[] levelState = {2};
        final String[] minsState = {pick==null?"30":"0"};
        final String[] noteDraft = {""};
        final String[] stageDraft = {pick==null?"":pick.stage};
        final String[] causeDraft = {""};

        final Runnable[] renderRef = new Runnable[1];
        renderRef[0] = () -> {
            root.removeAllViews();
            String today = Store.todayDate();
            String startDay = Store.shiftDate(today, -6);
            ArrayList<JSONObject> all = Store.loadWorkAudit(m);
            ArrayList<JSONObject> weekItems = new ArrayList<>();
            int drainCnt = 0, repCnt = 0, drainMins = 0, repMins = 0;
            for (JSONObject it : all) {
                String d = it.optString("date", "");
                if (d.compareTo(startDay) >= 0 && d.compareTo(today) <= 0) {
                    weekItems.add(it);
                    if ("replaced".equals(it.optString("kind"))) {
                        repCnt++;
                        repMins += it.optInt("weeklyMins", 0);
                    } else {
                        drainCnt++;
                        drainMins += it.optInt("weeklyMins", 0);
                    }
                }
            }

            LinearLayout head = new LinearLayout(m);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView title = m.text(head, "一周工作耗神与替代对照", 19, m.INK, true);
            title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            Button closeBtn = m.styledButton(head, "关闭", m.RECESSED, m.SUB, 0, 12, 12, 7, v -> dlg.dismiss());
            closeBtn.setMinimumHeight(m.dp(40));
            root.addView(head);

            TextView sub = m.text(root,
                "近 7 天（" + startDay.substring(5) + "–" + today.substring(5) + "）：耗神 "
                    + drainCnt + " 项（" + drainMins + " 分） · 软件/机器替代 " + repCnt + " 项（省 " + repMins + " 分）",
                12.5f, m.SUB, false);
            sub.setFontFeatureSettings("tnum");
            sub.setPadding(0, m.dp(4), 0, m.dp(10));

            if(pick!=null && stageDraft[0].equals(pick.stage)){
                m.text(root,pick.reason()+"\n专注时间不计作耗时。未估算可填 0。",13,m.SUB,false)
                    .setLayoutParams(m.vParams(0,10));
            }

            // Entry form card
            LinearLayout form = new LinearLayout(m);
            form.setOrientation(LinearLayout.VERTICAL);
            form.setBackground(m.round(m.RECESSED, 0, 16));
            form.setPadding(m.dp(14), m.dp(12), m.dp(14), m.dp(12));
            root.addView(form, m.vParams(0, 12));

            LinearLayout kindRow = new LinearLayout(m);
            kindRow.setBackground(m.round(m.CANVAS, m.HAIRLINE, 12));
            kindRow.setPadding(m.dp(3), m.dp(3), m.dp(3), m.dp(3));
            form.addView(kindRow, m.vParams(0, 8));
            String[][] kinds = {{"draining", "最耗神环节"}, {"replaced", "被软件/机器替代"}};
            for (String[] k : kinds) {
                boolean on = k[0].equals(kindState[0]);
                Button kb = m.styledButton(kindRow, k[1], on ? m.ELEVATED : Color.TRANSPARENT,
                    on ? m.INK : m.SUB, on ? m.HAIRLINE : 0, 10, 8, 7, v -> {
                        kindState[0] = k[0];
                        renderRef[0].run();
                    });
                kb.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
                kb.setMinimumHeight(m.dp(40));
            }

            boolean isRep = "replaced".equals(kindState[0]);
            String[] presets = isRep
                ? new String[]{"脚本批处理表格", "模板自动汇总", "系统准点提醒", "规则自动校验"}
                : new String[]{"跨表手工核对", "多群反复对齐口径", "重复格式搬运", "频繁上下文打断"};
            HorizontalScrollView pScroll = new HorizontalScrollView(m);
            pScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout pRow = new LinearLayout(m);
            pScroll.addView(pRow);
            form.addView(pScroll, m.vParams(0, 8));

            final EditText etStage = new EditText(m);
            etStage.setSingleLine(true);
            etStage.setTextColor(m.INK);
            etStage.setHintTextColor(m.MUTED);
            etStage.setHint(isRep ? "哪个工作环节已被软件或机器接管？" : "哪个工作环节最耗费心力？");
            etStage.setText(stageDraft[0]);
            etStage.setTextSize(14.5f * m.fontScale);
            etStage.setBackground(m.round(m.ELEVATED, m.HAIRLINE, 11));
            etStage.setPadding(m.dp(12), m.dp(10), m.dp(12), m.dp(10));
            form.addView(etStage, m.vParams(0, 7));

            for (String pr : presets) {
                Button chip = m.styledButton(pRow, "＋ " + pr, m.ELEVATED, m.SUB, m.HAIRLINE, 10, 9, 5, v -> {
                    etStage.setText(pr);
                    etStage.setSelection(pr.length());
                    stageDraft[0] = pr;
                });
                chip.setTextSize(11.5f * m.fontScale);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
                clp.rightMargin = m.dp(6);
                chip.setLayoutParams(clp);
            }

            final EditText etCause = new EditText(m);
            etCause.setSingleLine(true);
            etCause.setTextColor(m.INK);
            etCause.setHintTextColor(m.MUTED);
            etCause.setHint(isRep ? "替代软件 / 脚本 / 自动化方式（选填）" : "耗神原因（如手工核对、口径不清，选填）");
            etCause.setText(causeDraft[0]);
            etCause.setTextSize(13.5f * m.fontScale);
            etCause.setBackground(m.round(m.ELEVATED, m.HAIRLINE, 11));
            etCause.setPadding(m.dp(12), m.dp(9), m.dp(12), m.dp(9));
            form.addView(etCause, m.vParams(0, 8));

            etStage.addTextChangedListener(new SimpleWatcher(s -> stageDraft[0] = s));
            etCause.addTextChangedListener(new SimpleWatcher(s -> causeDraft[0] = s));

            LinearLayout metaRow = new LinearLayout(m);
            metaRow.setGravity(Gravity.CENTER_VERTICAL);
            form.addView(metaRow, m.vParams(0, 8));
            String[] lvLabels = isRep ? new String[]{"局部辅助", "大半替代", "完全替代"} : new String[]{"轻度", "明显耗神", "极耗神"};
            for (int i = 1; i <= 3; i++) {
                final int lv = i;
                boolean on = levelState[0] == lv;
                Button lb = m.styledButton(metaRow, lvLabels[i - 1], on ? m.ACCENT_SOFT : m.ELEVATED,
                    on ? m.ACCENT : m.SUB, on ? m.ACCENT : m.HAIRLINE, 9, 8, 5, v -> {
                        levelState[0] = lv;
                        renderRef[0].run();
                    });
                lb.setTextSize(11.5f * m.fontScale);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0,-2,1);
                llp.rightMargin = m.dp(5);
                lb.setLayoutParams(llp);
            }
            LinearLayout timeRow=new LinearLayout(m);
            timeRow.setGravity(Gravity.CENTER_VERTICAL);
            form.addView(timeRow,m.vParams(0,8));
            m.text(timeRow,isRep?"每周节省（分钟）":"每周耗时（分钟）",13,m.SUB,false)
                .setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            final EditText etMins = new EditText(m);
            etMins.setSingleLine(true);
            etMins.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            etMins.setText(minsState[0]);
            etMins.setTextColor(m.INK);
            etMins.setTextSize(13f * m.fontScale);
            etMins.setGravity(Gravity.CENTER);
            etMins.setBackground(m.round(m.ELEVATED, m.HAIRLINE, 9));
            etMins.setPadding(m.dp(8), m.dp(6), m.dp(8), m.dp(6));
            etMins.addTextChangedListener(new SimpleWatcher(s -> minsState[0] = s));
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(m.dp(58), -2);
            mlp.leftMargin = m.dp(5);
            timeRow.addView(etMins, mlp);

            LinearLayout actRow = new LinearLayout(m);
            actRow.setGravity(Gravity.CENTER_VERTICAL);
            form.addView(actRow);
            Button noteBtn = m.styledButton(actRow, noteDraft[0].isEmpty() ? "⤢ 补充备注" : "⤢ 已写备注",
                m.ELEVATED, m.SUB, m.HAIRLINE, 11, 11, 8, v -> {
                    SpaciousWriter.Config cfg = new SpaciousWriter.Config();
                    cfg.headerLabel = "环节补充说明（默认不入同事对照单）";
                    cfg.initialBody = noteDraft[0];
                    cfg.bodyHint = "可记下具体复现场景或改进想法；导出同事对照单时默认隐藏此备注。";
                    SpaciousWriter.open(m, m.th, m.fontScale, cfg, (t, b) -> {
                        noteDraft[0] = b == null ? "" : b.trim();
                        renderRef[0].run();
                    }, null);
                });
            noteBtn.setMinimumHeight(m.dp(42));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-2, -2);
            nlp.rightMargin = m.dp(8);
            noteBtn.setLayoutParams(nlp);

            Button addBtn = m.styledButton(actRow, "记入本周账本", m.ACCENT, m.ON_ACCENT, 0, 11, 14, 9, v -> {
                String stg = etStage.getText().toString().trim();
                if(pick!=null && stg.equals(pick.stage)){
                    String day=Store.todayDate(),cut=Store.shiftDate(day,-6);
                    for(JSONObject prior:Store.loadWorkAudit(m)){
                        String d=prior.optString("date");
                        if(d.compareTo(cut)>=0 && d.compareTo(day)<=0 && stg.equals(prior.optString("stage"))){
                            m.note("近 7 天已有这个环节");return;
                        }
                    }
                }
                if (stg.isEmpty()) {
                    m.note("请先填写工作环节名称");
                    return;
                }
                String minutes=etMins.getText().toString().trim();
                if(!minutes.matches("[0-9]{0,4}") || (!minutes.isEmpty() && Integer.parseInt(minutes)>2400)){
                    etMins.setError("请输入 0 至 2400 分钟");return;
                }
                int mins=minutes.isEmpty()?0:Integer.parseInt(minutes);
                try {
                    JSONObject item = new JSONObject()
                        .put("id", "wa_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8))
                        .put("date", Store.todayDate())
                        .put("weekStart", Store.weekStartOf(Store.todayDate()))
                        .put("kind", kindState[0])
                        .put("stage", stg)
                        .put("toolOrCause", etCause.getText().toString().trim())
                        .put("weeklyMins", mins)
                        .put("intensity", levelState[0])
                        .put("note", noteDraft[0])
                        .put("createdAt", System.currentTimeMillis())
                        .put("updatedAt", System.currentTimeMillis());
                    if (!Store.saveWorkAuditItem(m, item)) {
                        m.note("保存失败，请检查存储空间");
                        return;
                    }
                    stageDraft[0] = "";
                    causeDraft[0] = "";
                    noteDraft[0] = "";
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    m.note("已记入近 7 天工作环节账本");
                    if(m.tab==6)m.home();
                    if(pick!=null)dlg.dismiss();else renderRef[0].run();
                } catch (JSONException ignored) {}
            });
            addBtn.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            addBtn.setMinimumHeight(m.dp(42));

            // Primary comparison export button
            Button cmpBtn = m.styledButton(root, "生成同事对照单（复制发给同事对照） ›", m.ACCENT_SOFT, m.ACCENT, 0, 12, 14, 10,
                v -> showColleaguePreviewSheet(m, all));
            cmpBtn.setLayoutParams(m.vParams(0, 12));
            cmpBtn.setMinimumHeight(m.dp(44));

            // List of recorded items in the 7-day window
            m.text(root, "近 7 天记录（轻点可转为今日待办或删除）", 12.5f, m.MUTED, true)
                .setPadding(m.dp(2), 0, 0, m.dp(6));
            if (weekItems.isEmpty()) {
                TextView emp = m.text(root, "本周还没有记录。遇到耗神卡点或省力工具时随手记一笔，周末即可一键导出与同事对照。", 13f, m.SUB, false);
                emp.setBackground(m.round(m.ELEVATED, m.HAIRLINE, 14));
                emp.setPadding(m.dp(14), m.dp(14), m.dp(14), m.dp(14));
            } else {
                LinearLayout listCard = new LinearLayout(m);
                listCard.setOrientation(LinearLayout.VERTICAL);
                listCard.setBackground(m.round(m.ELEVATED, m.HAIRLINE, 15));
                root.addView(listCard);
                for (int i = 0; i < weekItems.size(); i++) {
                    final JSONObject it = weekItems.get(i);
                    if (i > 0) {
                        View div = new View(m);
                        div.setBackgroundColor(m.HAIRLINE);
                        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, 1);
                        dlp.setMargins(m.dp(14), 0, m.dp(14), 0);
                        listCard.addView(div, dlp);
                    }
                    LinearLayout row = new LinearLayout(m);
                    row.setOrientation(LinearLayout.VERTICAL);
                    row.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
                    boolean rep = "replaced".equals(it.optString("kind"));
                    String tag = rep ? "软件/机器替代" : "耗神环节";
                    TextView top = m.text(row, tag + "  ·  约 " + it.optInt("weeklyMins", 30) + " 分钟/周  ·  " + it.optString("date").substring(5),
                        11.5f, rep ? m.ACCENT : m.AMBER_INK, true);
                    top.setFontFeatureSettings("tnum");
                    TextView st = m.text(row, it.optString("stage"), 15f, m.INK, true);
                    st.setPadding(0, m.dp(3), 0, 0);
                    String tc = it.optString("toolOrCause", "").trim();
                    if (!tc.isEmpty()) {
                        TextView tvTc = m.text(row, (rep ? "工具：" : "卡点：") + tc, 12.5f, m.SUB, false);
                        tvTc.setMaxLines(2);
                        tvTc.setEllipsize(TextUtils.TruncateAt.END);
                        tvTc.setPadding(0, m.dp(2), 0, 0);
                    }
                    row.setOnClickListener(v -> {
                        String[] opts = {"转为今日改进待办", "删除此条记录", "取消"};
                        AlertDialog menu = CraftViews.createGlassMenu(m, m.th, m.liquidGlass, it.optString("stage"), opts, -1, w -> {
                            if (w == 0) {
                                try {
                                    String rawTitle = (rep ? "复用固化：" : "优化减负：") + it.optString("stage");
                                    if (rawTitle.length() > 100) rawTitle = rawTitle.substring(0, 100);
                                    for(JSONObject old:TaskQueue.load(m,true)){
                                        if(Store.todayDate().equals(old.optString("plannedDate"))&&rawTitle.equals(old.optString("title"))){
                                            m.note("今日已有这条改进待办");return;
                                        }
                                    }
                                    TaskQueue.capture(m, rawTitle, TaskQueue.Placement.END, "", "", Store.todayDate());
                                    dlg.dismiss();
                                    m.note("已加入今日待办");
                                    m.home();
                                } catch (Exception e) { m.note(e.getMessage()); }
                            } else if (w == 1) {
                                if (!Store.deleteWorkAuditItem(m, it.optString("id"))) {
                                    m.note("删除未能保存，请检查存储空间");
                                    return;
                                }
                                if(m.tab==6)m.home();
                                renderRef[0].run();
                            }
                        });
                        m.registerDialog(menu);
                        menu.show();
                    });
                    listCard.addView(row);
                }
            }
        };

        renderRef[0].run();
        m.registerDialog(dlg);
        dlg.show();
    }

    static void showColleaguePreviewSheet(Main m, ArrayList<JSONObject> allItems) {
        if (m.isFinishing() || m.isDestroyed()) return;
        ScrollView sv = new ScrollView(m);
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(18), m.dp(8), m.dp(18), m.dp(18));
        sv.addView(box);

        final AlertDialog dlg = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, true, true);
        final boolean[] includeNotes = {false};

        m.text(box, "同事对照单预览", 18, m.INK, true);
        m.text(box, "默认只列出环节、程度和时间。分享前请检查环节名是否含有私人信息。", 12f, m.SUB, false)
            .setPadding(0, m.dp(4), 0, m.dp(10));

        final TextView preview = new TextView(m);
        preview.setTextColor(m.INK);
        preview.setTextSize(13f * m.fontScale);
        preview.setLineSpacing(m.dp(3), 1.24f);
        preview.setTextIsSelectable(true);
        preview.setBackground(m.round(m.RECESSED, m.HAIRLINE, 12));
        preview.setPadding(m.dp(12), m.dp(10), m.dp(12), m.dp(10));

        final Button toggleNote = m.styledButton(box, "○ 附带原因、工具和备注", m.RECESSED, m.SUB, 0, 10, 12, 8, null);
        toggleNote.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        toggleNote.setLayoutParams(m.vParams(0, 8));

        Runnable refreshText = () -> {
            preview.setText(Store.buildColleagueComparisonText(allItems, Store.todayDate(), includeNotes[0]));
            toggleNote.setText(includeNotes[0] ? "✓ 已附带原因、工具和备注，点击隐藏" : "○ 附带原因、工具和备注");
            toggleNote.setTextColor(includeNotes[0] ? m.AMBER_INK : m.SUB);
            toggleNote.setBackground(m.round(includeNotes[0] ? m.AMBER_BG : m.RECESSED, 0, 10));
        };
        toggleNote.setOnClickListener(v -> {
            includeNotes[0] = !includeNotes[0];
            refreshText.run();
        });
        refreshText.run();
        box.addView(preview, m.vParams(0, 12));

        LinearLayout actions = new LinearLayout(m);
        box.addView(actions);
        Button editPaper = m.styledButton(actions, "全屏微调", m.RECESSED, m.INK, 0, 12, 12, 10, v -> {
            String cur = preview.getText().toString();
            dlg.dismiss();
            SpaciousWriter.Config cfg = new SpaciousWriter.Config();
            cfg.headerLabel = "微调同事对照单";
            cfg.saveLabel = "复制文本";
            cfg.initialBody = cur;
            SpaciousWriter.open(m, m.th, m.fontScale, cfg, (t, body) -> copyToClipboard(m, body, "已复制同事对照单，可直接发给同事核对"), null);
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, -2, 1f);
        elp.rightMargin = m.dp(8);
        editPaper.setLayoutParams(elp);
        editPaper.setMinimumHeight(m.dp(46));

        Button copyBtn = m.styledButton(actions, "复制对照单给同事", m.ACCENT, m.ON_ACCENT, 0, 12, 14, 10, v -> {
            copyToClipboard(m, preview.getText().toString(), "已复制同事对照单（不含私人手记与日程）");
            dlg.dismiss();
        });
        copyBtn.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1.4f));
        copyBtn.setMinimumHeight(m.dp(46));

        m.registerDialog(dlg);
        dlg.show();
    }

    private static void copyToClipboard(Main m, String text, String toast) {
        String safe=AiBridge.cleanForSharing(text);
        if(safe.isEmpty()){m.note("清洗后没有可复制的文字");return;}
        android.content.ClipboardManager cm = m.getSystemService(android.content.ClipboardManager.class);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("colleague_comparison",safe));
            m.note(safe.equals(text)?toast:"已剥离敏感内容并复制");
        } else {
            m.note("无法访问系统剪贴板");
        }
    }

    private static final class SimpleWatcher implements android.text.TextWatcher {
        interface OnText { void accept(String s); }
        private final OnText cb;
        SimpleWatcher(OnText cb) { this.cb = cb; }
        @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
        @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
        @Override public void afterTextChanged(android.text.Editable s) { cb.accept(s == null ? "" : s.toString()); }
    }
}
