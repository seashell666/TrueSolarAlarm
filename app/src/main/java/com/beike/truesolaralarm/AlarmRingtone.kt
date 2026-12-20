package com.beike.truesolaralarm

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri

object AlarmRingtone {

    data class RingtoneChoice(val uri: Uri?, val title: String)

    fun defaultUri(): Uri? =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    /**
     * 系统闹钟铃声列表。首项为跟随系统默认，其余来自 RingtoneManager 的 TYPE_ALARM 铃声库。
     * 不依赖 ACTION_RINGTONE_PICKER：MIUI 上该 Intent 没有系统铃声选择器，会弹出文件管理器等第三方应用。
     */
    fun choices(context: Context): List<RingtoneChoice> {
        val result = mutableListOf(RingtoneChoice(null, "系统默认闹钟铃声"))
        val seen = mutableSetOf<String>()
        try {
            val manager = RingtoneManager(context)
            manager.setType(RingtoneManager.TYPE_ALARM)
            manager.cursor?.use { cursor ->
                while (cursor.moveToNext()) {
                    val position = cursor.position
                    val uri = manager.getRingtoneUri(position) ?: continue
                    val key = uri.toString()
                    if (!seen.add(key)) continue
                    val title = try {
                        if (cursor.isNull(RingtoneManager.TITLE_COLUMN_INDEX)) null
                        else cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX)
                            ?.takeIf { it.isNotBlank() }
                    } catch (_: Throwable) {
                        null
                    }
                    result.add(RingtoneChoice(uri, title ?: titleFor(context, uri)))
                }
            }
        } catch (t: Throwable) {
            AlarmLog.log(context, "RINGTONE_LIST_FAILED", mapOf("error" to t.message))
        }
        return result
    }

    fun selectedUri(context: Context): Uri? {
        val raw = Prefs.load(context).ringtoneUri
        return raw?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) } ?: defaultUri()
    }

    fun titleFor(context: Context, uri: Uri?): String {
        if (uri == null) return "系统默认闹钟铃声"
        return try {
            RingtoneManager.getRingtone(context, uri)?.getTitle(context)?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.takeIf { it.isNotBlank() }
                ?: "已选择铃声"
        } catch (_: Throwable) {
            uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: "已选择铃声"
        }
    }

    fun displayName(context: Context, config: AlarmConfig = Prefs.load(context)): String {
        val savedTitle = config.ringtoneTitle?.takeIf { it.isNotBlank() }
        if (savedTitle != null) return savedTitle
        if (config.ringtoneUri.isNullOrBlank()) return "系统默认闹钟铃声"
        return titleFor(context, Uri.parse(config.ringtoneUri))
    }
}