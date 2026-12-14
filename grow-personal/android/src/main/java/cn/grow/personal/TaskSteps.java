package cn.grow.personal;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class TaskSteps {
    final JSONArray items;
    final int total, completed, next;

    TaskSteps(JSONObject task) {
        items = task.optJSONArray("subtasks");
        int count = 0, done = 0, pending = -1;
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONObject step = items.optJSONObject(i);
            if (title(step).isEmpty()) continue;
            count++;
            if (checked(step)) done++;
            else if (pending < 0) pending = i;
        }
        total = count;
        completed = done;
        next = pending;
    }

    static String title(JSONObject step) {
        if (step == null) return "";
        String label = step.optString("t").trim();
        return label.isEmpty() ? step.optString("title").trim() : label;
    }

    static boolean checked(JSONObject step) {
        return step != null && step.optBoolean("d", step.optBoolean("done", false));
    }

    static void mark(JSONObject step, boolean value) throws JSONException {
        if (step.has("d") || !step.has("title")) step.put("d", value);
        if (step.has("done") || step.has("title")) step.put("done", value);
    }
}
