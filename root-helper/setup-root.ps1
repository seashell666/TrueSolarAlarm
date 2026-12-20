param(
    [string]$Adb = "adb",
    [string]$Package = "com.beike.truesolaralarm"
)

$ErrorActionPreference = "Stop"

Write-Host "使用 ADB: $Adb"
& $Adb devices

$commands = @"
SDK=`$(getprop ro.build.version.sdk)
pm grant $Package android.permission.POST_NOTIFICATIONS 2>/dev/null || true
pm grant $Package android.permission.USE_FULL_SCREEN_INTENT 2>/dev/null || true
pm grant $Package android.permission.ACCESS_FINE_LOCATION 2>/dev/null || true
pm grant $Package android.permission.ACCESS_COARSE_LOCATION 2>/dev/null || true
pm grant $Package android.permission.VIBRATE 2>/dev/null || true
appops set $Package SCHEDULE_EXACT_ALARM allow 2>/dev/null || true
appops set $Package USE_EXACT_ALARM allow 2>/dev/null || true
appops set $Package FINE_LOCATION allow 2>/dev/null || true
appops set $Package COARSE_LOCATION allow 2>/dev/null || true
appops set $Package POST_NOTIFICATION allow 2>/dev/null || true
appops set $Package START_FOREGROUND allow 2>/dev/null || true
appops set $Package RUN_IN_BACKGROUND allow 2>/dev/null || true
appops set $Package RUN_ANY_IN_BACKGROUND allow 2>/dev/null || true
appops set $Package SYSTEM_ALERT_WINDOW allow 2>/dev/null || true
if [ "`$SDK" -ge 34 ]; then appops set $Package USE_FULL_SCREEN_INTENT allow 2>/dev/null || true; fi
for OP in 10008 10017 10020 10021; do appops set $Package `$OP allow 2>/dev/null || true; done
settings put secure location_mode 3 2>/dev/null || true
settings put global location_mode 3 2>/dev/null || true
cmd deviceidle whitelist +$Package 2>/dev/null || dumpsys deviceidle whitelist +$Package 2>/dev/null || true
cmd appops write-settings 2>/dev/null || true
echo '--- exact alarm ---'
appops get $Package SCHEDULE_EXACT_ALARM 2>/dev/null || true
echo '--- location ---'
appops get $Package FINE_LOCATION 2>/dev/null || true
echo '--- background ---'
appops get $Package RUN_ANY_IN_BACKGROUND 2>/dev/null || true
echo '--- doze ---'
dumpsys deviceidle whitelist | grep $Package || true
"@

& $Adb shell "su -c `"$commands`""
Write-Host "标准权限、定位、后台、Doze 和可写 MIUI AppOp 已尝试配置。"
