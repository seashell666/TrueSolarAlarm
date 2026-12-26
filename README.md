# TrueSolarAlarm · 真太阳时精准闹钟

一个以**当地真太阳时**为基准的 Android 精准闹钟应用。

它不按固定的北京时间响铃，而是根据你所在位置的经度和当天的均时差，动态计算“当地真太阳时 23:00”对应的北京时间，并用 Android 系统级精确闹钟完成调度。

> 软件不绑定任何城市或地区。首次启动内置的坐标只是可修改的初始值，定位后可自动读取当前经纬度并重新计算。

**当前版本：v1.6.2** · Android 8.0+ · Kotlin · 测试环境：小米 11 / Android 13 / MIUI 14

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
- **每日动态排程**：每天按当天日期的 EoT 重新计算下一次触发时间，避免固定间隔造成累计偏差；主页“每日闹钟”后显示“明天比今天晚/早 N 秒”，直观看到当日变化。
- **系统级精准闹钟**：使用 `AlarmManager.setAlarmClock()` 注册 `RTC_WAKEUP` 精确闹钟，并在触发后立即排下一天。
- **即时读取定位**：通过 Vector 作用域读取小米指南针的最近经纬度并即时回填，不搜索卫星、不等待 GNSS 定位；没有指南针数据时回退系统最近位置。
- **无桌面图标**：安装后不在桌面显示图标，入口位于 MIUI 系统时钟“闹钟”页右上角三点菜单的“真太阳时”，稳定排在“设置”上一行。
- **完整闹钟体验**：响铃时直接复用 MIUI 系统时钟原生 `AlarmService` 与全屏 `AlarmAlertFullScreenActivity`，占满屏幕并可上滑关闭；不再自建响铃页。支持 MIUI 中文闹钟铃声选择与试听、直接联动系统闹钟音量、震动开关和自动停止时长。
- **后台静默配置权限**：启动或升级后自动在后台补齐通知、定位、精确闹钟、Doze 与保活配置，只写日志，不再占用主页入口或弹出应用内配置框。
- **静默自检**：内置不发声的调度测试，验证 AlarmManager → 接收器 → 前台服务 → 自动停止的完整链路，并以 0 增益验证所选铃声可解码启动，适合开发和验收时使用。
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
TrueSolarAlarm-v1.6.2-debug.apk
```

使用 ADB 安装：

```powershell
adb install -r TrueSolarAlarm-v1.6.2-debug.apk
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
TrueSolarAlarm-root-helper-v1.6.2.zip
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
- “响铃与位置”“闹钟铃声”“静默测试与日志”三个入口；
- 当前坐标与计算说明。

### 响铃与位置

点击“响铃与位置”可以修改：

- 经度、纬度；
- 闹钟铃声（也可直接点击主页“闹钟铃声”入口）；
- 闹钟音量（直接联动系统 `STREAM_ALARM`，与 MIUI 音量面板最后一条“闹钟音量”同步）；
- 响铃时是否震动；
- 自动停止时长（0 表示持续响铃，直到手动停止；非 0 会映射到系统时钟原生闹钟的超时关闭机制）。

点击“获取当前精确位置”会即时读取小米指南针最近保存的经纬度；如果没有指南针数据，则读取系统最近一次 `gps/network/fused/passive` 位置。读取成功后自动保存并重新计算当天闹钟，同时在弹窗中显示：

- 最近一次从指南针读取的完整经纬度（十进制与度分秒）、精度、来源和读取时间；
- MIUI 指南针按整角秒截断的显示说明，以及本次实际使用的定位来源（`miui_compass` 或系统最近位置）与重算后的北京时间触发点。

若两者都没有数据，应用会打开系统小米指南针，停留获取位置后返回应用即可自动填入。

### 闹钟铃声

主页“闹钟铃声”入口与“响铃与位置”弹窗中的“闹钟铃声”行指向同一份设置。v1.6.0 起直接读取 MIUI 系统时钟同款铃声（`is_alarm` 与 `is_ringtone` 合并），按系统顺序列出“系统默认闹钟铃声”与 35 个中文系统铃声（如 BB机、白日梦、晨露、风与峡谷、风与风铃、老式闹钟、慢慢起床、萤火虫、冰拿铁、钢片琴等），标题显示“中文名 · 时长”。

