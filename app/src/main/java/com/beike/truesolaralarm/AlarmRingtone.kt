package com.beike.truesolaralarm

import android.content.ContentUris
import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.provider.MediaStore
import android.util.Log

object AlarmRingtone {

    private const val TAG = "TrueSolarRingtone"
    private const val DEFAULT_TITLE = "系统默认闹钟铃声"

    data class RingtoneChoice(
        val uri: Uri?,
        val title: String,
        val durationMs: Long? = null,
        val systemKey: String? = null
    ) {
        val label: String
            get() = durationMs?.let { "$title · ${durationLabel(it)}" } ?: title
    }

    /**
     * MIUI 14 / 系统时钟“闹钟铃声”页“系统铃声”分类中的中文名称。
     * 键名来自系统音源文件名（小写）；中文名来自 framework-ext-res 的中文资源。
     * 包含 9 个 alarms 音源 + 26 个 ringtones 音源，共 35 个可选系统铃声。
     */
    private val SYSTEM_TITLES = mapOf(
        "alarmclock" to "老式闹钟",
        "beep" to "BB机",
        "breeze" to "风与风铃",
        "chimes" to "慢慢起床",
        "daydream" to "白日梦",
        "dewdrops" to "晨露",
        "fireflies" to "萤火虫",
        "morning" to "我爱工作工作使我快乐",
        "sunrise" to "风与峡谷",
        "acousticguitar" to "浪人吉他",
        "atlantis" to "神秘海域（立体声）",
        "candy" to "糖果",
        "carousel" to "月球漫步",
        "celesta" to "钢片琴",
        "childhood" to "小时候",
        "country" to "田野吉他",
        "cowboy" to "西部牛仔",
        "digitaluniverse" to "数字宇宙（立体声）",
        "fairyland" to "仙境",
        "fantasy" to "自由国度",
        "fieldtrip" to "春游",
        "glee" to "逗趣",
        "icelatte" to "冰拿铁",
        "kungfu" to "功夫",
        "lollipop" to "跳跳糖",
        "mi" to "小米抒情版",
        "mihouse" to "小米电子版",
        "mijazz" to "小米爵士版",
        "miremix" to "小米清新版",
        "mountainspring" to "山泉",
        "orange" to "嘻哈少年",
        "reveries" to "回转记忆（立体声）",
        "spaceage" to "太空",
        "toyrobot" to "玩具之家",
        "vigor" to "跳跃"
    )

    /** 按系统时钟“闹钟铃声”页的顺序排列：先是 9 个闹钟音源，再是 26 个系统铃声音源。 */
    private val SYSTEM_ORDER = listOf(
        "beep", "daydream", "dewdrops", "sunrise", "breeze",
        "alarmclock", "chimes", "morning", "fireflies",
        "icelatte", "fieldtrip", "glee", "kungfu", "celesta",
        "spaceage", "country", "candy", "vigor", "lollipop",
        "toyrobot", "fairyland", "orange", "childhood", "mi",
        "acousticguitar", "atlantis", "carousel", "cowboy", "digitaluniverse",
        "fantasy", "mihouse", "mijazz", "miremix", "mountainspring", "reveries"
    )

    fun defaultUri(): Uri? =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    /**
     * 与系统时钟一致的系统铃声目录：MediaStore 中所有 is_alarm=1 或 is_ringtone=1 的内置音频。
     * 不再只查 TYPE_ALARM（那只有 9 个英文音源），因此能拿到全部 35 个中文命名的系统铃声。
     */
    fun choices(context: Context): List<RingtoneChoice> {
        val found = linkedMapOf<String, RingtoneChoice>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DURATION
        )
        val selection =
            "${MediaStore.Audio.Media.IS_ALARM}=1 OR ${MediaStore.Audio.Media.IS_RINGTONE}=1"

        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.INTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                null
            )?.use { cursor ->
                val idIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val displayIndex = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleIndex = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val durationIndex = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIndex)
                    val displayName = if (displayIndex >= 0 && !cursor.isNull(displayIndex)) {
                        cursor.getString(displayIndex)
                    } else null
                    val rawTitle = if (titleIndex >= 0 && !cursor.isNull(titleIndex)) {
                        cursor.getString(titleIndex)
                    } else null
                    val systemKey = soundKeyOf(displayName) ?: soundKeyOf(rawTitle)
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.INTERNAL_CONTENT_URI,
                        id
                    )
                    val fallbackTitle = rawTitle?.takeIf { it.isNotBlank() }
                        ?: displayName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
                        ?: "系统铃声"
                    val title = systemKey?.let { SYSTEM_TITLES[it] } ?: fallbackTitle
                    val durationMs = if (durationIndex >= 0 && !cursor.isNull(durationIndex)) {
                        cursor.getLong(durationIndex).takeIf { it > 0L }
                    } else null
                    val dedupeKey = systemKey ?: uri.toString()
                    if (!found.containsKey(dedupeKey)) {
                        found[dedupeKey] = RingtoneChoice(
                            uri = uri,
                            title = title,
                            durationMs = durationMs,
                            systemKey = systemKey
                        )
                    }
                }
            }
        } catch (t: Throwable) {
            AlarmLog.log(context, "RINGTONE_LIST_FAILED", mapOf("error" to t.message))
        }

        val result = mutableListOf(RingtoneChoice(null, DEFAULT_TITLE))
        for (key in SYSTEM_ORDER) {
            found.remove(key)?.let { result.add(it) }
        }
        // 其他厂商/用户新增的系统音频：保留并追加在系统内置列表之后。
        result.addAll(found.values.sortedBy { it.title })
        Log.d(TAG, "choices=${result.size} system=${result.count { it.uri != null }}")
        return result
    }

    fun selectedUri(context: Context): Uri? {
        val raw = Prefs.load(context).ringtoneUri
        return raw?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) } ?: defaultUri()
    }

    fun sameUri(a: Uri?, b: Uri?): Boolean {
        if (a == null || b == null) return a == null && b == null
        return normalizeUri(a) == normalizeUri(b)
    }

    private fun normalizeUri(uri: Uri): String = uri.toString().substringBefore('?')

    private fun soundKeyOf(value: String?): String? {
        val name = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return name.substringBeforeLast('.').lowercase()
    }

    fun durationLabel(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        if (totalSeconds < 60L) return "${totalSeconds}秒"
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return if (seconds == 0L) "${minutes}分" else "${minutes}分${seconds}秒"
    }

    fun titleFor(context: Context, uri: Uri?): String {
        if (uri == null) return DEFAULT_TITLE
        choices(context).firstOrNull { sameUri(it.uri, uri) }?.let { return it.title }
        return try {
            RingtoneManager.getRingtone(context, uri)?.getTitle(context)?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.takeIf { it.isNotBlank() }
                ?: "已选择铃声"
        } catch (_: Throwable) {
            uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: "已选择铃声"
        }
    }

    fun displayName(context: Context, config: AlarmConfig = Prefs.load(context)): String {
        val uri = config.ringtoneUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
        if (uri != null) {
            choices(context).firstOrNull { sameUri(it.uri, uri) }?.let { return it.title }
        }
        val savedTitle = config.ringtoneTitle?.takeIf { it.isNotBlank() }
        if (savedTitle != null) return savedTitle
        if (uri == null) return DEFAULT_TITLE
        return titleFor(context, uri)
    }
}