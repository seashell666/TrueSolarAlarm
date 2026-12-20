package com.beike.truesolaralarm.xposed

import android.content.Context
import android.content.Intent
import android.location.Location
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * 在 MIUI 系统指南针进程（com.miui.compass）里监听指南针已经取得的最近位置，
 * 通过显式包名广播给“真太阳时闹钟”保存。不发起卫星搜索，不额外耗电。
 *
 * 指南针 13.2.4.1 的关键方法：
 * com.miui.compass.CompassDataManager.updateLocation(Location)（private，但 Xposed 可 hook）。
 */
class CompassLocationHook : IXposedHookLoadPackage {

    companion object {
        private const val TAG = "TrueSolarCompass"
        private const val COMPASS_PKG = "com.miui.compass"
        private const val APP_PKG = "com.beike.truesolaralarm"
        private const val ACTION_LOCATION = "com.beike.truesolaralarm.LOCATION_FROM_COMPASS"

        private fun log(message: String) {
            XposedBridge.log("$TAG: $message")
        }

        private fun resolveContext(host: Any?): Context? {
            if (host == null) return null
            if (host is Context) return host
            for (name in listOf("getActivity", "getContext")) {
                try {
                    val value = host.javaClass.getMethod(name).invoke(host)
                    if (value is Context) return value
                } catch (_: Throwable) {
                }
            }
            for (name in listOf("mAppContext", "mContext")) {
                try {
                    val field = host.javaClass.getDeclaredField(name)
                    field.isAccessible = true
                    val value = field.get(host)
                    if (value is Context) return value
                } catch (_: Throwable) {
                }
            }
            return null
        }
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != COMPASS_PKG) return
        log("loaded in ${lpparam.packageName}")

        try {
            XposedHelpers.findAndHookMethod(
                "com.miui.compass.CompassDataManager",
                lpparam.classLoader,
                "updateLocation",
                Location::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val loc = param.args.firstOrNull() as? Location ?: return
                            val lat = loc.latitude
                            val lon = loc.longitude
                            if (!lat.isFinite() || !lon.isFinite()) return
                            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return
                            if (lat == -404.0 || lon == -404.0) return
                            val ctx = resolveContext(param.thisObject) ?: return
                            val acc = if (loc.hasAccuracy()) loc.accuracy else -1f
                            val time = if (loc.time > 0L) loc.time else System.currentTimeMillis()
                            val intent = Intent(ACTION_LOCATION).apply {
                                setPackage(APP_PKG)
                                putExtra("latitude", lat)
                                putExtra("longitude", lon)
                                putExtra("accuracy", acc)
                                putExtra("time", time)
                            }
                            ctx.sendBroadcast(intent)
                            log("compass location broadcast lat=$lat lon=$lon acc=$acc provider=${loc.provider}")
                        } catch (t: Throwable) {
                            log("broadcast failed: ${t.javaClass.simpleName}: ${t.message}")
                        }
                    }
                }
            )
            log("hooked CompassDataManager.updateLocation")
        } catch (t: Throwable) {
            log("hook CompassDataManager.updateLocation failed: ${t.javaClass.simpleName}: ${t.message}")
        }
    }
}