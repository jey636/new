# 向内生长

[Windows 1.5.0 正式版](https://github.com/jey636/new/releases/download/windows-v1.5.0/Grow-Windows.zip) · [安卓最新正式版](https://github.com/jey636/new/releases/latest) · [所有版本](https://github.com/jey636/new/releases)

### 开始使用 1.5

- 安卓点「待办 → 每日计划 · 长期规划」，写下今天的重点，按时间安排任务。打开「待办集 → 灵感待领池」，选一项任务就能查看时段冲突和空闲建议。
- Windows 按 `Ctrl+G` 打开规划工作台，按 `Ctrl+R` 写今日复盘。先导出备份，关闭旧窗口，将新版完整解压到新文件夹。两个版本共用本机记录。
- 「向内生长·1.5 预览」和安卓 1.3 正式版、1.4.1 预览版分别存储数据。先在旧版保存手记草稿，通过「我的 → 数据导入 → 导出完整备份（JSON）」保存到应用外。1.3 还需另记定时工作设置。安装 1.5 正式版后在「我的 → 从旧版迁移」选择备份并确认，先核对任务、手记、附件和提醒，再停用旧版通知。请保留旧版和备份，预览版无法保证后续覆盖升级。
- 备份按需手动导入。已有计划的日期会跳过，安卓定时工作计划在 Windows 仅保留供导回。未保存草稿只留在原设备。单张超过 2 MiB 的照片需另存。

Android 8.0 及以上可安装。Windows 用户请完整解压后双击 `Grow.cmd`，数据保存在 `%LOCALAPPDATA%\GrowPersonal`。

## 换机与更新

记录保存在本机。备份可能含私人照片，请妥善保管。安卓正式版可在「我的 → 检查更新」连接 GitHub。

### 安卓更新提示

- 「检查更新」顶部的「当前」是已安装版本。如果已经是最新版本，无需重新安装。请认准 GitHub 正式发布页的版本号。1.5 正式版「向内生长」使用独立包名，与 1.3「向内生长·专注」和预览版并存。迁移后请在新应用里检查更新，避免重复下载。
- 正式版 v1.2.0 和 v1.3.0 的包名相同，签名不同。安卓会拒绝从 v1.2.0 直接覆盖。删除其他体验版不能解决此问题。先保留原应用，保存草稿，导出完整备份到应用外并在另一台设备上核对任务、手记与附件。请勿清除数据。
- 体验版和正式版各自保存数据。切换前请分别导出备份，核对后再停用旧版提醒。

从 [安卓 v1.1](https://github.com/jey636/new/releases/tag/v1.1) 迁移时，先在旧版「我的 → 备份 | 恢复」导出完整备份。新版「向内生长」与旧版签名不同，两者可并存，数据独立。在新版「我的 → 数据导入 → 导入完整备份（JSON）」预览并确认。核对记录、检查通知权限后再停用旧版提醒。

## 从表格导入安卓任务

将表格导出为 UTF-8 CSV，在「我的 → 数据导入 → 导入任务表格（CSV）」预览并确认。同名且截止时间相同的任务会跳过。只需填写任务名称，设置提醒时还需填截止时间。

```csv
任务名称,主题,截止时间,提前分钟
读书,阅读,2030-12-10 18:00,30;10
散步,健康,,
```

## 1.5 功能

- 按天安排时间块，做晚间复盘。从本周到长期愿景都能建立目标，勾选里程碑并拆解到待办。
- 领取任务前可以查看已有安排，出现冲突时可改选空闲时间。跨午夜安排会拆到相邻两天，每段至少 5 分钟。
- 安卓全屏编辑器支持草稿、撤销和字数统计。Windows 可以从首页快记进入大窗编辑。
- 专注时可选 6 首离线音乐。安卓还支持本地音频、自然环境音、联网音乐和呼吸引导。

## 音乐来源

- 两端都可以离线循环播放肖邦的《a 小调圆舞曲》和《A 大调前奏曲》。[录音由 craftonautJP 以 CC0 公开](https://github.com/craftonautJP/imperfect-piano-performances/tree/39477ee7dd2fe256c0c5547ff95f8083717b52ee)。
- 《雨中萨克斯》《竹间月》《深空》《日落节拍》分别采用 Saxophone in the Rain、Moon Through Bamboo、Deep Space Loop 和 Sunset Offbeat。四首 AI 生成曲目来自 [Open Lo-Fi（CC0）](https://github.com/btahir/open-lofi)，采用[离线 MP3 版本](https://github.com/MdShahnawazSheikh/thaxas-lofi/tree/acd12b60f1d561b5093097921c6d1de906ed2397)。
- 安卓端「网络精选纯音乐」5 首直连曲目（*Gymnopédie No. 1*、*Calmant*、*Meditation Impromptu 03*、*Blue Paint*、*Ethereal Relaxation*）由 Kevin MacLeod ([incompetech.com](https://incompetech.com/)) 以 CC-BY 4.0 授权发布。
