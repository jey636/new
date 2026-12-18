"""Exercise actual APK parsing on a disposable emulator. Fixtures never leave the test job."""
from pathlib import Path
import re
import os
import shutil
import subprocess
import sys
import time

root = Path("grow-personal/android")
legacy = "cn.grow.personal.focus"
pkg = legacy + ".stable"
probe = """
        if (getIntent().getBooleanExtra("verifyFixtures", false)) {
            try {
                String date = Store.shiftDate(Store.todayDate(), 30);
                String nextDay = Store.shiftDate(date, 1);
                if (Store.addDailyPlanWindow(this, date, 1435, 7, "short", "", "", "task")
                        || Store.dailyPlansDb(this).contains(date) || Store.dailyPlansDb(this).contains(nextDay))
                    throw new AssertionError("Partial overnight plan");
                if (!Store.addDailyPlanWindow(this, date, 1435, 10, "Read", "", "", "task"))
                    throw new AssertionError("Overnight plan not saved");
                long end = ScheduleConflict.dayTimeMs(nextDay, 5);
                JSONObject task = new JSONObject().put("id", "task").put("focusMins", 10)
                    .put("title", "Read").put("end", end).put("hasDeadline", true);
                Alarms.db(this).edit().putString("task", task.toString()).commit();
                if (ScheduleConflict.checkExistingTask(this, task).hasConflicts())
                    throw new AssertionError("Overnight self conflict");
                if (Store.loadDailyPlan(this, date).getJSONArray("blocks").getJSONObject(0).getInt("endMin") != 1440
                        || Store.loadDailyPlan(this, nextDay).getJSONArray("blocks").getJSONObject(0).getInt("endMin") != 5)
                    throw new AssertionError("Incorrect midnight boundary");
                for (int offset = 0; offset < 7; offset++) {
                    if (!Store.addDailyPlanBlock(this, Store.shiftDate(date, offset), 450, 1380, "Busy", "", "", ""))
                        throw new AssertionError("Failed to create full week");
                }
                long search = ScheduleConflict.dayTimeMs(date, 450);
                if (ScheduleConflict.findNextFreeSlot(this, search, 30, null, null) != -1L)
                    throw new AssertionError("Offered a busy slot");
                String photo = "snapshot.jpg";
                java.io.File file = new java.io.File(Store.attDir(this), photo);
                try (java.io.FileOutputStream out = new java.io.FileOutputStream(file)) { out.write(42); }
                JSONObject doc = new JSONObject().put("photoData", new JSONObject().put(photo, "YWJj"))
                    .put("experiences", new JSONArray().put(new JSONObject().put("id", "note").put("body", "Photo test")
                        .put("photos", new JSONArray().put(photo).put("omitted.jpg"))));
                Store.BackupPlan staged = Store.inspectBackupJson(this, doc.toString());
                JSONArray photos = staged.newExps.get(0).getJSONArray("photos");
                if (photos.length() != 1 || photo.equals(photos.getString(0))) throw new AssertionError("Photo collision");
                Store.commitBackupImport(this, staged);
                if (Store.readFileBytes(file, 3)[0] != 42 || !java.util.Arrays.equals(
                        Store.readFileBytes(new java.io.File(Store.attDir(this), photos.getString(0)), 3), new byte[]{97,98,99}))
                    throw new AssertionError("Attachment data changed");
                android.util.Log.i("GrowUpgrade", "PLANNING_STRESS_OK midnight=split fullweek=blocked photo=distinct");
            } catch (Exception ex) { throw new AssertionError(ex); }
            for (String name : new String[]{"same", "different", "legacy", "preview", "debug", "next", "badsize", "badversion"}) {
                java.io.File file = new java.io.File(getFilesDir(), name + ".apk");
                Updater.ReleaseInfo expected = new Updater.ReleaseInfo();
                expected.apkSize = file.length() + ("badsize".equals(name) ? 1 : 0);
                expected.versionName = "legacy".equals(name) ? "1.3.0" : "matrix";
                expected.versionCode = "legacy".equals(name) ? 14 : "same".equals(name) ? 12 : "badversion".equals(name) ? 17 : 15;
                try {
                    Updater.verifyUpgrade(this, file, expected);
                    android.util.Log.i("GrowUpgrade", name + "=accepted");
                } catch (Exception error) {
                    android.util.Log.i("GrowUpgrade", name + "=" + error.getMessage());
                }
            }
        }
"""


