# 向内生长

[下载 Android 安装包](https://github.com/jey636/new/releases/latest/download/grow-android.apk) · [下载 Windows 压缩包](https://github.com/jey636/new/releases/latest/download/Grow-Windows.zip) · [所有版本](https://github.com/jey636/new/releases)

Android 8.0 及以上可安装。Windows 用户请完整解压后双击 `Grow.cmd`，数据保存在 `%LOCALAPPDATA%\GrowPersonal`。

## 换机与更新

记录保存在本机。安卓 v1.3 导出的 JSON 不含未保存的草稿和定时工作计划（v1.4.1 起完整备份已自动纳入定时工作计划、未保存手记草稿及其附件）。换机前建议先保存草稿再导出完整备份，单张超过 2 MiB 的附件需另外保留。备份可能含私人照片，请妥善保管。安卓用户可在「我的 → 检查更新」连接 GitHub。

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

## 核心功能（v1.4.1）

- **液态玻璃与灵动交互（v1.4 完善版）**：多层高光折射毛玻璃卡片、Android 12+ 弹窗跨窗口高斯模糊、共享胶囊丝滑滑动底栏、顶部把手跟手下拉关闭、悬浮琉璃微提示、图表与专注双层呼吸圆环渐进动效、Android 14+ 预测性返回缩放预览、圆角勾选触感与详情顶栏定时入口。
- **专注呼吸、每日复盘与无损备份**：专注页新增 **4-4-6 静心呼吸引导**，统计页与「今日回望」支持**一键生成结构化今日复盘手记**，JSON 完整备份现已无损涵盖**定时工作计划与未保存手记草稿**；Windows 桌面端同步支持悬停微光、去框化手记、2 小时临近截止琥珀胶囊、本地草稿与 `Ctrl+1/2/3` / `F2` / `Delete` / `Ctrl+R` 今日复盘快捷键。
- **定时工作与任务截止预警**：支持设置每日 / 工作日 / 一次性定时工作闹钟（含「09:30 上午开工」「14:00 午后专注」「17:30 截止核对」快捷模板），首页临近 24 小时截止自动弹出预警条，通知栏支持「立即专注 / 标记完成 / 顺延 30 分」与一键自测。
- **全能专注音乐库**：内置 6 首离线精品音乐 + 5 首网络精选纯音乐（断网自动切回离线圆舞曲）+ 8 种自然环境音，并支持从手机本地导入 MP3 / M4A / FLAC。
- **日计划与清单体验**：支持重点视图 / 清单视图切换、拖拽排序、子步骤清单、长手记段落跳转与静读器、桌面小组件、自定义底部图标、Cookie 与外观调色台。

## 音乐来源

- 两端都可以离线循环播放肖邦的《a 小调圆舞曲》和《A 大调前奏曲》。[录音由 craftonautJP 以 CC0 公开](https://github.com/craftonautJP/imperfect-piano-performances/tree/39477ee7dd2fe256c0c5547ff95f8083717b52ee)。
- 《雨中萨克斯》《竹间月》《深空》《日落节拍》分别采用 Saxophone in the Rain、Moon Through Bamboo、Deep Space Loop 和 Sunset Offbeat。四首 AI 生成曲目来自 [Open Lo-Fi（CC0）](https://github.com/btahir/open-lofi)，采用[离线 MP3 版本](https://github.com/MdShahnawazSheikh/thaxas-lofi/tree/acd12b60f1d561b5093097921c6d1de906ed2397)。
- 安卓端「网络精选纯音乐」5 首直连曲目（*Gymnopédie No. 1*、*Calmant*、*Meditation Impromptu 03*、*Blue Paint*、*Ethereal Relaxation*）由 Kevin MacLeod ([incompetech.com](https://incompetech.com/)) 以 CC-BY 4.0 授权发布。
