"""Exercise the shipped legacy updater against the live public release on a disposable CI emulator."""
import hashlib, subprocess
import json
import re
import runpy
import time
from pathlib import Path

ui = runpy.run_path("grow-personal/scripts/test-android-form.py")
command, device, screen, press, locate, find = (ui[k] for k in ("command", "device", "screen", "press", "locate", "find"))
old = "cn.grow.personal"
new = "cn.grow.personal.focus"
meta = json.loads(Path("version.json").read_text())
expected = Path("grow-android.apk").read_bytes()
assert device("getprop", "ro.kernel.qemu") == "1" and device("getprop", "ro.build.version.sdk") == "34"
assert not device("pm", "list", "packages", old)
command("install","-t","before.apk")
failure=subprocess.run(["adb","install","-r","-t","grow-android.apk"],text=True,capture_output=True)
print("PREVIOUS", failure.returncode, failure.stderr, failure.stdout,flush=True)
assert failure.returncode and "UPDATE_INCOMPATIBLE" in failure.stderr+failure.stdout
command("uninstall",new)
command("install","-t","grow-android.apk")
command("install","-t","legacy.apk")
command("install","-t","preview.apk")
device("run-as",new,"touch","user-marker")
command("install","-r","-t","grow-android.apk")
assert "user-marker" in device("run-as",new,"ls")
print("COEXIST_OK",device("pm","list","packages",old),flush=True)
device("pm", "grant", new, "android.permission.POST_NOTIFICATIONS")
device("cmd", "appops", "set", new, "REQUEST_INSTALL_PACKAGES", "allow")
device("wm", "size", "1080x2400")
device("wm", "density", "340")
device("input", "keyevent", "KEYCODE_WAKEUP")
device("wm", "dismiss-keyguard")
device("am", "start", "-W", "-n", new + "/cn.grow.personal.Main")
press(text="我的")
for _ in range(6):
    tree = screen()
    node = find(tree, text="检查更新")
    if node is not None and int(re.findall(r"\d+", node.get("bounds"))[1]) < 2020:
        break
    device("input", "swipe", 690, 1910, 690, 970, 400)
press(text="检查更新")
locate(text="应用内更新")
title = "重新下载并安装 v" + meta["versionName"]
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
actual = command("exec-out", "run-as", new, "cat", "cache/updates/grow-android.apk")
assert actual == expected, (len(actual), len(expected))
print("DOWNLOAD_VERIFIED", hashlib.sha256(actual).hexdigest(), flush=True)
press(text=install)
time.sleep(8)
packages = device("pm","list","packages",old).splitlines()
assert {"package:"+old,"package:"+new,"package:"+new+".flowdesk"} <= set(packages)
assert "user-marker" in device("run-as",new,"ls")
print("SYSTEM_CONFIRMATION",install,flush=True)
print([n.get("text") for n in screen().iter("node") if n.get("text")][:12])