# 更新日志

## v1.6.2 — 2026-12-26

### 每日闹钟后显示明天变化量

- 主页“每日闹钟”标题改为单行显示 `每日闹钟 · 明天比今天晚 N 秒` 或 `每日闹钟 · 明天比今天早 N 秒`，与开关左侧对齐，下方“触发后响铃、震动并显示提醒”不变。
- 计算口径为日历上的今天与明天各自的 23:00 真太阳时对应北京时间之差，四舍五入到整数秒；数值与单位之间保留空格。

## v1.6.1 — 2026-12-21

### 音量滑块联动系统闹钟音量

- “响铃与位置”弹窗的音量滑块改为直接读取并写入系统 `STREAM_ALARM`（`AudioManager.getStreamMaxVolume` / `getStreamVolume` / `setStreamVolume`）；拖动即同步调整手机音量面板最后一条带闹钟图标的系统闹钟音量，标签改为“音量（系统闹钟）”。
- 主页摘要实时读取系统 `STREAM_ALARM` 百分比；应用内旧 `volume` 偏好不再覆盖真实响铃音量。
- `NativeSystemAlarm` 触发时不再调用 `applyAlarmVolume` 写入旧音量比例，只记录当前 `systemAlarmVolumePercent`；`RingingService` 非静默回退也交由系统 `STREAM_ALARM` 决定，仅静默自检时压到 0。
- `AndroidManifest.xml` 增加 `MODIFY_AUDIO_SETTINGS` 权限；拖动结束写日志 `SYSTEM_ALARM_VOLUME_SET`。

### 静默测试与日志：立即响铃（人工验收）

- 重做“静默测试与日志”弹窗：顶部新增“立即响铃（人工验收）”，点击后通过 `ACTION_TEST_FIRE` 非静默测试链路复用 `NativeSystemAlarm` 立即启动 MIUI 系统时钟原生 `AlarmService` 与全屏 `AlarmAlertFullScreenActivity`，可像普通系统闹钟一样手动上滑关闭。
- 保留“立即自检”“2 分钟后”“日志”三个静默测试/日志入口；点击操作写日志 `USER_CLICK_RING_NOW`。

### 真机验证（f2cf833f）

- `testDebugUnitTest` 与 `assembleDebug` 通过，产物 versionCode 11 / versionName 1.6.1；`adb install -r` 成功。
- 系统 `STREAM_ALARM` 为 15/15 时弹窗显示 100%；拖动到 6/15 后界面显示 40%，`cmd media_session volume --stream 4 --get` 同时返回 `volume is 6 in range [1..15]`，日志 `SYSTEM_ALARM_VOLUME_SET index=6 max=15 percent=40`；取消弹窗后偏好 `volume` 保持 0.85 未被改写。
- 将系统闹钟音量临时设为 1 后点击“立即响铃（人工验收）”：日志依次出现 `USER_CLICK_RING_NOW`、`TEST_ALARM_FIRED ... silent=false`、`NATIVE_ALARM_TRIGGER_SENT ... systemAlarmVolumePercent=7`、`NATIVE_ALARM_DISPATCHED`；前台窗口切换到系统时钟 `AlarmAlertFullScreenActivity`，全屏显示“真太阳时 23:00 / 滑动关闭闹钟”。
- 上滑关闭后前台回到 `MainActivity`，系统时钟 `AlarmService` 已停止；恢复系统 `STREAM_ALARM` 为 15 后重新进入主页，摘要显示“音量 100% · 震动 · 1 分钟自停”。

## v1.6.0 — 2026-12-21

### 复用系统时钟原生响铃界面

- 删除自建 `AlarmAlertActivity`；响铃时通过新增的 `NativeSystemAlarm` 把铃声、震动、音量与自动停止分钟数写入系统 `Alarm` 数据，交给 MIUI 系统时钟原生 `AlarmService` 播放。
- Vector 模块在时钟进程内启动原生 `AlarmService`，并在亮屏解锁状态下通过 `AlarmService.handleAlarm` 后置 hook 主动拉起原生全屏 `AlarmAlertFullScreenActivity`；锁屏状态继续由系统原生链路拉起。
- 全屏页占满屏幕，上滑关闭后会停止系统 `AlarmService`；系统通知仍可作为备用“关闭闹钟”入口。仅在系统时钟不可用时回退到带停止按钮的前台通知。
- 应用内“自动停止”分钟数通过 `Alarm.skipTime` 传给模块，重设系统闹钟的 `mAlertTimeout` 并重新注册超时关闭；0 表示持续响铃。

### MIUI 中文铃声与试听

