package com.beike.truesolaralarm

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

data class SolarSchedule(
    val date: LocalDate,
    val targetTrueSolarTime: LocalTime,
    val longitude: Double,
    val latitude: Double,
    val longitudeCorrectionMin: Double,
    val eotMin: Double,
    val beijingDateTime: ZonedDateTime,
    val triggerAtMillis: Long
) {
    fun beijingText(): String =
        SolarTimeCalculator.DISPLAY_FORMAT.format(beijingDateTime)
}

/**
 * 所有计算固定使用北京时间 Asia/Shanghai，不跟随手机系统时区改变。
 *
 * 定义：EoT = 真太阳时 - 平太阳时。
 * 示例：东经 114.28° 的经度修正 = 4 * (114.28 - 120) = -22.88 分钟。
 * 因此：真太阳时 = 北京时间 + 经度修正 + EoT。
 */
object SolarTimeCalculator {
    val ZONE: ZoneId = ZoneId.of("Asia/Shanghai")
    val DISPLAY_FORMAT: java.time.format.DateTimeFormatter =
        java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS z")

    private const val STANDARD_MERIDIAN = 120.0
    private const val TARGET_HOUR = 23
    private const val NANOS_PER_MINUTE = 60L * 1_000_000_000L

    fun longitudeCorrectionMinutes(longitude: Double): Double =
        4.0 * (longitude - STANDARD_MERIDIAN)

    /** NOAA 高精度太阳坐标公式，返回单位为分钟，符号为“真太阳时 - 平太阳时”。 */
    fun equationOfTimeMinutes(instant: Instant): Double {
        val jd = instant.epochSecond / 86400.0 +
            instant.nano / 86_400_000_000_000.0 + 2440587.5
        val t = (jd - 2451545.0) / 36525.0

        val l0 = normalizeDegrees(
            280.46646 + t * (36000.76983 + 0.0003032 * t)
        )
        val m = 357.52911 + t * (35999.05029 - 0.0001537 * t)
        val e = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)

        val mRad = Math.toRadians(m)
        val l0Rad = Math.toRadians(l0)

        val center = (
            sin(mRad) * (1.914602 - t * (0.004817 + 0.000014 * t)) +
                sin(2.0 * mRad) * (0.019993 - 0.000101 * t) +
                sin(3.0 * mRad) * 0.000289
            )

        val omega = 125.04 - 1934.136 * t
        val lambda = l0 + center - 0.00569 -
            0.00478 * sin(Math.toRadians(omega))

        val seconds = 21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))
        val meanObliquity = 23.0 + (26.0 + seconds / 60.0) / 60.0
        val obliquity = meanObliquity +
            0.00256 * cos(Math.toRadians(omega))

        val obliquityRad = Math.toRadians(obliquity)
        val lambdaRad = Math.toRadians(lambda)
        val y = tan(obliquityRad / 2.0).let { it * it }

        val eotRad = (
            y * sin(2.0 * l0Rad) -
                2.0 * e * sin(mRad) +
                4.0 * e * y * sin(mRad) * cos(2.0 * l0Rad) -
                0.5 * y * y * sin(4.0 * l0Rad) -
                1.25 * e * e * sin(2.0 * mRad)
            )

        // 弧度转角度后，1 度对应 4 分钟。
        return 4.0 * Math.toDegrees(eotRad)
    }

    fun calculateForDate(
        date: LocalDate,
        longitude: Double,
        latitude: Double = 23.17,
        target: LocalTime = LocalTime.of(TARGET_HOUR, 0)
    ): SolarSchedule {
        val base = date.atTime(target).atZone(ZONE)
        val longitudeCorrection = longitudeCorrectionMinutes(longitude)

        // EoT 随触发时刻缓慢变化，迭代 4 次足够收敛到微秒级。
        var eot = equationOfTimeMinutes(base.toInstant())
        var result = base
        repeat(4) {
            eot = equationOfTimeMinutes(result.toInstant())
            val totalCorrection = longitudeCorrection + eot
            result = base.minus(
                Duration.ofNanos((totalCorrection * NANOS_PER_MINUTE).toLong())
            )
        }

        return SolarSchedule(
            date = date,
            targetTrueSolarTime = target,
            longitude = longitude,
            latitude = latitude,
            longitudeCorrectionMin = longitudeCorrection,
            eotMin = eot,
            beijingDateTime = result,
            triggerAtMillis = result.toInstant().toEpochMilli()
        )
    }

    fun nextSchedule(
        now: ZonedDateTime = ZonedDateTime.now(ZONE),
        longitude: Double = 114.28,
        latitude: Double = 23.17
    ): SolarSchedule {
        var date = now.withZoneSameInstant(ZONE).toLocalDate()
        var schedule = calculateForDate(date, longitude, latitude)

        // 留 2 秒余量：如果今天的点已过或马上到，直接排明天，避免旧闹钟立即补触发。
        if (!schedule.beijingDateTime.toInstant()
                .isAfter(now.toInstant().plusSeconds(2))
        ) {
            date = date.plusDays(1)
            schedule = calculateForDate(date, longitude, latitude)
        }
        return schedule
    }

    /** 按日历上的今天与明天比较 23:00 真太阳时对应的北京时间，返回四舍五入到秒的变化文案。 */
    fun dailyChangeText(
        date: LocalDate = LocalDate.now(ZONE),
        longitude: Double,
        latitude: Double = 23.17
    ): String {
        val today = calculateForDate(date, longitude, latitude)
        val tomorrow = calculateForDate(date.plusDays(1), longitude, latitude)
        val deltaSeconds = (
            (tomorrow.triggerAtMillis - today.triggerAtMillis - 86_400_000L) / 1000.0
            ).roundToInt()
        return when {
            deltaSeconds > 0 -> "明天比今天晚 $deltaSeconds 秒"
            deltaSeconds < 0 -> "明天比今天早 ${-deltaSeconds} 秒"
            else -> "明天与今天持平"
        }
    }

    private fun normalizeDegrees(value: Double): Double {
        var result = value % 360.0
        if (result < 0) result += 360.0
        return result
    }
}
