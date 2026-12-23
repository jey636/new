package cn.grow.personal;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import org.json.*;
import java.util.*;

public class Alarms extends BroadcastReceiver {
    static final String FIRE = "cn.grow.personal.FIRE", CHANNEL = "deadlines";
    static final String FOCUS_END = "cn.grow.personal.FOCUS_END";
    static final String WORK_FIRE = "cn.grow.personal.WORK_FIRE";
    static final String ACT_WORK_SNOOZE = "cn.grow.personal.ACT_WORK_SNOOZE";
    static final String ACT_DONE = "cn.grow.personal.ACT_DONE";
    static final String ACT_SNOOZE = "cn.grow.personal.ACT_SNOOZE";
    static final long LATE_LIMIT = 24L * 60 * 60 * 1000;

    static android.content.SharedPreferences db(Context c) { return c.getSharedPreferences("tasks", 0); }

    static boolean exact(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        try {
            AlarmManager am = c.getSystemService(AlarmManager.class);
            return am != null && am.canScheduleExactAlarms();
        } catch (Exception e) { return false; }
    }

    static String leadLabel(int minutes) {
        if (minutes % 1440 == 0) return (minutes / 1440) + " 天";
        if (minutes % 60 == 0) return (minutes / 60) + " 小时";
        return minutes + " 分钟";
    }

    static Intent intent(Context c, JSONObject t, int lead) throws JSONException {
        String id = t.getString("id"); long end = t.getLong("end");
        return new Intent(c, Alarms.class).setAction(FIRE).setData(Uri.parse("grow://alarm/" + id + "/" + end + "/" + lead))
            .putExtra("id", id).putExtra("end", end).putExtra("lead", lead);
    }

    static PendingIntent alarm(Context c, JSONObject t, int lead) throws JSONException {
        return PendingIntent.getBroadcast(c, 0, intent(c, t, lead), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** False when the system no longer holds this reminder's PendingIntent, e.g. after a force stop or a reboot. */
    static boolean registered(Context c, JSONObject t, int lead) throws JSONException {
        return PendingIntent.getBroadcast(c, 0, intent(c, t, lead), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_NO_CREATE) != null;
    }

    static void plan(Context c, JSONObject t, boolean cancel) throws JSONException {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        JSONArray leads = t.optJSONArray("leads");
        if (leads == null || leads.length() == 0) return;
        // Include the deadline without mutating the selected offsets.
        for (int j = -1; j < leads.length(); j++) {
            int n = j < 0 ? 0 : leads.getInt(j); long at = t.getLong("end") - 60000L * n;
            PendingIntent p = alarm(c, t, n);
            if (cancel || t.optBoolean("done") || !t.optBoolean("hasDeadline", true)) { am.cancel(p); p.cancel(); continue; }
            if (at <= System.currentTimeMillis()) continue;
            if (exact(c)) {
                try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p); continue; } catch (SecurityException ignored) {}
            }
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
        }
    }

    /** Re-registers every upcoming reminder and returns how many were missing from the system beforehand. */
    static int restore(Context c) {
        int missing = 0; long now = System.currentTimeMillis();
        for (Object value : db(c).getAll().values()) try {
            if (value == null) continue;
            JSONObject t = new JSONObject(value.toString());
            if (!t.optBoolean("done")) {
                JSONArray leads = t.optJSONArray("leads");
                if (leads != null) for (int j = 0; j < leads.length(); j++) {
                    int n = leads.getInt(j);
                    if (t.getLong("end") - 60000L * n > now && !registered(c, t, n)) missing++;
                }
            }
            plan(c, t, false);
        } catch (Exception ignored) {}
        WorkSchedule.restoreAll(c);
        return missing;
    }

