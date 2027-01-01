package dev.niza.macrorestore.triggers

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import dev.niza.macrorestore.AppGraph
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.FileObserver
import android.hardware.TriggerEvent
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.Settings
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import dev.niza.macrorestore.macro.Macro
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/** 天气缓存：ExtraMonitors 每小时刷新一次，触发器/约束只读缓存。键：temperature/humidity/wind_speed/precipitation/weather_code。 */
object WeatherCache {
    @Volatile
    var values: Map<String, String> = emptyMap()
        private set

    @Volatile
    var updatedAt: Long = 0

    fun value(key: String): String? = values[key]

    fun update(map: Map<String, String>) {
        values = map
        updatedAt = System.currentTimeMillis()
    }
}

/**
 * 第六批事件的监听集合，由 MacroService 拉起：摇晃/显著运动、系统设置项变化、剪贴板、定位与基站、
 * 音乐播放与曲目、日历提醒、文件变化、天气刷新、指纹手势。每项都先查权限，拿不到就不注册。
 */
class ExtraMonitors(private val context: Context, private val dispatch: (TriggerContextInfo) -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var running = false
    private val watchers = ArrayList<android.os.FileObserver>()
    private var watchedPaths = emptySet<String>()
    private var lastLocationInside: Pair<Double, Double>? = null
    private var lastTrack: String? = null
    private var lastMusicActive: Boolean? = null
    private var lastEventStarts = emptyMap<String, Long>()
    private var lastShakeAt = 0L
    private var lastSettingsDispatch = 0L
    private var lastClipboard: String? = null

    var macrosProvider: (() -> List<Macro>?) = { null }

    private var beaconsSeen = HashSet<String>()
    private var scanner: android.bluetooth.le.BluetoothLeScanner? = null
    private var logcatProcess: Process? = null
    private var activityClient: com.google.android.gms.location.ActivityRecognitionClient? = null
    private var activityPending: android.app.PendingIntent? = null

    private val stopwatchRunnable = object : Runnable {
        override fun run() {
            val targets = macrosProvider().orEmpty().flatMap { it.triggers }.filter { it.enabled && it.typeId == "stopwatch" }
            if (targets.isNotEmpty()) dispatch(TriggerContextInfo("stopwatch_check"))
            handler.postDelayed(this, 1_000)
        }
    }
    private var lastWorkProfileOn: Boolean? = null
    private val workProfileRunnable = object : Runnable {
        override fun run() {
            checkWorkProfile()
            handler.postDelayed(this, 5_000)
        }
    }
    private val beaconCallback = object : android.bluetooth.le.ScanCallback() {
        override fun onScanResult(callbackType: Int, result: android.bluetooth.le.ScanResult) {
            val device = result.device ?: return
            val address = device.address
            val name = result.scanRecord?.deviceName ?: (runCatching { device.name }.getOrNull()) ?: ""
            val key = "$address|$name"
            if (beaconsSeen.add(key)) {
                handler.post {
                    dispatch(TriggerContextInfo("beacon_seen", variables = mapOf("beacon_address" to address, "beacon_name" to name, "beacon_rssi" to result.rssi.toString())))
                }
                handler.postDelayed({ beaconsSeen.remove(key) }, 30_000)
            }
        }

        override fun onScanFailed(errorCode: Int) = Unit
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_ACCELEROMETER -> {
                    val magnitude = Math.sqrt((event.values[0] * event.values[0] + event.values[1] * event.values[1] + event.values[2] * event.values[2]).toDouble())
                    StateMonitor.acceleration = magnitude
                    StateMonitor.sensorChanged(dispatch)
                    val now = SystemClock.uptimeMillis()
                    if (magnitude > 18 && now - lastShakeAt > 1_500) {
                        lastShakeAt = now
                        dispatch(TriggerContextInfo("shake"))
                    }
                }
                Sensor.TYPE_SIGNIFICANT_MOTION -> dispatch(TriggerContextInfo("significant_motion"))
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val motionTrigger = object : android.hardware.TriggerEventListener() {
        override fun onTrigger(event: TriggerEvent?) {
            dispatch(TriggerContextInfo("significant_motion"))
        }
    }

    private val settingsObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            val now = SystemClock.uptimeMillis()
            if (now - lastSettingsDispatch < 300) return
            lastSettingsDispatch = now
            // 设置表 URI 是 content://settings/<表>/<键>：host 永远是 "settings"，表名在第一段路径里（原来按 host 判，三条表都匹配不上，这个触发器从不派发）
            val segments = uri?.pathSegments ?: return
            if (segments.size < 2) return
            val namespace = segments[0].lowercase()
            if (namespace !in setOf("system", "secure", "global")) return
            val key = segments.last()
            val value = runCatching {
                when (namespace) {
                    "system" -> Settings.System.getString(context.contentResolver, key)
                    "secure" -> Settings.Secure.getString(context.contentResolver, key)
                    else -> Settings.Global.getString(context.contentResolver, key)
                }
            }.getOrNull()
            dispatch(TriggerContextInfo("system_setting_changed", variables = mapOf("namespace" to namespace, "key" to key, "value" to value.orEmpty())))
        }
    }

    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener {
        val text = runCatching { (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() }.getOrNull()
        if (text != null && text != lastClipboard) {
            lastClipboard = text
            dispatch(TriggerContextInfo("clipboard_changed", variables = mapOf("clipboard_text" to text)))
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            dispatch(TriggerContextInfo("location_update", variables = mapOf("latitude" to location.latitude.toString(), "longitude" to location.longitude.toString(), "accuracy" to location.accuracy.toInt().toString())))
            dispatchCell()
        }

        override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    private val calendarRunnable = object : Runnable {
        override fun run() {
            checkCalendar()
            handler.postDelayed(this, TimeUnit.MINUTES.toMillis(5))
        }
    }
    private val mediaRunnable = object : Runnable {
        override fun run() {
            checkMedia()
            handler.postDelayed(this, 3_000)
        }
    }
    private val weatherRunnable = object : Runnable {
        override fun run() {
            Thread { refreshWeather() }.start()
            handler.postDelayed(this, TimeUnit.HOURS.toMillis(1))
        }
    }
    private val filesRunnable = object : Runnable {
        override fun run() {
            reconcileFileWatchers()
            handler.postDelayed(this, TimeUnit.SECONDS.toMillis(30))
        }
    }

    /** 「拍了新照片」：媒体库图片表变化时看最新一条，比基线新且刚加入才算（MacroDroid 的 PhotoTakenTrigger 盯同一张表）。 */
    private var lastImageId = -1L
    private val photoObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) = checkNewPhoto()
    }

    /** 「短信已发送」：短信表变化时看最新一条，type=2（已发送）且比基线新才算（MacroDroid 的 SMSSentDetectService 同样盯 content://sms）。 */
    private var lastSentSmsId = -1L
    private val smsObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) = checkSentSms()
    }

    private fun imagePermission(): String = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE

    /** 基线取注册那一刻的最新一条，之后只对「更新的」派发；权限没给就不注册（功能页会说明需要什么权限）。 */
    private fun registerMediaAndSmsObservers() {
        if (has(imagePermission())) {
            lastImageId = newestRow(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media._ID))?.firstOrNull()?.toLongOrNull() ?: 0L
            runCatching { context.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, photoObserver) }
        }
        if (has(Manifest.permission.READ_SMS)) {
            lastSentSmsId = newestRow(Uri.parse("content://sms"), arrayOf("_id", "type"), "type=2")?.firstOrNull()?.toLongOrNull() ?: 0L
            runCatching { context.contentResolver.registerContentObserver(Uri.parse("content://sms"), true, smsObserver) }
        }
    }

    /** 按 _id 倒序取第一行（projection 原样返回）；没权限/空表返回 null。 */
    private fun newestRow(uri: Uri, projection: Array<String>, selection: String? = null): List<String>? = runCatching {
        context.contentResolver.query(uri, projection, selection, null, "_id DESC")?.use { cursor ->
            if (cursor.moveToFirst()) projection.indices.map { cursor.getString(it) ?: "" } else null
        }
    }.getOrNull()

    private fun checkNewPhoto() {
        if (!has(imagePermission())) return
        val columns = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.DATE_ADDED, MediaStore.Images.Media.DATA)
        val row = newestRow(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, columns) ?: return
        val id = row[0].toLongOrNull() ?: return
        val dateAdded = row[2].toLongOrNull() ?: 0L
        if (!ChangeDetectors.freshImage(lastImageId, id, dateAdded, System.currentTimeMillis())) return
        lastImageId = id
        val path = row.getOrNull(3).orEmpty()
        val uri = android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id).toString()
        dispatch(
            TriggerContextInfo(
                "photo_taken",
                // 变量名同时给本工程习惯（photo_path/photo_name）和 MacroDroid 的魔法文字（photo_file_path/photo_uri）
                variables = mapOf("photo_path" to path, "photo_name" to row[1], "photo_file_path" to path, "photo_uri" to uri),
            ),
        )
    }

    private fun checkSentSms() {
        if (!has(Manifest.permission.READ_SMS)) return
        val columns = arrayOf("_id", "type", "address", "body", "date")
        val row = newestRow(Uri.parse("content://sms"), columns) ?: return
        val id = row[0].toLongOrNull() ?: return
        if (!ChangeDetectors.newSentSms(lastSentSmsId, id, row[1])) return
        lastSentSmsId = id
        dispatch(
            TriggerContextInfo(
                "sms_sent",
                variables = mapOf(
                    "sms_sender" to row[2], "sms_body" to row[3], "sms_number" to row[2], "sms_message" to row[3],
                    "sms_sent_time" to (row[4].toLongOrNull()?.let { ms -> java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime().toString().substring(0, 19) } ?: ""),
                ),
            ),
        )
    }

    fun start() {
        if (running) return
        running = true
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_NORMAL) }
        sensorManager.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION)?.let { sensorManager.requestTriggerSensor(motionTrigger, it) }
        runCatching { context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, settingsObserver) }
        runCatching { context.contentResolver.registerContentObserver(Settings.Secure.CONTENT_URI, true, settingsObserver) }
        runCatching { context.contentResolver.registerContentObserver(Settings.Global.CONTENT_URI, true, settingsObserver) }
        registerMediaAndSmsObservers()
        runCatching { (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).addPrimaryClipChangedListener(clipboardListener) }
        startLocation()
        handler.postDelayed(calendarRunnable, TimeUnit.SECONDS.toMillis(30))
        handler.postDelayed(mediaRunnable, TimeUnit.SECONDS.toMillis(3))
        handler.postDelayed(weatherRunnable, TimeUnit.SECONDS.toMillis(10))
        handler.postDelayed(filesRunnable, TimeUnit.SECONDS.toMillis(5))
        handler.postDelayed(stopwatchRunnable, 1_000)
        handler.postDelayed(workProfileRunnable, 2_000)
        startBeaconScan()
        startActivityRecognition()
        startLogcat()
    }

    /** 工作资料开着/关着（安静模式）：Android 11+ 通过 UserManager 读工作资料的 QuietMode，每 5 秒看一次。 */
    private fun checkWorkProfile() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val manager = context.getSystemService(Context.USER_SERVICE) as? android.os.UserManager ?: return
        val work = manager.userProfiles.firstOrNull { it != android.os.Process.myUserHandle() } ?: return
        val on = runCatching { !manager.isQuietModeEnabled(work) }.getOrNull() ?: return
        if (lastWorkProfileOn != null && lastWorkProfileOn != on) {
            dispatch(TriggerContextInfo("work_profile_state", variables = mapOf("work_profile_on" to on.toString())))
        }
        lastWorkProfileOn = on
    }

    /** BLE 信标：有 BLUETOOTH_SCAN/位置权限时低功耗扫描，按 地址|名字 30 秒去重后派发 beacon_seen。 */
    private fun startBeaconScan() {
        val adapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter() ?: return
        if (!adapter.isEnabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !has(Manifest.permission.BLUETOOTH_SCAN)) return
        if (!has(Manifest.permission.ACCESS_FINE_LOCATION)) return
        scanner = runCatching { adapter.bluetoothLeScanner }.getOrNull() ?: return
        runCatching {
            val settings = android.bluetooth.le.ScanSettings.Builder().setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_POWER).build()
            scanner?.startScan(null, settings, beaconCallback)
        }
    }

    /** 用户活动识别（步行/跑步/骑车/静止）：需要 ACTIVITY_RECOGNITION 与 Google Play 服务，失败就静默跳过。 */
    private fun startActivityRecognition() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !has(Manifest.permission.ACTIVITY_RECOGNITION)) return
        runCatching {
            val client = com.google.android.gms.location.ActivityRecognition.getClient(context)
            activityClient = client
            val intent = Intent(context, UserActivityReceiver::class.java)
            val pending = android.app.PendingIntent.getBroadcast(context, 7101, intent, android.app.PendingIntent.FLAG_MUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
            activityPending = pending
            client.requestActivityUpdates(60_000L, pending)
        }.onFailure { activityClient = null }
    }

    /** logcat 跟随：需要 READ_LOGS（只能 ADB 授予）；每行派发 logcat_line。 */
    private fun startLogcat() {
        if (!has(Manifest.permission.READ_LOGS)) return
        logcatProcess = runCatching {
            ProcessBuilder("logcat", "-v", "brief").redirectErrorStream(true).start().also { process ->
                Thread {
                    runCatching {
                        process.inputStream.bufferedReader().useLines { lines ->
                            lines.forEach { line -> if (running) dispatch(TriggerContextInfo("logcat_line", variables = mapOf("log_line" to line))) }
                        }
                    }
                }.start()
            }
        }.getOrNull()
    }

    fun stop() {
        if (!running) return
        running = false
        sensorManager.unregisterListener(sensorListener)
        sensorManager.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION)?.let { sensorManager.cancelTriggerSensor(motionTrigger, it) }
        runCatching { context.contentResolver.unregisterContentObserver(settingsObserver) }
        runCatching { context.contentResolver.unregisterContentObserver(photoObserver) }
        runCatching { context.contentResolver.unregisterContentObserver(smsObserver) }
        runCatching { (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).removePrimaryClipChangedListener(clipboardListener) }
        runCatching { (context.getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(locationListener) }
        handler.removeCallbacksAndMessages(null)
        runCatching { scanner?.stopScan(beaconCallback) }
        activityPending?.let { pending -> runCatching { activityClient?.removeActivityUpdates(pending) } }
        logcatProcess?.let { runCatching { it.destroy() } }
        logcatProcess = null
        synchronized(watchers) {
            watchers.forEach { it.stopWatching() }
            watchers.clear()
        }
    }

    private fun has(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun startLocation() {
        if (!has(Manifest.permission.ACCESS_FINE_LOCATION)) return
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val minutes = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).getInt("location_interval", 5).coerceAtLeast(1)
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) return
        runCatching {
            providers.forEach { manager.requestLocationUpdates(it, TimeUnit.MINUTES.toMillis(minutes.toLong()), 100f, locationListener, Looper.getMainLooper()) }
        }
    }

    private fun dispatchCell() {
        if (!has(Manifest.permission.ACCESS_FINE_LOCATION) || !has(Manifest.permission.READ_PHONE_STATE)) return
        val id = runCatching {
            val telephony = context.getSystemService(android.telephony.TelephonyManager::class.java)
            when (val info = telephony.allCellInfo?.firstOrNull { it.isRegistered }) {
                is android.telephony.CellInfoGsm -> info.cellIdentity.cid
                is android.telephony.CellInfoLte -> info.cellIdentity.ci
                is android.telephony.CellInfoWcdma -> info.cellIdentity.cid
                else -> null
            }?.toString()
        }.getOrNull() ?: return
        dispatch(TriggerContextInfo("cell_tower", variables = mapOf("cell_id" to id)))
    }

    private fun checkCalendar() {
        if (!has(Manifest.permission.READ_CALENDAR)) return
        val now = System.currentTimeMillis()
        val window = now + TimeUnit.MINUTES.toMillis(10)
        val upcoming = runCatching {
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            android.content.ContentUris.appendId(builder, now)
            android.content.ContentUris.appendId(builder, window)
            context.contentResolver.query(builder.build(), arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN), null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { cursor ->
                val result = ArrayList<Pair<String, Long>>()
                while (cursor.moveToNext()) result += cursor.getString(0).orEmpty() to cursor.getLong(1)
                result
            }.orEmpty()
        }.getOrNull().orEmpty()
        val signature = upcoming.map { it.first to it.second }.toSet()
        val fresh = signature.filter { it !in lastEventStarts.entries.map { e -> e.key to e.value } }
        lastEventStarts = upcoming.associate { it.first to it.second }
        fresh.forEach { (title, begin) ->
            if (begin - now <= TimeUnit.MINUTES.toMillis(10)) dispatch(TriggerContextInfo("calendar_event", variables = mapOf("event_title" to title, "event_start" to begin.toString())))
        }
    }

    private fun checkMedia() {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        val active = runCatching { audio.isMusicActive }.getOrDefault(false)
        if (lastMusicActive != null && lastMusicActive != active) dispatch(TriggerContextInfo("music_active", variables = mapOf("music_active" to active.toString())))
        lastMusicActive = active
        val track = NotificationMonitor.currentTrack
        if (track != null && track != lastTrack) {
            lastTrack = track
            dispatch(TriggerContextInfo("media_track_changed", variables = mapOf("track" to track)))
        }
    }

    /** 宏里的「文件变化」触发器各自监听一个路径；路径集合变了就重建观察者。 */
    private fun reconcileFileWatchers() {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val paths = macrosProvider().orEmpty()
            .flatMap { it.triggers }
            .filter { it.enabled && it.typeId == "file_changed" }
            .map { trigger ->
                val raw = trigger.string("path").trim()
                val file = if (File(raw).isAbsolute) File(raw) else File(base, raw)
                file.absolutePath
            }
            .toSet()
        if (paths == watchedPaths) return
        watchedPaths = paths
        synchronized(watchers) {
            watchers.forEach { it.stopWatching() }
            watchers.clear()
            paths.forEach { path ->
                runCatching {
                    // 目标还不存在时 inotify 挂不上（模拟器实测：先配触发器再创建文件，永远收不到）：改盯最近存在的祖先目录，按文件名过滤
                    val target = File(path)
                    val watched = if (target.exists()) target else nearestExistingAncestor(target, base)
                    val filtered = watched.absolutePath != target.absolutePath
                    val observer = object : android.os.FileObserver(watched.absolutePath, FileObserver.CREATE or FileObserver.MOVED_TO or FileObserver.MODIFY or FileObserver.DELETE or FileObserver.CLOSE_WRITE) {
                        override fun onEvent(event: Int, p: String?) {
                            if (filtered && (p == null || !p.endsWith(target.name))) return
                            dispatch(TriggerContextInfo("file_changed", variables = mapOf("file_path" to path, "file_name" to (p ?: target.name))))
                        }
                    }
                    observer.startWatching()
                    watchers += observer
                }
            }
        }
    }

    /** 应用外部文件目录下的缺失路径直接创建父目录；其他位置往上找到第一个存在的祖先。 */
    private fun nearestExistingAncestor(target: File, base: File): File {
        val parent = target.parentFile ?: return target
        if (target.absolutePath.startsWith(base.absolutePath)) {
            parent.mkdirs()
            if (parent.exists()) return parent
        }
        var current = parent
        while (current != null && !current.exists()) current = current.parentFile
        return current ?: target
    }

    /** Open-Meteo 免费接口（无需密钥）：按最近定位取当前天气，失败保留旧缓存。 */
    private fun refreshWeather() {
        val location = runCatching {
            if (!has(Manifest.permission.ACCESS_FINE_LOCATION)) return
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            manager.getProviders(true).mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        }.getOrNull() ?: return
        val url = "https://api.open-meteo.com/v1/forecast?latitude=${location.latitude}&longitude=${location.longitude}&current=temperature_2m,relative_humidity_2m,wind_speed_10m,precipitation,weather_code&wind_speed_unit=kmh"
        val text = runCatching {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }.getOrNull() ?: return
        runCatching {
            val current = JSONObject(text).getJSONObject("current")
            WeatherCache.update(
                mapOf(
                    "temperature" to current.optDouble("temperature_2m").toString(),
                    "humidity" to current.optDouble("relative_humidity_2m").toString(),
                    "wind_speed" to current.optDouble("wind_speed_10m").toString(),
                    "precipitation" to current.optDouble("precipitation").toString(),
                    "weather_code" to current.optInt("weather_code").toString(),
                ),
            )
            handler.post { dispatch(TriggerContextInfo("weather_check", variables = WeatherCache.values)) }
        }
    }
}

/** ActivityRecognition 回调接收器：把活动类型翻成 user_activity 事件。 */
class UserActivityReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = com.google.android.gms.location.ActivityRecognitionResult.extractResult(intent) ?: return
        val activity = result.mostProbableActivity ?: return
        val name = when (activity.type) {
            com.google.android.gms.location.DetectedActivity.STILL -> "still"
            com.google.android.gms.location.DetectedActivity.ON_FOOT, com.google.android.gms.location.DetectedActivity.WALKING -> "on_foot"
            com.google.android.gms.location.DetectedActivity.RUNNING -> "running"
            com.google.android.gms.location.DetectedActivity.ON_BICYCLE -> "on_bicycle"
            com.google.android.gms.location.DetectedActivity.IN_VEHICLE -> "in_vehicle"
            com.google.android.gms.location.DetectedActivity.TILTING -> "tilting"
            else -> "unknown"
        }
        AppGraph.graph(context).dispatch(TriggerContextInfo("user_activity", variables = mapOf("activity" to name, "confidence" to activity.confidence.toString())))
    }
}
