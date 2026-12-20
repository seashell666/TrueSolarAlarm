package com.beike.truesolaralarm

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Parcel
import android.util.Log
import kotlin.math.roundToInt

/**
 * 不在本应用内自建响铃界面，而是把一次“闹钟已到点”的请求交给 MIUI 系统时钟：
 *
 * 1. 本应用用 Parcel 按系统 `com.android.deskclock.Alarm` 的序列化格式写好闹钟数据；
 * 2. 显式广播给时钟里已导出的 `AlarmBootInitReceiver`，让时钟进程冷启动也会加载 Vector 模块；
 * 3. 时钟进程里的 [com.beike.truesolaralarm.xposed.ClockEntryHook] 拦截这个专用广播，
 *    用 `startForegroundService` 启动时钟自己的非导出 `AlarmService`；
 * 4. 后续铃声、震动、锁屏全屏界面、上滑退出全部由系统时钟原生链路完成。
 */
object NativeSystemAlarm {

    private const val TAG = "TrueSolarNativeAlarm"
    const val CLOCK_PACKAGE = "com.android.deskclock"
    const val CLOCK_RECEIVER = "com.android.deskclock.AlarmBootInitReceiver"
    const val CLOCK_SERVICE = "com.android.deskclock.alarm.alert.AlarmService"
    const val ACTION_TRIGGER_NATIVE_ALARM = "com.beike.truesolaralarm.TRIGGER_NATIVE_ALARM"
    const val EXTRA_ALARM_RAW = "intent.extra.alarm_raw"
    const val EXTRA_ALARM_USER_ID = "alarm_user_id"
    const val ACTION_CLOCK_ALARM_ALERT = "com.android.deskclock.ALARM_ALERT"

    /** 固定且足够独特的伪造闹钟 ID；时钟数据库里不存在该 ID 时其更新操作会自然跳过。 */
    private const val NATIVE_ALARM_ID = 0x54534C41 // "TSLA"
    private const val TRIGGER_LABEL = "真太阳时 23:00"

    /**
     * 构造系统 Alarm 的原始 Parcel 字节；字段顺序必须与时钟进程中的
     * `com.android.deskclock.Alarm(Parcel)` / `writeToParcel` 完全一致。
     */
    fun buildAlarmRaw(context: Context, config: AlarmConfig = Prefs.load(context)): ByteArray {
        val alertUri: Uri? = AlarmRingtone.selectedUri(context) ?: AlarmRingtone.defaultUri()
        val now = System.currentTimeMillis()
        val parcel = Parcel.obtain()
        try {
            parcel.writeInt(NATIVE_ALARM_ID)
            parcel.writeInt(1) // enabled
            parcel.writeInt(23) // hour
            parcel.writeInt(0) // minutes
            parcel.writeInt(0) // seconds
            parcel.writeInt(0) // daysOfWeek coded
            parcel.writeLong(now) // time
            parcel.writeInt(if (config.vibrate) 1 else 0)
            parcel.writeString(TRIGGER_LABEL)
            parcel.writeParcelable(alertUri, 0)
            parcel.writeInt(0) // silent
            parcel.writeInt(0) // deleteAfterUse
            // skipTime 仅用于向时钟进程传递本应用的“自动停止分钟数”：
            // 正整数 = 响铃 N 分钟后自动停止；-1 = 持续响铃（不自动停止）。
            parcel.writeLong(if (config.ringMinutes > 0) config.ringMinutes.toLong() else -1L)
            return parcel.marshall()
        } finally {
            parcel.recycle()
        }
    }

    fun trigger(context: Context, config: AlarmConfig = Prefs.load(context)): Boolean {
        return try {
            val component = ComponentName(CLOCK_PACKAGE, CLOCK_RECEIVER)
            val receiverVisible = try {
                context.packageManager.getReceiverInfo(component, 0)
                true
            } catch (t: Throwable) {
                Log.w(TAG, "clock receiver not visible: ${t.message}")
                false
            }
            if (!receiverVisible) {
                AlarmLog.log(
                    context,
                    "NATIVE_ALARM_UNAVAILABLE",
                    mapOf("reason" to "clock_receiver_not_found", "component" to component.flattenToShortString())
                )
                return false
            }

            // 沿用应用里的音量设置；系统闹钟服务播放时会读取系统 Alarm 音量通道。
            applyAlarmVolume(context, config.volume)

            val raw = buildAlarmRaw(context, config)
            val triggerIntent = Intent(ACTION_TRIGGER_NATIVE_ALARM).apply {
                this.component = component
                addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                putExtra(EXTRA_ALARM_RAW, raw)
            }
            context.sendBroadcast(triggerIntent)
            AlarmLog.log(
                context,
                "NATIVE_ALARM_TRIGGER_SENT",
                mapOf(
                    "component" to component.flattenToShortString(),
                    "ringtoneUri" to (AlarmRingtone.selectedUri(context)?.toString() ?: "default"),
                    "vibrate" to config.vibrate,
                    "volumePercent" to (config.volume.coerceIn(0f, 1f) * 100f).roundToInt()
                )
            )
            true
        } catch (t: Throwable) {
            AlarmLog.log(
                context,
                "NATIVE_ALARM_TRIGGER_FAILED",
                mapOf("error" to (t.message ?: t.javaClass.simpleName))
            )
            false
        }
    }

    private fun applyAlarmVolume(context: Context, volume: Float) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            if (max <= 0) return
            val target = (volume.coerceIn(0f, 1f) * max).roundToInt().coerceIn(0, max)
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
            AlarmLog.log(
                context,
                "NATIVE_ALARM_VOLUME_SET",
                mapOf("requestedPercent" to (volume * 100f).roundToInt(), "index" to target, "max" to max)
            )
        } catch (t: Throwable) {
            AlarmLog.log(
                context,
                "NATIVE_ALARM_VOLUME_FAILED",
                mapOf("error" to (t.message ?: t.javaClass.simpleName))
            )
        }
    }
}