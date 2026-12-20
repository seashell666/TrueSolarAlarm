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

exit 0
