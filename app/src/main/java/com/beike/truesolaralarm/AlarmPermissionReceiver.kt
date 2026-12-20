package com.beike.truesolaralarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmPermissionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val allowed = AlarmScheduler.canScheduleExactAlarms(context)
        AlarmLog.log(
            context,
            "EXACT_ALARM_PERMISSION_CHANGED",
            mapOf("allowed" to allowed)
        )
        if (allowed && Prefs.load(context).enabled) {
            AlarmScheduler.scheduleNext(context, "permission_changed")
        }
    }
}
