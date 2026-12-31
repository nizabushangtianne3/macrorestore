package dev.niza.macrorestore.service

import android.content.Context
import dev.niza.macrorestore.AppGraph
import dev.niza.macrorestore.common.Catalogs
import dev.niza.macrorestore.common.SystemState
import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.triggers.TriggerContextInfo
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * 本机 Webhook 服务器（MacroDroid 的 webhook 触发器 / 双向 HTTP）：线程池逐个处理请求，
 * 派发 webhook_received 事件（path/method/body/headers），同步等待宏里「HTTP 应答」动作写入响应（默认 15 秒，超时回 200 空）。
 */
class WebhookServer(private val context: Context) {
    private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
    private class Pending {
        val lock = Object()
        var status = 200
        var contentType = "application/json"
        var body = "{}"
        var done = false
    }

    private val pending = ConcurrentHashMap<Int, Pending>()
    private val nextId = AtomicInteger()
    @Volatile
    private var running = false

    fun start(port: Int): Boolean {
        if (running) return true
        return try {
            val socket = ServerSocket(port)
            server = socket
            running = true
            pool.execute { acceptLoop(socket) }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun stop() {
        running = false
        runCatching { server?.close() }
        pool.shutdownNow()
    }

    fun isRunning() = running

    /** 「HTTP 应答」动作调用：status 是 Int、contentType 是 String、body 是 String。 */
    fun respond(requestId: Int, status: Int, contentType: String, body: String) {
        pending[requestId]?.let { p ->
            synchronized(p.lock) {
                p.status = status
                p.contentType = contentType
                p.body = body
                p.done = true
                p.lock.notifyAll()
            }
        }
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (running) {
            val client = runCatching { socket.accept() }.getOrNull() ?: break
            pool.execute { handle(client) }
        }
    }

    private fun handle(client: Socket) {
        try {
            client.soTimeout = 15_000
            // 按字节读请求：Content-Length 是字节数，用字符流按长度读会在中文等多字节正文上读不够、卡到超时（模拟器实测）。
            val input = BufferedInputStream(client.getInputStream())
            val header = ByteArrayOutputStream()
            var tail = 0L
            while (true) {
                val byte = input.read()
                if (byte < 0) return
                header.write(byte)
                tail = ((tail shl 8) or byte.toLong()) and 0xFFFFFFFFL
                if (tail == 0x0D0A0D0AL) break
            }
            val lines = header.toString("UTF-8").split("\r\n")
            val requestLine = lines.firstOrNull() ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val method = parts[0]
            val target = parts[1]
            val headers = HashMap<String, String>()
            for (index in 1 until lines.size) {
                val line = lines[index]
                if (line.isBlank()) continue
                val separator = line.indexOf(':')
                if (separator > 0) headers[line.substring(0, separator).trim().lowercase()] = line.substring(separator + 1).trim()
            }
            val length = headers["content-length"]?.toIntOrNull() ?: 0
            val bodyBytes = ByteArray(length.coerceAtLeast(0))
            var read = 0
            while (read < bodyBytes.size) {
                val count = input.read(bodyBytes, read, bodyBytes.size - read)
                if (count <= 0) break
                read += count
            }
            val body = String(bodyBytes, 0, read, Charsets.UTF_8)
            val id = nextId.incrementAndGet()
            val slot = Pending()
            pending[id] = slot
            val path = target.substringBefore('?')
            val query = target.substringAfter('?', "")
            if (path == "/mcp") {
                handleMcp(method, body, client)
                return
            }
            val graph = AppGraph.graph(context)
            val event = TriggerContextInfo(
                "webhook_received",
                variables = mapOf(
                    "webhook_id" to id.toString(), "webhook_path" to path, "webhook_method" to method,
                    "webhook_body" to body, "webhook_query" to query, "webhook_secret" to (headers["x-secret"] ?: query.split('&').firstOrNull { it.startsWith("secret=") }?.removePrefix("secret").orEmpty()),
                ),
            )
            graph.dispatch(event)
            // 没有任何宏会「HTTP 应答」时不等：等满 15 秒只会让调用方（含本应用的 http_request 动作，默认超时也是 15 秒）先超时，
            // 服务器再写响应就是 Broken pipe（模拟器实测 15.3 s 后 -1）。有应答宏时才等。
            if (WebhookResponder.awaited(graph.engine.macros.value, event, graph.state)) {
                synchronized(slot.lock) {
                    val deadline = System.currentTimeMillis() + 15_000
                    while (!slot.done && System.currentTimeMillis() < deadline) slot.lock.wait(500)
                }
            }
            pending.remove(id)
            val status = slot.status
            val contentType = slot.contentType
            val payload = slot.body.toByteArray(Charsets.UTF_8)
            val writer = OutputStreamWriter(client.getOutputStream(), Charsets.UTF_8)
            writer.write("HTTP/1.1 $status ${reason(status)}\r\nContent-Type: $contentType\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n")
            writer.flush()
            client.getOutputStream().write(payload)
            client.getOutputStream().flush()
        } catch (e: Exception) {
            // 客户端断开或畸形请求：忽略，但记一条日志（排查 MCP/Webhook 应答问题用）
            android.util.Log.w("MacroRestore", "HTTP server: ${e::class.java.simpleName}: ${e.message}")
        } finally {
            runCatching { client.close() }
        }
    }

    /** MCP 端点：POST 一条（或一批）JSON-RPC；DELETE 结束会话；其他方法 405。 */
    private fun handleMcp(method: String, body: String, client: Socket) {
        val graph = AppGraph.graph(context)
        val tools = McpEndpoint.toolsOf(graph.engine.macros.value)
        val reply: Pair<Int, String> = when (method) {
            "POST" -> {
                val element = runCatching { Json.parseToJsonElement(body) }.getOrNull()
                runBlocking {
                    when (element) {
                        is JsonObject -> McpEndpoint.handle(element, tools) { name, arguments -> callTool(graph, name, arguments) }
                            ?.let { 200 to McpEndpoint.encode(it) } ?: (202 to "")
                        is JsonArray -> {
                            val responses = element.mapNotNull { item -> (item as? JsonObject)?.let { request -> McpEndpoint.handle(request, tools) { name, arguments -> callTool(graph, name, arguments) } } }
                            200 to JsonArray(responses).toString()
                        }
                        else -> 400 to McpEndpoint.encode(McpEndpoint.error(null, -32700, "Parse error"))
                    }
                }
            }
            "DELETE" -> 200 to "{}"
            else -> 405 to ""
        }
        val payload = reply.second.toByteArray(Charsets.UTF_8)
        val writer = OutputStreamWriter(client.getOutputStream(), Charsets.UTF_8)
        writer.write("HTTP/1.1 ${reply.first} ${reason(reply.first)}\r\nContent-Type: application/json\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n")
        writer.flush()
        client.getOutputStream().write(payload)
        client.getOutputStream().flush()
    }

    /** 运行工具对应的宏并等「HTTP 应答」动作（最多 30 秒）；触发器配置了不等待时直接回 response_text。 */
    private fun callTool(graph: AppGraph, name: String, arguments: JsonObject): String? {
        val trigger = graph.engine.macros.value.filter { it.enabled }.flatMap { it.triggers }
            .firstOrNull { it.enabled && it.typeId == "mcp_tool" && it.config["tool_name"]?.trim() == name }
        val id = nextId.incrementAndGet()
        val slot = Pending()
        pending[id] = slot
        graph.dispatch(
            TriggerContextInfo(
                "mcp_request",
                variables = mapOf("mcp_tool" to name, "mcp_arguments" to arguments.toString(), "mcp_request_id" to id.toString(), "webhook_id" to id.toString()),
            ),
        )
        if (trigger?.config?.get("wait_response") == "false") {
            pending.remove(id)
            return trigger.config["response_text"].orEmpty()
        }
        synchronized(slot.lock) {
            val deadline = System.currentTimeMillis() + 30_000
            while (!slot.done && System.currentTimeMillis() < deadline) slot.lock.wait(500)
        }
        pending.remove(id)
        return if (slot.done) slot.body else null
    }

    private fun reason(status: Int) = when (status) {
        200 -> "OK"
        201 -> "Created"
        202 -> "Accepted"
        204 -> "No Content"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        500 -> "Internal Server Error"
        else -> "OK"
    }

    companion object {
        @Volatile
        var instance: WebhookServer? = null
            private set

        fun start(context: Context, port: Int): Boolean {
            val server = WebhookServer(context.applicationContext)
            instance = server
            return server.start(port)
        }
    }
}

/** 这次 webhook 请求要不要等「HTTP 应答」：只有启用的 webhook 宏匹配本次请求、且带启用的「HTTP 应答」动作时才等。纯函数，便于测试。 */
object WebhookResponder {
    fun awaited(macros: List<Macro>, event: TriggerContextInfo, state: SystemState): Boolean {
        val info = Catalogs.trigger("webhook_received") ?: return false
        return macros.asSequence()
            .filter { it.enabled }
            .flatMap { macro -> macro.triggers.filter { it.enabled && it.typeId == "webhook_received" }.map { macro to it } }
            .any { (macro, trigger) ->
                // 匹配器抛异常时保守地等（与加这个判断之前的行为一致）
                runCatching { info.matcher(trigger, event, state) }.getOrDefault(true) &&
                    macro.actions.any { it.enabled && it.typeId == "http_server_response" }
            }
    }
}
