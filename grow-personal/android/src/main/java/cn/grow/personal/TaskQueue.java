package cn.grow.personal;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class TaskQueue {
    enum Placement { END, NEXT }

    static ArrayList<JSONObject> load(Context c, boolean includeDone) {
        ArrayList<JSONObject> rows = new ArrayList<>();
        for (Object raw : Alarms.db(c).getAll().values()) {
            try {
                JSONObject t = new JSONObject(String.valueOf(raw));
                if (!t.optString("id").isEmpty() && (includeDone || !t.optBoolean("done"))) rows.add(t);
            } catch (JSONException ignored) {}
        }
        rows.sort(Comparator.comparing((JSONObject t) -> t.optBoolean("done"))
            .thenComparingInt(t -> t.optInt("sortOrder", Integer.MAX_VALUE))
            .thenComparingLong(t -> t.optLong("createdAt"))
            .thenComparing(t -> t.optString("id")));
        return rows;
    }

    static int anchor(List<JSONObject> rows, String id, String setId, String day) {
        int first = -1;
        for (int i = 0; i < rows.size(); i++) {
            JSONObject t = rows.get(i);
            if (!setId.isEmpty() && !setId.equals(t.optString("setId"))) continue;
            if (!day.isEmpty() && !day.equals(t.optString("plannedDate"))) continue;
            if (first < 0) first = i;
            if (t.optString("id").equals(id)) return i;
        }
        return first;
    }

    static JSONObject next(Context c, String currentId, int filter, String setId) {
        String day = Store.todayDate();
        JSONObject first = null;
        boolean after = false;
        for (JSONObject t : load(c, false)) {
            if (!matches(t, filter, setId, day)) continue;
            if (t.optString("id").equals(currentId)) { after = true; continue; }
            if (after) return t;
            if (first == null) first = t;
        }
        return first;
    }

    static final int TODAY = 3;

    static boolean matches(JSONObject t, int filter, String setId, String day) {
        if (t.optBoolean("done") || !setId.isEmpty() && !setId.equals(t.optString("setId"))) return false;
        switch (filter) {
            case 1: return t.optBoolean("isHabit");
            case 2: return t.optBoolean("hasDeadline", true) && t.optJSONArray("leads") != null && t.optJSONArray("leads").length() > 0;
            case TODAY: return day.equals(t.optString("plannedDate"));
            default: return true;
        }
    }

    static int move(Context c, String id, int delta, int filter, String setId) throws JSONException {
        return move(c, id, delta, filter, setId, null);
    }

    static int move(Context c, String id, int delta, int filter, String setId, List<JSONObject> expected) throws JSONException {
        ArrayList<JSONObject> rows = load(c, false);
        ArrayList<Integer> slots = new ArrayList<>();
        int index = -1;
        String day = Store.todayDate();
        for (int i = 0; i < rows.size(); i++) {
            JSONObject t = rows.get(i);
            if (!matches(t, filter, setId, day)) continue;
            if (t.optString("id").equals(id)) index = slots.size();
            slots.add(i);
        }
        if (expected != null) {
            if (slots.size() != expected.size()) throw new JSONException("列表已变化，请重新排序");
            for (int i = 0; i < slots.size(); i++) {
                if (!rows.get(slots.get(i)).getString("id").equals(expected.get(i).getString("id")))
                    throw new JSONException("列表已变化，请重新排序");
            }
        }
        if (index < 0) throw new JSONException("列表已变化，请重新选择");
        int dest = Math.max(0, Math.min(slots.size() - 1, index + delta));
        if (index == dest) throw new JSONException(delta < 0 ? "已在最顶部" : "已在最底部");
        int step = Integer.signum(dest - index);
        for (int i = index; i != dest; i += step)
            java.util.Collections.swap(rows, slots.get(i), slots.get(i + step));
        persist(c, rows);
        return dest;
    }

    static void applyPlan(Context c, String day, List<JSONObject> original, java.util.Map<String, String> draft) throws JSONException {
        if (!Store.todayDate().equals(day)) throw new JSONException("日期已变化，请重新安排");
        SharedPreferences db = Alarms.db(c);
        SharedPreferences.Editor edit = db.edit(), rollback = db.edit();
        String tomorrow = DayPlan.tomorrow(day);
        for (JSONObject old : original) {
            String id = old.getString("id");
            String target = draft.get(id);
            if (target == null || target.equals(old.optString("plannedDate"))) continue;
            if (!target.isEmpty() && !day.equals(target) && !tomorrow.equals(target)) throw new JSONException("安排日期无效");
            String raw = db.getString(id, null);
            if (raw == null) throw new JSONException("任务已移除，请重新安排");
            JSONObject task = new JSONObject(raw);
            if (task.optBoolean("done")) throw new JSONException("任务已完成，请重新安排");
            if (!old.optString("setId").equals(task.optString("setId"))) throw new JSONException("待办集已变化，请重新安排");
            if (!old.optString("plannedDate").equals(task.optString("plannedDate"))) throw new JSONException("计划已变化，请重新安排");
            if (!target.isEmpty()) task.put("plannedDate", target);
            else task.remove("plannedDate");
            rollback.putString(id, raw);
            edit.putString(id, task.toString());
        }
        if (!edit.commit()) {
            rollback.commit();
            throw new JSONException("计划未能保存，请检查存储空间");
        }
        GrowWidget.refreshAll(c);
    }

    static void persist(Context c, List<JSONObject> rows) throws JSONException {
        SharedPreferences db = Alarms.db(c);
        SharedPreferences.Editor edit = db.edit(), rollback = db.edit();
        for (int i = 0; i < rows.size(); i++) {
            JSONObject row = rows.get(i);
            String id = row.getString("id");
            String old = db.getString(id, null);
            if (old != null && row.optInt("sortOrder", -1) == i) continue;
            if (old == null) rollback.remove(id); else rollback.putString(id, old);
            edit.putString(id, row.put("sortOrder", i).toString());
        }
        if (!edit.commit()) {
            rollback.commit();
            throw new JSONException("保存失败，请检查存储空间");
        }
        GrowWidget.refreshAll(c);
    }

    static void capture(Context c, String title, Placement placement, String currentId, String setId, String day) throws JSONException {
        String name = title.trim();
        if (name.isEmpty() || name.length() > 100) throw new JSONException("请输入 1 至 100 字的待办");
        ArrayList<JSONObject> rows = load(c, false);
        if (!day.isEmpty() && !day.equals(Store.todayDate())) throw new JSONException("日期已变化，请重新打开快记");
        int anchor = anchor(rows, currentId, setId, day);
        int index = placement == Placement.NEXT && anchor >= 0 ? anchor + 1 : rows.size();
        rows.add(index, newTask(c, name, setId, day));
        persist(c, rows);
    }

    private static JSONObject newTask(Context c, String name, String setId, String day) throws JSONException {
        String id = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        JSONObject task = new JSONObject()
            .put("id", id).put("title", name).put("createdAt", now)
            .put("setId", setId).put("slot", "day").put("topic", "行动")
            .put("end", now).put("hasDeadline", false).put("leads", new JSONArray())
            .put("focusMins", Store.getDefaultFocusMins(c)).put("focused", false)
            .put("scene", Math.floorMod(id.hashCode(), Themes.SCENES.length))
            .put("isHabit", false).put("done", false);
        if (!day.isEmpty()) task.put("plannedDate", day);
        return task;
    }

    private static Set<String> plannedNames(List<JSONObject> tasks, String day) {
        Set<String> names = new HashSet<>();
        for (JSONObject task : tasks) {
            if (day.equals(task.optString("plannedDate"))) names.add(task.optString("title").trim());
        }
        return names;
    }

    static List<String> planChoices(Context c, String day, String text) {
        Set<String> seen = plannedNames(load(c, true), day);
        List<String> choices = new ArrayList<>();
        for (String line : text.split("[\\r\\n]+")) {
            String name = line.trim();
            if (!name.isEmpty() && name.length() <= 100 && seen.add(name)) choices.add(name);
        }
        return choices;
    }

    static int addPlanTasks(Context c, String day, List<String> selected) throws JSONException {
        if (!Store.validPlanDate(day)) throw new JSONException("计划日期无效");
        ArrayList<JSONObject> rows = load(c, true);
        Set<String> seen = plannedNames(rows, day);
        rows.removeIf(task -> task.optBoolean("done"));
        int before = rows.size();
        for (String title : selected) {
            String name = title.trim();
            if (name.isEmpty() || name.length() > 100) throw new JSONException("每条待办限 1 至 100 字");
            if (seen.add(name)) rows.add(newTask(c, name, "", day));
        }
        int added = rows.size() - before;
        if (added > 0) persist(c, rows);
        return added;
    }
}
