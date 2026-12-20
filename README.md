# 博罗真太阳时闹钟

包名：`com.beike.truesolaralarm`  
目标：每天在广东省惠州市博罗县（默认东经 `114.28°`、北纬 `23.17°`）当地**真太阳时 23:00（晚上 11 点）**触发。

> 注意：不是北京时间 23:00，也不是上午 11:00。中国统一使用 UTC+8，但博罗经度比东八区标准子午线 120°E 偏西，且每天还有均时差修正。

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
4. 开机、应用更新、时间/时区/日期变化、精确闹钟权限恢复后自动重排。
5. Magisk/root 只负责授权、Doze 白名单和开机后补授权，不承担时间计算。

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
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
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
│       │   │   ├── BootReceiver.kt
│       │   │   ├── RescheduleReceiver.kt
│       │   │   └── AlarmPermissionReceiver.kt
│       │   └── res/
│       │       ├── values/colors.xml
│       │       ├── values/strings.xml
│       │       ├── values/themes.xml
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
adb install -r "C:\Users\Administrator\Doubao\chats\2026-12-20\new-chat\TrueSolarAlarm\app\build\outputs\apk\debug\app-debug.apk"
```

### 首次启动的 Root 授权

v1.1.0 及以上版本首次启动时会先申请通知权限，随后弹出 Root 授权说明。点击“立即请求”后，App 会主动执行 `su`，此时 Magisk 才会显示超级用户授权弹窗。

在 Magisk 弹窗中选择允许；如果有“记住授权/永久允许”选项，请勾选。授权成功后 App 会自动执行：

- `pm grant ... POST_NOTIFICATIONS`
- `appops ... SCHEDULE_EXACT_ALARM allow`
- Android 14+ 的 `USE_FULL_SCREEN_INTENT` AppOps
- 后台运行 AppOps
- Doze 白名单

如果第一次误点拒绝，Magisk 的“超级用户”列表可能仍不会保留该应用；回到 App 点击“重新执行 Root 授权/权限修复”即可再次触发 `su`。

> Android 的安全模型不允许普通 App 在没有第一次人工确认的情况下静默给自己授予 Root。若新机未连接电脑且没有预装 Magisk 辅助模块，第一次 Magisk 弹窗仍必须在手机上点“允许”。

### 电脑端脚本授权

手机允许 USB 调试后，也可以执行 root 授权脚本：

```powershell
powershell -ExecutionPolicy Bypass -File .\root-helper\setup-root.ps1
```

或手动执行：

```powershell
adb shell
su
pm grant com.beike.truesolaralarm android.permission.POST_NOTIFICATIONS
appops set com.beike.truesolaralarm SCHEDULE_EXACT_ALARM allow
appops set com.beike.truesolaralarm USE_FULL_SCREEN_INTENT allow
cmd deviceidle whitelist +com.beike.truesolaralarm
```

验证：

```powershell
adb shell appops get com.beike.truesolaralarm SCHEDULE_EXACT_ALARM
adb shell dumpsys deviceidle whitelist | findstr truesolaralarm
adb shell dumpsys alarm | findstr /i truesolaralarm
```

### Magisk 开机补授权模块

将 `root-helper/magisk-module` 目录内的文件按模块根目录打包成 zip，在 Magisk 的“模块 → 从本地安装”中选择并重启。模块只做：

- 开机等待系统启动完成；
- 补通知权限；
- 补精确闹钟 AppOps；
- Android 14+ 补全屏 Intent AppOps；
- 允许后台运行；
- 加入 Doze 白名单。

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

App 内也提供“MIUI 自启动设置”“电池不优化”“应用详情”快捷按钮，但 MIUI 页面组件名可能随版本变化；跳转失败时手动进入上述路径。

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

### 7.5 重启测试

```powershell
adb reboot
```

重启完成后等待约 30 秒，查看日志是否有：

```text
BOOT_OR_UPDATE action=android.intent.action.BOOT_COMPLETED
SCHEDULE_NEXT reason=boot:...
```

并检查：

```powershell
adb shell dumpsys alarm | findstr /i truesolaralarm
```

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
| 重启后不恢复 | 自启动被 MIUI 拦截或 Magisk 模块未生效 | 打开自启动；安装 root helper 模块；查看 `BOOT_OR_UPDATE` 日志 |
| 安装失败 | 签名不一致或旧包冲突 | `adb uninstall com.beike.truesolaralarm` 后重装（会清除本地配置） |
| ADB 显示 `unauthorized` | 手机未允许 USB 调试 RSA 授权 | 手机屏幕勾选“一律允许”并确定；必要时撤销 USB 调试授权后重插 |
| EoT 符号看起来反了 | 混淆“真太阳时-平太阳时”和“平太阳时-真太阳时” | 本项目统一使用 `EoT = 真太阳时 - 平太阳时`，北京时间公式为 `23:00 - 经度修正 - EoT` |

---

## 9. Vector / Magisk 模块列表说明

**安装普通 APK 后，它不会出现在 Vector 的模块列表，也不会出现在 Magisk 的“模块”列表。**

- 本项目主程序是独立 Android App，不是 Xposed/LSPosed/Vector 模块，没有声明 Xposed 入口，因此不需要在 Vector 或 LSPosed 中勾选作用域。
- Magisk 底部的“模块”页只显示通过 zip 刷入的 Magisk 模块；如需开机补授权，请单独打包并安装 `root-helper/magisk-module`。
- Magisk 的“超级用户”页只有在 App 第一次执行 `su` 并触发授权请求后才会出现该 App。v1.1.0 已在 App 内加入主动请求按钮和首次启动引导。
- 如果 Vector 本身是自动化工具而不是 Xposed 管理器，它也不是本闹钟的必需依赖；无需在 Vector 中给本 App 配置作用域。

当前没有把 Vector 作为调度核心。原因是尚未在真机上确认它是自动化 App、Magisk 模块还是 Xposed/LSPosed 类框架，也不能确认它是否支持：

- 按日期运行 NOAA 级 EoT 计算；
- `setAlarmClock()` 级精确调度；
- 锁屏全屏闹钟和持续响铃；
- 开机/更新/时间变化后恢复；
- 可核验的本地触发日志。

ADB 授权后可通过包管理器进一步确认：

```powershell
adb shell pm list packages | findstr /i "vector lsposed magisk"
```

即使 Vector 可用于执行动作，也建议由本 App 负责计算和精确调度，Vector/Magisk 只做环境授权或辅助保活。
