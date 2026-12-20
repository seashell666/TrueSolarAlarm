# TrueSolarAlarm v1.6.0

## 本次更新

- **复用 MIUI 系统时钟原生响铃界面**：删除自建 `AlarmAlertActivity`，改由 `NativeSystemAlarm` 把铃声、震动、音量与自动停止分钟数传入系统时钟 `AlarmService`；响铃、震动、全屏界面与上滑退出全部使用系统时钟原生链路。
- **亮屏解锁也全屏显示**：锁屏状态继续由系统闹钟原生拉起全屏页；亮屏解锁状态由 Vector 模块在 `AlarmService.handleAlarm` 后置 hook 中请求系统原生 `AlarmAlertFullScreenActivity`，全屏占满屏幕，上滑即关闭并停止 `AlarmService`。
- **自动停止映射到系统闹钟超时**：应用设置的自动停止分钟数覆盖系统默认 10 分钟超时；0 表示持续响铃，直到手动上滑关闭或点击通知“关闭闹钟”。
- **完整 MIUI 中文铃声列表**：应用内“闹钟铃声”直接读取 `MediaStore` 的 `is_alarm` 与 `is_ringtone` 合并结果，按系统顺序显示“系统默认闹钟铃声 + 35 个中文系统铃声”，标题带时长，例如“风与风铃 · 17秒”“冰拿铁 · 18秒”“钢片琴 · 22秒”。
- **即时试听**：点击铃声立即循环试听；切换铃声、点击确定、取消/返回/关闭弹窗都会停止上一首。
- **指南针经纬度更清楚**：“响铃与位置”弹窗显示十进制、度分秒、MIUI 指南针整秒截断说明、`miui_compass` 来源、精度和读取时间，明确解释应用坐标与指南针显示角秒的差异。
- **系统不可用时降级**：仅在系统时钟 `AlarmService` 不可用时回退到带“停止闹钟”按钮的前台通知，不再弹出自建全屏页。

## 安装与启用

1. 安装 `TrueSolarAlarm-v1.6.0-debug.apk`（versionCode 10）。
2. 在 Vector 中确认模块 `com.beike.truesolaralarm` 已启用，作用域包含：
   - `com.android.deskclock`（系统时钟菜单入口 + 原生响铃链路）
   - `com.miui.compass`（小米指南针位置）
3. 修改模块或安装新 APK 后，强制停止系统时钟与真太阳闹钟，或重启手机。
4. 如使用开机补授权模块，可刷入 `TrueSolarAlarm-root-helper-v1.6.0.zip`；也可运行 `root-helper/setup-root.ps1` 或 `setup-root.sh`。

## 真机验证（f2cf833f）

- `testDebugUnitTest`、`assembleDebug` 通过，产物 `TrueSolarAlarm-v1.6.0-debug.apk`（versionCode 10）。
- 应用内铃声列表日志 `choices=36 system=35`；选择“风与风铃”后 `RINGTONE_SELECTED uri=content://media/internal/audio/media/7 title=风与风铃`，偏好保存成功。
- 试听日志：点击“风与风铃”出现 `RINGTONE_PREVIEW_START`；切换“冰拿铁”先 `RINGTONE_PREVIEW_STOP reason=switch` 再启动；取消后 `STOP reason=dialog_dismiss`；点击确定后 `STOP reason=confirm`。
- 定位日志 `LOCATION_READ_SUCCESS longitude=114.12025 latitude=23.14237 accuracyM=15.0 provider=miui_compass`；弹窗显示 `114.120250° / 23.142370°`、`114°7′12.90″ / 23°8′32.53″` 及指南针整秒截断说明。
- 锁屏状态触发：系统原生 `AlarmAlertFullScreenActivity` 全屏显示“真太阳时 23:00 / 滑动关闭闹钟”，上滑后日志 `User manually dismissed`、`Alarm dismissed`、`AlarmService onDestroy finish in 15ms`。
- 亮屏解锁状态触发：日志 `hooked com.android.deskclock.alarm.alert.AlarmService.handleAlarm`、`native full-screen activity requested for unlocked screen`，原生全屏页成功打开；上滑后 `Alarm dismissed`、`AlarmService onDestroy finish`。
- 自动停止 1 分钟测试：日志 `native alarm auto-stop configured: 1min`，60 秒后 `dismiss/snooze alarm/timer with timeout` → `ALERT_UI_DISMISS` → `AlarmService onDestroy finish in 4ms`。

## 排程核对

- 应用日志显示 2026-12-20 正式触发 `ALARM_FIRED triggerAt=2026-12-20T23:21:10.273+08:00`，这是“真太阳时 23:00”按经纬度与均时差换算后的北京时间，属于预期触发。
- 2026-12-20 23:50–23:58 的多次触发均为开发验收用的 `TEST_ALARM_FIRED` 测试广播；2026-12-21 00:00 没有正式或测试触发日志，系统时钟数据库也没有 00:00 的闹钟记录。

## 仍需注意

- 亮屏解锁时仍会同时出现系统时钟原生 heads-up 通知，这是 `AlarmService` 的原生行为；全屏 `AlarmAlertFullScreenActivity` 已在通知后方占满屏幕，可直接上滑关闭。
- 系统时钟通过伪造且不在其数据库中的 Alarm ID 接收响铃请求；若未来 MIUI 时钟改动 `AlarmBootInitReceiver`、`AlarmService`、`AlarmAlertFullScreenActivity` 或 `Alarm` 的 Parcel 字段顺序，需要重新适配。
- 天气动态铃声、元素动态铃声、电子计时器暂未纳入列表；35 个中文系统铃声已全部接入。