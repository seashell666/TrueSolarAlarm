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

# Vector / LSPosed：启用本 APK 的时钟菜单模块，并把作用域限定为系统时钟。
if [ -x /data/adb/lspd/cli ]; then
  /data/adb/lspd/cli modules enable "$PKG" 2>&1 || true
  /data/adb/lspd/cli scope set "$PKG" com.android.deskclock/0 com.miui.compass/0 2>&1 || true
  /data/adb/lspd/cli scope ls "$PKG" 2>/dev/null || true
  am force-stop com.android.deskclock 2>/dev/null || true
  am force-stop com.miui.compass 2>/dev/null || true
fi

# MIUI 可能拦截第三方 BOOT_COMPLETED：通过 Magisk service.d 开机后显式唤起接收器重排闹钟。
mkdir -p /data/adb/service.d
cat > /data/adb/service.d/true_solar_alarm_boot.sh <<'EOF_BOOT'
#!/system/bin/sh
i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ "$i" -lt 60 ]; do
  sleep 2
  i=$((i+1))
done
sleep 8
/system/bin/am broadcast --include-stopped-packages -n com.beike.truesolaralarm/.BootReceiver -a android.intent.action.BOOT_COMPLETED --user 0 >/dev/null 2>&1
exit 0
EOF_BOOT
chmod 755 /data/adb/service.d/true_solar_alarm_boot.sh

echo "--- exact alarm op ---"
appops get "$PKG" SCHEDULE_EXACT_ALARM 2>/dev/null || true
echo "--- location op ---"
appops get "$PKG" FINE_LOCATION 2>/dev/null || true
echo "--- background op ---"
appops get "$PKG" RUN_ANY_IN_BACKGROUND 2>/dev/null || true
echo "--- doze whitelist ---"
dumpsys deviceidle whitelist | grep "$PKG" || true
