# TrueSolarAlarm v1.6.2

## 本次更新

- **每日闹钟标题增加每日变化量**：主页开关左侧标题改为单行 `每日闹钟 · 明天比今天晚 29 秒` 或 `每日闹钟 · 明天比今天早 N 秒`，中点两侧和数值与单位之间保留半角空格。
- **计算口径**：按 `Asia/Shanghai` 日历上的今天与明天，分别计算 23:00 真太阳时对应的北京时间，用明天触发点减今天触发点再减去 24 小时，四舍五入到整数秒；正数显示“晚”，负数显示“早”，不足半秒显示“明天与今天持平”。
- **开关与说明不变**：每日闹钟开关位置、“触发后响铃、震动并显示提醒”文案和其他页面均未改动；关闭开关时变化量仍照常显示。
- **版本与模块标识**：APK 升至 versionCode 12 / versionName 1.6.2；root-helper 功能未变，仅同步版本标识为 v1.6.2（versionCode 9）。

## 安装与启用

1. 安装 `TrueSolarAlarm-v1.6.2-debug.apk`（versionCode 12）。
2. 在 Vector 中确认模块 `com.beike.truesolaralarm` 已启用，作用域包含：
   - `com.android.deskclock`（系统时钟菜单入口 + 原生响铃链路）
   - `com.miui.compass`（小米指南针位置）
3. 修改模块或安装新 APK 后，强制停止系统时钟与真太阳闹钟，或重启手机。
4. 如使用开机补授权模块，可刷入 `TrueSolarAlarm-root-helper-v1.6.2.zip`；也可运行 `root-helper/setup-root.ps1` 或 `setup-root.sh`。

## 验证

- `testDebugUnitTest` 全部通过，覆盖：
  - 2026-12-26：`明天比今天晚 29 秒`
  - 2027-02-12：`明天比今天早 1 秒`
  - 2027-02-11：`明天与今天持平`
  - 原有太阳时计算、跨日排程与固定北京时间测试
- `assembleDebug` 通过，产物 `TrueSolarAlarm-v1.6.2-debug.apk`。
- 真机（小米 11 / f2cf833f）`adb install -r` 成功，安装后确认 `versionCode=12 / versionName=1.6.2-debug`。
- 真机主页在 12 月 27 日显示 `每日闹钟 · 明天比今天晚 29 秒`，单行未折行；同时显示下次触发 `12月27日 23:24:37.931`、已启用、音量 100%。
- 截图证据：`v162-home-clean.png`（`_inspect` 目录）。

## 说明

- v1.6.2 的 root-helper 功能与 v1.6.1 相同，仅同步版本标识；已刷入旧版的用户可不重刷。
- 每日变化量按日历日滚动，在打开/回到应用、保存设置并重算时刷新。