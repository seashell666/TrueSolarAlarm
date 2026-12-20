package com.beike.truesolaralarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 接收 Vector 在 MIUI 指南针进程里发出的最近位置。
 *
 * 接收后立即保存到本应用私有 SharedPreferences；主界面如果正在显示
 * “响铃与位置”弹窗，还会用自己的动态接收器即时回填。
 */
class CompassLocationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_LOCATION_FROM_COMPASS) return
        val lat = intent.getDoubleExtra(EXTRA_LATITUDE, Double.NaN)
        val lon = intent.getDoubleExtra(EXTRA_LONGITUDE, Double.NaN)
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
            AlarmLog.log(context.applicationContext, "COMPASS_LOCATION_INVALID")
            return
        }
        val acc = intent.getFloatExtra(EXTRA_ACCURACY, -1f)
        val time = intent.getLongExtra(EXTRA_TIME, 0L).takeIf { it > 0L } ?: System.currentTimeMillis()
        val fix = Prefs.CompassFix(lat, lon, acc, time)
        Prefs.saveCompassFix(context.applicationContext, fix)
        AlarmLog.log(
            context.applicationContext,
            "COMPASS_LOCATION_RECEIVED",
            mapOf(
                "latitude" to lat,
                "longitude" to lon,
                "accuracyM" to acc,
                "timeMillis" to time
            )
        )
    }

    companion object {
        const val ACTION_LOCATION_FROM_COMPASS = "com.beike.truesolaralarm.LOCATION_FROM_COMPASS"
        const val EXTRA_LATITUDE = "latitude"
        const val EXTRA_LONGITUDE = "longitude"
        const val EXTRA_ACCURACY = "accuracy"
        const val EXTRA_TIME = "time"
    }
}