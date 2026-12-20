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

        if (silent) {
            // 静默自检仍走本应用的静音播放器：验证解码/前台服务/通知链路，但完全无声。
            startRingingService(context, intent, silent = true)
        } else {
            // 正式响铃（含非静默测试）直接交给 MIUI 系统时钟原生响铃服务与全屏界面，
            // 不再使用本应用自建的响铃页。
            val nativeStarted = NativeSystemAlarm.trigger(context)
            if (nativeStarted) {
                AlarmLog.log(context, "NATIVE_ALARM_DISPATCHED")
            } else {
                // 仅当系统时钟不可用时才回退到本应用的带停止按钮的前台通知，不再弹自建全屏页。
                AlarmLog.log(context, "NATIVE_ALARM_FALLBACK_TO_RINGING_SERVICE")
                startRingingService(context, intent, silent = false)
            }
        }

        if (!isTest) {
            // 一次性闹钟触发后立即排下一天；setAlarmClock 不使用重复间隔，避免 EoT 漂移。
            AlarmScheduler.scheduleNext(context, "after_fire")
        }
    }

    private fun startRingingService(context: Context, source: Intent, silent: Boolean) {
        val serviceIntent = Intent(context, RingingService::class.java).apply {
            putExtras(source)
            // Receiver 会把静默推导结果显式传给 Service，避免直接广播未带 silent extra
            // 时 Service 按正式闹钟响铃。
            putExtra(AlarmScheduler.EXTRA_SILENT, silent)
        }
        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (t: Throwable) {
            AlarmLog.log(
                context,
                "START_RINGING_SERVICE_FAILED",
                mapOf("error" to t.message)
            )
        }
    }
}
