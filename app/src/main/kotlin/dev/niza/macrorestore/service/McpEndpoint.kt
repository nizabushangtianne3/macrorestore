package dev.niza.macrorestore.service

import dev.niza.macrorestore.macro.Macro
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * MCP（Model Context Protocol）端点，Streamable HTTP 传输的无状态实现：`POST /mcp` 收一条 JSON-RPC 2.0，
 * 支持 initialize / ping / tools/list / tools/call；notifications 类通知不回正文。工具 = 宏里带「AI 工具 (MCP)」触发器的宏。
 * MacroDroid 的同类触发器经它自家的云端桥接（Firestore + callbackId），第三方用不上，这里改为本机直连。
 */
object McpEndpoint {
    class Tool(val name: String, val description: String, val inputSchema: JsonObject)

    const val PROTOCOL = "2025-06-18"
    private val KNOWN_PROTOCOLS = setOf("2024-11-05", "2025-03-26", "2025-06-18")
    private val json = Json { encodeDefaults = false }

    /** 每个启用的「AI 工具 (MCP)」触发器一个工具；tool_name 为空的忽略。 */
    fun toolsOf(macros: List<Macro>): List<Tool> =
        macros.filter { it.enabled }.flatMap { macro ->
            macro.triggers.filter { it.enabled && it.typeId == "mcp_tool" }.mapNotNull { trigger ->
                trigger.config["tool_name"]?.trim()?.takeIf { it.isNotEmpty() }?.let { name ->
                    Tool(name, trigger.config["description"].orEmpty(), parseSchema(trigger.config["parameters"]))
                }
            }
        }

    fun parseSchema(text: String?): JsonObject =
        runCatching { Json.parseToJsonElement(text.orEmpty()).jsonObject }.getOrNull()
            ?: buildJsonObject {
                put("type", JsonPrimitive("object"))
                put("properties", buildJsonObject { })
            }

    fun toolListJson(tools: List<Tool>): JsonObject = buildJsonObject {
        put(
            "tools",
            JsonArray(
                tools.map { tool ->
                    buildJsonObject {
                        put("name", tool.name)
                        put("description", tool.description)
                        put("inputSchema", tool.inputSchema)
                    }
                },
            ),
        )
    }

    /** 一条请求 → JSON-RPC 响应对象；通知（无 id）返回 null。[callTool] 返回工具结果文本，null 表示宏没给应答。 */
    suspend fun handle(request: JsonObject, tools: List<Tool>, callTool: suspend (String, JsonObject) -> String?): JsonObject? {
        val id: kotlinx.serialization.json.JsonElement? = request["id"]
        val method = request["method"]?.jsonPrimitive?.contentOrNull ?: return error(id, -32600, "Invalid Request")
        if (id == null) return null
        return when (method) {
            "initialize" -> {
                val requested = request["params"]?.jsonObject?.get("protocolVersion")?.jsonPrimitive?.contentOrNull
                result(
                    id,
                    buildJsonObject {
                        put("protocolVersion", if (requested in KNOWN_PROTOCOLS) requested!! else PROTOCOL)
                        put("capabilities", buildJsonObject { put("tools", buildJsonObject { put("listChanged", false) }) })
                        put("serverInfo", buildJsonObject { put("name", "MacroRestore"); put("version", "0.1.0") })
                    },
                )
            }
            "ping" -> result(id, buildJsonObject { })
            "tools/list" -> result(id, toolListJson(tools))
            "tools/call" -> {
                val params = request["params"]?.jsonObject
                val name = params?.get("name")?.jsonPrimitive?.contentOrNull
                if (tools.none { it.name == name }) {
                    error(id, -32602, "Unknown tool: $name")
                } else {
                    val arguments = params?.get("arguments")?.jsonObject ?: buildJsonObject { }
                    val text = callTool(name!!, arguments) ?: "（宏已启动，但没有通过「HTTP 应答」返回内容）"
                    result(
                        id,
                        buildJsonObject {
                            put("content", buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", text) }) })
                            put("isError", false)
                        },
                    )
                }
            }
            else -> error(id, -32601, "Method not found: $method")
        }
    }

    fun result(id: kotlinx.serialization.json.JsonElement?, value: JsonObject): JsonObject = buildJsonObject {
        put("jsonrpc", "2.0")
        if (id != null) put("id", id)
        put("result", value)
    }

    fun error(id: kotlinx.serialization.json.JsonElement?, code: Int, message: String): JsonObject = buildJsonObject {
        put("jsonrpc", "2.0")
        if (id != null) put("id", id) else put("id", JsonPrimitive(null as String?))
        put("error", buildJsonObject { put("code", code); put("message", message) })
    }

    fun encode(value: JsonObject): String = json.encodeToString(JsonObject.serializer(), value)
}
