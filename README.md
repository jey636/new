# 向内生长

[下载 Android 安装包](https://github.com/jey636/new/releases/latest/download/grow-android.apk) · [下载 Windows 压缩包](https://github.com/jey636/new/releases/latest/download/Grow-Windows.zip) · [所有版本](https://github.com/jey636/new/releases)

Android 8.0 及以上可安装。Windows 用户请完整解压后双击 `Grow.cmd`，数据保存在 `%LOCALAPPDATA%\GrowPersonal`。

## 换机与更新

记录保存在本机。v1.5.0 起完整备份已自动纳入每日计划、长期规划与定时工作计划；未保存的私密手记草稿仅保留在本机，换机前请先把草稿保存为手记再导出完整备份。单张超过 2 MiB 的附件需另外保留。备份可能含私人照片，请妥善保管。安卓用户可在「我的 → 检查更新」连接 GitHub。

### 安卓更新提示

- 「检查更新」顶部的「当前」是已安装版本。如果已经是最新版本，无需重新安装。v1.3.0 只接受相同签名的正式版更新。请以 GitHub 正式发布页为准，不要用测试包覆盖。
- 正式版 v1.2.0 和 v1.3.0+ 的包名相同，签名不同。安卓会拒绝从 v1.2.0 直接覆盖。删除其他体验版不能解决此问题。先保留原应用，保存草稿，导出完整备份到应用外并在另一台设备上核对任务、手记与附件。请勿清除数据。
- 体验版和正式版各自保存数据。切换前请分别导出备份，核对后再停用旧版提醒。

从 [安卓 v1.1](https://github.com/jey636/new/releases/tag/v1.1) 迁移时，先在旧版「我的 → 备份 | 恢复」导出完整备份。新版「向内生长·专注」与旧版签名不同，两者可并存，数据独立。在新版「我的 → 数据导入 → 导入完整备份（JSON）」预览并确认。核对记录、检查通知权限后再停用旧版提醒。

## 从表格导入安卓任务

将表格导出为 UTF-8 CSV，在「我的 → 数据导入 → 导入任务表格（CSV）」预览并确认。同名且截止时间相同的任务会跳过。只需填写任务名称，设置提醒时还需填截止时间。

```csv
任务名称,主题,截止时间,提前分钟
读书,阅读,2030-12-10 18:00,30;10
散步,健康,,
```

## 核心功能（v1.5.0）

- **每日计划与长期规划工作台（v1.5 全新）**：支持按天排布时间块（`HH:mm–HH:mm`）、今日核心意图与晚间复盘，以及多维度长期规划（`本周 / 本月 / 本季 / 年度 / 长期愿景`）与里程碑追踪，支持一键拆解到今日空闲时段，并全量纳入跨端 JSON 备份恢复；Windows 端同步提供 `Ctrl+G` 规划工作台。
- **引导式任务领取与自动日程冲突检测**：首页与待领池点击任意待领任务直达「任务详情页」，实时扫描已有待办、每日计划时间块与定时工作提醒，自动提示冲突并支持「一键改至空闲时段」，清晰引导「确认领取」或「暂不领取」。
- **全景无框宣纸舒展书写**：彻底告别小方格憋屈感——首页手记、专注结束心得、复盘编辑、任务备注、子步骤与每日/长期规划笔记全面升级为全屏无边框宣纸书写画布，支持键盘自适应与实时字数统计；Windows 端同步加宽首页快记并支持一键交接至全屏大窗编辑。
- **液态玻璃与灵动交互**：多层高光折射毛玻璃卡片、Android 12+ 弹窗跨窗口高斯模糊、共享胶囊滑动底栏、下拉关闭抽屉、悬浮琉璃微提示与 4-4-6 静心呼吸引导。
- **定时工作与全能专注音乐库**：支持每日 / 工作日 / 一次性定时工作闹钟、临近 24 小时截止预警，以及 6 首离线音乐 + 5 首网络纯音乐 + 8 种自然环境音与本地音频导入。

## 音乐来源

- 两端都可以离线循环播放肖邦的《a 小调圆舞曲》和《A 大调前奏曲》。[录音由 craftonautJP 以 CC0 公开](https://github.com/craftonautJP/imperfect-piano-performances/tree/39477ee7dd2fe256c0c5547ff95f8083717b52ee)。
- 《雨中萨克斯》《竹间月》《深空》《日落节拍》分别采用 Saxophone in the Rain、Moon Through Bamboo、Deep Space Loop 和 Sunset Offbeat。四首 AI 生成曲目来自 [Open Lo-Fi（CC0）](https://github.com/btahir/open-lofi)，采用[离线 MP3 版本](https://github.com/MdShahnawazSheikh/thaxas-lofi/tree/acd12b60f1d561b5093097921c6d1de906ed2397)。
- 安卓端「网络精选纯音乐」5 首直连曲目（*Gymnopédie No. 1*、*Calmant*、*Meditation Impromptu 03*、*Blue Paint*、*Ethereal Relaxation*）由 Kevin MacLeod ([incompetech.com](https://incompetech.com/)) 以 CC-BY 4.0 授权发布。
