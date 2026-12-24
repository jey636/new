"""Check the compact reminder form on a fresh Android 14 CI emulator."""
import argparse
import datetime
import json
import re
import subprocess
import time
import uuid
import sys
from pathlib import Path
from xml.etree import ElementTree

PACKAGE = "cn.grow.personal.focus"
ARTIFACTS = Path("form-evidence")
DEVICE_XML = "/data/local/tmp/grow-form.xml"


def command(*args):
    return subprocess.check_output(["adb", *map(str, args)], timeout=45)


def device(*args):
    return command("shell", *args).decode("utf-8").strip()


def prefs(name):
    # SharedPreferences can be between renaming and rewriting its XML.
    for attempt in range(12):
        try:
            raw = command("exec-out", "run-as", PACKAGE, "cat", f"shared_prefs/{name}.xml")
            return ElementTree.fromstring(raw)
        except (ElementTree.ParseError, subprocess.CalledProcessError):
            if attempt == 11:
                raise
            time.sleep(0.15)


def screen():
    deadline = time.monotonic() + 30
    diagnostic = ""
    while time.monotonic() < deadline:
        try:
            device("rm", "-f", DEVICE_XML)
            diagnostic = device("uiautomator", "dump", DEVICE_XML)
            if "dumped to" in diagnostic:
                root = ElementTree.fromstring(command("exec-out", "cat", DEVICE_XML))
                if root.find("node") is not None:
                    return root
        except (subprocess.SubprocessError, ElementTree.ParseError) as error:
            diagnostic = str(error)
        time.sleep(0.4)
    raise AssertionError(f"Accessibility window did not become available: {diagnostic}")


def find(root, **attributes):
    return next((element for element in root.iter("node")
                 if all(element.get(key) == value for key, value in attributes.items())), None)


def locate(**attributes):
    timeout = time.monotonic() + 15
    while True:
        root = screen()
        result = find(root, **attributes)
        if result is not None:
            return result
        if time.monotonic() > timeout:
            labels = [n.get("text") or n.get("content-desc") for n in root.iter("node")]
            raise AssertionError(f"Missing {attributes}; visible controls: {list(filter(None, labels))}")
        time.sleep(0.2)


