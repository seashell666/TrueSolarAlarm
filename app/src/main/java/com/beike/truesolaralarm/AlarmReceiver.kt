package com.beike.truesolaralarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val scheduledAt = intent.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, -1L)
        val actualAt = System.currentTimeMillis()
        val isTest = intent.getBooleanExtra(AlarmScheduler.EXTRA_TEST, false) ||
            action == AlarmScheduler.ACTION_TEST_FIRE
        // 测试默认静默，避免开发/验收时突然响铃；正式每日闹钟不受影响。
        val silent = if (intent.hasExtra(AlarmScheduler.EXTRA_SILENT)) {
            intent.getBooleanExtra(AlarmScheduler.EXTRA_SILENT, isTest)
        } else {
            isTest
        }

        AlarmLog.log(
            context,
            if (isTest) "TEST_ALARM_FIRED" else "ALARM_FIRED",
            mapOf(
                "action" to action,
                "scheduledAtEpochMs" to scheduledAt,
                "actualAtEpochMs" to actualAt,
                "deltaMs" to if (scheduledAt > 0) actualAt - scheduledAt else null,
                "eotMin" to intent.getDoubleExtra(AlarmScheduler.EXTRA_EOT, Double.NaN),
                "longitudeCorrectionMin" to intent.getDoubleExtra(
                    AlarmScheduler.EXTRA_LON_CORRECTION,
                    Double.NaN
                ),
                "beijingTime" to intent.getStringExtra(AlarmScheduler.EXTRA_BEIJING_TIME),
                "silent" to silent
            )
        )

        val serviceIntent = Intent(context, RingingService::class.java).apply {
            putExtras(intent)
            // Receiver 会把“测试默认静默”的推导结果显式传给 Service，
            // 避免直接广播未带 silent extra 时 Service 按正式闹钟响铃。
            putExtra(AlarmScheduler.EXTRA_SILENT, silent)
        }
        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (t: Throwable) {
            AlarmLog.log(
                context,
                "START_RINGING_SERVICE_FAILED",
                mapOf("error" to t.message, "silent" to silent)
            )
            if (!silent) {
                runCatching {
                    val alertIntent = Intent(context, AlarmAlertActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP
                        )
                        putExtras(intent)
                        putExtra(AlarmScheduler.EXTRA_SILENT, false)
                    }
                    context.startActivity(alertIntent)
                }
            }
        }

        if (!isTest) {
            // 一次性闹钟触发后立即排下一天；setAlarmClock 不使用重复间隔，避免 EoT 漂移。
            AlarmScheduler.scheduleNext(context, "after_fire")
        }
    }
}
