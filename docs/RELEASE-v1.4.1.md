# TrueSolarAlarm v1.4.1

## 本次更新

- 隐藏桌面图标：安装后桌面不再出现“真太阳闹钟”入口，避免与系统时钟重复。
- 同一 APK 作为 Vector 模块运行，在 MIUI 系统时钟“闹钟”页三点菜单加入“真太阳时”，稳定位于“设置”上一行；最终顺序为“作息管理 → 生活早报（若系统显示）→ 真太阳时 → 设置”。
- 定位不再搜索 GNSS 卫星、不再等待：通过 Vector 作用域读取小米指南针的最近经纬度，指南针刷新时即时广播并回填；没有指南针数据时回退系统最近位置。
- 点击“获取当前精确位置”不再弹 Root 授权或进度弹窗，通常约 50ms 完成并保存重算。
- Root 权限一次授权后长期生效；应用升级若被 MIUI 重置运行时权限，启动时静默重跑 Root 配置，不弹对话框。
- 新增 `/data/adb/service.d/true_solar_alarm_boot.sh` 开机重排：MIUI 拦截开机广播时，系统启动后自动唤起 `BootReceiver` 重排下一次精确闹钟。
- root-helper 脚本与 Magisk 模块同步更新：双作用域 `com.android.deskclock`、`com.miui.compass`，权限、MIUI AppOp 与开机重排逻辑。

## 安装与启用

1. 安装 `TrueSolarAlarm-v1.4.1-debug.apk`（versionCode 8）。
2. 在 Vector 中确认模块 `com.beike.truesolaralarm` 已启用，作用域包含：
   - `com.android.deskclock`
   - `com.miui.compass`
3. 强制停止系统时钟与小米指南针（或重启手机），打开系统时钟“闹钟”页右上角三点菜单，点击“真太阳时”即可进入。
4. 如使用开机补授权模块，可刷入 `TrueSolarAlarm-root-helper-v1.4.1.zip`；也可运行 `root-helper/setup-root.ps1` 或 `setup-root.sh`。

## 真机验证

- `testDebugUnitTest`、`assembleDebug` 通过。
- 两台小米 11（`32ae2fcf`、`f2cf833f`）验证桌面入口隐藏、时钟菜单入口与顺序、指南针 hook 广播、应用内读取 `miui_compass` 经纬度、无 Root 弹窗以及升级后静默补授权限。
- `f2cf833f` 强制 Doze（`mState=IDLE`）下完成 2 分钟静默调度测试：计划 `21:20:43.395`，实际 `21:20:43.420`，偏差 `25ms`；完整记录 `TEST_ALARM_FIRED silent=true` → `RINGING_SERVICE_START` → `SILENT_TEST_STOPPED`。
- `f2cf833f` 隔离重启后无需手动广播，自动记录 `BOOT_OR_UPDATE` / `SCHEDULE_NEXT reason=boot:android.intent.action.BOOT_COMPLETED`，`dumpsys alarm` 中恢复 `RTC_WAKEUP` 精确闹钟 `com.beike.truesolaralarm.FIRE`，触发时间 `2026-12-20 23:21:10.205 +08:00`。

## 仍需注意

- 首次在新的 Magisk 环境授权 Root 时，Magisk 自身的确认弹窗仍需要人工点一次“允许”；授权后本应用会永久记住该 UID。
- 部分 `adb install -r` 后 MIUI 会重置运行时权限；本版本启动时会静默补回，无需手动操作。
- 指南针 hook 基于小米指南针 `13.2.4.1` 的 `CompassDataManager.updateLocation(Location)`；若未来系统指南针大版本修改该入口，需要重新适配。
- 部分旧版 MIUI 时钟会在三点菜单自身隐藏“生活早报”，此时可见顺序为“作息管理 → 真太阳时 → 设置”，模块层顺序数据仍为标准四项顺序。