点击某个铃声会立即循环试听；切换到另一个铃声、点击确定、取消、返回或关闭弹窗都会先停止上一首。确定后保存铃声 URI 与中文标题；到点响铃由系统时钟原生响铃服务播放所选铃声，打不开时回退系统默认铃声。

### 响铃界面（复用系统时钟）

v1.6.0 起不再使用本应用自建的响铃页，而是把到点请求交给 MIUI 系统时钟原生 `AlarmService`：

1. 应用把所选铃声、震动与自动停止分钟数写入系统时钟可解析的 `Alarm` 数据；响铃音量使用系统当前闹钟音量（`STREAM_ALARM`），触发时不再覆盖；
2. Vector 模块在时钟进程内启动系统原生 `AlarmService`，并让亮屏解锁状态也打开系统原生 `AlarmAlertFullScreenActivity`；
3. 界面、铃声、震动、锁屏/亮屏全屏占满与“上滑关闭闹钟”全部由 MIUI 系统时钟自己负责；
4. 在原生全屏页上滑关闭后，系统 `AlarmService` 同步停止；应用设置的非 0 自动停止分钟数会覆盖系统默认的 10 分钟超时。

如果系统时钟不可用，应用会回退到带“停止闹钟”按钮的前台通知，而不会弹出自建全屏页。

### 静默测试与日志

点击“静默测试与日志”可以选择：

- **立即响铃（人工验收）**：按当前铃声、系统闹钟音量、震动与自动停止配置，立刻打开 MIUI 系统时钟原生响铃全屏页；可像普通系统闹钟一样上滑关闭，用于人工验收；
- **2 分钟后**：安排一次 2 分钟后的静默测试，验证完整的 AlarmManager → Receiver → 前台服务链路；
- **立即自检**：立即启动前台服务并验证通知，同时以 0 增益验证所选铃声可解码启动（静音，不经过闹钟调度）；
- **日志**：查看应用内最近触发记录，包括后台权限配置日志。

静默测试不会播放铃声、不会震动、不会弹全屏页，服务约 8 秒后自动停止；日志会记录 `RINGTONE_START ... muted=true` 以证明所选铃声确实被使用且全程静音。日志文件位置：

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

- 指南针模块挂接小米指南针 `13.2.4.1` 的 `CompassDataManager.updateLocation(Location)`，直接读取传入的 `Location` 经纬度；
- 每次指南针更新位置时，通过显式广播发送给 `com.beike.truesolaralarm`，日志记录 `COMPASS_LOCATION_RECEIVED latitude=... longitude=... accuracyM=...`；
- 应用内的 `CompassLocationReceiver` 将经纬度、精度、时间保存到私有偏好；
- 点击“获取当前精确位置”时会优先使用这份 `miui_compass` 数据，日志记录 `LOCATION_READ_SUCCESS ... provider=miui_compass`；
- 若“响铃与位置”弹窗当前打开，会即时回填并重算闹钟。

> MIUI 指南针界面按整角秒截断显示，应用保存并显示 6 位小数。例如指南针显示北纬 `23°8'32"`、东经 `114°7'12"`，对应应用中的约 `23.142274°`、`114.120206°`；因此界面看起来“少了几位”是截断显示造成的，不是坐标不一致。真太阳时计算只使用经度。

如果未来系统指南针大版本修改了 `updateLocation(Location)` 入口，需要重新对照适配。

---

## 权限、Root 与保活

### 后台自动配置

从 v1.5.0 起，应用不再提供单独的“权限与保活”主页入口或应用内 Root 进度框。打开应用时，如果检测到 Root 未授权、版本升级或通知/定位/精确闹钟权限缺失，会在后台自动执行一次配置，并把过程写入“静默测试与日志 → 日志”。

- 首次在新 Magisk 环境授权时，只需在 Magisk 系统弹窗中点一次“允许”；Magisk 会永久记住该 UID。
- 配置成功后记录 `ROOT_REQUEST_BEGIN` 与 `ROOT_GRANT_SUCCESS`；失败只写 `ROOT_GRANT_FAILED` 日志，不打断界面操作。
- 权限已齐且版本未变化时不会重复调用 `su`，只在每次回到应用时重排下一次闹钟。

授权成功后，应用会自动配置：

