package dev.niza.macrorestore.action

import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.macro.ExecutionContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

/** 网络类动作：HTTP 请求（结果正文、状态码、错误分别写入 变量、变量_code、变量_error）与 UDP 命令。 */
class NetworkActions(private val ctx: ActionContext) : ActionHandler {
    private class HttpResult(val code: Int, val body: String, val error: String?)

    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "http_request" -> http(action, exec)
            "udp_command" -> udp(action, exec)
            else -> null
        }

    private suspend fun http(action: Action, exec: ExecutionContext): ActionOutcome {
        val url = exec.magic(action.string("url")).trim()
        if (url.isBlank()) return ActionOutcome.failure("URL 为空")
        val method = action.string("method", "GET").uppercase()
        val headers = exec.magic(action.string("headers"))
        val body = exec.magic(action.string("body"))
        val contentType = action.string("content_type", "application/json")
        val timeoutMs = action.int("timeout", 15).coerceIn(1, 600) * 1000
        val variable = action.string("variable")
        val scope = action.string("scope", "local")

        val result = withContext(Dispatchers.IO) { perform(method, url, headers, body, contentType, timeoutMs) }
        exec.setVariable(scope, variable, result.body)
        exec.setVariable(scope, "${variable}_code", result.code.toString())
        exec.setVariable(scope, "${variable}_error", result.error.orEmpty())
        return when {
            result.error != null -> ActionOutcome.failure("请求失败：${result.error}")
            result.code >= 400 -> ActionOutcome(false, "HTTP ${result.code}")
            else -> ActionOutcome(true, "HTTP ${result.code}，${result.body.length} 字符")
        }
    }

    private fun perform(method: String, url: String, headers: String, body: String, contentType: String, timeoutMs: Int): HttpResult {
        var connection: HttpURLConnection? = null
        return try {
            val hasBody = method == "POST" || method == "PUT"
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                headers.lines().forEach { line ->
                    val separator = line.indexOf(':')
                    if (separator > 0) setRequestProperty(line.substring(0, separator).trim(), line.substring(separator + 1).trim())
                }
                if (hasBody) {
                    doOutput = true
                    if (contentType.isNotBlank()) setRequestProperty("Content-Type", contentType)
                }
            }
            if (hasBody) connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            HttpResult(code, text, null)
        } catch (e: Exception) {
            HttpResult(-1, "", e.message ?: e::class.java.simpleName)
        } finally {
            connection?.disconnect()
        }
    }

    private suspend fun udp(action: Action, exec: ExecutionContext): ActionOutcome {
        val host = exec.magic(action.string("host")).trim()
        if (host.isBlank()) return ActionOutcome.failure("主机为空")
        val port = action.int("port", 8089).coerceIn(1, 65535)
        val message = exec.magic(action.string("message")).toByteArray(Charsets.UTF_8)
        return withContext(Dispatchers.IO) {
            try {
                DatagramSocket().use { socket ->
                    socket.send(DatagramPacket(message, message.size, InetAddress.getByName(host), port))
                }
                ActionOutcome(true, "已发送到 $host:$port")
            } catch (e: Exception) {
                ActionOutcome.failure("发送失败：${e.message}")
            }
        }
    }
}
