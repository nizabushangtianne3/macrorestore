package dev.niza.macrorestore.common

import java.time.Instant
import java.time.ZoneId

/**
 * MagicText：把文本里的 {名字} 换成变量值。不认识的名字原样保留，这样网址、JSON 里的花括号不会被吃掉。
 * 内置变量只有时间类；设备类数据（电量、SSID……）由触发器在事件里带进来。
 */
object MagicText {
    private val pattern = Regex("""\{([A-Za-z0-9_]+)\}""")
    private val weekdayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun apply(text: String, resolver: (String) -> String?): String {
        if (!text.contains('{')) return text
        return pattern.replace(text) { match -> resolver(match.groupValues[1]) ?: match.value }
    }

    fun builtin(name: String, epochMs: Long, zone: ZoneId): String? {
        val time = Instant.ofEpochMilli(epochMs).atZone(zone)
        return when (name) {
            "year" -> time.year.toString()
            "month" -> pad2(time.monthValue)
            "day" -> pad2(time.dayOfMonth)
            "hour" -> pad2(time.hour)
            "minute" -> pad2(time.minute)
            "second" -> pad2(time.second)
            "weekday" -> time.dayOfWeek.value.toString()
            "weekday_name" -> weekdayNames[time.dayOfWeek.value - 1]
            "date" -> "${time.year}-${pad2(time.monthValue)}-${pad2(time.dayOfMonth)}"
            "time" -> "${pad2(time.hour)}:${pad2(time.minute)}"
            else -> null
        }
    }

    private fun pad2(value: Int): String = value.toString().padStart(2, '0')
}
