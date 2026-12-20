package com.beike.truesolaralarm

import android.content.Context
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 通过 Magisk 超级用户执行一次性权限修复脚本。
 *
 * 注意：本类只有真正执行 su 时，Magisk 才会显示授权弹窗；
 * 在此之前 Magisk 的“超级用户”列表中不会出现本 App。
 */
object RootGranter {

    data class Result(
        val suAvailable: Boolean,
        val rootGranted: Boolean,
        val exitCode: Int?,
        val output: String
    )

    fun isSuAvailable(): Boolean {
        val paths = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/vendor/bin/su",
            "/data/adb/magisk/su"
        )
        if (paths.any { File(it).exists() }) return true
        return try {
            val process = ProcessBuilder("which", "su")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText()
            process.waitFor(3, TimeUnit.SECONDS)
            output.contains("su")
        } catch (_: Throwable) {
            false
        }
    }

    fun grantEssentialPermissions(context: Context): Result {
        if (!isSuAvailable()) {
            return Result(
                suAvailable = false,
                rootGranted = false,
                exitCode = null,
                output = "未检测到 su。请确认 Magisk 已安装，或改用电脑端 setup-root.ps1。"
            )
        }

        val pkg = context.packageName
        val script = """
            PKG='$pkg'
            SDK=$(getprop ro.build.version.sdk)
            echo TS_ROOT_BEGIN
            id
            pm grant "${'$'}PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || echo "WARN:POST_NOTIFICATIONS"
            pm grant "${'$'}PKG" android.permission.USE_FULL_SCREEN_INTENT 2>/dev/null || true
            pm grant "${'$'}PKG" android.permission.ACCESS_FINE_LOCATION 2>/dev/null || echo "WARN:FINE_LOCATION_PERMISSION"
            pm grant "${'$'}PKG" android.permission.ACCESS_COARSE_LOCATION 2>/dev/null || true
            pm grant "${'$'}PKG" android.permission.VIBRATE 2>/dev/null || true
            appops set "${'$'}PKG" SCHEDULE_EXACT_ALARM allow 2>/dev/null || echo "WARN:SCHEDULE_EXACT_ALARM"
            appops set "${'$'}PKG" USE_EXACT_ALARM allow 2>/dev/null || true
            appops set "${'$'}PKG" FINE_LOCATION allow 2>/dev/null || true
            appops set "${'$'}PKG" COARSE_LOCATION allow 2>/dev/null || true
            appops set "${'$'}PKG" POST_NOTIFICATION allow 2>/dev/null || true
            appops set "${'$'}PKG" START_FOREGROUND allow 2>/dev/null || true
            appops set "${'$'}PKG" RUN_IN_BACKGROUND allow 2>/dev/null || true
            appops set "${'$'}PKG" RUN_ANY_IN_BACKGROUND allow 2>/dev/null || true
            appops set "${'$'}PKG" SYSTEM_ALERT_WINDOW allow 2>/dev/null || true
            # MIUI/HyperOS 私有 AppOp：编号不是 AOSP 标准，随版本可能变化。
            # 已验证 10020 与锁屏显示/后台前台有关、10021 与后台弹出界面有关；
            # 10008/10017 仅作为部分 MIUI 版本权限 Op 尽力写入。
            # MIUI 官方仍说明“自启动”由安全中心控制，不能保证这些数字 Op 等价于自启动开关。
            for MIUI_OP in 10008 10017 10020 10021; do
                appops set "${'$'}PKG" "${'$'}MIUI_OP" allow 2>/dev/null || echo "WARN:MIUIOP_${'$'}MIUI_OP"
            done
            settings put secure location_mode 3 2>/dev/null || true
            settings put global location_mode 3 2>/dev/null || true
            cmd deviceidle whitelist +"${'$'}PKG" 2>/dev/null || dumpsys deviceidle whitelist +"${'$'}PKG" 2>/dev/null || echo "WARN:DOZE_WHITELIST"
            cmd appops write-settings 2>/dev/null || true
            echo TS_EXACT_OP_BEGIN
            appops get "${'$'}PKG" SCHEDULE_EXACT_ALARM 2>/dev/null || true
            echo TS_DOZE_BEGIN
            dumpsys deviceidle whitelist 2>/dev/null | grep "${'$'}PKG" || true
            echo TS_LOCATION_BEGIN
            appops get "${'$'}PKG" FINE_LOCATION 2>/dev/null || true
            dumpsys package "${'$'}PKG" 2>/dev/null | grep -E "ACCESS_FINE_LOCATION|POST_NOTIFICATIONS|SCHEDULE_EXACT_ALARM" || true
            echo TS_MIUI_BEGIN
            appops get "${'$'}PKG" 2>/dev/null | grep -E "MIUIOP|RUN_ANY_IN_BACKGROUND|SCHEDULE_EXACT_ALARM" || true
            echo TS_ROOT_END
        """.trimIndent()

        return try {
            val process = ProcessBuilder("su", "-c", script)
                .redirectErrorStream(true)
                .start()

            val readerExecutor = Executors.newSingleThreadExecutor()
            val outputFuture = readerExecutor.submit<String> {
                process.inputStream.bufferedReader().readText()
            }

            val finished = process.waitFor(45, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
            }

            val output = try {
                outputFuture.get(3, TimeUnit.SECONDS)
            } catch (_: Throwable) {
                ""
            } finally {
                readerExecutor.shutdownNow()
            }

            val exitCode = if (finished) process.exitValue() else null
            val rootGranted = output.contains("uid=0") ||
                output.lineSequence().any { it.trim().startsWith("uid=0") }

            Result(
                suAvailable = true,
                rootGranted = rootGranted,
                exitCode = exitCode,
                output = output.trim()
            )
        } catch (t: Throwable) {
            Result(
                suAvailable = true,
                rootGranted = false,
                exitCode = null,
                output = "执行 su 失败：${t.javaClass.simpleName}: ${t.message}"
            )
        }
    }
}
