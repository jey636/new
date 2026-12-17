package cn.grow.personal;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Automatic Schedule Conflict Detection Engine (v1.5).
 * Scans active Tasks (deadlines & focus windows), Daily Plan Time Blocks, and enabled Work Schedule Alarms,
 * deduplicates linked Task+Block pairs, handles midnight-crossing windows, and finds verified waking-hour
 * conflict-free slots across up to 7 consecutive days.
 */
public class ScheduleConflict {

    static final String NO_SLOT = "未来 7 天没有足够的连续空闲时间，请缩短时长或自选时段。";
    static final int WAKE_START_MIN = 7 * 60 + 30;  // 07:30
    static final int WAKE_END_MIN = 23 * 60;         // 23:00

    static class Item {
        final String source;      // "待办" | "每日计划" | "定时工作"
        final String title;
        final long startMs;
        final long endMs;
        final int overlapMins;

        Item(String source, String title, long startMs, long endMs, int overlapMins) {
            this.source = source;
            this.title = title;
            this.startMs = startMs;
            this.endMs = endMs;
            this.overlapMins = overlapMins;
        }

        String timeRangeText() {
            SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.US);
            String s = hm.format(new Date(startMs));
            String e = hm.format(new Date(endMs));
            if (!Store.dateOf(startMs).equals(Store.dateOf(endMs))) return s + " – 次日 " + e;
            return s + " – " + e;
        }
    }

    static class Report {
        final long startMs;
        final long endMs;
        final ArrayList<Item> conflicts = new ArrayList<>();
        final int dayPlannedMins;
        final long suggestedFreeStartMs;

        Report(long startMs, long endMs, int dayPlannedMins, long suggestedFreeStartMs) {
            this.startMs = startMs;
            this.endMs = endMs;
            this.dayPlannedMins = dayPlannedMins;
            this.suggestedFreeStartMs = suggestedFreeStartMs;
        }

        boolean hasConflicts() { return !conflicts.isEmpty(); }
        int durationMins() { return Math.max(1, (int) Math.round((endMs - startMs) / 60000.0)); }

        String windowText() {
            SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.US);
            String s = hm.format(new Date(startMs));
            String e = hm.format(new Date(endMs));
            if (!Store.dateOf(startMs).equals(Store.dateOf(endMs))) return s + " – 次日 " + e;
            return s + " – " + e;
        }

        String dateText() { return formatDayLabel(startMs); }
    }

    private static class BusySlot {
        final String source;
        final String title;
        final long startMs;
        final long endMs;
        final String linkedTaskId;
        final String blockId;

        BusySlot(String source, String title, long startMs, long endMs, String linkedTaskId) {
            this(source, title, startMs, endMs, linkedTaskId, "");
        }

        BusySlot(String source, String title, long startMs, long endMs, String linkedTaskId, String blockId) {
            this.blockId = blockId;
            this.source = source;
            this.title = title;
            this.startMs = startMs;
            this.endMs = endMs;
            this.linkedTaskId = linkedTaskId == null ? "" : linkedTaskId;
        }
    }

    /** Canonical safe duration helper: treats <= 0 as defMins, clamps to [5, 480]. */
    static int safeDurationMins(JSONObject o, String key, int defMins) {
        int v = o == null ? defMins : o.optInt(key, defMins);
        if (v <= 0) v = defMins;
        return Math.max(5, Math.min(480, v));
    }

    static String formatDayLabel(long ms) {
        return formatDayLabel(Store.dateOf(ms));
    }

    static String formatDayLabel(String ymd) {
        if (ymd == null || ymd.isEmpty()) return "今天";
        String today = Store.todayDate();
        if (today.equals(ymd)) return "今天";
        if (Store.shiftDate(today, 1).equals(ymd)) return "明天";
        if (Store.shiftDate(today, -1).equals(ymd)) return "昨天";
        return ymd.length() >= 10 ? ymd.substring(5) : ymd;
    }

    static long dayStartMs(String ymd) {
        Calendar cal = Calendar.getInstance();
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(ymd);
            if (d != null) cal.setTime(d);
        } catch (Exception ignored) {}
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    static long dayTimeMs(String ymd, int minOfDay) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(dayStartMs(ymd));
        // A plan records wall-clock minutes, even when the local day has 23 or 25 hours.
        int minute = Math.max(0, minOfDay);
        cal.add(Calendar.DATE, minute / 1440);
        cal.set(Calendar.HOUR_OF_DAY, minute % 1440 / 60);
        cal.set(Calendar.MINUTE, minute % 60);
        return cal.getTimeInMillis();
    }

    static String formatMinOfDay(int minOfDay) {
        int m = Math.max(0, Math.min(24 * 60, minOfDay));
        if (m == 24 * 60) return "24:00";
        return String.format(Locale.US, "%02d:%02d", m / 60, m % 60);
    }

    private static ArrayList<BusySlot> collectBusySlotsForDay(Context c, String ymd, String ignoreTaskId, String ignoreBlockId, HashSet<String> outBlockTaskIds) {
        ArrayList<BusySlot> busy = new ArrayList<>();
        long day0 = dayStartMs(ymd);
        long day1 = dayTimeMs(ymd, 24 * 60);
        HashMap<String, BusySlot> taskWindows = new HashMap<>();

        // 1. Active tasks with explicit deadline windows intersecting this day
        for (Object raw : Alarms.db(c).getAll().values()) {
            if (raw == null) continue;
            try {
                JSONObject t = new JSONObject(raw.toString());
                if (t.optBoolean("done", false)) continue;
                String tid = t.optString("id");
                boolean ownTask = ignoreTaskId != null && !ignoreTaskId.isEmpty() && ignoreTaskId.equals(tid);
                JSONArray leads = t.optJSONArray("leads");
                boolean hasDl = t.optBoolean("hasDeadline", leads != null && leads.length() > 0);
                long end = t.optLong("end", 0L);
                if (!hasDl || end <= 0L) continue;
                int mins = safeDurationMins(t, "focusMins", 25);
                long start = end - mins * 60000L;
                if (end > day0 && start < day1) {
                    BusySlot taskSlot = new BusySlot("待办", t.optString("title", "未命名待办"),
                        Math.max(day0, start), Math.min(day1, end), tid);
                    if (!ownTask) busy.add(taskSlot);
                    // A split overnight claim has one matching block on each side of midnight.
                    // Suppress just its own clipped windows, not other sessions of the same task.
                    if (!tid.isEmpty() && (!ownTask || (ignoreBlockId == null && (start < day0 || end > day1)))) {
                        taskWindows.put(tid, taskSlot);
                    }
                }
            } catch (Exception ignored) {}
        }

        // 2. Daily Plan Time Blocks on this day (deduplicated against linked tasks already added)
        JSONObject plan = Store.loadDailyPlan(c, ymd);
        JSONArray blocks = plan.optJSONArray("blocks");
        if (blocks != null) {
            for (int i = 0; i < blocks.length(); i++) {
                JSONObject b = blocks.optJSONObject(i);
                if (b == null || b.optBoolean("done", false)) continue;
                String bid = b.optString("id");
                if (ignoreBlockId != null && !ignoreBlockId.isEmpty() && ignoreBlockId.equals(bid)) continue;
                String bTaskId = b.optString("taskId");
                if (outBlockTaskIds != null && !bTaskId.isEmpty()) outBlockTaskIds.add(bTaskId);
                int sMin = Math.max(0, Math.min(24 * 60, b.optInt("startMin", 0)));
                int eMin = Math.max(sMin + 5, Math.min(24 * 60, b.optInt("endMin", sMin + 30)));
                long bStart = dayTimeMs(ymd, sMin);
                long bEnd = dayTimeMs(ymd, eMin);
                BusySlot linked = taskWindows.get(bTaskId);
                if (linked != null && linked.startMs / 60000L == bStart / 60000L
                        && linked.endMs / 60000L == bEnd / 60000L) continue;
                busy.add(new BusySlot("每日计划", b.optString("title", "计划块"), bStart, bEnd, bTaskId, bid));
            }
        }

        // 3. Enabled Work Schedule Alarms that apply on this day (DST-safe Calendar projection)
        Calendar dayCal = Calendar.getInstance();
        dayCal.setTimeInMillis(day0);
        int dow = dayCal.get(Calendar.DAY_OF_WEEK);
        boolean isWeekday = dow != Calendar.SATURDAY && dow != Calendar.SUNDAY;
        long nowMs = System.currentTimeMillis();
        List<JSONObject> work = WorkSchedule.loadAll(c);
        for (JSONObject wa : work) {
            if (wa == null || !wa.optBoolean("enabled", true)) continue;
            String rep = wa.optString("repeat", "weekdays");
            if ("weekdays".equals(rep) && !isWeekday) continue;
            if ("once".equals(rep)) {
                long nextMs = WorkSchedule.nextTriggerMillis(wa, nowMs);
                if (nextMs <= 0L || !ymd.equals(Store.dateOf(nextMs))) continue;
            }
            int hh = Math.max(0, Math.min(23, wa.optInt("hour", 9)));
            int mm = Math.max(0, Math.min(59, wa.optInt("minute", 30)));
            int fm = safeDurationMins(wa, "focusMins", 25);
            long start = dayTimeMs(ymd, hh * 60 + mm);
            long end = start + fm * 60000L;
            busy.add(new BusySlot("定时工作", wa.optString("title", "定时工作"), start, Math.min(day1, end), ""));
        }

        // 4. Late-night Work Schedule Alarms from previous day spilling past 00:00 into this day
        String prevYmd = Store.shiftDate(ymd, -1);
        Calendar prevCal = Calendar.getInstance();
        prevCal.setTimeInMillis(dayStartMs(prevYmd));
        int prevDow = prevCal.get(Calendar.DAY_OF_WEEK);
        boolean prevWeekday = prevDow != Calendar.SATURDAY && prevDow != Calendar.SUNDAY;
        for (JSONObject wa : work) {
            if (wa == null || !wa.optBoolean("enabled", true)) continue;
            String rep = wa.optString("repeat", "weekdays");
            if ("weekdays".equals(rep) && !prevWeekday) continue;
            if ("once".equals(rep)) {
                long nextMs = WorkSchedule.nextTriggerMillis(wa, nowMs);
                if (nextMs <= 0L || !prevYmd.equals(Store.dateOf(nextMs))) continue;
            }
            int hh = Math.max(0, Math.min(23, wa.optInt("hour", 9)));
            int mm = Math.max(0, Math.min(59, wa.optInt("minute", 30)));
            int fm = safeDurationMins(wa, "focusMins", 25);
            long start = dayTimeMs(prevYmd, hh * 60 + mm);
            long end = start + fm * 60000L;
            if (end > day0) {
                busy.add(new BusySlot("定时工作", wa.optString("title", "定时工作"), day0, Math.min(day1, end), ""));
            }
        }

        Collections.sort(busy, (a, b) -> Long.compare(a.startMs, b.startMs));
        return busy;
    }

    // The daily timeline only needs the first overlap per row. Snapshot once, without
    // searching the next seven days or reparsing every task for every visible block.
    static final class Timeline {
        private final List<BusySlot> busy;
        private final String day;
        Timeline(Context c, String ymd) {
            day = ymd;
            busy = collectBusySlotsForDay(c, ymd, null, null, null);
        }

        Item firstOverlap(JSONObject block) {
            long start = dayTimeMs(day, block.optInt("startMin"));
            long end = dayTimeMs(day, block.optInt("endMin"));
            String taskId = block.optString("taskId");
            for (BusySlot slot : busy) {
                if (slot.startMs >= end) break;
                if ("每日计划".equals(slot.source) && slot.blockId.equals(block.optString("id"))) continue;
                if ("待办".equals(slot.source) && !taskId.isEmpty() && taskId.equals(slot.linkedTaskId)) continue;
                long overlap = Math.min(slot.endMs, end) - Math.max(slot.startMs, start);
                if (overlap > 0L) return new Item(slot.source, slot.title, slot.startMs, slot.endMs,
                    Math.max(1, (int) Math.round(overlap / 60000.0)));
            }
            return null;
        }
    }

    /** Check conflicts for a candidate time window [startMs, endMs] and suggest the next verified waking-hour free slot */
    static Report check(Context c, long startMs, long endMs, String ignoreTaskId, String ignoreBlockId) {
        long safeStart = startMs;
        long safeEnd = Math.max(safeStart + 5 * 60000L, endMs);
        String ymd = Store.dateOf(safeStart);
        HashSet<String> blockTaskIds = new HashSet<>();
        ArrayList<BusySlot> busy = collectBusySlotsForDay(c, ymd, ignoreTaskId, ignoreBlockId, blockTaskIds);

        int totalDayMins = 0;
        for (BusySlot s : busy) {
            totalDayMins += Math.max(0, (int) Math.round((s.endMs - s.startMs) / 60000.0));
        }
        // Count today's planned tasks that don't have a fixed deadline AND aren't already represented by a daily block
        for (Object raw : Alarms.db(c).getAll().values()) {
            if (raw == null) continue;
            try {
                JSONObject t = new JSONObject(raw.toString());
                if (t.optBoolean("done", false)) continue;
                String tid = t.optString("id");
                if (ignoreTaskId != null && !ignoreTaskId.isEmpty() && ignoreTaskId.equals(tid)) continue;
                if (blockTaskIds.contains(tid)) continue;
                boolean hasDl = t.optBoolean("hasDeadline", t.optJSONArray("leads") != null && t.optJSONArray("leads").length() > 0);
                if (!hasDl && ymd.equals(t.optString("plannedDate", ""))) {
                    totalDayMins += safeDurationMins(t, "focusMins", 25);
                }
            } catch (Exception ignored) {}
        }

        // If candidate window crosses midnight, also collect next day's busy slots for overlap detection
        ArrayList<BusySlot> scanBusy = new ArrayList<>(busy);
        String endYmd = Store.dateOf(safeEnd - 1L);
        if (!ymd.equals(endYmd)) {
            scanBusy.addAll(collectBusySlotsForDay(c, endYmd, ignoreTaskId, ignoreBlockId, null));
            Collections.sort(scanBusy, (a, b) -> Long.compare(a.startMs, b.startMs));
        }

        int durMins = Math.max(5, (int) Math.round((safeEnd - safeStart) / 60000.0));
        boolean blocked = false;
        for (BusySlot slot : scanBusy) {
            if (slot.endMs > safeStart && slot.startMs < safeEnd) { blocked = true; break; }
        }
        long nextFree = blocked ? findNextFreeSlot(c, safeStart, durMins, ignoreTaskId, ignoreBlockId) : -1L;
        Report r = new Report(safeStart, safeEnd, totalDayMins, nextFree);
        for (BusySlot s : scanBusy) {
            long ovStart = Math.max(safeStart, s.startMs);
            long ovEnd = Math.min(safeEnd, s.endMs);
            if (ovEnd > ovStart) {
                int ovMins = Math.max(1, (int) Math.round((ovEnd - ovStart) / 60000.0));
                r.conflicts.add(new Item(s.source, s.title, s.startMs, s.endMs, ovMins));
            }
        }
        return r;
    }

    static boolean hasSplitBlock(Context c, String taskId, Report report) {
        long midnight = dayTimeMs(Store.dateOf(report.startMs), 1440);
        return report.endMs > midnight && (matchingBlock(c, taskId, report.startMs, midnight) != null
            || matchingBlock(c, taskId, midnight, report.endMs) != null);
    }

    static JSONObject matchingBlock(Context c, String taskId, long start, long end) {
        if (taskId == null || taskId.isEmpty()) return null;
        String day = Store.dateOf(start);
        JSONArray blocks = Store.loadDailyPlan(c, day).optJSONArray("blocks");
        if (blocks == null) return null;
        for (int i = 0; i < blocks.length(); i++) {
            JSONObject b = blocks.optJSONObject(i);
            if (b == null || b.optBoolean("done") || !taskId.equals(b.optString("taskId"))) continue;
            if (dayTimeMs(day, b.optInt("startMin")) / 60000L == start / 60000L
                    && dayTimeMs(day, b.optInt("endMin")) / 60000L == end / 60000L) return b;
        }
        return null;
    }

    /** Convenience method to check an existing saved task's active deadline window (or linked Daily Plan block) */
    static Report checkExistingTask(Context c, JSONObject task) {
        if (task == null || task.optBoolean("done", false)) return null;
        String tid = task.optString("id");
        JSONArray leads = task.optJSONArray("leads");
        boolean hasDl = task.optBoolean("hasDeadline", leads != null && leads.length() > 0);
        long end = task.optLong("end", 0L);
        if (hasDl && end > 0L) {
            int mins = safeDurationMins(task, "focusMins", 25);
            long start = end - mins * 60000L;
            JSONObject exact = matchingBlock(c, tid, start, end);
            return check(c, start, end, tid, exact == null ? null : exact.optString("id"));
        }
        // Fallback: check linked unfinished Daily Plan time block if task has no deadline
        if (!tid.isEmpty()) {
            String[] tryDays = {task.optString("plannedDate", ""), Store.todayDate()};
            for (String dk : tryDays) {
                if (dk == null || dk.isEmpty()) continue;
                JSONObject dp = Store.loadDailyPlan(c, dk);
                JSONArray blocks = dp.optJSONArray("blocks");
                if (blocks == null) continue;
                for (int i = 0; i < blocks.length(); i++) {
                    JSONObject b = blocks.optJSONObject(i);
                    if (b != null && !b.optBoolean("done", false) && tid.equals(b.optString("taskId"))) {
                        int sMin = Math.max(0, Math.min(24 * 60, b.optInt("startMin", 540)));
                        int eMin = Math.max(sMin + 5, Math.min(24 * 60, b.optInt("endMin", sMin + 30)));
                        return check(c, dayTimeMs(dk, sMin), dayTimeMs(dk, eMin), tid, b.optString("id"));
                    }
                }
            }
        }
        return null;
    }

    /**
     * Find the earliest verified conflict-free start time >= max(searchFromMs, now) within calm waking hours
     * (07:30–23:00), scanning up to 7 consecutive days (always checking each target day's real busy slots).
     */
    static long findNextFreeSlot(Context c, long searchFromMs, int durationMins, String ignoreTaskId, String ignoreBlockId) {
        long durMs = Math.max(5, durationMins) * 60000L;
        long step = 5L * 60000L;
        long base = Math.max(searchFromMs, System.currentTimeMillis());
        long cand = ((base + step - 1) / step) * step;
        String startYmd = Store.dateOf(cand);

        for (int dayOffset = 0; dayOffset < 7; dayOffset++) {
            String ymd = dayOffset == 0 ? startYmd : Store.shiftDate(startYmd, dayOffset);
            long wakeStart = dayTimeMs(ymd, WAKE_START_MIN);
            long wakeEnd = dayTimeMs(ymd, WAKE_END_MIN);
            if (dayOffset > 0 || cand < wakeStart) {
                cand = wakeStart;
            }
            ArrayList<BusySlot> busy = collectBusySlotsForDay(c, ymd, ignoreTaskId, ignoreBlockId, null);
            while (cand + durMs <= wakeEnd) {
                long candEnd = cand + durMs;
                long blockerEnd = -1L;
                for (BusySlot s : busy) {
                    if (cand < s.endMs && candEnd > s.startMs) {
                        if (s.endMs > blockerEnd) blockerEnd = s.endMs;
                    }
                }
                if (blockerEnd < 0L) return cand;
                // Adjacent appointments do not overlap. Keep exact-fit gaps available.
                cand = ((blockerEnd + step - 1) / step) * step;
            }
        }
        return -1L;
    }
}