def press(**attributes):
    node = locate(**attributes)
    assert node.get("enabled") == "true", f"Disabled control: {attributes}"
    left, top, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds")))
    device("input", "tap", (left + right) // 2, (top + bottom) // 2)


def row(name):
    return {"content-desc": name}


def choose_view(current, target):
    press(**row("当前" + current + "视图"))
    press(**row("切换到" + target + "视图" if target != "自定义工作台" else target))


def dismiss_keyboard():
    if re.search(r"\bmInputShown=true\b", device("dumpsys", "input_method")):
        device("input", "keyevent", "KEYCODE_BACK")


def screenshot(name):
    (ARTIFACTS / name).write_bytes(command("exec-out", "screencap", "-p"))


def closed_app_delivery(task):
    device("input", "keyevent", "KEYCODE_HOME")
    for _ in range(10):
        device("am", "kill", PACKAGE)
        if not subprocess.run(["adb", "shell", "pidof", PACKAGE], capture_output=True, timeout=10).stdout.strip():
            break
        time.sleep(1)
    else:
        raise AssertionError("Application still running before delivery check")
    deadline = task["end"] // 1000
    due_times = {lead: deadline - lead * 60 for lead in task["leads"]}
    due_times[0] = deadline
    assert int(device("date", "+%s")) < min(due_times.values()), "Alarm elapsed before app closed"
    seen = {}
    while len(seen) < len(due_times):
        notifications = device("cmd", "notification", "list").splitlines()
        observed = int(device("date", "+%s"))
        for line in notifications:
            parts = line.strip().split("|")
            if len(parts) < 4 or parts[1] != PACKAGE or parts[3] != task["id"]:
                continue
            lead = int(parts[2])
            assert lead in due_times, line
            if lead not in seen:
                assert due_times[lead] - 1 <= observed <= due_times[lead] + 45, (lead, observed, due_times)
                seen[lead] = observed
        for lead in due_times.keys() - seen.keys():
            assert observed < due_times[lead] + 45, f"Missing reminder {lead}"
        if len(seen) < len(due_times):
            time.sleep(2)
    return {"deadline": deadline, "expected": due_times, "observed": seen, "app_closed_before_first": True}


def wait_for_music(expected):
    # Only active player records count. The audio service also prints historical events.
    pid = device("pidof", PACKAGE)
    assert pid, "App process exited"
    deadline = time.monotonic() + 10
    while time.monotonic() < deadline:
        dump = device("dumpsys", "audio")
        players = [line for line in dump.splitlines()
                   if f"/{pid} " in line and "MediaPlayer" in line and "state:" in line]
        if any("state:started" in line.replace(" ", "") for line in players) == expected:
            return
        time.sleep(0.4)
    raise AssertionError(f"Expected music playing={expected}, found {players}")


def test_music():
    press(**row("底部导航 专注"))
    press(text="自由专注")
    press(**row("选择专注音乐"))
    locate(text="专注音乐")
    press(**row("圆舞曲"))
    wait_for_music(True)
    assert locate(**row("圆舞曲")).get("selected") == "true"
    slider = locate(**row("音乐音量"))
    left, top, right, bottom = map(int, re.findall(r"-?\d+", slider.get("bounds")))
    y = (top + bottom) // 2
    device("input", "swipe", left + (right-left)//4, y, (left+right)//2, y, 370)
    screenshot("focus-music.png")
    for title in ["海风波萨","晴空微风","梦境","慢思考","轻快午后","夜梦"]:
        press(**row(title))
        wait_for_music(True)
        assert locate(**row(title)).get("selected") == "true"
    press(**row("前奏曲"))
    wait_for_music(True)
    assert locate(**row("前奏曲")).get("selected") == "true"
    press(text="收起")
    press(text="快记")
    press(**row("快记标题"))
    device("input", "text", "CallBack")
    dismiss_keyboard()
    device("input", "keyevent", "KEYCODE_BACK")
    press(text="快记")
    assert locate(**row("快记标题")).get("text") == "CallBack"
    press(text="接着做")
    locate(text="暂停")
    wait_for_music(True)
    xml = command("exec-out", "run-as", PACKAGE, "cat", "shared_prefs/tasks.xml")
    active = sorted((t for t in (json.loads(x.text) for x in ElementTree.fromstring(xml).findall("string"))
                     if not t.get("done")), key=lambda t: t["sortOrder"])
    assert active[1]["title"] == "CallBack" and active[1]["leads"] == [] and not active[1]["hasDeadline"]
    assert active[0]["title"] == "深度阅读与批注整理"
    print("UX_CHECK capture=restored next=second timer=running music=playing", flush=True)
    press(text="暂停")
    wait_for_music(False)
    press(text="继续")
    wait_for_music(True)
    press(**row("专注音乐 · 前奏曲"))
    settings = ElementTree.fromstring(command("exec-out", "run-as", PACKAGE, "cat", "shared_prefs/settings.xml"))
    volume = next(int(x.get("value")) for x in settings.findall("int") if x.get("name") == "focusVolume")
    assert 47 <= volume <= 53, volume
    locate(text=f"音量  {volume}%")
    press(**row("关闭音乐"))
    wait_for_music(False)
    assert locate(**row("前奏曲")).get("selected") == "false"
    press(**row("展开环境音"))
    press(**row("雨声 · 清润"))
    press(**row("圆舞曲"))
    wait_for_music(True)
    if find(screen(), text="收起") is None:
        device("input", "swipe", 500, 1780, 500, 840, 340)
    press(text="收起")
    press(text="结束")
    press(text="放弃当前计时")
    press(**row("底部导航 今日"))
    locate(**row("新建待办"))
    wait_for_music(False)
    print("FOCUS_MUSIC recordings=8 pause_resume=ok stop=ok switch=ok exit=ok", flush=True)


def test_experience():
    press(text="对照/我的")
    press(text="我的")
    for theme in ("宣纸松烟", "暖阳亚麻", "静夜炭松", "流光白昼"):
        press(**row("主题 " + theme))
        assert locate(**row("主题 " + theme)).get("selected") == "true"
        locate(text=theme)
        if theme == "静夜炭松":
            screenshot("profile-night.png")
    screenshot("profile.png")
    press(text="纸本")
    locate(text="素雅极简纸本")
    assert find(screen(), text="调色台 ›") is None
    print("UX_CHECK settings=ok", flush=True)

    press(**row("打开专注曲库"))
    for name in ("海风波萨", "梦境"):
        press(**row("试听 " + name))
        wait_for_music(True)
        assert locate(**row("试听 " + name)).get("selected") == "true"
        assert prefs("settings").find("string[@name='ambientSound']").text == "waltz"
    screenshot("music-library.png")
    press(text="设为默认")
    wait_for_music(False)
    press(**row("打开专注曲库"))
    assert locate(**row("试听 梦境")).get("selected") == "true"
    setting = prefs("settings").find("string[@name='ambientSound']").text
    assert setting == "dream_culture", setting
    device("input", "keyevent", "KEYCODE_BACK")
    locate(**row("打开专注曲库"))
    print("MUSIC_LIBRARY_OK preview switch explicit_save", flush=True)

    press(text="复盘")
    press(text="手记")
    press(text="＋ 写手记")
    press(**row("手记正文"))
    paragraph = "LongFormJournal2026" * 22
    device("input", "keyevent", "KEYCODE_SPACE", "KEYCODE_SPACE")
    for offset in range(0, len(paragraph), 48):
        device("input", "text", paragraph[offset:offset + 48])
    device("input", "keyevent", "KEYCODE_ENTER")
    device("input", "text", "LastLine")
    device("input", "keyevent", "KEYCODE_ENTER")
    dismiss_keyboard()
    story = "  " + paragraph + "\nLastLine\n"
    locate(text="本地草稿")
    assert locate(**row("手记正文")).get("text") == story
    screenshot("long-journal.png")
    press(text="段落")
    press(**row("搜索段落内容"))
    device("input", "text", "last")
    dismiss_keyboard()
    assert find(screen(), **row("跳到第 1 段")) is None
    press(**row("跳到第 2 段"))
    assert locate(**row("手记正文")).get("focused") == "true"
    device("input", "text", "Z")
    dismiss_keyboard()
    story = story.replace("LastLine", "ZLastLine")
    assert locate(**row("手记正文")).get("text") == story
    print("OUTLINE_OK jump=second search=casefold indent=2", flush=True)
    press(text="‹ 返回")
    locate(text="继续草稿")
    device("am", "force-stop", PACKAGE)
    device("am", "start", "-W", "-n", PACKAGE + "/cn.grow.personal.Main")
    press(text="复盘")
    press(text="手记")
    press(text="继续草稿")
    locate(text="已恢复草稿")
    assert locate(**row("手记正文")).get("text") == story
    press(text="日期 · 主题 · 照片")
    press(text="#阅读")
    press(text="返回正文")
    press(text="保存手记")
    locate(text="＋ 写手记")
    entries = ElementTree.fromstring(command("exec-out", "run-as", PACKAGE, "cat", "shared_prefs/experiences.xml"))
    assert any(json.loads(entry.text).get("body") == story and
               json.loads(entry.text).get("topic") == "阅读" for entry in entries.findall("string"))
    press(text="静读")
    locate(text=story)
    locate(**row("阅读进度"))
    screenshot("reader.png")
    press(**row("放大正文字号"))
    press(**row("缩小正文字号"))
    press(text="‹ 返回")
    press(text="展开全文")
    locate(text=story)
    if find(screen(), text="收起正文") is None:
        device("input", "swipe", "520", "1680", "520", "890", "380")
    locate(text="收起正文")
    press(text="收起正文")
    locate(text="展开全文")
    if find(screen(), text="月历") is None:
        device("input", "swipe", "520", "600", "520", "1850", "280")
    locate(text="展开全文")
    press(text="月历")
    locate(text="一")
    press(text="月历")
    press(text="搜索")
    press(**row("搜索内容"))
    device("input", "text", "LastLine")
    dismiss_keyboard()
    press(text="查找")
    locate(text="…ZLastLine")
    locate(text="展开全文")
    press(text="清除筛选")
    press(text="专注记录")
    assert locate(text="专注记录").get("selected") == "true"
    assert find(screen(), **row("随手记")) is None
    press(text="手记本")
    locate(**row("随手记"))
    screenshot("journal-feed.png")
    print("UX_CHECK draft=restart_ok journal=multiline_ok expand=ok search=ok calendar=ok", flush=True)

    press(text="对照/我的")
    press(text="待办集")
    press(text="＋ 新建待办集")
    press(**{"class": "android.widget.EditText"})
    device("input", "text", "ReadingPlan")
    dismiss_keyboard()
    press(text="确定创建")
    press(text="选择已有任务")
    press(text="LegacyReading")
    press(text="保存归类")
    locate(**row("完成进度 0/1"))
    press(text="＋ 新建任务")
    press(**{"class": "android.widget.EditText"})
    device("input", "text", "ExtraChapter")
    dismiss_keyboard()
    press(**row("更多设置"))
    press(**row("子步骤内容"))
    device("input", "text", "Outline")
    device("input", "keyevent", "KEYCODE_ENTER")
    device("input", "text", "Write")
    dismiss_keyboard()
    press(text="创建待办")
    choose_view("重点", "清单")
    press(**row("完成步骤 Outline"))
    locate(**row("完成步骤 Write"))
    press(**row("撤回步骤 Outline"))
    locate(**row("完成步骤 Outline"))
    press(**row("全部步骤 ExtraChapter"))
    press(**row("第2步 Write 未完成"))
    locate(text="子步骤清单 · 1/2")
    press(text="收起")
    locate(**row("完成步骤 Outline"))
    choose_view("清单", "重点")
    press(**row("全部步骤 ExtraChapter"))
    locate(**row("第1步 Outline 未完成"))
    press(**row("第2步 Write 已完成"))
    locate(text="子步骤清单 · 0/2")
    device("input", "keyevent", "KEYCODE_BACK")
    print("CHECKLIST_OK out_of_order=ok reopen=ok")
    press(**row("完成步骤 Outline"))
    locate(**row("完成步骤 Write"))
    press(**row("撤回步骤 Outline"))
    locate(**row("完成步骤 Outline"))
    press(**row("标记完成 ExtraChapter"))
    locate(text="撤销")
    undo = locate(text="撤销")
    nav = locate(text="对照/我的")
    assert int(re.findall(r"\d+", undo.get("bounds"))[3]) < int(re.findall(r"\d+", nav.get("bounds"))[1])
    screenshot("achievement.png")
    press(text="撤销")
    press(**row("标记完成 ExtraChapter"))
    press(text="对照/我的")
    press(text="待办集")
    locate(**row("完成进度 1/2"))
    screenshot("sets.png")

    def task_snapshot():
        xml = command("exec-out", "run-as", PACKAGE, "cat", "shared_prefs/tasks.xml")
        return {item.get("name"): json.loads(item.text) for item in ElementTree.fromstring(xml).findall("string")}

    expected = task_snapshot()
    members = [t for t in expected.values() if t["title"] in ("LegacyReading", "ExtraChapter")]
    assert len(members) == 2 and members[0]["setId"] and members[0]["setId"] == members[1]["setId"]
    for member in members:
        member["setId"] = ""
    press(**row("管理待办集 ReadingPlan"))
    press(text="删除待办集")
    locate(text="保留所有任务、专注记录和提醒，删除这个待办集？")
    press(text="删除待办集")
    locate(text="＋ 新建待办集")
    assert find(screen(), **row("管理待办集 ReadingPlan")) is None
    assert task_snapshot() == expected, "Deleting a set must only detach its members"
    press(text="复盘")
    press(text="手记")
    press(text="今日回望")
    press(**row("回顾任务 ExtraChapter"))
    locate(text="完成了「ExtraChapter」")
    dismiss_keyboard()
    press(text="‹ 返回")
    print("UX_CHECK membership=ok create_in_set=ok complete_undo=ok review=ok", flush=True)

    press(**row("底部导航 专注"))
    press(text="自由专注")
    press(text="结束")
    press(text="提前完成计时（记入本次专注）")
    locate(text="写心得")
    saved, = [json.loads(x.text) for x in prefs("focus_sessions").findall("string")
              if json.loads(x.text).get("taskId") == "quick_focus"]
    assert 0 < saved["durationSec"] < 60, saved
    press(text="结束")
    press(**row("底部导航 今日"))
    press(**row("底部导航 专注"))
    locate(text="专注概览")
    press(text="复盘")
    locate(text="专注 × 用机")
    assert locate(**row("后一天")).get("enabled") == "false"
    press(**row("前一天"))
    selected = next(n.get("content-desc").split()[-1] for n in screen().iter("node")
                    if n.get("content-desc", "").startswith("复盘日期 "))
    press(text="用机")
    locate(text="记录用机  ·  " + selected)
    press(text="手记")
    locate(text="当日回望")
    press(text="时间轴")
    locate(**row("复盘日期 " + selected))
    press(**row("后一天"))
    locate(text="AI 日结  ·  独立保存")
    screenshot("review-timeline.png")
    press(text="统计")
    for label in ("近 7 天", "近 30 天", "今天"):
        press(text=label)
        assert locate(text=label).get("selected") == "true"
    chart = locate(**row("专注时段图"))
    x, y, r, b = map(int, re.findall(r"-?\d+", chart.get("bounds")))
    device("input", "swipe", (x + r)//2, (y + b)//2, x + (r-x)*91//100, (y+b)//2, 360)
    assert any("21:00–24:00 · 专注 " in n.get("text", "") for n in screen().iter("node"))
    screenshot("statistics.png")
    press(**row("查看专注明细"))
    locate(text="专注明细")
    assert any(f'{saved["durationSec"]} 秒' in n.get("text", "") for n in screen().iter("node"))
    press(text="关闭")
    press(text="今日")
    locate(**row("快捷菜单"))
    print("UX_CHECK focus_complete=ok stats_ranges=ok drilldown=ok", flush=True)


def install_fresh(apk):
    if device("getprop", "ro.kernel.qemu") != "1" or device("getprop", "ro.build.version.sdk") != "34":
        raise RuntimeError("Use a disposable API 34 emulator for this test")
    if device("pm", "list", "packages", PACKAGE).splitlines().count("package:" + PACKAGE):
        raise RuntimeError("Start with a fresh emulator so existing tasks remain untouched")
    command("install", "-t", apk)
    device("pm", "grant", PACKAGE, "android.permission.POST_NOTIFICATIONS")
    device("cmd", "appops", "set", PACKAGE, "SCHEDULE_EXACT_ALARM", "allow")
    device("wm", "size", "1080x2400")
    device("wm", "density", "340")
    device("input", "keyevent", "KEYCODE_WAKEUP")
    device("wm", "dismiss-keyguard")


def switch_density(dpi):
    # SwiftShader can lose the emulator when replacing live app surfaces.
    device("am", "force-stop", PACKAGE)
    device("wm", "density", dpi)
    device("am", "start", "-W", "-n", PACKAGE + "/cn.grow.personal.Main")
    locate(**row("新建待办"))
    assert f"Override density: {dpi}" in device("wm", "density")


def test_form(apk):
    install_fresh(apk)
    device("am", "start", "-W", "-n", PACKAGE + "/cn.grow.personal.Main")

    if Path("legacy.apk").is_file():
        subprocess.run([sys.executable, str(Path(__file__).with_name("test-android-csv.py")), "--migration"], check=True)
        device("am", "force-stop", PACKAGE)
        device("am", "start", "-W", "-n", PACKAGE + "/cn.grow.personal.Main")
    first_task = "深度阅读与批注整理"
    second_task = "安静伸展与十分钟深呼吸"
    # The runner normally disables animation. Slow one real transition down
    # for screenshots, then restore the device before the rest of the suite.
    setting = ("global", "animator_duration_scale")
    scale = device("settings", "get", *setting)
    try:
        device("settings", "put", *setting, "5")
        time.sleep(0.5)
        press(**row("设为首项 " + second_task))
        sun = bytes.fromhex("ffbb78ff")
        early = command("exec-out", "screencap").count(sun)
        screenshot("sunrise-early.png")
        time.sleep(3.4)
        late = command("exec-out", "screencap").count(sun)
        screenshot("sunrise-late.png")
        print(f"SUNRISE_PROBE visible amber pixels {early} -> {late}", flush=True)
    finally:
        if scale == "null":
            device("settings", "delete", *setting)
        else:
            device("settings", "put", *setting, scale)
    locate(**row("设为首项 " + first_task))
    press(**row("设为首项 " + first_task))
    locate(**row("任务操作 " + first_task))
    priority = screen()
    assert find(priority, **row("当前重点视图")) is not None
    assert find(priority, **row("切换到清单视图")) is None and find(priority, text="自由专注") is None
    assert find(priority, **row("首页快记")) is not None and find(priority, **row("查看今日用机")) is not None
    assert not any(n.get("text") in ("有效 —", "刷屏 —") for n in priority.iter("node"))
    screenshot("todo-priority.png")
    def task_values():
        return {x.get("name"): json.loads(x.text) for x in prefs("tasks").findall("string")}
    baseline = task_values()
    press(text="排计划")
    press(**row("安排今天 " + first_task))
    press(**row("安排明天 " + second_task))
    press(text="取消")
    assert task_values() == baseline
    press(text="排计划")
    press(**row("安排今天 " + first_task))
    press(text="保存计划")
    assert locate(**row("今天的计划")).get("selected") == "true"
    locate(**row("标记完成 " + first_task))
    assert find(screen(), **row("标记完成 " + second_task)) is None
    changed = task_values()
    assert len(changed) == len(baseline)
    for key, item in changed.items():
        if item.get("title") == first_task:
            assert item.pop("plannedDate") == device("date", "+%F")
        assert item == baseline[key]
    changed_with_date = task_values()
    press(text="排计划")
    press(**row("安排明天 " + first_task))
    press(**row("只看明天计划"))
    assert find(screen(), **row("安排今天 " + second_task)) is None
    press(text="保存计划")
    locate(**row("任务操作 " + first_task))
    moved = task_values()
    tomorrow = (datetime.date.fromisoformat(device("date", "+%F")) + datetime.timedelta(days=1)).isoformat()
    for key, item in moved.items():
        if item.get("title") == first_task:
            assert item.pop("plannedDate") == tomorrow
        assert item == baseline[key]
    press(text="排计划")
    press(**row("安排今天 " + first_task))
    press(text="保存计划")
    locate(**row("今天的计划"))
    assert task_values() == changed_with_date
    print("TWO_DAY_OK filter=ok restore=ok deadlines=unchanged", flush=True)
    press(**row("全部待办"))
    choose_view("重点", "清单")
    locate(**row("开始专注 " + second_task))
    def grip(title):
        node = locate(**row("拖动排序 " + title))
        x, y, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds")))
        return (x + right) // 2, (y + bottom) // 2
    for source, target in [(second_task, first_task), (first_task, second_task)]:
        device("input", "swipe", *grip(source), *grip(target), 420)
        assert grip(source)[1] < grip(target)[1]
        live = {item["title"]: item for item in task_values().values()}
        assert live[source]["sortOrder"] < live[target]["sortOrder"]
    assert task_values() == changed_with_date
    print("DRAG_OK order=roundtrip alarms=unchanged", flush=True)
    choose_view("清单", "重点")
    locate(**row("设为首项 " + second_task))
    assert task_values() == changed_with_date
    print("PLAN_CHECK cancel=clean date=local alarms=unchanged", flush=True)
    switch_density(520)
    def button_bounds(node):
        return list(map(int, re.findall(r"-?\d+", node.get("bounds"))))
    reminder_bounds = button_bounds(locate(text="提醒"))
    plan_bounds = button_bounds(locate(text="排计划"))
    assert reminder_bounds[2] <= plan_bounds[0] and reminder_bounds[2] - reminder_bounds[0] >= 40 * 520 / 160
    start_rect = button_bounds(locate(**row("开始专注 " + first_task)))
    done_rect = button_bounds(locate(**row("标记完成 " + first_task)))
    note_rect = button_bounds(locate(**row("记录进展 " + first_task)))
    assert start_rect[2] <= note_rect[0] and note_rect[2] <= done_rect[0]
    for rect in (start_rect, note_rect, done_rect):
        assert rect[3] - rect[1] >= 48 * 520 // 160 and rect[3] < 2400 - 80 * 520 // 160, rect
    screenshot("compact-actions.png")
    test_music()
    switch_density(340)
    if Path("legacy.apk").is_file():
        test_experience()
    title = "Reading-" + uuid.uuid4().hex[:6]
    press(**row("新建待办"))
    locate(text="新建待办 / 习惯")
    initial = screen()
    assert find(initial, **row("结束时间")) is None and find(initial, **row("提前提醒")) is None
    assert find(initial, text="子步骤清单（每行一条，可选）") is None
    press(**{"class": "android.widget.EditText"})
    device("input", "text", title)
    dismiss_keyboard()
    press(**row("更多设置"))
    locate(text="子步骤清单（每行一条，可选）")
    press(**row("更多设置"))
    assert find(screen(), text="子步骤清单（每行一条，可选）") is None

    press(**row("定时提醒"))
    # A deliberately selected long lead stays editable after shortening the deadline.
    press(**row("提前提醒"))
    press(text="30 分钟")
    press(text="确定")
    press(**row("结束时间"))
    press(text="+5分钟")
    press(**row("提前提醒"))
    assert locate(text="30 分钟").get("checked") == "true"
    press(text="30 分钟")
    assert find(screen(), text="30 分钟") is None
    press(text="取消")
    assert "30 分钟" in locate(**row("提前提醒")).get("text", "")
    press(text="取消")

    press(**row("新建待办"))
    press(**{"class": "android.widget.EditText"})
    device("input", "text", title)
    dismiss_keyboard()
    press(**row("定时提醒"))
    press(**row("结束时间"))
    before = int(device("date", "+%s"))
    press(text="+5分钟")
    after = int(device("date", "+%s"))
    first = locate(**row("提前提醒")).get("text", "")
    assert "1 分钟" in first and "10 分钟" not in first and "已错过" not in first, first
    screenshot("task-form.png")

    press(**row("提前提醒"))
    assert locate(text="1 分钟").get("checked") == "true"
    available = screen()
    assert find(available, text="3 分钟") is not None
    for label in ("10 分钟", "30 分钟", "1 小时", "1 天", "已错过"):
        assert find(available, text=label) is None, label
    press(**{"class": "android.widget.EditText"})
    device("input", "text", "2")
    dismiss_keyboard()
    press(text="添加")
    assert locate(text="2 分钟").get("checked") == "true"
    screenshot("reminder-picker.png")
    press(text="确定")
    accepted = locate(**row("提前提醒")).get("text", "")
    assert "2 分钟" in accepted and "1 分钟" in accepted, accepted

    press(**row("提前提醒"))
    press(text="1 分钟")
    assert locate(text="1 分钟").get("checked") == "false"
    press(text="取消")
    assert locate(**row("提前提醒")).get("text", "") == accepted
    press(text="创建待办")
    locate(**row("新建待办"))

    raw = command("exec-out", "run-as", PACKAGE, "cat", "shared_prefs/tasks.xml")
    records = [json.loads(element.text) for element in ElementTree.fromstring(raw).findall("string")]
    matches = [record for record in records if record.get("title") == title]
    assert len(matches) == 1, matches
    task = matches[0]
    assert task["hasDeadline"] is True and sorted(task["leads"]) == [1, 2], task
    lower = (before // 60 + 5) * 60000
    upper = (after // 60 + 5) * 60000
    assert lower <= task["end"] <= upper and task["end"] % 60000 == 0, (lower, task["end"], upper)
    result = closed_app_delivery(task)
    (ARTIFACTS / "delivery.json").write_text(json.dumps(result) + "\n", encoding="utf-8")
    print("FORM_DELIVERY " + json.dumps(result), flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    ARTIFACTS.mkdir(exist_ok=True)
    try:
        test_form(parser.parse_args().apk)
    except Exception:
        try:
            screenshot("failure.png")
            failure = screen()
            (ARTIFACTS / "failure-ui.xml").write_bytes(ElementTree.tostring(failure, encoding="utf-8"))
            print("VISIBLE_CONTROLS", [(n.get("text", "")[:40], n.get("content-desc")) for n in failure.iter("node") if n.get("text") or n.get("content-desc")][:40])
        except (subprocess.SubprocessError, ElementTree.ParseError, AssertionError):
            pass
        raise
