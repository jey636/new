"""Exercise task CSV imports through Android's document picker on the CI emulator."""
import csv
import importlib.util
import json
import subprocess
import sys
import tempfile
import time
import uuid
from datetime import datetime, timedelta, timezone
from pathlib import Path
from xml.etree import ElementTree

ui_path = Path(__file__).with_name("test-android-form.py")
spec = importlib.util.spec_from_file_location("grow_form", ui_path)
ui = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ui)


def rows():
    raw = ui.command("exec-out", "run-as", ui.PACKAGE, "cat", "shared_prefs/tasks.xml")
    return {
        item.get("name"): json.loads(item.text)
        for item in ElementTree.fromstring(raw).findall("string")
    }


def wait_rows(check):
    end = time.monotonic() + 12
    while time.monotonic() < end:
        try:
            current = rows()
        except ElementTree.ParseError:
            # The app replaces its preferences file during commit. Retry an
            # incomplete snapshot, but surface the XML error if it persists.
            if time.monotonic() + 0.3 >= end:
                raise
        else:
            if check(current):
                return current
        time.sleep(0.3)
    raise AssertionError("Saved tasks did not reach expected state")


def choose(name, menu="导入任务表格（CSV）"):
    # The preceding delivery check can leave a heads-up notification over the top toolbar.
    ui.press(text="对照/我的")
    ui.press(text="我的")
    ui.press(text="数据导入")
    ui.press(text=menu)
    pick_backup_file(name)


def pick_backup_file(name):
    tree = ui.screen()
    if ui.find(tree, text=name) is None:
        folders = next((n for n in tree.iter("node")
                        if (n.get("resource-id") or "").endswith("/roots_toolbar")), None)
        if folders is None:
            menu = next((n for n in tree.iter("node") if n.get("content-desc") in
                         ("Show roots", "Open navigation drawer", "显示根目录", "打开导航抽屉")), None)
            if menu is not None:
                ui.press(**{"content-desc": menu.get("content-desc")})
            else:
                toolbar = next((n for n in tree.iter("node") if (n.get("resource-id") or "").endswith("/toolbar")), None)
                button = next((n for n in toolbar.iter("node") if n.get("class") == "android.widget.ImageButton"), None) if toolbar is not None else None
                assert button is not None and button.get("content-desc"), "Document picker navigation unavailable"
                ui.press(**{"content-desc": button.get("content-desc")})
        root = ui.screen()
        folder = next((n for n in root.iter("node") if n.get("text") in ("Downloads", "下载")), None)
        assert folder is not None, [n.get("text") for n in root.iter("node") if n.get("text")]
        ui.press(text=folder.get("text"))
    ui.press(text=name)
    ui.locate(text="导入前预览")


def preview_text():
    return "\n".join(n.get("text", "") for n in ui.screen().iter("node"))


