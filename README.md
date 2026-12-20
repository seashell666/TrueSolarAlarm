# 博罗真太阳时闹钟

包名：`com.beike.truesolaralarm`  
目标：每天在广东省惠州市博罗县（默认东经 `114.28°`、北纬 `23.17°`）当地**真太阳时 23:00（晚上 11 点）**触发。

> 注意：不是北京时间 23:00，也不是上午 11:00。中国统一使用 UTC+8，但博罗经度比东八区标准子午线 120°E 偏西，且每天还有均时差修正。

当前版本 **v1.4.1**：桌面隐藏图标，唯一入口是 MIUI 系统时钟“闹钟”页右上角三点菜单里的“真太阳时”（位于“设置”上一行）；定位改为通过 Vector 作用域读取小米指南针最近经纬度，即时回填、不搜星、不弹 Root 弹窗。

---

## 1. 方案对比与最终选择

| 方案 | 优点 | 主要问题 | 结论 |
|---|---|---|---|
| **A. 原生 Android App + AlarmManager** | 可精确计算 EoT；可用 `setAlarmClock()`；支持通知、全屏页、铃声、震动、开机重排和日志；可维护 | 需处理 Android 12+ 精确闹钟权限和 MIUI 保活 | **采用** |
| B. Magisk 模块 + root shell 脚本 | root 权限强，可做授权、Doze 白名单、开机补偿 | shell 不适合持续响铃、全屏闹钟页、音量/震动/通知和动态日历计算；只做调度核心容易被系统限制且难验收 | **仅作为辅助** |
| C. Vector 自动化 | 若 Vector 是成熟自动化工具，可做触发动作 | 目前不能假设它具备每日 EoT 重算、精确闹钟、持续响铃和重启恢复能力；公开资料更接近 Xposed/模块框架，真机包名和能力仍需确认 | **不作为核心** |

最终架构：

1. Kotlin App 用 NOAA 太阳公式计算每天的北京时间触发点。
2. 使用 `AlarmManager.setAlarmClock()` 注册下一次一次性闹钟；触发后再计算并注册下一天，避免重复闹钟间隔无法跟随 EoT 漂移。
3. `AlarmReceiver` 启动前台 `RingingService`，循环播放闹钟铃声并震动，直到用户手动停止。
4. 开机、应用更新、时间/时区/日期变化、精确闹钟权限恢复后自动重排；MIUI 拦截第三方开机广播时，由 Magisk `service.d` 脚本在开机后显式唤起 `BootReceiver`。
5. 同一 APK 也是 Vector/Xposed 模块：作用域 `com.android.deskclock` 挂接系统时钟菜单，作用域 `com.miui.compass` 读取指南针最近经纬度并广播给闹钟应用。
6. Magisk/root 只负责授权、Doze 白名单、开机后补授权与重排，不承担时间计算。

---

## 2. 计算口径

定义：

- 经度修正：

\[
C_{lon}=4\times(114.28-120)=-22.88\text{ 分钟}
\]

- 均时差：

\[
EoT=\text{真太阳时}-\text{平太阳时}
\]

代码使用 NOAA 高精度太阳坐标公式计算 EoT，单位为分钟。

关系：

\[
\text{真太阳时}=\text{北京时间}+C_{lon}+EoT
\]

因此目标真太阳时 23:00 对应的北京时间为：

\[
\text{北京时间}=23:00-C_{lon}-EoT
\]

以 **2026-12-20** 为例：

- EoT：约 `+2.349127` 分钟；
- 经度修正：`-22.880000` 分钟；
- 总修正：`-20.530873` 分钟；
- 对应北京时间：`2026-12-20 23:20:31.852 +08:00`；
- epoch 毫秒：`1797780031852`。

计算固定使用 `Asia/Shanghai`，即使用户把手机系统时区改成其他地区，也不会改变博罗的北京时间排程。

---

## 3. 文件树

