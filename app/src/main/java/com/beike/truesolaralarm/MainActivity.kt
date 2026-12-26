package com.beike.truesolaralarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.switchmaterial.SwitchMaterial
import java.text.SimpleDateFormat
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var swEnabled: SwitchMaterial
    private lateinit var dailyAlarmTitle: TextView
    private lateinit var statusPill: TextView
    private lateinit var heroTime: TextView
    private lateinit var heroDate: TextView
    private lateinit var heroExact: TextView
    private lateinit var correctionText: TextView
    private lateinit var ringSummary: TextView
    private lateinit var ringtoneSummary: TextView
    private lateinit var coordinateBadge: TextView
    private lateinit var footerText: TextView

    private var suppressSwitch = true
    private var rootRequesting = false
    private var ringtoneDialogValue: TextView? = null
    private var ringtonePreview: MediaPlayer? = null
    private var ringtonePreviewUri: String? = null

    private val dateFormatter = DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA)
    private val hourMinuteFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)
    private val exactFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.CHINA)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        refreshInfo()
        // 不再先弹运行时权限框；首次启动直接请求 Magisk，Root 成功后由脚本批量授权。
        window.decorView.postDelayed({ maybeAutoRequestRoot() }, 500L)
    }

    override fun onResume() {
        super.onResume()
        if (Prefs.load(this).enabled) {
            try {
                AlarmScheduler.scheduleNext(this, "activity_resume")
            } catch (t: Throwable) {
                AlarmLog.log(this, "RESUME_SCHEDULE_FAILED", mapOf("error" to t.message))
            }
        }
        refreshInfo()
    }

    override fun onDestroy() {
        stopRingtonePreview("activity_destroy")
        super.onDestroy()
    }

    private fun dp(value: Float): Int =
        (value * resources.displayMetrics.density).roundToInt()

    private fun color(res: Int): Int = ContextCompat.getColor(this, res)

    private fun systemAlarmVolumePercent(): Int {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        if (max <= 0) return 0
        return (audioManager.getStreamVolume(AudioManager.STREAM_ALARM) * 100f / max).roundToInt()
    }

    private fun text(
        value: String = "",
        size: Float = 14f,
        colorRes: Int = R.color.ink2,
        bold: Boolean = false
    ): TextView = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color(colorRes))
        if (bold) paint.isFakeBoldText = true
    }

    private fun card(paddingHorizontal: Float = 20f, paddingVertical: Float = 20f): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_card)
            setPadding(dp(paddingHorizontal), dp(paddingVertical), dp(paddingHorizontal), dp(paddingVertical))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14f) }
            clipToOutline = true
        }

    private fun divider(horizontalInset: Float = 0f): View = View(this).apply {
        setBackgroundColor(color(R.color.line))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(1f)
        ).apply {
            marginStart = dp(horizontalInset)
            marginEnd = dp(horizontalInset)
        }
    }

    private fun primaryButton(label: String, onClick: () -> Unit = {}): Button = Button(this).apply {
        text = label
        textSize = 16f
        paint.isFakeBoldText = true
        setTextColor(color(R.color.white))
        background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_primary_button)
        stateListAnimator = null
        minHeight = dp(56f)
        setPadding(dp(18f), dp(15f), dp(18f), dp(15f))
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
    }

    private fun iconTile(iconRes: Int): ImageView = ImageView(this).apply {
        setImageResource(iconRes)
        imageTintList = ColorStateList.valueOf(color(R.color.red_deep))
        background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_icon_tile_red)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(11f), dp(11f), dp(11f), dp(11f))
        layoutParams = LinearLayout.LayoutParams(dp(46f), dp(46f)).apply {
            marginEnd = dp(14f)
        }
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun styleDialogButtons(dialog: AlertDialog) {
        listOf(
            AlertDialog.BUTTON_POSITIVE,
            AlertDialog.BUTTON_NEGATIVE,
            AlertDialog.BUTTON_NEUTRAL
        ).forEach { which ->
            dialog.getButton(which)?.apply {
                textSize = 15f
                minHeight = dp(52f)
                setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
            }
        }
    }

    private fun fillDialogButton(button: Button?, primary: Boolean) {
        button ?: return
        button.textSize = 16f
        button.paint.isFakeBoldText = true
        button.minHeight = dp(54f)
        button.setPadding(dp(16f), dp(13f), dp(16f), dp(13f))
        button.stateListAnimator = null
        button.minWidth = dp(128f)
        // AlertDialog 的按钮实际是 MaterialButton，直接替换 background drawable 可能被忽略；
        // 用 backgroundTintList + cornerRadius 才能保证红色填充真正显示。
        button.backgroundTintList = ColorStateList.valueOf(
            color(if (primary) R.color.red_deep else R.color.gray_wash)
        )
        button.setTextColor(color(if (primary) R.color.white else R.color.ink2))
        (button as? com.google.android.material.button.MaterialButton)?.apply {
            cornerRadius = dp(16f)
            strokeWidth = 0
            rippleColor = ColorStateList.valueOf(
                if (primary) 0x33FFFFFF.toInt() else 0x1F2B2338
            )
        }
        (button.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
            lp.marginStart = dp(5f)
            lp.marginEnd = dp(5f)
            button.layoutParams = lp
        }
    }

    private fun fillTwoDialogButtons(dialog: AlertDialog) {
        styleDialogButtons(dialog)
        fillDialogButton(dialog.getButton(AlertDialog.BUTTON_NEGATIVE), false)
        fillDialogButton(dialog.getButton(AlertDialog.BUTTON_POSITIVE), true)
    }

    private fun fillSingleDialogButton(dialog: AlertDialog) {
        styleDialogButtons(dialog)
        fillDialogButton(dialog.getButton(AlertDialog.BUTTON_POSITIVE), true)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22f), dp(24f), dp(22f), dp(28f))
        }

        root.addView(text("真太阳时 · 精准闹钟", 11.5f, R.color.ink3, true).apply {
            letterSpacing = 0.08f
        })
        root.addView(text("23:00 闹钟", 30f, R.color.ink, true).apply {
            letterSpacing = -0.02f
            setPadding(0, dp(5f), 0, 0)
        })
        root.addView(text("按当地经度和均时差，每天自动校准", 13f, R.color.ink2).apply {
            setPadding(0, dp(7f), 0, dp(20f))
        })

        root.addView(buildHeroCard())
        root.addView(buildSettingsCard())

        footerText = text(
            "固定 UTC+8 · 坐标 114.280000, 23.170000\n时间计算与闹钟调度均在本机完成",
            10.5f,
            R.color.ink3
        ).apply {
            setLineSpacing(dp(3f).toFloat(), 1f)
            setPadding(dp(4f), dp(2f), dp(4f), 0)
        }
        root.addView(footerText)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
        setContentView(scroll)
    }

    private fun buildHeroCard(): View {
        val hero = card(22f, 22f)

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statusPill = text("", 11f, R.color.red_deep, true).apply {
            setPadding(dp(11f), dp(5f), dp(11f), dp(5f))
        }
        topRow.addView(statusPill)
        topRow.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
        coordinateBadge = text("114.2800°E", 11f, R.color.ink3)
        topRow.addView(coordinateBadge)
        hero.addView(topRow)

        heroTime = text("--:--", 54f, R.color.ink, true).apply {
            letterSpacing = -0.04f
            setPadding(0, dp(20f), 0, 0)
        }
        hero.addView(heroTime)

        heroDate = text("开启后自动计算", 13f, R.color.ink2)
        hero.addView(heroDate)

        heroExact = text("", 11.5f, R.color.ink3).apply {
            setPadding(0, dp(7f), 0, 0)
        }
        hero.addView(heroExact)

        hero.addView(divider().apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(1f)
            ).apply { topMargin = dp(20f); bottomMargin = dp(18f) }
        })

        correctionText = text("", 12f, R.color.ink2).apply {
            setLineSpacing(dp(4f).toFloat(), 1.15f)
        }
        hero.addView(correctionText)

        hero.addView(divider().apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(1f)
            ).apply { topMargin = dp(18f); bottomMargin = dp(14f) }
        })

        val switchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val switchText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        dailyAlarmTitle = text("每日闹钟", 15f, R.color.ink, true)
        switchText.addView(dailyAlarmTitle)
        switchText.addView(text("触发后响铃、震动并显示提醒", 11f, R.color.ink3).apply {
            setPadding(0, dp(4f), 0, 0)
        })
        switchRow.addView(switchText)

        swEnabled = SwitchMaterial(this).apply {
            thumbTintList = ColorStateList(
                arrayOf(
                    intArrayOf(android.R.attr.state_checked),
                    intArrayOf()
                ),
                intArrayOf(color(R.color.red_deep), color(R.color.white))
            )
            trackTintList = ColorStateList(
                arrayOf(
                    intArrayOf(android.R.attr.state_checked),
                    intArrayOf()
                ),
                intArrayOf(0x55D2505C, 0x222B2338)
            )
            setOnCheckedChangeListener { _, checked ->
                if (!suppressSwitch) onEnabledChanged(checked)
            }
        }
        switchRow.addView(swEnabled)
        hero.addView(switchRow)

        return hero
    }

    private fun buildSettingsCard(): View {
        val settings = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_card)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14f) }
            clipToOutline = true
        }

        ringSummary = text("", 12f, R.color.ink3)
        settings.addView(
            settingsRow("响铃与位置", ringSummary, R.drawable.ic_row_alarm) {
                openAlarmSettings()
            }
        )
        settings.addView(divider(18f))

        ringtoneSummary = text("", 12f, R.color.ink3)
        settings.addView(
            settingsRow("闹钟铃声", ringtoneSummary, R.drawable.ic_row_music) {
                pickRingtone()
            }
        )
        settings.addView(divider(18f))

        settings.addView(
            settingsRow(
                "静默测试与日志",
                text("不发声验证调度", 12f, R.color.ink3),
                R.drawable.ic_row_log
            ) { openDiagnosticsSheet() }
        )

        return settings
    }

    private fun settingsRow(
        title: String,
        valueView: TextView,
        iconRes: Int,
        onClick: () -> Unit
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(76f)
            setPadding(dp(18f), dp(18f), dp(16f), dp(18f))
            isClickable = true
            setOnClickListener { onClick() }
            val outValue = android.util.TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
            setBackgroundResource(outValue.resourceId)
        }

        row.addView(iconTile(iconRes))

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        column.addView(text(title, 16f, R.color.ink, true))
        valueView.apply {
            setPadding(0, dp(5f), 0, 0)
            maxLines = 2
            setLineSpacing(dp(2f).toFloat(), 1.1f)
        }
        column.addView(valueView)
        row.addView(column)

        val chevron = ImageView(this).apply {
            setImageResource(R.drawable.ic_chevron_right)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(dp(22f), dp(22f)).apply {
                marginStart = dp(10f)
            }
        }
        row.addView(chevron)
        return row
    }

    private fun refreshInfo() {
        val cfg = Prefs.load(this)
        val next = if (cfg.enabled) {
            try {
                SolarTimeCalculator.nextSchedule(
                    longitude = cfg.longitude,
                    latitude = cfg.latitude
                )
            } catch (_: Throwable) {
                null
            }
        } else null

        coordinateBadge.text = "${String.format(Locale.US, "%.4f", cfg.longitude)}°E"
        dailyAlarmTitle.text = "每日闹钟 · " + try {
            SolarTimeCalculator.dailyChangeText(
                longitude = cfg.longitude,
                latitude = cfg.latitude
            )
        } catch (_: Throwable) {
            "无法计算每日变化"
        }
        footerText.text =
            "固定 UTC+8 · 坐标 ${String.format(Locale.US, "%.6f", cfg.longitude)}, " +
                "${String.format(Locale.US, "%.6f", cfg.latitude)}\n" +
                "时间计算与闹钟调度均在本机完成"

        suppressSwitch = true
        swEnabled.isChecked = cfg.enabled
        suppressSwitch = false

        if (cfg.enabled) {
            statusPill.text = "已启用"
            statusPill.setBackgroundResource(R.drawable.bg_status_on)
            statusPill.setTextColor(color(R.color.red_deep))
        } else {
            statusPill.text = "已关闭"
            statusPill.setBackgroundResource(R.drawable.bg_status_off)
            statusPill.setTextColor(color(R.color.ink3))
        }

        if (next != null) {
            heroTime.text = next.beijingDateTime.format(hourMinuteFormatter)
            heroDate.text = next.beijingDateTime.format(dateFormatter) + " · 北京时间"
            heroExact.text = "精确触发 ${next.beijingDateTime.format(exactFormatter)}"
            correctionText.text = buildString {
                append("目标真太阳时 ${next.targetTrueSolarTime}\n")
                append("经度修正 ${"%.2f".format(next.longitudeCorrectionMin)} 分")
                append("    EoT ${"%+.2f".format(next.eotMin)} 分\n")
                append(
                    "${next.beijingDateTime.format(exactFormatter)}" +
                        " ${"%+.3f".format(next.longitudeCorrectionMin)} 分" +
                        " ${"%+.3f".format(next.eotMin)} 分 = 23:00"
                )
            }
        } else {
            heroTime.text = "--:--"
            heroDate.text = if (cfg.enabled) "排程计算失败，请检查坐标设置" else "开启后自动计算下一次时间"
            heroExact.text = ""
            correctionText.text = "目标真太阳时 23:00\n经度修正与均时差将在排程时显示"
        }

        ringSummary.text = buildString {
            append("音量 ${systemAlarmVolumePercent()}%")
            append(" · ")
            append(if (cfg.vibrate) "震动" else "不震动")
            append(" · ")
            append(if (cfg.ringMinutes == 0) "持续响铃" else "${cfg.ringMinutes} 分钟自停")
        }

        ringtoneSummary.text = AlarmRingtone.displayName(this, cfg)
    }

    private fun onEnabledChanged(enabled: Boolean) {
        val previous = Prefs.load(this)
        val updated = previous.copy(enabled = enabled)
        Prefs.save(this, updated)
        try {
            if (enabled) {
                val next = AlarmScheduler.scheduleNext(this, "switch_enable")
                AlarmLog.log(this, "USER_ENABLED")
                Toast.makeText(
                    this,
                    "已开启：${next?.beijingText() ?: "请检查设置"}",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                AlarmScheduler.cancelDaily(this)
                AlarmLog.log(this, "USER_DISABLED")
                Toast.makeText(this, "已关闭每日闹钟", Toast.LENGTH_SHORT).show()
            }
        } catch (t: Throwable) {
            Prefs.save(this, previous.copy(enabled = false))
            AlarmLog.log(this, "SCHEDULE_FAILED", mapOf("error" to t.message))
            Toast.makeText(this, "排钟失败：${t.message}", Toast.LENGTH_LONG).show()
        }
        refreshInfo()
    }

    private fun openAlarmSettings() {
        val cfg = Prefs.load(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22f), dp(8f), dp(22f), 0)
        }

        val longitudeEdit = field("经度", cfg.longitude.toString())
        val latitudeEdit = field("纬度", cfg.latitude.toString())
        val minutesEdit = field("自动停止分钟数，0 为持续响铃", cfg.ringMinutes.toString())
        minutesEdit.inputType = android.text.InputType.TYPE_CLASS_NUMBER

        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val maxAlarmVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_ALARM) ?: 0
        val currentAlarmVolume = if (maxAlarmVolume > 0) {
            audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 0
        } else 0
        val initialVolumePercent = if (maxAlarmVolume > 0) {
            (currentAlarmVolume * 100f / maxAlarmVolume).roundToInt()
        } else {
            (cfg.volume * 100).roundToInt()
        }
        val volumeValue = text("${initialVolumePercent}%", 13f, R.color.red_deep, true)
        val volumeSeek = SeekBar(this).apply {
            max = if (maxAlarmVolume > 0) maxAlarmVolume else 100
            progress = if (maxAlarmVolume > 0) currentAlarmVolume else initialVolumePercent
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val percent = if (maxAlarmVolume > 0) {
                        (progress * 100f / maxAlarmVolume).roundToInt()
                    } else progress
                    volumeValue.text = "$percent%"
                    if (fromUser && maxAlarmVolume > 0) {
                        runCatching {
                            audioManager?.setStreamVolume(AudioManager.STREAM_ALARM, progress, 0)
                        }.onFailure { error ->
                            AlarmLog.log(
                                this@MainActivity,
                                "SYSTEM_ALARM_VOLUME_SET_FAILED",
                                mapOf("error" to (error.message ?: error.javaClass.simpleName))
                            )
                        }
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    val progress = seekBar?.progress ?: return
                    val percent = if (maxAlarmVolume > 0) {
                        (progress * 100f / maxAlarmVolume).roundToInt()
                    } else progress
                    AlarmLog.log(
                        this@MainActivity,
                        "SYSTEM_ALARM_VOLUME_SET",
                        mapOf(
                            "index" to progress,
                            "max" to maxAlarmVolume,
                            "percent" to percent
                        )
                    )
                }
            })
        }

        val vibrateSwitch = SwitchMaterial(this).apply {
            text = "响铃时震动"
            isChecked = cfg.vibrate
            thumbTintList = switchThumbColors()
            trackTintList = switchTrackColors()
        }

        val savedFix = Prefs.loadCompassFix(this)
        val initialLocationStatus = if (savedFix != null) {
            val accuracy = if (savedFix.accuracyMeters >= 0f) {
                "±${savedFix.accuracyMeters.roundToInt()}m"
            } else "精度未知"
            "上次读取来源：小米指南针（miui_compass）\n" +
                coordinateEvidence(
                    savedFix.latitude,
                    savedFix.longitude,
                    accuracy,
                    savedFix.timeMillis
                ) + "\n点击下方按钮可重新读取并重算。"
        } else {
            "直接读取小米指南针/系统最近位置，不搜索卫星、无需等待。"
        }
        val locationStatus = text(initialLocationStatus, 11.5f, R.color.ink3).apply {
            setLineSpacing(dp(3f).toFloat(), 1.2f)
        }

        val locateButton = primaryButton("获取当前精确位置").apply {
            textSize = 15f
            minHeight = dp(52f)
        }
        locateButton.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10f) }

        fun buildUpdatedConfig() = cfg.copy(
            longitude = longitudeEdit.text.toString().toDoubleOrNull() ?: 114.28,
            latitude = latitudeEdit.text.toString().toDoubleOrNull() ?: 23.17,
            volume = if (maxAlarmVolume > 0) {
                volumeSeek.progress.toFloat() / maxAlarmVolume
            } else {
                volumeSeek.progress / 100f
            },
            vibrate = vibrateSwitch.isChecked,
            ringMinutes = minutesEdit.text.toString().toIntOrNull()?.coerceAtLeast(0) ?: 0
        )

        fun saveAndReschedule(reason: String, showToast: Boolean = true): SolarSchedule? {
            val updated = buildUpdatedConfig()
            Prefs.save(this, updated)
            return try {
                val next = if (updated.enabled) {
                    AlarmScheduler.scheduleNext(this, reason)
                } else null
                if (showToast) {
                    Toast.makeText(
                        this,
                        if (next != null) "已保存：${next.beijingText()}" else "设置已保存",
                        Toast.LENGTH_LONG
                    ).show()
                }
                refreshInfo()
                next
            } catch (t: Throwable) {
                Toast.makeText(this, "排钟失败：${t.message}", Toast.LENGTH_LONG).show()
                AlarmLog.log(this, "SCHEDULE_FAILED", mapOf("error" to t.message))
                refreshInfo()
                null
            }
        }

        fun startCompassLocate() {
            locateButton.isEnabled = false
            locateButton.text = "正在读取指南针位置…"
            locationStatus.text = "读取 MIUI 指南针与系统最近位置，不搜索卫星。"
            AlarmLog.log(this, "LOCATION_READ_BEGIN")

            GpsLocator.locate(this) { result ->
                if (isFinishing || isDestroyed) return@locate
                locateButton.isEnabled = true
                locateButton.text = "重新获取当前位置"
                when (result) {
                    is GpsLocator.Result.Success -> {
                        val fix = result.fix
                        longitudeEdit.setText(String.format(Locale.US, "%.6f", fix.longitude))
                        latitudeEdit.setText(String.format(Locale.US, "%.6f", fix.latitude))
                        val accuracy = if (fix.accuracyMeters >= 0f) {
                            "±${fix.accuracyMeters.roundToInt()}m"
                        } else "精度未知"
                        val next = saveAndReschedule("compass_location", showToast = false)
                        val providerLabel = when {
                            fix.provider.contains("compass", ignoreCase = true) -> "小米指南针"
                            else -> fix.provider
                        }
                        locationStatus.text = buildString {
                            append("已读取来源：").append(providerLabel)
                            append("（").append(fix.provider).append("）\n")
                            append(
                                coordinateEvidence(
                                    fix.latitude,
                                    fix.longitude,
                                    accuracy,
                                    fix.timeMillis
                                )
                            )
                            append("\n")
                            append(if (next != null) "已保存并重算：${next.beijingText()}" else "已保存。")
                        }
                        AlarmLog.log(
                            this,
                            "LOCATION_READ_SUCCESS",
                            mapOf(
                                "longitude" to fix.longitude,
                                "latitude" to fix.latitude,
                                "accuracyM" to fix.accuracyMeters,
                                "provider" to fix.provider,
                                "timeMillis" to fix.timeMillis
                            )
                        )
                    }
                    is GpsLocator.Result.Failure -> {
                        locationStatus.text = result.message
                        AlarmLog.log(this, "LOCATION_READ_FAILED", mapOf("error" to result.message))
                        openMiuiCompass()
                    }
                }
            }
        }

        locateButton.setOnClickListener { startCompassLocate() }

        // 系统指南针拿到位置后，Vector 会广播到本应用；弹窗打开时即时回填。
        val compassFilter = IntentFilter(CompassLocationReceiver.ACTION_LOCATION_FROM_COMPASS)
        val compassReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val lat = intent?.getDoubleExtra(CompassLocationReceiver.EXTRA_LATITUDE, Double.NaN)
                    ?: return
                val lon = intent?.getDoubleExtra(CompassLocationReceiver.EXTRA_LONGITUDE, Double.NaN)
                    ?: return
                if (!lat.isFinite() || !lon.isFinite()) return
                if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return
                val acc = intent.getFloatExtra(CompassLocationReceiver.EXTRA_ACCURACY, -1f)
                longitudeEdit.setText(String.format(Locale.US, "%.6f", lon))
                latitudeEdit.setText(String.format(Locale.US, "%.6f", lat))
                val next = saveAndReschedule("compass_location", showToast = false)
                val accuracy = if (acc >= 0f) "±${acc.roundToInt()}m" else "精度未知"
                val readAt = intent.getLongExtra(CompassLocationReceiver.EXTRA_TIME, 0L)
                    .takeIf { it > 0L } ?: System.currentTimeMillis()
                locationStatus.text = buildString {
                    append("已从小米指南针实时读取：\n")
                    append(coordinateEvidence(lat, lon, accuracy, readAt))
                    append("\n")
                    append(if (next != null) "已保存并重算：${next.beijingText()}" else "已保存。")
                }
                locateButton.isEnabled = true
                locateButton.text = "重新获取当前位置"
                AlarmLog.log(this@MainActivity, "COMPASS_LOCATION_APPLIED")
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(compassReceiver, compassFilter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(compassReceiver, compassFilter)
        }
        var compassReceiverRegistered = true

        container.addView(formLabel("经度"))
        container.addView(longitudeEdit)
        container.addView(formLabel("纬度"))
        container.addView(latitudeEdit)
        container.addView(locationStatus.apply {
            setPadding(0, dp(9f), 0, 0)
        })
        container.addView(locateButton)

        val ringtoneValue = text(AlarmRingtone.displayName(this, cfg), 14f, R.color.ink).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        container.addView(formLabel("闹钟铃声"))
        container.addView(ringtonePickerRow(ringtoneValue) { pickRingtone(ringtoneValue) })

        container.addView(formLabel("音量（系统闹钟）"))
        container.addView(volumeSeek)
        container.addView(volumeValue)
        container.addView(text("拖动会直接调整手机音量面板中的闹钟音量。", 11.5f, R.color.ink3).apply {
            setPadding(0, dp(2f), 0, 0)
        })
        container.addView(vibrateSwitch)
        container.addView(formLabel("自动停止"))
        container.addView(minutesEdit)

        val dialog = AlertDialog.Builder(this)
            .setTitle("响铃与位置")
            .setView(container)
            .setPositiveButton("保存并重算") { _, _ -> saveAndReschedule("settings_save") }
            .setNegativeButton("取消", null)
            .create()
        dialog.setOnDismissListener {
            ringtoneDialogValue = null
            if (compassReceiverRegistered) {
                runCatching { unregisterReceiver(compassReceiver) }
                compassReceiverRegistered = false
            }
            refreshInfo()
        }
        dialog.show()
        fillTwoDialogButtons(dialog)
    }

    private fun openMiuiCompass(): Boolean {
        val intent = packageManager.getLaunchIntentForPackage("com.miui.compass")
        if (intent == null) {
            Toast.makeText(this, "未找到系统指南针", Toast.LENGTH_SHORT).show()
            return false
        }
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun formLabel(value: String): TextView = text(value, 13f, R.color.ink2, true).apply {
        setPadding(0, dp(15f), 0, dp(8f))
    }

    private fun field(hint: String, value: String): EditText = EditText(this).apply {
        this.hint = hint
        setText(value)
        textSize = 15f
        minHeight = dp(54f)
        setSingleLine(true)
        setPadding(dp(15f), dp(13f), dp(15f), dp(13f))
        background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_soft_purple)
    }

    private fun switchThumbColors(): ColorStateList = ColorStateList(
        arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf()
        ),
        intArrayOf(color(R.color.red_deep), color(R.color.white))
    )

    private fun switchTrackColors(): ColorStateList = ColorStateList(
        arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf()
        ),
        intArrayOf(0x55D2505C, 0x222B2338)
    )

    private fun ringtonePickerRow(valueView: TextView, onClick: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(54f)
            setPadding(dp(15f), dp(10f), dp(12f), dp(10f))
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_soft_purple)
            isClickable = true
            setOnClickListener { onClick() }
        }
        valueView.layoutParams = LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        )
        row.addView(valueView)
        row.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_chevron_right)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(dp(22f), dp(22f))
        })
        return row
    }

    private fun pickRingtone(dialogValue: TextView? = null) {
        ringtoneDialogValue = dialogValue
        val cfg = Prefs.load(this)
        val loaded = AlarmRingtone.choices(this).toMutableList()
        val currentRaw = cfg.ringtoneUri?.takeIf { it.isNotBlank() }
        val currentUri = currentRaw?.let { Uri.parse(it) }
        var checked = if (currentRaw == null) {
            0
        } else {
            loaded.indexOfFirst { AlarmRingtone.sameUri(it.uri, currentUri) }
        }
        if (currentRaw != null && checked < 0) {
            loaded.add(
                AlarmRingtone.RingtoneChoice(
                    currentUri,
                    AlarmRingtone.displayName(this, cfg)
                )
            )
            checked = loaded.lastIndex
        }
        if (checked < 0) checked = 0
        val labels = loaded.map { it.label }.toTypedArray()
        var selectedIndex = checked
        val dialog = AlertDialog.Builder(this)
            .setTitle("闹钟铃声")
            .setSingleChoiceItems(labels, checked) { _, which ->
                selectedIndex = which
                // 系统时钟的做法：点中哪一首就立即播放试听；切换时先停掉上一首。
                playRingtonePreview(loaded.getOrNull(which))
            }
            .setNegativeButton("取消") { _, _ -> ringtoneDialogValue = null }
            .setPositiveButton("确定") { _, _ ->
                stopRingtonePreview("confirm")
                val choice = loaded.getOrNull(selectedIndex) ?: return@setPositiveButton
                val updated = Prefs.load(this).copy(
                    ringtoneUri = choice.uri?.toString(),
                    ringtoneTitle = if (choice.uri == null) null else choice.title
                )
                Prefs.save(this, updated)
                val display = AlarmRingtone.displayName(this, updated)
                ringtoneSummary.text = display
                ringtoneDialogValue?.text = display
                ringtoneDialogValue = null
                AlarmLog.log(
                    this,
                    "RINGTONE_SELECTED",
                    mapOf(
                        "uri" to (choice.uri?.toString() ?: "default"),
                        "title" to display
                    )
                )
                Toast.makeText(this, "闹钟铃声已设为：$display", Toast.LENGTH_SHORT).show()
                refreshInfo()
            }
            .setOnCancelListener { ringtoneDialogValue = null }
            .create()
        dialog.setOnDismissListener {
            stopRingtonePreview("dialog_dismiss")
            ringtoneDialogValue = null
        }
        dialog.show()
        AlarmLog.log(this, "RINGTONE_LIST_OPENED", mapOf("count" to loaded.size))
    }

    private fun playRingtonePreview(choice: AlarmRingtone.RingtoneChoice?) {
        stopRingtonePreview("switch")
        val uri = choice?.uri ?: AlarmRingtone.defaultUri()
        if (uri == null) {
            Toast.makeText(this, "试听失败：没有可用的系统铃声", Toast.LENGTH_SHORT).show()
            AlarmLog.log(this, "RINGTONE_PREVIEW_FAILED", mapOf("error" to "no_uri"))
            return
        }
        try {
            val player = MediaPlayer()
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            player.setDataSource(this, uri)
            player.isLooping = true
            player.prepare()
            player.start()
            ringtonePreview = player
            ringtonePreviewUri = uri.toString()
            AlarmLog.log(
                this,
                "RINGTONE_PREVIEW_START",
                mapOf(
                    "uri" to uri.toString(),
                    "title" to (choice?.title ?: "系统默认闹钟铃声")
                )
            )
        } catch (t: Throwable) {
            AlarmLog.log(
                this,
                "RINGTONE_PREVIEW_FAILED",
                mapOf("uri" to uri.toString(), "error" to (t.message ?: t.javaClass.simpleName))
            )
            Toast.makeText(
                this,
                "试听失败：${t.message ?: "无法播放此铃声"}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun stopRingtonePreview(reason: String) {
        val player = ringtonePreview ?: return
        ringtonePreview = null
        val uri = ringtonePreviewUri
        ringtonePreviewUri = null
        runCatching { if (player.isPlaying) player.stop() }
        runCatching { player.reset() }
        runCatching { player.release() }
        AlarmLog.log(
            this,
            "RINGTONE_PREVIEW_STOP",
            mapOf("reason" to reason, "uri" to (uri ?: ""))
        )
    }

    private fun openDiagnosticsSheet() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22f), dp(8f), dp(22f), dp(4f))
        }
        container.addView(text(
            "“立即响铃”会按当前铃声、系统闹钟音量、震动和自动停止配置，立刻打开 MIUI 系统时钟原生响铃页，可上滑关闭；“立即自检”全程静音，只验证服务、通知和铃声可解码；“2 分钟后”安排静默测试。",
            13f,
            R.color.ink2
        ).apply {
            setLineSpacing(dp(3f).toFloat(), 1.15f)
        })

        var dialogRef: AlertDialog? = null
        val ringNowButton = primaryButton("立即响铃（人工验收）") {
            dialogRef?.dismiss()
            triggerImmediateRingNow()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16f) }
        }
        container.addView(ringNowButton)

        fun secondaryButton(label: String, onClick: () -> Unit): Button = Button(this).apply {
            text = label
            textSize = 13f
            isAllCaps = false
            setTextColor(color(R.color.ink2))
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_soft_purple)
            stateListAnimator = null
            minHeight = dp(46f)
            setPadding(dp(6f), dp(8f), dp(6f), dp(8f))
            setOnClickListener { onClick() }
        }

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(9f) }
        }
        val silentButton = secondaryButton("立即自检") {
            dialogRef?.dismiss()
            startForegroundService(
                Intent(this, RingingService::class.java)
                    .putExtra(AlarmScheduler.EXTRA_SILENT, true)
            )
            AlarmLog.log(this, "USER_CLICK_SILENT_TEST_NOW")
        }
        val twoMinButton = secondaryButton("2 分钟后") {
            dialogRef?.dismiss()
            AlarmScheduler.scheduleTest(this, 120_000L, silent = true)
            AlarmLog.log(this, "USER_CLICK_SILENT_TEST_2MIN")
            Toast.makeText(this, "已安排 2 分钟后的静默测试", Toast.LENGTH_SHORT).show()
        }
        val logButton = secondaryButton("日志") {
            dialogRef?.dismiss()
            showLogDialog()
        }
        listOf(silentButton, twoMinButton, logButton).forEachIndexed { index, button ->
            actionRow.addView(button, LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                if (index > 0) marginStart = dp(5f)
                if (index < 2) marginEnd = dp(5f)
            })
        }
        container.addView(actionRow)

        val dialog = AlertDialog.Builder(this)
            .setTitle("静默测试与日志")
            .setView(container)
            .create()
        dialogRef = dialog
        dialog.show()
    }

    private fun triggerImmediateRingNow() {
        stopRingtonePreview("immediate_ring")
        val intent = Intent(this, AlarmReceiver::class.java).apply {
            action = AlarmScheduler.ACTION_TEST_FIRE
            putExtra(AlarmScheduler.EXTRA_TRIGGER_AT, System.currentTimeMillis())
            putExtra(AlarmScheduler.EXTRA_TEST, true)
            putExtra(AlarmScheduler.EXTRA_SILENT, false)
        }
        sendBroadcast(intent)
        AlarmLog.log(this, "USER_CLICK_RING_NOW")
        Toast.makeText(this, "正在启动系统闹钟响铃…", Toast.LENGTH_SHORT).show()
    }

    private fun showLogDialog() {
        val logView = TextView(this).apply {
            text = AlarmLog.readLast(this@MainActivity)
            textSize = 10.5f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(18f), dp(10f), dp(18f), 0)
        }
        val scroll = ScrollView(this).apply { addView(logView) }
        val dialog = AlertDialog.Builder(this)
            .setTitle("触发日志")
            .setView(scroll)
            .setPositiveButton("关闭", null)
            .create()
        dialog.show()
        fillSingleDialogButton(dialog)
    }

    private fun currentVersionCode(): Int {
        val info = packageManager.getPackageInfo(packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) {
            info.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            info.versionCode
        }
    }

    private fun maybeAutoRequestRoot() {
        if (isFinishing || isDestroyed) return
        val versionChanged = Prefs.lastGrantVersion(this) != currentVersionCode()
        val notificationGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val locationGranted = checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val exactAllowed = AlarmScheduler.canScheduleExactAlarms(this)
        val needsRepair = !Prefs.isRootGranted(this) || versionChanged ||
            !notificationGranted || !locationGranted || !exactAllowed
        if (!needsRepair) return
        // 权限配置完全在后台执行，只写日志，不占用主界面按钮，也不弹应用内对话框。
        requestRootPermissions()
    }

    private fun requestRootPermissions(onFinished: ((Boolean) -> Unit)? = null) {
        if (rootRequesting) return
        rootRequesting = true
        AlarmLog.log(this, "ROOT_REQUEST_BEGIN")

        Thread {
            val result = RootGranter.grantEssentialPermissions(this)
            runOnUiThread {
                rootRequesting = false
                Prefs.setRootGranted(this, result.rootGranted)

                val outputTail = result.output.takeLast(3000)
                AlarmLog.log(
                    this,
                    if (result.rootGranted) "ROOT_GRANT_SUCCESS" else "ROOT_GRANT_FAILED",
                    mapOf(
                        "exitCode" to result.exitCode,
                        "suAvailable" to result.suAvailable,
                        "output" to outputTail
                    )
                )
                if (result.rootGranted) {
                    Prefs.setLastGrantVersion(this, currentVersionCode())
                    Prefs.setRootRequested(this, true)
                    if (Prefs.load(this).enabled) {
                        runCatching { AlarmScheduler.scheduleNext(this, "permission_repair") }
                    }
                }
                refreshInfo()
                onFinished?.invoke(result.rootGranted)
            }
        }.start()
    }

    private fun coordinateEvidence(
        latitude: Double,
        longitude: Double,
        accuracy: String,
        timeMillis: Long
    ): String {
        val time = SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(Date(timeMillis))
        val decLat = String.format(Locale.US, "%.6f", latitude)
        val decLon = String.format(Locale.US, "%.6f", longitude)
        val dmsLat = formatDms(latitude, "北纬", "南纬")
        val dmsLon = formatDms(longitude, "东经", "西经")
        val cutLat = formatTruncatedDms(latitude, "北纬", "南纬")
        val cutLon = formatTruncatedDms(longitude, "东经", "西经")
        return buildString {
            append("十进制：纬度 ").append(decLat).append("，经度 ").append(decLon).append("\n")
            append("度分秒：").append(dmsLat).append("，").append(dmsLon).append("\n")
            append("指南针整秒显示：").append(cutLat).append("，").append(cutLon)
            append("（按整秒截断，是同一个坐标）\n")
            append("读取时间：").append(time).append(" · 精度 ").append(accuracy)
        }
    }

    private fun formatDms(value: Double, positive: String, negative: String): String {
        val hemisphere = if (value >= 0.0) positive else negative
        val absolute = kotlin.math.abs(value)
        var degrees = absolute.toInt()
        val minuteFloat = (absolute - degrees) * 60.0
        var minutes = minuteFloat.toInt()
        var seconds = ((minuteFloat - minutes) * 60.0 * 100.0).roundToInt() / 100.0
        if (seconds >= 60.0) {
            seconds -= 60.0
            minutes += 1
        }
        if (minutes >= 60) {
            minutes -= 60
            degrees += 1
        }
        val secondsText = if (seconds % 1.0 == 0.0) {
            String.format(Locale.US, "%.0f", seconds)
        } else {
            String.format(Locale.US, "%.2f", seconds)
        }
        return "$hemisphere $degrees°${minutes}′${secondsText}″"
    }

    /** MIUI 指南针界面按整秒截断（不四舍五入），用于解释与十进制小数显示的秒级差异。 */
    private fun formatTruncatedDms(value: Double, positive: String, negative: String): String {
        val hemisphere = if (value >= 0.0) positive else negative
        val absolute = kotlin.math.abs(value)
        val degrees = absolute.toInt()
        val minuteFloat = (absolute - degrees) * 60.0
        val minutes = minuteFloat.toInt()
        val seconds = ((minuteFloat - minutes) * 60.0).toInt()
        return "$hemisphere $degrees°${minutes}′${seconds}″"
    }
}
