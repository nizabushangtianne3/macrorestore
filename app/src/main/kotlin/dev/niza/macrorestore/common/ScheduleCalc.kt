package dev.niza.macrorestore.common

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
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

    /** "1,15,31" → {1,15,31}（每月几号，1..31）。与 parseDays（周几 1..7）不同，8 号以后不能被过滤掉。 */
    fun parseDaysOfMonth(text: String): Set<Int> =
        text.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..31 }.toSet()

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

    // ---------- 日出日落（NOAA 简化算法，精度约 ±2 分钟） ----------

    private const val ZENITH_OFFICIAL = 90.833

    /** 当天的日出/日落时刻；极昼极夜返回 null。 */
    fun sunTimes(latitude: Double, longitude: Double, date: LocalDate, zone: ZoneId): Pair<ZonedDateTime, ZonedDateTime>? {
        val lngHour = longitude / 15.0
        /** 算法给出的 UTC 小时数是以「当天 UTC 零点」为基准的；北京的日出在 UTC 口径是前一天，所以下面用前后三天各算一次再按本地日期筛选。 */
        fun utcHoursFor(day: LocalDate, rising: Boolean): Double? {
            val t = day.dayOfYear + ((if (rising) 6 else 18) - lngHour) / 24.0
            val meanAnomaly = 0.9856 * t - 3.289
            var trueLongitude = meanAnomaly + 1.916 * Math.sin(Math.toRadians(meanAnomaly)) + 0.020 * Math.sin(Math.toRadians(2 * meanAnomaly)) + 282.634
            trueLongitude = normalize(trueLongitude, 360.0)
            var rightAscension = Math.toDegrees(Math.atan(0.91764 * Math.tan(Math.toRadians(trueLongitude))))
            rightAscension = normalize(rightAscension, 360.0)
            val lQuadrant = Math.floor(trueLongitude / 90.0) * 90.0
            val raQuadrant = Math.floor(rightAscension / 90.0) * 90.0
            rightAscension = (rightAscension + (lQuadrant - raQuadrant)) / 15.0
            val sinDec = 0.39782 * Math.sin(Math.toRadians(trueLongitude))
            val cosDec = Math.cos(Math.asin(sinDec))
            val cosH = (Math.cos(Math.toRadians(ZENITH_OFFICIAL)) - sinDec * Math.sin(Math.toRadians(latitude))) / (cosDec * Math.cos(Math.toRadians(latitude)))
            if (cosH > 1.0 || cosH < -1.0) return null
            val hour = if (rising) 360.0 - Math.toDegrees(Math.acos(cosH)) else Math.toDegrees(Math.acos(cosH))
            val localMeanTime = hour / 15.0 + rightAscension - 0.06571 * t - 6.622
            return localMeanTime - lngHour
        }
        fun instantOn(day: LocalDate, rising: Boolean): ZonedDateTime? {
            val utcHours = utcHoursFor(day, rising) ?: return null
            return day.atStartOfDay(java.time.ZoneOffset.UTC)
                .plus(java.time.Duration.ofMinutes(Math.round(utcHours * 60.0)))
                .withZoneSameInstant(zone)
        }
        val rise = (-1..1).firstNotNullOfOrNull { offset -> instantOn(date.plusDays(offset.toLong()), true)?.takeIf { it.toLocalDate() == date } }
        val set = (-1..1).firstNotNullOfOrNull { offset -> instantOn(date.plusDays(offset.toLong()), false)?.takeIf { it.toLocalDate() == date } }
        return if (rise != null && set != null) rise to set else null
    }
    fun isDaytime(latitude: Double, longitude: Double, now: ZonedDateTime): Boolean {
        val times = sunTimes(latitude, longitude, now.toLocalDate(), now.zone) ?: return false
        return now.isAfter(times.first) && now.isBefore(times.second)
    }

    /** 下一次日出/日落（严格晚于 now），带分钟偏移。 */
    fun nextSun(latitude: Double, longitude: Double, sunrise: Boolean, offsetMinutes: Int, now: ZonedDateTime): ZonedDateTime? {
        var date = now.toLocalDate()
        repeat(8) {
            val times = sunTimes(latitude, longitude, date, now.zone)
            val candidate = (if (sunrise) times?.first else times?.second)?.plusMinutes(offsetMinutes.toLong())
            if (candidate != null && candidate.isAfter(now)) return candidate
            date = date.plusDays(1)
        }
        return null
    }

    /** 下一次「选中的每月几号 的 HH:mm」，严格晚于 now。 */
    fun nextDayOfMonth(days: Set<Int>, hourMinute: Pair<Int, Int>, now: ZonedDateTime): ZonedDateTime? {
        if (days.isEmpty()) return null
        var date = now.toLocalDate()
        repeat(62) {
            val candidate = date.atTime(hourMinute.first, hourMinute.second).atZone(now.zone)
            if (date.dayOfMonth in days && candidate.isAfter(now)) return candidate
            date = date.plusDays(1)
        }
        return null
    }

    private fun normalize(value: Double, range: Double): Double = when {
        value < 0 -> value + range
        value >= range -> value - range
        else -> value
    }
    /** 两点间地面距离（米，Haversine）。 */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val radius = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2)
        return 2 * radius * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
    }
}
