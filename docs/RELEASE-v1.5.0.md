# TrueSolarAlarm v1.5.0

## 本次更新

- **新增系统闹钟铃声选择**：主页“闹钟铃声”入口与“响铃与位置”弹窗均提供铃声选择；直接读取系统 `TYPE_ALARM` 铃声库（系统默认 + AlarmClock、Beep、Breeze、Chimes、Daydream、Dewdrops、Fireflies、gx、Morning、Sunrise 等），保存所选 URI 与标题。
- **响铃使用所选铃声**：`RingingService` 优先播放所选铃声，无法打开时自动回退系统默认闹钟铃声，并记录 `RINGTONE_START` / `RINGTONE_START_FAILED` 日志。
- **替换主页“权限与保活”入口**：原位置改为“闹钟铃声”，权限配置不再占用主页入口或弹出应用内对话框；打开应用时后台自动检查并静默补齐权限，过程与结果写入“静默测试与日志 → 日志”。
- **指南针参数可核验**：“响铃与位置”弹窗展示最近一次指南针广播的完整经纬度、精度、读取时间；点击“获取当前精确位置”后显示 `miui_compass` 来源与重算时间。MIUI 指南针界面按整角秒截断显示，与应用 6 位小数保存值一致。
- **静默自检更完整**：立即自检以 0 增益启动所选铃声的播放器，验证解码与播放器链路但全程不发声，日志记录 `RINGTONE_START ... muted=true`。
- **清理地区硬编码**：应用顶部标题改为“真太阳时 · 精准闹钟”，通知与全屏页使用通用“真太阳时 23:00”。

## 安装与启用

1. 安装 `TrueSolarAlarm-v1.5.0-debug.apk`（versionCode 9）。
2. 在 Vector 中确认模块 `com.beike.truesolaralarm` 已启用，作用域包含：
   - `com.android.deskclock`
   - `com.miui.compass`
3. 首次在新 Magisk 环境打开应用时，在 Magisk 系统弹窗点一次“允许”；之后启动/升级的权限补齐在后台自动完成。
4. 如使用开机补授权模块，可刷入 `TrueSolarAlarm-root-helper-v1.5.0.zip`；也可运行 `root-helper/setup-root.ps1` 或 `setup-root.sh`。

## 真机验证（32ae2fcf）

- `testDebugUnitTest`、`assembleDebug` 通过。
- 应用内铃声列表显示 11 项系统闹钟铃声，选择 `Sunrise` 保存成功。
- 静默自检日志完整：`RINGTONE_START uri=content://media/internal/audio/media/13?title=Sunrise&canonical=1 title=Sunrise fallback=false muted=true` → `RINGING_SERVICE_START silent=true silentTestMutedPlayback=true autoStopMs=8000` → `SILENT_TEST_STOPPED`。
- 指南针界面显示 `23°8'32"` / `114°7'12"` 时，hook 广播 `COMPASS_LOCATION_RECEIVED latitude=23.142274 longitude=114.120206 accuracyM=30.0`；点击获取后日志 `LOCATION_READ_SUCCESS ... provider=miui_compass`，主页与弹窗回填 `114.120206 / 23.142274`，重算触发 `2026-12-20 23:21:10.216 +08:00`。
- 升级后首次启动后台自动执行 `ROOT_REQUEST_BEGIN` → `ROOT_GRANT_SUCCESS` 并恢复通知/定位权限；再次强制停止重启不再重复请求 Root。
- `dumpsys alarm` 确认 `RTC_WAKEUP` 精确闹钟 `com.beike.truesolaralarm.FIRE` 定于 `23:21:10.216`，`exactAllowReason=policy_permission`。

## 仍需注意

- `ACTION_RINGTONE_PICKER` 在当前 MIUI 上会被文件管理器、录音机、ES 文件浏览器等抢占，没有系统铃声选择器；本版本改为应用内直接枚举系统 `TYPE_ALARM` 铃声库，不依赖该 Intent。
- 首次在新 Magisk 环境授权时，Magisk 自身的系统确认弹窗仍需要人工点一次“允许”；Magisk 的“已被授予超级用户权限”系统提示由 Magisk 自身控制，不属于应用界面。
- 指南针 hook 基于小米指南针 `13.2.4.1` 的 `CompassDataManager.updateLocation(Location)`；若未来系统指南针大版本修改该入口，需要重新适配。
- 本轮仅 `32ae2fcf` 在线并完成实机更新验证，另一台设备未连接时未重复安装。