- `POST_NOTIFICATIONS`、`ACCESS_FINE_LOCATION`、`ACCESS_COARSE_LOCATION` 等运行时权限；
- `SCHEDULE_EXACT_ALARM`、`USE_FULL_SCREEN_INTENT` AppOp；
- 前台服务、后台运行、悬浮窗及可写的 MIUI AppOp；
- Doze 白名单；
- `/data/adb/service.d/true_solar_alarm_boot.sh` 开机重排脚本；
- Vector 模块启用与 `com.android.deskclock`、`com.miui.compass` 双作用域。

应用升级安装后，如果 MIUI 重置了运行时权限，只要 `root_granted=true` 且版本号变化，启动时会在后台静默重跑 Root 配置，不弹对话框；运行结果同样进入日志。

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
| `ROOT_REQUEST_BEGIN` / `ROOT_GRANT_SUCCESS` | 后台权限配置开始/成功 |
| `ROOT_GRANT_FAILED` | 后台权限配置失败（仅写日志，不影响界面操作） |
| `RINGTONE_LIST_OPENED` / `RINGTONE_SELECTED` | 打开 MIUI 中文闹钟铃声列表/保存所选铃声 |
| `RINGTONE_PREVIEW_START` / `RINGTONE_PREVIEW_STOP` | 试听开始/停止（切换、取消、确定、关闭弹窗） |
| `RINGTONE_START` / `RINGTONE_START_FAILED` | 所选铃声启动（或静默 0 增益验证）/失败回退 |
| `NATIVE_ALARM_TRIGGER_SENT` / `NATIVE_ALARM_DISPATCHED` | 已把响铃请求交给系统时钟原生服务 |
| `NATIVE_ALARM_TRIGGER_FAILED` / `NATIVE_ALARM_UNAVAILABLE` | 系统时钟不可用，回退到前台通知 |
| `BOOT_OR_UPDATE` | 收到开机或应用更新广播 |
| `TEST_ALARM_FIRED` | 测试触发 |
| `RINGING_SERVICE_START` / `SILENT_TEST_STOPPED` | 前台服务启动/静默测试停止 |
| `USER_CLICK_RING_NOW` | 用户在“静默测试与日志”点击“立即响铃（人工验收）” |
| `SYSTEM_ALARM_VOLUME_SET` | 应用音量滑块已写入系统 `STREAM_ALARM` 音量 |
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
RINGTONE_START uri=... title=... fallback=false muted=true
RINGING_SERVICE_START silent=true silentTestMutedPlayback=true autoStopMs=8000
SILENT_TEST_STOPPED
```

也可以用 ADB 直接触发静默测试广播：

```powershell
adb shell su -c "am broadcast -a com.beike.truesolaralarm.TEST_FIRE -n com.beike.truesolaralarm/.AlarmReceiver"
```

测试 Action 默认按静默处理，不会外放响铃或震动；所选铃声以 0 增益启动，仅用于验证解码与播放器链路。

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
│       │   ├── RingingService.kt          # 前台通知与静默测试服务
│       │   ├── AlarmRingtone.kt           # MIUI 中文闹钟铃声列表与所选铃声解析
│       │   ├── NativeSystemAlarm.kt       # 调用 MIUI 系统时钟原生响铃服务
│       │   ├── BootReceiver.kt            # 开机/更新自动重排
│       │   ├── GpsLocator.kt              # 指南针/最近位置读取
│       │   ├── CompassLocationReceiver.kt # 接收指南针广播
│       │   ├── RootGranter.kt             # Root 权限与保活配置
│       │   ├── Prefs.kt                   # 偏好设置
│       │   └── xposed/
│       │       ├── ClockEntryHook.kt      # 系统时钟菜单入口与原生响铃调度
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
| 桌面找不到应用图标 | v1.4.1 起已移除桌面 `MAIN/LAUNCHER` 入口 | 从系统时钟“闹钟”页三点菜单进入“真太阳时” |
| 时钟三点菜单没有“真太阳时” | Vector 模块未启用、作用域缺失或时钟进程未重启 | 确认作用域包含 `com.android.deskclock`、`com.miui.compass`，强制停止时钟或重启手机 |
| 指南针界面坐标与应用小数看起来对不上 | MIUI 指南针按整角秒截断显示，应用保存 6 位小数并显示来源与读取时间 | 打开“响铃与位置”查看“上次读取小米指南针”一行，或看日志 `COMPASS_LOCATION_RECEIVED` 与 `LOCATION_READ_SUCCESS ... provider=miui_compass` |
| 主页找不到“权限与保活” | v1.5.0 起权限配置完全在后台自动执行，结果只写日志 | 打开“静默测试与日志 → 日志”查看 `ROOT_REQUEST_BEGIN` / `ROOT_GRANT_SUCCESS` |
| 找不到铃声/音乐选择 | 铃声入口为主页“闹钟铃声”，也位于“响铃与位置”弹窗中 | 点击后从 MIUI 系统中文铃声列表选择，点击即试听，确定即保存 |
| 响铃时没有本应用自建的全屏页 | v1.6.0 起改用系统时钟原生的 `AlarmAlertFullScreenActivity` | 确认 Vector 模块启用且作用域包含 `com.android.deskclock`；响铃后全屏显示，上滑即可关闭并停止 `AlarmService` |
| 响铃后如何手动关闭 | 系统原生响铃页上滑关闭；或点击系统通知中的“关闭闹钟” | 两种方式都会停止系统 `AlarmService`；应用设置的自动停止分钟数也通过系统闹钟超时生效 |
| 获取位置后显示 `last:network` 而非 `miui_compass` | 小米指南针尚未刷新过位置 | 打开系统指南针等经纬度出现，返回应用再点击获取；弹窗会显示最近一次指南针广播的时间和精度 |
| 点击定位时仍担心弹 Root 框 | 该路径已移除 Root 请求 | v1.4.1 起定位只读指南针/系统最近位置，不再触发 `su` |
| 升级安装后权限消失 | MIUI 在 `adb install -r` 后重置运行时权限 | 应用启动时会自动后台静默重跑 Root 配置并把结果写入日志；也可执行 `root-helper/setup-root.ps1` |
| 重启后没有自动重排 | `service.d` 脚本未写入或未生效 | 检查 `/data/adb/service.d/true_solar_alarm_boot.sh` 是否存在且为 755，查看日志 `BOOT_OR_UPDATE` |
| 到点没有响铃 | 精确闹钟权限、后台限制、Doze 或 MIUI 自启动被限制，或所选铃声不可读 | 确认 `SCHEDULE_EXACT_ALARM allow`、Doze 白名单、电池无限制；查看日志 `RINGTONE_START` / `RINGTONE_START_FAILED` 与 `ALARM_FIRED` |
| 触发时间与预期不同 | 坐标错误、系统日期/时间错误或误改了时区 | 在“响铃与位置”确认经纬度，检查主页时间推导，确认系统日期时间正确 |
| 指南针 hook 没有收到新广播 | 小米指南针版本更新导致方法变化，或 Vector 作用域未包含指南针 | 查看应用日志是否有新的 `COMPASS_LOCATION_RECEIVED`，并确认作用域与 `CompassDataManager.updateLocation(Location)` 适配 |

---

## 更新日志与发布

- [CHANGELOG.md](CHANGELOG.md)
- [v1.6.2 发布说明](docs/RELEASE-v1.6.2.md)
- [v1.6.1 发布说明](docs/RELEASE-v1.6.1.md)
- [v1.6.0 发布说明](docs/RELEASE-v1.6.0.md)
- [v1.5.0 发布说明](docs/RELEASE-v1.5.0.md)
- [v1.4.1 发布说明](docs/RELEASE-v1.4.1.md)
- [Releases](../../releases)

当前版本的关键变化：

- 主页“每日闹钟”标题后直接显示 `每日闹钟 · 明天比今天晚 N 秒` 或 `每日闹钟 · 明天比今天早 N 秒`，按日历上的今天与明天各自的 23:00 真太阳时对应北京时间计算，四舍五入到整数秒；
- 应用内音量滑块直接联动并显示系统闹钟音量（`STREAM_ALARM`），与 MIUI 音量面板最后一条闹钟音量保持一致；触发响铃时不再用应用旧值覆盖系统音量；
- “静默测试与日志”新增“立即响铃（人工验收）”，点击后立即调用 MIUI 系统时钟原生响铃全屏页，可手动上滑关闭；
- 响铃继续复用 MIUI 系统时钟原生 `AlarmService` 与全屏 `AlarmAlertFullScreenActivity`，亮屏解锁与锁屏均全屏占满；
- 自动停止分钟数映射到系统原生闹钟超时机制，0 表示持续响铃。