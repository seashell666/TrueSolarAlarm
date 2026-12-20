package com.beike.truesolaralarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.getSystemService

object AlarmScheduler {
    const val ACTION_FIRE = "com.beike.truesolaralarm.FIRE"
    const val ACTION_TEST_FIRE = "com.beike.truesolaralarm.TEST_FIRE"

    const val EXTRA_TRIGGER_AT = "trigger_at"
    const val EXTRA_EOT = "eot_min"
    const val EXTRA_LON_CORRECTION = "longitude_correction_min"
    const val EXTRA_BEIJING_TIME = "beijing_time"
    const val EXTRA_TEST = "is_test"
    const val EXTRA_SILENT = "silent_test"

    private const val DAILY_REQUEST_CODE = 1001
    private const val TEST_REQUEST_CODE = 1002
    private const val SHOW_REQUEST_CODE = 1003

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService<AlarmManager>() ?: return false
        return am.canScheduleExactAlarms()
    }

    fun scheduleNext(context: Context, reason: String): SolarSchedule? {
        val config = Prefs.load(context)
        if (!config.enabled) {
            cancelDaily(context)
            AlarmLog.log(context, "SCHEDULE_SKIPPED", mapOf("reason" to reason, "enabled" to false))
            return null
        }

        val schedule = SolarTimeCalculator.nextSchedule(
            longitude = config.longitude,
            latitude = config.latitude
        )
        val am = context.getSystemService<AlarmManager>()
            ?: throw IllegalStateException("AlarmManager unavailable")

        val fireIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_TRIGGER_AT, schedule.triggerAtMillis)
            putExtra(EXTRA_EOT, schedule.eotMin)
            putExtra(EXTRA_LON_CORRECTION, schedule.longitudeCorrectionMin)
            putExtra(EXTRA_BEIJING_TIME, schedule.beijingText())
        }
        val firePi = PendingIntent.getBroadcast(
            context,
            DAILY_REQUEST_CODE,
            fireIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val showPi = PendingIntent.getActivity(
            context,
            SHOW_REQUEST_CODE,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            // setAlarmClock 是闹钟类最强保证：Doze/低电量下也会被系统作为关键闹钟唤醒。
            val info = AlarmManager.AlarmClockInfo(schedule.triggerAtMillis, showPi)
            am.setAlarmClock(info, firePi)
        } catch (security: SecurityException) {
            AlarmLog.log(
                context,
                "EXACT_PERMISSION_DENIED_FALLBACK",
                mapOf("reason" to reason, "error" to security.message)
            )
            // 没有精确闹钟权限时的降级方案；Doze 下可能延迟，不能宣称满足 1 分钟误差。
            am.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                schedule.triggerAtMillis,
                firePi
            )
        }

        AlarmLog.log(
            context,
            "SCHEDULE_NEXT",
            mapOf(
                "reason" to reason,
                "date" to schedule.date.toString(),
                "targetTrueSolarTime" to schedule.targetTrueSolarTime.toString(),
                "longitude" to schedule.longitude,
                "latitude" to schedule.latitude,
                "longitudeCorrectionMin" to format6(schedule.longitudeCorrectionMin),
                "eotMin" to format6(schedule.eotMin),
                "beijingTrigger" to schedule.beijingText(),
                "triggerAtEpochMs" to schedule.triggerAtMillis,
                "exactAlarmAllowed" to canScheduleExactAlarms(context)
            )
        )
        return schedule
    }

    fun scheduleTest(
        context: Context,
        delayMillis: Long = 120_000L,
        silent: Boolean = true
    ) {
        val at = System.currentTimeMillis() + delayMillis
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TEST_FIRE
            putExtra(EXTRA_TRIGGER_AT, at)
            putExtra(EXTRA_TEST, true)
            putExtra(EXTRA_SILENT, silent)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            TEST_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val am = context.getSystemService<AlarmManager>() ?: return
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        AlarmLog.log(
            context,
            "SCHEDULE_TEST",
            mapOf(
                "triggerAtEpochMs" to at,
                "delayMs" to delayMillis,
                "silent" to silent
            )
        )
    }

    fun cancelDaily(context: Context) {
        val intent = Intent(context, AlarmReceiver::class.java).setAction(ACTION_FIRE)
        val pi = PendingIntent.getBroadcast(
            context,
            DAILY_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            val am = context.getSystemService<AlarmManager>()
            am?.cancel(pi)
            pi.cancel()
        }
    }

    private fun format6(value: Double): String = String.format("%.6f", value)
}