def build():
    gradle = root / "build.gradle"
    main = root / "src/main/java/cn/grow/personal/Main.java"
    original = gradle.read_text()
    java = main.read_text()
    tools = Path(os.environ["ANDROID_HOME"]) / "build-tools/35.0.0"
    def sign(key, output):
        if not Path(key).exists():
            subprocess.run(["keytool", "-genkeypair", "-alias", "fixture", "-keyalg", "RSA", "-keystore", key,
                            "-dname", "CN=Disposable Test", "-storepass", "fixture", "-validity", "30"], check=True)
        apk, = (root / "build/outputs/apk/release").glob("*-unsigned.apk")
        subprocess.run([tools / "apksigner", "sign", "--ks", key, "--ks-pass", "pass:fixture",
                        "--out", output, apk], check=True)
    try:
        for code, label in [(15, "next"), (12, "same")]:
            if code == 12:
                assert java.count("super.onCreate(savedInstanceState);") == 1
                main.write_text(java.replace("super.onCreate(savedInstanceState);", "super.onCreate(savedInstanceState);" + probe))
            gradle.write_text(re.sub(r"versionCode \d+; versionName '[^']+'", f"versionCode {code}; versionName 'matrix'", original))
            # Only the installed probe permits run-as. Both update candidates are normal releases.
            if code == 12:
                gradle.write_text(gradle.read_text().replace("debuggable false", "debuggable true"))
            targets = ["assembleRelease"] + (["assemblePreview"] if code == 15 else [])
            subprocess.run(["gradle", "--no-daemon", *targets], cwd=root, check=True)
            out = root / "build/outputs/apk"
            sign("first.p12", label + ".apk")
            if code == 15:
                shutil.copyfile(next((out / "preview").glob("*.apk")), "preview.apk")
                sign("second.p12", "different.apk")
                gradle.write_text(gradle.read_text().replace("debuggable false", "debuggable true"))
                subprocess.run(["gradle", "assembleRelease"], cwd=root, check=True)
                sign("first.p12", "debug.apk")
    finally:
        gradle.write_text(original)
        main.write_text(java)


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=60).decode().strip()


def test():
    assert adb("shell", "getprop", "ro.kernel.qemu") == "1"
    assert not adb("shell", "pm", "list", "packages", pkg)
    for apk in ("same.apk", "preview.apk"):
        adb("install", "-t", apk)
    adb("shell", "run-as", pkg, "mkdir", "-p", "files")
    for dest, src in {"same":"same", "preview":"preview", "next":"next", "different":"different", "legacy":"grow-android", "debug":"debug",
                      "badsize":"next", "badversion":"next"}.items():
        with open(src + ".apk", "rb") as f:
            subprocess.run(["adb", "shell", "-T", "run-as", pkg, "sh", "-c", "'cat > files/" + dest + ".apk'"],
                           stdin=f, check=True, timeout=60)
    adb("logcat", "-c")
    adb("shell", "am", "start", "-W", "-n", pkg + "/cn.grow.personal.Main", "--ez", "verifyFixtures", "true")
    for _ in range(20):
        result = adb("logcat", "-d", "-s", "GrowUpgrade:I", "AndroidRuntime:E")
        if "badversion=" in result or "FATAL EXCEPTION" in result:
            break
        time.sleep(0.5)
    print(result, flush=True)
    for check in ("PLANNING_STRESS_OK", "same=安装包版本不符", "preview=安装包与当前应用不同", "different=签名不同", "legacy=安装包与当前应用不同", "debug=不能安装调试版本", "next=accepted",
                  "badsize=文件大小不符", "badversion=安装包版本不符"):
        assert check in result, check
    adb("install", "-r", "-t", "next.apk")
    assert "versionCode=15 " in adb("shell", "dumpsys", "package", pkg)
    # The upgraded build must block run-as. Verify the original private file as
    # the disposable emulator owner, without weakening the release manifest.
    assert subprocess.run(["adb", "shell", "run-as", pkg, "id"], timeout=10).returncode != 0
    adb("root")
    adb("wait-for-device")
    assert adb("shell", "id", "-u") == "0"
    assert "same.apk" in adb("shell", "ls", "/data/user/0/" + pkg + "/files")
    assert "package:" + legacy + ".studio15" in adb("shell", "pm", "list", "packages", legacy).splitlines()
    print("UPGRADE_MATRIX_OK different_signer=rejected non_newer=rejected same_signer=installed data=retained preview=retained")


if __name__ == "__main__":
    {"build": build, "test": test}[sys.argv[1]]()
