package dev.niza.macrorestore.common

import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * 时间触发器与时间约束的纯计算：下一次「周几 HH:mm」、周期换算、时间段是否包含当前时刻。
 * 放在 core 里是为了在电脑上单测（跨午夜、跨周、不选星期等），app 的 AlarmScheduler 只负责把算出的时刻交给系统。
 */
object ScheduleCalc {
    val dayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    private val timePattern = Regex("""^(\d{1,2}):(\d{2})$""")

    fun parseHm(text: String): Pair<Int, Int>? {
        val match = timePattern.matchEntire(text.trim()) ?: return null
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour to minute
    }

    fun formatHm(hour: Int, minute: Int): String = "${pad(hour)}:${pad(minute)}"

    /** "1,3,5" → {1,3,5}（周一=1 … 周日=7）；空串表示每天。 */
    fun parseDays(text: String): Set<Int> =
        text.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.toSet()

    fun isActiveDay(day: Int, days: Set<Int>): Boolean = days.isEmpty() || day in days

    fun daysLabel(text: String): String {
        val days = parseDays(text)
        return if (days.isEmpty()) "每天" else days.sorted().joinToString("、") { dayNames[it - 1] }
    }

    fun minutesOfDay(hourMinute: Pair<Int, Int>): Int = hourMinute.first * 60 + hourMinute.second

    /** [start, end)；start > end 表示跨午夜（如 22:00–06:00）。 */
    fun inWindow(now: LocalTime, start: Pair<Int, Int>, end: Pair<Int, Int>): Boolean {
        val current = now.hour * 60 + now.minute
        val from = minutesOfDay(start)
        val to = minutesOfDay(end)
        return if (from <= to) current >= from && current < to else current >= from || current < to
    }

    fun inWindow(now: LocalTime, startText: String, endText: String): Boolean {
        val start = parseHm(startText) ?: return false
        val end = parseHm(endText) ?: return false
        return inWindow(now, start, end)
    }

    /** 严格晚于 [now] 的下一个「选中的星期 的 HH:mm」。 */
    fun next(hourMinute: Pair<Int, Int>, days: Set<Int>, now: ZonedDateTime): ZonedDateTime {
        var candidate = now.withHour(hourMinute.first).withMinute(hourMinute.second).withSecond(0).withNano(0)
        if (!candidate.isAfter(now)) candidate = candidate.plusDays(1)
        var guard = 0
        while (!isActiveDay(candidate.dayOfWeek.value, days) && guard < 8) {
            candidate = candidate.plusDays(1)
            guard++
        }
        return candidate
    }

    /** 周期触发器的周期；最短 15 秒，避免精确闹钟把系统拖垮。 */
    fun periodMillis(every: Int, unit: String): Long {
        val count = every.coerceAtLeast(1)
        val millis = when (unit) {
            "seconds" -> count * 1_000L
            "hours" -> count * 3_600_000L
            "days" -> count * 86_400_000L
            else -> count * 60_000L
        }
        return millis.coerceAtLeast(15_000L)
    }

    /** 等待动作的毫秒数，不限下限。 */
    fun waitMillis(duration: Int, unit: String): Long = when (unit) {
        "minutes" -> duration * 60_000L
        "hours" -> duration * 3_600_000L
        else -> duration * 1_000L
    }.coerceAtLeast(0L)

    private fun pad(value: Int): String = value.toString().padStart(2, '0')
}
