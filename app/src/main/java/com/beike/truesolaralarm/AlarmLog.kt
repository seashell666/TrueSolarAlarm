package com.beike.truesolaralarm

import android.content.Context
import android.util.Log
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object AlarmLog {
    private const val FILE_NAME = "true_solar_alarm.log"
    private val ZONE: ZoneId = ZoneId.of("Asia/Shanghai")
    private val TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSXXX")

    @Synchronized
    fun log(context: Context, event: String, fields: Map<String, Any?> = emptyMap()) {
        val now = Instant.now()
        val body = buildString {
            append(TIME_FORMAT.format(now.atZone(ZONE)))
            append(" event=").append(event)
            fields.forEach { (k, v) ->
                append(' ').append(k).append('=')
                append(v?.toString() ?: "null")
            }
        }
        Log.i("TrueSolarAlarm", body)
        try {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            dir.mkdirs()
            File(dir, FILE_NAME).appendText(body + "\n", Charsets.UTF_8)
        } catch (t: Throwable) {
            Log.w("TrueSolarAlarm", "write log failed: ${t.message}")
        }
    }

    fun path(context: Context): String {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        return File(dir, FILE_NAME).absolutePath
    }

    fun readLast(context: Context, maxChars: Int = 16000): String {
        return try {
            val file = File(path(context))
            if (!file.exists()) return "暂无日志"
            val text = file.readText(Charsets.UTF_8)
            if (text.length <= maxChars) text else text.takeLast(maxChars)
        } catch (t: Throwable) {
            "读取日志失败: ${t.message}"
        }
    }
}
