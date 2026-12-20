#!/system/bin/sh
# Magisk late_start service：等待开机完成后补授权。
PKG="com.beike.truesolaralarm"

until [ "$(getprop sys.boot_completed)" = "1" ]; do
  sleep 3
done
sleep 20

/system/bin/pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null
/system/bin/appops set "$PKG" SCHEDULE_EXACT_ALARM allow 2>/dev/null
/system/bin/appops set "$PKG" USE_FULL_SCREEN_INTENT allow 2>/dev/null
/system/bin/cmd deviceidle whitelist +"$PKG" 2>/dev/null

exit 0