- 重写 `AlarmRingtone`：直接查询 `MediaStore` 内部音频中 `IS_ALARM=1 OR IS_RINGTONE=1`，使用与系统时钟一致的 35 项中文名与顺序，列表标题格式为“中文名 · 时长”，实测 `choices=36 system=35`（系统默认 + 35 个系统铃声）。
- 铃声弹窗点击单选立即循环试听；切换铃声、取消/返回/关闭弹窗、点击确定或销毁页面都会停止上一首。
- 到点响铃由系统时钟原生服务播放所选铃声，打不开时回退系统默认铃声。

### 指南针经纬度展示

- 确认应用实际读取小米指南针 `miui_compass` 定位；弹窗同时显示十进制、度分秒、MIUI 指南针整秒截断说明、来源与读取时间，解释 `114.120250 / 23.142370` 与指南针 `114°7'12" / 23°8'32"` 的差异。

### 真机验证（f2cf833f）

- `testDebugUnitTest` 与 `assembleDebug` 通过，产物 `TrueSolarAlarm-v1.6.0-debug.apk`（versionCode 10）。
- 铃声列表显示 36 项，选择“风与风铃”保存成功；试听、切换、取消停止日志完整。
- 锁屏与亮屏解锁状态均成功打开原生 `AlarmAlertFullScreenActivity`；上滑关闭后日志出现 `User manually dismissed`、`AlarmService onDestroy finish`。
- 自动停止设为 1 分钟时，日志出现 `native alarm auto-stop configured: 1min`，60 秒后系统自动 `dismiss/snooze alarm/timer with timeout` 并关闭全屏页。

## v1.5.0 — 2026-12-20

### 系统闹钟铃声与界面调整

- 新增 `AlarmRingtone`：直接读取系统 `RingtoneManager.TYPE_ALARM` 闹钟铃声库，在应用内列出“系统默认闹钟铃声 + 系统已有闹钟铃声”供单选；不依赖在 MIUI 上会弹出文件管理器等应用的 `ACTION_RINGTONE_PICKER`。
- 主页中间“权限与保活”入口替换为“闹钟铃声”，显示当前所选铃声名称；“响铃与位置”弹窗内同步新增“闹钟铃声”选择行。
- 选中铃声保存 URI 与标题；`RingingService` 优先播放所选铃声，打不开时自动回退系统默认铃声，并记录 `RINGTONE_SELECTED`、`RINGTONE_START`、`RINGTONE_START_FAILED`。
- 静默测试改为以 0 增益启动所选铃声的播放器，验证解码与播放器链路但全程不发声，日志记录 `RINGTONE_START ... muted=true`。

### 权限与日志

- 移除“权限与保活”弹窗及全部备用系统页入口；打开应用时自动检测 Root、通知、定位、精确闹钟权限与版本变化，后台静默执行 `RootGranter.grantEssentialPermissions`，不再弹应用内进度框或结果框，失败也只写日志。
- 权限自动配置与静默测试日志统一进入“静默测试与日志 → 日志”。
- 清理应用内“博罗”地区硬编码文案：主页顶部改为“真太阳时 · 精准闹钟”，通知标题与全屏页改为通用“真太阳时 23:00”，渠道描述同步更新。

### 指南针参数可核验性

- “响铃与位置”弹窗展示最近一次小米指南针广播的完整经纬度、精度与读取时间，并在读取后显示实际来源（`miui_compass`）与重算后的北京时间。
- 实机复验：在小米指南针界面显示北纬 `23°8'32"`、东经 `114°7'12"` 时，指南针 hook 广播 `COMPASS_LOCATION_RECEIVED latitude=23.142274 longitude=114.120206 accuracyM=30.0`；点击“获取当前精确位置”日志出现 `LOCATION_READ_SUCCESS ... provider=miui_compass`，界面回填 `114.120206 / 23.142274` 并重算 `2026-12-20 23:21:10.216 +08:00`。

### 真机验证（32ae2fcf）

- `testDebugUnitTest` 与 `assembleDebug` 通过，产物 `TrueSolarAlarm-v1.5.0-debug.apk`（versionCode 9）。
- 铃声列表实机显示 11 项（系统默认 + AlarmClock、Beep、Breeze、Chimes、Daydream、Dewdrops、Fireflies、gx、Morning、Sunrise 等），选择 Sunrise 保存成功；静默自检日志 `RINGTONE_START uri=content://media/internal/audio/media/13?title=Sunrise&canonical=1 title=Sunrise fallback=false muted=true`。
- 升级后首次启动后台自动执行 `ROOT_REQUEST_BEGIN` / `ROOT_GRANT_SUCCESS` 并补回权限；再次强制停止重启无重复 Root 请求。
- 闹钟排程确认：`RTC_WAKEUP` 精确闹钟 `com.beike.truesolaralarm.FIRE` 定于 `2026-12-20 23:21:10.216 +08:00`，`exactAllowReason=policy_permission`。

