# 向内生长

纯离线个人专注、习惯与提醒客户端（无网络请求）：
- **Windows**：运行 [Grow.cmd](windows/Grow.cmd)（数据在 `%LOCALAPPDATA%\GrowPersonal`）
- **Android 8+**：从 [GitHub Actions](https://github.com/jey636/git/actions/workflows/grow-clients.yml) 下载 `Grow-Android-debug` APK
- **Web 提醒模块**：[deadline-reminders.js](deadline-reminders.js)

## 本地校验
```bash
node grow-personal/scripts/verify-repo.mjs
node grow-personal/scripts/test-deadline-reminders.mjs
powershell -NoProfile -ExecutionPolicy Bypass -File grow-personal/scripts/test-windows-unit.ps1
```
