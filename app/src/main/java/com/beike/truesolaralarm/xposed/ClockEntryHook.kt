package com.beike.truesolaralarm.xposed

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
    }
}