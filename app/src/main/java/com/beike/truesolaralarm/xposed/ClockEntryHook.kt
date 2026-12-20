package com.beike.truesolaralarm.xposed

import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.Menu
import android.view.MenuItem
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * 在 MIUI 系统时钟“闹钟”页右上角三点菜单中，把“真太阳时”放在“设置”的上一行。
 *
 * 兼容两套时钟实现：
 * - MIUI 时钟 15.x：TabNavigatorContentFragment.onCreateOptionsMenu / onOptionsItemSelected
 * - MIUI 时钟 13.x：DeskClockTabActivity.onPrepareOptionsMenu / onOptionsItemSelected
 *
 * 本类只在 Vector/LSPosed 将本应用作用域勾选到 com.android.deskclock 时加载。
 */
class ClockEntryHook : IXposedHookLoadPackage {

    companion object {
        private const val TAG = "TrueSolarClockEntry"
        private const val CLOCK_PKG = "com.android.deskclock"
        private const val APP_PKG = "com.beike.truesolaralarm"
        private const val ENTRY_TITLE = "真太阳时"

        /** 把本应用的到点请求转交给系统时钟原生 AlarmService（全屏响铃 UI 由系统自己启动）。 */
        private const val NATIVE_ALARM_ACTION = "com.beike.truesolaralarm.TRIGGER_NATIVE_ALARM"
        private const val CLOCK_ALARM_SERVICE = "com.android.deskclock.alarm.alert.AlarmService"
        private const val CLOCK_ALARM_ALERT_ACTION = "com.android.deskclock.ALARM_ALERT"
        private const val ALARM_RAW_DATA = "intent.extra.alarm_raw"
        private const val KEY_ALARM_USER_ID = "alarm_user_id"
        private const val NATIVE_ALARM_ID = 0x54534C41 // 与 NativeSystemAlarm 中的伪造闹钟 ID 一致

        /** 不与时钟自身资源 ID 冲突的固定菜单 ID。 */
        private const val ITEM_ID = 0x54534C31 // "TSL1"

        private fun log(message: String) {
            XposedBridge.log("$TAG: $message")
        }

        private fun launchApp(context: Context) {
            val intent = Intent().apply {
                component = ComponentName(APP_PKG, "$APP_PKG.MainActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            context.startActivity(intent)
            log("clock menu launched $APP_PKG")
        }

        private fun resolveContext(host: Any?): Context? {
            if (host == null) return null
            if (host is Context) return host
            val names = listOf("getActivity", "getContext")
            for (name in names) {
                try {
                    val value = host.javaClass.getMethod(name).invoke(host)
                    if (value is Context) return value
                } catch (_: Throwable) {
                }
            }
            return null
        }

        private fun startNativeAlarmService(context: Context, triggerIntent: Intent) {
            val raw = triggerIntent.getByteArrayExtra(ALARM_RAW_DATA)
            if (raw == null || raw.isEmpty()) {
                log("native alarm ignored: empty alarm_raw")
                return
            }
            val serviceIntent = Intent().apply {
                component = ComponentName(CLOCK_PKG, CLOCK_ALARM_SERVICE)
                action = CLOCK_ALARM_ALERT_ACTION
                putExtra(ALARM_RAW_DATA, raw)
                putExtra(KEY_ALARM_USER_ID, 0)
            }
            try {
                context.startForegroundService(serviceIntent)
                log("native AlarmService startForegroundService requested (${raw.size} bytes)")
            } catch (t: Throwable) {
                log("native AlarmService startForegroundService failed: ${t.javaClass.simpleName}: ${t.message}")
                try {
                    context.startService(serviceIntent)
                    log("native AlarmService fallback startService requested")
                } catch (t2: Throwable) {
                    log("native AlarmService startService failed: ${t2.javaClass.simpleName}: ${t2.message}")
                }
            }
        }

        private fun findSettingsItem(menu: Menu, context: Context?): MenuItem? {
            val res = context?.resources ?: return null
            val candidates = listOf("settings", "more")
            for (name in candidates) {
                val id = res.getIdentifier(name, "id", CLOCK_PKG)
                if (id != 0) {
                    val item = menu.findItem(id)
                    if (item != null) return item
                }
            }
            // 资源名变化时按标题兜底。
            for (i in 0 until menu.size()) {
                val item = menu.getItem(i)
                if (item.title?.toString() == "设置") return item
            }
            return null
        }

        private fun addClockEntry(menu: Menu, host: Any?) {
            if (menu.findItem(ITEM_ID) != null) return

            val context = resolveContext(host)
            val settingsItem = findSettingsItem(menu, context)
            val groupId = settingsItem?.groupId ?: 0
            val settingsOrder = settingsItem?.order ?: 0

            // MIUIX 的 MenuItemImpl 只有 final 的 mOrdering，且 MenuBuilder 是“同 order 稳定插入到末尾”。
            // 做法：先移除“设置”，加入新项，再把同 ID/标题的“设置”加回去，得到稳定顺序：
            // 原有项（作息管理、生活早报）→ 真太阳时 → 设置。设置 ID 不变，时钟自身的点击逻辑仍可按 ID 命中。
            val settingsId = settingsItem?.itemId ?: 0
            val settingsTitle = settingsItem?.title
            val settingsCondensed = settingsItem?.titleCondensed
            val settingsEnabled = settingsItem?.isEnabled ?: true
            val settingsVisible = settingsItem?.isVisible ?: true
            val settingsCheckable = try {
                settingsItem?.isCheckable ?: false
            } catch (_: Throwable) {
                false
            }
            val settingsChecked = try {
                settingsItem?.isChecked ?: false
            } catch (_: Throwable) {
                false
            }
            val settingsIcon = try {
                settingsItem?.icon
            } catch (_: Throwable) {
                null
            }

            if (settingsItem != null && settingsId != 0) {
                menu.removeItem(settingsId)
            }

            val entry = menu.add(groupId, ITEM_ID, settingsOrder, ENTRY_TITLE)
            entry.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            entry.setVisible(true)
            entry.setEnabled(true)
            entry.setOnMenuItemClickListener {
                try {
                    val ctx = context ?: resolveContext(host)
                    if (ctx != null) {
                        launchApp(ctx)
                        true
                    } else {
                        false
                    }
                } catch (t: Throwable) {
                    log("launch failed: ${t.javaClass.simpleName}: ${t.message}")
                    false
                }
            }

            if (settingsItem != null && settingsId != 0 && settingsTitle != null) {
                val restored = menu.add(groupId, settingsId, settingsOrder, settingsTitle)
                restored.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
                restored.isEnabled = settingsEnabled
                restored.isVisible = settingsVisible
                if (settingsCheckable) {
                    restored.isCheckable = true
                    restored.isChecked = settingsChecked
                }
                if (settingsCondensed != null) {
                    restored.titleCondensed = settingsCondensed
                }
                if (settingsIcon != null) {
                    restored.icon = settingsIcon
                }
            } else {
                log("settings item not found; entry appended at end")
            }

            val orderText = (0 until menu.size()).joinToString(", ") { index ->
                val item = menu.getItem(index)
                "${item.title}:${item.order}:${if (item.isVisible) "vis" else "hid"}"
            }
            log("menu entry added before settings -> [$orderText]")
        }

        private fun hookIfPresent(
            className: String,
            classLoader: ClassLoader,
            methodName: String,
            parameterType: Class<*>,
            callback: XC_MethodHook
        ) {
            try {
                XposedHelpers.findAndHookMethod(
                    className,
                    classLoader,
                    methodName,
                    parameterType,
                    callback
                )
                log("hooked $className.$methodName")
            } catch (t: Throwable) {
                log("skip $className.$methodName: ${t.javaClass.simpleName}")
            }
        }
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != CLOCK_PKG) return
        val classLoader = lpparam.classLoader
        log("loaded in ${lpparam.packageName}")

        val menuHook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                try {
                    val menu = param.args.firstOrNull() as? Menu ?: return
                    addClockEntry(menu, param.thisObject)
                } catch (t: Throwable) {
                    log("add entry failed: ${t.javaClass.simpleName}: ${t.message}")
                }
            }
        }

