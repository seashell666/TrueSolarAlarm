package com.beike.truesolaralarm

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Handler
import android.os.Looper

/**
 * 不再等待卫星搜索。直接读取两处已经存在的“最近位置”：
 * 1) Vector 从 MIUI 指南针进程广播并保存的指南针坐标；
 * 2) 系统 LocationManager 中各 provider 的 getLastKnownLocation（gps/network/fused/passive）。
 *
 * 两条路径都是即时返回；取时间戳最新的一条。没有数据时由界面引导打开系统指南针。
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
        onResult: (Result) -> Unit
    ) {
        val app = context.applicationContext
        val handler = Handler(Looper.getMainLooper())
        Thread {
            val fixes = mutableListOf<Fix>()

            Prefs.loadCompassFix(app)?.let { saved ->
                fixes += Fix(
                    latitude = saved.latitude,
                    longitude = saved.longitude,
                    accuracyMeters = saved.accuracyMeters,
                    provider = "miui_compass",
                    timeMillis = saved.timeMillis
                )
            }

            try {
                val fine = app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                val coarse = app.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                if (fine || coarse) {
                    val lm = app.getSystemService(LocationManager::class.java)
                    if (lm != null) {
                        for (name in listOf("gps", "network", "fused", "passive")) {
                            try {
                                val loc = lm.getLastKnownLocation(name) ?: continue
                                if (!loc.latitude.isFinite() || !loc.longitude.isFinite()) continue
                                if (loc.latitude !in -90.0..90.0 || loc.longitude !in -180.0..180.0) continue
                                fixes += Fix(
                                    latitude = loc.latitude,
                                    longitude = loc.longitude,
                                    accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else -1f,
                                    provider = "last:${loc.provider ?: name}",
                                    timeMillis = if (loc.time > 0L) loc.time else System.currentTimeMillis()
                                )
                            } catch (_: SecurityException) {
                            } catch (_: IllegalArgumentException) {
                            } catch (_: Throwable) {
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
            }

            // 优先使用 Vector 从 MIUI 指南针进程广播来的坐标；没有指南针数据时再回退系统最近位置。
            val best = fixes.firstOrNull { it.provider == "miui_compass" } ?: fixes.maxByOrNull { it.timeMillis }
            val result = if (best != null) {
                Result.Success(best)
            } else {
                Result.Failure("暂无可用的指南针或系统最近位置。已为你打开系统指南针，获取后返回本应用即可自动填入。")
            }
            handler.post { onResult(result) }
        }.start()
    }
}