package cn.grow.personal;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class Store {
    static SharedPreferences drafts(Context c) { return c.getSharedPreferences("journal_drafts", 0); }
    static SharedPreferences expDb(Context c) { return c.getSharedPreferences("experiences", 0); }
    static SharedPreferences poolDb(Context c) { return c.getSharedPreferences("pool", 0); }
    static SharedPreferences settingsDb(Context c) { return c.getSharedPreferences("settings", 0); }
    static SharedPreferences sessionsDb(Context c) { return c.getSharedPreferences("focus_sessions", 0); }
    static SharedPreferences setsDb(Context c) { return c.getSharedPreferences("todo_sets", 0); }
    static SharedPreferences countdownsDb(Context c) { return c.getSharedPreferences("countdowns", 0); }
    static SharedPreferences dailyPlansDb(Context c) { return c.getSharedPreferences("daily_plans", 0); }
    static SharedPreferences longGoalsDb(Context c) { return c.getSharedPreferences("long_goals", 0); }
    static SharedPreferences workAuditDb(Context c) { return c.getSharedPreferences("work_audit", 0); }

    // ---- Settings ----
    static String getThemeKey(Context c) {
        try {
            String k = settingsDb(c).getString("theme", "aurora");
            return k == null ? "aurora" : k;
        } catch (Exception e) { return "aurora"; }
    }
    static void setThemeKey(Context c, String key) { settingsDb(c).edit().putString("theme", key).apply(); }

    static boolean isFollowSystemTheme(Context c) {
        try { return settingsDb(c).getBoolean("followSystemTheme", false); } catch (Exception e) { return false; }
    }
    static void setFollowSystemTheme(Context c, boolean on) { settingsDb(c).edit().putBoolean("followSystemTheme", on).apply(); }

    static int getCustomAccent(Context c) {
        try { return settingsDb(c).getInt("customAccent", 0); } catch (Exception e) { return 0; }
    }
    static void setCustomAccent(Context c, int color) { settingsDb(c).edit().putInt("customAccent", color).apply(); }

    static int getGlassOpacityPct(Context c) {
        try { return Math.max(65, Math.min(98, settingsDb(c).getInt("glassOpacityPct", 91))); } catch (Exception e) { return 91; }
    }
    static void setGlassOpacityPct(Context c, int pct) {
        settingsDb(c).edit().putInt("glassOpacityPct", Math.max(65, Math.min(98, pct))).apply();
    }

    static String getBgStyle(Context c) {
        try { return settingsDb(c).getString("bgStyle", "aurora"); } catch (Exception e) { return "aurora"; }
    }
    static void setBgStyle(Context c, String s) { settingsDb(c).edit().putString("bgStyle", s).apply(); }

    static float getFontScale(Context c) {
        try { return settingsDb(c).getFloat("fontScale", 1.0f); } catch (Exception e) { return 1.0f; }
    }
    static void setFontScale(Context c, float f) { settingsDb(c).edit().putFloat("fontScale", f).apply(); }

    static boolean isLiquidGlass(Context c) {
        try { return settingsDb(c).getBoolean("liquidGlass", true); } catch (Exception e) { return true; }
    }
    static void setLiquidGlass(Context c, boolean on) { settingsDb(c).edit().putBoolean("liquidGlass", on).apply(); }

    static boolean isPredictiveBack(Context c) {
        try { return settingsDb(c).getBoolean("predictiveBack", true); } catch (Exception e) { return true; }
    }
    static void setPredictiveBack(Context c, boolean on) { settingsDb(c).edit().putBoolean("predictiveBack", on).apply(); }

    // ---- Customizable Bottom Dock Settings ----
    static final String[] DOCK_STYLE_NAMES = {"极简线性", "饱满实心", "双色琉璃"};
    static final String[] DOCK_LAYOUT_NAMES = {"经典上下", "灵动横排", "极简纯图标"};
    static final String[] DOCK_PACK_NAMES = {"经典默认", "效率方格", "自然新芽", "几何极客"};
    static final String[][] DOCK_VARIANT_NAMES = {
        {"双横线", "勾选框", "新芽叶", "专注钟"}, // Tab 0: 待办
        {"三叠线", "四宫格", "归档夹", "星标集"}, // Tab 1: 待办集
        {"扇形图", "柱状图", "趋势线", "圆环图"}, // Tab 2: 统计
        {"日历本", "书页签", "钢笔尖", "时光轴"}, // Tab 3: 手记
        {"人物像", "微笑脸", "心流石", "四角星"}  // Tab 4: 我的
    };

    static int getDockRenderStyle(Context c) {
        try { return Math.max(0, Math.min(2, settingsDb(c).getInt("dockRenderStyle", 2))); } catch (Exception e) { return 2; }
    }
    static void setDockRenderStyle(Context c, int style) {
        settingsDb(c).edit().putInt("dockRenderStyle", Math.max(0, Math.min(2, style))).apply();
    }

    static int getDockLayoutMode(Context c) {
        try { return Math.max(0, Math.min(2, settingsDb(c).getInt("dockLayoutMode", 0))); } catch (Exception e) { return 0; }
    }
    static void setDockLayoutMode(Context c, int mode) {
        settingsDb(c).edit().putInt("dockLayoutMode", Math.max(0, Math.min(2, mode))).apply();
    }

    static int getDockIconVariant(Context c, int tabIdx) {
        try { return Math.max(0, Math.min(3, settingsDb(c).getInt("dockIcon_" + tabIdx, 0))); } catch (Exception e) { return 0; }
    }
    static void setDockIconVariant(Context c, int tabIdx, int variant) {
        settingsDb(c).edit().putInt("dockIcon_" + tabIdx, Math.max(0, Math.min(3, variant))).apply();
    }
    static void applyDockPresetPack(Context c, int packIdx) {
        int v = Math.max(0, Math.min(3, packIdx));
        SharedPreferences.Editor ed = settingsDb(c).edit();
        for (int i = 0; i < 5; i++) ed.putInt("dockIcon_" + i, v);
        ed.apply();
    }
    static String dockSummaryLabel(Context c) {
        return DOCK_STYLE_NAMES[getDockRenderStyle(c)] + " · " + DOCK_LAYOUT_NAMES[getDockLayoutMode(c)];
    }

    static int getStartupTab(Context c) {
        try { return settingsDb(c).getInt("startupTab", 0); } catch (Exception e) { return 0; }
    }
    static void setStartupTab(Context c, int tab) { settingsDb(c).edit().putInt("startupTab", tab).apply(); }

    static int getDefaultFocusMins(Context c) {
        try { return settingsDb(c).getInt("defaultFocusMins", 25); } catch (Exception e) { return 25; }
    }
    static void setDefaultFocusMins(Context c, int m) { settingsDb(c).edit().putInt("defaultFocusMins", m).apply(); }

    static boolean isKeepScreenOn(Context c) {
        try { return settingsDb(c).getBoolean("keepScreenOn", true); } catch (Exception e) { return true; }
    }
    static void setKeepScreenOn(Context c, boolean on) { settingsDb(c).edit().putBoolean("keepScreenOn", on).apply(); }

    static String getAmbientSound(Context c) {
        try { String key = settingsDb(c).getString("ambientSound", AmbientAudio.DEFAULT_KEY);
            switch (key) {
                case "rainy_sax": return "bossa_antigua";
                case "bamboo_moon": return "clear_air";
                case "deep_space": return "dream_culture";
                case "sunset_beats": return "deliberate_thought";
                default: return AmbientAudio.isOnline(key) ? AmbientAudio.DEFAULT_KEY : key;
            } } catch (Exception e) { return AmbientAudio.DEFAULT_KEY; }
    }
    static boolean saveDefaultSound(Context c, String key) {
        SharedPreferences settings = settingsDb(c);
        String previous = getAmbientSound(c);
        if (settings.edit().putString("ambientSound", key).commit()) return true;
        settings.edit().putString("ambientSound", previous).apply();
        return false;
    }

    static void setAmbientSound(Context c, String s) { settingsDb(c).edit().putString("ambientSound", s).apply(); }

    static String getCustomAudioUri(Context c) {
        try { return settingsDb(c).getString("customAudioUri", ""); } catch (Exception e) { return ""; }
    }
    static String getCustomAudioName(Context c) {
        try { return settingsDb(c).getString("customAudioName", ""); } catch (Exception e) { return ""; }
    }
    static void setCustomAudio(Context c, String uri, String name) {
        settingsDb(c).edit()
            .putString("customAudioUri", uri == null ? "" : uri)
            .putString("customAudioName", name == null ? "" : name)
            .apply();
    }
    static String queryDisplayName(Context c, Uri uri) {
        if (uri == null) return "本地音乐";
        try (android.database.Cursor cur = c.getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) {
                String n = cur.getString(0);
                if (n != null && !n.trim().isEmpty()) {
                    int dot = n.lastIndexOf('.');
                    return dot > 0 ? n.substring(0, dot) : n;
                }
            }
        } catch (Throwable ignored) {}
        String seg = uri.getLastPathSegment();
        if (seg != null && !seg.isEmpty()) {
            int slash = seg.lastIndexOf('/');
            if (slash >= 0 && slash + 1 < seg.length()) seg = seg.substring(slash + 1);
            int dot = seg.lastIndexOf('.');
            return dot > 0 ? seg.substring(0, dot) : seg;
        }
        return "本地音乐";
    }

    static String getUserMotto(Context c) {
        try { return settingsDb(c).getString("userMotto", "千里之行，始于足下"); } catch (Exception e) { return "千里之行，始于足下"; }
    }
    static void setUserMotto(Context c, String s) { settingsDb(c).edit().putString("userMotto", s).apply(); }

    // ---- Starter Scenic Tasks (only on fresh empty install) ----
    static void ensureStarterTasks(Context c) {
        try {
            if (settingsDb(c).getBoolean("seeded_v2", false)) return;
            settingsDb(c).edit().putBoolean("seeded_v2", true).apply();
            if (!Alarms.db(c).getAll().isEmpty()) return;
            long now = System.currentTimeMillis();
            SharedPreferences.Editor ed = Alarms.db(c).edit();
            Object[][] seeds = {
                {"seed_focus_1", "深度阅读与批注整理", "阅读", 25, false, 0, 0, "专注当下，不必一次读完"},
                {"seed_focus_2", "安静伸展与十分钟深呼吸", "身体", 10, false, 0, 2, "离开屏幕，松开肩颈"},
                {"seed_habit_1", "每日向内生长习惯", "节律", 35, true, 120, 4, "每天积累一点点，慢慢看见变化"}
            };
            for (int i = 0; i < seeds.length; i++) {
                Object[] s = seeds[i];
                JSONObject row = new JSONObject()
                    .put("id", (String) s[0])
                    .put("title", (String) s[1])
                    .put("topic", (String) s[2])
                    .put("focusMins", (Integer) s[3])
                    .put("isHabit", (Boolean) s[4])
                    .put("habitGoalMins", (Integer) s[5])
                    .put("scene", (Integer) s[6])
                    .put("note", (String) s[7])
                    .put("slot", "day")
                    .put("focused", i == 0)
                    .put("done", false)
                    .put("hasDeadline", false)
                    .put("end", now + (i + 3) * 3600000L)
                    .put("leads", new JSONArray())
                    .put("setId", "")
                    .put("createdAt", now - (3 - i) * 60000L)
                    .put("sortOrder", i);
                ed.putString((String) s[0], row.toString());
            }
            ed.commit();
        } catch (Throwable ignored) {}
    }

    // ---- Photos ----
    static File attDir(Context c) {
        File d = new File(c.getFilesDir(), "attachments");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static String importPhoto(Context c, Uri uri) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = c.getContentResolver().openInputStream(uri)) {
                if (is == null) return null;
                BitmapFactory.decodeStream(is, null, bounds);
            }
            int sample = 1;
            int maxSide = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxSide > 0 && maxSide / sample > 1440) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bmp;
            try (InputStream is = c.getContentResolver().openInputStream(uri)) {
                if (is == null) return null;
                bmp = BitmapFactory.decodeStream(is, null, opts);
            }
            if (bmp == null) return null;
            String name = UUID.randomUUID().toString().replace("-", "").substring(0, 12) + ".jpg";
            File out = new File(attDir(c), name);
            try (FileOutputStream fos = new FileOutputStream(out)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, fos);
            }
            bmp.recycle();
            return name;
        } catch (Throwable e) { return null; }
    }

    static Bitmap loadPhoto(Context c, String fileName, int reqMaxPx) {
        if (fileName == null || fileName.isEmpty()) return null;
        File f = new File(attDir(c), fileName);
        if (!f.exists()) return null;
        try {
            BitmapFactory.Options b = new BitmapFactory.Options();
            b.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), b);
            int sample = 1;
            int maxSide = Math.max(b.outWidth, b.outHeight);
            while (reqMaxPx > 0 && maxSide > 0 && maxSide / sample > reqMaxPx * 2) sample *= 2;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        } catch (Throwable e) { return null; }
    }

    static void cleanupUnusedPhotos(Context c) {
        try {
            HashSet<String> used = new HashSet<>();
            ArrayList<JSONObject> entries = loadExperiences(c);
            for (Object raw : drafts(c).getAll().values()) entries.add(new JSONObject(raw.toString()));
            for (JSONObject ex : entries) {
                JSONArray ph = ex.optJSONArray("photos");
                if (ph != null) {
                    for (int i = 0; i < ph.length(); i++) {
                        String s = ph.optString(i);
                        if (!s.isEmpty()) used.add(s);
                    }
                }
            }
            File[] files = attDir(c).listFiles();
            if (files != null) {
                for (File f : files) if (f.isFile() && !used.contains(f.getName())) f.delete();
            }
        } catch (Exception ignored) {}
    }

    // ---- Dates & Formatting ----
    static String todayDate() { return dateOf(System.currentTimeMillis()); }
    static String dateOf(long ms) { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(ms)); }
    static String dateCnOf(long ms) { return new SimpleDateFormat("yyyy年MM月dd日", Locale.US).format(new Date(ms)); }

    static String shortDateLabel() {
        Calendar cal = Calendar.getInstance();
        String[] weeks = {"", "周日", "周一", "周二", "周三", "周四", "周五", "周六"};
        int dow = cal.get(Calendar.DAY_OF_WEEK);
        String wk = (dow >= 1 && dow <= 7) ? weeks[dow] : "";
        return String.format(Locale.US, "%02d 月 %02d 日 · %s",
            cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH), wk);
    }

    static String formatRange(int mins) {
        long now = System.currentTimeMillis();
        long start = now - Math.max(1, mins) * 60000L;
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.US);
        return f.format(new Date(start)) + "-" + f.format(new Date(now));
    }

    static int seconds(JSONObject session) {
        return Math.max(1, session.optInt("durationSec", 60));
    }

    static String formatSeconds(int sec) {
        if (sec < 60) return sec + " 秒";
        return formatDurationCn(sec / 60) + (sec % 60 == 0 ? "" : " " + (sec % 60) + " 秒");
    }

    static String formatDurationCn(int totalMins) {
        if (totalMins <= 0) return "0 分钟";
        int h = totalMins / 60, m = totalMins % 60;
        if (h == 0) return m + " 分钟";
        if (m == 0) return h + " 小时";
        return h + " 小时 " + m + " 分钟";
    }

    // ---- Focus Sessions & Analytics ----
    static ArrayList<JSONObject> loadSessions(Context c) {
        ArrayList<JSONObject> list = new ArrayList<>();
        try {
            for (Object raw : sessionsDb(c).getAll().values()) {
                if (raw == null) continue;
                try { list.add(new JSONObject(raw.toString())); } catch (JSONException ignored) {}
            }
            Collections.sort(list, (a, b) -> Long.compare(b.optLong("endMs", 0L), a.optLong("endMs", 0L)));
        } catch (Exception ignored) {}
        return list;
    }

    static boolean saveSession(Context c, JSONObject s) {
        String id = s.optString("id");
        if (id.isEmpty()) return false;
        return sessionsDb(c).edit().putString(id, s.toString()).commit();
    }

    static JSONObject recordFocusSession(Context c, String taskId, String taskTitle, String topic,
                                         long startMs, long endMs, int durationSec, String reflection) {
        try {
            int safeSec = Math.max(1, durationSec);
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(endMs);
            String id = "fs_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            JSONObject s = new JSONObject()
                .put("id", id)
                .put("taskId", taskId == null ? "" : taskId)
                .put("taskTitle", taskTitle == null ? "安静专注" : taskTitle)
                .put("topic", topic == null || topic.isEmpty() ? "专注" : topic)
                .put("date", dateOf(endMs))
                .put("startMs", startMs)
                .put("endMs", endMs)
                .put("durationSec", safeSec)
                .put("hour", cal.get(Calendar.HOUR_OF_DAY))
                .put("reflection", reflection == null ? "" : reflection.trim());
            if (!saveSession(c, s)) return null;
            if (reflection != null && !reflection.trim().isEmpty()) {
                SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.US);
                String range = hm.format(new Date(startMs)) + "-" + hm.format(new Date(endMs));
                String ref = reflection.trim();
                JSONObject exp = new JSONObject()
                    .put("id", UUID.randomUUID().toString())
                    .put("createdAt", endMs)
                    .put("date", dateOf(endMs))
                    .put("range", range)
                    .put("topic", topic == null || topic.isEmpty() ? "觉察" : topic)
                    .put("mood", "笃定")
                    .put("title", ref.length() > 24 ? ref.substring(0, 24) + "…" : ref)
                    .put("body", ref)
                    .put("fromTask", taskTitle == null ? "" : taskTitle)
                    .put("taskId", taskId == null || "quick_focus".equals(taskId) ? "" : taskId)
                    .put("photos", new JSONArray());
                saveExperience(c, exp);
            }
            return s;
        } catch (Exception e) { return null; }
    }

    static class TaskStats {
        int totalCount;
        int totalMins, totalSec, todaySec;
        int todayCount;
        int todayMins;
        int totalDays;
        int streakDays;
        final int[] weekSec = new int[7]; // Mon..Sun of current week
    }

    static TaskStats computeTaskStats(Context c, String taskId) {
        return computeTaskStats(loadSessions(c), taskId);
    }

    static TaskStats computeTaskStats(List<JSONObject> preloadedSessions, String taskId) {
        TaskStats st = new TaskStats();
        if (taskId == null || taskId.isEmpty() || preloadedSessions == null) return st;
        String today = todayDate();
        HashSet<String> days = new HashSet<>();

        // Compute Monday..Sunday date strings for current week
        String[] weekDates = new String[7];
        Calendar cal = Calendar.getInstance();
        int dow = cal.get(Calendar.DAY_OF_WEEK); // Sun=1, Mon=2..Sat=7
        int offsetFromMon = (dow == Calendar.SUNDAY) ? 6 : (dow - Calendar.MONDAY);
        cal.add(Calendar.DAY_OF_MONTH, -offsetFromMon);
        for (int i = 0; i < 7; i++) {
            weekDates[i] = dateOf(cal.getTimeInMillis());
            cal.add(Calendar.DAY_OF_MONTH, 1);
        }

        for (JSONObject s : preloadedSessions) {
            if (!taskId.equals(s.optString("taskId"))) continue;
            int seconds = seconds(s);
            String dt = s.optString("date");
            st.totalCount++;
            st.totalSec += seconds;
            if (!dt.isEmpty()) days.add(dt);
            if (today.equals(dt)) {
                st.todayCount++;
                st.todaySec += seconds;
            }
            for (int i = 0; i < 7; i++) {
                if (weekDates[i].equals(dt)) st.weekSec[i] += seconds;
            }
        }
        st.totalMins = st.totalSec / 60;
        st.todayMins = st.todaySec / 60;
        st.totalDays = days.size();
        st.streakDays = computeStreak(days);
        return st;
    }

    static class BadgeInfo {
        final String name, desc;
        final boolean unlocked;
        final String progressText;
        BadgeInfo(String name, String desc, boolean unlocked, String progressText) {
            this.name = name; this.desc = desc; this.unlocked = unlocked; this.progressText = progressText;
        }
    }

    static ArrayList<BadgeInfo> evaluateBadges(GlobalStats g) {
        ArrayList<BadgeInfo> list = new ArrayList<>();
        int mins = g != null ? g.totalMins : 0;
        int streak = g != null ? g.streakDays : 0;
        list.add(new BadgeInfo("初露锋芒", "累计专注时间满 60 分钟获得", mins >= 60, Math.min(mins, 60) + " / 60 分钟"));
        list.add(new BadgeInfo("渐入佳境", "总计完成时间大于 300 分钟获得", mins >= 300, Math.min(mins, 300) + " / 300 分钟"));
        list.add(new BadgeInfo("向内扎根", "连续专注天数满 7 天获得", streak >= 7, Math.min(streak, 7) + " / 7 天"));
        list.add(new BadgeInfo("心流行者", "累计专注时间满 1000 分钟获得", mins >= 1000, Math.min(mins, 1000) + " / 1000 分钟"));
        list.add(new BadgeInfo("静水流深", "累计专注时间满 3000 分钟获得", mins >= 3000, Math.min(mins, 3000) + " / 3000 分钟"));
        return list;
    }

    static String taskBadgeBannerText(int totalMins) {
        if (totalMins >= 1000) return "✦ 恭喜获得徽章「心流行者」：本项累计专注已超 1000 分钟";
        if (totalMins >= 300) return "✦ 恭喜获得徽章：总计完成时间大于 300 分钟获得";
        if (totalMins >= 60) return "✦ 恭喜获得徽章「初露锋芒」：再专注 " + (300 - totalMins) + " 分钟解锁 300 分钟徽章";
        return "✦ 专注里程碑：累计满 60 分钟即可解锁首枚专注徽章（当前 " + totalMins + "/60 分钟）";
    }

    static class GlobalStats {
        int totalCount;
        int totalMins, totalSec, todaySec;
        int dailyAvgMins;
        int todayCount;
        int todayMins;
        int totalFocusDays;
        int streakDays;
        int rangeSec, previousSec, rangeDays, rangeLength;
        String rangeStart;
        final ArrayList<JSONObject> rangeSessions = new ArrayList<>();
        final int[] hourlySec = new int[24];
        final int[] last12DaySec = new int[12];
        final String[] last12DayLabels = new String[12];
        final LinkedHashMap<String, Integer> distByTitle = new LinkedHashMap<>();
    }

    static GlobalStats computeGlobalStats(Context c, int distRangeMode) {
        // distRangeMode: 0=day, 1=week, 2=month
        GlobalStats g = new GlobalStats();
        String today = todayDate();
        g.rangeLength = distRangeMode == 0 ? 1 : distRangeMode == 1 ? 7 : 30;
        Calendar boundary = Calendar.getInstance();
        boundary.add(Calendar.DAY_OF_MONTH, 1 - g.rangeLength);
        g.rangeStart = dateOf(boundary.getTimeInMillis());
        boundary.add(Calendar.DAY_OF_MONTH, -g.rangeLength);
        String previousStart = dateOf(boundary.getTimeInMillis());
        HashSet<String> rangeDates = new HashSet<>();

        HashMap<String, Integer> dayMap = new HashMap<>();
        String[] d12 = new String[12];
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_MONTH, -11);
        for (int i = 0; i < 12; i++) {
            d12[i] = dateOf(cal.getTimeInMillis());
            g.last12DayLabels[i] = (cal.get(Calendar.MONTH) + 1) + "/" + cal.get(Calendar.DAY_OF_MONTH);
            cal.add(Calendar.DAY_OF_MONTH, 1);
        }

        HashSet<String> allDays = new HashSet<>();
        for (JSONObject s : loadSessions(c)) {
            int seconds = seconds(s);
            String dt = s.optString("date");
            if (dt.isEmpty() && s.optLong("endMs") > 0) dt = dateOf(s.optLong("endMs"));
            g.totalCount++;
            g.totalSec += seconds;
            if (!dt.isEmpty()) {
                allDays.add(dt);
                dayMap.put(dt, (dayMap.containsKey(dt) ? dayMap.get(dt) : 0) + seconds);
            }
            if (today.equals(dt)) {
                g.todayCount++;
                g.todaySec += seconds;
            }
            if (dt.compareTo(previousStart) >= 0 && dt.compareTo(g.rangeStart) < 0) g.previousSec += seconds;
            if (dt.compareTo(g.rangeStart) >= 0 && dt.compareTo(today) <= 0) {
                rangeDates.add(dt);
                g.rangeSessions.add(s);
                g.rangeSec += seconds;
                int hr = s.optInt("hour", -1);
                if (hr >= 0 && hr < 24) g.hourlySec[hr] += seconds;
                String k = s.optString("taskTitle", "专注");
                g.distByTitle.put(k, (g.distByTitle.containsKey(k) ? g.distByTitle.get(k) : 0) + seconds);
            }
        }
        g.totalMins = g.totalSec / 60;
        g.todayMins = g.todaySec / 60;
        g.rangeDays = rangeDates.size();
        g.totalFocusDays = allDays.size();
        g.dailyAvgMins = g.totalFocusDays > 0 ? Math.round((float) g.totalMins / g.totalFocusDays) : 0;
        g.streakDays = computeStreak(allDays);
        for (int i = 0; i < 12; i++) {
            Integer v = dayMap.get(d12[i]);
            g.last12DaySec[i] = v == null ? 0 : v;
        }
        return g;
    }

    static int computeStreak(Set<String> dates) {
        if (dates == null || dates.isEmpty()) return 0;
        Calendar cal = Calendar.getInstance();
        String today = dateOf(cal.getTimeInMillis());
        if (!dates.contains(today)) {
            cal.add(Calendar.DAY_OF_MONTH, -1);
            if (!dates.contains(dateOf(cal.getTimeInMillis()))) return 0;
        }
        int streak = 0;
        while (dates.contains(dateOf(cal.getTimeInMillis()))) {
            streak++;
            cal.add(Calendar.DAY_OF_MONTH, -1);
            if (streak > 3650) break;
        }
        return streak;
    }

    // ---- Todo Sets (待办集) ----
    static ArrayList<JSONObject> loadSets(Context c) {
        ArrayList<JSONObject> list = new ArrayList<>();
        try {
            for (Object raw : setsDb(c).getAll().values()) {
                if (raw == null) continue;
                try { list.add(new JSONObject(raw.toString())); } catch (JSONException ignored) {}
            }
            Collections.sort(list, (a, b) -> Long.compare(a.optLong("createdAt", 0L), b.optLong("createdAt", 0L)));
        } catch (Exception ignored) {}
        return list;
    }

    static boolean saveSet(Context c, JSONObject s) {
        String id = s.optString("id");
        if (id.isEmpty()) return false;
        return setsDb(c).edit().putString(id, s.toString()).commit();
    }

    static boolean deleteSet(Context c, String id) {
        if (id.isEmpty()) return false;
        SharedPreferences.Editor edit = Alarms.db(c).edit();
        for (Map.Entry<String, ?> entry : Alarms.db(c).getAll().entrySet()) {
            try {
                JSONObject task = new JSONObject(entry.getValue().toString());
                if (id.equals(task.optString("setId"))) edit.putString(entry.getKey(), task.put("setId", "").toString());
            } catch (JSONException e) { return false; }
        }
        return edit.commit() && setsDb(c).edit().remove(id).commit();
    }

    // ---- Future Countdowns (未来倒计时) ----
    static ArrayList<JSONObject> loadCountdowns(Context c) {
        ArrayList<JSONObject> list = new ArrayList<>();
        try {
            for (Object raw : countdownsDb(c).getAll().values()) {
                if (raw == null) continue;
                try { list.add(new JSONObject(raw.toString())); } catch (JSONException ignored) {}
            }
            Collections.sort(list, (a, b) -> Long.compare(a.optLong("targetMs", 0L), b.optLong("targetMs", 0L)));
        } catch (Exception ignored) {}
        return list;
    }

    static boolean saveCountdown(Context c, JSONObject item) {
        String id = item.optString("id");
        if (id.isEmpty()) return false;
        return countdownsDb(c).edit().putString(id, item.toString()).commit();
    }

    static boolean deleteCountdown(Context c, String id) {
        return countdownsDb(c).edit().remove(id).commit();
    }

    // ---- Experiences (经历手记) ----
    static ArrayList<JSONObject> loadExperiences(Context c) {
        ArrayList<JSONObject> list = new ArrayList<>();
        try {
            for (Object raw : expDb(c).getAll().values()) {
                if (raw == null) continue;
                try { list.add(new JSONObject(raw.toString())); } catch (JSONException ignored) {}
            }
            Collections.sort(list, (a, b) -> Long.compare(b.optLong("createdAt", 0L), a.optLong("createdAt", 0L)));
        } catch (Exception ignored) {}
        return list;
    }

    static boolean saveExperience(Context c, JSONObject exp) {
        String id = exp.optString("id");
        if (id.isEmpty()) return false;
        return expDb(c).edit().putString(id, exp.toString()).commit();
    }

    static boolean deleteExperience(Context c, String id) {
        return expDb(c).edit().remove(id).commit();
    }

    // ---- Micro-Action Pool (待领池) ----
    static ArrayList<JSONObject> defaultPool() {
        ArrayList<JSONObject> out = new ArrayList<>();
        String[][] seeds = {
            {"p_read", "整理今日阅读批注与三张核心卡片", "阅读", "30", "30,10", "不用追求完整，挑一句最有触动的写下来"},
            {"p_stretch", "离开屏幕做十分钟安静伸展", "身体", "15", "10", "松开肩膀与颈椎，让呼吸慢下来"},
            {"p_reflect", "写下今天最踏实的三件小事", "觉察", "15", "15", "微小的推进也值得被看见"},
            {"p_clear", "清理桌面与未读通知收件箱", "节律", "20", "10", "还给明天一个干净的起点"},
            {"p_book", "睡前安静阅读二十页纸质书", "阅读", "30", "15", "放下手机，留一段不被打扰的晚间留白"},
            {"p_work_audit", "记录一周内最耗神与被软件替代的工作环节", "觉察", "15", "10", "记下最费心力的卡点与已被工具或机器接管的环节，一键生成同事对照单"}
        };
        for (String[] s : seeds) {
            try {
                JSONArray leads = new JSONArray();
                for (String n : s[4].split(",")) leads.put(Integer.parseInt(n));
                out.add(new JSONObject()
                    .put("id", s[0]).put("title", s[1]).put("topic", s[2])
                    .put("mins", Integer.parseInt(s[3])).put("leads", leads).put("hint", s[5]));
            } catch (JSONException ignored) {}
        }
        return out;
    }

    static ArrayList<JSONObject> loadPool(Context c) {
        String raw = "";
        try { raw = poolDb(c).getString("items", ""); } catch (Exception ignored) {}
        if (raw == null || raw.trim().isEmpty()) return defaultPool();
        ArrayList<JSONObject> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !o.optString("title").isEmpty()) out.add(o);
            }
        } catch (JSONException ignored) {}
        return out.isEmpty() ? defaultPool() : out;
    }

    static boolean savePool(Context c, List<JSONObject> items) {
        if (items == null) return false;
        JSONArray arr = new JSONArray();
        for (JSONObject o : items) if (o != null) arr.put(o);
        return poolDb(c).edit().putString("items", arr.toString()).commit();
    }

    // ---- 7-Day Work Drain vs Software Replacement Ledger ----
    static String weekStartOf(String ymd) {
        Calendar cal = Calendar.getInstance();
        try {
            if (ymd != null && ymd.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(ymd);
                if (d != null) cal.setTime(d);
            }
        } catch (Exception ignored) {}
        int dow = cal.get(Calendar.DAY_OF_WEEK);
        int delta = (dow == Calendar.SUNDAY) ? -6 : (Calendar.MONDAY - dow);
        cal.add(Calendar.DAY_OF_YEAR, delta);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
    }

    static JSONObject normalizeWorkAuditForStore(JSONObject raw) {
        if (raw == null) return null;
        String stage = raw.optString("stage", raw.optString("title", "")).trim();
        if (stage.isEmpty()) return null;
        String id = raw.isNull("id") ? "" : raw.optString("id", "").trim();
        if (id.isEmpty()) id = "wa_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String date = raw.optString("date", "").trim();
        if (!date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) date = todayDate();
        String kind = "replaced".equals(raw.optString("kind")) ? "replaced" : "draining";
        String weekStart = raw.optString("weekStart", "").trim();
        if (!weekStart.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) weekStart = weekStartOf(date);
        int weeklyMins = Math.max(0, Math.min(2400, raw.optInt("weeklyMins", 30)));
        int intensity = Math.max(1, Math.min(3, raw.optInt("intensity", 2)));
        long now = System.currentTimeMillis();
        long createdAt = raw.optLong("createdAt", now);
        long updatedAt = raw.optLong("updatedAt", createdAt);
        try {
            return new JSONObject()
                .put("id", id)
                .put("date", date)
                .put("weekStart", weekStart)
                .put("kind", kind)
                .put("stage", stage)
                .put("toolOrCause", raw.optString("toolOrCause", "").trim())
                .put("weeklyMins", weeklyMins)
                .put("intensity", intensity)
                .put("note", raw.optString("note", "").trim())
                .put("createdAt", createdAt)
                .put("updatedAt", updatedAt);
        } catch (JSONException e) {
            return null;
        }
    }

    static ArrayList<JSONObject> loadWorkAudit(Context c) {
        ArrayList<JSONObject> out = new ArrayList<>();
        try {
            for (Object raw : workAuditDb(c).getAll().values()) {
                if (raw == null) continue;
                try {
                    JSONObject norm = normalizeWorkAuditForStore(new JSONObject(raw.toString()));
                    if (norm != null) out.add(norm);
                } catch (JSONException ignored) {}
            }
            Collections.sort(out, (a, b) -> {
                int cmp = b.optString("date").compareTo(a.optString("date"));
                if (cmp != 0) return cmp;
                return Long.compare(b.optLong("updatedAt"), a.optLong("updatedAt"));
            });
        } catch (Exception ignored) {}
        return out;
    }

    static boolean saveWorkAuditItem(Context c, JSONObject item) {
        JSONObject norm = normalizeWorkAuditForStore(item);
        if (norm == null) return false;
        return workAuditDb(c).edit().putString(norm.optString("id"), norm.toString()).commit();
    }

    static boolean deleteWorkAuditItem(Context c, String id) {
        if (id == null || id.isEmpty()) return false;
        return workAuditDb(c).edit().remove(id).commit();
    }

    static String workAuditDedupKey(JSONObject item) {
        return new JSONArray().put(item.optString("date")).put(item.optString("kind"))
            .put(item.optString("stage")).put(item.optString("toolOrCause"))
            .put(item.optInt("weeklyMins")).put(item.optInt("intensity")).put(item.optString("note")).toString();
    }

    static String buildColleagueComparisonText(List<JSONObject> items, String todayYmd, boolean includeNotes) {
        String endDay = (todayYmd == null || !todayYmd.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) ? todayDate() : todayYmd;
        String startDay = shiftDate(endDay, -6);
        ArrayList<JSONObject> drains = new ArrayList<>();
        ArrayList<JSONObject> replaced = new ArrayList<>();
        int drainMins = 0, savedMins = 0;
        if (items != null) {
            for (JSONObject it : items) {
                if (it == null) continue;
                String d = it.optString("date", "");
                if (d.compareTo(startDay) < 0 || d.compareTo(endDay) > 0) continue;
                if ("replaced".equals(it.optString("kind"))) {
                    replaced.add(it);
                    savedMins += Math.max(0, it.optInt("weeklyMins", 0));
                } else {
                    drains.add(it);
                    drainMins += Math.max(0, it.optInt("weeklyMins", 0));
                }
            }
        }
        Collections.sort(drains, (a, b) -> {
            int c1 = Integer.compare(b.optInt("intensity", 2), a.optInt("intensity", 2));
            return c1 != 0 ? c1 : Integer.compare(b.optInt("weeklyMins", 0), a.optInt("weeklyMins", 0));
        });
        Collections.sort(replaced, (a, b) -> {
            int c1 = Integer.compare(b.optInt("intensity", 2), a.optInt("intensity", 2));
            return c1 != 0 ? c1 : Integer.compare(b.optInt("weeklyMins", 0), a.optInt("weeklyMins", 0));
        });

        StringBuilder sb = new StringBuilder();
        sb.append("【一周工作耗神与工具替代对照单】\n")
            .append("统计周期：").append(startDay).append(" 至 ").append(endDay).append("\n")
            .append("本周概览：耗神环节 ").append(drains.size()).append(" 项（约 ").append(drainMins).append(" 分钟） · ")
            .append("软件/机器替代 ").append(replaced.size()).append(" 项（约省 ").append(savedMins).append(" 分钟）\n\n")
            .append("一、最耗神的工作环节（找卡点 · 对照是否有更省力做法）\n");
        if (drains.isEmpty()) {
            sb.append("（本周暂未记录耗神环节）\n");
        } else {
            String[] dLvl = {"", "轻度耗神", "明显耗神", "极耗神"};
            for (int i = 0; i < drains.size(); i++) {
                JSONObject it = drains.get(i);
                int lv = Math.max(1, Math.min(3, it.optInt("intensity", 2)));
                sb.append(i + 1).append(". [").append(dLvl[lv]).append(" · 约 ").append(it.optInt("weeklyMins", 30)).append(" 分钟/周] ")
                    .append(it.optString("stage")).append("\n");
                String cause = it.optString("toolOrCause", "").trim();
                if (includeNotes && !cause.isEmpty()) sb.append("   - 耗神原因：").append(cause).append("\n");
                if (includeNotes && !it.optString("note", "").trim().isEmpty()) {
                    sb.append("   - 备注：").append(it.optString("note").trim()).append("\n");
                }
                sb.append("   - 同事对照：[ ] 我也耗神   [ ] 我有省力做法：________\n");
            }
        }
        sb.append("\n二、已被软件或机器替代的环节（供复用 · 核对自动化边界）\n");
        if (replaced.isEmpty()) {
            sb.append("（本周暂未记录替代环节）\n");
        } else {
            String[] rLvl = {"", "局部辅助", "大半替代", "完全替代"};
            for (int i = 0; i < replaced.size(); i++) {
                JSONObject it = replaced.get(i);
                int lv = Math.max(1, Math.min(3, it.optInt("intensity", 2)));
                sb.append(i + 1).append(". [").append(rLvl[lv]).append(" · 约省 ").append(it.optInt("weeklyMins", 30)).append(" 分钟/周] ")
                    .append(it.optString("stage")).append("\n");
                String tool = it.optString("toolOrCause", "").trim();
                if (includeNotes && !tool.isEmpty()) sb.append("   - 替代软件/方式：").append(tool).append("\n");
                if (includeNotes && !it.optString("note", "").trim().isEmpty()) {
                    sb.append("   - 备注：").append(it.optString("note").trim()).append("\n");
                }
                sb.append("   - 同事对照：[ ] 我也在用   [ ] 可直接复用   [ ] 需注意：________\n");
            }
        }
        sb.append("\n三、与同事对照小结\n")
            .append("• 可直接互相复用的工具/脚本：\n")
            .append("• 下周最值得一起简化的 1 个耗神环节：\n")
            .append("（注：仅按字段白名单导出工作环节，不含任何个人手记、日程与照片）");
        return AiBridge.cleanForSharing(sb.toString());
    }

    // ---- Daily Plans (每日计划时间块 & 意图) ----
    static String shiftDate(String baseYmd, int deltaDays) {
        Calendar cal = Calendar.getInstance();
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(baseYmd);
            if (d != null) cal.setTime(d);
        } catch (Exception ignored) {}
        cal.add(Calendar.DAY_OF_YEAR, deltaDays);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
    }

    static JSONObject loadDailyPlan(Context c, String ymd) {
        String key = (ymd == null || ymd.trim().isEmpty()) ? todayDate() : ymd.trim();
        String raw = dailyPlansDb(c).getString(key, null);
        if (raw != null) {
            try {
                JSONObject o = new JSONObject(raw);
                if (!o.has("date")) o.put("date", key);
                if (o.optJSONArray("blocks") == null) o.put("blocks", new JSONArray());
                return o;
            } catch (Exception ignored) {}
        }
        try {
            return new JSONObject()
                .put("date", key)
                .put("intention", "")
                .put("reflection", "")
                .put("blocks", new JSONArray())
                .put("updatedAt", 0L);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static ArrayList<JSONObject> loadAllDailyPlans(Context c) {
        ArrayList<JSONObject> list = new ArrayList<>();
        for (Map.Entry<String, ?> entry : dailyPlansDb(c).getAll().entrySet()) {
            if (entry.getValue() == null) continue;
            try {
                JSONObject o = new JSONObject(entry.getValue().toString());
                if (o.optString("date").trim().isEmpty() && entry.getKey() != null) o.put("date", entry.getKey());
                list.add(o);
            } catch (Exception ignored) {}
        }
        Collections.sort(list, (a, b) -> b.optString("date").compareTo(a.optString("date")));
        return list;
    }

    static boolean appendDailyIntention(Context c, String date, String input) {
        if (!validPlanDate(date) || input == null || input.trim().isEmpty()) return false;
        try {
            String raw = dailyPlansDb(c).getString(date, null);
            JSONObject plan = raw == null ? loadDailyPlan(c, date) : new JSONObject(raw);
            if (!date.equals(plan.optString("date", ""))
                    || (plan.has("blocks") && plan.optJSONArray("blocks") == null)) return false;
            String previous = plan.optString("intention", "");
            if (previous.trim().isEmpty()) previous = plan.optString("focus", "");
            String line = input.trim();
            String next = previous.trim().isEmpty() ? line
                : previous + (previous.endsWith("\n") ? "" : "\n") + line;
            plan.put("intention", next);
            if (plan.has("focus")) plan.put("focus", next);
            return saveDailyPlan(c, plan);
        } catch (JSONException | ClassCastException invalid) {
            return false;
        }
    }

    static boolean saveDailyPlan(Context c, JSONObject plan) {
        return saveDailyPlans(c, plan);
    }

    static boolean validPlanDate(String date) {
        return date != null && date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")
            && date.equals(shiftDate(date, 0));
    }

    // One preference transaction prevents a moved block disappearing between two saves.
    static boolean saveDailyPlans(Context c, JSONObject... plans) {
        if (plans == null || plans.length == 0) return false;
        return writeDailyPlans(c, plans, true);
    }

    private static boolean writeDailyPlans(Context c, JSONObject[] plans, boolean edited) {
        SharedPreferences.Editor editor = dailyPlansDb(c).edit();
        HashSet<String> dates = new HashSet<>();
        try {
            for (JSONObject plan : plans) {
                if (plan == null) return false;
                String key = plan.optString("date").trim();
                if (key.isEmpty()) key = todayDate();
                if (!validPlanDate(key) || !dates.add(key)) return false;
                plan.put("date", key);
                if (edited) plan.put("updatedAt", System.currentTimeMillis());
                JSONArray blocks = plan.optJSONArray("blocks");
                ArrayList<JSONObject> sorted = new ArrayList<>();
                if (blocks != null) {
                    for (int i = 0; i < blocks.length(); i++) {
                        JSONObject b = blocks.optJSONObject(i);
                        if (b == null || b.optString("title").trim().isEmpty()) return false;
                        sorted.add(b);
                    }
                }
                Collections.sort(sorted, (a, b) -> Integer.compare(a.optInt("startMin", 0), b.optInt("startMin", 0)));
                plan.put("blocks", new JSONArray(sorted));
                editor.putString(key, plan.toString());
            }
            return editor.commit();
        } catch (JSONException e) {
            return false;
        }
    }

    static boolean addDailyPlanBlock(Context c, String ymd, int startMin, int endMin, String title, String note, String goalId, String taskId) {
        if (startMin < 0 || startMin >= 1440 || endMin > 1440 || endMin <= startMin) return false;
        return addDailyPlanWindow(c, ymd, startMin, endMin - startMin, title, note, goalId, taskId);
    }

    static boolean addDailyPlanWindow(Context c, String ymd, int startMin, int durationMin,
                                       String title, String note, String goalId, String taskId) {
        if (!validPlanDate(ymd) || title == null || title.trim().isEmpty()
                || startMin < 0 || startMin > 1435 || durationMin < 5 || durationMin > 1440) return false;
        int endMin = startMin + durationMin;
        int overflow = endMin - 1440;
        if (overflow > 0 && overflow < 5) return false;
        JSONObject[] plans = new JSONObject[overflow > 0 ? 2 : 1];
        try {
            for (int i = 0; i < plans.length; i++) {
                plans[i] = loadDailyPlan(c, i == 0 ? ymd : shiftDate(ymd, 1));
                plans[i].getJSONArray("blocks").put(new JSONObject()
                    .put("id", "blk_" + UUID.randomUUID().toString().substring(0, 8))
                    .put("startMin", i == 0 ? startMin : 0)
                    .put("endMin", i == 0 ? Math.min(1440, endMin) : overflow)
                    .put("title", title.trim())
                    .put("note", note == null ? "" : note)
                    .put("goalId", goalId == null ? "" : goalId.trim())
                    .put("taskId", taskId == null ? "" : taskId.trim())
                    .put("done", false));
            }
            return saveDailyPlans(c, plans);
        } catch (JSONException e) {
            return false;
        }
    }

    // ---- Cross-Platform Normalization Helpers (Android <-> Windows Lossless Parity) ----
    static int parseMinOfDay(String hhmm, int fallback) {
        if (hhmm == null) return fallback;
        String s = hhmm.trim();
        if (!s.matches("[0-9]{1,2}:[0-9]{2}")) return fallback;
        if ("24:00".equals(s)) return 1440;
        String[] parts = s.split(":");
        if (parts.length != 2) return fallback;
        try {
            int h = Integer.parseInt(parts[0].trim());
            int m = Integer.parseInt(parts[1].trim());
            if (h < 0 || h > 23 || m < 0 || m > 59) return fallback;
            return h * 60 + m;
        } catch (Exception e) { return fallback; }
    }

    static String formatMinOfDay(int minOfDay) {
        int m = Math.max(0, Math.min(1440, minOfDay));
        if (m == 1440) return "24:00";
        return String.format(Locale.US, "%02d:%02d", m / 60, m % 60);
    }

    static boolean isEmptyDailyPlan(JSONObject dp) {
        if (dp == null) return true;
        String intent = dp.optString("intention", "").trim();
        if (intent.isEmpty()) intent = dp.optString("focus", "").trim();
        String refl = dp.optString("reflection", "").trim();
        JSONArray blks = dp.optJSONArray("blocks");
        int validBlks = 0;
        if (blks != null) {
            for (int i = 0; i < blks.length(); i++) {
                JSONObject b = blks.optJSONObject(i);
                if (b != null && !b.optString("title").trim().isEmpty()) validBlks++;
            }
        }
        return intent.isEmpty() && refl.isEmpty() && validBlks == 0;
    }

    static JSONObject normalizeDailyPlanForStore(JSONObject raw, String fallbackDate) throws IOException {
        String date = raw == null ? fallbackDate : raw.optString("date", "").trim();
        if (date.isEmpty()) date = fallbackDate;
        String intention = raw == null ? "" : raw.optString("intention", "");
        if (intention.trim().isEmpty() && raw != null) intention = raw.optString("focus", "");
        String reflection = raw == null ? "" : raw.optString("reflection", "");
        long updatedAt = raw == null ? System.currentTimeMillis() : raw.optLong("updatedAt", System.currentTimeMillis());
        JSONArray outBlocks = new JSONArray();
        JSONArray inBlocks = raw == null ? null : raw.optJSONArray("blocks");
        if (raw != null && !raw.isNull("blocks") && inBlocks == null) throw new IOException("每日计划时间块格式无效。");
        if (inBlocks != null) {
            for (int i = 0; i < inBlocks.length(); i++) {
                JSONObject b = inBlocks.optJSONObject(i);
                String bt = b == null || b.isNull("title") ? "" : b.optString("title").trim();
                if (bt.isEmpty()) throw new IOException(date + " 的时间块标题缺失。");
                String bid = b.optString("id", "").trim();
                if (bid.isEmpty()) bid = "blk_" + UUID.randomUUID().toString().substring(0, 8);
                int sMin = b.isNull("startMin") ? parseMinOfDay(b.optString("start"), -1) : b.optInt("startMin", -1);
                int eMin = b.isNull("endMin") ? parseMinOfDay(b.optString("end"), -1) : b.optInt("endMin", -1);
                if (sMin < 0 || eMin <= sMin || eMin > 1440) {
                    throw new IOException(date + " 的第 " + (i + 1) + " 个时间块无效，请检查备份。");
                }
                try {
                    JSONObject nb = new JSONObject()
                        .put("id", bid).put("startMin", sMin).put("endMin", eMin)
                        .put("title", bt)
                        .put("note", b.optString("note", ""))
                        .put("done", b.optBoolean("done", false))
                        .put("taskId", b.optString("taskId", "").trim())
                        .put("goalId", b.optString("goalId", "").trim());
                    String cat = b.optString("category", "").trim();
                    if (!cat.isEmpty()) nb.put("category", cat);
                    outBlocks.put(nb);
                } catch (JSONException ex) { throw new IOException("时间块解析失败。", ex); }
            }
        }
        try {
            return new JSONObject()
                .put("date", date).put("intention", intention).put("reflection", reflection)
                .put("blocks", outBlocks).put("updatedAt", updatedAt);
        } catch (JSONException ex) { throw new IOException("每日计划解析失败。", ex); }
    }

    static String combineWhyAndNote(String why, String note) {
        String w = why == null ? "" : why.trim();
        String n = note == null ? "" : note.trim();
        if (w.isEmpty()) return n;
        if (n.isEmpty()) return w;
        return w + "\n\n" + n;
    }

    // ---- Long-Term Planning Goals (长期规划与里程碑) ----
    static final String[] GOAL_HORIZON_KEYS = {"week", "month", "quarter", "year", "vision"};
    static final String[] GOAL_HORIZON_LABELS = {"本周", "本月", "本季", "年度", "长期愿景"};

    static String normalizeGoalHorizonKey(String raw) {
        if (raw == null) return "month";
        String s = raw.trim();
        for (int i = 0; i < GOAL_HORIZON_KEYS.length; i++) {
            if (GOAL_HORIZON_KEYS[i].equalsIgnoreCase(s) || GOAL_HORIZON_LABELS[i].equals(s)) {
                return GOAL_HORIZON_KEYS[i];
            }
        }
        return "month";
    }

    static String goalHorizonLabel(String key) {
        String norm = normalizeGoalHorizonKey(key);
        for (int i = 0; i < GOAL_HORIZON_KEYS.length; i++) {
            if (GOAL_HORIZON_KEYS[i].equals(norm)) return GOAL_HORIZON_LABELS[i];
        }
        return "长期规划";
    }

    static String goalStatus(JSONObject g) {
        if (g == null) return "active";
        String st = g.optString("status", "").trim().toLowerCase(Locale.US);
        if ("achieved".equals(st) || "paused".equals(st) || "active".equals(st)) return st;
        if ("archived".equals(st) || g.optBoolean("archived", false)) return "achieved";
        return "active";
    }

    private static String goalImportKey(JSONObject goal) {
        return goal.optString("title").trim() + "\0" + normalizeGoalHorizonKey(goal.optString("horizon"))
            + "\0" + goal.optString("targetDate").trim();
    }

    static JSONObject normalizeLongGoalForStore(JSONObject raw) {
        if (raw == null) return null;
        String gt = raw.isNull("title") ? "" : raw.optString("title").trim();
        if (gt.isEmpty()) return null;
        String gid = raw.isNull("id") ? "" : raw.optString("id", "").trim();
        if (gid.isEmpty()) gid = "goal_" + UUID.randomUUID().toString().substring(0, 8);
        String horizon = normalizeGoalHorizonKey(raw.optString("horizon", raw.optString("horizonKey", "month")));
        String why = raw.optString("why", "");
        String note = raw.optString("note", "");
        String vision = raw.optString("vision", "").trim();
        if (why.trim().isEmpty() && note.trim().isEmpty() && !vision.isEmpty()) {
            String normV = vision.replace("\r\n", "\n");
            int sep = normV.indexOf("\n\n");
            if (sep >= 0) {
                why = normV.substring(0, sep).trim();
                note = normV.substring(sep + 2).trim();
            } else {
                int nl = normV.indexOf('\n');
                if (nl >= 0) { why = normV.substring(0, nl).trim(); note = normV.substring(nl + 1).trim(); }
                else { why = normV.trim(); }
            }
        }
        String status = goalStatus(raw);
        boolean archived = "achieved".equals(status) || raw.optBoolean("archived", false);
        JSONArray outMs = new JSONArray();
        JSONArray inMs = raw.optJSONArray("milestones");
        if (inMs != null) {
            for (int i = 0; i < inMs.length(); i++) {
                JSONObject m = inMs.optJSONObject(i);
                if (m == null) continue;
                String mt = m.optString("t", "").trim();
                if (mt.isEmpty()) mt = m.optString("title", "").trim();
                if (mt.isEmpty()) mt = m.optString("text", "").trim();
                if (mt.isEmpty()) continue;
                boolean md = (m.has("d") && !m.isNull("d")) ? m.optBoolean("d", false) : m.optBoolean("done", false);
                try {
                    JSONObject nm = new JSONObject().put("t", mt).put("d", md);
                    String mid = m.optString("id", "").trim();
                    if (!mid.isEmpty()) nm.put("id", mid);
                    outMs.put(nm);
                } catch (Exception ignored) {}
            }
        }
        try {
            JSONObject g = new JSONObject()
                .put("id", gid).put("title", gt).put("horizon", horizon)
                .put("targetDate", raw.optString("targetDate", "").trim())
                .put("why", why).put("note", note)
                .put("status", status).put("archived", archived)
                .put("progress", Math.max(0, Math.min(100, raw.optInt("progress", 0))))
                .put("milestones", outMs)
                .put("createdAt", raw.optLong("createdAt", System.currentTimeMillis()));
            String cat = raw.optString("category", "").trim();
            if (!cat.isEmpty()) g.put("category", cat);
            return g;
        } catch (Exception e) { return null; }
    }

    static ArrayList<JSONObject> loadLongGoals(Context c) {
        ArrayList<JSONObject> list = new ArrayList<>();
        for (Object raw : longGoalsDb(c).getAll().values()) {
            if (raw == null) continue;
            try { list.add(new JSONObject(raw.toString())); } catch (Exception ignored) {}
        }
        Collections.sort(list, (a, b) -> {
            int ra = "active".equals(goalStatus(a)) ? 0 : ("paused".equals(goalStatus(a)) ? 1 : 2);
            int rb = "active".equals(goalStatus(b)) ? 0 : ("paused".equals(goalStatus(b)) ? 1 : 2);
            if (ra != rb) return Integer.compare(ra, rb);
            String ta = a.optString("targetDate", "9999-12-31");
            String tb = b.optString("targetDate", "9999-12-31");
            if (ta.isEmpty()) ta = "9999-12-31";
            if (tb.isEmpty()) tb = "9999-12-31";
            int cmp = ta.compareTo(tb);
            if (cmp != 0) return cmp;
            return Long.compare(b.optLong("createdAt", 0L), a.optLong("createdAt", 0L));
        });
        return list;
    }

    static boolean saveLongGoal(Context c, JSONObject goal) {
        if (goal == null) return false;
        String id = goal.optString("id").trim();
        if (id.isEmpty()) {
            id = "goal_" + UUID.randomUUID().toString().substring(0, 8);
            try { goal.put("id", id); } catch (Exception ignored) {}
        }
        return longGoalsDb(c).edit().putString(id, goal.toString()).commit();
    }

    static boolean deleteLongGoal(Context c, String id) {
        return id != null && !id.isEmpty() && longGoalsDb(c).edit().remove(id).commit();
    }

    static int computeGoalProgressPct(JSONObject goal) {
        if (goal == null) return 0;
        JSONArray ms = goal.optJSONArray("milestones");
        if (ms != null && ms.length() > 0) {
            int done = 0;
            for (int i = 0; i < ms.length(); i++) {
                JSONObject m = ms.optJSONObject(i);
                if (m != null && ((m.has("d") && !m.isNull("d")) ? m.optBoolean("d", false) : m.optBoolean("done", false))) done++;
            }
            return Math.round(done * 100f / ms.length());
        }
        return Math.max(0, Math.min(100, goal.optInt("progress", 0)));
    }

    // ---- Cross-Device Compatible Backup (grow-personal-backup-v1 + V2/V3 extensions) ----
    static SharedPreferences usageDb(Context c) { return c.getSharedPreferences("phone_usage", 0); }

    static JSONObject phoneRecord(JSONObject raw) throws Exception {
        if (raw == null || !validPlanDate(raw.optString("date"))) throw new IOException("用机记录日期无效");
        JSONObject o = new JSONObject().put("date", raw.getString("date"));
        for (String key : new String[]{"totalMinutes","productivePct","leisurePct"}) {
            if (raw.isNull(key) || raw.optString(key).trim().isEmpty()) continue;
            double n = raw.getDouble(key);
            if (!Double.isFinite(n) || n < 0 || n > (key.equals("totalMinutes") ? 1440 : 100))
                throw new IOException("请检查用机分钟与百分比");
            o.put(key, n);
        }
        if (o.optDouble("productivePct", 0) + o.optDouble("leisurePct", 0) > 100)
            throw new IOException("有效和刷屏占比之和不能超过 100%");
        for (String key : new String[]{"topApps","triggers"}) {
            JSONArray a = raw.optJSONArray(key);
            if (a == null && !raw.isNull(key)) throw new IOException("用机标签格式无效");
            if (a == null) a = new JSONArray();
            for (int i = 0; i < a.length(); i++)
                if (!(a.get(i) instanceof String)) throw new IOException("请填写应用名称或触发点");
            o.put(key, a);
        }
        if (!raw.isNull("leisureByHour")) {
            JSONArray hours=raw.optJSONArray("leisureByHour");
            if(hours==null || hours.length()!=24)throw new IOException("分时用机应为 24 个小时");
            for(int i=0;i<24;i++){
                Object v=hours.get(i);
                if(!(v instanceof Number)||hours.getDouble(i)!=hours.getInt(i)||hours.getInt(i)<0||hours.getInt(i)>60)
                    throw new IOException("分时分钟数应为 0 到 60 的整数");
            }
            o.put("leisureByHour",hours);
        }
        if (!raw.isNull("valuableNotes") && !(raw.get("valuableNotes") instanceof String))
            throw new IOException("用机笔记格式无效");
        return o.put("valuableNotes", raw.optString("valuableNotes", ""));
    }

    static JSONArray phoneUsage(Context c) throws Exception {
        JSONArray out = new JSONArray();
        SharedPreferences db = usageDb(c);
        for (String date : new TreeSet<>(db.getAll().keySet()))
            out.put(phoneRecord(new JSONObject(db.getString(date, ""))));
        return out;
    }

    static class BackupPlan {
        final ReviewBackup reviews = new ReviewBackup();
        final ArrayList<JSONObject> newUsage = new ArrayList<>();
        int skippedUsage;
        final ArrayList<JSONObject> newTasks = new ArrayList<>();
        final ArrayList<JSONObject> newExps = new ArrayList<>();
        final ArrayList<JSONObject> newPool = new ArrayList<>();
        final ArrayList<JSONObject> newSessions = new ArrayList<>();
        final ArrayList<JSONObject> newSets = new ArrayList<>();
        final ArrayList<JSONObject> newCountdowns = new ArrayList<>();
        final ArrayList<JSONObject> newWorkAlarms = new ArrayList<>();
        final ArrayList<JSONObject> newDailyPlans = new ArrayList<>();
        final ArrayList<JSONObject> newLongGoals = new ArrayList<>();
        final ArrayList<JSONObject> newWorkAudit = new ArrayList<>();
        final HashMap<String, byte[]> photoBytes = new HashMap<>();
        int skipTasks, skipExps, skipPool, skipWorkAlarms, skipDailyPlans, skipLongGoals, skipWorkAudit;
        String summary;
    }

    static byte[] readFileBytes(File f, int maxBytes) throws IOException {
        if (f.length() > maxBytes) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) > 0) out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    static String buildBackupJson(Context c) throws Exception {
        return buildBackupJson(c, new HashSet<>());
    }

    static String buildBackupJson(Context c, Set<String> missingPhotos) throws Exception {
        return backupData(c, missingPhotos).toString(2);
    }

    static JSONObject backupData(Context c, Set<String> missingPhotos) throws Exception {
        JSONArray tasksArr = new JSONArray();
        for (Object raw : Alarms.db(c).getAll().values()) {
            if (raw == null) continue;
            try {
                JSONObject t = new JSONObject(raw.toString());
                JSONObject out = new JSONObject()
                    .put("id", t.optString("id"))
                    .put("title", t.optString("title"))
                    .put("topic", t.optString("topic", "行动"))
                    .put("slot", t.optString("slot", "day"))
                    .put("focused", t.optBoolean("focused", false))
                    .put("note", t.optString("note", ""))
                    .put("endMs", t.optLong("end", 0L))
                    .put("leads", t.optJSONArray("leads") != null ? t.optJSONArray("leads") : new JSONArray())
                    .put("reminderCount", t.optJSONArray("leads") == null ? 0 : t.optJSONArray("leads").length())
                    .put("done", t.optBoolean("done", false))
                    .put("completedAt", t.optLong("completedAt"))
                    .put("focusMins", t.optInt("focusMins", 25))
                    .put("isHabit", t.optBoolean("isHabit", false))
                    .put("habitGoalMins", t.optInt("habitGoalMins", 0))
                    .put("scene", t.optInt("scene", 0))
                    .put("hasDeadline", t.optBoolean("hasDeadline", t.optJSONArray("leads") != null && t.optJSONArray("leads").length() > 0))
                    .put("setId", t.optString("setId", ""))
                    .put("poolId", t.optString("poolId", ""))
                    .put("goalId", t.optString("goalId", ""))
                    .put("subtasks", t.optJSONArray("subtasks") != null ? t.optJSONArray("subtasks") : new JSONArray())
                    .put("createdAt", t.optLong("createdAt", System.currentTimeMillis()));
                if (t.has("plannedDate")) out.put("plannedDate", t.optString("plannedDate"));
                if (t.has("sortOrder")) out.put("sortOrder", t.optInt("sortOrder", Integer.MAX_VALUE));
                tasksArr.put(out);
            } catch (JSONException ignored) {}
        }

        ArrayList<JSONObject> exps = loadExperiences(c);
        JSONArray expsArr = new JSONArray();
        JSONObject photoData = new JSONObject();
        File dir = missingPhotos == null ? null : attDir(c);
        for (JSONObject ex : exps) {
            expsArr.put(ex);
            if (missingPhotos == null) continue;
            JSONArray ph = ex.optJSONArray("photos");
            if (ph != null) {
                for (int i = 0; i < ph.length(); i++) {
                    String fn = new File(ph.optString(i)).getName();
                    if (fn.isEmpty() || photoData.has(fn)) continue;
                    File f = new File(dir, fn);
                    if (f.isFile() && f.length() > 0 && f.length() <= 2097152L) {
                        byte[] bytes = readFileBytes(f, 2097152);
                        if (bytes != null) {
                            photoData.put(fn, android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP));
                        }
                    }
                    if (!photoData.has(fn)) missingPhotos.add(fn);
                }
            }
        }

        JSONArray poolArr = new JSONArray();
        for (JSONObject p : loadPool(c)) poolArr.put(p);
        JSONArray sessArr = new JSONArray();
        for (JSONObject s : loadSessions(c)) sessArr.put(s);
        JSONArray setsArr = new JSONArray();
        for (JSONObject s : loadSets(c)) setsArr.put(s);
        JSONArray cdArr = new JSONArray();
        for (JSONObject cd : loadCountdowns(c)) cdArr.put(cd);
        JSONArray workArr = new JSONArray();
        for (JSONObject wa : WorkSchedule.loadAll(c)) workArr.put(wa);
        JSONArray dailyArr = new JSONArray();
        for (JSONObject dp : loadAllDailyPlans(c)) {
            if (isEmptyDailyPlan(dp)) continue;
            String intent = dp.optString("intention", "");
            if (intent.trim().isEmpty()) intent = dp.optString("focus", "");
            JSONArray outBlks = new JSONArray();
            JSONArray inBlks = dp.optJSONArray("blocks");
            if (inBlks != null) {
                for (int i = 0; i < inBlks.length(); i++) {
                    JSONObject b = inBlks.optJSONObject(i);
                    if (b == null || b.optString("title").trim().isEmpty()) continue;
                    int sMin = b.getInt("startMin");
                    int eMin = b.getInt("endMin");
                    outBlks.put(new JSONObject()
                        .put("id", b.optString("id", ""))
                        .put("startMin", sMin).put("endMin", eMin)
                        .put("start", formatMinOfDay(sMin)).put("end", formatMinOfDay(eMin))
                        .put("title", b.optString("title", "").trim())
                        .put("category", b.optString("category", "").isEmpty() ? "行动" : b.optString("category"))
                        .put("note", b.optString("note", ""))
                        .put("done", b.optBoolean("done", false))
                        .put("taskId", b.optString("taskId", ""))
                        .put("goalId", b.optString("goalId", "")));
                }
            }
            dailyArr.put(new JSONObject()
                .put("date", dp.optString("date", ""))
                .put("intention", intent).put("focus", intent)
                .put("reflection", dp.optString("reflection", ""))
                .put("updatedAt", dp.optLong("updatedAt", 0L))
                .put("blocks", outBlks));
        }
        JSONArray goalsArr = new JSONArray();
        for (JSONObject g : loadLongGoals(c)) {
            String hKey = normalizeGoalHorizonKey(g.optString("horizon", "month"));
            String why = g.optString("why", "");
            String note = g.optString("note", "");
            String st = goalStatus(g);
            JSONArray outMs = new JSONArray();
            JSONArray inMs = g.optJSONArray("milestones");
            if (inMs != null) {
                for (int i = 0; i < inMs.length(); i++) {
                    JSONObject m = inMs.optJSONObject(i);
                    if (m == null) continue;
                    String mt = m.optString("t", m.optString("title", "")).trim();
                    if (mt.isEmpty()) continue;
                    boolean md = (m.has("d") && !m.isNull("d")) ? m.optBoolean("d", false) : m.optBoolean("done", false);
                    String mid = m.optString("id", "").trim();
                    if (mid.isEmpty()) mid = "m_" + i;
                    outMs.put(new JSONObject().put("id", mid).put("t", mt).put("d", md).put("title", mt).put("done", md));
                }
            }
            goalsArr.put(new JSONObject()
                .put("id", g.optString("id", ""))
                .put("title", g.optString("title", ""))
                .put("horizon", hKey).put("horizonLabel", goalHorizonLabel(hKey))
                .put("category", g.optString("category", "").isEmpty() ? "行动" : g.optString("category"))
                .put("targetDate", g.optString("targetDate", ""))
                .put("why", why).put("note", note).put("vision", combineWhyAndNote(why, note))
                .put("progress", computeGoalProgressPct(g))
                .put("status", st).put("archived", "achieved".equals(st) || g.optBoolean("archived", false))
                .put("createdAt", g.optLong("createdAt", 0L))
                .put("milestones", outMs));
        }

        JSONArray workAuditArr = new JSONArray();
        for (JSONObject wa : loadWorkAudit(c)) workAuditArr.put(wa);

        JSONObject bundle = new JSONObject()
            .put("schema", "grow-personal-backup-v1")
            .put("exportedAt", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(new Date()))
            .put("theme", getThemeKey(c))
            .put("tasks", tasksArr)
            .put("experiences", expsArr)
            .put("pool", poolArr)
            .put("sessions", sessArr)
            .put("sets", setsArr)
            .put("countdowns", cdArr)
            .put("workAlarms", workArr)
            .put("dailyPlans", dailyArr)
            .put("longGoals", goalsArr)
            .put("workAudit", workAuditArr)
            .put("phoneUsage", phoneUsage(c))
            .put("aiDigests", ReviewBackup.export(c,false))
            .put("aiActionQueue", ReviewBackup.export(c,true))
            .put("photoData", photoData);
        return bundle;
    }

    static BackupPlan inspectBackupJson(Context c, String raw) throws Exception {
        if (raw == null || raw.trim().isEmpty()) throw new Exception("备份文件为空，未修改任何现有记录。");
        JSONObject doc;
        try { doc = new JSONObject(raw); } catch (JSONException e) {
            throw new Exception("备份文件 JSON 格式损坏，无法解析；现有记录保持不变。");
        }
        for (String section : new String[] {"tasks", "experiences", "pool", "sessions", "sets",
                "countdowns", "workAlarms", "dailyPlans", "longGoals", "workAudit", "phoneUsage", "aiDigests", "aiActionQueue"}) {
            if (!doc.isNull(section) && doc.optJSONArray(section) == null) {
                throw new IOException("备份中的 " + section + " 格式无效，未修改任何记录。");
            }
        }
        JSONArray inTasks = doc.optJSONArray("tasks");
        JSONArray inExps = doc.optJSONArray("experiences");
        JSONArray inPool = doc.optJSONArray("pool");
        JSONArray inSessions = doc.optJSONArray("sessions");
        JSONArray inSets = doc.optJSONArray("sets");
        JSONArray inCds = doc.optJSONArray("countdowns");
        JSONArray inWork = doc.optJSONArray("workAlarms");
        JSONArray inDaily = doc.optJSONArray("dailyPlans");
        JSONArray inGoals = doc.optJSONArray("longGoals");
        JSONArray inWorkAudit = doc.optJSONArray("workAudit");
        if (inTasks == null && inExps == null && inPool == null && inSessions == null && inSets == null
                && inCds == null && inWork == null && inDaily == null && inGoals == null
                && inWorkAudit == null && doc.optJSONArray("phoneUsage") == null
                && doc.optJSONArray("aiDigests")==null && doc.optJSONArray("aiActionQueue")==null) {
            throw new Exception("未在文件中识别到有效数据，现有记录保持不变。");
        }

        HashSet<String> seenTaskId = new HashSet<>(), seenTaskKey = new HashSet<>();
        for (Object v : Alarms.db(c).getAll().values()) {
            if (v == null) continue;
            try {
                JSONObject t = new JSONObject(v.toString());
                seenTaskId.add(t.optString("id"));
                seenTaskKey.add(t.optString("title").trim() + "|" + t.optLong("end", 0L));
            } catch (JSONException ignored) {}
        }
        HashSet<String> seenExpId = new HashSet<>(), seenExpKey = new HashSet<>();
        for (JSONObject x : loadExperiences(c)) {
            seenExpId.add(x.optString("id"));
            seenExpKey.add(x.optString("date") + "|" + x.optString("range") + "|" + x.optString("body").trim());
        }
        HashSet<String> seenPoolId = new HashSet<>(), seenPoolTitle = new HashSet<>();
        for (JSONObject p : loadPool(c)) {
            seenPoolId.add(p.optString("id"));
            seenPoolTitle.add(p.optString("title").trim());
        }

        BackupPlan plan = new BackupPlan();
        plan.reviews.inspect(c,doc);
        JSONArray usage = doc.optJSONArray("phoneUsage");
        if (usage != null) {
            Set<String> dates = new HashSet<>(usageDb(c).getAll().keySet());
            for (int i = 0; i < usage.length(); i++) {
                JSONObject item = phoneRecord(usage.optJSONObject(i));
                if (dates.add(item.getString("date"))) plan.newUsage.add(item);
                else plan.skippedUsage++;
            }
        }
        if (inTasks != null) {
            for (int i = 0; i < inTasks.length(); i++) {
                JSONObject it = inTasks.optJSONObject(i);
                if (it == null) continue;
                String tt = it.optString("title").trim();
                if (tt.isEmpty()) continue;
                long endMs = it.optLong("endMs", 0L);
                if (endMs <= 0L) {
                    long ev = it.optLong("end", 0L);
                    if (ev > 10000000000000000L) endMs = (ev - 621355968000000000L) / 10000L;
                    else endMs = ev;
                }
                if (endMs <= 0L && it.optJSONObject("deadline") != null) {
                    endMs = it.optJSONObject("deadline").optLong("endAt", 0L);
                }
                // Tasks generated from goals can have no deadline. Never manufacture an alarm time.
                if (endMs <= 0L) {
                    if (it.optBoolean("hasDeadline", false)) throw new IOException("任务截止时间无效，请检查备份。");
                    endMs = 0L;
                }
                String tid = it.isNull("id") ? "" : it.optString("id").trim();
                boolean matchByTime = endMs > 0L || tid.isEmpty();
                if (tid.isEmpty()) tid = UUID.randomUUID().toString();
                String tkey = tt + "|" + endMs;
                if (seenTaskId.contains(tid) || (matchByTime && seenTaskKey.contains(tkey))) { plan.skipTasks++; continue; }
                seenTaskId.add(tid); seenTaskKey.add(tkey);

                JSONArray rawLeads = it.optJSONArray("leads");
                if (rawLeads == null && it.optJSONObject("deadline") != null) {
                    rawLeads = it.optJSONObject("deadline").optJSONArray("leads");
                }
                TreeSet<Integer> clean = new TreeSet<>();
                if (endMs > 0L && rawLeads != null) {
                    for (int j = 0; j < rawLeads.length(); j++) {
                        int m = rawLeads.optInt(j, -1);
                        if (m >= 1 && m <= 525600 && clean.size() < 8) clean.add(m);
                    }
                }
                JSONArray leadsOut = new JSONArray();
                for (int m : clean) leadsOut.put(m);

                JSONObject row = new JSONObject()
                    .put("id", tid).put("title", tt)
                    .put("topic", it.optString("topic").isEmpty() ? "行动" : it.optString("topic"))
                    .put("slot", "evening".equals(it.optString("slot")) ? "evening" : "day")
                    .put("focused", false)
                    .put("note", it.optString("note", ""))
                    .put("end", endMs)
                    .put("done", it.optBoolean("done", false))
                    .put("completedAt", it.optLong("completedAt"))
                    .put("leads", leadsOut)
                    .put("focusMins", Math.max(1, it.optInt("focusMins", 25)))
                    .put("isHabit", it.optBoolean("isHabit", false))
                    .put("habitGoalMins", Math.max(0, it.optInt("habitGoalMins", 0)))
                    .put("scene", it.optInt("scene", i % Themes.SCENES.length))
                    .put("hasDeadline", it.optBoolean("hasDeadline", leadsOut.length() > 0))
                    .put("setId", it.optString("setId", ""))
                    .put("poolId", it.optString("poolId", ""))
                    .put("goalId", it.optString("goalId", ""))
                    .put("subtasks", it.optJSONArray("subtasks") != null ? it.optJSONArray("subtasks") : new JSONArray())
                    .put("createdAt", it.optLong("createdAt", System.currentTimeMillis()));
                if (it.optString("plannedDate").matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) row.put("plannedDate", it.optString("plannedDate"));
                if (it.has("sortOrder")) row.put("sortOrder", Math.max(0, it.optInt("sortOrder", Integer.MAX_VALUE)));
                plan.newTasks.add(row);
            }
        }

        HashSet<String> needPhotos = new HashSet<>();
        if (inExps != null) {
            for (int i = 0; i < inExps.length(); i++) {
                JSONObject it = inExps.optJSONObject(i);
                if (it == null) continue;
                String bd = it.optString("body");
                if (bd.trim().isEmpty()) continue;
                String eid = it.optString("id").trim();
                if (eid.isEmpty()) eid = UUID.randomUUID().toString();
                String dt = it.optString("date").trim();
                if (dt.isEmpty()) dt = todayDate();
                String rg = it.optString("range").trim();
                if (rg.isEmpty()) rg = "00:00-00:30";
                String ekey = dt + "|" + rg + "|" + bd.trim();
                if (seenExpId.contains(eid) || seenExpKey.contains(ekey)) { plan.skipExps++; continue; }
                seenExpId.add(eid); seenExpKey.add(ekey);

                JSONArray phOut = new JSONArray();
                JSONArray phIn = it.optJSONArray("photos");
                if (phIn != null) {
                    for (int j = 0; j < phIn.length(); j++) {
                        String pn = phIn.optString(j).trim();
                        if (pn.isEmpty()) continue;
                        if (pn.equals(".") || pn.equals("..") || !pn.equals(new File(pn).getName())
                                || pn.indexOf('\\') >= 0 || pn.indexOf('\0') >= 0) {
                            throw new IOException("备份中的附件名称无效。");
                        }
                        phOut.put(pn);
                        needPhotos.add(pn);
                    }
                }
                String title = it.optString("title").trim();
                if (title.isEmpty()) title = Main.headingFor(bd);
                JSONObject exp = new JSONObject()
                    .put("id", eid)
                    .put("createdAt", it.optLong("createdAt", System.currentTimeMillis() - i))
                    .put("date", dt).put("range", rg)
                    .put("topic", it.optString("topic").isEmpty() ? "觉察" : it.optString("topic"))
                    .put("mood", it.optString("mood"))
                    .put("title", title).put("body", bd)
                    .put("fromTask", it.optString("fromTask", ""))
                    .put("taskId", it.optString("taskId", ""))
                    .put("photos", phOut);
                plan.newExps.add(exp);
            }
        }

        if (inPool != null) {
            for (int i = 0; i < inPool.length(); i++) {
                JSONObject it = inPool.optJSONObject(i);
                if (it == null) continue;
                String pt = it.optString("title").trim();
                if (pt.isEmpty()) continue;
                String pid = it.optString("id").trim();
                if (pid.isEmpty()) pid = "p_" + UUID.randomUUID().toString().substring(0, 8);
                if (seenPoolId.contains(pid) || seenPoolTitle.contains(pt)) { plan.skipPool++; continue; }
                seenPoolId.add(pid); seenPoolTitle.add(pt);
                JSONArray ls = it.optJSONArray("leads");
                if (ls == null || ls.length() == 0) ls = new JSONArray().put(10);
                plan.newPool.add(new JSONObject()
                    .put("id", pid).put("title", pt)
                    .put("topic", it.optString("topic").isEmpty() ? "觉察" : it.optString("topic"))
                    .put("mins", Math.max(5, it.optInt("mins", 20)))
                    .put("leads", ls).put("hint", it.optString("hint", "")));
            }
        }

        if (inSessions != null) {
            HashSet<String> seenS = new HashSet<>();
            for (JSONObject s : loadSessions(c)) seenS.add(s.optString("id"));
            for (int i = 0; i < inSessions.length(); i++) {
                JSONObject s = inSessions.optJSONObject(i);
                if (s != null && !s.optString("id").isEmpty() && !seenS.contains(s.optString("id"))) {
                    seenS.add(s.optString("id"));
                    plan.newSessions.add(s);
                }
            }
        }
        if (inSets != null) {
            HashSet<String> seenSet = new HashSet<>();
            for (JSONObject s : loadSets(c)) seenSet.add(s.optString("id"));
            for (int i = 0; i < inSets.length(); i++) {
                JSONObject s = inSets.optJSONObject(i);
                if (s != null && !s.optString("id").isEmpty() && !seenSet.contains(s.optString("id"))) {
                    seenSet.add(s.optString("id"));
                    plan.newSets.add(s);
                }
            }
        }
        if (inCds != null) {
            HashSet<String> seenCd = new HashSet<>();
            for (JSONObject cd : loadCountdowns(c)) seenCd.add(cd.optString("id"));
            for (int i = 0; i < inCds.length(); i++) {
                JSONObject cd = inCds.optJSONObject(i);
                if (cd != null && !cd.optString("id").isEmpty() && !seenCd.contains(cd.optString("id"))) {
                    seenCd.add(cd.optString("id"));
                    plan.newCountdowns.add(cd);
                }
            }
        }
        if (inWork != null) {
            HashSet<String> seenWaId = new HashSet<>(), seenWaKey = new HashSet<>();
            for (JSONObject wa : WorkSchedule.loadAll(c)) {
                seenWaId.add(wa.optString("id"));
                seenWaKey.add(wa.optInt("hour", 9) + ":" + wa.optInt("minute", 0) + "|" + wa.optString("repeat", "weekdays") + "|" + wa.optString("title").trim());
            }
            for (int i = 0; i < inWork.length(); i++) {
                JSONObject wa = inWork.optJSONObject(i);
                if (wa == null) continue;
                String wt = wa.optString("title").trim();
                if (wt.isEmpty()) continue;
                String wid = wa.optString("id").trim();
                if (wid.isEmpty()) wid = "ws_" + UUID.randomUUID().toString().substring(0, 8);
                int hh = Math.max(0, Math.min(23, wa.optInt("hour", 9)));
                int mm = Math.max(0, Math.min(59, wa.optInt("minute", 30)));
                String rep = wa.optString("repeat", "weekdays");
                if (!"daily".equals(rep) && !"once".equals(rep)) rep = "weekdays";
                String wkey = hh + ":" + mm + "|" + rep + "|" + wt;
                if (seenWaId.contains(wid) || seenWaKey.contains(wkey)) { plan.skipWorkAlarms++; continue; }
                seenWaId.add(wid); seenWaKey.add(wkey);
                plan.newWorkAlarms.add(new JSONObject()
                    .put("id", wid)
                    .put("title", wt)
                    .put("hour", hh)
                    .put("minute", mm)
                    .put("repeat", rep)
                    .put("focusMins", Math.max(5, Math.min(240, wa.optInt("focusMins", 25))))
                    .put("enabled", wa.optBoolean("enabled", true))
                    .put("includeDeadlines", wa.optBoolean("includeDeadlines", true)));
            }
        }
        if (inDaily != null) {
            HashSet<String> seenDp = new HashSet<>();
            for (JSONObject dp : loadAllDailyPlans(c)) {
                if (!isEmptyDailyPlan(dp)) seenDp.add(dp.optString("date"));
            }
            for (int i = 0; i < inDaily.length(); i++) {
                JSONObject dp = inDaily.optJSONObject(i);
                if (dp == null) throw new IOException("每日计划记录无效。");
                String dk = dp.optString("date").trim();
                if (!validPlanDate(dk)) throw new IOException("每日计划日期无效，请检查备份。");
                JSONObject norm = normalizeDailyPlanForStore(dp, dk);
                if (isEmptyDailyPlan(norm)) continue;
                if (seenDp.contains(dk)) { plan.skipDailyPlans++; continue; }
                seenDp.add(dk);
                plan.newDailyPlans.add(norm);
            }
        }
        if (inGoals != null) {
            HashSet<String> seenGid = new HashSet<>();
            HashSet<String> seenGoalKeys = new HashSet<>();
            for (JSONObject g : loadLongGoals(c)) {
                seenGid.add(g.optString("id"));
                seenGoalKeys.add(goalImportKey(g));
            }
            for (int i = 0; i < inGoals.length(); i++) {
                JSONObject g = inGoals.optJSONObject(i);
                JSONObject norm = normalizeLongGoalForStore(g);
                if (norm == null) throw new IOException("长期规划记录无效。");
                String key = goalImportKey(norm);
                String gid = norm.optString("id").trim();
                boolean missingId = g.isNull("id") || g.optString("id").trim().isEmpty();
                if (seenGid.contains(gid) || (missingId && seenGoalKeys.contains(key))) { plan.skipLongGoals++; continue; }
                seenGid.add(gid); seenGoalKeys.add(key);
                plan.newLongGoals.add(norm);
            }
        }
        if (inWorkAudit != null) {
            HashSet<String> seenWaId = new HashSet<>();
            HashSet<String> seenWaKey = new HashSet<>();
            for (JSONObject w : loadWorkAudit(c)) {
                seenWaId.add(w.optString("id"));
                seenWaKey.add(workAuditDedupKey(w));
            }
            for (int i = 0; i < inWorkAudit.length(); i++) {
                JSONObject rawW = inWorkAudit.optJSONObject(i);
                if (rawW == null) continue;
                JSONObject norm = normalizeWorkAuditForStore(rawW);
                if (norm == null) continue;
                String wid = norm.optString("id");
                String wkey = workAuditDedupKey(norm);
                boolean missingId = rawW.isNull("id") || rawW.optString("id").trim().isEmpty();
                if (seenWaId.contains(wid) || (missingId && seenWaKey.contains(wkey))) { plan.skipWorkAudit++; continue; }
                seenWaId.add(wid); seenWaKey.add(wkey);
                plan.newWorkAudit.add(norm);
            }
        }

        JSONObject pd = doc.optJSONObject("photoData");
        HashMap<String, String> photoNames = new HashMap<>();
        File dir = attDir(c);
        for (String name : needPhotos) {
            if (pd == null || pd.isNull(name)) continue;
            String encoded = pd.optString(name);
            if (encoded.length() > 3 * 1024 * 1024) throw new IOException("备份附件过大，请检查原文件。");
            byte[] bytes;
            try {
                bytes = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT);
            } catch (IllegalArgumentException badPhoto) {
                throw new IOException("附件内容损坏，请检查原备份。", badPhoto);
            }
            if (bytes.length == 0 || bytes.length > 2097152) throw new IOException("备份附件大小无效。");
            File existing = new File(dir, name);
            String target = name;
            if (existing.isFile() && !Arrays.equals(bytes, readFileBytes(existing, 2097152))) {
                target = UUID.randomUUID().toString() + ".jpg";
            }
            photoNames.put(name, target);
            plan.photoBytes.put(target, bytes);
        }
        // Never link a missing attachment to a different local photo with the same name.
        for (JSONObject exp : plan.newExps) {
            JSONArray names = exp.getJSONArray("photos");
            JSONArray restored = new JSONArray();
            for (int i = 0; i < names.length(); i++) {
                String target = photoNames.get(names.optString(i));
                if (target != null) restored.put(target);
            }
            exp.put("photos", restored);
        }

        StringBuilder sb = new StringBuilder();
        sb.append("即将导入预览（重复项将自动跳过，不覆盖现有数据）：\n\n")
            .append("• 待办/习惯：新增 ").append(plan.newTasks.size()).append(" 条（跳过 ").append(plan.skipTasks).append(" 条）\n")
            .append("• 专注记录：新增 ").append(plan.newSessions.size()).append(" 条\n")
            .append("• 经历手记：新增 ").append(plan.newExps.size()).append(" 条（跳过 ").append(plan.skipExps).append(" 条）\n")
            .append("• 待办集 / 倒计时：新增 ").append(plan.newSets.size()).append(" / ").append(plan.newCountdowns.size()).append(" 条\n");
        if (!plan.newWorkAlarms.isEmpty() || plan.skipWorkAlarms > 0) {
            sb.append("• 定时工作计划：新增 ").append(plan.newWorkAlarms.size()).append(" 条（跳过 ").append(plan.skipWorkAlarms).append(" 条）\n");
        }
        if (!plan.newDailyPlans.isEmpty() || !plan.newLongGoals.isEmpty() || plan.skipDailyPlans > 0 || plan.skipLongGoals > 0) {
            sb.append("• 每日计划 / 长期规划：新增 ").append(plan.newDailyPlans.size()).append(" 天 / ").append(plan.newLongGoals.size())
                .append(" 项（跳过 ").append(plan.skipDailyPlans).append(" 天 / ").append(plan.skipLongGoals).append(" 项）\n");
        }
        if (!plan.newWorkAudit.isEmpty() || plan.skipWorkAudit > 0) {
            sb.append("• 一周工作环节对照账本：新增 ").append(plan.newWorkAudit.size())
                .append(" 条（跳过 ").append(plan.skipWorkAudit).append(" 条）\n");
        }
        sb.append(plan.reviews.preview());
        if (usage != null) sb.append("• 用机记录：新增 ").append(plan.newUsage.size())
            .append(" 天（跳过 ").append(plan.skippedUsage).append(" 天）\n");
        sb.append("• 照片附件：恢复 ").append(plan.photoBytes.size()).append(" 张");
        int missingPhotos = needPhotos.size() - photoNames.size();
        if (missingPhotos > 0) sb.append("（备份未包含 ").append(missingPhotos).append(" 张，请从原设备另存）");
        if (!doc.has("workAlarms")) sb.append("\n此备份不含定时工作计划。如有设置，请在新版重新添加，核对后再停用旧版提醒。");
        plan.summary = sb.toString();
        return plan;
    }

    private static void requireSaved(boolean saved, String section) throws IOException {
        if (!saved) throw new IOException(section + "写入失败，请检查存储空间并重新导入。");
    }

    static int commitBackupImport(Context c, BackupPlan plan) throws IOException {
        File dir = attDir(c);
        for (Map.Entry<String, byte[]> entry : plan.photoBytes.entrySet()) {
            File out = new File(dir, entry.getKey());
            if (out.exists() && (!out.isFile() || !Arrays.equals(entry.getValue(), readFileBytes(out, 2097152)))) {
                throw new IOException("附件位置已被占用：" + out.getName());
            }
            if (!out.exists()) {
                File temp = File.createTempFile("restore-", ".tmp", dir);
                try {
                    try (FileOutputStream fos = new FileOutputStream(temp)) {
                        fos.write(entry.getValue());
                        fos.getFD().sync();
                    }
                    if (!temp.renameTo(out)) throw new IOException("无法恢复附件：" + out.getName());
                } finally {
                    if (temp.exists()) temp.delete();
                }
            }
        }
        int scheduled = 0;
        if (!plan.newTasks.isEmpty()) {
            SharedPreferences.Editor ed = Alarms.db(c).edit();
            for (JSONObject r : plan.newTasks) ed.putString(r.optString("id"), r.toString());
            requireSaved(ed.commit(), "任务");
            for (JSONObject r : plan.newTasks) {
                if (!r.optBoolean("done") && r.optBoolean("hasDeadline", false)
                        && r.optLong("end") > System.currentTimeMillis()
                        && r.optJSONArray("leads") != null && r.optJSONArray("leads").length() > 0) {
                    try { Alarms.plan(c, r, false); scheduled++; } catch (Exception ignored) {}
                }
            }
        }
        for (JSONObject ex : plan.newExps) requireSaved(saveExperience(c, ex), "经历");
        for (JSONObject s : plan.newSessions) requireSaved(saveSession(c, s), "专注记录");
        for (JSONObject s : plan.newSets) requireSaved(saveSet(c, s), "待办集");
        for (JSONObject cd : plan.newCountdowns) requireSaved(saveCountdown(c, cd), "倒计时");
        for (JSONObject wa : plan.newWorkAlarms) {
            requireSaved(WorkSchedule.save(c, wa), "定时工作计划");
            if (wa.optBoolean("enabled", true)) scheduled++;
        }
        if (!plan.newDailyPlans.isEmpty()) {
            requireSaved(writeDailyPlans(c, plan.newDailyPlans.toArray(new JSONObject[0]), false), "每日计划");
        }
        for (JSONObject g : plan.newLongGoals) requireSaved(saveLongGoal(c, g), "长期规划");
        if (!plan.newUsage.isEmpty()) {
            SharedPreferences db = usageDb(c);
            SharedPreferences.Editor usageEditor = db.edit();
            for (JSONObject row : plan.newUsage) {
                String date = row.optString("date");
                if (!db.contains(date)) usageEditor.putString(date, row.toString());
            }
            requireSaved(usageEditor.commit(), "用机记录");
        }
        for (JSONObject w : plan.newWorkAudit) requireSaved(saveWorkAuditItem(c, w), "工作环节记录");
        if (!plan.newPool.isEmpty()) {
            ArrayList<JSONObject> merged = new ArrayList<>(plan.newPool);
            merged.addAll(loadPool(c));
            requireSaved(savePool(c, merged), "待领池");
        }
        plan.reviews.commit(c);
        return scheduled;
    }
}