def check_backup_restore(folder, suffix):
    name = f"restore-{suffix}.json"
    photo = f"photo-{suffix}.jpg"
    task_id = f"restore-{suffix}"
    fixture = {"tasks": [{"id": task_id, "title": "恢复校验", "endMs": 1735689600000,
                          "leads": [], "hasDeadline": False, "goalId": "g-second", "poolId": "p_read"}],
               "dailyPlans": [{"date": "2039-06-05", "intention": "带书", "reflection": "已完成",
                               "blocks": [{"id": "midnight", "start": "23:55", "end": "24:00",
                                           "title": "复盘", "taskId": task_id, "goalId": "g-second"}]}],
               "longGoals": [{"id": gid, "title": "阅读", "horizon": "year",
                              "milestones": [{"id": "ms", "t": "第一章", "d": True}]}
                             for gid in ("g-first", "g-second")],
               "aiDigests": [{"day": "2039-06-05", "seconds": 0, "completed": 1, "pending": 2},
                             {"date": "2039-06-05", "period": "day", "focusSeconds": 90},
                             {"date": "2039-06-05", "period": "week", "focusSeconds": 61}],
               "aiActionQueue": [{"id": "review-x", "date": "2039-06-05", "kind": "reschedule",
                                  "taskId": task_id, "fromDate": "", "newDate": "2039-06-06", "status": "approved"}],
               "phoneUsage": [{"leisureByHour": [0] * 23 + [11], "date": "2039-06-05", "totalMinutes": 75, "productivePct": 0,
                               "leisurePct": 35, "topApps": ["读书"], "valuableNotes": "摘录", "triggers": ["睡前"]}],
               "workAudit": [{"id": f"wa-{n}", "date": "2039-06-05", "kind": "draining",
                              "stage": "跨表核对", "weeklyMins": n, "note": f"记录{n}"}
                             for n in (15, 35)],
               "experiences": [{"id": task_id, "body": "附件恢复校验", "photos": [photo]}],
               "photoData": {photo: "YWJj"}}
    (folder / name).write_text(json.dumps(fixture), encoding="utf-8")
    ui.command("push", folder / name, "/sdcard/Download/" + name)
    ui.device("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
              "-d", "file:///sdcard/Download/" + name)
    path = "files/attachments/" + photo
    ui.command("shell", "run-as", ui.PACKAGE, "mkdir", "-p", path)
    menu = "导入完整备份（JSON）"
    choose(name, menu)
    ui.press(text="确认导入")
    ui.locate(text="关闭")
    assert "恢复中断" in preview_text() and task_id not in rows()
    ui.press(text="关闭")
    ui.command("shell", "run-as", ui.PACKAGE, "rmdir", path)
    choose(name, menu)
    assert "对照账本：新增 2 条（跳过 0 条）" in preview_text()
    ui.press(text="确认导入")
    restored = wait_rows(lambda current: task_id in current)
    assert restored[task_id]["end"] == 1735689600000 and not restored[task_id]["leads"]
    assert restored[task_id]["goalId"] == "g-second" and restored[task_id]["poolId"] == "p_read"
    assert ui.command("exec-out", "run-as", ui.PACKAGE, "cat", path).strip() == b"abc"
    choose(name, menu)
    assert "对照账本：新增 0 条（跳过 2 条）" in preview_text()
    assert "待审批建议 0 条（跳过 4 条）" in preview_text()
    ui.press(text="取消")
    print("BACKUP_RESTORE attachment_failure=reported retry=ok ledger=2 repeat=0", flush=True)


def save_backup():
    editor = ui.locate(**{"class": "android.widget.EditText"})
    name = editor.get("text")
    assert "grow-personal-backup-" in name and name.endswith(".json"), name
    ui.dismiss_keyboard()
    tree = ui.screen()
    save = next((node for node in tree.iter("node")
                 if node.get("text", "").lower() in ("save", "保存")
                 and node.get("enabled") == "true"), None)
    assert save is not None, "Missing Android save action"
    ui.press(text=save.get("text"))
    ui.locate(text="我的")
    raw = ui.command("exec-out", "cat", "/sdcard/Download/" + name)
    return name, raw


def export_android_backup():
    marker = "PrivateDraft" + uuid.uuid4().hex[:8]
    ui.press(text="复盘")
    ui.press(text="手记")
    ui.press(text="＋ 写手记")
    ui.press(**ui.row("手记正文"))
    ui.device("input", "text", marker)
    ui.dismiss_keyboard()
    ui.locate(text="本地草稿")
    ui.press(text="‹ 返回")
    ui.locate(text="继续草稿")
    ui.press(text="对照/我的")
    ui.press(text="我的")
    ui.press(text="数据导入")
    ui.press(text="导出完整备份（JSON）")
    name, raw = save_backup()
    drafts = ui.command("exec-out", "run-as", ui.PACKAGE, "cat", "shared_prefs/journal_drafts.xml")
    assert marker.encode() in drafts, "Missing local draft fixture"
    backup = json.loads(raw)
    reports = {r["period"]: r for r in backup["aiDigests"] if r["date"] == "2039-06-05"}
    assert reports["day"]["focusSeconds"] == 0 and reports["day"]["done"] == 1
    assert reports["week"]["focusSeconds"] == 61
    assert [a["status"] for a in backup["aiActionQueue"] if a["id"] == "review-x"] == ["pending"]
    assert next(t for t in backup["tasks"] if t["title"] == "恢复校验").get("plannedDate") != "2039-06-06"
    assert backup["phoneUsage"] == [{"leisureByHour": [0] * 23 + [11], "date": "2039-06-05", "totalMinutes": 75, "productivePct": 0,
                                      "leisurePct": 35, "topApps": ["读书"], "valuableNotes": "摘录", "triggers": ["睡前"]}]
    assert sorted((w["id"], w["weeklyMins"], w["note"]) for w in backup["workAudit"]) == [
        ("wa-15", 15, "记录15"), ("wa-35", 35, "记录35")]
    assert marker not in json.dumps(backup), "Private journal draft leaked into backup"
    saved = ui.command("exec-out", "run-as", ui.PACKAGE, "cat", "shared_prefs/experiences.xml")
    local_entries = [json.loads(item.text) for item in ElementTree.fromstring(saved).findall("string")]
    assert local_entries and all(entry in backup["experiences"] for entry in local_entries)
    assert backup["schema"] == "grow-personal-backup-v1"
    tasks = {task["id"]: task for task in backup["tasks"]}
    local = rows()
    assert set(tasks) == set(local)
    for key, task in local.items():
        exported = tasks[key]
        assert exported["endMs"] == task["end"]
        assert exported["title"] == task["title"]
        assert exported["leads"] == task["leads"]
        assert exported["reminderCount"] == len(task["leads"])
    assert "YWJj" in backup["photoData"].values()
    goals = {g["id"]: g for g in backup["longGoals"]}
    assert goals["g-first"]["title"] == goals["g-second"]["title"] == "阅读"
    assert goals["g-second"]["milestones"][0]["d"]
    plan = next(p for p in backup["dailyPlans"] if p["date"] == "2039-06-05")
    assert plan["intention"] == "带书" and plan["reflection"] == "已完成"
    block, = plan["blocks"]
    assert (block["startMin"], block["endMin"], block["end"]) == (1435, 1440, "24:00")
    assert tasks[block["taskId"]]["goalId"] == block["goalId"] == "g-second"
    print("ANDROID_PLANS_OK midnight=24:00 same_title_goals=2 linked=ok", flush=True)
    (ui.ARTIFACTS / "android-backup.json").write_bytes(raw)
    print(f"ANDROID_BACKUP exported={len(tasks)}", flush=True)
    return name