```text
TrueSolarAlarm/
├── settings.gradle
├── build.gradle
├── gradle.properties
├── local.properties
├── README.md
├── app/
│   ├── build.gradle
│   ├── proguard-rules.pro
│   ├── libs/xposed-api-stub.jar（compileOnly）
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── assets/xposed_init
│       │   ├── java/com/beike/truesolaralarm/
│       │   │   ├── App.kt
│       │   │   ├── Prefs.kt
│       │   │   ├── AlarmLog.kt
│       │   │   ├── SolarTimeCalculator.kt
│       │   │   ├── AlarmScheduler.kt
│       │   │   ├── AlarmReceiver.kt
│       │   │   ├── RingingService.kt
│       │   │   ├── AlarmAlertActivity.kt
│       │   │   ├── MainActivity.kt
│       │   │   ├── GpsLocator.kt
│       │   │   ├── CompassLocationReceiver.kt
│       │   │   ├── RootGranter.kt
│       │   │   ├── BootReceiver.kt
│       │   │   ├── RescheduleReceiver.kt
│       │   │   ├── AlarmPermissionReceiver.kt
│       │   │   └── xposed/
│       │   │       ├── ClockEntryHook.kt
│       │   │       └── CompassLocationHook.kt
│       │   └── res/
│       │       ├── values/colors.xml
│       │       ├── values/strings.xml
│       │       ├── values/themes.xml
│       │       ├── values/arrays.xml（Vector 双作用域）
│       │       ├── drawable/*.xml
│       │       └── mipmap-anydpi-v26/*.xml
│       └── test/java/com/beike/truesolaralarm/
│           └── SolarTimeCalculatorTest.kt
└── root-helper/
    ├── setup-root.ps1
    ├── setup-root.sh
    └── magisk-module/
        ├── module.prop
        ├── service.sh
        └── META-INF/com/google/android/
            ├── update-binary
            └── updater-script
```

---

## 4. 编译

本机已验证环境：

- JDK 17：`C:\windows软件编译\jdk17`
- Android SDK：`C:\windows软件编译\android-sdk`
- Gradle 8.7
- `compileSdk 34`、`minSdk 26`、`targetSdk 34`

PowerShell 编译命令：

```powershell
$root = 'C:\Users\Administrator\Doubao\chats\2026-12-20\new-chat\TrueSolarAlarm'
$env:JAVA_HOME = 'C:\windows软件编译\jdk17'
$env:ANDROID_HOME = 'C:\windows软件编译\android-sdk'
$env:ANDROID_SDK_ROOT = 'C:\windows软件编译\android-sdk'
$gradle = 'C:\Users\Administrator\.gradle\wrapper\dists\gradle-8.7-bin\bhs2wmbdwecv87pi65oeuq5iu\gradle-8.7\bin\gradle.bat'

Set-Location $root
& $gradle :app:assembleDebug :app:testDebugUnitTest --no-daemon
```

产物：

```text
app\build\outputs\apk\debug\app-debug.apk
```

---

## 5. 安装与 root 授权

ADB 路径：

```powershell
C:\windows软件编译\android-sdk\platform-tools\adb.exe
```

安装：

```powershell
adb install -r "C:\Users\Administrator\Doubao\chats\2026-12-20\new-chat\TrueSolarAlarm\TrueSolarAlarm-v1.4.1-debug.apk"
```

安装后桌面不会出现应用图标；请在 Vector 中启用模块并设置双作用域（见第 9 节），然后从系统时钟“闹钟”页右上角三点菜单的“真太阳时”进入。

### 首次启动的 Root 授权

v1.4.1 首次启动时，应用会在需要时自动执行 `su` 并显示“正在请求 Root，请在 Magisk 弹窗中允许…”；此时 Magisk 会弹出唯一的超级用户确认框，选择允许即可。之后 Magisk 会永久记住该 UID，再次执行 Root 配置不再弹窗。

授权成功后 App 会自动执行：

- `pm grant ... POST_NOTIFICATIONS`、`ACCESS_FINE_LOCATION`、`ACCESS_COARSE_LOCATION` 等运行时权限
- `appops ... SCHEDULE_EXACT_ALARM allow`
- Android 14+ 的 `USE_FULL_SCREEN_INTENT` AppOps
- 前台服务、后台运行、悬浮窗与可写 MIUI AppOp
- Doze 白名单
- 写入 `/data/adb/service.d/true_solar_alarm_boot.sh` 开机重排脚本
- 启用 Vector 模块并设置 `com.android.deskclock/0 com.miui.compass/0` 作用域

升级安装后如果 MIUI 重置了运行时权限，只要 `root_granted=true` 且版本号变化，应用启动时会在后台静默重跑上述配置，不显示任何对话框；点击“获取当前精确位置”本身不会触发 Root 请求。

如果第一次误点拒绝 Magisk 弹窗，可回到“权限与保活”点击“重新执行 Root 一键配置”再次请求。

> Android 的安全模型不允许普通 App 在没有第一次人工确认的情况下静默给自己授予 Root。若新机未连接电脑，第一次 Magisk 弹窗仍必须在手机上点“允许”。

