# 向内生长

任务、习惯和专注记录保存在本机。安卓版可联网检查和下载更新。
- **Windows**：运行 [Grow.cmd](windows/Grow.cmd)（数据在 `%LOCALAPPDATA%\GrowPersonal`）
- **Android 8+**：从 [Releases (`android-latest`)](https://github.com/jey636/new/releases/tag/android-latest) 下载 `grow-android.apk`（支持应用内一键更新）
- **Web 提醒模块**：[deadline-reminders.js](deadline-reminders.js)

## 本地校验
```bash
node grow-personal/scripts/verify-repo.mjs
node grow-personal/scripts/test-deadline-reminders.mjs
powershell -NoProfile -ExecutionPolicy Bypass -File grow-personal/scripts/test-windows-unit.ps1
```
