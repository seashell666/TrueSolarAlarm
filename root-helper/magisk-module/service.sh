#!/system/bin/sh
# Magisk late_start service：等待开机完成后补授权。
PKG="com.beike.truesolaralarm"

until [ "$(getprop sys.boot_completed)" = "1" ]; do
  sleep 3
done
sleep 20

SDK="$(getprop ro.build.version.sdk)"

/system/bin/pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true
/system/bin/pm grant "$PKG" android.permission.USE_FULL_SCREEN_INTENT 2>/dev/null || true
/system/bin/pm grant "$PKG" android.permission.ACCESS_FINE_LOCATION 2>/dev/null || true
/system/bin/pm grant "$PKG" android.permission.ACCESS_COARSE_LOCATION 2>/dev/null || true
/system/bin/pm grant "$PKG" android.permission.VIBRATE 2>/dev/null || true

/system/bin/appops set "$PKG" SCHEDULE_EXACT_ALARM allow 2>/dev/null || true
/system/bin/appops set "$PKG" USE_EXACT_ALARM allow 2>/dev/null || true
/system/bin/appops set "$PKG" FINE_LOCATION allow 2>/dev/null || true
/system/bin/appops set "$PKG" COARSE_LOCATION allow 2>/dev/null || true
/system/bin/appops set "$PKG" POST_NOTIFICATION allow 2>/dev/null || true
/system/bin/appops set "$PKG" START_FOREGROUND allow 2>/dev/null || true
/system/bin/appops set "$PKG" RUN_IN_BACKGROUND allow 2>/dev/null || true
/system/bin/appops set "$PKG" RUN_ANY_IN_BACKGROUND allow 2>/dev/null || true
/system/bin/appops set "$PKG" SYSTEM_ALERT_WINDOW allow 2>/dev/null || true

if [ "$SDK" -ge 34 ]; then
  /system/bin/appops set "$PKG" USE_FULL_SCREEN_INTENT allow 2>/dev/null || true
fi

for MIUI_OP in 10008 10017 10020 10021; do
  /system/bin/appops set "$PKG" "$MIUI_OP" allow 2>/dev/null || true
done

/system/bin/settings put secure location_mode 3 2>/dev/null || true
/system/bin/cmd deviceidle whitelist +"$PKG" 2>/dev/null || true
/system/bin/cmd appops write-settings 2>/dev/null || true

# Vector / LSPosed：开机后确保时钟菜单与指南针位置模块作用域生效。
if [ -x /data/adb/lspd/cli ]; then
  /data/adb/lspd/cli modules enable "$PKG" 2>/dev/null || true
  /data/adb/lspd/cli scope set "$PKG" com.android.deskclock/0 com.miui.compass/0 2>/dev/null || true
fi

# MIUI 可能拦截第三方 BOOT_COMPLETED，等系统启动完成后显式唤起接收器重排闹钟。
i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ "$i" -lt 60 ]; do
  sleep 2
  i=$((i+1))
done
sleep 8
/system/bin/am broadcast --include-stopped-packages -n com.beike.truesolaralarm/.BootReceiver -a android.intent.action.BOOT_COMPLETED --user 0 >/dev/null 2>&1 || true

exit 0