def check_migration(legacy):
    original = "cn.grow.personal"
    ui.locate(**ui.row("新建待办"))
    before = rows()
    assert "package:" + original not in ui.device("pm", "list", "packages", original).splitlines()
    ui.command("install", "-t", legacy)
    ui.device("pm", "grant", original, "android.permission.POST_NOTIFICATIONS")
    ui.device("am", "start", "-W", "-n", original + "/.Main")
    ui.press(**ui.row("新建待办"))
    ui.press(**{"class": "android.widget.EditText"})
    ui.device("input", "text", "LegacyReading")
    ui.dismiss_keyboard()
    ui.press(text="创建待办")
    ui.locate(**ui.row("新建待办"))
    ui.press(text="我的")
    ui.press(text="备份 | 恢复")
    ui.press(text="导出完整备份（JSON，兼容 Windows 端）")
    name, raw = save_backup()
    task = next(t for t in json.loads(raw)["tasks"] if t["title"] == "LegacyReading")
    old_db = ui.command("exec-out", "run-as", original, "cat", "shared_prefs/tasks.xml")
    ui.device("am", "start", "-W", "-n", ui.PACKAGE + "/cn.grow.personal.Main")
    choose(name, "导入完整备份（JSON）")
    ui.press(text="确认导入")
    after = wait_rows(lambda records: task["id"] in records)
    assert after[task["id"]]["title"] == "LegacyReading"
    assert all(after[k] == v for k, v in before.items())
    assert old_db == ui.command("exec-out", "run-as", original, "cat", "shared_prefs/tasks.xml")
    print("LEGACY_MIGRATION side_by_side=ok v1.1_export=ok import=ok both_databases_preserved=ok", flush=True)


