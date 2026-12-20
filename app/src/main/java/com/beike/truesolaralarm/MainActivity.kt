package com.beike.truesolaralarm

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.switchmaterial.SwitchMaterial

class MainActivity : AppCompatActivity() {

    private lateinit var swEnabled: SwitchMaterial
    private lateinit var etLongitude: EditText
    private lateinit var etLatitude: EditText
    private lateinit var etRingMinutes: EditText
    private lateinit var seekVolume: SeekBar
    private lateinit var tvVolume: TextView
    private lateinit var swVibrate: SwitchMaterial
    private lateinit var tvNext: TextView
    private lateinit var tvCalc: TextView
    private lateinit var tvPermission: TextView
    private lateinit var tvLog: TextView
    private lateinit var btnRoot: Button
    private var rootRequesting = false

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            refreshInfo()
            window.decorView.postDelayed({ maybeAutoRequestRoot() }, 500L)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val notificationDialogRequested = requestNotificationPermissionIfNeeded()
        buildUi()
        loadToUi()
        refreshInfo()
        if (!notificationDialogRequested) {
            window.decorView.postDelayed({ maybeAutoRequestRoot() }, 700L)
        }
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

    private fun buildUi() {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(28))
        }

        fun text(
            value: String,
            size: Float = 14f,
            color: Int = R.color.ink2,
            bold: Boolean = false
        ) = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(ContextCompat.getColor(this@MainActivity, color))
            if (bold) paint.isFakeBoldText = true
        }

        fun card(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_card)
            setPadding(dp(18), dp(16), dp(18), dp(16))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(14)
            layoutParams = lp
        }

        fun primaryButton(label: String, onClick: () -> Unit): Button = Button(this).apply {
            text = label
            textSize = 15f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.white))
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_primary_button)
            stateListAnimator = null
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setOnClickListener { onClick() }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(10)
            layoutParams = lp
        }

        val title = text("博罗真太阳闹钟", 26f, R.color.ink, true)
        root.addView(title)
        root.addView(text("每天对准博罗当地真太阳时 23:00，而不是北京时间 23:00", 13f, R.color.ink3))

        // 状态卡
        val statusCard = card()
        swEnabled = SwitchMaterial(this).apply { text = "启用每日闹钟"; textSize = 16f }
        statusCard.addView(swEnabled)
        tvNext = text("", 18f, R.color.purple_deep, true)
        tvNext.setPadding(0, dp(10), 0, dp(4))
        statusCard.addView(tvNext)
        tvCalc = text("", 13f, R.color.ink2)
        statusCard.addView(tvCalc)
        root.addView(statusCard)

        // 参数卡
        val paramCard = card()
        paramCard.addView(text("地点与响铃", 16f, R.color.ink, true))
        etLongitude = edit("经度，例如 114.28")
        etLatitude = edit("纬度，例如 23.17")
        etRingMinutes = edit("自动停止分钟数，0 表示持续到手动关闭")
        etRingMinutes.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        paramCard.addView(label("经度"))
        paramCard.addView(etLongitude)
        paramCard.addView(label("纬度"))
        paramCard.addView(etLatitude)
        paramCard.addView(label("音量"))

        seekVolume = SeekBar(this).apply { max = 100; progress = 85 }
        tvVolume = text("85%", 13f, R.color.purple_deep, true)
        seekVolume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                tvVolume.text = "$progress%"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        paramCard.addView(seekVolume)
        paramCard.addView(tvVolume)

        swVibrate = SwitchMaterial(this).apply { text = "响铃时震动"; textSize = 14f }
        paramCard.addView(swVibrate)
        paramCard.addView(label("自动停止"))
        paramCard.addView(etRingMinutes)

        paramCard.addView(primaryButton("保存并重算下一次闹钟") { saveAndSchedule() })
        root.addView(paramCard)

        // 测试与权限
        val actionCard = card()
        actionCard.addView(text("测试与保活", 16f, R.color.ink, true))
        btnRoot = primaryButton("一键 Root 授权并修复权限（首次会弹 Magisk）") {
            requestRootPermissions()
        }
        actionCard.addView(btnRoot)
        actionCard.addView(primaryButton("2 分钟后静默测试（不响铃）") {
            AlarmScheduler.scheduleTest(this, 120_000L, silent = true)
            Toast.makeText(this, "已安排 2 分钟后的静默测试", Toast.LENGTH_SHORT).show()
            AlarmLog.log(this, "USER_CLICK_SILENT_TEST_2MIN")
        })
        actionCard.addView(primaryButton("立即静默测试（不响铃/不震动）") {
            val intent = Intent(this, RingingService::class.java)
                .putExtra(AlarmScheduler.EXTRA_SILENT, true)
            startForegroundService(intent)
            AlarmLog.log(this, "USER_CLICK_SILENT_TEST_NOW")
        })
        actionCard.addView(primaryButton("申请精确闹钟权限") { openExactAlarmSettings() })
        actionCard.addView(primaryButton("申请电池不优化") { openBatteryOptimization() })
        actionCard.addView(primaryButton("打开 MIUI 自启动设置") { openMiuiAutoStart() })
        actionCard.addView(primaryButton("打开应用详情/通知设置") { openAppDetails() })
        tvPermission = text("", 13f, R.color.ink2)
        actionCard.addView(tvPermission)
        root.addView(actionCard)

        // 日志
        val logCard = card()
        logCard.addView(text("触发日志", 16f, R.color.ink, true))
        logCard.addView(text(AlarmLog.path(this), 11f, R.color.ink3))
        tvLog = TextView(this).apply {
            textSize = 11f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.ink2))
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(0, dp(10), 0, 0)
        }
        logCard.addView(tvLog)
        root.addView(logCard)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
        setContentView(scroll)
    }

    private fun label(value: String): TextView {
        val density = resources.displayMetrics.density
        return TextView(this).apply {
            text = value
            textSize = 13f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.ink2))
            setPadding(0, (10 * density).toInt(), 0, (4 * density).toInt())
        }
    }

    private fun edit(hint: String): EditText {
        val density = resources.displayMetrics.density
        return EditText(this).apply {
            this.hint = hint
            textSize = 14f
            setSingleLine(true)
            setPadding((12 * density).toInt(), (10 * density).toInt(), (12 * density).toInt(), (10 * density).toInt())
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_soft_purple)
        }
    }

    private fun loadToUi() {
        val cfg = Prefs.load(this)
        swEnabled.isChecked = cfg.enabled
        etLongitude.setText(cfg.longitude.toString())
        etLatitude.setText(cfg.latitude.toString())
        etRingMinutes.setText(cfg.ringMinutes.toString())
        seekVolume.progress = (cfg.volume * 100).toInt()
        tvVolume.text = "${seekVolume.progress}%"
        swVibrate.isChecked = cfg.vibrate
    }

    private fun saveAndSchedule() {
        val lon = etLongitude.text.toString().toDoubleOrNull() ?: 114.28
        val lat = etLatitude.text.toString().toDoubleOrNull() ?: 23.17
        val minutes = etRingMinutes.text.toString().toIntOrNull()?.coerceAtLeast(0) ?: 0
        val config = AlarmConfig(
            enabled = swEnabled.isChecked,
            longitude = lon,
            latitude = lat,
            volume = seekVolume.progress / 100f,
            vibrate = swVibrate.isChecked,
            ringMinutes = minutes
        )
        Prefs.save(this, config)
        try {
            if (config.enabled) {
                val next = AlarmScheduler.scheduleNext(this, "user_save")
                Toast.makeText(this, "已保存：${next?.beijingText()}", Toast.LENGTH_LONG).show()
            } else {
                AlarmScheduler.cancelDaily(this)
                AlarmLog.log(this, "USER_DISABLED")
                Toast.makeText(this, "已关闭每日闹钟", Toast.LENGTH_SHORT).show()
            }
        } catch (t: Throwable) {
            Toast.makeText(this, "排钟失败：${t.message}", Toast.LENGTH_LONG).show()
            AlarmLog.log(this, "SCHEDULE_FAILED", mapOf("error" to t.message))
        }
        refreshInfo()
    }

    private fun refreshInfo() {
        val cfg = Prefs.load(this)
        val next = if (cfg.enabled) {
            SolarTimeCalculator.nextSchedule(
                longitude = cfg.longitude,
                latitude = cfg.latitude
            )
        } else null

        tvNext.text = if (next != null) {
            "下一次：${next.beijingText()}"
        } else {
            "每日闹钟已关闭"
        }
        tvCalc.text = if (next != null) {
            "目标真太阳时 ${next.targetTrueSolarTime}\n" +
                "经度修正 ${"%.3f".format(next.longitudeCorrectionMin)} 分，" +
                "EoT ${"%.3f".format(next.eotMin)} 分\n" +
                "触发时间戳 ${next.triggerAtMillis}"
        } else ""

        val exact = AlarmScheduler.canScheduleExactAlarms(this)
        tvPermission.text = buildString {
            append("精确闹钟权限：")
            append(if (exact) "已允许" else "未允许，需点击上方按钮或在系统设置中开启")
            append("\n通知权限：")
            append(
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                ) "已允许" else "未允许"
            )
            append("\nRoot：")
            append(
                when {
                    Prefs.isRootGranted(this@MainActivity) ->
                        "Magisk 已授权，权限修复脚本已成功执行"
                    Prefs.wasRootRequested(this@MainActivity) ->
                        "未确认授权，可点上方按钮重新请求"
                    else -> "尚未请求，首次启动时会主动弹出说明"
                }
            )
            append("\nMIUI 还需手动允许自启动、后台弹出界面、锁屏显示，并把电池策略设为无限制。")
        }
        tvLog.text = AlarmLog.readLast(this)
    }

    private fun requestNotificationPermissionIfNeeded(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            true
        } else {
            false
        }
    }

    private fun maybeAutoRequestRoot() {
        if (isFinishing || isDestroyed) return
        if (Prefs.wasRootRequested(this) || Prefs.isRootGranted(this)) return
        Prefs.setRootRequested(this, true)

        AlertDialog.Builder(this)
            .setTitle("请求 Root 授权")
            .setMessage(
                "真太阳闹钟需要用 Root 自动完成通知、精确闹钟、全屏提醒和 Doze 白名单授权。\n\n" +
                    "点击“立即请求”后，请在 Magisk 弹窗中选择允许；如果有“记住/永久授权”选项，请一并勾选。"
            )
            .setPositiveButton("立即请求") { _, _ -> requestRootPermissions() }
            .setNegativeButton("稍后手动") { _, _ ->
                AlarmLog.log(this, "ROOT_REQUEST_DEFERRED")
            }
            .setCancelable(false)
            .show()
    }

    private fun requestRootPermissions() {
        if (rootRequesting) return
        rootRequesting = true
        btnRoot.isEnabled = false
        btnRoot.text = "正在请求 Root，请在 Magisk 弹窗中允许…"
        AlarmLog.log(this, "ROOT_REQUEST_BEGIN")

        Thread {
            val result = RootGranter.grantEssentialPermissions(this)
            runOnUiThread {
                rootRequesting = false
                btnRoot.isEnabled = true
                btnRoot.text = "重新执行 Root 授权/权限修复"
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
                refreshInfo()

                if (result.rootGranted) {
                    Toast.makeText(
                        this,
                        "Root 授权成功，系统权限已尝试自动修复",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    val hint = if (!result.suAvailable) {
                        "未检测到 su/Magisk。请确认新机已安装 Magisk，或用电脑端 root-helper 脚本授权。"
                    } else {
                        "Magisk 未允许本次 Root 请求，或部分授权命令执行失败。可重新点击按钮，并在 Magisk 中选择允许。"
                    }
                    AlertDialog.Builder(this)
                        .setTitle("Root 授权未完成")
                        .setMessage("$hint\n\n${result.output.takeLast(1200)}")
                        .setPositiveButton("知道了", null)
                        .show()
                }
            }
        }.start()
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                        .setData(Uri.parse("package:$packageName"))
                )
            } catch (_: Throwable) {
                openAppDetails()
            }
        } else {
            Toast.makeText(this, "当前系统无需单独申请精确闹钟权限", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openBatteryOptimization() {
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    .setData(Uri.parse("package:$packageName"))
            )
        } catch (_: Throwable) {
            openAppDetails()
        }
    }

    private fun openAppDetails() {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.parse("package:$packageName"))
            )
        } catch (_: Throwable) {
        }
    }

    private fun openMiuiAutoStart() {
        val intents = listOf(
            Intent().setComponent(
                ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            ),
            Intent().setComponent(
                ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.permissions.PermissionsEditorActivity"
                )
            ).putExtra("extra_pkgname", packageName),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:$packageName"))
        )
        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
                return
            } catch (_: Throwable) {
            }
        }
    }
}
