package dev.niza.macrorestore.common

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScheduleCalcTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun parseHm() {
        assertEquals(8 to 5, ScheduleCalc.parseHm("8:05"))
        assertEquals(23 to 59, ScheduleCalc.parseHm("23:59"))
        assertNull(ScheduleCalc.parseHm("24:00"))
        assertNull(ScheduleCalc.parseHm("08:60"))
        assertNull(ScheduleCalc.parseHm("abc"))
        assertEquals("08:05", ScheduleCalc.formatHm(8, 5))
    }

    @Test
    fun parseDaysAndLabels() {
        assertEquals(setOf(1, 3, 7), ScheduleCalc.parseDays("1,3,7, 9, x"))
        assertEquals(setOf(1, 15, 31), ScheduleCalc.parseDaysOfMonth("1,15,31, 0, 32, x"))
        assertTrue(ScheduleCalc.isActiveDay(6, emptySet()))
        assertFalse(ScheduleCalc.isActiveDay(6, setOf(1, 2)))
        assertEquals("周一、周三", ScheduleCalc.daysLabel("1,3"))
        assertEquals("每天", ScheduleCalc.daysLabel(""))
    }

    @Test
    fun timeWindow() {
        val morning = LocalTime.of(9, 0)
        val night = LocalTime.of(23, 30)
        assertTrue(ScheduleCalc.inWindow(morning, "08:00", "22:00"))
        assertFalse(ScheduleCalc.inWindow(night, "08:00", "22:00"))
        assertFalse(ScheduleCalc.inWindow(LocalTime.of(22, 0), "08:00", "22:00"))
        // 跨午夜
        assertTrue(ScheduleCalc.inWindow(night, "22:00", "06:00"))
        assertTrue(ScheduleCalc.inWindow(LocalTime.of(3, 0), "22:00", "06:00"))
        assertFalse(ScheduleCalc.inWindow(morning, "22:00", "06:00"))
        assertFalse(ScheduleCalc.inWindow(morning, "bad", "22:00"))
    }

    @Test
    fun nextOccurrence() {
        val wednesday = LocalDateTime.of(2026, 12, 30, 10, 0).atZone(zone) // 周三
        // 今天晚些时候
        assertEquals(LocalDateTime.of(2026, 12, 30, 20, 0), ScheduleCalc.next(20 to 0, emptySet(), wednesday).toLocalDateTime())
        // 已过时刻 → 明天
        assertEquals(LocalDateTime.of(2026, 12, 31, 8, 0), ScheduleCalc.next(8 to 0, emptySet(), wednesday).toLocalDateTime())
        // 只选周一 → 跳到下周一
        assertEquals(LocalDateTime.of(2027, 1, 4, 8, 0), ScheduleCalc.next(8 to 0, setOf(1), wednesday).toLocalDateTime())
        // 恰好等于当前时刻不算，推到下一次
        assertEquals(LocalDateTime.of(2027, 1, 6, 10, 0), ScheduleCalc.next(10 to 0, setOf(3), wednesday).toLocalDateTime())
    }

    @Test
    fun periods() {
        assertEquals(15_000L, ScheduleCalc.periodMillis(5, "seconds"))
        assertEquals(60_000L, ScheduleCalc.periodMillis(1, "minutes"))
        assertEquals(7_200_000L, ScheduleCalc.periodMillis(2, "hours"))
        assertEquals(86_400_000L, ScheduleCalc.periodMillis(1, "days"))
        assertEquals(60_000L, ScheduleCalc.periodMillis(0, "minutes"))
        assertEquals(5_000L, ScheduleCalc.waitMillis(5, "seconds"))
        assertEquals(120_000L, ScheduleCalc.waitMillis(2, "minutes"))
        assertEquals(0L, ScheduleCalc.waitMillis(-3, "seconds"))
    }

    @Test
    fun sunriseSunsetForBeijing() {
        val zone = java.time.ZoneId.of("Asia/Shanghai")
        val summer = ScheduleCalc.sunTimes(39.9, 116.4, java.time.LocalDate.of(2026, 6, 21), zone)!!
        val winter = ScheduleCalc.sunTimes(39.9, 116.4, java.time.LocalDate.of(2026, 12, 21), zone)!!
        // 北京夏至约 04:46 / 19:46，冬至约 07:32 / 16:53；允许 ±15 分钟
        assertNearMinutes(4 * 60 + 46, summer.first, 15)
        assertNearMinutes(19 * 60 + 46, summer.second, 15)
        assertNearMinutes(7 * 60 + 32, winter.first, 15)
        assertNearMinutes(16 * 60 + 53, winter.second, 15)
        assertTrue(ScheduleCalc.isDaytime(39.9, 116.4, java.time.LocalDateTime.of(2026, 6, 21, 12, 0).atZone(zone)))
        assertTrue(!ScheduleCalc.isDaytime(39.9, 116.4, java.time.LocalDateTime.of(2026, 6, 21, 23, 0).atZone(zone)))
    }

    @Test
    fun nextSunAndNextDayOfMonthAreStrictlyFuture() {
        val zone = java.time.ZoneId.of("Asia/Shanghai")
        val now = java.time.LocalDateTime.of(2026, 12, 31, 10, 0).atZone(zone)
        val next = ScheduleCalc.nextSun(39.9, 116.4, sunrise = true, offsetMinutes = 30, now = now)!!
        assertTrue(next.isAfter(now))
        assertTrue(next.hour in 7..9)
        assertEquals(java.time.LocalDateTime.of(2027, 1, 1, 9, 0), ScheduleCalc.nextDayOfMonth(setOf(1), 9 to 0, now)!!.toLocalDateTime())
        assertEquals(java.time.LocalDateTime.of(2027, 1, 15, 9, 0), ScheduleCalc.nextDayOfMonth(setOf(15), 9 to 0, now)!!.toLocalDateTime())
    }

    private fun assertNearMinutes(expectedMinuteOfDay: Int, time: java.time.ZonedDateTime, toleranceMinutes: Int) {
        val actual = time.hour * 60 + time.minute
        assertTrue(kotlin.math.abs(actual - expectedMinuteOfDay) <= toleranceMinutes, "期望 $expectedMinuteOfDay 分左右，实际 ${time.hour}:${time.minute}")
    }
}
