package dev.niza.macrorestore.triggers

import dev.niza.macrorestore.common.Catalogs
import dev.niza.macrorestore.common.SystemState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** WiFi 连接/断开触发器：事件带了 wifi_connected 就以事件为准，别被还没刷新的实时状态带偏。 */
class WifiTriggerMatcherTest {
    private class StaleState : SystemState {
        override fun now() = 0L
        override fun batteryPercent() = 100
        override fun isCharging() = true
        override fun isScreenOn() = true
        override fun isWifiConnected() = true
        override fun wifiSsid(): String? = "Stale"
        override fun isBluetoothEnabled() = false
        override fun isAirplaneMode() = false
        override fun isHeadphonesConnected() = false
        override fun foregroundPackage(): String? = null
    }

    @Test
    fun eventVariableWinsOverLiveState() {
        val state = StaleState()
        val trigger = Trigger(typeId = "wifi_disconnected")
        val disconnected = Catalogs.trigger("wifi_disconnected")!!
        val connected = Catalogs.trigger("wifi_connected")!!
        assertTrue(disconnected.matcher(trigger, TriggerContextInfo("wifi_state", variables = mapOf("wifi_connected" to "false")), state))
        assertFalse(disconnected.matcher(trigger, TriggerContextInfo("wifi_state", variables = mapOf("wifi_connected" to "true")), state))
        // 没带变量时退回实时状态
        assertFalse(disconnected.matcher(trigger, TriggerContextInfo("wifi_state"), state))
        assertFalse(connected.matcher(trigger, TriggerContextInfo("wifi_state", variables = mapOf("wifi_connected" to "false")), state))
    }
}
