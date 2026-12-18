"""Exercise actual APK parsing on a disposable emulator. Fixtures never leave the test job."""
from pathlib import Path
import re
import shutil
import subprocess
import sys
import time

root = Path("grow-personal/android")
pkg = "cn.grow.personal.focus"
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
            for (String name : new String[]{"same", "different", "preview", "next", "badsize", "badversion"}) {
                java.io.File file = new java.io.File(getFilesDir(), name + ".apk");
                Updater.ReleaseInfo expected = new Updater.ReleaseInfo();
                expected.apkSize = file.length() + ("badsize".equals(name) ? 1 : 0);
                expected.versionName = "different".equals(name) ? "1.3.0" : "matrix";
                expected.versionCode = "different".equals(name) ? 14 : "same".equals(name) ? 12 : "badversion".equals(name) ? 17 : 15;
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
    try:
        for code, label in [(15, "next"), (12, "same")]:
            if code == 12:
                assert java.count("super.onCreate(savedInstanceState);") == 1
                main.write_text(java.replace("super.onCreate(savedInstanceState);", "super.onCreate(savedInstanceState);" + probe))
            gradle.write_text(re.sub(r"versionCode \d+; versionName '[^']+'", f"versionCode {code}; versionName 'matrix'", original))
            targets = ["assembleDebug"] + (["assemblePreview"] if code == 15 else [])
            subprocess.run(["gradle", "--no-daemon", *targets], cwd=root, check=True)
            out = root / "build/outputs/apk"
            shutil.copyfile(next((out / "debug").glob("*.apk")), label + ".apk")
            if code == 15:
                shutil.copyfile(next((out / "preview").glob("*.apk")), "preview.apk")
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
    for dest, src in {"same":"same", "preview":"preview", "next":"next", "different":"grow-android",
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
    for check in ("PLANNING_STRESS_OK", "same=安装包版本不符", "preview=安装包与当前应用不同", "different=签名不同", "next=accepted",
                  "badsize=文件大小不符", "badversion=安装包版本不符"):
        assert check in result, check
    adb("install", "-r", "-t", "next.apk")
    assert "versionCode=15 " in adb("shell", "dumpsys", "package", pkg)
    assert "same.apk" in adb("shell", "run-as", pkg, "ls", "files")
    assert "package:" + pkg + ".studio15" in adb("shell", "pm", "list", "packages", pkg).splitlines()
    print("UPGRADE_MATRIX_OK different_signer=rejected non_newer=rejected same_signer=installed data=retained preview=retained")


if __name__ == "__main__":
    {"build": build, "test": test}[sys.argv[1]]()
