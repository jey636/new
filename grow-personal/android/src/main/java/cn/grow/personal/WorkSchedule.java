package cn.grow.personal;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

/**
 * Scheduled Work Alarms & Approaching-Deadline Alert Center:
 * - Recurring daily / weekday / one-shot work alarms backed by exact AlarmManager.
 * - Live approaching-deadline radar that surfaces overdue & <24h work tasks and
 *   appends deadline warnings directly inside scheduled work notifications.
 */
public class WorkSchedule {
    static final String PREFS = "work_schedule";
    static final String WORK_CHANNEL = "work_schedule";

    static SharedPreferences db(Context c) {
        return c.getSharedPreferences(PREFS, 0);
    }

    static ArrayList<JSONObject> loadAll(Context c) {
        ArrayList<JSONObject> list = new ArrayList<>();
        Map<String, ?> all = db(c).getAll();
        for (Object v : all.values()) {
            if (v == null) continue;
            try { list.add(new JSONObject(v.toString())); } catch (Exception ignored) {}
        }
        list.sort((a, b) -> {
            int ma = a.optInt("hour", 9) * 60 + a.optInt("minute", 0);
            int mb = b.optInt("hour", 9) * 60 + b.optInt("minute", 0);
            if (ma != mb) return Integer.compare(ma, mb);
            return a.optString("title").compareTo(b.optString("title"));
        });
        return list;
    }

    static int enabledCount(Context c) {
        int n = 0;
        for (JSONObject o : loadAll(c)) if (o.optBoolean("enabled", true)) n++;
        return n;
    }

    static boolean save(Context c, JSONObject item) {
        try {
            String id = item.getString("id");
            if (!db(c).edit().putString(id, item.toString()).commit()) return false;
            planAlarm(c, item, !item.optBoolean("enabled", true));
            return true;
        } catch (Exception e) { return false; }
    }

    static void delete(Context c, String id) {
        try {
            String raw = db(c).getString(id, null);
            if (raw != null) planAlarm(c, new JSONObject(raw), true);
            db(c).edit().remove(id).commit();
        } catch (Exception ignored) {}
    }

    static String repeatLabel(String repeat) {
        if ("weekdays".equals(repeat)) return "工作日";
        if ("once".equals(repeat)) return "仅一次";
        return "每天";
    }

    static String formatClock(int hour, int minute) {
        return String.format(Locale.US, "%02d:%02d", Math.max(0, Math.min(23, hour)), Math.max(0, Math.min(59, minute)));
    }

