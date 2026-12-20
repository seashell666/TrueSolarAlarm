package com.beike.truesolaralarm

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 只使用系统 GNSS/GPS 定位，不依赖网络定位或 Google 服务。
 * 无网络时仍可接收卫星信号，但冷启动和室内定位可能较慢或失败。
 */
object GpsLocator {

    data class Fix(
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Float,
        val provider: String,
        val timeMillis: Long
    )

    sealed class Result {
        data class Success(val fix: Fix) : Result()
        data class Failure(val message: String) : Result()
    }

    @SuppressLint("MissingPermission")
    fun locate(
        context: Context,
        timeoutMs: Long = 60_000L,
        onResult: (Result) -> Unit
    ) {
        val lm = context.getSystemService(LocationManager::class.java)
        if (lm == null) {
            onResult(Result.Failure("系统不支持定位服务"))
            return
        }

        val provider = when {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> null
        }

        if (provider == null) {
            onResult(Result.Failure("定位开关未开启；Root 脚本会尝试打开系统定位，也可下拉通知栏手动开启"))
            return
        }

        val finished = AtomicBoolean(false)
        val handler = Handler(Looper.getMainLooper())
        lateinit var listener: LocationListener

        fun complete(result: Result) {
            if (!finished.compareAndSet(false, true)) return
            handler.removeCallbacksAndMessages(null)
            runCatching { lm.removeUpdates(listener) }
            onResult(result)
        }

        listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                complete(
                    Result.Success(
                        Fix(
                            latitude = location.latitude,
                            longitude = location.longitude,
                            accuracyMeters = if (location.hasAccuracy()) location.accuracy else -1f,
                            provider = location.provider ?: provider,
                            timeMillis = location.time
                        )
                    )
                )
            }

            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Deprecated in Android Q")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }

        handler.postDelayed({
            val last = runCatching {
                lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            }.getOrNull()

            if (last != null && last.latitude in -90.0..90.0 && last.longitude in -180.0..180.0) {
                complete(
                    Result.Success(
                        Fix(
                            latitude = last.latitude,
                            longitude = last.longitude,
                            accuracyMeters = if (last.hasAccuracy()) last.accuracy else -1f,
                            provider = "last:${last.provider}",
                            timeMillis = last.time
                        )
                    )
                )
            } else {
                complete(Result.Failure("暂未收到卫星位置。请到窗边或室外稍等，首次 GNSS 冷启动可能需要数十秒到数分钟。"))
            }
        }, timeoutMs)

        try {
            lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
        } catch (security: SecurityException) {
            complete(Result.Failure("定位权限尚未授予；请先完成一次 Root 授权，或在系统权限中允许位置。"))
        } catch (t: Throwable) {
            complete(Result.Failure("启动定位失败：${t.message}"))
        }
    }
}
