# 真太阳闹钟 v1.0.1

本版本主要解决测试时突然大声响铃的问题。

## 下载资产

- `TrueSolarAlarm-v1.0.1-debug.apk`：Debug 签名安装包，可直接安装。
- `TrueSolarAlarm-root-helper-v1.0.0.zip`：可选 Magisk 开机补授权模块。

## 计算口径

博罗县默认坐标：东经 `114.28°`、北纬 `23.17°`，固定使用 `Asia/Shanghai`。

```text
经度修正 = 4 × (114.28 - 120) = -22.88 分钟
真太阳时 = 北京时间 + 经度修正 + EoT
目标北京时间 = 23:00 - 经度修正 - EoT
```

以 2026-12-20 为例：

- EoT：约 `+2.349127` 分钟；
- 经度修正：`-22.880000` 分钟；
- 对应北京时间：`2026-12-20 23:20:31.852 +08:00`。

## v1.0.1 测试行为

App 内的“2 分钟后测试”和“立即测试”均为静默测试：

- 不响铃；
- 不震动；
- 不弹全屏闹钟页；
- 写触发日志并显示低优先级测试通知；
- 约 8 秒后自动停止前台测试服务。

正式每日闹钟仍会按配置响铃、震动并显示锁屏提醒。

## 安装后授权

可使用 root 脚本授权：

```powershell
pm grant com.beike.truesolaralarm android.permission.POST_NOTIFICATIONS
appops set com.beike.truesolaralarm SCHEDULE_EXACT_ALARM allow
appops set com.beike.truesolaralarm USE_FULL_SCREEN_INTENT allow
cmd deviceidle whitelist +com.beike.truesolaralarm
```

MIUI 仍建议手动确认：自启动、电池无限制、闹钟和提醒、锁屏显示、后台弹出界面、最近任务加锁。

## 验证状态

- 构建和单元测试通过。
- 真机已确认精确闹钟排程和 epoch 时间戳。
- 静默测试触发、服务启动和自动停止日志通过。
- 重启恢复、Doze 长等待和真实响铃持续播放未在本版本发布流程中执行完整长测。
