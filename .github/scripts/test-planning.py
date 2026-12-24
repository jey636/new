"""Run the planner against a fresh test-signed release APK on an isolated API 34 emulator."""
import importlib.util
from datetime import date, timedelta
import subprocess
from xml.etree import ElementTree
import json
import re
import sys
import time
from pathlib import Path

spec = importlib.util.spec_from_file_location("grow_form", Path("grow-personal/scripts/test-android-form.py"))
ui = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ui)
ui.PACKAGE = "cn.grow.personal.focus.stable"
component = ui.PACKAGE + "/cn.grow.personal.Main"
ui.ARTIFACTS.mkdir(exist_ok=True)


def records(file):
    return [json.loads(n.text) for n in ui.prefs(file).findall("string")]


def tap(node):
    x, y, r, b = map(int, re.findall(r"-?\d+", node.get("bounds")))
    assert node.get("enabled") == "true" and r > x and b > y
    ui.device("input", "tap", (x+r)//2, (y+b)//2)


def scroll_to(prefix):
    for _ in range(4):
        root = ui.screen()
        for n in root.iter("node"):
            if n.get("text", "").startswith(prefix):
                return n
        ui.device("input", "swipe", 460, 1820, 460, 1080, 400)
    raise AssertionError("Missing control " + prefix)


def start(expect_recovery=False):
    ui.device("am", "start", "-W", "-n", component)
    if expect_recovery and ui.find(ui.screen(), text="提醒已恢复") is not None:
        ui.locate(text="有 4 个未到期提醒不在系统中，已自动重新登记。")
        ui.press(text="知道了")
    ui.locate(**ui.row("新建待办"))


def write(text):
    ui.locate(**ui.row("书写正文"))
    for i, line in enumerate(text.split("\n")):
        if i:
            ui.device("input", "keyevent", "KEYCODE_ENTER")
        ui.device("input", "text", line)
    ui.dismiss_keyboard()


def migrate():
    # Run the actual 1.3 export and 1.5 import through Android's document picker.
    csv_spec = importlib.util.spec_from_file_location("grow_csv", Path("grow-personal/scripts/test-android-csv.py"))
    backup = importlib.util.module_from_spec(csv_spec)
    csv_spec.loader.exec_module(backup)
    backup.ui = ui
    stable = "cn.grow.personal.focus"
    ui.device("pm", "grant", stable, "android.permission.POST_NOTIFICATIONS")
    ui.device("am", "start", "-W", "-n", stable + "/cn.grow.personal.Main")
    ui.press(**ui.row("新建待办"))
    ui.press(**{"class": "android.widget.EditText"})
    ui.device("input", "text", "FromStable130")
    ui.dismiss_keyboard()
    ui.press(text="创建待办")
    ui.locate(**ui.row("新建待办"))
    ui.press(text="我的")
    ui.press(text="数据导入")
    ui.press(text="导出完整备份（JSON）")
    name, raw = backup.save_backup()
    old = ui.command("exec-out", "run-as", stable, "cat", "shared_prefs/tasks.xml")
    exported = next(t for t in json.loads(raw)["tasks"] if t["title"] == "FromStable130")
    start()
    before = backup.rows()
    ui.press(text="对照/我的")
    ui.press(text="我的")
    ui.press(text="从旧版迁移")
    ui.press(text="选择 JSON 备份")
    backup.pick_backup_file(name)
    assert "此备份不含定时工作计划" in backup.preview_text()
    ui.press(text="确认导入")
    after = backup.wait_rows(lambda tasks: exported["id"] in tasks)
    assert after[exported["id"]]["title"] == "FromStable130"
    assert all(after[key] == item for key, item in before.items())
    assert old == ui.command("exec-out", "run-as", stable, "cat", "shared_prefs/tasks.xml")
    print("STABLE_MIGRATION_OK old=untouched current=retained imported=ok", flush=True)


def work_candidates():
    # Last test on the disposable emulator. No access to user data.
    ui.device("am", "force-stop", ui.PACKAGE)
    today = date.fromisoformat(ui.device("date", "+%Y-%m-%d"))
    def day(ago):
        return str(today - timedelta(days=ago))

    def seed(name, items):
        root = ElementTree.Element("map")
        for row in items:
            ElementTree.SubElement(root, "string", name=row["id"]).text = json.dumps(row)
        subprocess.run(["adb", "shell", "-T", "run-as", ui.PACKAGE, "sh", "-c",
                        "'cat > shared_prefs/" + name + ".xml'"], input=ElementTree.tostring(root), check=True, timeout=20)

    original = [dict(id=k, title=k, plannedDate=day(ago), done=k=="Done", hasDeadline=False,
                     leads=[], sortOrder=i) for i,(k,ago) in enumerate(
                     [("Recheck",6),("Done",2),("Today",0),("Old",7),("Known",1)])]
    seed("tasks", original)
    seed("experiences", [dict(id="e", taskId="Recheck", date=day(1), body="卡住 PRIVATE")])
    seed("focus_sessions", [dict(id=str(n), taskId="Recheck", date=day(n), durationSec=1) for n in (0, 6)])
    seed("work_audit", [dict(id="existing",stage="Known",date=day(0),kind="draining",weeklyMins=0)])
    start()
    ui.press(text="对照/我的")
    desc = "核对耗神候选 Recheck，手记含卡点词 · 原计划 " + day(6) + " · 2 天有专注"
    ui.locate(**ui.row(desc))
    labels = [n.get("content-desc", "") for n in ui.screen().iter("node")]
    assert [s for s in labels if s.startswith("核对耗神候选 ")] == [desc]
    ui.press(**ui.row(desc))
    ui.locate(text="Recheck")
    ui.press(text="关闭")
    assert len(records("work_audit")) == 1
    ui.press(**ui.row(desc))
    ui.press(text="记入本周账本")
    ui.locate(text="预览脱敏对照单")
    ledger = records("work_audit")
    added, = [r for r in ledger if r["stage"] == "Recheck"]
    assert len(ledger) == 2 and added["weeklyMins"] == 0 and "PRIVATE" not in str(ledger)
    assert not ui.find(ui.screen(), **ui.row(desc))
    assert {t["id"]: t for t in records("tasks")} == {t["id"]: t for t in original}
    print("WORK_PICKS_OK cancel=clean consent=ok estimated_mins=0 tasks=unchanged", flush=True)


def review_plans():
    # This script only runs on a disposable API 34 emulator, before the legacy import.
    def snapshot():
        return {r["id"]: r for r in records("tasks")}

    def install(rows):
        ui.device("am", "force-stop", ui.PACKAGE)
        root = ElementTree.Element("map")
        for key, row in rows.items():
            ElementTree.SubElement(root, "string", name=key).text = json.dumps(row)
        subprocess.run(["adb", "shell", "-T", "run-as", ui.PACKAGE, "sh", "-c",
                        "'cat > shared_prefs/tasks.xml'"], input=ElementTree.tostring(root), check=True, timeout=20)
        assert snapshot() == rows
        start()

    today = date.fromisoformat(ui.device("date", "+%Y-%m-%d"))
    day = str(today)
    yesterday = str(today - timedelta(days=1))
    tomorrow = str(today + timedelta(days=1))
    original = snapshot()
    template = original["seed_focus_1"]
    rows = {}
    for index, (key, planned, mins) in enumerate([
        ("Book", yesterday, 20), ("Walk", "2020-02-29", 15),
        ("Already", day, 25), ("Future", tomorrow, 30), ("Done", yesterday, 90),
        ("Free", "", 5), ("Invalid", "2025-02-29", 70)]):
        rows[key] = dict(template, id=key, title=key, done=key=="Done", focused=False,
                         plannedDate=planned, focusMins=mins, sortOrder=index)
    rows["Walk"].update(hasDeadline=True, leads=[10, 60], end=1600000000000)
    rows["Free"].update(hasDeadline=True, end=1600000000000)
    install(rows)
    review = ui.row("之前未完成 2 项，重新安排")
    ui.press(**review)
    ui.locate(**ui.row("今天合计 1 项 25 分钟"))
    assert ui.locate(text="保存计划").get("enabled") == "false"
    ui.press(text="全部加入今天")
    ui.locate(**ui.row("今天合计 3 项 60 分钟"))
    ui.press(**ui.row("安排今天 Walk"))
    ui.locate(**ui.row("今天合计 2 项 45 分钟"))
    ui.press(text="取消")
    ui.locate(**review)
    assert snapshot() == rows
    ui.press(**ui.row("今天的计划"))
    ui.press(**review)
    ui.press(**ui.row("搜索待办"))
    ui.device("input", "text", "Book")
    ui.dismiss_keyboard()
    ui.press(text="加入匹配的 1 项到今天")
    ui.locate(**ui.row("今天合计 2 项 45 分钟"))
    ui.screenshot("resume-plan.png")
    ui.press(text="保存计划")
    ui.locate(**ui.row("之前未完成 1 项，重新安排"))
    rows["Book"]["plannedDate"] = day
    assert snapshot() == rows
    ui.press(**ui.row("之前未完成 1 项，重新安排"))
    ui.press(text="Walk")
    ui.locate(**ui.row("今天合计 3 项 60 分钟"))
    ui.press(text="Walk")
    ui.locate(**ui.row("明天合计 2 项 45 分钟"))
    ui.press(text="保存计划")
    ui.locate(**ui.row("新建待办"))
    rows["Walk"]["plannedDate"] = tomorrow
    assert snapshot() == rows
    assert not any("重新安排" in n.get("content-desc", "") for n in ui.screen().iter("node"))
    install(original)
    ui.press(**ui.row("安排日期 " + template["title"]))
    ui.locate(text="排期 · " + template["title"])
    ui.device("input", "keyevent", "KEYCODE_BACK")
    ui.press(**ui.row("今天的计划"))
    ui.press(**ui.row("首页快记"))
    ui.device("input", "text", "NextChapter")
    ui.dismiss_keyboard()
    ui.press(**ui.row("补充时间与提醒"))
    ui.locate(text="新建待办 / 习惯")
    ui.locate(text="NextChapter")
    ui.press(text="取消")
    assert snapshot() == original
    ui.press(text="专注")
    ui.press(text="今日")
    assert ui.locate(**ui.row("首页快记")).get("text") == "NextChapter"
    ui.press(**ui.row("添加待办"))
    ui.locate(**ui.row("新建待办"))
    current = snapshot()
    new, = [item for item in current.values() if item["title"] == "NextChapter"]
    assert len(current) == len(original) + 1
    assert new["plannedDate"] == day and not new["leads"] and not new["hasDeadline"]
    ui.screenshot("quick-entry.png")
    ui.press(**ui.row("首页快记"))
    ui.device("input", "text", "EnterOnly")
    ui.device("input", "keyevent", "KEYCODE_ENTER")
    ui.locate(**ui.row("新建待办"))
    assert [t["title"] for t in snapshot().values()].count("EnterOnly") == 1
    ui.press(**ui.row("标记完成 NextChapter"))
    ui.press(**ui.row("专注下一项 EnterOnly"))
    ui.locate(text="暂停")
    ui.locate(text="EnterOnly")
    ui.press(text="结束")
    ui.press(text="放弃当前计时")
    ui.press(**ui.row("标记完成 EnterOnly"))
    ui.locate(text="撤销")
    assert not any(n.get("content-desc", "").startswith("专注下一项 ") for n in ui.screen().iter("node"))
    ui.press(text="撤销")
    ui.locate(**ui.row("标记完成 EnterOnly"))
    assert not next(t for t in snapshot().values() if t["title"] == "EnterOnly")["done"]
    long_list = {str(i): dict(template, id=str(i), title="Line" + str(i), focused=False,
                              sortOrder=i, plannedDate="") for i in range(60)}
    install(long_list)
    ui.press(**ui.row("切换到清单视图"))
    ui.locate(**ui.row("拖动排序 Line0"))
    for _ in range(3):
        ui.device("input", "swipe", 470, 1790, 470, 530, 780)
        page = ui.screen()
        if ui.find(page, **ui.row("首页快记")) is None:
            break
    label = next(n for n in page.iter("node") if n.get("text", "").startswith("Line")
                 and 650 <= int(re.findall(r"-?\d+", n.get("bounds"))[1]) < 1500)
    name = label.get("text")
    assert ui.find(page, **ui.row("首页快记")) is None
    before_y = int(re.findall(r"-?\d+", label.get("bounds"))[1])
    tap(label)
    ui.press(text="‹ 返回清单")
    assert abs(int(re.findall(r"-?\d+", ui.locate(text=name).get("bounds"))[1]) - before_y) < 10
    ui.press(**ui.row("标记完成 " + name))
    ui.locate(**ui.row("专注下一项 Line" + str(int(name[4:]) + 1)))
    assert ui.find(ui.screen(), **ui.row("首页快记")) is None
    ui.screenshot("finish-at-scroll.png")
    ui.press(text="撤销")
    assert abs(int(re.findall(r"-?\d+", ui.locate(text=name).get("bounds"))[1]) - before_y) < 10
    tap([n for n in ui.screen().iter("node") if n.get("text") == "今日"][-1])
    ui.locate(**ui.row("当前清单视图"))
    ui.press(**ui.row("切换到重点视图"))
    ui.locate(**ui.row("当前重点视图"))
    assert ui.prefs("settings").find("boolean[@name='taskListMode']").get("value") == "false"
    install(original)
    ui.locate(**ui.row("当前重点视图"))
    print("FINISH_FLOW_OK scoped_next=ok last=ok long_list=60 peek=ok undo=ok", flush=True)
    print("DIRECT_OK inline=ok details_cancel=ok draft=ok today=ok", flush=True)
    print("REVIEW_OK bulk deselect cancel scoped-search mixed-dates deadlines unchanged", flush=True)


def workspace():
    task = "深度阅读与批注整理"
    before = {item["id"]: item for item in records("tasks")}
    def top(node):
        return int(re.findall(r"-?\d+", node.get("bounds"))[1])
    ui.press(**ui.row("自定义工作台"))
    ui.press(text="计划优先")
    ui.press(text="应用布局")
    assert top(ui.locate(text="每日计划  ›")) < top(ui.locate(text=task))
    ui.press(**ui.row("自定义工作台"))
    ui.press(text="仅看任务")
    ui.press(text="取消")
    ui.locate(text="每日计划  ›")
    ui.press(**ui.row("自定义工作台"))
    ui.press(text="默认布局")
    ui.press(**ui.row("上移今日进度"))
    ui.press(**ui.row("隐藏待领任务"))
    ui.press(**ui.row("置顶今日进度"))
    ui.screenshot("workspace-editor.png")
    ui.press(text="应用布局")
    ui.locate(text="统计  ›")
    ui.device("am", "force-stop", ui.PACKAGE)
    start()
    assert top(ui.locate(text="统计  ›")) < top(ui.locate(text=task))
    ui.press(**ui.row("自定义工作台"))
    ui.locate(**ui.row("显示待领任务"))
    assert ui.locate(**ui.row("上移今日进度")).get("enabled") == "false"
    ui.press(text="仅看任务")
    ui.press(text="应用布局")
    assert ui.find(ui.screen(), text="每日计划  ›") is None
    ui.screenshot("workspace-minimal.png")
    ui.press(**ui.row("记录进展 " + task))
    ui.locate(text="进展 · 「" + task + "」")
    ui.press(**ui.row("手记正文"))
    ui.device("input", "text", "ChapterOneDone")
    ui.dismiss_keyboard()
    ui.press(text="‹ 返回")
    ui.locate(text="继续写")
    ui.press(**ui.row("记录进展 " + task))
    assert ui.locate(**ui.row("手记正文")).get("text") == "ChapterOneDone"
    ui.dismiss_keyboard()
    ui.press(text="保存手记")
    ui.press(text="复盘")
    ui.press(text="手记")
    ui.press(**ui.row("查看关联任务 " + task))
    ui.locate(**ui.row("查看本任务专注记录"))
    assert not any(n.get("text", "").startswith("画卷 · ") for n in ui.screen().iter("node"))
    ui.screenshot("task-detail.png")
    ui.press(**ui.row("查看本任务专注记录"))
    ui.locate(text="这项任务还没有专注记录")
    ui.press(text="补录专注")
    ui.press(text="10 分钟")
    ui.press(**ui.row("查看关联任务 " + task))
    ui.press(**ui.row("查看本任务专注记录"))
    ui.locate(text="共 1 次  ·  10 分钟")
    entry, = records("focus_sessions")
    assert entry["taskId"] == "seed_focus_1" and entry["durationSec"] == 600
    ui.press(text="关闭")
    ui.press(**ui.row("查看关联任务 " + task))
    ui.press(text="相关手记 1  ›")
    ui.locate(text="ChapterOneDone")
    ui.press(text="‹ 返回")
    ui.press(text="今日")
    ui.press(**ui.row("自定义工作台"))
    ui.press(text="默认布局")
    ui.press(text="应用布局")
    assert top(ui.locate(text="每日计划  ›")) > top(ui.locate(text=task))
    assert {item["id"]: item for item in records("tasks")} == before
    print("WORKSPACE_OK presets cancel reorder pin restart history draft linked_note tasks_unchanged", flush=True)


def deck():
    def snapshot():
        return {r["id"]: r for r in records("tasks")}
    first, second = "深度阅读与批注整理", "安静伸展与十分钟深呼吸"
    before = snapshot()
    ui.press(text="专注")
    ui.locate(text=first)
    ui.locate(text="补录专注")
    ui.press(**ui.row("直接专注下一项 " + second))
    ui.locate(text=second)
    ui.press(text="结束")
    ui.press(text="放弃当前计时")
    ui.locate(text="专注概览")
    ui.press(text="今日")
    assert snapshot() == before
    ui.press(**ui.row("开始专注 " + first))
    ui.locate(text="接下来  ·  " + second)
    ui.press(text="暂停")
    assert ui.find(ui.screen(), **ui.row("选择专注画卷")) is None
    ui.locate(text="继续")
    ui.screenshot("focus-next.png")
    ui.press(text="倒计时")
    ui.press(text="正计时")
    ui.press(text="结束")
    ui.press(text="提前完成计时（记入本次专注）")
    ui.press(text="开始下一项  ›  " + second)
    ui.press(text="开始下一项")
    ui.locate(text=second)
    ui.press(text="结束")
    ui.press(text="放弃当前计时")
    ui.locate(**ui.row("开始专注 " + first))
    active, = [r for r in records("focus_sessions") if r["durationSec"] != 600]
    assert active["taskId"] == "seed_focus_1" and 0 < active["durationSec"] < 60
    assert active["endMs"] - active["startMs"] > active["durationSec"] * 1000 + 1000
    print("FOCUS_EARLY_PASS preview pause mode_switch seconds next discard", flush=True)
    ui.press(**ui.row("收起接下来的待办"))
    ui.locate(text="下一项  ·  " + second)
    assert ui.find(ui.screen(), **ui.row("标记完成 " + second)) is None
    ui.locate(**ui.row("开始专注 " + first))
    ui.press(**ui.row("切换到清单视图"))
    ui.locate(**ui.row("标记完成 " + second))
    ui.press(**ui.row("切换到重点视图"))
    ui.press(**ui.row("展开接下来的待办"))
    ui.locate(**ui.row("标记完成 " + second))
    assert snapshot() == before
    ui.press(**ui.row("切换到清单视图"))
    def swipe_title(title, start, end, vertical=0):
        node = ui.locate(text=title)
        _, y, _, b = map(int, re.findall(r"-?\d+", node.get("bounds")))
        ui.device("input", "swipe", start, (y+b)//2, end, (y+b)//2+vertical, 320)
    swipe_title(second, 310, 358)
    swipe_title(second, 300, 350, -130)
    ui.locate(**ui.row("当前清单视图"))
    assert snapshot() == before
    swipe_title(second, 530, 120)
    ui.locate(text="排期 · " + second)
    ui.press(text="明天")
    ui.locate(**ui.row("当前清单视图"))
    dated = snapshot()
    assert dated["seed_focus_2"].pop("plannedDate") and dated == before
    swipe_title(second, 530, 120)
    ui.press(text="不排期")
    ui.locate(**ui.row("当前清单视图"))
    assert snapshot() == before
    swipe_title(second, 225, 865)
    ui.press(text="撤销")
    ui.locate(**ui.row("标记完成 " + second))
    restored = snapshot()
    assert restored["seed_focus_2"].pop("completedAt") == 0 and restored == before
    before = snapshot()
    ui.press(text=second)
    ui.locate(text="‹ 返回清单")
    ui.locate(**ui.row("开始专注 " + second))
    ui.press(text="专注")
    ui.locate(text=second)
    ui.press(text="今日")
    ui.locate(**ui.row("开始专注 " + second))
    ui.device("input", "keyevent", "KEYCODE_BACK")
    ui.locate(**ui.row("当前清单视图"))
    ui.press(text=first)
    ui.press(text="‹ 返回清单")
    ui.press(**ui.row("切换到单项视图"))
    ui.locate(text="下一项  ·  " + second)
    assert ui.locate(**ui.row("上一项")).get("enabled") == "false"
    node = ui.locate(text=first)
    _, y, _, b = map(int, re.findall(r"-?\d+", node.get("bounds")))
    ui.device("input", "swipe", 850, (y+b)//2, 235, (y+b)//2, 340)
    ui.locate(**ui.row("开始专注 " + second))
    ui.press(**ui.row("上一项"))
    ui.locate(text=first)
    ui.press(**ui.row("下一项"))
    ui.locate(text=second)
    assert snapshot() == before
    ui.press(**ui.row("单项安排明天"))
    ui.locate(text="计划 · 明天  ·  截止和提醒不变")
    scheduled = snapshot()
    assert scheduled["seed_focus_2"].pop("plannedDate")
    assert scheduled == before
    ui.screenshot("single-task.png")
    ui.press(**ui.row("单项安排不排期"))
    ui.locate(text="计划 · 未安排  ·  截止和提醒不变")
    assert snapshot() == before
    ui.press(**ui.row("标记完成 " + second))
    ui.locate(text="每日向内生长习惯")
    ui.locate(**ui.row("专注下一项 每日向内生长习惯"))
    assert snapshot()["seed_focus_2"]["done"]
    ui.press(text="撤销")
    ui.locate(**ui.row("开始专注 " + second))
    assert not snapshot()["seed_focus_2"]["done"]
    ui.device("am", "force-stop", ui.PACKAGE)
    start()
    ui.locate(**ui.row("当前单项视图"))
    assert active in records("focus_sessions")
    ui.press(**ui.row("切换到重点视图"))
    ui.locate(**ui.row("开始专注 " + first))
    swipe_title(first, 250, 870)
    ui.press(text="撤销")
    ui.locate(**ui.row("开始专注 " + first))
    ui.press(text="排计划")
    ui.press(text=second)
    assert ui.locate(**ui.row("安排今天 " + second)).get("selected") == "true"
    ui.press(text=second)
    assert ui.locate(**ui.row("安排明天 " + second)).get("selected") == "true"
    ui.press(text="取消")
    ui.press(text="复盘")
    ui.press(text="手记")
    ui.press(text="月历")
    month = ui.locate(**ui.row("手记月份")).get("text")
    swipe_title(month, 720, 250)
    after = ui.locate(**ui.row("手记月份")).get("text")
    assert after != month
    swipe_title(after, 300, 815)
    ui.locate(text=month)
    ui.press(text="复盘")
    ui.press(text="统计")
    node = next(n for n in ui.screen().iter("node") if "连续 " in n.get("text", "") and "投入 " in n.get("text", ""))
    swipe_title(node.get("text"), 720, 200)
    assert ui.locate(text="近 7 天").get("selected") == "true"
    ui.press(text="今日")
    print("DECK_OK swipe buttons plan unchanged-order complete undo restart list calendar stats", flush=True)


def toolbox():
    ui.press(**ui.row("查找待办"))
    ui.locate(**ui.row("输入待办关键词"))
    ui.dismiss_keyboard()
    ui.press(text="关闭")
    ui.press(**ui.row("快捷菜单"))
    ui.press(**ui.row("搜索工具"))
    ui.device("input", "text", "CSV")
    ui.dismiss_keyboard()
    ui.press(**ui.row("置顶数据导入与备份"))
    ui.locate(text="已置顶")
    ui.press(text="关闭")
    ui.press(**ui.row("快捷打开数据导入与备份"))
    ui.locate(text="导入任务表格（CSV）")
    ui.device("input", "keyevent", "KEYCODE_BACK")
    ui.press(text="对照/我的")
    ui.press(text="我的")
    ui.press(**ui.row("快捷菜单"))
    ui.locate(text="已置顶")
    ui.screenshot("toolbox.png")
    ui.press(text="数据导入与备份")
    ui.locate(text="导入任务表格（CSV）")
    ui.device("input", "keyevent", "KEYCODE_BACK")
    ui.press(**ui.row("快捷菜单"))
    ui.press(**ui.row("取消置顶数据导入与备份"))
    ui.press(text="关闭")
    ui.press(text="今日")
    assert ui.find(ui.screen(), **ui.row("快捷打开数据导入与备份")) is None
    print("TOOLBOX_OK direct-search alias pin shortcut reopen backup unpin", flush=True)


def plan():
    ui.press(**ui.row("自定义工作台"))
    ui.press(text="计划优先")
    ui.press(text="应用布局")
    ui.press(text="每日计划  ›")
    ui.press(text="⤢ 全屏书写 ›")
    body = "StartWithReading\nOutlineThreeIdeas"
    write(body)
    ui.press(text="＋ 留白提醒")
    ui.press(text="撤销")
    assert ui.locate(**ui.row("书写正文")).get("text") == body
    ui.screenshot("writing.png")
    ui.press(text="‹ 返回")
    ui.press(text="暂存草稿离开")
    ui.locate(text="每日计划")
    ui.device("am", "force-stop", ui.PACKAGE)
    start()
    ui.press(text="记计划")
    ui.press(**ui.row("计划快记内容"))
    ui.device("input", "text", "ReadAgain")
    ui.dismiss_keyboard()
    ui.press(text="记到今天")
    ui.press(text="查看今天的计划")
    ui.press(text="⤢ 全屏书写 ›")
    ui.locate(text="已恢复上次未保存草稿")
    assert ui.locate(**ui.row("书写正文")).get("text") == body
    ui.press(text="保存意图")
    ui.locate(text=body)
    assert any(p["intention"] == body for p in records("daily_plans"))
    assert not any(n.get("name", "").startswith("sw_draft_plan_intent_")
                   for n in ui.prefs("settings").findall("string"))
    print("INTENTION_OK undo=ok draft_restart=ok committed=ok", flush=True)
    ui.screenshot("daily-plan.png")
    ui.press(text="长期规划")
    ui.press(text="＋ 新建规划")
    ui.press(**{"class": "android.widget.EditText"})
    ui.device("input", "text", "ReadAndWrite")
    ui.dismiss_keyboard()
    ui.press(text="本周")
    ui.press(text="创建长期规划")
    ui.press(text="ReadAndWrite")
    tap(scroll_to("⤢ 编辑里程碑"))
    write("ChapterOne\nChapterTwo")
    ui.press(text="保存里程碑")
    tap(scroll_to("ChapterOne"))
    ui.locate(text="ChapterTwo")
    goal, = records("long_goals")
    assert goal["title"] == "ReadAndWrite" and goal["horizon"] == "week"
    assert [(m["t"], m["d"]) for m in goal["milestones"]] == [("ChapterOne", True), ("ChapterTwo", False)]
    ui.screenshot("goal.png")
    ui.press(text="‹ 返回")
    ui.locate(text="长期规划")
    ui.press(text="‹ 返回")
    ui.locate(**ui.row("新建待办"))
    print("MILESTONE_OK first=done second=open", flush=True)

    before = {t["id"]: t for t in records("tasks")}
    today = date.fromisoformat(ui.device("date", "+%Y-%m-%d"))
    ui.press(text="记计划")
    restored = ui.locate(**ui.row("计划快记内容"))
    assert restored.get("text") == "ReadAgain"
    assert restored.get("focused") == "true", restored.attrib
    ui.device("input", "keyevent", "KEYCODE_ENTER")
    ui.locate(**ui.row("新建待办"))
    ui.press(text="记计划")
    ui.press(**ui.row("计划快记内容"))
    ui.device("input", "text", "NextDay")
    ui.dismiss_keyboard()
    ui.press(text="记到明天")
    assert ui.locate(**ui.row("预览明天计划")).get("selected") == "true"
    ui.locate(text="NextDay")
    ui.press(text="记计划")
    ui.locate(text="回车记到明天，已有计划会保留")
    ui.dismiss_keyboard()
    ui.press(text="关闭")
    ui.press(**ui.row("查看明天规划"))
    ui.locate(text="核心意图 · " + str(today + timedelta(days=1)))
    ui.press(text="‹ 返回")
    ui.press(**ui.row("预览今天计划"))
    ui.locate(text="ReadAgain")
    ui.locate(text="查看全部 3 行  ›")
    assert ui.locate(**ui.row("预览今天计划")).get("selected") == "true"
    ui.screenshot("agenda-preview.png")
    ui.locate(**ui.row("新建待办"))
    days = {p["date"]: p for p in records("daily_plans")}
    assert days[str(today)]["intention"] == body + "\nReadAgain"
    assert days[str(today + timedelta(days=1))]["intention"] == "NextDay"
    assert {t["id"]: t for t in records("tasks")} == before
    print("QUICK_PLAN_OK draft=protected today=append tomorrow=separate tasks=unchanged", flush=True)

    ui.press(**ui.row("查看今天规划"))
    ui.press(**ui.row("从计划选择待办"))
    assert ui.locate(text="请选择计划").get("enabled") == "false"
    ui.press(text="ReadAgain")
    ui.press(text="取消")
    ui.locate(**ui.row("从计划选择待办"))
    assert {t["id"]: t for t in records("tasks")} == before
    ui.press(**ui.row("从计划选择待办"))
    ui.press(text="ReadAgain")
    ui.press(text="StartWithReading")
    ui.press(text="加入 2 项待办")
    ui.locate(text="✓ 已加入 2 项待办  ·  继续选择")
    added = sorted((t for t in records("tasks") if t["id"] not in before),
                   key=lambda row: row["sortOrder"])
    assert [t["title"] for t in added] == ["StartWithReading", "ReadAgain"]
    assert all(t["plannedDate"] == str(today) and not t["leads"] and not t["hasDeadline"] for t in added)
    ui.press(**ui.row("从计划选择待办"))
    ui.locate(text="OutlineThreeIdeas")
    root = ui.screen()
    assert ui.find(root, text="ReadAgain") is None and ui.find(root, text="StartWithReading") is None
    ui.press(text="取消")
    ui.press(text="‹ 返回")
    ui.locate(**ui.row("新建待办"))
    assert {p["date"]: p for p in records("daily_plans")} == days
    print("PLAN_TASKS_OK cancel=clean order=source reminders=none repeat=filtered", flush=True)


def pick_slot():
    ui.press(text="整理今日阅读批注与三张核心卡片")
    slot = ui.locate(text="现在开始")
    _, y, _, b = map(int, re.findall(r"-?\d+", slot.get("bounds")))
    ui.device("input", "swipe", 900, (y+b)//2, 165, (y+b)//2, 380)
    ui.press(text="明早 09:00")


def claim():
    before = records("tasks")
    ui.press(text="对照/我的")
    ui.press(text="待办集")
    ui.press(text="灵感待领池")
    pick_slot()
    tap(scroll_to("暂不领取"))
    ui.locate(text="灵感待领池")
    assert records("tasks") == before
    pick_slot()
    tap(scroll_to("✓ 确认领取到计划"))
    ui.locate(**ui.row("新建待办"))
    ui.press(text="对照/我的")
    ui.press(text="待办集")
    ui.press(text="灵感待领池")
    pick_slot()
    warning = scroll_to("⚠ 检测到")
    assert "1 项日程重叠" in warning.get("text"), warning.get("text")
    ui.screenshot("claim-conflict.png")
    tap(scroll_to("一键改至空闲时段"))
    tap(scroll_to("✓ 确认领取到计划"))
    ui.locate(**ui.row("新建待办"))
    ui.device("am", "force-stop", ui.PACKAGE)
    start(expect_recovery=True)
    added = [t for t in records("tasks") if t.get("poolId") == "p_read"]
    assert len(added) == 2 and all(t["leads"] and t["hasDeadline"] for t in added)
    assert all(sorted(t["leads"]) == [10, 30] for t in added)
    alarms = ui.device("dumpsys", "alarm")
    active = [line for line in alarms.splitlines() if "RTC_WAKEUP #" in line and ui.PACKAGE in line]
    print("ALARM_ROWS", active[:8], flush=True)
    assert len(active) == 6, [line for line in alarms.splitlines() if ui.PACKAGE in line][:20]
    pairs = sorted((b["startMin"], b["endMin"], b["taskId"]) for p in records("daily_plans")
                   for b in p["blocks"] if b["taskId"] in {t["id"] for t in added})
    assert len(pairs) == 2 and pairs[0][:2] == (540, 570) and pairs[1][:2] == (570, 600), pairs
    assert {b[2] for b in pairs} == {t["id"] for t in added}
    assert any(p.get("intention") == "NextDay" and len(p["blocks"]) >= 2
               for p in records("daily_plans"))
    ui.press(**ui.row("预览明天计划"))
    ui.locate(text="NextDay")
    ui.locate(text="首项  09:00")
    print("CLAIM_OK cancel=unchanged overlap=1 alternative=09:30 linked=2 restart=ok", flush=True)


if __name__ == "__main__":
    assert ui.device("getprop", "ro.kernel.qemu") == "1" and ui.device("getprop", "ro.build.version.sdk") == "34"
    assert "package:" + ui.PACKAGE not in ui.device("pm", "list", "packages", ui.PACKAGE).splitlines()
    for legacy in ("stable.apk", "previous.apk", "preview.apk"):
        ui.command("install", "-t", legacy)
    ui.command("install", "-t", sys.argv[1])
    packages = ui.device("pm", "list", "packages", "cn.grow.personal.focus").splitlines()
    for suffix in ("", ".studio", ".studio15", ".stable"):
        assert "package:cn.grow.personal.focus" + suffix in packages
    print("COEXIST_OK legacy=1.3 previews=1.4.1,1.5 candidate=stable", flush=True)
    ui.device("pm", "grant", ui.PACKAGE, "android.permission.POST_NOTIFICATIONS")
    ui.device("cmd", "appops", "set", ui.PACKAGE, "SCHEDULE_EXACT_ALARM", "allow")
    ui.device("wm", "size", "1080x2400")
    ui.device("wm", "density", "280")
    ui.device("input", "keyevent", "KEYCODE_WAKEUP")
    ui.device("wm", "dismiss-keyguard")
    try:
        start()
        review_plans()
        workspace()
        deck()
        toolbox()
        plan()
        claim()
        migrate()
        work_candidates()
    except Exception:
        print(ui.device("logcat", "-d", "-b", "crash")[-3900:])
        print(ui.device("logcat", "-d", "-s", "AndroidRuntime:E", "Grow:E")[-2500:])
        ui.screenshot("planner-failure.png")
        print("PLANNER_VISIBLE", [n.get("text") or n.get("content-desc") for n in ui.screen().iter("node")
                                  if n.get("text") or n.get("content-desc")])
        raise
