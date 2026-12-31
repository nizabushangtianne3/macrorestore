package dev.niza.macrorestore.action

import android.Manifest
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.media.MediaRecorder
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.CalendarContract
import android.util.Base64
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.common.DataUsage
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.triggers.AccessibilityMonitor
import dev.niza.macrorestore.triggers.NotificationMonitor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** 数据/文本类动作：文本处理、加解密、JSON、数组与字典、读控件文字、传感器、日历、流量、通知列表、等网络、定位、上传文件。 */
class DataActions(private val ctx: ActionContext) : ActionHandler {
    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "text_manipulate" -> textManipulate(action, exec)
            "encrypt_text" -> encryptText(action, exec)
            "json_parse" -> jsonParse(action, exec)
            "json_build" -> jsonBuild(action, exec)
            "array_manipulate" -> arrayManipulate(action, exec)
            "dictionary_manipulate" -> dictionaryManipulate(action, exec)
            "get_text_by_id" -> getTextById(action, exec)
            "screen_contains_text" -> screenContainsText(action, exec)
            "sensor_read" -> sensorRead(action, exec)
            "get_calendar_events" -> calendarEvents(action, exec)
            "get_data_used" -> dataUsed(action, exec)
            "get_notifications" -> notifications(action, exec)
            "connectivity_wait" -> connectivityWait(action)
            "get_location" -> location(action, exec)
            "http_upload" -> upload(action, exec)
            else -> null
        }

    private fun textManipulate(action: Action, exec: ExecutionContext): ActionOutcome {
        val input = exec.magic(action.string("input"))
        val params = exec.magic(action.string("params")).trim()
        val parts = params.split("=>")
        val result = try {
            when (action.string("operation", "uppercase")) {
                "lowercase" -> input.lowercase()
                "trim" -> input.trim()
                "reverse" -> input.reversed()
                "replace" -> input.replace(parts.getOrNull(0).orEmpty(), parts.getOrNull(1).orEmpty())
                "replace_regex" -> input.replace(Regex(parts.getOrNull(0).orEmpty()), parts.getOrNull(1).orEmpty().replace("\\n", "\n"))
                "extract_regex" -> Regex(parts.getOrNull(0).orEmpty()).find(input)?.groupValues?.getOrNull(1)?.let { if (it.isNotEmpty()) it else null } ?: Regex(parts.getOrNull(0).orEmpty()).find(input)?.value ?: ""
                "substring" -> {
                    val range = params.split(',').mapNotNull { it.trim().toIntOrNull() }
                    val start = range.getOrNull(0)?.coerceIn(0, input.length) ?: 0
                    val length = range.getOrNull(1)?.coerceAtLeast(0) ?: (input.length - start)
                    input.substring(start, (start + length).coerceAtMost(input.length))
                }
                "split_get" -> {
                    val index = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    input.split(parts.getOrNull(0)?.takeIf { it.isNotEmpty() } ?: ",").getOrNull(index - 1) ?: ""
                }
                "length" -> input.length.toString()
                "prefix" -> params + input
                "suffix" -> input + params
                "remove_prefix" -> input.removePrefix(params)
                "remove_suffix" -> input.removeSuffix(params)
                "base64_encode" -> Base64.encodeToString(input.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                "base64_decode" -> String(Base64.decode(input.trim(), Base64.NO_WRAP), Charsets.UTF_8)
                "md5" -> hex("MD5", input)
                "sha256" -> hex("SHA-256", input)
                "url_encode" -> java.net.URLEncoder.encode(input, "UTF-8")
                "url_decode" -> java.net.URLDecoder.decode(input, "UTF-8")
                "words" -> input.split(Regex("\\s+")).count { it.isNotBlank() }.toString()
                "lines" -> input.lines().count { it.isNotBlank() }.toString()
                else -> input.uppercase()
            }
        } catch (e: Exception) {
            return ActionOutcome.failure("文本处理失败：${e.message}")
        }
        exec.setVariable(action.string("scope", "local"), action.string("variable"), result)
        return ActionOutcome(true, if (result.length > 60) result.take(60) + "…" else result)
    }

    private fun hex(algorithm: String, text: String): String =
        MessageDigest.getInstance(algorithm).digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun encryptText(action: Action, exec: ExecutionContext): ActionOutcome {
        val input = exec.magic(action.string("input"))
        val password = exec.magic(action.string("password"))
        val decrypt = action.string("operation", "encrypt") == "decrypt"
        val result = try {
            if (decrypt) Crypto.decrypt(input.trim(), password) else Crypto.encrypt(input, password)
        } catch (e: Exception) {
            return ActionOutcome.failure("${if (decrypt) "解密" else "加密"}失败：${e.message ?: "密文或密码不正确"}")
        }
        exec.setVariable(action.string("scope", "local"), action.string("variable"), result)
        return ActionOutcome(true, if (decrypt) "已解密 ${result.length} 字符" else "已加密")
    }

    private fun jsonParse(action: Action, exec: ExecutionContext): ActionOutcome {
        val text = exec.magic(action.string("json"))
        val element = try {
            Json.parseToJsonElement(text)
        } catch (e: Exception) {
            return ActionOutcome.failure("不是合法 JSON：${e.message?.lineSequence()?.firstOrNull()}")
        }
        val value = JsonPaths.get(element, exec.magic(action.string("path", "result"))) ?: return ActionOutcome.failure("路径不存在：${action.string("path")}")
        val result = when (value) {
            is JsonPrimitive -> value.contentOrNull ?: value.toString()
            is JsonArray, is JsonObject -> value.toString()
            else -> value.toString()
        }
        exec.setVariable(action.string("scope", "local"), action.string("variable"), result)
        return ActionOutcome(true, if (result.length > 60) result.take(60) + "…" else result)
    }

    private fun jsonBuild(action: Action, exec: ExecutionContext): ActionOutcome {
        val pairs = exec.magic(action.string("pairs")).lines().mapNotNull { line ->
            val separator = line.indexOf('=')
            if (separator <= 0) null else line.substring(0, separator).trim() to line.substring(separator + 1).trim()
        }
        if (pairs.isEmpty()) return ActionOutcome.failure("没有可用的 键=值 行")
        val json = JsonObject(pairs.associate { (key, value) -> key to JsonPrimitive(value) }).toString()
        exec.setVariable(action.string("scope", "local"), action.string("variable"), json)
        return ActionOutcome(true, json.take(80))
    }

    private fun arrayManipulate(action: Action, exec: ExecutionContext): ActionOutcome {
        val scope = action.string("scope", "local")
        val name = exec.magic(action.string("variable")).trim()
        val items = (exec.resolve(name) ?: "").lines().filter { it.isNotEmpty() }
        val value = exec.magic(action.string("value"))
        val target = action.string("target").trim()
        fun store(result: String) {
            if (target.isNotEmpty()) exec.setVariable(scope, target, result) else exec.setVariable(scope, name, result)
        }
        return when (action.string("operation", "add")) {
            "remove" -> {
                val index = value.toIntOrNull()
                val remaining = if (index != null && index in 1..items.size) items.filterIndexed { i, _ -> i != index - 1 } else items.filterNot { it == value }
                store(remaining.joinToString("\n"))
                ActionOutcome(true, "剩余 ${remaining.size} 项")
            }
            "get" -> {
                val index = value.toIntOrNull()?.coerceAtLeast(1) ?: 1
                val item = items.getOrNull(index - 1) ?: return ActionOutcome.failure("没有第 $index 项（共 ${items.size} 项）")
                if (target.isEmpty()) return ActionOutcome.failure("请填写结果变量")
                exec.setVariable(scope, target, item)
                ActionOutcome(true, item)
            }
            "join" -> {
                if (target.isEmpty()) return ActionOutcome.failure("请填写结果变量")
                val joined = items.joinToString(action.string("separator", ","))
                exec.setVariable(scope, target, joined)
                ActionOutcome(true, joined.take(80))
            }
            "size" -> {
                if (target.isEmpty()) return ActionOutcome.failure("请填写结果变量")
                exec.setVariable(scope, target, items.size.toString())
                ActionOutcome(true, "${items.size} 项")
            }
            "clear" -> {
                store("")
                ActionOutcome(true, "已清空")
            }
            else -> {
                val updated = (items + listOfNotNull(value.takeIf { it.isNotEmpty() && !it.contains('\n') })).joinToString("\n")
                store(updated)
                ActionOutcome(true, "现在 ${updated.lines().count { it.isNotEmpty() }} 项")
            }
        }
    }

    private fun dictionaryManipulate(action: Action, exec: ExecutionContext): ActionOutcome {
        val scope = action.string("scope", "local")
        val name = exec.magic(action.string("variable")).trim()
        val current = (exec.resolve(name) ?: "").trim()
        val map = if (current.isEmpty()) LinkedHashMap<String, String>() else try {
            LinkedHashMap<String, String>().apply {
                Json.parseToJsonElement(current).jsonObject.forEach { (key, value) -> put(key, (value as? JsonPrimitive)?.contentOrNull ?: value.toString()) }
            }
        } catch (e: Exception) {
            return ActionOutcome.failure("变量「$name」不是 JSON 对象格式的字典")
        }
        val key = exec.magic(action.string("key"))
        val target = action.string("target").trim()
        return when (action.string("operation", "set")) {
            "get" -> {
                if (target.isEmpty()) return ActionOutcome.failure("请填写结果变量")
                val value = map[key] ?: return ActionOutcome.failure("字典里没有键「$key」")
                exec.setVariable(scope, target, value)
                ActionOutcome(true, value)
            }
            "remove" -> {
                map.remove(key)
                exec.setVariable(scope, name, JsonObject(map.mapValues { JsonPrimitive(it.value) }).toString())
                ActionOutcome(true, "已删除键「$key」")
            }
            "clear" -> {
                exec.setVariable(scope, name, "{}")
                ActionOutcome(true, "字典已清空")
            }
            "keys" -> {
                if (target.isEmpty()) return ActionOutcome.failure("请填写结果变量")
                exec.setVariable(scope, target, map.keys.joinToString("\n"))
                ActionOutcome(true, "${map.size} 个键")
            }
            else -> {
                if (key.isEmpty()) return ActionOutcome.failure("键为空")
                map[key] = exec.magic(action.string("value"))
                exec.setVariable(scope, name, JsonObject(map.mapValues { JsonPrimitive(it.value) }).toString())
                ActionOutcome(true, "已设置「$key」")
            }
        }
    }

    private fun getTextById(action: Action, exec: ExecutionContext): ActionOutcome {
        val service = AccessibilityMonitor.instance ?: return missing()
        val text = service.textById(exec.magic(action.string("view_id")).trim()) ?: return ActionOutcome.failure("没有找到该控件或它没有文字")
        exec.setVariable(action.string("scope", "local"), action.string("variable"), text)
        return ActionOutcome(true, text.take(80))
    }

    private fun screenContainsText(action: Action, exec: ExecutionContext): ActionOutcome {
        val service = AccessibilityMonitor.instance ?: return missing()
        val lines = service.screenText() ?: return ActionOutcome.failure("读不到当前窗口内容")
        val needle = exec.magic(action.string("text"))
        val found = lines.any { it.contains(needle, ignoreCase = true) }
        exec.setVariable(action.string("scope", "local"), action.string("variable"), found.toString())
        return ActionOutcome(true, if (found) "屏幕上有「$needle」" else "屏幕上没有「$needle」")
    }

    private fun missing() = ActionOutcome.failure("需要启用无障碍服务")

    private suspend fun sensorRead(action: Action, exec: ExecutionContext): ActionOutcome {
        val sensor = action.string("sensor", "light")
        val reading = try {
            when (sensor) {
                "sound_level" -> soundLevelDb()
                "step_counter" -> readSensor(Sensor.TYPE_STEP_COUNTER) { it.firstOrNull()?.toLong()?.toString() ?: "0" }
                "proximity" -> readSensor(Sensor.TYPE_PROXIMITY) { "%.1f".format(it.firstOrNull() ?: 0f) }
                "accelerometer" -> readSensor(Sensor.TYPE_ACCELEROMETER) { triple(it) }
                "gyroscope" -> readSensor(Sensor.TYPE_GYROSCOPE) { triple(it) }
                "magnetic" -> readSensor(Sensor.TYPE_MAGNETIC_FIELD) { triple(it) }
                "pressure" -> readSensor(Sensor.TYPE_PRESSURE) { "%.1f".format(it.firstOrNull() ?: 0f) }
                "humidity" -> readSensor(Sensor.TYPE_RELATIVE_HUMIDITY) { "%.0f".format(it.firstOrNull() ?: 0f) }
                "temperature" -> readSensor(Sensor.TYPE_AMBIENT_TEMPERATURE) { "%.1f".format(it.firstOrNull() ?: 0f) }
                else -> readSensor(Sensor.TYPE_LIGHT) { "%.0f".format(it.firstOrNull() ?: 0f) }
            }
        } catch (e: Exception) {
            return ActionOutcome.failure("读取失败：${e.message}")
        } ?: return ActionOutcome.failure("设备没有这个传感器")
        exec.setVariable(action.string("scope", "local"), action.string("variable"), reading)
        return ActionOutcome(true, reading)
    }

    private fun triple(values: FloatArray): String = values.take(3).joinToString(",") { "%.2f".format(it) }

    /** 一次传感器读数：注册监听，拿到第一个事件或 2 秒超时。 */
    private suspend fun readSensor(type: Int, format: (FloatArray) -> String): String? = withContext(Dispatchers.Main) {
        val manager = ctx.context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(type) ?: return@withContext null
        val deferred = CompletableDeferred<String>()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                deferred.complete(format(event.values))
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        try {
            withTimeoutOrNull(2_000) { deferred.await() }
        } finally {
            manager.unregisterListener(listener)
        }
    }

    /** 环境声级：录 1 秒取峰值振幅换算 dB（近似值，需要录音权限）。 */
    private suspend fun soundLevelDb(): String = withContext(Dispatchers.IO) {
        if (!ctx.has(Manifest.permission.RECORD_AUDIO)) throw IllegalStateException("需要录音权限")
        val output = File.createTempFile("sound", ".m4a", ctx.context.cacheDir)
        @Suppress("DEPRECATION")
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(ctx.context) else MediaRecorder()
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setOutputFile(output.absolutePath)
            recorder.prepare()
            recorder.start()
            var peak = 0.0
            val until = System.currentTimeMillis() + 1_000
            while (System.currentTimeMillis() < until) {
                peak = maxOf(peak, recorder.maxAmplitude.toDouble())
                delay(50)
            }
            recorder.stop()
            val db = if (peak <= 1) 0.0 else 20 * Math.log10(peak / 32767.0) + 90
            "%.0f".format(db)
        } finally {
            recorder.release()
            output.delete()
        }
    }

    private suspend fun calendarEvents(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!ctx.has(Manifest.permission.READ_CALENDAR)) return ActionOutcome.failure("缺少读取日历权限")
        val days = action.int("days_ahead", 7).coerceIn(1, 365)
        val now = System.currentTimeMillis()
        val format = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        val lines = withContext(Dispatchers.IO) {
            val projection = arrayOf(CalendarContract.Events.TITLE, CalendarContract.Events.DTSTART, CalendarContract.Events.DTEND)
            val instances = CalendarContract.Instances.CONTENT_URI
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            android.content.ContentUris.appendId(builder, now)
            android.content.ContentUris.appendId(builder, now + TimeUnit.DAYS.toMillis(days.toLong()))
            ctx.context.contentResolver.query(builder.build(), arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END), null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { cursor ->
                val result = ArrayList<String>()
                while (cursor.moveToNext()) {
                    result += "${cursor.getString(0).orEmpty()} | ${format.format(Date(cursor.getLong(1)))} | ${format.format(Date(cursor.getLong(2)))}"
                }
                result
            }.orEmpty()
        }
        exec.setVariable(action.string("scope", "local"), action.string("variable"), lines.joinToString("\n"))
        return ActionOutcome(true, "未来 $days 天有 ${lines.size} 个事件")
    }

    private fun dataUsed(action: Action, exec: ExecutionContext): ActionOutcome {
        val mb = DataUsage.mbThisMonth(ctx.context) ?: return ActionOutcome.failure("读不到流量统计（需要电话权限或设备不支持）")
        exec.setVariable(action.string("scope", "local"), action.string("variable"), mb.toString())
        return ActionOutcome(true, "本月已用 $mb MB")
    }

    private fun notifications(action: Action, exec: ExecutionContext): ActionOutcome {
        val service = NotificationMonitor.instance ?: return ActionOutcome.failure("需要授予通知读取权限")
        val filter = exec.magic(action.string("app")).trim()
        val lines = service.snapshot(filter).map { "${it.packageName} | ${it.title} | ${it.text}" }
        exec.setVariable(action.string("scope", "local"), action.string("variable"), lines.joinToString("\n"))
        return ActionOutcome(true, "${lines.size} 条通知")
    }

    private suspend fun connectivityWait(action: Action): ActionOutcome {
        val manager = ctx.context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        fun online(network: Network?): Boolean =
            network?.let { manager.getNetworkCapabilities(it)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) } == true
        if (online(manager.activeNetwork)) return ActionOutcome(true, "网络已可用")
        val deferred = CompletableDeferred<Boolean>()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) deferred.complete(true)
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        return try {
            val ok = withTimeoutOrNull(action.int("timeout", 60).coerceIn(1, 3_600) * 1000L) { deferred.await() } == true
            if (ok) ActionOutcome(true, "网络已恢复") else ActionOutcome.failure("等待网络超时，继续执行")
        } finally {
            runCatching { manager.unregisterNetworkCallback(callback) }
        }
    }

    private suspend fun location(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!ctx.has(Manifest.permission.ACCESS_FINE_LOCATION)) return ActionOutcome.failure("缺少「位置」权限")
        val manager = ctx.context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val provider = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .firstOrNull { manager.isProviderEnabled(it) } ?: return ActionOutcome.failure("定位未开启")
        val deferred = CompletableDeferred<Location>()
        val listener = android.location.LocationListener { location -> deferred.complete(location) }
        runCatching { manager.requestLocationUpdates(provider, 0L, 0f, listener, android.os.Looper.getMainLooper()) }
            .onFailure { return ActionOutcome.failure("请求定位失败：${it.message}") }
        val fix = withTimeoutOrNull(30_000) { deferred.await() }
        runCatching { manager.removeUpdates(listener) }
        if (fix == null) return ActionOutcome.failure("30 秒内没有拿到定位（室内或定位未开启）")
        exec.setVariable(action.string("scope", "local"), action.string("variable"), "%.6f,%.6f".format(fix.latitude, fix.longitude))
        return ActionOutcome(true, "精度 ${fix.accuracy.toInt()} 米")
    }

    private suspend fun upload(action: Action, exec: ExecutionContext): ActionOutcome {
        val url = exec.magic(action.string("url")).trim()
        val file = FileActions.resolve(ctx, exec.magic(action.string("path"))) ?: return ActionOutcome.failure("路径不合法")
        if (!file.isFile) return ActionOutcome.failure("文件不存在：${file.name}")
        val boundary = "MacroRestore" + System.currentTimeMillis()
        val body = withContext(Dispatchers.IO) {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.connectTimeout = 30_000
                connection.readTimeout = 60_000
                connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                connection.outputStream.use { out ->
                    out.write(("--$boundary\r\nContent-Disposition: form-data; name=\"${action.string("field", "file")}\"; filename=\"${file.name}\"\r\nContent-Type: ${FileActions.mimeOf(file)}\r\n\r\n").toByteArray())
                    file.inputStream().use { it.copyTo(out) }
                    out.write("\r\n--$boundary--\r\n".toByteArray())
                }
                val code = connection.responseCode
                val text = (if (code in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                code to text
            } finally {
                connection.disconnect()
            }
        }
        exec.setVariable(action.string("scope", "local"), action.string("variable"), body.second)
        return if (body.first in 200..299) ActionOutcome(true, "HTTP ${body.first}") else ActionOutcome(false, "HTTP ${body.first}")
    }
}