        val clickHook = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                try {
                    val item = param.args.firstOrNull() as? MenuItem ?: return
                    if (item.itemId != ITEM_ID) return
                    val context = resolveContext(param.thisObject)
                    if (context != null) {
                        launchApp(context)
                        param.result = true
                    }
                } catch (t: Throwable) {
                    log("click failed: ${t.javaClass.simpleName}: ${t.message}")
                }
            }
        }

        // MIUI 时钟 15.x（f2cf833f 实测 15.37.0）
        hookIfPresent(
            "com.android.deskclock.TabNavigatorContentFragment",
            classLoader,
            "onCreateOptionsMenu",
            Menu::class.java,
            menuHook
        )
        hookIfPresent(
            "com.android.deskclock.TabNavigatorContentFragment",
            classLoader,
            "onOptionsItemSelected",
            MenuItem::class.java,
            clickHook
        )

        // MIUI 时钟 13.x（32ae2fcf 实测 13.63.0）
        hookIfPresent(
            "com.android.deskclock.DeskClockTabActivity",
            classLoader,
            "onPrepareOptionsMenu",
            Menu::class.java,
            menuHook
        )
        hookIfPresent(
            "com.android.deskclock.DeskClockTabActivity",
            classLoader,
            "onOptionsItemSelected",
            MenuItem::class.java,
            clickHook
        )

        // 复用系统时钟自己的响铃链路：拦截发往 AlarmBootInitReceiver 的专用广播，
        // 在时钟进程内启动其原生 AlarmService；原有启动/闹钟初始化广播不受影响。
        try {
            XposedHelpers.findAndHookMethod(
                "com.android.deskclock.AlarmBootInitReceiver",
                classLoader,
                "onReceive",
                Context::class.java,
                Intent::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val triggerIntent = param.args.getOrNull(1) as? Intent ?: return
                            if (triggerIntent.action != NATIVE_ALARM_ACTION) return
                            val context = param.args.getOrNull(0) as? Context ?: return
                            param.result = null
                            startNativeAlarmService(context, triggerIntent)
                        } catch (t: Throwable) {
                            log("native alarm hook failed: ${t.javaClass.simpleName}: ${t.message}")
                        }
                    }
                }
            )
            log("hooked com.android.deskclock.AlarmBootInitReceiver.onReceive")
        } catch (t: Throwable) {
            log("skip AlarmBootInitReceiver.onReceive: ${t.javaClass.simpleName}")
        }

        // 系统时钟在“亮屏且未锁屏”时只弹通知、不主动开全屏响铃页；
        // 我们自己的到点闹钟需要像锁屏响铃一样始终占满屏幕。
        // 在时钟原生 AlarmService 处理完本应用闹钟后，调用它自己的 startActivity(Context, Alarm)
        // 启动原生 AlarmAlertFullScreenActivity（界面、铃声、上滑关闭全部是系统原版）。
        try {
            val alarmClass = classLoader.loadClass("com.android.deskclock.Alarm")
            val serviceClass = classLoader.loadClass("com.android.deskclock.alarm.alert.AlarmService")
            XposedHelpers.findAndHookMethod(
                serviceClass,
                "handleAlarm",
                alarmClass,
                Boolean::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val alarm = param.args.getOrNull(0) ?: return
                            val alarmId = XposedHelpers.getIntField(alarm, "id")
                            if (alarmId != NATIVE_ALARM_ID) return
                            val context = param.thisObject as? Context ?: return
                            // 把本应用“自动停止”设置映射到系统闹钟自己的超时关闭机制。
                            // 时钟原生默认 10 分钟；这里重设 mAlertTimeout 并重新注册它的超时消息。
                            val skipValue = (alarm.javaClass.getField("skipTime").get(alarm) as? Long ?: 0L).toInt()
                            val timeoutMinutes = if (skipValue > 0) skipValue else -1
                            val timeoutField = param.thisObject.javaClass.getDeclaredField("mAlertTimeout")
                            timeoutField.isAccessible = true
                            timeoutField.setInt(param.thisObject, timeoutMinutes)
                            val registerTimeout = param.thisObject.javaClass.getDeclaredMethod(
                                "registerTimeoutHandler",
                                alarmClass
                            )
                            registerTimeout.isAccessible = true
                            registerTimeout.invoke(param.thisObject, alarm)
                            log("native alarm auto-stop configured: ${if (timeoutMinutes > 0) "${timeoutMinutes}min" else "continuous"}")
                            val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                            val locked = keyguard?.inKeyguardRestrictedInputMode() == true
                            if (!locked) {
                                val method = param.thisObject.javaClass.getDeclaredMethod(
                                    "startActivity",
                                    Context::class.java,
                                    alarm.javaClass
                                )
                                method.isAccessible = true
                                method.invoke(param.thisObject, context, alarm)
                                log("native full-screen activity requested for unlocked screen")
                            } else {
                                log("keyguard locked; native AlarmService opens full-screen activity itself")
                            }
                        } catch (t: Throwable) {
                            val cause = t.cause ?: t
                            log("ensure full-screen activity failed: ${cause.javaClass.simpleName}: ${cause.message}")
                        }
                    }
                }
            )
            log("hooked com.android.deskclock.alarm.alert.AlarmService.handleAlarm")
        } catch (t: Throwable) {
            log("skip AlarmService.handleAlarm: ${t.javaClass.simpleName}")
        }
    }
}