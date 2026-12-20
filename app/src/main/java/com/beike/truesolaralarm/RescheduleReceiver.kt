package com.beike.truesolaralarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmLog.log(context, "TIME_CHANGED", mapOf("action" to intent.action))
        if (Prefs.load(context).enabled) {
            AlarmScheduler.scheduleNext(context, "time:${intent.action}")
        }
    }
}
