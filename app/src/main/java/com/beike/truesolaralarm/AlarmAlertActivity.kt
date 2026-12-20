package com.beike.truesolaralarm

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class AlarmAlertActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
        )

        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(ContextCompat.getColor(this@AlarmAlertActivity, R.color.paper))
            setPadding(dp(28), dp(48), dp(28), dp(36))
        }

        val title = TextView(this).apply {
            text = "博罗真太阳时"
            setTextColor(ContextCompat.getColor(this@AlarmAlertActivity, R.color.ink2))
            textSize = 18f
            gravity = Gravity.CENTER
        }
        root.addView(title)

        val bigTime = TextView(this).apply {
            text = "23:00"
            setTextColor(ContextCompat.getColor(this@AlarmAlertActivity, R.color.purple_deep))
            textSize = 84f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(4))
        }
        root.addView(bigTime)

        val beijing = TextView(this).apply {
            text = "北京时间 ${intent.getStringExtra(AlarmScheduler.EXTRA_BEIJING_TIME) ?: ""}"
            setTextColor(ContextCompat.getColor(this@AlarmAlertActivity, R.color.ink))
            textSize = 18f
            gravity = Gravity.CENTER
        }
        root.addView(beijing)

        val eot = intent.getDoubleExtra(AlarmScheduler.EXTRA_EOT, Double.NaN)
        val lonCorr = intent.getDoubleExtra(AlarmScheduler.EXTRA_LON_CORRECTION, Double.NaN)
        val detail = TextView(this).apply {
            text = if (!eot.isNaN() && !lonCorr.isNaN()) {
                "经度修正 ${"%.3f".format(lonCorr)} 分\n均时差 EoT ${"%.3f".format(eot)} 分"
            } else {
                "真太阳时 = 北京时间 + 经度修正 + EoT"
            }
            setTextColor(ContextCompat.getColor(this@AlarmAlertActivity, R.color.ink3))
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, dp(20), 0, dp(28))
        }
        root.addView(detail)

        val stop = TextView(this).apply {
            text = "停止响铃"
            gravity = Gravity.CENTER
            textSize = 20f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@AlarmAlertActivity, R.color.white))
            setBackgroundResource(R.drawable.bg_stop_button)
            setPadding(dp(24), dp(18), dp(24), dp(18))
            setOnClickListener {
                startService(
                    Intent(this@AlarmAlertActivity, RingingService::class.java)
                        .setAction(RingingService.ACTION_STOP)
                )
                finishAndRemoveTask()
            }
        }
        val stopLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(24) }
        root.addView(stop, stopLp)

        setContentView(root)
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(KeyguardManager::class.java)
            km?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
    }
}
