package dev.niza.macrorestore.common

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MagicTextTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val epoch = 1_700_000_000_000L // 2023-11-14T22:13:20Z，东八区是 2023-11-15 06:13:20，周三

    @Test
    fun replacesKnownAndKeepsUnknown() {
        val text = "来自 {sms_sender}：{sms_body}，时间 {time}，保留 {unknown}"
        val resolver: (String) -> String? = { name ->
            when (name) {
                "sms_sender" -> "10086"
                "sms_body" -> "余额不足"
                else -> MagicText.builtin(name, epoch, zone)
            }
        }
        assertEquals("来自 10086：余额不足，时间 06:13，保留 {unknown}", MagicText.apply(text, resolver))
    }

    @Test
    fun builtins() {
        assertEquals("2023", MagicText.builtin("year", epoch, zone))
        assertEquals("11", MagicText.builtin("month", epoch, zone))
        assertEquals("15", MagicText.builtin("day", epoch, zone))
        assertEquals("06", MagicText.builtin("hour", epoch, zone))
        assertEquals("13", MagicText.builtin("minute", epoch, zone))
        assertEquals("20", MagicText.builtin("second", epoch, zone))
        assertEquals("3", MagicText.builtin("weekday", epoch, zone))
        assertEquals("周三", MagicText.builtin("weekday_name", epoch, zone))
        assertEquals("2023-11-15", MagicText.builtin("date", epoch, zone))
        assertEquals("06:13", MagicText.builtin("time", epoch, zone))
        assertNull(MagicText.builtin("nope", epoch, zone))
    }

    @Test
    fun textWithoutBracesIsUntouched() {
        assertEquals("plain text", MagicText.apply("plain text") { "x" })
    }
}
