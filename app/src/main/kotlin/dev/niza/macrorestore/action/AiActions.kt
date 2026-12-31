package dev.niza.macrorestore.action

import android.util.Base64
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.macro.ExecutionContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL

/** AI 文本类动作：改写/校对/翻译/总结/描述图片/总结全部宏/自由提问，走任意 OpenAI 兼容的 chat/completions 接口。 */
class AiActions(private val ctx: ActionContext) : ActionHandler {
    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "ai_text" -> aiText(action, exec)
            "transcribe_audio" -> transcribe(action, exec)
            else -> null
        }

    /** 音频转录：走 OpenAI 兼容的 /audio/transcriptions（multipart：model + file）。 */
    private suspend fun transcribe(action: Action, exec: ExecutionContext): ActionOutcome {
        val key = exec.magic(action.string("key")).trim()
        if (key.isEmpty()) return ActionOutcome.failure("API Key 为空")
        val file = FileActions.resolve(ctx, exec.magic(action.string("path"))) ?: return ActionOutcome.failure("路径不合法")
        if (!file.isFile) return ActionOutcome.failure("音频文件不存在：${file.name}")
        val endpoint = exec.magic(action.string("endpoint")).trim().ifBlank { DEFAULT_ENDPOINT }
            .replace(Regex("/chat/completions/?$"), "/audio/transcriptions")
        val boundary = "MacroRestore" + System.currentTimeMillis()
        val model = exec.magic(action.string("model", "whisper-1"))
        val (code, text) = withContext(Dispatchers.IO) {
            var connection: java.net.HttpURLConnection? = null
            try {
                connection = (java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 30_000
                    readTimeout = 180_000
                    setRequestProperty("Authorization", "Bearer $key")
                    setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                }
                connection.outputStream.use { out ->
                    out.write(("--$boundary\r\nContent-Disposition: form-data; name=\"model\"\r\n\r\n$model\r\n").toByteArray())
                    out.write(("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"${file.name}\"\r\nContent-Type: ${FileActions.mimeOf(file)}\r\n\r\n").toByteArray())
                    file.inputStream().use { it.copyTo(out) }
                    out.write("\r\n--$boundary--\r\n".toByteArray())
                }
                val status = connection.responseCode
                val body = (if (status in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                status to body
            } catch (e: Exception) {
                -1 to (e.message ?: e::class.java.simpleName)
            } finally {
                connection?.disconnect()
            }
        }
        if (code !in 200..299) return ActionOutcome.failure("转录失败 HTTP $code：${text.take(200)}")
        val transcript = runCatching { Json.parseToJsonElement(text).jsonObject["text"]!!.jsonPrimitive.content }.getOrDefault("")
        exec.setVariable(action.string("scope", "local"), action.string("variable"), transcript)
        return ActionOutcome(true, transcript.take(80))
    }

    private suspend fun aiText(action: Action, exec: ExecutionContext): ActionOutcome {
        val key = exec.magic(action.string("key")).trim()
        if (key.isEmpty()) return ActionOutcome.failure("API Key 为空")
        val mode = action.string("mode", "query")
        val input = if (mode == "summarise_macros") ctx.engine.macrosJson() else exec.magic(action.string("input"))
        if (input.isBlank()) return ActionOutcome.failure("输入为空")
        val system = when (mode) {
            "rewrite" -> "改写用户给出的文本，保持原意，直接输出改写后的文本，不要解释。"
            "proofread" -> "校对用户给出的文本，修正错别字、标点与语法，直接输出修正后的文本。"
            "translate" -> "把用户给出的文本翻译成中文（如果原文是中文则翻译成英文），直接输出译文。"
            "summarise" -> "用中文简要总结用户给出的文本，直接输出总结。"
            "describe_image" -> "描述用户提供的图片内容，用中文，直接输出描述。"
            "summarise_macros" -> "这是一个自动化应用的宏配置 JSON。用中文按宏逐条说明每个宏的触发器与动作，直接输出说明。"
            else -> "你是自动化应用里的助手，直接、简洁地回答。"
        }
        val content = buildContent(action, exec, mode, input)
            ?: return ActionOutcome.failure("读取图片失败")
        val temperature = action.string("temperature", "0.3").toDoubleOrNull()?.coerceIn(0.0, 2.0) ?: 0.3
        val body = JsonObject(
            mapOf(
                "model" to JsonPrimitive(exec.magic(action.string("model", "gpt-4o-mini"))),
                "temperature" to JsonPrimitive(temperature),
                "messages" to JsonArray(
                    listOf(
                        JsonObject(mapOf("role" to JsonPrimitive("system"), "content" to JsonPrimitive(system))),
                        JsonObject(mapOf("role" to JsonPrimitive("user"), "content" to content)),
                    ),
                ),
            ),
        ).toString()
        val (code, text, error) = withContext(Dispatchers.IO) { post(exec.magic(action.string("endpoint")).trim().ifBlank { DEFAULT_ENDPOINT }, key, body, action.int("timeout", 60).coerceIn(5, 600) * 1000) }
        if (error != null) return ActionOutcome.failure("请求失败：$error")
        if (code !in 200..299) return ActionOutcome.failure("HTTP $code：${text.take(200)}")
        val answer = try {
            Json.parseToJsonElement(text).jsonObject["choices"]!!.jsonArray[0].jsonObject["message"]!!.jsonObject["content"]!!.jsonPrimitive.content
        } catch (e: Exception) {
            return ActionOutcome.failure("接口返回不是 OpenAI 兼容格式：${text.take(120)}")
        }
        exec.setVariable(action.string("scope", "local"), action.string("variable"), answer)
        return ActionOutcome(true, answer.take(80))
    }

    /** describe_image 时把图片编成 data URL 一起发（视觉模型）；其余直接发文本。 */
    private fun buildContent(action: Action, exec: ExecutionContext, mode: String, input: String): JsonElement? {
        if (mode != "describe_image") return JsonPrimitive(input)
        val file = FileActions.resolve(ctx, exec.magic(action.string("path"))) ?: return null
        if (!file.isFile) return null
        val mime = FileActions.mimeOf(file)
        val data = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        return JsonArray(
            listOf(
                JsonObject(mapOf("type" to JsonPrimitive("text"), "text" to JsonPrimitive(input))),
                JsonObject(mapOf("type" to JsonPrimitive("image_url"), "image_url" to JsonObject(mapOf("url" to JsonPrimitive("data:$mime;base64,$data"))))),
            ),
        )
    }

    private fun post(endpoint: String, key: String, body: String, timeoutMs: Int): Triple<Int, String, String?> {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $key")
            }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            Triple(code, text, null)
        } catch (e: Exception) {
            Triple(-1, "", e.message ?: e::class.java.simpleName)
        } finally {
            connection?.disconnect()
        }
    }

    companion object {
        const val DEFAULT_ENDPOINT = "https://api.openai.com/v1/chat/completions"
    }
}
