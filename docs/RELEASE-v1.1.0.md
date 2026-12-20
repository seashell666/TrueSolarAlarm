# 真太阳闹钟 v1.1.0

## 本次更新

- 首次启动主动引导 Root 授权。
- 主界面新增“一键 Root 授权并修复权限”按钮。
- 触发 Magisk 超级用户弹窗后，可自动修复通知、精确闹钟、后台运行和 Doze 白名单。
- Root 请求结果写入应用日志，便于排查。
- 明确 Vector/LSPosed 作用域和 Magisk 模块列表的区别。

## 关于 Vector 和 Magisk 列表

本应用是普通 Android APK，不是 Xposed/LSPosed/Vector 模块，因此：

- 不会出现在 Vector 的模块列表中；
- 不需要在 Vector/LSPosed 中勾选作用域；
- 不会出现在 Magisk 的“模块”页，除非另外刷入 `TrueSolarAlarm-root-helper` zip；
- 只有 App 执行 `su` 后，才会出现在 Magisk 的“超级用户”列表。

第一次 Magisk 弹窗需要手动允许；如有“记住/永久授权”选项请勾选。误点拒绝后，可在 App 内重新点击 Root 授权按钮。

## 安装资产

- `TrueSolarAlarm-v1.1.0-debug.apk`：主程序。
- `TrueSolarAlarm-root-helper-v1.0.1.zip`：可选 Magisk 开机补授权模块。

## 验证状态

- `:app:testDebugUnitTest` 与 `:app:assembleDebug` 通过。
- 已通过 root `pm install` 安装到已连接的小米 11，版本号为 `1.1.0-debug`。
- 首次 Magisk 授权弹窗和新机型 MIUI 私有开关仍需在对应手机上人工确认。
