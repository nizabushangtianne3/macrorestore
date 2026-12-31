package dev.niza.macrorestore.triggers

import dev.niza.macrorestore.common.Catalogs
import dev.niza.macrorestore.common.SystemState
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 悬空触发器修复后的匹配：拨打电话（NEW_OUTGOING_CALL 驱动、号码精确、可选拦截）、传感器高于/低于（事件带原始读数）、
 * 日出/日落（事件类型就是自己的 typeId）。背景：静态审计发现这几个触发器的 eventType 主代码里没人派发，设备上永远不会响。
 */
class CallAndSensorMatcherTest {
    private class NoSensors : SystemState {
        override fun now() = 0L
        override fun zone(): ZoneId = ZoneId.of("Asia/Shanghai")
        override fun batteryPercent() = 100
        override fun isCharging() = false
        override fun isScreenOn() = true
        override fun isWifiConnected() = false
        override fun wifiSsid(): String? = null
        override fun isBluetoothEnabled() = false
        override fun isAirplaneMode() = false
        override fun isHeadphonesConnected() = false
        override fun foregroundPackage(): String? = null
        override fun settingValue(id: String): String? = when (id) {
            "light_level" -> "120"
            "proximity" -> "far"
            else -> null
        }
    }

    private val state = NoSensors()
    private fun event(variables: Map<String, String>) = TriggerContextInfo("call_state", variables = variables)

    @Test
    fun dialNumberListensToTheOutgoingCallEventWithExactNumber() {
        val info = Catalogs.trigger("dial_number")!!
        assertEquals(setOf("call_state"), info.eventTypes, "去电由 OutgoingCallReceiver 派发 call_state=outgoing，触发器必须听这个事件")
        val any = Trigger(typeId = "dial_number")
        assertTrue(info.matcher(any, event(mapOf("call_state" to "outgoing", "call_number" to "5551234")), state))
        val exact = Trigger(typeId = "dial_number", config = mapOf("number" to "5551234"))
        assertTrue(info.matcher(exact, event(mapOf("call_state" to "outgoing", "call_number" to "5551234")), state))
        assertFalse(info.matcher(exact, event(mapOf("call_state" to "outgoing", "call_number" to "55512345")), state), "MacroDroid 是精确相等，不是包含")
        assertFalse(info.matcher(exact, event(mapOf("call_state" to "incoming", "call_number" to "5551234")), state), "来电不触发「拨打电话」")
        assertEquals("true", info.fields.first { it.key == "make_call" }.default, "默认正常拨出，不拦截")
        // 「去电」触发器仍然听同一个事件
        val outgoing = Catalogs.trigger("call_outgoing")!!
        assertTrue(outgoing.matcher(Trigger(typeId = "call_outgoing"), event(mapOf("call_state" to "outgoing", "call_number" to "1")), state))
    }

    @Test
    fun sensorThresholdReadsRawValuesFromTheEvent() {
        val info = Catalogs.trigger("sensor_threshold")!!
        val proximityNear = Trigger(typeId = "sensor_threshold", config = mapOf("sensor" to "proximity", "mode" to "below", "value" to "3"))
        assertTrue(info.matcher(proximityNear, TriggerContextInfo("sensor_changed", variables = mapOf("proximity" to "0", "light_level" to "50")), state), "手遮住距离传感器（0 cm < 3）")
        assertFalse(info.matcher(proximityNear, TriggerContextInfo("sensor_changed", variables = mapOf("proximity" to "8", "light_level" to "50")), state))
        val lightAbove = Trigger(typeId = "sensor_threshold", config = mapOf("sensor" to "light_level", "mode" to "above", "value" to "100"))
        assertTrue(info.matcher(lightAbove, TriggerContextInfo("sensor_changed", variables = mapOf("light_level" to "150")), state))
        assertFalse(info.matcher(lightAbove, TriggerContextInfo("sensor_changed", variables = mapOf("light_level" to "80")), state))
        val acceleration = Trigger(typeId = "sensor_threshold", config = mapOf("sensor" to "acceleration", "mode" to "above", "value" to "15"))
        assertTrue(info.matcher(acceleration, TriggerContextInfo("sensor_changed", variables = mapOf("acceleration" to "18.4")), state), "甩动手机")
        // 事件没带值时退回实时状态（环境光 120）
        assertTrue(info.matcher(lightAbove, TriggerContextInfo("sensor_changed"), state))
        // 距离的实时状态只有 near/far，比不了数值阈值，不能误触发
        assertFalse(info.matcher(proximityNear, TriggerContextInfo("sensor_changed"), state))
    }

    @Test
    fun sunriseSunsetListensToItsOwnTypeId() {
        val info = Catalogs.trigger("sunrise_sunset")!!
        assertEquals(setOf("sunrise_sunset"), info.eventTypes, "AlarmReceiver 按触发器类型派发，事件类型不能写成 sun_position（那是白天/夜间约束）")
        assertNull(Catalogs.trigger("sun_position"))
        assertTrue(Catalogs.trigger("boot_completed")!!.eventTypes.contains("boot_completed"))
    }
}