/** JSON 点路径取值：a.b[0].c；找不到返回 null。 */
object JsonPaths {
    fun get(root: JsonElement, path: String): JsonElement? {
        var current: JsonElement? = root
        for (raw in path.trim().split('.')) {
            val token = Regex("^([^\\[]*)(\\[\\d+\\])*").matchEntire(raw) ?: return null
            val name = token.groupValues[1]
            if (name.isNotEmpty()) current = (current as? JsonObject)?.get(name) ?: return null
            Regex("\\[(\\d+)]").findAll(raw).forEach { index ->
                current = (current as? JsonArray)?.getOrNull(index.groupValues[1].toInt()) ?: return null
            }
        }
        return current
    }
}

/** 文本加解密：PBKDF2 派生 256 位密钥 + AES/GCM，输出 Base64(salt|iv|密文)，带 MR1. 版本前缀；这是本工程自己的格式。 */
object Crypto {
    private const val PREFIX = "MR1."
    private const val ITERATIONS = 50_000

    fun encrypt(plain: String, password: String): String {
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX + Base64.encodeToString(salt + iv + encrypted, Base64.NO_WRAP)
    }

    fun decrypt(text: String, password: String): String {
        if (!text.startsWith(PREFIX)) throw IllegalArgumentException("不是本格式（需以 $PREFIX 开头）的密文")
        val bytes = Base64.decode(text.removePrefix(PREFIX), Base64.NO_WRAP)
        if (bytes.size < 16 + 12 + 16) throw IllegalArgumentException("密文损坏")
        val salt = bytes.copyOfRange(0, 16)
        val iv = bytes.copyOfRange(16, 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(bytes.copyOfRange(28, bytes.size)), Charsets.UTF_8)
    }

    private fun key(password: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)).encoded, "AES")
    }
}
