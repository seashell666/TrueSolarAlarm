# TrueSolarAlarm v1.6.1

## 本次更新

- **音量滑块直接联动系统闹钟音量**：“响铃与位置”弹窗的音量滑轨不再修改仅应用内部使用的音量比例，而是直接读写系统 `STREAM_ALARM`（与 MIUI 音量面板最后一条带闹钟图标的“闹钟音量”完全同步）。拖动滑轨立即改变系统闹钟音量，标签改为“音量（系统闹钟）”，并提示“拖动会直接调整手机音量面板中的闹钟音量。”
- **主页实时显示系统音量**：主页摘要读取当前系统 `STREAM_ALARM` 百分比，不再显示已经失效的旧应用音量值。
- **触发时不再覆盖系统音量**：`NativeSystemAlarm` 删除触发前的 `applyAlarmVolume`，响铃音量完全由系统当前闹钟音量决定；`RingingService` 非静默回退同样交给系统 `STREAM_ALARM`，只有静默自检显式压到 0。
- **新增“立即响铃（人工验收）”**：“静默测试与日志”弹窗顶部增加红色主按钮，点击即按当前铃声、系统闹钟音量、震动与自动停止配置，立刻打开 MIUI 系统时钟原生全屏 `AlarmAlertFullScreenActivity`；可像普通系统闹钟一样手动上滑关闭，用于人工验收原生响铃界面。
- **保留静默测试与日志**：弹窗底部保留“立即自检”“2 分钟后”“日志”三个原有入口；静默测试仍然全程静音、不震动、不弹全屏。
- **新增权限**：`AndroidManifest.xml` 增加 `MODIFY_AUDIO_SETTINGS`，用于写入系统闹钟音量。

## 安装与启用

1. 安装 `TrueSolarAlarm-v1.6.1-debug.apk`（versionCode 11）。
2. 在 Vector 中确认模块 `com.beike.truesolaralarm` 已启用，作用域包含：
   - `com.android.deskclock`（系统时钟菜单入口 + 原生响铃链路）
   - `com.miui.compass`（小米指南针位置）
3. 修改模块或安装新 APK 后，强制停止系统时钟与真太阳闹钟，或重启手机。
4. 如使用开机补授权模块，可刷入 `TrueSolarAlarm-root-helper-v1.6.1.zip`；也可运行 `root-helper/setup-root.ps1` 或 `setup-root.sh`。

## 真机验证（f2cf833f）

- `testDebugUnitTest`、`assembleDebug` 通过，产物 `TrueSolarAlarm-v1.6.1-debug.apk`（versionCode 11）；`adb install -r` 成功。
- 打开“响铃与位置”：系统 `STREAM_ALARM` 为 15/15 时滑轨显示 `100%`，标签为“音量（系统闹钟）”，说明文字为“拖动会直接调整手机音量面板中的闹钟音量。”
- 拖动滑轨到 40%：界面显示 `40%`；`cmd media_session volume --stream 4 --get` 返回 `volume is 6 in range [1..15]`；日志出现 `SYSTEM_ALARM_VOLUME_SET index=6 max=15 percent=40`。取消弹窗后偏好中的旧 `volume` 仍为 `0.85`，未被测试改写。
- 打开“静默测试与日志”：弹窗显示红色“立即响铃（人工验收）”按钮，底部为“立即自检 / 2 分钟后 / 日志”三个按钮。
- 系统闹钟音量临时设为 1（`volume is 1 in range [1..15]`）后点击“立即响铃（人工验收）”：日志依次出现：
  - `USER_CLICK_RING_NOW`
  - `TEST_ALARM_FIRED ... silent=false`
  - `NATIVE_ALARM_TRIGGER_SENT ... systemAlarmVolumePercent=7`
  - `NATIVE_ALARM_DISPATCHED`
- 前台窗口切换为 `com.android.deskclock/com.android.deskclock.alarm.alert.AlarmAlertFullScreenActivity`；全屏页显示“真太阳时 23:00”“滑动关闭闹钟”与系统响铃通知。
- 在原生全屏页上滑关闭后，前台窗口回到 `com.beike.truesolaralarm/.MainActivity`，`AlarmService` 已停止；恢复系统 `STREAM_ALARM` 为 15 后返回主页，摘要显示“音量 100% · 震动 · 1 分钟自停”。

## 说明

- v1.6.1 的 root-helper 功能与 v1.6.0 相同，仅同步版本标识为 v1.6.1（versionCode 8）；已刷入旧版的用户可不重刷。
- 小米 11 的系统音量面板与 `AudioManager.STREAM_ALARM` 为同一条闹钟音量通道；若使用第三方音量管理应用修改系统闹钟音量，主页在下次回到前台时刷新显示。