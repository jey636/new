package cn.grow.personal;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class CsvTaskImport {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_TASKS = 5000;

    static final class Plan {
        final ArrayList<JSONObject> tasks = new ArrayList<>();
        int duplicates;
    }

    static final class Result {
        int added;
        int duplicates;
        int scheduled;
        int pendingSchedules;
    }

    static Plan inspect(Context context, Uri uri) throws IOException, JSONException {
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("无法打开所选文件");
            return inspect(context, input);
        }
    }

    static Plan inspect(Context context, InputStream input) throws IOException, JSONException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (bytes.size() + read > MAX_BYTES) throw new IOException("CSV 超过 2 MB，请分成多个文件");
            bytes.write(buffer, 0, read);
        }
        String data;
        try {
            data = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
        } catch (java.nio.charset.CharacterCodingException invalid) {
            throw new IOException("请从表格软件导出 UTF-8 编码的 CSV", invalid);
        }
        if (data.startsWith("\uFEFF")) data = data.substring(1);
        return inspectText(context, data);
    }

    private static Plan inspectText(Context context, String data) throws JSONException {
        HashMap<String, Integer> columns = new HashMap<>();
        Set<String> ids = new HashSet<>(), keys = new HashSet<>();
        readExisting(context, ids, keys);
        int focusMinutes = Math.max(1, Store.getDefaultFocusMins(context));
        Plan plan = new Plan();
        ArrayList<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false, closed = false, header = false;
        int rowNumber = 0, width = 0;
        for (int i = 0; i <= data.length(); i++) {
            boolean atEnd = i == data.length();
            char ch = atEnd ? '\n' : data.charAt(i);
            if (quoted) {
                if (atEnd) throw rowError(rowNumber + 1, "引号未闭合");
                if (ch != '"') {
                    field.append(ch);
                } else if (i + 1 < data.length() && data.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else {
                    quoted = false;
                    closed = true;
                }
                continue;
            }
            if (ch == '"') {
                if (field.length() != 0 || closed) throw rowError(rowNumber + 1, "字段中的双引号需写成两个双引号");
                quoted = true;
                continue;
            }
            if (ch != ',' && ch != '\r' && ch != '\n') {
                if (closed) throw rowError(rowNumber + 1, "结束引号后应为逗号或换行");
                field.append(ch);
                continue;
            }
            fields.add(field.toString());
            if (fields.size() > 256) throw rowError(rowNumber + 1, "列数超过 256");
            field.setLength(0);
            closed = false;
            if (ch == ',') continue;
            if (ch == '\r' && i + 1 < data.length() && data.charAt(i + 1) == '\n') i++;
            rowNumber++;
            if (fields.size() != 1 || !fields.get(0).trim().isEmpty()) {
                if (!header) {
                    readHeader(fields, columns);
                    width = fields.size();
                    header = true;
                } else {
                    if (plan.tasks.size() + plan.duplicates >= MAX_TASKS) throw rowError(rowNumber, "每个文件最多导入 5000 条任务");
                    if (fields.size() != width) throw rowError(rowNumber, "列数与表头不同，含逗号的单元格请用双引号包住");
                    addRow(fields, columns, ids, keys, plan, rowNumber, focusMinutes);
                }
            }
            fields.clear();
        }
        if (!header || (plan.tasks.isEmpty() && plan.duplicates == 0)) throw new IllegalArgumentException("CSV 没有任务数据");
        return plan;
    }

    private static void readHeader(List<String> fields, Map<String, Integer> columns) {
        for (int i = 0; i < fields.size(); i++) {
            String key;
            switch (fields.get(i).trim().toLowerCase(Locale.ROOT)) {
                case "名称": case "任务名称": case "任务": case "标题": case "name": case "title":
                case "task": case "task name": case "subject": case "content": key = "title"; break;
                case "主题": case "类别": case "分类": case "topic": case "category": key = "topic"; break;
                case "备注": case "描述": case "note": case "notes": case "description": key = "note"; break;
                case "结束时间": case "截止时间": case "截止日期": case "日期": case "due":
                case "due date": case "deadline": case "date": key = "due"; break;
                case "提前分钟": case "提前提醒（分钟）": case "提前提醒": case "leads":
                case "reminder minutes": key = "leads"; break;
                default: continue;
            }
            if (columns.put(key, i) != null) throw new IllegalArgumentException("表头重复：" + fields.get(i));
        }
        if (!columns.containsKey("title")) throw new IllegalArgumentException("请添加「任务名称」或 Name 列");
    }

    private static String cell(List<String> fields, Map<String, Integer> columns, String key) {
        Integer index = columns.get(key);
        return index == null ? "" : fields.get(index).trim();
    }

    private static IllegalArgumentException rowError(int row, String message) {
        return new IllegalArgumentException("第 " + row + " 条记录：" + message);
    }

    private static long dueTime(String text, int row) {
        if (text.isEmpty()) return 0;
        String iso = text.replace('/', '-').replace(' ', 'T');
        try {
            if (iso.length() == 10) {
                return LocalDate.parse(iso).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
            }
            if (iso.endsWith("Z") || iso.matches(".*[+-]\\d{2}:\\d{2}$")) {
                return OffsetDateTime.parse(iso).toInstant().toEpochMilli();
            }
            LocalDateTime value = LocalDateTime.parse(iso);
            List<java.time.ZoneOffset> offsets = ZoneId.systemDefault().getRules().getValidOffsets(value);
            if (offsets.size() != 1) throw rowError(row, "此本地时刻遇到夏令时切换，请填入带时区的时间");
            return value.toInstant(offsets.get(0)).toEpochMilli();
        } catch (DateTimeParseException | ArithmeticException failure) {
            throw rowError(row, "截止时间请填 YYYY-MM-DD HH:mm、日期或 ISO 时间");
        }
    }

    private static JSONArray offsets(String raw, long due, int row) {
        Set<Integer> values = new LinkedHashSet<>();
        if (!raw.isEmpty()) {
            if (due == 0) throw rowError(row, "设置提前提醒需要填写截止时间");
            for (String part : raw.split("[,，、;；\\s]+", -1)) {
                if (!part.matches("[1-9][0-9]{0,5}")) throw rowError(row, "提前分钟必须是正整数");
                int minutes = Integer.parseInt(part);
                if (minutes > 525600 || !values.add(minutes) || values.size() > 8)
                    throw rowError(row, "支持 1 至 8 个不重复的提前分钟，最大 525600");
            }
        }
        return new JSONArray(values);
    }

    private static String taskKey(String title, long deadline) {
        return title.trim() + "\u0000" + deadline;
    }

    private static void readExisting(Context context, Set<String> ids, Set<String> keys) {
        Map<String, ?> records = Alarms.db(context).getAll();
        ids.addAll(records.keySet());
        for (Object value : records.values()) {
            try {
                JSONObject task = new JSONObject(String.valueOf(value));
                JSONArray leads = task.optJSONArray("leads");
                boolean hasDue = task.optBoolean("hasDeadline", leads != null && leads.length() > 0);
                keys.add(taskKey(task.getString("title"), hasDue ? task.optLong("end") : 0));
            } catch (JSONException ignored) {}
        }
    }

    private static void addRow(List<String> fields, Map<String, Integer> columns, Set<String> ids,
                               Set<String> keys, Plan plan, int row, int focusMinutes) throws JSONException {
        String title = cell(fields, columns, "title");
        if (title.isEmpty() || title.length() > 100) throw rowError(row, "任务名称需为 1 至 100 字");
        String rawDue = cell(fields, columns, "due");
        long due = dueTime(rawDue, row);
        if (!rawDue.isEmpty() && due <= 0) throw rowError(row, "截止时间应晚于 1970-01-01");
        JSONArray leads = offsets(cell(fields, columns, "leads"), due, row);
        String key = taskKey(title, due);
        String id = UUID.nameUUIDFromBytes(("grow-csv-task\u0000" + key).getBytes(StandardCharsets.UTF_8)).toString();
        if (!keys.add(key) || !ids.add(id)) {
            plan.duplicates++;
            return;
        }
        String topic = cell(fields, columns, "topic");
        long created = System.currentTimeMillis();
        long storedEnd = due == 0 ? created + 2 * 60 * 60_000L : due;
        plan.tasks.add(new JSONObject().put("id", id).put("title", title)
            .put("topic", topic.isEmpty() ? "行动" : topic).put("note", cell(fields, columns, "note"))
            .put("hasDeadline", due != 0).put("end", storedEnd).put("leads", leads).put("done", false)
            .put("slot", "day").put("isHabit", false).put("focusMins", focusMinutes)
            .put("scene", plan.tasks.size() % Themes.SCENES.length).put("createdAt", created));
    }

    static Result commit(Context context, Plan plan) throws IOException, JSONException {
        Result result = new Result();
        result.duplicates = plan.duplicates;
        synchronized (CsvTaskImport.class) {
            Set<String> ids = new HashSet<>(), keys = new HashSet<>();
            readExisting(context, ids, keys);
            ArrayList<JSONObject> added = new ArrayList<>();
            SharedPreferences prefs = Alarms.db(context);
            SharedPreferences.Editor editor = prefs.edit();
            for (JSONObject task : plan.tasks) {
                String id = task.getString("id");
                String key = taskKey(task.getString("title"), task.optBoolean("hasDeadline") ? task.getLong("end") : 0);
                if (ids.contains(id) || keys.contains(key)) {
                    result.duplicates++;
                    continue;
                }
                ids.add(id);
                keys.add(key);
                added.add(task);
                editor.putString(id, task.toString());
            }
            if (added.isEmpty()) return result;
            if (!editor.commit()) {
                SharedPreferences.Editor undo = prefs.edit();
                for (JSONObject task : added) undo.remove(task.getString("id"));
                if (!undo.commit()) throw new IOException("保存失败，请检查手机存储后重试");
                throw new IOException("任务没有保存，请重试");
            }
            result.added = added.size();
            long now = System.currentTimeMillis();
            for (JSONObject task : added) {
                JSONArray leads = task.getJSONArray("leads");
                int future = 0;
                for (int i = 0; i < leads.length(); i++) {
                    if (task.getLong("end") - leads.getInt(i) * 60000L > now) future++;
                }
                if (future == 0) continue;
                try {
                    Alarms.plan(context, task, false);
                    result.scheduled += future;
                } catch (Exception error) {
                    result.pendingSchedules += future;
                }
            }
        }
        return result;
    }
}
