#!/system/bin/sh
# 可通过：adb shell "su -c sh /sdcard/setup-root.sh" 执行
PKG="com.beike.truesolaralarm"

pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null
appops set "$PKG" SCHEDULE_EXACT_ALARM allow 2>/dev/null
appops set "$PKG" USE_FULL_SCREEN_INTENT allow 2>/dev/null
cmd deviceidle whitelist +"$PKG" 2>/dev/null || dumpsys deviceidle whitelist +"$PKG" 2>/dev/null

echo "--- exact alarm op ---"
appops get "$PKG" SCHEDULE_EXACT_ALARM 2>/dev/null
echo "--- doze whitelist ---"
dumpsys deviceidle whitelist | grep "$PKG" || true
