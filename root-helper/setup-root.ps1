param(
    [string]$Adb = "adb",
    [string]$Package = "com.beike.truesolaralarm"
)

$ErrorActionPreference = "Stop"

Write-Host "使用 ADB: $Adb"
& $Adb devices

$commands = @"
pm grant $Package android.permission.POST_NOTIFICATIONS 2>/dev/null || true
appops set $Package SCHEDULE_EXACT_ALARM allow 2>/dev/null || true
appops set $Package USE_FULL_SCREEN_INTENT allow 2>/dev/null || true
cmd deviceidle whitelist +$Package 2>/dev/null || dumpsys deviceidle whitelist +$Package 2>/dev/null || true
cmd appops set $Package REQUEST_IGNORE_BATTERY_OPTIMIZATIONS allow 2>/dev/null || true
echo '--- package ---'
pm list packages | grep $Package || true
echo '--- exact alarm op ---'
appops get $Package SCHEDULE_EXACT_ALARM 2>/dev/null || true
echo '--- doze whitelist ---'
dumpsys deviceidle whitelist | grep $Package || true
"@

& $Adb shell "su -c `"$commands`""
Write-Host "root 授权完成。MIUI 自启动、后台弹出界面和锁屏显示仍需在手机设置中确认。"
