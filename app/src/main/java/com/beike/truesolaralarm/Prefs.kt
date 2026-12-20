package com.beike.truesolaralarm

import android.content.Context

data class AlarmConfig(
    val enabled: Boolean = true,
    val longitude: Double = 114.28,
    val latitude: Double = 23.17,
    val volume: Float = 0.85f,
    val vibrate: Boolean = true,
    val ringMinutes: Int = 0,
    val ringtoneUri: String? = null,
    val ringtoneTitle: String? = null
)

object Prefs {
    private const val NAME = "true_solar_alarm_prefs"

    private object Key {
        const val ENABLED = "enabled"
        const val LONGITUDE = "longitude"
        const val LATITUDE = "latitude"
        const val VOLUME = "volume"
        const val VIBRATE = "vibrate"
        const val RING_MINUTES = "ring_minutes"
        const val RINGTONE_URI = "ringtone_uri"
        const val RINGTONE_TITLE = "ringtone_title"
        const val ROOT_GRANTED = "root_granted"
        const val ROOT_REQUESTED = "root_requested"
        const val LAST_GRANT_VERSION = "last_grant_version"
        const val COMPASS_LAT = "compass_lat"
        const val COMPASS_LON = "compass_lon"
        const val COMPASS_ACC = "compass_acc"
        const val COMPASS_TIME = "compass_time"
    }

    data class CompassFix(
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Float,
        val timeMillis: Long
    )

    fun saveCompassFix(context: Context, fix: CompassFix) {
        get(context).edit()
            .putLong(Key.COMPASS_LAT, java.lang.Double.doubleToRawLongBits(fix.latitude))
            .putLong(Key.COMPASS_LON, java.lang.Double.doubleToRawLongBits(fix.longitude))
            .putFloat(Key.COMPASS_ACC, fix.accuracyMeters)
            .putLong(Key.COMPASS_TIME, fix.timeMillis)
            .apply()
    }

    fun loadCompassFix(context: Context): CompassFix? {
        val sp = get(context)
        if (!sp.contains(Key.COMPASS_TIME)) return null
        val lat = java.lang.Double.longBitsToDouble(
            sp.getLong(Key.COMPASS_LAT, java.lang.Double.doubleToLongBits(Double.NaN))
        )
        val lon = java.lang.Double.longBitsToDouble(
            sp.getLong(Key.COMPASS_LON, java.lang.Double.doubleToLongBits(Double.NaN))
        )
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
            return null
        }
        return CompassFix(
            latitude = lat,
            longitude = lon,
            accuracyMeters = sp.getFloat(Key.COMPASS_ACC, -1f),
            timeMillis = sp.getLong(Key.COMPASS_TIME, 0L)
        )
    }

    fun get(context: Context) =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun load(context: Context): AlarmConfig {
        val sp = get(context)
        return AlarmConfig(
            enabled = sp.getBoolean(Key.ENABLED, true),
            longitude = java.lang.Double.longBitsToDouble(
                sp.getLong(Key.LONGITUDE, java.lang.Double.doubleToLongBits(114.28))
            ),
            latitude = java.lang.Double.longBitsToDouble(
                sp.getLong(Key.LATITUDE, java.lang.Double.doubleToLongBits(23.17))
            ),
            volume = sp.getFloat(Key.VOLUME, 0.85f),
            vibrate = sp.getBoolean(Key.VIBRATE, true),
            ringMinutes = sp.getInt(Key.RING_MINUTES, 0),
            ringtoneUri = sp.getString(Key.RINGTONE_URI, null),
            ringtoneTitle = sp.getString(Key.RINGTONE_TITLE, null)
        )
    }

    fun save(context: Context, config: AlarmConfig) {
        get(context).edit().apply {
            putBoolean(Key.ENABLED, config.enabled)
            putLong(Key.LONGITUDE, java.lang.Double.doubleToRawLongBits(config.longitude))
            putLong(Key.LATITUDE, java.lang.Double.doubleToRawLongBits(config.latitude))
            putFloat(Key.VOLUME, config.volume)
            putBoolean(Key.VIBRATE, config.vibrate)
            putInt(Key.RING_MINUTES, config.ringMinutes)
            if (config.ringtoneUri.isNullOrBlank()) remove(Key.RINGTONE_URI) else putString(Key.RINGTONE_URI, config.ringtoneUri)
            if (config.ringtoneTitle.isNullOrBlank()) remove(Key.RINGTONE_TITLE) else putString(Key.RINGTONE_TITLE, config.ringtoneTitle)
        }.apply()
    }

    fun isRootGranted(context: Context): Boolean =
        get(context).getBoolean(Key.ROOT_GRANTED, false)

    fun setRootGranted(context: Context, granted: Boolean) {
        get(context).edit().putBoolean(Key.ROOT_GRANTED, granted).apply()
    }

    fun wasRootRequested(context: Context): Boolean =
        get(context).getBoolean(Key.ROOT_REQUESTED, false)

    fun setRootRequested(context: Context, requested: Boolean) {
        get(context).edit().putBoolean(Key.ROOT_REQUESTED, requested).apply()
    }

    fun lastGrantVersion(context: Context): Int =
        get(context).getInt(Key.LAST_GRANT_VERSION, 0)

    fun setLastGrantVersion(context: Context, versionCode: Int) {
        get(context).edit().putInt(Key.LAST_GRANT_VERSION, versionCode).apply()
    }
}
