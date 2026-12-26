package com.beike.truesolaralarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime

class SolarTimeCalculatorTest {

    @Test
    fun boluo_2026_12_20_target_is_23_20_31() {
        val schedule = SolarTimeCalculator.calculateForDate(
            date = LocalDate.of(2026, 12, 20),
            longitude = 114.28,
            latitude = 23.17
        )

        assertEquals(-22.88, schedule.longitudeCorrectionMin, 0.0001)
        assertEquals(2.349, schedule.eotMin, 0.03)

        val expected = ZonedDateTime.of(
            LocalDateTime.of(2026, 12, 20, 23, 20, 31, 852_000_000),
            SolarTimeCalculator.ZONE
        )
        val deltaMs = kotlin.math.abs(
            expected.toInstant().toEpochMilli() - schedule.triggerAtMillis
        )
        assertTrue("触发时间偏差 ${deltaMs}ms 超过 2000ms", deltaMs <= 2_000L)
    }

    @Test
    fun rolls_to_next_day_after_today_passed() {
        val now = ZonedDateTime.of(
            2026, 12, 20, 23, 59, 0, 0,
            SolarTimeCalculator.ZONE
        )
        val next = SolarTimeCalculator.nextSchedule(now, 114.28, 23.17)
        assertEquals(LocalDate.of(2026, 12, 21), next.date)
        assertTrue(next.triggerAtMillis > now.toInstant().toEpochMilli())
    }

    @Test
    fun uses_beijing_zone_even_if_system_zone_differs() {
        val schedule = SolarTimeCalculator.calculateForDate(
            LocalDate.of(2026, 12, 20),
            114.28
        )
        assertEquals(SolarTimeCalculator.ZONE, schedule.beijingDateTime.zone)
    }

    @Test
    fun daily_change_on_dec_26_reports_29_seconds_later() {
        val text = SolarTimeCalculator.dailyChangeText(
            date = LocalDate.of(2026, 12, 26),
            longitude = 114.12025,
            latitude = 23.14237
        )
        assertEquals("明天比今天晚 29 秒", text)
    }

    @Test
    fun daily_change_in_february_reports_earlier() {
        val text = SolarTimeCalculator.dailyChangeText(
            date = LocalDate.of(2027, 2, 12),
            longitude = 114.12025,
            latitude = 23.14237
        )
        assertEquals("明天比今天早 1 秒", text)
    }

    @Test
    fun daily_change_less_than_half_second_reports_flat() {
        val text = SolarTimeCalculator.dailyChangeText(
            date = LocalDate.of(2027, 2, 11),
            longitude = 114.12025,
            latitude = 23.14237
        )
        assertEquals("明天与今天持平", text)
    }
}