## v1.4.1 — 2026-12-20

### 系统时钟入口与隐藏桌面图标

- 移除桌面 `MAIN/LAUNCHER` 入口，桌面不再显示“真太阳闹钟”图标；`MainActivity` 仍可被系统时钟菜单直接拉起。
- 同一 APK 同时声明为 Vector/Xposed 模块：挂接 MIUI 系统时钟“闹钟”页三点菜单，在“设置”上一行加入“真太阳时”，菜单顺序为“作息管理 → 生活早报（若系统显示）→ 真太阳时 → 设置”。
- 兼容两种时钟菜单实现：新版 `TabNavigatorContentFragment`（时钟 15.37.0）与旧版 `DeskClockTabActivity`（时钟 13.63.0）。
- 模块作用域：`com.android.deskclock`（时钟菜单入口）与 `com.miui.compass`（指南针最近经纬度）。

### 指南针经纬度替代卫星搜索

- 新增 `CompassLocationHook`：挂接小米指南针 `CompassDataManager.updateLocation(Location)`，把最新经纬度、精度和时间通过显式广播发送给真太阳闹钟。
- 新增 `CompassLocationReceiver` 与 `miui_compass` 偏好存储；指南针刷新时，已打开的“响铃与位置”弹窗会即时回填、保存并重排闹钟。
- 点击“获取当前精确位置”不再搜索卫星、不再等待 60 秒：先读取指南针最近定位，没有再读取系统 `gps/network/fused/passive` 的最近位置；两者都没有时才打开系统指南针并提示返回自动填入。
- 定位路径完全移除 Root 请求：点击“获取当前精确位置”不会弹出 Magisk 授权或应用内 Root 进度框。

### 永久 Root 与重启恢复

- 首次 Root 授权成功后由 Magisk 永久记住本应用 UID；后续重复执行 Root 配置不再弹 Magisk 授权框。
- 应用升级安装后若 MIUI 重置了运行时权限，启动时检测版本变化并静默重跑 Root 配置，不弹任何对话框，自动补回定位、通知等权限。
- Root 配置写入 `/data/adb/service.d/true_solar_alarm_boot.sh`：系统启动完成后等待 8 秒，显式广播 `BOOT_COMPLETED` 给 `BootReceiver`，绕开 MIUI 拦截第三方开机广播，自动重排下一次精确闹钟。
- `root-helper/setup-root.ps1`、`setup-root.sh` 与 Magisk 模块 `service.sh` 同步双作用域、权限补授、service.d 脚本和开机重排逻辑。

### 真机验证

- `testDebugUnitTest` 与 `assembleDebug` 通过，产物 `TrueSolarAlarm-v1.4.1-debug.apk`（versionCode 8）。
- 两机实测：桌面启动入口移除；时钟三点菜单出现“真太阳时”且位于“设置”上一行；点击可打开 `MainActivity`。
- 两机实测：指南针刷新产生 `compass location broadcast`，应用保存 `miui_compass` 经纬度；点击“获取当前精确位置”约 50ms 返回并重算，界面显示 `miui_compass`，全程无 Root 弹窗。
- 两机实测：升级安装后静默补授成功，`ACCESS_FINE_LOCATION`、`POST_NOTIFICATIONS` 均为 `granted=true`，焦点保持在应用界面。
- `f2cf833f` 实测：强制 Doze 深睡（`mState=IDLE`）下 2 分钟静默测试准点触发，偏差 25ms，日志完整记录 `TEST_ALARM_FIRED`、`RINGING_SERVICE_START`、`SILENT_TEST_STOPPED`。
- `f2cf833f` 实测：隔离重启不手动广播，自动出现 `BOOT_OR_UPDATE`、`SCHEDULE_NEXT reason=boot:...`，`dumpsys alarm` 恢复 `23:21:10.205` 的 `RTC_WAKEUP` 精确闹钟。

## v1.3.0 — 2026-12-20

### 定位与 Root 一键配置

- 增加“获取当前精确位置”功能：优先请求系统 GPS/GNSS 卫星定位，无蜂窝或 Wi-Fi 时仍可收星；超时后回退系统最近一次定位（可能来自网络）。
- 定位成功后自动填入经纬度、保存并重新计算当日触发时间，主页坐标和页脚同步更新。
- Root 脚本增加定位权限、定位 AppOps、通知、前台服务、后台运行、悬浮窗、定位开关和 MIUI 私有 Op 配置。
- 首次启动不再先弹普通运行时权限框；直接请求 Magisk，Root 授权后批量完成系统授权。
- 权限页始终保留“重新执行 Root 一键配置”，系统设置页仅作为备用入口。
- 主页增加“北京时间 + 经度修正 + EoT = 真太阳时”的完整符号推导，避免误判时间方向。

