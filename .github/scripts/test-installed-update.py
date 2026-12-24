"""Exercise the stable updater against the live public release on a disposable CI emulator."""
import hashlib
import json
import re
import runpy
import time
from pathlib import Path

ui = runpy.run_path("grow-personal/scripts/test-android-form.py")
command, device, screen, press, locate, find = (ui[k] for k in ("command", "device", "screen", "press", "locate", "find"))
old = "cn.grow.personal"
new = "cn.grow.personal.focus.stable"
meta = json.loads(Path("version.json").read_text())
expected = Path("grow-android.apk").read_bytes()
assert device("getprop", "ro.kernel.qemu") == "1" and device("getprop", "ro.build.version.sdk") == "34"
assert not device("pm", "list", "packages", old)
assert meta["packageId"] == new
command("install", "-t", "previous.apk")
assert device("pm", "list", "packages", old) == "package:" + new
device("pm", "grant", new, "android.permission.POST_NOTIFICATIONS")
device("cmd", "appops", "set", new, "REQUEST_INSTALL_PACKAGES", "allow")
device("wm", "size", "1080x2400")
device("wm", "density", "340")
device("input", "keyevent", "KEYCODE_WAKEUP")
device("wm", "dismiss-keyguard")
device("am", "start", "-W", "-n", new + "/cn.grow.personal.Main")
press(text="对照/我的")
press(text="我的")
for _ in range(15):
    tree = screen()
    floor = max(int(re.findall(r"\d+", n.get("bounds"))[1])
                for n in tree.iter("node") if n.get("text") == "对照/我的") - 120
    node = find(tree, text="检查更新")
    print("UPDATE_ROW", floor, node.get("bounds") if node is not None else "-", flush=True)
    if node is not None:
        left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
        if 80 <= top and bottom < floor:
            device("input", "tap", (left + right) // 2, (top + bottom) // 2)
            break
    device("input", "swipe", 600, floor - 100, 600, floor - 660, 500)
else:
    raise AssertionError([n.get("text") for n in tree.iter("node") if n.get("text")])
locate(text="应用内更新")
title = "下载并安装 v" + meta["versionName"]
for _ in range(20):
    tree = screen()
    if find(tree, text=title) is not None:
        break
    if find(tree, text="重新检查更新") is not None:
        raise AssertionError([n.get("text") for n in tree.iter("node") if n.get("text")])
press(text=title)
print("DISCOVERED", title, flush=True)
deadline = time.monotonic() + 90
while time.monotonic() < deadline:
    tree = screen()
    labels = [n.get("text") for n in tree.iter("node") if n.get("text")]
    if any("packageinstaller" in n.get("package", "") for n in tree.iter("node")):
        install = next((label for label in labels if label.lower() in ("install", "安装", "update", "更新")), None)
        if install:
            break
    if any("下载失败" in label for label in labels):
        raise AssertionError(labels)
    time.sleep(0.5)
else:
    raise AssertionError(labels)
press(text=install)
for _ in range(40):
    if "versionCode=" + str(meta["versionCode"]) + " " in device("dumpsys", "package", new):
        break
    time.sleep(1)
else:
    raise AssertionError("Stable package was not upgraded")
assert device("pm", "list", "packages", old).splitlines() == ["package:" + new]
apk_path = device("pm", "path", new).splitlines()[0].split(":", 1)[1]
assert re.fullmatch(r"/data/app/[\w./~=+-]+/base\.apk", apk_path)
actual = command("exec-out", "cat", apk_path)
assert actual == expected, (len(actual), len(expected))
print("UPDATE_INSTALLED in_place=ok sha256=" + hashlib.sha256(actual).hexdigest(), flush=True)


# Probe the installed release, including the system's reduced-motion path.
# The previous focus can still be on screen for the first frame after a tap.
def sun_pixels():
    return command("exec-out", "screencap").count(bytes.fromhex("ffbb78ff"))


def check_focus_motion(scale, next_task, old_task):
    device("am", "force-stop", new)
    device("settings", "put", "global", "animator_duration_scale", scale)
    device("am", "start", "-W", "-n", new + "/cn.grow.personal.Main")
    pin = "设为首项 "
    locate(**ui["row"](pin + next_task))
    time.sleep(0.7 * scale)
    start = sun_pixels()
    press(**ui["row"](pin + next_task))
    samples = []
    until = time.monotonic() + max(1.2, 0.8 * scale)
    while time.monotonic() < until:
        samples.append(sun_pixels())
        time.sleep(0.08)
    locate(**ui["row"](pin + old_task))
    end = sun_pixels()
    print(f"FOCUS_FRAMES scale={scale} start={start} samples={samples} end={end}", flush=True)
    assert start > 500 and 0.9 * start < end < 1.1 * start
    if scale:
        assert min(samples) < end * 0.5 and any(end * 0.5 <= n < end * 0.9 for n in samples)
    else:
        assert min(samples) > end * 0.9


if meta["versionCode"] >= 28:
    first, second = "深度阅读与批注整理", "安静伸展与十分钟深呼吸"
    device("pm", "grant", new, "android.permission.POST_NOTIFICATIONS")
    try:
        check_focus_motion(6, second, first)
        check_focus_motion(0, first, second)
    finally:
        device("settings", "put", "global", "animator_duration_scale", "0")
    print("FOCUS_MOTION_OK sunrise=animated reduced_motion=static")