### 电脑端脚本授权

手机允许 USB 调试后，也可以执行 root 授权脚本：

```powershell
powershell -ExecutionPolicy Bypass -File .\root-helper\setup-root.ps1
```

脚本会补授运行时权限与 AppOps、加入 Doze 白名单、配置 Vector 双作用域，并写入 `/data/adb/service.d/true_solar_alarm_boot.sh` 开机广播脚本。核心命令包括：

```powershell
adb shell
su
pm grant com.beike.truesolaralarm android.permission.POST_NOTIFICATIONS
pm grant com.beike.truesolaralarm android.permission.ACCESS_FINE_LOCATION
appops set com.beike.truesolaralarm SCHEDULE_EXACT_ALARM allow
appops set com.beike.truesolaralarm USE_FULL_SCREEN_INTENT allow
cmd deviceidle whitelist +com.beike.truesolaralarm
/data/adb/lspd/cli modules enable com.beike.truesolaralarm
/data/adb/lspd/cli scope set com.beike.truesolaralarm com.android.deskclock/0 com.miui.compass/0
```

验证：

```powershell
adb shell appops get com.beike.truesolaralarm SCHEDULE_EXACT_ALARM
adb shell dumpsys deviceidle whitelist | findstr truesolaralarm
adb shell dumpsys alarm | findstr /i truesolaralarm
adb shell su -c "ls -l /data/adb/service.d/true_solar_alarm_boot.sh"
```

### Magisk 开机补授权模块

`TrueSolarAlarm-root-helper-v1.4.1.zip` 由 `root-helper/magisk-module` 按模块根目录打包，在 Magisk 的“模块 → 从本地安装”中选择并重启。模块只做：

- 开机等待系统启动完成；
- 补通知、定位、震动等权限与精确闹钟 AppOps；
- Android 14+ 补全屏 Intent AppOps；
- 允许后台运行、悬浮窗与可写 MIUI AppOp；
- 加入 Doze 白名单；
- 启用 Vector 模块并设置时钟、指南针双作用域；
- 等待开机完成后写入并执行 `BOOT_COMPLETED` 显式广播，重排精确闹钟。

它不计算太阳时，不替代 App 内的 `AlarmManager`，也不会让主 App 自动获得 `su` 权限；主 App 的 Root 授权仍由 Magisk 超级用户策略管理。

---

## 6. MIUI/HyperOS 必须人工确认的设置

ADB/root 不能保证所有 MIUI 私有开关都可写，以下需要在手机上确认：

1. **设置 → 应用设置 → 应用管理 → 真太阳闹钟**
   - 自启动：允许。
   - 电池省电策略：无限制。
   - 闹钟和提醒：允许。
   - 通知：允许，尤其是锁屏通知、横幅、全屏通知/悬浮通知。
2. **最近任务**
   - 打开最近任务，长按应用卡片或点菜单，加锁，避免一键清理。
3. **锁屏显示**
   - 允许锁屏显示、显示在其他应用上层/后台弹出界面。
4. **声音与震动**
   - 系统闹钟音量不能为 0；App 内音量是在闹钟音频流上再乘配置比例。
   - 如开启勿扰，需允许闹钟类通知/闹钟声音穿透。
5. **MIUI 神隐/省电/睡眠模式**
   - 关闭对该应用的深度休眠、睡眠待机优化或自动清理。
6. 重启后不要立刻一键清理；等待 `BOOT_COMPLETED` 后 App 会自动重排。

“权限与保活”弹窗内保留“MIUI 权限页（仅 Root 失败时备用）”和“应用详情（备用）”入口，MIUI 页面组件名可能随版本变化；跳转失败时手动进入上述路径。

---

## 7. 测试与验收

### 7.1 计算单元测试

已包含 `SolarTimeCalculatorTest`，锁定 2026-12-20 的结果：

- 经度修正 `-22.88` 分钟；
- EoT 约 `+2.349` 分钟；
- 北京时间 `2026-12-20 23:20:31.852 +08:00`，允许 2 秒测试误差；
- 当天时间已过时自动排到次日；
- 固定使用 `Asia/Shanghai`。

测试报告：

```text
app\build\reports\tests\testDebugUnitTest\index.html
```

### 7.2 查看 App 内排程

打开 App，检查首页是否显示：

- 下一次北京时间；
- 日期；
- 经度修正；
- EoT；
- epoch 时间戳；
- 精确闹钟权限状态；
- 最近日志。

日志文件：

