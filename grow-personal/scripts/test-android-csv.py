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
        current = rows()
        if check(current):
            return current
        time.sleep(0.3)
    raise AssertionError("Saved tasks did not reach expected state")


def choose(name):
    ui.press(**ui.row("快捷菜单"))
    ui.press(text="⇅  数据导入与备份")
    ui.press(text="导入任务表格（CSV）")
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


def run(apk):
    assert ui.device("getprop", "ro.kernel.qemu") == "1" and ui.device("getprop", "ro.build.version.sdk") == "34"
    if not ui.device("pm", "path", ui.PACKAGE).startswith("package:"):
        ui.command("install", "-t", apk)
    ui.device("input", "keyevent", "KEYCODE_WAKEUP")
    ui.device("wm", "dismiss-keyguard")
    ui.device("am", "start", "-W", "-n", ui.PACKAGE + "/.Main")
    ui.locate(**ui.row("快捷菜单"))
    initial = rows()
    suffix = uuid.uuid4().hex[:6]
    good, bad, empty = (f"Grow-{kind}-{suffix}.csv" for kind in ("A", "B", "C"))
    first, second, third = ("阅读导入测试", "午后散步", "提交读书笔记")
    due = (datetime.now(timezone.utc) + timedelta(days=4)).replace(second=0, microsecond=0)
    date = due.isoformat()
    content = '第一行, "引号"\n第二行'
    with tempfile.TemporaryDirectory() as tmp:
        folder = Path(tmp)
        with (folder / good).open("w", encoding="utf-8-sig", newline="") as stream:
            writer = csv.writer(stream)
            writer.writerow(["Name", "主题", "截止时间", "提前分钟", "备注", "无关列"])
            writer.writerow([first, "阅读", date, "30;10", content, ""])
            writer.writerow([first, "阅读", date, "30;10", content, ""])
            writer.writerow([second, "身体", "", "", "小休息", ""])
            writer.writerow([third, "", date, "", "只有截止时间", ""])
        (folder / bad).write_text('任务名称,截止时间\nBadFirst,2032-03-12\nBadNext,"broken', encoding="utf-8")
        (folder / empty).write_text('title,reminder minutes\nNoDeadline,12\n', encoding="utf-8")
        for name in (good, bad, empty):
            ui.command("push", folder / name, "/sdcard/Download/" + name)
            ui.device("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
                      "-d", "file:///sdcard/Download/" + name)

    choose(good)
    text = preview_text()
    assert "新增 3 条任务 · 重复 1 条" in text and all(t in text for t in (first, second, third)), text
    ui.screenshot("csv-preview.png")
    ui.press(text="取消")
    assert rows() == initial, "Cancel changed local tasks"

    choose(bad)
    assert "引号未闭合" in preview_text()
    ui.press(text="关闭")
    choose(empty)
    assert "需要填写截止时间" in preview_text()
    ui.press(text="关闭")
    assert rows() == initial, "Malformed input changed local tasks"

    choose(good)
    ui.press(text="确认导入")
    saved = wait_rows(lambda current: len(current) == len(initial) + 3)
    assert all(saved[key] == value for key, value in initial.items())
    names = {record["title"]: record for key, record in saved.items() if key not in initial}
    target = names[first]
    assert target["topic"] == "阅读" and target["note"] == content and target["leads"] == [30, 10]
    assert target["end"] == int(due.timestamp() * 1000) and target["hasDeadline"]
    assert not names[second]["hasDeadline"] and not names[second]["leads"]
    assert names[third]["hasDeadline"] and names[third]["end"] == target["end"] and not names[third]["leads"]
    assert names[second]["end"] > 0, "Task without deadline cannot cross the backup boundary"
    choose(good)
    assert "新增 0 条任务 · 重复 4 条" in preview_text()
    ui.press(text="关闭")
    assert rows() == saved
    alarms = ui.device("dumpsys", "alarm")
    for lead in target["leads"]:
        assert f'grow://alarm/{target["id"]}/{target["end"]}/{lead}' in alarms, "System alarm missing"
    result = {"added": len(names), "duplicate_rows_first_preview": 1, "repeat_added": 0,
              "cancel_unchanged": True, "invalid_files_unchanged": 2, "registered_reminders": 2}
    (ui.ARTIFACTS / "csv-import.json").write_text(json.dumps(result) + "\n", encoding="utf-8")
    print("CSV_IMPORT " + json.dumps(result), flush=True)


if __name__ == "__main__":
    ui.ARTIFACTS.mkdir(exist_ok=True)
    try:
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
