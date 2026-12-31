package dev.niza.macrorestore.service

import dev.niza.macrorestore.action.Action
import dev.niza.macrorestore.common.SystemState
import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.triggers.Trigger
import dev.niza.macrorestore.triggers.TriggerContextInfo
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Webhook 服务器「等不等 HTTP 应答」的判定：只有匹配本次请求、启用、且带启用「HTTP 应答」动作的宏存在时才等。 */
class WebhookResponderTest {
    private val state = object : SystemState {
        override fun now() = 1_700_000_000_000L
        override fun zone(): ZoneId = ZoneId.of("Asia/Shanghai")
        override fun batteryPercent() = 100
        override fun isCharging() = false
        override fun isScreenOn() = true
        override fun isWifiConnected() = true
        override fun wifiSsid(): String? = null
        override fun isBluetoothEnabled() = false
        override fun isAirplaneMode() = false
        override fun isHeadphonesConnected() = false
        override fun foregroundPackage(): String? = null
    }

    private fun webhookMacro(id: String, enabled: Boolean = true, path: String = "", response: Action? = Action(typeId = "http_server_response")) =
        Macro(id = id, enabled = enabled, triggers = listOf(Trigger(typeId = "webhook_received", config = if (path.isEmpty()) emptyMap() else mapOf("path" to path))), actions = listOfNotNull(response ?: Action(typeId = "toast")))

    private val event = TriggerContextInfo("webhook_received", variables = mapOf("webhook_path" to "/echo", "webhook_method" to "GET"))

    @Test
    fun waitsOnlyWhenAMatchingEnabledMacroCarriesAResponseAction() {
        assertTrue(WebhookResponder.awaited(listOf(webhookMacro("a")), event, state), "带应答动作的 webhook 宏存在时要等")
        assertFalse(WebhookResponder.awaited(listOf(webhookMacro("b", response = null)), event, state), "没有应答动作就不该等")
        assertFalse(WebhookResponder.awaited(listOf(webhookMacro("c", enabled = false)), event, state), "禁用的宏不算")
        assertFalse(WebhookResponder.awaited(listOf(webhookMacro("d", path = "/api/other")), event, state), "路径不匹配本次请求的宏不算")
        assertFalse(WebhookResponder.awaited(listOf(webhookMacro("e", response = Action(typeId = "http_server_response", enabled = false))), event, state), "应答动作被禁用不算")
        assertFalse(WebhookResponder.awaited(emptyList(), event, state), "没有宏时不等（模拟器实测：原来空等 15 秒把 http_request 拖到超时）")
        assertTrue(WebhookResponder.awaited(listOf(webhookMacro("f", response = null), webhookMacro("g")), event, state), "只要有一个会应答就等")
    }
}
