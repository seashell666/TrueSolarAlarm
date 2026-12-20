#!/system/bin/sh
# 可通过：adb shell "su -c sh /sdcard/setup-root.sh" 执行
PKG="com.beike.truesolaralarm"
SDK="$(getprop ro.build.version.sdk)"

pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true
pm grant "$PKG" android.permission.USE_FULL_SCREEN_INTENT 2>/dev/null || true
pm grant "$PKG" android.permission.ACCESS_FINE_LOCATION 2>/dev/null || true
pm grant "$PKG" android.permission.ACCESS_COARSE_LOCATION 2>/dev/null || true
pm grant "$PKG" android.permission.VIBRATE 2>/dev/null || true

appops set "$PKG" SCHEDULE_EXACT_ALARM allow 2>/dev/null || true
appops set "$PKG" USE_EXACT_ALARM allow 2>/dev/null || true
appops set "$PKG" FINE_LOCATION allow 2>/dev/null || true
appops set "$PKG" COARSE_LOCATION allow 2>/dev/null || true
appops set "$PKG" POST_NOTIFICATION allow 2>/dev/null || true
appops set "$PKG" START_FOREGROUND allow 2>/dev/null || true
appops set "$PKG" RUN_IN_BACKGROUND allow 2>/dev/null || true
appops set "$PKG" RUN_ANY_IN_BACKGROUND allow 2>/dev/null || true
appops set "$PKG" SYSTEM_ALERT_WINDOW allow 2>/dev/null || true

if [ "$SDK" -ge 34 ]; then
  appops set "$PKG" USE_FULL_SCREEN_INTENT allow 2>/dev/null || true
fi

# MIUI/HyperOS 私有 AppOp；不同版本可能不同，失败不影响标准 Android 授权。
for MIUI_OP in 10008 10017 10020 10021; do
  appops set "$PKG" "$MIUI_OP" allow 2>/dev/null || true
done

settings put secure location_mode 3 2>/dev/null || true
settings put global location_mode 3 2>/dev/null || true
cmd deviceidle whitelist +"$PKG" 2>/dev/null || dumpsys deviceidle whitelist +"$PKG" 2>/dev/null || true
cmd appops write-settings 2>/dev/null || true

echo "--- exact alarm op ---"
appops get "$PKG" SCHEDULE_EXACT_ALARM 2>/dev/null || true
echo "--- location op ---"
appops get "$PKG" FINE_LOCATION 2>/dev/null || true
echo "--- background op ---"
appops get "$PKG" RUN_ANY_IN_BACKGROUND 2>/dev/null || true
echo "--- doze whitelist ---"
dumpsys deviceidle whitelist | grep "$PKG" || true
