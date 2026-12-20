package com.beike.truesolaralarm

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat

class RingingService : Service() {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private var autoStopRunnable: Runnable? = null
    private var silentTest = false
    private var stopped = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAlarm()
            return START_NOT_STICKY
        }

        silentTest = intent?.getBooleanExtra(AlarmScheduler.EXTRA_SILENT, false) ?: false
        startForegroundNotification(intent)
        if (!silentTest) {
            acquireWakeLock()
            startVibration()
        }
        // 静默测试把播放器增益设为 0：完整验证所选铃声能否解码启动，但确保不发声。
        startSound(muted = silentTest)
        scheduleAutoStop()
        AlarmLog.log(
            this,
            "RINGING_SERVICE_START",
            mapOf(
                "silent" to silentTest,
                "silentTestMutedPlayback" to silentTest,
                "autoStopMs" to if (silentTest) SILENT_TEST_AUTO_STOP_MS else null
            )
        )
        return START_STICKY
    }

    private fun startForegroundNotification(source: Intent?) {
        val fullScreenIntent = Intent(this, AlarmAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            source?.extras?.let { putExtras(it) }
        }
        val fullScreenPi = PendingIntent.getActivity(
            this,
            FULLSCREEN_REQUEST,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, RingingService::class.java).setAction(ACTION_STOP)
        val stopPi = PendingIntent.getService(
            this,
            STOP_REQUEST,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (silentTest) "静默测试触发成功" else "真太阳时 23:00"
        val text = if (silentTest) {
            "这是不响铃、不震动的调度测试，将在数秒后自动关闭。"
        } else {
            "点击打开闹钟页面，或点停止结束铃声"
        }
        val bigText = if (silentTest) {
            "静默测试已触发。${source?.getStringExtra(AlarmScheduler.EXTRA_BEIJING_TIME) ?: ""}"
        } else {
            "真太阳时已到 23:00。${source?.getStringExtra(AlarmScheduler.EXTRA_BEIJING_TIME) ?: ""}"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(if (silentTest) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MAX)
            .setCategory(if (silentTest) NotificationCompat.CATEGORY_SERVICE else NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(!silentTest)
            .setAutoCancel(silentTest)
            .setContentIntent(fullScreenPi)

        if (!silentTest) {
            builder.setFullScreenIntent(fullScreenPi, true)
                .addAction(R.drawable.ic_alarm, "停止响铃", stopPi)
        }

        val notification = builder.build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startSound(muted: Boolean = false) {
        releasePlayer()
        val config = Prefs.load(this)
        val selected = AlarmRingtone.selectedUri(this)
        val defaultUri = AlarmRingtone.defaultUri()
        val candidates = buildList {
            if (selected != null) add(selected)
            if (defaultUri != null && defaultUri != selected) add(defaultUri)
        }
        if (candidates.isEmpty()) {
            AlarmLog.log(this, "RINGTONE_START_FAILED", mapOf("error" to "no ringtone uri available"))
            return
        }

        for ((index, uri) in candidates.withIndex()) {
            try {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(this@RingingService, uri)
                    isLooping = true
                    val volume = if (muted) 0f else config.volume.coerceIn(0.05f, 1f)
                    setVolume(volume, volume)
                    setOnErrorListener { _, what, extra ->
                        AlarmLog.log(
                            this@RingingService,
                            "MEDIA_PLAYER_ERROR",
                            mapOf("what" to what, "extra" to extra, "uri" to uri.toString())
                        )
                        false
                    }
                    prepare()
                    start()
                }
                player = mp
                AlarmLog.log(
                    this,
                    "RINGTONE_START",
                    mapOf(
                        "uri" to uri.toString(),
                        "title" to AlarmRingtone.titleFor(this, uri),
                        "fallback" to (index > 0),
                        "muted" to muted
                    )
                )
                return
            } catch (t: Throwable) {
                AlarmLog.log(
                    this,
                    "RINGTONE_START_FAILED",
                    mapOf(
                        "uri" to uri.toString(),
                        "error" to t.message,
                        "fallback" to (index > 0)
                    )
                )
                releasePlayer()
            }
        }
    }

    private fun startVibration() {
        if (!Prefs.load(this).vibrate) return
        val pattern = longArrayOf(0, 700, 500, 700, 500)
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(VibratorManager::class.java)
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
    }

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "TrueSolarAlarm:ringing"
            )
            val autoStopMinutes = Prefs.load(this).ringMinutes
            if (autoStopMinutes <= 0) {
                // 用户配置为持续响铃时，不能用 30 分钟超时把 WakeLock 放掉；
                // 停止按钮、自动停止或服务销毁时会显式 release。
                wakeLock?.acquire()
            } else {
                wakeLock?.acquire(autoStopMinutes * 60_000L + WAKE_LOCK_GRACE_MS)
            }
        } catch (_: Throwable) {
        }
    }

    private fun scheduleAutoStop() {
        if (silentTest) {
            val runnable = Runnable { stopAlarm() }
            autoStopRunnable = runnable
            handler.postDelayed(runnable, SILENT_TEST_AUTO_STOP_MS)
            return
        }

        val minutes = Prefs.load(this).ringMinutes
        if (minutes <= 0) return
        val runnable = Runnable { stopAlarm() }
        autoStopRunnable = runnable
        handler.postDelayed(runnable, minutes * 60_000L)
    }

    private fun stopAlarm() {
        if (stopped) return
        stopped = true
        AlarmLog.log(this, if (silentTest) "SILENT_TEST_STOPPED" else "ALARM_STOPPED")
        autoStopRunnable?.let { handler.removeCallbacks(it) }
        autoStopRunnable = null
        releasePlayer()
        try {
            vibrator?.cancel()
        } catch (_: Throwable) {
        }
        vibrator = null
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Throwable) {
        }
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releasePlayer() {
        try {
            player?.let {
                if (it.isPlaying) it.stop()
                it.reset()
                it.release()
            }
        } catch (_: Throwable) {
        } finally {
            player = null
        }
    }

    override fun onDestroy() {
        stopAlarm()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "true_solar_alarm_ring"
        const val ACTION_STOP = "com.beike.truesolaralarm.STOP_RINGING"
        private const val NOTIFICATION_ID = 23001
        private const val FULLSCREEN_REQUEST = 23002
        private const val STOP_REQUEST = 23003
        private const val WAKE_LOCK_GRACE_MS = 60_000L
        private const val SILENT_TEST_AUTO_STOP_MS = 8_000L
    }
}
