# 向内生长 · Grow Personal

[![Build Grow Clients](https://github.com/jey636/new/actions/workflows/grow-clients.yml/badge.svg)](https://github.com/jey636/new/actions/workflows/grow-clients.yml)
[![Android Latest Release](https://img.shields.io/badge/Android_APK-latest-3A7AFE?logo=android&logoColor=white)](https://github.com/jey636/new/releases/latest)
[![Platform](https://img.shields.io/badge/Platform-Android_8%2B_%7C_Windows_10%2F11_%7C_Web-2D6A4F)](#跨端矩阵与目录结构)

> **本地优先 · 安静向内 · 液态流光与东方纸本美学**  
> 一款零第三方依赖、零账号追踪的个人专注计时、习惯养成、准点提醒与经历手记跨端工具（支持 **Android 原生客户端** 与 **Windows 单文件桌面端** 数据互通）。

---

## 📥 快速下载与安装

| 平台 | 直达下载 / 运行方式 | 说明 |
| :--- | :--- | :--- |
| **Android 手机端**（Android 8.0 – 16，`targetSdk 35`） | **[👉 点击此处直接下载最新 `grow-android.apk`](https://github.com/jey636/new/releases/latest/download/grow-android.apk)**<br>或访问 [Releases 发布页](https://github.com/jey636/new/releases/latest) | 直接安装「向内生长·专注」。从 v1.1 迁移请先看下方步骤。 |
| **Windows 桌面端**（Windows 10 / 11） | [下载含音乐的 Windows 压缩包](https://github.com/jey636/new/releases/latest/download/Grow-Windows.zip) | 完整解压，双击 `Grow.cmd`。个人数据保存在 `%LOCALAPPDATA%\GrowPersonal`。 |
| **Web 提醒内核** | [`grow-personal/deadline-reminders.js`](grow-personal/deadline-reminders.js) | 多提前量截止时间调度与顺延算法参考实现 |

---

**安卓 v1.1 更新**　请在旧版「我的 → 备份 | 恢复」导出完整备份，再到「我的 → 检查更新」下载并安装。签名已变更，新版「向内生长·专注」与 [旧版 v1.1](https://github.com/jey636/new/releases/tag/v1.1) 并存，数据独立。在新版「我的 → 数据导入 → 导入完整备份（JSON）」中预览并确认。核对记录和提醒后停用旧版通知，避免双重提醒。

## 从表格导入安卓任务

将表格导出为 UTF-8 CSV，在「我的 → 数据导入 → 导入任务表格（CSV）」选择文件。表头只需「任务名称」或 `Name`，还可填写「主题」「备注」「截止时间」「提前分钟」。本机时区可写 `2030-12-10 18:00`，多个提前分钟可写 `30;10`。先查看预览，再确认保存。同名且截止时间相同的任务会跳过。

## ✨ 核心功能一览

### 1. 风景画卷待办与习惯追踪
- **6 套手绘级水彩风景卡片**：`晴空蓝`、`薄雾晨`、`青岚风`、`晚霞紫`、`暮雪山`、`松海青`，Bounds 缓存零帧率抖动（适配 120Hz 高刷屏）。
- **今日专注总览条**：首页直观展示今日专注时长、次数与连续天数，右侧支持 **「⚡ 自由专注」** 免建任务秒进心流。
- **待办集**　直接新建任务，或批量选入已有任务。卡片显示进度和下一项，管理菜单可以修改名称和颜色。删除待办集时保留任务。
- **任务完成**　在卡片点「标记完成」查看当天成果，误触可以撤销。设了提前提醒的任务也会在截止时通知。

### 2. 专注计时与离线音乐
- **单调时钟防漂移计时**：基于 `SystemClock.elapsedRealtime()`，锁屏或切后台绝不丢秒；支持**倒计时 ↔ 心流正计时**无缝切换、计时中 `±5 分钟` 实时调时、专注后 `5 分钟休息` 模式，到点自动响起 **1.8 秒柔和双音颂钵泛音**。
- 安卓在「自由专注 → 音乐」点选曲目，或展开 8 种环境音。「我的 → 专注音乐」可以试听并设置默认曲目。
- Windows 下载 `Grow-Windows.zip`，完整解压后双击 `Grow.cmd`，在专注栏点「音乐」选曲，也可选择本地音频文件。单独使用脚本时可播放本地文件。
- 两端都可以离线循环播放肖邦的《a 小调圆舞曲》和《A 大调前奏曲》。[录音由 craftonautJP 以 CC0 公开](https://github.com/craftonautJP/imperfect-piano-performances/tree/39477ee7dd2fe256c0c5547ff95f8083717b52ee)。
- 《雨中萨克斯》《竹间月》《深空》《日落节拍》分别采用 Saxophone in the Rain、Moon Through Bamboo、Deep Space Loop 和 Sunset Offbeat。四首 AI 生成曲目来自 [Open Lo-Fi（CC0）](https://github.com/btahir/open-lofi)，采用[离线 MP3 版本](https://github.com/MdShahnawazSheikh/thaxas-lofi/tree/acd12b60f1d561b5093097921c6d1de906ed2397)。

### 3. 准点系统提醒与 4×2 桌面小组件
- **多节点准点提醒**：每项待办支持最多 8 个自定义提前提醒节点（新建时提供 `+30分 / +1小时 / +2小时 / 今晚20:00 / 明早9:00` 一键预设），基于 `AlarmManager.setExactAndAllowWhileIdle` 穿透省电休眠，开机或升级后自动校验恢复。
- **通知栏三键直达**：提醒送达时无需解锁进应用，下拉通知栏即可直接点击 **`开始专注`**、**`落袋完成`** 或 **`顺延30分`**。
- **原生桌面小组件（`GrowWidget`）**：在「我的 → 外观 → 桌面小组件」可一键固定到手机主屏幕，实时同步今日专注与首要待办，支持桌面一键开启专注或新建待办。

### 4. 可视化数据统计、月历手记与里程碑勋章
- **专注统计**　选今天、近 7 天或近 30 天，查看与前一段时间的差异。点图例查看单项明细，点圆环查看本期全部记录。
- **长手记**　点「＋ 写手记」进入全屏编辑。标题、正文、主题、照片等自动暂存在本机，返回后点「继续草稿」。未保存的草稿不进入跨设备备份。
- **月历时间轴与一键快写**：手记页顶部内置「随手记一句此刻心得…」秒记条，支持按月历圆点回溯每日专注记录、主题与关键词检索、本地相册附图预览及 **5 枚专注里程碑勋章**（`初露锋芒` → `静水流深`）。

### 5. 液态毛玻璃美学、交互调色工作台与自更新
- **全局 26dp 无边框毛玻璃浮层**：全应用摒弃生硬的原生方框弹窗，统一采用半透明磨砂圆角浮层与弹簧按压微交互。
- **外观主题工作台**：支持 **跟随系统深浅色** 实时联动、4 套基底材质（`流光白昼 / 宣纸松烟 / 暖阳亚麻 / 静夜炭松`）、**7 色全局强调色盘**，以及 **65%～98% 卡片毛玻璃浓度实时滑块**。
- **应用内检查更新**　进入「我的 → 检查更新」获取 GitHub 上的最新发布包，公共仓库无需登录。

---

## 🧭 跨端架构与数据流

```mermaid
flowchart LR
    subgraph Android["Android 原生端 (Pure SDK Java · 0 第三方库)"]
        UI["5-Tab 液态流光界面 + 4x2 桌面小组件"]
        Focus["FocusActivity 单调时钟 + 离线音乐与环境音"]
        Alarm["Alarms 精确闹钟 + 通知栏三键直达"]
        StoreA["本地存储 (SharedPreferences + 本地照片库)"]
        Updater["Updater 应用内免 Token 直连自更新"]
        UI --> Focus
        UI --> Alarm
        Focus --> StoreA
        Alarm --> StoreA
    end

    subgraph Windows["Windows 桌面端 (Grow.cmd)"]
        WinUI["WinForms + GDI+ 双缓冲桌面界面"]
        StoreW["%LOCALAPPDATA%\\GrowPersonal (.bak 防损恢复)"]
        WinUI --> StoreW
    end

    Backup["grow-personal-backup-v1.json\n跨端无损增量导入 / 导出"]
    Release["GitHub Actions 自动构建\nandroid-latest (APK + version.json)"]

    StoreA <--> Backup
    StoreW <--> Backup
    Release --> Updater
```

---

## 📂 跨端矩阵与目录结构

```text
.
├── .github/workflows/
│   └── grow-clients.yml                 # CI 门禁校验 + Android APK 升级检查 + 自动发布 Release
└── grow-personal/
    ├── android/                         # Android 原生客户端 (minSdk 26, targetSdk 35)
    │   └── src/main/
    │       ├── AndroidManifest.xml
    │       ├── res/                     # 自适应图标、通知矢量图与 4x2 桌面小组件布局
    │       └── java/cn/grow/personal/
    │           ├── Main.java            # 5-Tab 流光主框架、崩溃自愈保护、待办/手记编辑流
    │           ├── TabTodo.java         # 待办画卷卡片、子步骤勾选、详情浮层、待办集与倒计时
    │           ├── FocusActivity.java   # 全屏呼吸圆环计时器、正倒计时、休息模式
    │           ├── AmbientAudio.java    # 8 种离线实时 PCM 白噪音与完成颂钵音合成器
    │           ├── TabAnalytics.java    # 统计仪表盘图表、月历专注时间轴与一键快写手记
    │           ├── TabProfile.java      # 全内联直选设置、外观主题调色工作台、勋章馆
    │           ├── CraftViews.java      # 自定义 Canvas 渲染库与 26dp 无边框毛玻璃弹窗容器
    │           ├── Themes.java          # 4 套东方纸本/流光主题、6 幅风景色盘与 7 色强调色
    │           ├── Alarms.java          # 精确闹钟调度、开机恢复与通知栏快捷动作处理
    │           ├── GrowWidget.java      # Android 桌面小组件提供器与一键固定主屏支持
    │           ├── Updater.java         # 应用内直连自更新器与 Cookie/访问凭证管理面板
    │           ├── ApkProvider.java     # 零依赖只读安装包 ContentProvider
    │           └── Store.java           # 本地存储、连续天数/统计聚合、跨端 JSON 备份引擎
    ├── windows/
    │   └── Grow.cmd                     # Windows 零安装单文件原生桌面端
    ├── deadline-reminders.js            # 截止时间多节点提醒核心逻辑模块
    └── scripts/                         # 自动化静态不变量门禁与单元测试套件
        ├── verify-repo.mjs
        ├── test-deadline-reminders.mjs
        └── test-windows-unit.ps1
```

---

## 🛡️ 本地自动化质量校验

仓库将架构约束、API 兼容性（Android 12+ `FLAG_IMMUTABLE`、Android 15+ 状态栏守卫、跨类方法引用、Canvas 零分配缓存、弹窗风格一致性与网络安全边界）全部编码为可执行门禁：

```bash
# 1. 全仓静态不变量与 Android / Windows 安全门禁校验
node grow-personal/scripts/verify-repo.mjs

# 2. 提醒调度与顺延边界单元测试
node grow-personal/scripts/test-deadline-reminders.mjs

# 3. Windows PowerShell AST 语法、编码与数据防损恢复测试
powershell -NoProfile -ExecutionPolicy Bypass -File grow-personal/scripts/test-windows-unit.ps1
```

---

## 🔒 隐私与数据安全承诺

- **数据 100% 归属本地**：所有待办、专注记录、经历手记与本地照片均保存在设备本地存储，无任何后台遥测或第三方 SDK。
- **按需透明联网**：Android 端网络权限由静态门禁严格锁定仅限 `Updater.java` 使用，且**仅在用户手动点击「检查更新」或「测试连通」时**访问 GitHub HTTPS 域名。