### 真机验证

- `testDebugUnitTest` 与 `assembleDebug` 通过。
- 两台小米 11（`32ae2fcf`、`f2cf833f`）均已通过 Root 安装 `1.3.0-debug`。
- `f2cf833f` 已实测定位回调并写回坐标 `114.120295, 23.142391`（精度约 30m，来源 `last:network`），随后重排为 `2026-12-20 23:21:10.194 +08:00`。
- `dumpsys alarm` 可见 `com.beike.truesolaralarm.FIRE` 的 `RTC_WAKEUP` 与 `Alarm clock` 记录，`exactAllowReason=policy_permission`。
- ADB Root 脚本已在两台设备写入通知/定位/后台/Doze/精确闹钟等可授权项；MIUI 自启动仍需以真机重启和安全中心状态做最终回归。

## v1.2.1 — 2026-12-20

### 界面与可靠性

- 三个主页入口增加红色图标底托，避免只剩文字和数字。
- 增大设置行、弹窗按钮、输入框和闹钟页停止按钮的点击区域。
- 闹钟全屏页改为红色强调样式，并补充闹钟图标和停止图标。
- 替换应用图标中的旧紫色太阳元素。
- 持续响铃模式不再受 30 分钟 WakeLock 超时限制；设置自动停止时按设定时长加宽限期持锁。
- 接收器启动响铃前台服务失败时记录日志，并尝试拉起全屏闹钟页。

## v1.2.0 — 2026-12-20

### 界面调整

- 主页改为日刻风格的大时间卡片和分组列表，减少首屏输入框与按钮堆叠。
- 经度、纬度、音量、震动和自动停止收入“响铃与位置”弹窗。
- 权限、MIUI 保活入口和 Root 授权收入“权限与保活”弹窗。
- 静默测试与触发日志收入单独诊断入口，避免测试按钮长期占据主界面。
- 主色从紫色调整为红色渐变，开关、滑杆、状态标签和弹窗操作统一为红色系。
- 启用开关直接保存并排程，不再需要额外点击“保存并重算”。

## v1.1.0 — 2026-12-20

### 新增

- 首次启动在通知权限后主动引导 Root 授权。
- 主界面新增“一键 Root 授权并修复权限”按钮，直接执行 `su` 并触发 Magisk 超级用户弹窗。
- Root 脚本自动修复通知、精确闹钟、后台运行和 Doze 白名单；Android 14+ 才设置全屏 Intent AppOps。
- Root 请求开始、成功、失败和输出均写入应用日志。
- README 增加 Vector/Magisk 列表与作用域说明：普通 APK 不是 Xposed/Vector 模块，不需要配置作用域。

### 说明

- 第一次 Magisk 授权仍需人工在手机上点击允许；普通 App 不能绕过 Magisk 安全模型静默获取 Root。
- Magisk“模块”页只显示单独刷入的 root helper zip；主 App 安装后不会作为模块出现。

## v1.0.1 — 2026-12-20

### 变更

- 测试闹钟改为默认静默：不播放铃声、不震动、不强制弹出全屏页，只验证调度、广播、前台服务和日志。
- 静默测试服务约 8 秒后自动停止，避免开发验收时突然持续响铃。
- `AlarmReceiver` 将“测试默认静默”的推导结果显式传递给 `RingingService`，避免直接发送测试广播时误触发正式响铃。
- 正式每日闹钟的响铃、震动、通知和全屏提醒逻辑保持不变。

### 已验证

- `:app:assembleDebug` 构建通过。
- `:app:testDebugUnitTest` 单元测试通过。
- 真机已确认 2026-12-20 的排程为北京时间 `23:20:31.852`，`AlarmManager` 中为精确 `setAlarmClock` 闹钟。
- 静默测试广播已验证 `TEST_ALARM_FIRED silent=true`、`RINGING_SERVICE_START` 和 `SILENT_TEST_STOPPED`。

## v1.0.0 — 2026-12-20

首个可安装版本。

- 按博罗县经度 `114.28°E`、纬度 `23.17°N` 计算真太阳时。
- 使用 NOAA 太阳坐标公式计算均时差 EoT。
- 每天动态计算下一次真太阳时 23:00 对应的北京时间，当天已过则自动排到次日。
- 使用 `AlarmManager.setAlarmClock()` 注册精确闹钟，并保留无精确闹钟权限时的降级路径。
- 支持响铃、震动、通知、锁屏全屏闹钟页、音量配置和手动停止。
- 开机、应用更新、时间/时区/日期变化和精确闹钟权限恢复后自动重排。
- 记录日期、EoT、经度修正、北京时间、触发时间戳和实际触发延迟。
- 提供 root 授权脚本和 Magisk 开机补授权辅助模块。
