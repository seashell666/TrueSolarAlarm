# TrueSolarAlarm · 真太阳时精准闹钟

一个以**当地真太阳时**为基准的 Android 精准闹钟应用。

它不按固定的北京时间响铃，而是根据你所在位置的经度和当天的均时差，动态计算“当地真太阳时 23:00”对应的北京时间，并用 Android 系统级精确闹钟完成调度。

> 软件不绑定任何城市或地区。首次启动内置的坐标只是可修改的初始值，定位后可自动读取当前经纬度并重新计算。

**当前版本：v1.4.1** · Android 8.0+ · Kotlin · 测试环境：小米 11 / Android 13 / MIUI 14

---

## 目录

- [核心特性](#核心特性)
- [真太阳时是怎么算的](#真太阳时是怎么算的)
- [安装与启用](#安装与启用)
- [使用说明](#使用说明)
- [定位与坐标](#定位与坐标)
- [权限、Root 与保活](#权限root-与保活)
- [测试与验收](#测试与验收)
- [从源码构建](#从源码构建)
- [项目结构](#项目结构)
- [常见问题](#常见问题)
- [更新日志与发布](#更新日志与发布)

---

## 核心特性

- **真太阳时计算**：使用 NOAA 太阳坐标公式计算当日均时差 EoT，再叠加经度修正，精确到毫秒级。
- **每日动态排程**：每天按当天日期的 EoT 重新计算下一次触发时间，避免固定间隔造成累计偏差。
- **系统级精准闹钟**：使用 `AlarmManager.setAlarmClock()` 注册 `RTC_WAKEUP` 精确闹钟，并在触发后立即排下一天。
- **即时读取定位**：通过 Vector 作用域读取小米指南针的最近经纬度并即时回填，不搜索卫星、不等待 GNSS 定位；没有指南针数据时回退系统最近位置。
- **无桌面图标**：安装后不在桌面显示图标，入口位于 MIUI 系统时钟“闹钟”页右上角三点菜单的“真太阳时”，稳定排在“设置”上一行。
- **完整闹钟体验**：响铃时循环播放闹钟铃声、震动、显示全屏闹钟提醒，支持音量比例、震动开关和自动停止时长。
- **静默自检**：内置不发声的调度测试，验证 AlarmManager → 接收器 → 前台服务 → 自动停止的完整链路，适合开发和验收时使用。
- **重启恢复**：Android 开机、应用更新、时间/时区变化后自动重排；MIUI 拦截第三方开机广播时，由 Magisk `service.d` 脚本显式唤起接收器完成重排。
- **一次 Root，长期生效**：首次 Magisk 授权后永久记住该应用 UID；应用升级若被系统重置运行时权限，启动时静默补回，不反复弹授权框。

---

## 真太阳时是怎么算的

日常使用的“北京时间”是东八区标准时间，对应 `120°E` 的平太阳时。真太阳时还要叠加两个修正：

1. **经度修正**：经度每偏离 `120°E` 1 度，时间相差 4 分钟；
2. **均时差 EoT**：地球公转轨道和自转轴倾角导致的真太阳时与平太阳时之差，每天不同。

本项目采用的口径：

\[
\text{真太阳时} = \text{北京时间} + 4 \times (\lambda - 120^\circ) + EoT
\]

其中 \(\lambda\) 为东经度数，\(EoT\) 以分钟为单位，符号约定为：

\[
EoT = \text{真太阳时} - \text{平太阳时}
\]

因此，目标真太阳时 23:00 对应的北京时间触发点为：

\[
\text{北京时间} = 23{:}00 - 4 \times (\lambda - 120^\circ) - EoT
\]

代码会先按目标时刻计算 EoT，再迭代 4 次收敛，避免 EoT 随时刻变化带来的小误差。

### 当前版本的固定约定

| 项目 | 当前值 | 说明 |
|---|---|---|
| 时间基准 | `Asia/Shanghai` / UTC+8 | 以中国标准时间为计算基准 |
| 目标真太阳时 | 23:00 | 当前版本固定为晚上 11 点 |
| 默认初始经度 | `114.28°E` | 仅首次启动的初始值，可在应用内修改 |
| 默认初始纬度 | `23.17°N` | 仅用于位置记录与展示，可修改或重新定位 |
| 经度修正示例 | `4 × (114.28 - 120) = -22.88` 分钟 | 经度偏西时，真太阳时会晚于北京时间 |

> 说明：纬度不参与 EoT 公式计算；真太阳时的核心修正是经度和日期。应用保存纬度用于定位回填、界面展示和位置记录。

---

## 安装与启用

### 运行环境

- Android 8.0（API 26）及以上；
- 小米 / MIUI 环境用于系统时钟菜单入口与指南针定位；
- 需要安装 Vector（Xposed/LSPosed 兼容框架）以启用时钟菜单和指南针模块；
- 推荐 Magisk Root，用于一次性自动配置通知、定位、精确闹钟、后台运行、Doze 白名单和开机重排。

### 安装 APK

从 [Releases](../../releases) 下载最新版 APK，例如：

```text
TrueSolarAlarm-v1.4.1-debug.apk
```

使用 ADB 安装：

```powershell
adb install -r TrueSolarAlarm-v1.4.1-debug.apk
```

### 配置 Vector

同一 APK 同时是 Android 应用和 Vector/Xposed 模块，模块包名为：

```text
com.beike.truesolaralarm
```

在 Vector 中启用该模块，并同时勾选两个作用域：

| 作用域 | 用途 |
|---|---|
| `com.android.deskclock` | 在系统时钟“闹钟”页三点菜单加入“真太阳时”入口 |
| `com.miui.compass` | 读取小米指南针最近一次经纬度并广播给闹钟应用 |

修改作用域后，强制停止系统时钟和小米指南针，或重启手机使其生效。

命令行验证：

```powershell
adb shell su -c "/data/adb/lspd/cli modules ls"
adb shell su -c "/data/adb/lspd/cli scope get com.beike.truesolaralarm"
```

### 刷入可选 root-helper 模块

如果需要在开机后自动补授权限、配置 Vector 作用域和重排闹钟，可在 Magisk 中刷入：

```text
TrueSolarAlarm-root-helper-v1.4.1.zip
```

也可以在电脑上运行：

```powershell
powershell -ExecutionPolicy Bypass -File .\root-helper\setup-root.ps1
```

或使用 `root-helper/setup-root.sh`。

---

## 使用说明

### 进入应用

1. 打开 MIUI 系统时钟；
2. 进入“闹钟”页；
3. 点击右上角三点菜单；
4. 选择“真太阳时”。

菜单顺序为：

```text
作息管理 → 生活早报（若系统显示）→ 真太阳时 → 设置
```

部分旧版时钟会自行隐藏“生活早报”，此时可见顺序为“作息管理 → 真太阳时 → 设置”。

点击“真太阳时”会直接打开 `MainActivity`。应用没有 `MAIN/LAUNCHER` 桌面入口，桌面不会出现图标。

### 主界面

主界面展示：

- 当前设定的经度；
- 今天真太阳时 23:00 对应的北京时间；
- 经度修正、EoT 和完整的时间推导；
- 每日闹钟开关与当前状态；
- “响铃与位置”“权限与保活”“静默测试与日志”三个入口；
- 当前坐标与计算说明。

### 响铃与位置

点击“响铃与位置”可以修改：

- 经度、纬度；
- 闹钟音量比例；
- 响铃时是否震动；
- 自动停止时长（0 表示持续响铃，直到手动停止）。

点击“获取当前精确位置”会即时读取小米指南针最近保存的经纬度；如果没有指南针数据，则读取系统最近一次 `gps/network/fused/passive` 位置。读取成功后自动保存并重新计算当天闹钟。

若两者都没有数据，应用会打开系统小米指南针，停留获取位置后返回应用即可自动填入。

### 静默测试与日志

点击“静默测试与日志”可以选择：

- **2 分钟后**：安排一次 2 分钟后的静默测试，验证完整的 AlarmManager → Receiver → 前台服务链路；
- **立即自检**：立即启动前台服务并验证通知，不经过闹钟调度；
- **日志**：查看应用内最近触发记录。

静默测试不会播放铃声、不会震动、不会弹全屏页，服务约 8 秒后自动停止。日志文件位置：

```text
/storage/emulated/0/Android/data/com.beike.truesolaralarm/files/true_solar_alarm.log
```

也可以实时查看 logcat：

```powershell
adb logcat -s TrueSolarAlarm
```

---

## 定位与坐标

v1.4.1 起，应用不再执行 GNSS 搜星流程，也不会在点击定位时请求 Root：

1. 优先读取应用保存的 `miui_compass` 最近定位；
2. 没有时读取系统最近位置（`gps` / `network` / `fused` / `passive`）；
3. 两者都没有时打开系统指南针，等待其刷新位置后返回应用自动填入。

### 指南针 hook 原理

- 指南针模块挂接小米指南针 `13.2.4.1` 的 `CompassDataManager.updateLocation(Location)`；
- 每次指南针更新位置时，通过显式广播发送给 `com.beike.truesolaralarm`；
- 应用内的 `CompassLocationReceiver` 将经纬度、精度、时间保存到私有偏好；
- 若“响铃与位置”弹窗当前打开，会即时回填并重算闹钟。

如果未来系统指南针大版本修改了 `updateLocation(Location)` 入口，需要重新对照适配。

---

## 权限、Root 与保活

### 首次授权

首次启动时，应用会在需要时执行 `su` 并显示“正在请求 Root，请在 Magisk 弹窗中允许…”。这是整个流程中唯一需要人工确认的 Magisk 授权框。选择允许后，Magisk 会永久记住该 UID。

授权成功后，应用会自动配置：

- `POST_NOTIFICATIONS`、`ACCESS_FINE_LOCATION`、`ACCESS_COARSE_LOCATION` 等运行时权限；
- `SCHEDULE_EXACT_ALARM`、`USE_FULL_SCREEN_INTENT` AppOp；
- 前台服务、后台运行、悬浮窗及可写的 MIUI AppOp；
- Doze 白名单；
- `/data/adb/service.d/true_solar_alarm_boot.sh` 开机重排脚本；
- Vector 模块启用与 `com.android.deskclock`、`com.miui.compass` 双作用域。

应用升级安装后，如果 MIUI 重置了运行时权限，只要 `root_granted=true` 且版本号变化，启动时会在后台静默重跑 Root 配置，不弹对话框。

### 开机重排

MIUI 可能拦截第三方应用的 `BOOT_COMPLETED`。`/data/adb/service.d/true_solar_alarm_boot.sh` 会在 `sys.boot_completed=1` 后等待 8 秒，然后执行：

```sh
/system/bin/am broadcast --include-stopped-packages \
  -n com.beike.truesolaralarm/.BootReceiver \
  -a android.intent.action.BOOT_COMPLETED --user 0
```

`BootReceiver` 收到广播后立即重排下一次精确闹钟。

### 日志事件

常见日志事件：

| 事件 | 含义 |
|---|---|
| `SCHEDULE_NEXT` | 计算并注册下一次闹钟 |
| `LOCATION_READ_BEGIN` / `LOCATION_READ_SUCCESS` | 开始/完成读取最近位置 |
| `COMPASS_LOCATION_RECEIVED` / `COMPASS_LOCATION_APPLIED` | 收到并应用指南针定位 |
| `ROOT_REQUEST_BEGIN` / `ROOT_GRANT_SUCCESS` | Root 配置开始/成功 |
| `BOOT_OR_UPDATE` | 收到开机或应用更新广播 |
| `TEST_ALARM_FIRED` | 静默测试触发 |
| `RINGING_SERVICE_START` / `SILENT_TEST_STOPPED` | 响铃服务启动/静默测试停止 |
| `ALARM_FIRED` | 正式闹钟触发 |

---

## 测试与验收

### 单元测试

```powershell
.\gradlew.bat testDebugUnitTest --no-daemon
```

测试覆盖 2026-12-20 的默认坐标计算结果、跨日排程和固定 `Asia/Shanghai` 时区逻辑。

### 静默调度测试

在应用内打开“静默测试与日志 → 2 分钟后”，等待触发，日志应依次出现：

```text
SCHEDULE_TEST ... silent=true
TEST_ALARM_FIRED ... silent=true
RINGING_SERVICE_START silent=true autoStopMs=8000
SILENT_TEST_STOPPED
```

也可以用 ADB 直接触发静默测试广播：

```powershell
adb shell su -c "am broadcast -a com.beike.truesolaralarm.TEST_FIRE -n com.beike.truesolaralarm/.AlarmReceiver"
```

测试 Action 默认按静默处理，不会外放响铃或震动。

### Doze 验收

先安排 2 分钟后的静默测试，然后执行：

```powershell
adb shell su -c "dumpsys deviceidle force-idle"
```

等待触发后确认日志中出现 `TEST_ALARM_FIRED`，并检查状态：

```powershell
adb shell dumpsys deviceidle | grep -E "mState=|mForceIdle"
adb shell dumpsys alarm | grep -A3 "com.beike.truesolaralarm.FIRE"
```

验收完成后解除强制休眠：

```powershell
adb shell su -c "dumpsys deviceidle unforce"
```

### 重启验收

```powershell
adb reboot
```

等待系统启动完成约 30–40 秒，确认日志出现：

```text
BOOT_OR_UPDATE action=android.intent.action.BOOT_COMPLETED
SCHEDULE_NEXT reason=boot:android.intent.action.BOOT_COMPLETED
```

并确认 `AlarmManager` 中存在：

```text
tag=*walarm*:com.beike.truesolaralarm.FIRE
type=RTC_WAKEUP ... exactAllowReason=policy_permission
```

---

## 从源码构建

### 环境要求

- JDK 17；
- Android SDK（`compileSdk 34`）；
- Gradle Wrapper（仓库自带，Gradle 8.7）；
- Windows / macOS / Linux 均可构建。

### Windows PowerShell 示例

```powershell
$env:JAVA_HOME = 'C:\windows软件编译\jdk17'
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```

### macOS / Linux 示例

```bash
export JAVA_HOME=/path/to/jdk17
./gradlew testDebugUnitTest assembleDebug --no-daemon
```

构建产物：

```text
app/build/outputs/apk/debug/app-debug.apk
```

`app/libs/xposed-api-stub.jar` 是仅供编译期使用的 Xposed API 存根，不会被打包进最终 APK。

---

## 项目结构

```text
TrueSolarAlarm/
├── app/
│   ├── build.gradle
│   ├── libs/xposed-api-stub.jar          # compileOnly 编译存根
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── assets/xposed_init             # Vector 入口声明
│       ├── java/com/beike/truesolaralarm/
│       │   ├── MainActivity.kt            # 主界面、设置弹窗、测试入口
│       │   ├── SolarTimeCalculator.kt     # 真太阳时与 EoT 计算
│       │   ├── AlarmScheduler.kt          # AlarmManager 排程
│       │   ├── AlarmReceiver.kt           # 闹钟广播接收
│       │   ├── RingingService.kt          # 响铃前台服务与通知
│       │   ├── AlarmAlertActivity.kt      # 全屏闹钟页
│       │   ├── BootReceiver.kt            # 开机/更新自动重排
│       │   ├── GpsLocator.kt              # 指南针/最近位置读取
│       │   ├── CompassLocationReceiver.kt # 接收指南针广播
│       │   ├── RootGranter.kt             # Root 权限与保活配置
│       │   ├── Prefs.kt                   # 偏好设置
│       │   └── xposed/
│       │       ├── ClockEntryHook.kt      # 系统时钟三点菜单入口
│       │       └── CompassLocationHook.kt # 小米指南针位置 hook
│       └── res/values/arrays.xml          # Vector 双作用域
├── root-helper/
│   ├── setup-root.ps1
│   ├── setup-root.sh
│   └── magisk-module/                     # 开机补授权/重排 Magisk 模块
├── docs/                                  # 各版本发布说明
├── CHANGELOG.md
└── README.md
```

---

## 常见问题

| 现象 | 可能原因 | 处理方式 |
|---|---|---|
| 桌面找不到应用图标 | v1.4.1 已移除桌面 `MAIN/LAUNCHER` 入口 | 从系统时钟“闹钟”页三点菜单进入“真太阳时” |
| 时钟三点菜单没有“真太阳时” | Vector 模块未启用、作用域缺失或时钟进程未重启 | 确认作用域包含 `com.android.deskclock`、`com.miui.compass`，强制停止时钟或重启手机 |
| 获取位置后显示 `last:network` 而非 `miui_compass` | 小米指南针尚未刷新过位置 | 打开系统指南针等待经纬度出现，返回应用再点击获取 |
| 点击定位时仍担心弹 Root 框 | 该路径已移除 Root 请求 | v1.4.1 定位只读指南针/系统最近位置，不再触发 `su` |
| 升级安装后权限消失 | MIUI 在 `adb install -r` 后重置运行时权限 | 应用启动时会自动静默重跑 Root 配置；也可执行 `root-helper/setup-root.ps1` |
| 重启后没有自动重排 | `service.d` 脚本未写入或未生效 | 检查 `/data/adb/service.d/true_solar_alarm_boot.sh` 是否存在且为 755，查看日志 `BOOT_OR_UPDATE` |
| 到点没有响铃 | 精确闹钟权限、后台限制、Doze 或 MIUI 自启动被限制 | 确认 `SCHEDULE_EXACT_ALARM allow`、Doze 白名单、电池无限制，并查看日志 `ALARM_FIRED` |
| 触发时间与预期不同 | 坐标错误、系统日期/时间错误或误改了时区 | 在“响铃与位置”确认经纬度，检查主页时间推导，确认系统日期时间正确 |
| 指南针 hook 无日志 | 小米指南针版本更新导致方法变化 | 用 `adb logcat | grep TrueSolarCompass` 排查，必要时对照新版本的 `CompassDataManager.updateLocation(Location)` 适配 |

---

## 更新日志与发布

- [CHANGELOG.md](CHANGELOG.md)
- [v1.4.1 发布说明](docs/RELEASE-v1.4.1.md)
- [Releases](../../releases)

当前版本的关键变化：

- 隐藏桌面图标，入口移至系统时钟三点菜单；
- Vector 双作用域：时钟菜单 + 指南针经纬度；
- 即时读取指南针最近位置，取消 GNSS 搜星等待；
- 定位不再触发 Root 弹窗；
- Root 权限永久保留，升级后静默补授；
- `service.d` 开机自动重排，适配 MIUI 拦截开机广播的场景。