```text
/storage/emulated/0/Android/data/com.beike.truesolaralarm/files/true_solar_alarm.log
```

也可通过 ADB：

```powershell
adb shell cat /storage/emulated/0/Android/data/com.beike.truesolaralarm/files/true_solar_alarm.log
adb logcat -s TrueSolarAlarm
```

### 7.3 静默触发测试

为避免开发验收时突然响铃，App 的测试按钮默认是**静默测试**：只验证 AlarmManager、BroadcastReceiver、前台服务和日志，不播放铃声、不震动、不弹全屏闹钟页，约 8 秒后自动停止。

1. App 内点“2 分钟后静默测试（不响铃）”。
2. 等待触发，日志应出现：
   - `SCHEDULE_TEST`，且 `silent=true`；
   - `TEST_ALARM_FIRED`，且 `silent=true`；
   - `RINGING_SERVICE_START silent=true autoStopMs=8000`；
   - `SILENT_TEST_STOPPED`。
3. 正式每日闹钟触发时仍会正常响铃、震动并显示全屏页；手动响铃验收请在确认环境和音量后另行触发。

也可用 root 直接广播；未显式传 `silent_test` 时，测试 Action 也会默认按静默处理：

```powershell
adb shell su -c "am broadcast -a com.beike.truesolaralarm.TEST_FIRE -n com.beike.truesolaralarm/.AlarmReceiver"
```

### 7.4 Doze 测试

安排 2 分钟测试闹钟后执行：

```powershell
adb shell dumpsys deviceidle force-idle
```

等待触发。`setAlarmClock()` 属于系统闹钟级调度，应能唤醒；若使用的是无精确权限的降级 `setAndAllowWhileIdle()`，Doze 下可能延迟，不能满足 1 分钟误差，因此必须确认 `SCHEDULE_EXACT_ALARM allow` 或 `USE_EXACT_ALARM` 生效。

v1.4.1 在 `f2cf833f` 上实测：`dumpsys deviceidle` 为 `mForceIdle=true / mState=IDLE` 时，2 分钟静默测试计划 `21:20:43.395`、实际 `21:20:43.420`，偏差 `25ms`，完整记录 `TEST_ALARM_FIRED`、`RINGING_SERVICE_START`、`SILENT_TEST_STOPPED`。

### 7.5 重启测试

```powershell
adb reboot
```

重启完成后等待约 30–40 秒，查看日志是否有：

```text
BOOT_OR_UPDATE action=android.intent.action.BOOT_COMPLETED
SCHEDULE_NEXT reason=boot:android.intent.action.BOOT_COMPLETED
```

并检查：

```powershell
adb shell dumpsys alarm | findstr /i truesolaralarm
```

MIUI 可能拦截第三方应用的 `BOOT_COMPLETED`。v1.4.1 通过 `/data/adb/service.d/true_solar_alarm_boot.sh` 在 `sys.boot_completed=1` 后等待 8 秒显式广播给 `BootReceiver`；`f2cf833f` 隔离重启后未手动补广播，日志和 `AlarmManager` 均自动恢复。

### 7.6 时间/时区变化测试

修改系统时间或时区后，App 应收到 `TIME_SET` / `TIMEZONE_CHANGED` / `DATE_CHANGED` 并重新计算。注意：本 App 计算固定使用中国标准时间，改时区不会改变理论北京时间触发点，但改系统时钟会影响 AlarmManager 的绝对时间调度，因此收到时间变化广播后必须重排。

---

## 8. 常见失败原因与修复