def run(apk):
    assert ui.device("getprop", "ro.kernel.qemu") == "1" and ui.device("getprop", "ro.build.version.sdk") == "34"
    if "package:" + ui.PACKAGE not in ui.device("pm", "list", "packages", ui.PACKAGE).splitlines():
        ui.install_fresh(apk)
    ui.device("input", "keyevent", "KEYCODE_WAKEUP")
    ui.device("wm", "dismiss-keyguard")
    ui.device("am", "start", "-W", "-n", ui.PACKAGE + "/cn.grow.personal.Main")
    ui.locate(**ui.row("快捷菜单"))
    initial = rows()
    suffix = uuid.uuid4().hex[:6]
    good, bad, empty, excess = (f"Grow-{kind}-{suffix}.csv" for kind in ("A", "B", "C", "D"))
    first, second, third = ("阅读导入测试", "午后散步", "提交读书笔记")
    due = (datetime.fromtimestamp(int(ui.device("date", "+%s")), timezone.utc) + timedelta(minutes=7)).replace(second=0, microsecond=0)
    date = due.isoformat()
    next_due = due + timedelta(days=1)
    content = '第一行, "引号"\n第二行'
    with tempfile.TemporaryDirectory() as tmp:
        folder = Path(tmp)
        with (folder / good).open("w", encoding="utf-8-sig", newline="") as stream:
            writer = csv.writer(stream)
            writer.writerow(["Name", "主题", "截止时间", "提前分钟", "备注", "无关列"])
            writer.writerow([first, "阅读", date, "2;1", content, ""])
            writer.writerow([first, "阅读", date, "2;1", content, ""])
            writer.writerow([second, "身体", "", "", "小休息", ""])
            writer.writerow([third, "", date, "", "只有截止时间", ""])
            writer.writerow([first, "阅读", next_due.isoformat(), "", "第二天继续", ""])
        (folder / bad).write_text('任务名称,截止时间\nBadFirst,2032-03-12\nBadNext,"broken', encoding="utf-8")
        (folder / empty).write_text('title,reminder minutes\nNoDeadline,12\n', encoding="utf-8")
        (folder / excess).write_text("任务名称,截止时间,提前分钟\nFull,2032-03-12,1;2;3;4;5;6;7;8;9\n", encoding="utf-8")
        for name in (good, bad, empty, excess):
            ui.command("push", folder / name, "/sdcard/Download/" + name)
            ui.device("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
                      "-d", "file:///sdcard/Download/" + name)

    choose(good)
    text = preview_text()
    assert "新增 4 条任务 · 重复 1 条" in text and all(t in text for t in (first, second, third)), text
    ui.screenshot("csv-preview.png")
    ui.press(text="取消")
    assert rows() == initial, "Cancel changed local tasks"

    choose(bad)
    assert "引号未闭合" in preview_text()
    ui.press(text="关闭")
    choose(empty)
    assert "需要填写截止时间" in preview_text()
    ui.press(text="关闭")
    choose(excess)
    assert "1 至 8" in preview_text()
    ui.press(text="关闭")
    assert rows() == initial, "Malformed input changed local tasks"

    choose(good)
    ui.press(text="确认导入")
    saved = wait_rows(lambda current: len(current) == len(initial) + 4)
    assert all(saved[key] == value for key, value in initial.items())
    by_schedule = {(task["title"], task["end"] if task["hasDeadline"] else None): task
                   for key, task in saved.items() if key not in initial}
    due_ms = int(due.timestamp() * 1000)
    next_due_ms = int(next_due.timestamp() * 1000)
    assert set(by_schedule) == {(first, due_ms), (first, next_due_ms), (second, None), (third, due_ms)}
    target = by_schedule[first, due_ms]
    next_day = by_schedule[first, next_due_ms]
    assert target["id"] != next_day["id"]
    assert target["topic"] == "阅读" and target["note"] == content and target["leads"] == [2, 1]
    assert next_day["note"] == "第二天继续" and not next_day["leads"]
    assert not by_schedule[second, None]["leads"] and not by_schedule[third, due_ms]["leads"]
    assert by_schedule[second, None]["end"] > 0, "Task without deadline cannot cross the backup boundary"
    choose(good)
    assert "新增 0 条任务 · 重复 5 条" in preview_text()
    ui.press(text="关闭")
    assert rows() == saved
    delivery = ui.closed_app_delivery(target)
    ui.device("am", "start", "-W", "-n", ui.PACKAGE + "/cn.grow.personal.Main")
    with tempfile.TemporaryDirectory() as tmp:
        check_backup_restore(Path(tmp), suffix)
    export_android_backup()
    result = {"added": len(by_schedule), "distinct_same_title_deadlines": 2, "duplicate_rows_first_preview": 1, "repeat_added": 0,
              "cancel_unchanged": True, "invalid_files_unchanged": 3, "delivery": delivery}
    (ui.ARTIFACTS / "csv-import.json").write_text(json.dumps(result) + "\n", encoding="utf-8")
    print("CSV_IMPORT " + json.dumps(result), flush=True)


if __name__ == "__main__":
    ui.ARTIFACTS.mkdir(exist_ok=True)
    try:
        if sys.argv[1] == "--migration":
            assert ui.device("getprop", "ro.kernel.qemu") == "1"
            check_migration("legacy.apk")
        else:
            run(sys.argv[1])
    except Exception:
        try:
            ui.screenshot("csv-failure.png")
            last = ui.screen()
            (ui.ARTIFACTS / "csv-failure.xml").write_bytes(ElementTree.tostring(last, encoding="utf-8"))
            labels = [(n.get("text"), n.get("content-desc"), n.get("resource-id")) for n in last.iter("node") if n.get("text") or n.get("content-desc")]
            print("VISIBLE_CONTROLS " + repr(labels[:90]), flush=True)
        except (subprocess.SubprocessError, ElementTree.ParseError, AssertionError):
            pass
        raise
