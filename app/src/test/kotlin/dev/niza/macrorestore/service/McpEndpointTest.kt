package dev.niza.macrorestore.service

import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.triggers.Trigger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** MCP 端点的 JSON-RPC 行为：工具来自带 mcp_tool 触发器的宏；initialize/ping/tools/list/tools/call；通知不回。 */
class McpEndpointTest {
    private val macros = listOf(
        Macro(id = "a", enabled = true, triggers = listOf(Trigger(typeId = "mcp_tool", config = mapOf("tool_name" to "ping_device", "description" to "让手机回应", "parameters" to "{\"type\":\"object\",\"properties\":{\"text\":{\"type\":\"string\"}}}")))),
        Macro(id = "b", enabled = false, triggers = listOf(Trigger(typeId = "mcp_tool", config = mapOf("tool_name" to "disabled_tool")))),
    )

    private fun call(request: String, result: String? = "pong") = kotlinx.coroutines.runBlocking { McpEndpoint.handle(Json.parseToJsonElement(request).jsonObject, McpEndpoint.toolsOf(macros)) { _, _ -> result } }

    @Test
    fun toolsComeOnlyFromEnabledMacros() {
        val tools = McpEndpoint.toolsOf(macros)
        assertEquals(listOf("ping_device"), tools.map { it.name })
        assertEquals("string", tools.single().inputSchema["properties"]!!.jsonObject["text"]!!.jsonObject["type"]!!.jsonPrimitive.content)
    }

    @Test
    fun initializeEchoesKnownProtocolAndRejectsUnknown() {
        val known = call("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26"}}""")!!
        assertEquals("2025-03-26", known["result"]!!.jsonObject["protocolVersion"]!!.jsonPrimitive.content)
        val unknown = call("""{"jsonrpc":"2.0","id":2,"method":"initialize","params":{"protocolVersion":"1999-01-01"}}""")!!
        assertEquals(McpEndpoint.PROTOCOL, unknown["result"]!!.jsonObject["protocolVersion"]!!.jsonPrimitive.content)
    }

    @Test
    fun toolsListAndCall() {
        val list = call("""{"jsonrpc":"2.0","id":3,"method":"tools/list"}""")!!
        assertEquals("ping_device", list["result"]!!.jsonObject["tools"]!!.jsonArray.single().jsonObject["name"]!!.jsonPrimitive.content)
        val called = call("""{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"ping_device","arguments":{"text":"hi"}}}""")!!
        assertEquals("pong", called["result"]!!.jsonObject["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content)
    }

    @Test
    fun unknownToolAndUnknownMethodAreErrors() {
        val unknownTool = call("""{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"nope"}}""")!!
        assertEquals(-32602, unknownTool["error"]!!.jsonObject["code"]!!.jsonPrimitive.content.toInt())
        val unknownMethod = call("""{"jsonrpc":"2.0","id":6,"method":"resources/list"}""")!!
        assertEquals(-32601, unknownMethod["error"]!!.jsonObject["code"]!!.jsonPrimitive.content.toInt())
    }

    @Test
    fun notificationsHaveNoReplyAndMissingResponseIsExplained() {
        assertNull(call("""{"jsonrpc":"2.0","method":"notifications/initialized"}"""))
        val noReply = call("""{"jsonrpc":"2.0","id":7,"method":"tools/call","params":{"name":"ping_device"}}""", result = null)!!
        assertEquals(true, noReply["result"]!!.jsonObject["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content.contains("没有通过"))
    }
}
