package cn.grow.personal;

import android.app.AlertDialog;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.widget.LinearLayout;
import android.widget.RemoteViews;
import org.json.JSONObject;
import java.util.*;

/**
 * Native Home Screen Widget (Screenshot 1 "桌面小组件"):
 * Displays today's focus duration, streak, and top active task, with 1-tap Focus & Add Todo actions.
 */
public class GrowWidget extends AppWidgetProvider {

    static boolean isAdded(Context c) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(c);
            if (mgr == null) return false;
            int[] ids = mgr.getAppWidgetIds(new ComponentName(c, GrowWidget.class));
            return ids != null && ids.length > 0;
        } catch (Throwable e) {
            return false;
        }
    }

    static void requestPinOrShowGuide(Main m) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(m);
            ComponentName cn = new ComponentName(m, GrowWidget.class);
            if (Build.VERSION.SDK_INT >= 26 && mgr != null && mgr.isRequestPinAppWidgetSupported()) {
                boolean ok = mgr.requestPinAppWidget(cn, null, null);
                if (ok) {
                    m.note("请在系统弹窗中确认添加到主屏幕");
                    return;
                }
            }
        } catch (Throwable ignored) {}

        if (m.isFinishing() || m.isDestroyed()) return;
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(18));
        m.text(box, "添加桌面小组件", 17.5f, m.INK, true);
        m.text(box, "在手机桌面双指捏合或长按空白处 → 点击「窗口小工具 / 卡片」→ 找到「向内生长」，即可将 4×2 今日专注与快捷待办卡片摆上桌面。", 13.5f, m.SUB, false)
            .setPadding(0, m.dp(8), 0, m.dp(16));
        final AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, box, true, true);
        m.styledButton(box, "知道了", m.ACCENT, m.ON_ACCENT, 0, 14, 14, 11, v -> d.dismiss())
            .setLayoutParams(m.vParams(0, 0));
        m.trackDialog(d);
        d.show();
    }

    static void refreshAll(Context c) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(c);
            if (mgr == null) return;
            int[] ids = mgr.getAppWidgetIds(new ComponentName(c, GrowWidget.class));
            if (ids != null && ids.length > 0) {
                updateWidgets(c, mgr, ids);
            }
        } catch (Throwable ignored) {}
    }

    static void updateWidgets(Context c, AppWidgetManager mgr, int[] ids) {
        Store.GlobalStats gs = Store.computeGlobalStats(c, 0);
        ArrayList<JSONObject> active = TaskQueue.load(c, false);
        JSONObject topTask = active.isEmpty() ? null : active.get(0);
        int focusMins = Math.max(1, topTask != null
            ? topTask.optInt("focusMins", 25)
            : Store.getDefaultFocusMins(c));
        // Keep the duration compact at the minimum widget width. TalkBack reads the exact time.
        String duration = gs.todaySec > 0 && gs.todaySec < 60
            ? Store.formatSeconds(gs.todaySec)
            : Store.formatDurationCn(gs.todaySec / 60);
        if (gs.todaySec >= 3600) duration = duration.replace(" ", "").replace("分钟", "分");
        String titleTxt = "今日 " + duration;
        String metaTxt = "待办 " + active.size() + " · 连续 " + gs.streakDays + " 天";
        String taskTxt = topTask != null
            ? focusMins + " 分钟 · " + topTask.optString("title")
            : "自由专注 · " + focusMins + " 分钟";

        Intent openMain = new Intent(c, Main.class)
            .setData(Uri.parse("grow://widget/open"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent piMain = PendingIntent.getActivity(c, 10, openMain, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent openAdd = new Intent(c, Main.class)
            .setData(Uri.parse("grow://widget/add"))
            .putExtra("openNewTask", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent piAdd = PendingIntent.getActivity(c, 11, openAdd, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent openFocus = new Intent(c, FocusActivity.class)
            .setData(Uri.parse("grow://widget/focus"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("taskId", topTask != null ? topTask.optString("id") : "quick_focus")
            .putExtra("taskTitle", topTask != null ? topTask.optString("title") : "此刻自由专注")
            .putExtra("taskTopic", topTask != null ? topTask.optString("topic", "专注") : "专注")
            .putExtra("focusMins", focusMins)
            .putExtra("scene", topTask != null ? topTask.optInt("scene", 0) : 0);
        PendingIntent piFocus = PendingIntent.getActivity(c, 12, openFocus, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        JSONObject usage = new JSONObject();
        try { usage = new JSONObject(Store.usageDb(c).getString(Store.todayDate(),"{}")); }
        catch (Exception ignored) {}
        String share = usage.has("productivePct") || usage.has("leisurePct")
            ? "有效 "+ReviewSurface.pct(usage,"productivePct")+" · 刷屏 "+ReviewSurface.pct(usage,"leisurePct")
            : usage.has("totalMinutes") ? "用机 "+usage.optString("totalMinutes")+" 分" : "记用机";
        Intent openUsage = new Intent(c,Main.class).setData(Uri.parse("grow://widget/usage"))
            .putExtra("openUsage",true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent piUsage=PendingIntent.getActivity(c,13,openUsage,PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        for (int appWidgetId : ids) {
            RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.grow_widget);
            rv.setTextViewText(R.id.wg_today_mins, titleTxt);
            rv.setContentDescription(R.id.wg_today_mins, "今日已专注 " + Store.formatSeconds(gs.todaySec));
            rv.setTextViewText(R.id.wg_sub_meta, metaTxt);
            rv.setTextViewText(R.id.wg_top_task, taskTxt);
            rv.setTextViewText(R.id.wg_usage,share);
            rv.setOnClickPendingIntent(R.id.wg_usage,piUsage);
            rv.setOnClickPendingIntent(R.id.wg_root, piMain);
            rv.setOnClickPendingIntent(R.id.wg_btn_add, piAdd);
            rv.setOnClickPendingIntent(R.id.wg_btn_focus, piFocus);
            mgr.updateAppWidget(appWidgetId, rv);
        }
    }

    @Override public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        updateWidgets(context, appWidgetManager, appWidgetIds);
    }
}