| 现象 | 原因 | 修复 |
|---|---|---|
| 到点没响，日志没有 `ALARM_FIRED` | 精确闹钟权限未给、MIUI 杀后台、Doze 延迟 | 授予 `SCHEDULE_EXACT_ALARM`，电池无限制，允许自启动，加入 Doze 白名单，最近任务加锁 |
| 触发时间差几十秒以上 | 使用了非精确降级调度，或系统时间不准 | 确认 `setAlarmClock()` 路径；开启自动网络时间；检查日志中的 `exactAlarmAllowed` |
| 只震动/通知，没有铃声 | 闹钟音量为 0、通知渠道被关、铃声资源异常 | 调大系统闹钟音量，允许通知，查看 `RINGTONE_START_FAILED` |
| 锁屏不显示全屏页 | MIUI 锁屏显示/后台弹出/全屏通知被禁 | 手动允许锁屏显示、后台弹出界面和全屏通知 |
| 重启后不恢复 | 自启动被 MIUI 拦截或 Magisk 模块未生效 | 打开自启动；安装 root helper 模块或确认 `/data/adb/service.d/true_solar_alarm_boot.sh` 存在且可执行；查看 `BOOT_OR_UPDATE` 日志 |
| 时钟三点菜单没有“真太阳时” | Vector 模块未启用、作用域缺失或时钟进程未重启 | 确认作用域为 `com.android.deskclock` 与 `com.miui.compass`；强制停止时钟后重新打开，或重启手机 |
| 获取位置后显示 `last:network` 而不是 `miui_compass` | 小米指南针尚未在本机刷新过位置 | 打开一次系统指南针等待经纬度出现，再回到“响铃与位置”点击获取；之后会优先使用指南针最近位置 |
| 安装失败 | 签名不一致或旧包冲突 | `adb uninstall com.beike.truesolaralarm` 后重装（会清除本地配置） |
| ADB 显示 `unauthorized` | 手机未允许 USB 调试 RSA 授权 | 手机屏幕勾选“一律允许”并确定；必要时撤销 USB 调试授权后重插 |
| EoT 符号看起来反了 | 混淆“真太阳时-平太阳时”和“平太阳时-真太阳时” | 本项目统一使用 `EoT = 真太阳时 - 平太阳时`，北京时间公式为 `23:00 - 经度修正 - EoT` |

---

## 9. Vector 模块、系统时钟入口与 Magisk 模块

v1.4.1 起，`com.beike.truesolaralarm` 同时是普通 Android App 和 Vector/Xposed 模块：APK 内含 `assets/xposed_init` 与 `xposedmodule` 元数据，会出现在 Vector 模块列表中。

### Vector 配置

1. 在 Vector 中启用 `com.beike.truesolaralarm`。
2. 作用域同时勾选：
   - `com.android.deskclock`：在系统时钟“闹钟”页右上角三点菜单加入“真太阳时”入口；
   - `com.miui.compass`：读取小米指南针最近一次经纬度并广播给闹钟应用。
3. 作用域修改后强制停止系统时钟与指南针，或重启手机生效。
4. 命令行可验证：

```powershell
adb shell su -c "/data/adb/lspd/cli modules ls"
adb shell su -c "/data/adb/lspd/cli scope get com.beike.truesolaralarm"
```

### 系统时钟菜单入口

- 桌面图标已移除，APK 不再声明 `MAIN/LAUNCHER`；`cmd package resolve-activity --brief -c android.intent.category.LAUNCHER com.beike.truesolaralarm` 应返回 `No activity found`。
- 打开系统时钟 → “闹钟”页 → 右上角三点菜单，可见顺序为“作息管理 → 生活早报（若系统显示）→ 真太阳时 → 设置”；点击“真太阳时”直接打开 `MainActivity`。
- 已适配两种 MIUI 时钟菜单：时钟 15.37.0 的 `TabNavigatorContentFragment` 与时钟 13.63.0 的 `DeskClockTabActivity`。旧版时钟可能自行隐藏“生活早报”，此时可见顺序为“作息管理 → 真太阳时 → 设置”。
- 菜单排序通过“记录设置项属性 → 移除设置项 → 加入真太阳时 → 以原 ID/属性加回设置”实现，因为 MIUIX `MenuItemImpl.mOrdering` 为 final 且相同 order 会追加到末尾。

### 指南针经纬度

- `CompassLocationHook` 挂接小米指南针 `13.2.4.1` 的 `CompassDataManager.updateLocation(Location)`；每次指南针更新位置时广播 `com.beike.truesolaralarm.LOCATION_FROM_COMPASS`。
- `CompassLocationReceiver` 将经纬度、精度、时间保存到应用私有偏好；若“响铃与位置”弹窗正打开，会即时回填、保存并重排。
- `GpsLocator` 不再调用 `requestSingleUpdate` 搜星：优先读取 `miui_compass` 最近定位，没有时遍历系统 `gps/network/fused/passive` 的 `getLastKnownLocation`；两者都为空时才打开系统指南针并提示返回自动填入。
- 指南针 hook 仅在两台小米 11 的 `13.2.4.1` 上验证；未来系统指南针若修改该入口，需要重新对照适配。

### Magisk 模块

Magisk 底部“模块”页只显示通过 zip 刷入的 Magisk 模块；开机补授权与重排可刷入 `TrueSolarAlarm-root-helper-v1.4.1.zip`。主 App 的 Root 授权由 Magisk 超级用户策略管理，首次仍需人工允许一次。
