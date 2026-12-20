package com.beike.truesolaralarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmLog.log(
            context,
            "BOOT_OR_UPDATE",
            mapOf("action" to intent.action)
        )
        if (Prefs.load(context).enabled) {
            AlarmScheduler.scheduleNext(context, "boot:${intent.action}")
        }
    }
}
