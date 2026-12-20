package com.beike.truesolaralarm

import android.content.Context

data class AlarmConfig(
    val enabled: Boolean = true,
    val longitude: Double = 114.28,
    val latitude: Double = 23.17,
    val volume: Float = 0.85f,
    val vibrate: Boolean = true,
    val ringMinutes: Int = 0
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
        const val ROOT_GRANTED = "root_granted"
        const val ROOT_REQUESTED = "root_requested"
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
            ringMinutes = sp.getInt(Key.RING_MINUTES, 0)
        )
    }

    fun save(context: Context, config: AlarmConfig) {
        get(context).edit()
            .putBoolean(Key.ENABLED, config.enabled)
            .putLong(Key.LONGITUDE, java.lang.Double.doubleToRawLongBits(config.longitude))
            .putLong(Key.LATITUDE, java.lang.Double.doubleToRawLongBits(config.latitude))
            .putFloat(Key.VOLUME, config.volume)
            .putBoolean(Key.VIBRATE, config.vibrate)
            .putInt(Key.RING_MINUTES, config.ringMinutes)
            .apply()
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
}