    static void channel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(new NotificationChannel(CHANNEL, "任务结束提醒", NotificationManager.IMPORTANCE_HIGH));
    }

    static void cancelTaskNotifications(Context c, String id, JSONObject t) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.cancel(id, 0);
        JSONArray ls = t != null ? t.optJSONArray("leads") : null;
        if (ls != null) {
            for (int i = 0; i < ls.length(); i++) nm.cancel(id, ls.optInt(i));
        }
    }

    static PendingIntent scheduleFocusEnd(Context c, long target, String title, boolean rest) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return null;
        Intent end = new Intent(c, Alarms.class).setAction(FOCUS_END)
            .putExtra("title", title).putExtra("rest", rest).putExtra("target", target);
        PendingIntent alarm = PendingIntent.getBroadcast(c, 0, end, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_CANCEL_CURRENT);
        if (exact(c)) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, target, alarm);
                return alarm;
            } catch (SecurityException ignored) {}
        }
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, target, alarm);
        return alarm;
    }

    private static void focusFinished(Context c, Intent i) {
        if (android.os.SystemClock.elapsedRealtime() - i.getLongExtra("target", 0L) > LATE_LIMIT) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null || !nm.areNotificationsEnabled()) return;
        String channel = "focus_end";
        nm.createNotificationChannel(new NotificationChannel(channel, "专注与休息结束", NotificationManager.IMPORTANCE_HIGH));
        Intent launch = new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open = PendingIntent.getActivity(c, 5, launch, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notice = new Notification.Builder(c, channel)
            .setSmallIcon(R.drawable.ic_notify_sprout).setContentIntent(open).setAutoCancel(true)
            .setContentTitle(i.getBooleanExtra("rest", false) ? "休息结束" : "专注时间到")
            .setContentText(i.getStringExtra("title")).build();
        try { nm.notify("focus", 5, notice); } catch (SecurityException ignored) {}
    }

    @Override public void onReceive(Context c, Intent i) {
        if (i == null) return;
        String act = i.getAction();
        if (FOCUS_END.equals(act)) { focusFinished(c, i); return; }
        if (WORK_FIRE.equals(act)) { WorkSchedule.handleWorkAlarmFire(c, i); return; }
        if (ACT_WORK_SNOOZE.equals(act)) { WorkSchedule.handleWorkSnooze(c, i); return; }
        if (ACT_DONE.equals(act)) {
            try {
                String id = i.getStringExtra("id");
                if (id == null || id.isEmpty()) return;
                String raw = db(c).getString(id, null);
                if (raw == null) return;
                JSONObject t = new JSONObject(raw);
                if (t.optBoolean("done")) return;
                JSONObject copy = new JSONObject(t.toString()).put("done", true).put("completedAt", System.currentTimeMillis());
                if (!db(c).edit().putString(id, copy.toString()).commit()) return;
                plan(c, t, true);
                cancelTaskNotifications(c, id, t);
                GrowWidget.refreshAll(c);
            } catch (Exception ignored) {}
            return;
        }
        if (ACT_SNOOZE.equals(act)) {
            try {
                String id = i.getStringExtra("id");
                if (id == null || id.isEmpty()) return;
                String raw = db(c).getString(id, null);
                if (raw == null) return;
                JSONObject old = new JSONObject(raw);
                if (old.optBoolean("done")) return;
                long now = System.currentTimeMillis();
                long target = Math.max(now, old.optLong("end", now)) + 30 * 60000L;
                JSONArray oldLeads = old.optJSONArray("leads");
                JSONArray validLeads = new JSONArray();
                if (oldLeads != null) {
                    for (int k = 0; k < oldLeads.length(); k++) {
                        int m = oldLeads.optInt(k);
                        if (target - m * 60000L > now) validLeads.put(m);
                    }
                }
                if (validLeads.length() == 0) {
                    validLeads.put(5);
                    if (target - 5 * 60000L <= now) target = now + 15 * 60000L;
                }
                JSONObject updated = new JSONObject(old.toString()).put("end", target).put("leads", validLeads).put("done", false);
                plan(c, old, true);
                plan(c, updated, false);
                db(c).edit().putString(id, updated.toString()).commit();
                cancelTaskNotifications(c, id, old);
                GrowWidget.refreshAll(c);
            } catch (Exception ignored) {}
            return;
        }
        if (!FIRE.equals(act)) { AssistReceiver.schedule(c); restore(c); GrowWidget.refreshAll(c); return; }
        try {
            String id = i.getStringExtra("id");
            if (id == null || id.isEmpty()) return;
            JSONObject t = new JSONObject(db(c).getString(id, "{}"));
            long end = t.getLong("end"), now = System.currentTimeMillis(); int lead = i.getIntExtra("lead", -1);
            // Inexact or Doze-deferred alarms can arrive after the deadline: still tell the user, but not days later.
            if (t.optBoolean("done") || end != i.getLongExtra("end", 0) || now - end > LATE_LIMIT) return;
            if (!t.optBoolean("hasDeadline", true)) return;
            JSONArray ls = t.getJSONArray("leads"); boolean enabled = lead == 0 && ls.length() > 0;
            for (int j = 0; j < ls.length(); j++) enabled |= ls.getInt(j) == lead;
            if (!enabled) return;
            boolean late = now >= end || lead == 0;
            if (late && lead != 0 && registered(c, t, 0)) return;
            int notifyId = late ? 0 : lead;
            channel(c);

            Intent launch = new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent open = PendingIntent.getActivity(c, 0, launch, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

            // Action 1: Direct Focus
            Intent focusIn = new Intent(c, FocusActivity.class)
                .setData(Uri.parse("grow://focus/" + id))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("taskId", id)
                .putExtra("taskTitle", t.optString("title"))
                .putExtra("taskTopic", t.optString("topic", "专注"))
                .putExtra("focusMins", Math.max(1, t.optInt("focusMins", 25)))
                .putExtra("scene", t.optInt("scene", 0));
            PendingIntent piFocus = PendingIntent.getActivity(c, 1, focusIn, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

            // Action 2: Mark Done
            Intent doneIn = new Intent(c, Alarms.class).setAction(ACT_DONE)
                .setData(Uri.parse("grow://done/" + id)).putExtra("id", id);
            PendingIntent piDone = PendingIntent.getBroadcast(c, 2, doneIn, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

            // Action 3: Snooze +30m
            Intent snzIn = new Intent(c, Alarms.class).setAction(ACT_SNOOZE)
                .setData(Uri.parse("grow://snooze/" + id)).putExtra("id", id);
            PendingIntent piSnooze = PendingIntent.getBroadcast(c, 3, snzIn, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

            String rawTitle = t.getString("title");
            String notifTitle = late
                ? (now - end < 60000L ? "⏰ 任务已到截止时间：" + rawTitle : "⏰ 任务已超时：" + rawTitle)
                : "⏰ 即将截止：" + rawTitle;
            String text = late
                ? (now - end < 60000L ? "已到截止时间 " + Main.time(end) + "，完成后点「标记完成」或「顺延30分」" : "已过截止时间 " + Main.time(end))
                : "还剩 " + leadLabel(lead) + " 截止（" + Main.time(end) + "）· 点此专注或顺延";
            if (late) cancelTaskNotifications(c, id, t);
            Notification notice = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_notify_sprout)
                .setColor(0xFF3A7AFE)
                .setContentTitle(notifTitle)
                .setContentText(text)
                .addAction(new Notification.Action.Builder(null, "开始专注", piFocus).build())
                .addAction(new Notification.Action.Builder(null, "标记完成", piDone).build())
                .addAction(new Notification.Action.Builder(null, "顺延30分", piSnooze).build())
                .setAutoCancel(true)
                .setContentIntent(open)
                .build();
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm != null) nm.notify(id, notifyId, notice);
        } catch (Exception ignored) {}
    }
}
