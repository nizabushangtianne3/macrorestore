package dev.niza.macrorestore.service

import android.content.Context
import dev.niza.macrorestore.AppGraph
import dev.niza.macrorestore.triggers.TriggerContextInfo
import java.io.BufferedReader
import java.io.InputStreamReader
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
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val method = parts[0]
            val target = parts[1]
            val headers = HashMap<String, String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) break
                val separator = line.indexOf(':')
                if (separator > 0) headers[line.substring(0, separator).trim().lowercase()] = line.substring(separator + 1).trim()
            }
            val length = headers["content-length"]?.toIntOrNull() ?: 0
            val body = if (length > 0) {
                val buffer = CharArray(length)
                var read = 0
                while (read < length) {
                    val count = reader.read(buffer, read, length - read)
                    if (count <= 0) break
                    read += count
                }
                String(buffer, 0, read)
            } else {
                ""
            }
            val id = nextId.incrementAndGet()
            val slot = Pending()
            pending[id] = slot
            val path = target.substringBefore('?')
            val query = target.substringAfter('?', "")
            AppGraph.graph(context).dispatch(
                TriggerContextInfo(
                    "webhook_received",
                    variables = mapOf(
                        "webhook_id" to id.toString(), "webhook_path" to path, "webhook_method" to method,
                        "webhook_body" to body, "webhook_query" to query, "webhook_secret" to (headers["x-secret"] ?: query.split('&').firstOrNull { it.startsWith("secret=") }?.removePrefix("secret").orEmpty()),
                    ),
                ),
            )
            synchronized(slot.lock) {
                val deadline = System.currentTimeMillis() + 15_000
                while (!slot.done && System.currentTimeMillis() < deadline) slot.lock.wait(500)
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
            // 客户端断开或畸形请求：忽略
        } finally {
            runCatching { client.close() }
        }
    }

    private fun reason(status: Int) = when (status) {
        200 -> "OK"
        201 -> "Created"
        204 -> "No Content"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        404 -> "Not Found"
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