    static long nextTriggerMillis(JSONObject item, long nowMs) {
        int hour = item.optInt("hour", 9);
        int minute = item.optInt("minute", 30);
        String repeat = item.optString("repeat", "weekdays");
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(nowMs);
        cal.set(Calendar.HOUR_OF_DAY, hour);
        cal.set(Calendar.MINUTE, minute);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= nowMs + 1000L) {
            cal.add(Calendar.DATE, 1);
        }
        if ("weekdays".equals(repeat)) {
            int guard = 0;
            while ((cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY
                || cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) && guard++ < 7) {
                cal.add(Calendar.DATE, 1);
            }
        }
        return cal.getTimeInMillis();
    }

    static String nextTriggerLabel(JSONObject item, long nowMs) {
        long at = nextTriggerMillis(item, nowMs);
        Calendar now = Calendar.getInstance();
        now.setTimeInMillis(nowMs);
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(at);
        String clock = formatClock(target.get(Calendar.HOUR_OF_DAY), target.get(Calendar.MINUTE));
        if (now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
            && now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)) {
            return "今天 " + clock;
        }
        Calendar tom = (Calendar) now.clone();
        tom.add(Calendar.DATE, 1);
        if (tom.get(Calendar.YEAR) == target.get(Calendar.YEAR)
            && tom.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)) {
            return "明天 " + clock;
        }
        String[] wk = {"", "周日", "周一", "周二", "周三", "周四", "周五", "周六"};
        return wk[target.get(Calendar.DAY_OF_WEEK)] + " " + clock;
    }

    static Intent alarmIntent(Context c, String id, boolean snooze) {
        return new Intent(c, Alarms.class)
            .setAction(Alarms.WORK_FIRE)
            .setData(Uri.parse((snooze ? "grow://work_snooze/" : "grow://work/") + id))
            .putExtra("workId", id)
            .putExtra("snooze", snooze);
    }

    static void planAlarm(Context c, JSONObject item, boolean cancel) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null || item == null) return;
        String id = item.optString("id");
        if (id.isEmpty()) return;
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, alarmIntent(c, id, false),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        if (cancel || !item.optBoolean("enabled", true)) {
            am.cancel(pi);
            pi.cancel();
            return;
        }
        long at = nextTriggerMillis(item, System.currentTimeMillis());
        if (Alarms.exact(c)) {
            try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi); return; }
            catch (SecurityException ignored) {}
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    static void scheduleSnooze(Context c, String id, int minutes) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null || id == null || id.isEmpty()) return;
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, alarmIntent(c, id, true),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        long at = System.currentTimeMillis() + Math.max(1, minutes) * 60000L;
        if (Alarms.exact(c)) {
            try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi); return; }
            catch (SecurityException ignored) {}
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    static void restoreAll(Context c) {
        for (JSONObject item : loadAll(c)) {
            planAlarm(c, item, !item.optBoolean("enabled", true));
        }
    }

    /** Returns all unfinished tasks with a deadline within `withinMs` (use Long.MAX_VALUE for all). */
    static ArrayList<JSONObject> upcomingDeadlines(Context c, long withinMs) {
        ArrayList<JSONObject> res = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (Object v : Alarms.db(c).getAll().values()) {
            if (v == null) continue;
            try {
                JSONObject t = new JSONObject(v.toString());
                if (t.optBoolean("done")) continue;
                JSONArray ls = t.optJSONArray("leads");
                boolean hasDue = t.optBoolean("hasDeadline", ls != null && ls.length() > 0) && t.optLong("end") > 0;
                if (!hasDue) continue;
                long end = t.optLong("end");
                if (withinMs == Long.MAX_VALUE || end - now <= withinMs) {
                    res.add(t);
                }
            } catch (Exception ignored) {}
        }
        res.sort((a, b) -> Long.compare(a.optLong("end"), b.optLong("end")));
        return res;
    }

    static String formatRemaining(long endMs, long nowMs) {
        long diff = endMs - nowMs;
        if (diff <= 0) {
            long overMins = Math.max(1L, (-diff + 59999L) / 60000L);
            if (overMins < 60) return "已超时 " + overMins + " 分钟";
            long hrs = overMins / 60;
            long rem = overMins % 60;
            if (hrs < 24) return "已超时 " + hrs + " 小时" + (rem > 0 ? " " + rem + " 分" : "");
            return "已超时 " + (hrs / 24) + " 天";
        }
        long mins = (diff + 59999L) / 60000L;
        if (mins <= 1) return "不到 1 分钟";
        if (mins < 60) return "还剩 " + mins + " 分钟";
        long hrs = mins / 60;
        long rem = mins % 60;
        if (hrs < 24) return "还剩 " + hrs + " 小时" + (rem > 0 ? " " + rem + " 分" : "");
        long days = hrs / 24;
        long rHrs = hrs % 24;
        return "还剩 " + days + " 天" + (rHrs > 0 ? " " + rHrs + " 小时" : "");
    }

    static void handleWorkAlarmFire(Context c, Intent i) {
        String id = i.getStringExtra("workId");
        boolean isSnooze = i.getBooleanExtra("snooze", false);
        if (id == null || id.isEmpty()) return;
        String raw = db(c).getString(id, null);
        if (raw == null) return;
        try {
            JSONObject item = new JSONObject(raw);
            if (!item.optBoolean("enabled", true)) return;
            if (!isSnooze) {
                if ("once".equals(item.optString("repeat", "weekdays"))) {
                    item.put("enabled", false);
                    db(c).edit().putString(id, item.toString()).commit();
                } else {
                    // Schedule next day / next weekday (offset +61s so it never re-fires in the same minute)
                    AlarmManager am = c.getSystemService(AlarmManager.class);
                    if (am != null) {
                        long nextAt = nextTriggerMillis(item, System.currentTimeMillis() + 61000L);
                        PendingIntent pi = PendingIntent.getBroadcast(c, 0, alarmIntent(c, id, false),
                            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                        if (Alarms.exact(c)) {
                            try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextAt, pi); }
                            catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextAt, pi); }
                        } else {
                            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextAt, pi);
                        }
                    }
                }
            }
            postWorkNotification(c, item, false);
        } catch (Exception ignored) {}
    }

    static void handleWorkSnooze(Context c, Intent i) {
        String id = i.getStringExtra("workId");
        if (id == null || id.isEmpty()) return;
        scheduleSnooze(c, id, 10);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel("work_" + id, 101);
    }

    static void postWorkNotification(Context c, JSONObject item, boolean isTest) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(WORK_CHANNEL, "定时工作与截止提醒", NotificationManager.IMPORTANCE_HIGH));

        String id = item != null ? item.optString("id", "test") : "test";
        String title = item != null ? item.optString("title", "定时工作提醒") : "定时工作提醒测试";
        int focusMins = item != null ? Math.max(5, item.optInt("focusMins", 25)) : 25;
        boolean includeDeadlines = item == null || item.optBoolean("includeDeadlines", true);

        long now = System.currentTimeMillis();
        ArrayList<JSONObject> urgent = includeDeadlines ? upcomingDeadlines(c, 24L * 3600000L) : new ArrayList<>();
        String body;
        String focusTaskId = "";
        String focusTaskTitle = title;
        int focusScene = 0;
        if (!urgent.isEmpty()) {
            JSONObject first = urgent.get(0);
            focusTaskId = first.optString("id");
            focusTaskTitle = first.optString("title", title);
            focusScene = first.optInt("scene", 0);
            String rem = formatRemaining(first.optLong("end"), now);
            body = "⏰ 即将截止：「" + focusTaskTitle + "」" + rem
                + (urgent.size() > 1 ? "（24小时内共 " + urgent.size() + " 项截止任务）" : "");
        } else {
            body = isTest
                ? "提醒通道正常 · 定时工作与任务截止预警都会按此方式准点送达"
                : "到了预定的工作时段（建议专注 " + focusMins + " 分钟），点此直接进入心流";
        }

        Intent launch = new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent piOpen = PendingIntent.getActivity(c, 21, launch, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent focusIn = new Intent(c, FocusActivity.class)
            .setData(Uri.parse("grow://workfocus/" + id))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("taskId", focusTaskId)
            .putExtra("taskTitle", focusTaskTitle)
            .putExtra("taskTopic", "工作")
            .putExtra("focusMins", focusMins)
            .putExtra("scene", focusScene);
        PendingIntent piFocus = PendingIntent.getActivity(c, 22, focusIn, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent snzIn = new Intent(c, Alarms.class)
            .setAction(Alarms.ACT_WORK_SNOOZE)
            .setData(Uri.parse("grow://worksnooze/" + id))
            .putExtra("workId", id);
        PendingIntent piSnooze = PendingIntent.getBroadcast(c, 23, snzIn, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Builder nb = new Notification.Builder(c, WORK_CHANNEL)
            .setSmallIcon(R.drawable.ic_notify_sprout)
            .setColor(0xFF2B5B44)
            .setContentTitle((isTest ? "✓ 测试提醒 · " : "⏰ 定时工作 · ") + title)
            .setContentText(body)
            .setStyle(new Notification.BigTextStyle().bigText(body))
            .addAction(new Notification.Action.Builder(null, "立即专注", piFocus).build())
            .setAutoCancel(true)
            .setContentIntent(piOpen);
        if (!isTest) {
            nb.addAction(new Notification.Action.Builder(null, "稍后10分", piSnooze).build());
        }
        try {
            nm.notify("work_" + id, 101, nb.build());
        } catch (SecurityException ignored) {}
    }

    static String summaryForProfile(Context c) {
        int enabled = enabledCount(c);
        int soon = upcomingDeadlines(c, 24L * 3600000L).size();
        if (enabled == 0 && soon == 0) return "设置每日定时开工与截止前预警";
        StringBuilder sb = new StringBuilder();
        if (enabled > 0) sb.append("已开启 ").append(enabled).append(" 个定时工作");
        if (soon > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(soon).append(" 项任务即将截止");
        }
        return sb.toString();
    }

    /** Main Frosted Glass Sheet: Scheduled Work Alarms + Approaching-Deadline Radar */
    static void showCenterSheet(Main m) {
        if (m.isFinishing() || m.isDestroyed()) return;
        ScrollView sv = new ScrollView(m);
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(18));
        sv.addView(box);

        final AlertDialog[] holder = new AlertDialog[1];

        m.text(box, "定时工作与截止提醒", 18, m.INK, true);
        m.text(box, "固定时段准点叫醒开工，任务临近截止自动预警", 12, m.MUTED, false)
            .setPadding(0, m.dp(3), 0, m.dp(14));

        // ---- Section 1: 即将截止的工作任务 (Deadline Radar) ----
        ArrayList<JSONObject> dueTasks = upcomingDeadlines(m, Long.MAX_VALUE);
        long now = System.currentTimeMillis();
        LinearLayout dueHead = new LinearLayout(m);
        dueHead.setOrientation(LinearLayout.HORIZONTAL);
        dueHead.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(dueHead, m.vParams(0, 8));
        TextView dueLbl = m.text(dueHead, "截止任务预警" + (dueTasks.isEmpty() ? "" : "  ·  " + dueTasks.size() + " 项"), 13, m.SUB, true);
        dueLbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView addDue = m.text(dueHead, "＋ 设截止任务", 12, m.ACCENT, true);
        addDue.setBackground(m.round(m.ACCENT_SOFT, 0, 10));
        addDue.setPadding(m.dp(10), m.dp(5), m.dp(10), m.dp(5));
        addDue.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            m.editTask(null, true);
        });
        CraftViews.attachPressScale(addDue);

        if (dueTasks.isEmpty()) {
            LinearLayout emptyDue = new LinearLayout(m);
            emptyDue.setOrientation(LinearLayout.VERTICAL);
            emptyDue.setBackground(m.round(m.RECESSED, 0, 14));
            emptyDue.setPadding(m.dp(14), m.dp(12), m.dp(14), m.dp(12));
            box.addView(emptyDue, m.vParams(0, 14));
            m.text(emptyDue, "当前还没有带截止时间的工作任务", 13.5f, m.INK, true);
            m.text(emptyDue, "点右上角「＋ 设截止任务」，可设具体截止时刻与多次提前提醒。", 12, m.MUTED, false)
                .setPadding(0, m.dp(3), 0, 0);
        } else {
            for (int i = 0; i < Math.min(8, dueTasks.size()); i++) {
                final JSONObject t = dueTasks.get(i);
                long end = t.optLong("end");
                long left = end - now;
                boolean late = left <= 0;
                boolean urgent = left > 0 && left <= 2 * 3600000L;
                int bg = late ? m.URGENT_BG : (urgent ? m.AMBER_BG : m.RECESSED);
                int accent = late ? m.URGENT : (urgent ? m.AMBER_INK : m.ACCENT);

                LinearLayout row = new LinearLayout(m);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setBackground(m.round(bg, 0, 14));
                row.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
                box.addView(row, m.vParams(0, 8));

                LinearLayout rTop = new LinearLayout(m);
                rTop.setOrientation(LinearLayout.HORIZONTAL);
                rTop.setGravity(Gravity.CENTER_VERTICAL);
                row.addView(rTop);

                TextView tt = m.text(rTop, t.optString("title"), 14.5f, m.INK, true);
                tt.setMaxLines(1);
                tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
                tt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView rem = m.text(rTop, formatRemaining(end, now), 12, accent, true);
                rem.setFontFeatureSettings("tnum");

                JSONArray ls = t.optJSONArray("leads");
                int alertCnt = ls == null ? 0 : ls.length();
                TextView sub = m.text(row, "截止 " + Main.shortTime(end)
                    + (alertCnt > 0 ? "  ·  " + alertCnt + " 次提前提醒" : "  ·  未设提前提醒"), 11.5f, m.SUB, false);
                sub.setFontFeatureSettings("tnum");
                sub.setPadding(0, m.dp(3), 0, m.dp(8));

                LinearLayout acts = new LinearLayout(m);
                acts.setOrientation(LinearLayout.HORIZONTAL);
                row.addView(acts);

                Button bFocus = m.styledButton(acts, "开始专注", m.ACCENT, m.ON_ACCENT, 0, 10, 11, 6, v -> {
                    if (holder[0] != null) holder[0].dismiss();
                    m.launchFocus(t, t.optInt("scene", 0));
                });
                bFocus.setTextSize(11.5f);
                LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp1.setMargins(0, 0, m.dp(7), 0);
                bFocus.setLayoutParams(lp1);

                Button bSnz = m.styledButton(acts, "顺延30分", m.ELEVATED, m.INK, m.HAIRLINE, 10, 10, 6, v -> {
                    m.snoozeTaskDeadline(t, 30);
                    if (holder[0] != null) holder[0].dismiss();
                    showCenterSheet(m);
                });
                bSnz.setTextSize(11.5f);
                LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp2.setMargins(0, 0, m.dp(7), 0);
                bSnz.setLayoutParams(lp2);

                Button bDone = m.styledButton(acts, "标记完成", m.ELEVATED, m.SUB, m.HAIRLINE, 10, 10, 6, v -> {
                    m.toggleTaskDone(t);
                    if (holder[0] != null) holder[0].dismiss();
                    showCenterSheet(m);
                });
                bDone.setTextSize(11.5f);
            }
        }

        // ---- Section 2: 定时工作闹钟 (Scheduled Work Alarms) ----
        m.text(box, "定时工作闹钟", 13, m.SUB, true).setPadding(0, m.dp(10), 0, m.dp(8));

        // 1-Tap Quick Work Presets
        String[][] presets = {
            {"09:30", "上午专注开工", "9", "30", "weekdays", "45"},
            {"14:00", "午后深度工作", "14", "0", "weekdays", "45"},
            {"17:30", "下班前核对截止", "17", "30", "weekdays", "25"}
        };
        ArrayList<JSONObject> alarms = loadAll(m);
        HorizontalScrollView pScroll = new HorizontalScrollView(m);
        pScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout pRow = new LinearLayout(m);
        pRow.setOrientation(LinearLayout.HORIZONTAL);
        pScroll.addView(pRow);
        box.addView(pScroll, m.vParams(0, 10));

        for (String[] pre : presets) {
            final int ph = Integer.parseInt(pre[2]);
            final int pm = Integer.parseInt(pre[3]);
            boolean exists = false;
            for (JSONObject a : alarms) {
                if (a.optInt("hour") == ph && a.optInt("minute") == pm && pre[1].equals(a.optString("title"))) {
                    exists = true;
                    break;
                }
            }
            if (exists) continue;
            TextView chip = m.text(pRow, "＋ " + pre[0] + " " + pre[1], 11.5f, m.ACCENT, true);
            chip.setBackground(m.round(m.ACCENT_SOFT, 0, 11));
            chip.setPadding(m.dp(11), m.dp(7), m.dp(11), m.dp(7));
            chip.setFontFeatureSettings("tnum");
            chip.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                try {
                    JSONObject item = new JSONObject()
                        .put("id", "ws_" + UUID.randomUUID().toString().substring(0, 8))
                        .put("title", pre[1])
                        .put("hour", ph)
                        .put("minute", pm)
                        .put("repeat", pre[4])
                        .put("focusMins", Integer.parseInt(pre[5]))
                        .put("includeDeadlines", true)
                        .put("enabled", true);
                    save(m, item);
                    m.note("已添加定时工作：" + pre[0] + " " + pre[1]);
                    if (holder[0] != null) holder[0].dismiss();
                    m.home();
                    showCenterSheet(m);
                } catch (Exception ignored) {}
            });
            CraftViews.attachPressScale(chip);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.setMargins(0, 0, m.dp(7), 0);
            chip.setLayoutParams(clp);
        }

        if (alarms.isEmpty()) {
            m.text(box, "点击上方快捷模板，或下方新建你的固定工作提醒时间。", 12.5f, m.MUTED, false)
                .setPadding(m.dp(2), m.dp(2), 0, m.dp(10));
        } else {
            for (JSONObject item : alarms) {
                final JSONObject cur = item;
                final boolean[] on = {cur.optBoolean("enabled", true)};
                LinearLayout card = new LinearLayout(m);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setBackground(m.round(m.RECESSED, 0, 15));
                card.setPadding(m.dp(14), m.dp(12), m.dp(14), m.dp(12));
                box.addView(card, m.vParams(0, 8));

                LinearLayout left = new LinearLayout(m);
                left.setOrientation(LinearLayout.VERTICAL);
                left.setOnClickListener(v -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showEditAlarmSheet(m, cur);
                });
                card.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                LinearLayout tRow = new LinearLayout(m);
                tRow.setOrientation(LinearLayout.HORIZONTAL);
                tRow.setGravity(Gravity.CENTER_VERTICAL);
                left.addView(tRow);

                TextView clk = m.text(tRow, formatClock(cur.optInt("hour"), cur.optInt("minute")), 21, on[0] ? m.INK : m.MUTED, true);
                clk.setFontFeatureSettings("tnum");
                TextView rep = m.text(tRow, repeatLabel(cur.optString("repeat", "weekdays")), 11, on[0] ? m.ACCENT : m.MUTED, true);
                rep.setBackground(m.round(on[0] ? m.ACCENT_SOFT : m.ELEVATED, 0, 8));
                rep.setPadding(m.dp(7), m.dp(2), m.dp(7), m.dp(2));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.setMargins(m.dp(8), 0, 0, 0);
                rep.setLayoutParams(rlp);

                m.text(left, cur.optString("title", "定时工作"), 14, on[0] ? m.INK : m.MUTED, true)
                    .setPadding(0, m.dp(3), 0, 0);
                final TextView titleView = (TextView) left.getChildAt(left.getChildCount() - 1);
                String meta = on[0]
                    ? ("下次：" + nextTriggerLabel(cur, now) + " · 专注 " + cur.optInt("focusMins", 25) + " 分")
                    : "已暂停 · 点此编辑或删除";
                final TextView metaView = m.text(left, meta, 11.5f, m.MUTED, false);
                metaView.setPadding(0, m.dp(2), 0, 0);

                CraftViews.GlassSwitchView sw = new CraftViews.GlassSwitchView(m, on[0], m.ACCENT, m.HAIRLINE);
                sw.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    on[0] = !on[0];
                    sw.setChecked(on[0]);
                    try {
                        cur.put("enabled", on[0]);
                        save(m, cur);
                        long curNow = System.currentTimeMillis();
                        clk.setTextColor(on[0] ? m.INK : m.MUTED);
                        rep.setTextColor(on[0] ? m.ACCENT : m.MUTED);
                        rep.setBackground(m.round(on[0] ? m.ACCENT_SOFT : m.ELEVATED, 0, 8));
                        titleView.setTextColor(on[0] ? m.INK : m.MUTED);
                        metaView.setText(on[0]
                            ? ("下次：" + nextTriggerLabel(cur, curNow) + " · 专注 " + cur.optInt("focusMins", 25) + " 分")
                            : "已暂停 · 点此编辑或删除");
                        m.note(on[0] ? ("已开启 · 下次 " + nextTriggerLabel(cur, curNow)) : "已暂停该定时工作提醒");
                        m.home();
                    } catch (Exception ignored) {}
                });
                LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(m.dp(46), m.dp(26));
                swLp.setMargins(m.dp(10), 0, 0, 0);
                card.addView(sw, swLp);
            }
        }

        Button addBtn = m.styledButton(box, "＋ 添加自定义定时工作", m.ACCENT, m.ON_ACCENT, 0, 14, 14, 11, v -> {
            if (holder[0] != null) holder[0].dismiss();
            showEditAlarmSheet(m, null);
        });
        addBtn.setLayoutParams(m.vParams(4, 12));
        CraftViews.attachPressScale(addBtn);

        // ---- Section 3: Permission Health & 1-Tap Self-Test ----
        boolean remOk = m.notifyOn() && Alarms.exact(m);
        LinearLayout foot = new LinearLayout(m);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(foot, m.vParams(0, 2));

        Button testBtn = m.styledButton(foot, "发送测试提醒", m.RECESSED, m.INK, m.HAIRLINE, 12, 12, 9, v -> {
            if (!m.notifyOn()) {
                m.note("请先开启通知权限后再测试");
                TabTodo.showPermissionSheet(m);
                return;
            }
            postWorkNotification(m, null, true);
            m.note("已发送一条测试通知，请查看手机通知栏");
        });
        testBtn.setTextSize(12.5f);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMargins(0, 0, m.dp(8), 0);
        testBtn.setLayoutParams(tLp);

        Button permBtn = m.styledButton(foot, remOk ? "提醒通道已就绪 ✓" : "开启准点权限 ›",
            remOk ? m.ACCENT_SOFT : m.URGENT_BG, remOk ? m.ACCENT : m.URGENT, 0, 12, 12, 9, v -> {
                if (holder[0] != null) holder[0].dismiss();
                TabTodo.showPermissionSheet(m);
            });
        permBtn.setTextSize(12.5f);
        permBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, true, true);
        holder[0] = d;
        m.trackDialog(d);
        d.show();
    }

    static void showEditAlarmSheet(Main m, JSONObject old) {
        if (m.isFinishing() || m.isDestroyed()) return;
        ScrollView sv = new ScrollView(m);
        LinearLayout form = new LinearLayout(m);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(18));
        sv.addView(form);

        m.text(form, old == null ? "新建定时工作提醒" : "编辑定时工作提醒", 17.5f, m.INK, true)
            .setPadding(0, 0, 0, m.dp(12));

        final int[] hour = {old != null ? old.optInt("hour", 9) : 9};
        final int[] min = {old != null ? old.optInt("minute", 30) : 30};
        final String[] repeat = {old != null ? old.optString("repeat", "weekdays") : "weekdays"};
        final int[] focusMins = {old != null ? old.optInt("focusMins", 25) : 25};
        final boolean[] incDue = {old == null || old.optBoolean("includeDeadlines", true)};

        // Time selector card
        Button timeBtn = m.styledButton(form, "提醒时间    " + formatClock(hour[0], min[0]) + "  ›",
            m.RECESSED, m.ACCENT, m.HAIRLINE, 14, 14, 12, null);
        timeBtn.setTextSize(16);
        timeBtn.setFontFeatureSettings("tnum");
        timeBtn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        timeBtn.setLayoutParams(m.vParams(0, 12));
        timeBtn.setOnClickListener(v -> new TimePickerDialog(m, (tp, h, mn) -> {
            hour[0] = h;
            min[0] = mn;
            timeBtn.setText("提醒时间    " + formatClock(h, mn) + "  ›");
        }, hour[0], min[0], true).show());

        m.text(form, "工作内容 / 提醒标题", 13, m.SUB, true);
        EditText etTitle = new EditText(m);
        etTitle.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        etTitle.setMaxLines(2);
        etTitle.setHorizontallyScrolling(false);
        etTitle.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        etTitle.setHint("例如：上午深度工作、检查今日截止任务");
        etTitle.setText(old != null ? old.optString("title", "") : "");
        etTitle.setTextColor(m.INK);
        etTitle.setHintTextColor(m.MUTED);
        etTitle.setBackground(m.round(m.RECESSED, m.HAIRLINE, 12));
        etTitle.setPadding(m.dp(12), m.dp(10), m.dp(12), m.dp(10));
        form.addView(etTitle, m.vParams(6, 12));

        // Repeat selector
        m.text(form, "重复周期", 13, m.SUB, true);
        String[] repKeys = {"weekdays", "daily", "once"};
        String[] repLabels = {"工作日 (一至五)", "每天", "仅一次"};
        LinearLayout repRow = new LinearLayout(m);
        repRow.setOrientation(LinearLayout.HORIZONTAL);
        form.addView(repRow, m.vParams(6, 12));
        final Button[] repBtns = new Button[repKeys.length];
        Runnable syncRep = () -> {
            for (int i = 0; i < repKeys.length; i++) {
                boolean on = repKeys[i].equals(repeat[0]);
                repBtns[i].setBackground(m.round(on ? m.ACCENT : m.RECESSED, 0, 11));
                repBtns[i].setTextColor(on ? m.ON_ACCENT : m.SUB);
            }
        };
        for (int i = 0; i < repKeys.length; i++) {
            final int idx = i;
            Button b = m.styledButton(repRow, repLabels[i], m.RECESSED, m.SUB, 0, 11, 8, 9, v -> {
                repeat[0] = repKeys[idx];
                syncRep.run();
            });
            b.setTextSize(12);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < repKeys.length - 1) lp.setMargins(0, 0, m.dp(6), 0);
            b.setLayoutParams(lp);
            repBtns[i] = b;
        }
        syncRep.run();

        // Suggested focus duration
        m.text(form, "到点建议专注时长", 13, m.SUB, true);
        int[] durVals = {15, 25, 35, 45, 60};
        LinearLayout durRow = new LinearLayout(m);
        durRow.setOrientation(LinearLayout.HORIZONTAL);
        form.addView(durRow, m.vParams(6, 12));
        final Button[] durBtns = new Button[durVals.length];
        Runnable syncDur = () -> {
            for (int i = 0; i < durVals.length; i++) {
                boolean on = durVals[i] == focusMins[0];
                durBtns[i].setBackground(m.round(on ? m.ACCENT : m.RECESSED, 0, 10));
                durBtns[i].setTextColor(on ? m.ON_ACCENT : m.SUB);
            }
        };
        for (int i = 0; i < durVals.length; i++) {
            final int val = durVals[i];
            Button b = m.styledButton(durRow, val + "分", m.RECESSED, m.SUB, 0, 10, 4, 8, v -> {
                focusMins[0] = val;
                syncDur.run();
            });
            b.setTextSize(12);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < durVals.length - 1) lp.setMargins(0, 0, m.dp(5), 0);
            b.setLayoutParams(lp);
            durBtns[i] = b;
        }
        syncDur.run();

        // Include approaching deadlines toggle
        LinearLayout incRow = new LinearLayout(m);
        incRow.setOrientation(LinearLayout.HORIZONTAL);
        incRow.setGravity(Gravity.CENTER_VERTICAL);
        form.addView(incRow, m.vParams(2, 14));
        LinearLayout incTxt = new LinearLayout(m);
        incTxt.setOrientation(LinearLayout.VERTICAL);
        incRow.addView(incTxt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        m.text(incTxt, "同步播报即将截止的任务", 14, m.INK, false);
        m.text(incTxt, "到点通知里自动提醒 24 小时内要截止的工作", 11.5f, m.MUTED, false);
        CraftViews.GlassSwitchView incSw = new CraftViews.GlassSwitchView(m, incDue[0], m.ACCENT, m.HAIRLINE);
        incRow.addView(incSw, new LinearLayout.LayoutParams(m.dp(44), m.dp(26)));
        incRow.setOnClickListener(v -> {
            incDue[0] = !incDue[0];
            incSw.setChecked(incDue[0]);
        });

        final AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, true, true);

        LinearLayout acts = new LinearLayout(m);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        form.addView(acts);

        if (old != null) {
            Button del = m.styledButton(acts, "删除", m.URGENT_BG, m.URGENT, 0, 14, 14, 10, v -> {
                delete(m, old.optString("id"));
                d.dismiss();
                m.note("已删除定时工作提醒");
                m.home();
                showCenterSheet(m);
            });
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dLp.setMargins(0, 0, m.dp(8), 0);
            del.setLayoutParams(dLp);
        }

        Button cancel = m.styledButton(acts, "取消", m.RECESSED, m.SUB, 0, 14, 14, 10, v -> {
            d.dismiss();
            showCenterSheet(m);
        });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.setMargins(0, 0, m.dp(8), 0);
        cancel.setLayoutParams(cLp);

        Button saveBtn = m.styledButton(acts, "保存并开启", m.ACCENT, m.ON_ACCENT, 0, 14, 14, 10, v -> {
            String title = etTitle.getText().toString().trim();
            if (title.isEmpty()) title = "定时工作提醒";
            try {
                String id = old != null ? old.optString("id") : ("ws_" + UUID.randomUUID().toString().substring(0, 8));
                JSONObject item = new JSONObject()
                    .put("id", id)
                    .put("title", title)
                    .put("hour", hour[0])
                    .put("minute", min[0])
                    .put("repeat", repeat[0])
                    .put("focusMins", focusMins[0])
                    .put("includeDeadlines", incDue[0])
                    .put("enabled", true);
                save(m, item);
                d.dismiss();
                m.note("已开启 · 下次提醒：" + nextTriggerLabel(item, System.currentTimeMillis()));
                m.home();
                showCenterSheet(m);
            } catch (Exception e) { m.note("保存失败"); }
        });
        saveBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        CraftViews.attachPressScale(saveBtn);

        m.trackDialog(d);
        d.show();
    }
}
