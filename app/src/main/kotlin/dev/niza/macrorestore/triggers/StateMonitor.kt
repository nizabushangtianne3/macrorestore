package dev.niza.macrorestore.triggers

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.provider.Telephony
import androidx.core.content.ContextCompat
import dev.niza.macrorestore.common.SettingIO
import dev.niza.macrorestore.common.SettingKind
import dev.niza.macrorestore.common.SettingSpecs

/**
 * 设备状态的统一监听：Settings 三张表的观察者、系统广播、网络回调、相机/手电筒回调、传感器，
 * 统一翻译成 `state_changed`（变量 setting、value）派发给引擎；数值/传感器类每分钟再派发一次 `state_tick`。
 * 触发器匹配只在目录里做，这里不做判断。
 */
class StateMonitor(private val context: Context, private val dispatch: (TriggerContextInfo) -> Unit) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val lastValues = HashMap<String, String?>()
    private var lastIp: String? = null
    private var ipBaselineSet = false
    private var ticker: Runnable? = null
    private val refreshRunnable = Runnable { refreshAll() }
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var receiver: BroadcastReceiver? = null
    private val observers = ArrayList<ContentObserver>()
    private val unavailableCameras = HashSet<String>()

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_PROXIMITY -> {
                    val centimetres = event.values.firstOrNull()
                    proximityCm = centimetres
                    proximityNear = centimetres?.let { it < event.sensor.maximumRange / 2 }
                }
                Sensor.TYPE_LIGHT -> lightLux = event.values.firstOrNull()?.toInt()
                Sensor.TYPE_ACCELEROMETER -> {
                    val x = event.values.getOrNull(0) ?: 0f
                    val y = event.values.getOrNull(1) ?: 0f
                    val z = event.values.getOrNull(2) ?: 0f
                    faceUp = z > 0
                    landscape = kotlin.math.abs(x) > kotlin.math.abs(y)
                }
                36 -> foldAngle = event.values.firstOrNull()?.toInt() // Sensor.TYPE_HINGE_ANGLE，API 30 常量值 36
            }
            if (event.sensor.type == Sensor.TYPE_PROXIMITY || event.sensor.type == Sensor.TYPE_LIGHT || event.sensor.type == Sensor.TYPE_ACCELEROMETER || event.sensor.type == 36) {
                refreshSensorDerived()
                sensorChanged(dispatch)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun start() {
        val resolver = context.contentResolver
        refreshRequest = { mainHandler.post { refreshSoon(0L) } }
        sensorRefreshRequest = { mainHandler.post { refreshSensorDerived() } }
        val observer = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean, uri: android.net.Uri?) {
                refreshSoon(400L)
            }
        }
        observers += observer
        listOf(Settings.System.CONTENT_URI, Settings.Secure.CONTENT_URI, Settings.Global.CONTENT_URI).forEach { resolver.registerContentObserver(it, true, observer) }

        receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                        dispatch(TriggerContextInfo("system_time_changed", variables = mapOf("new_time" to System.currentTimeMillis().toString())))
                        refreshAll()
                    }
                    "android.os.action.DEVICE_IDLE_MODE_CHANGED" -> {
                        val idle = (context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isDeviceIdleMode
                        if (idle) dispatch(TriggerContextInfo("device_idle"))
                        refreshAll()
                    }
                    Intent.ACTION_AIRPLANE_MODE_CHANGED, Intent.ACTION_DOCK_EVENT, Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_OFF, Intent.ACTION_SCREEN_ON,
                    Intent.ACTION_HEADSET_PLUG, "android.app.action.NIGHT_MODE", "android.os.action.POWER_SAVE_WHITELIST_CHANGED",
                    // 省电模式开关（MacroDroid 的 BatterySaverTriggerReceiver 盯的就是这条）：状态触发器立即重评，不等 5 秒轮询
                    "android.os.action.POWER_SAVE_MODE_CHANGED",
                    "android.net.conn.TETHER_STATE_CHANGED" -> refreshAll()
                    // WiFi 热点开关（Android 10+ 普通应用只能收这条广播，开关要走系统面板/root）；StateMonitor.hotspotOn 原来只有声明没人赋值
                    "android.net.wifi.WIFI_AP_STATE_CHANGED" -> {
                        hotspotOn = runCatching { intent.getIntExtra("wifi_ap_state", 0) == 13 }.getOrDefault(false) // WifiManager.WIFI_AP_STATE_ENABLED
                        refreshAll()
                    }
                    Telephony.Sms.Intents.SMS_RECEIVED_ACTION -> Unit
                }
            }
        }.also {
            ContextCompat.registerReceiver(context, it, IntentFilter().apply {
                addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED); addAction(Intent.ACTION_DOCK_EVENT); addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_HEADSET_PLUG); addAction("android.app.action.NIGHT_MODE"); addAction("android.os.action.DEVICE_IDLE_MODE_CHANGED")
                addAction("android.os.action.POWER_SAVE_MODE_CHANGED")
                addAction("android.net.conn.TETHER_STATE_CHANGED")
                addAction("android.net.wifi.WIFI_AP_STATE_CHANGED")
            }, ContextCompat.RECEIVER_EXPORTED)
        }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refreshSoon()
            override fun onLost(network: Network) = refreshSoon()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refreshSoon()
        }.also { cm.registerNetworkCallback(NetworkRequest.Builder().build(), it) }

        val camera = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        camera.registerTorchCallback(object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                torchOn = enabled
                refreshSoon()
            }
        }, mainHandler)
        camera.registerAvailabilityCallback(object : CameraManager.AvailabilityCallback() {
            override fun onCameraAvailable(cameraId: String) {
                unavailableCameras.remove(cameraId)
                updateCamera()
            }

            override fun onCameraUnavailable(cameraId: String) {
                unavailableCameras.add(cameraId)
                updateCamera()
            }
        }, mainHandler)

        registerSensor(Sensor.TYPE_PROXIMITY)
        registerSensor(Sensor.TYPE_LIGHT)
        registerSensor(Sensor.TYPE_ACCELEROMETER)
        sensorManager.getDefaultSensor(36)?.let { sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_NORMAL) }

        refreshAll()
        ticker = object : Runnable {
            override fun run() {
                SettingSpecs.polled.forEach { spec -> refresh(spec.id) }
                mainHandler.postDelayed(this, 60_000L)
            }
        }.also { mainHandler.postDelayed(it, 60_000L) }
        // 开关类里没有设置表观察者的（通话中、已锁定、自动同步、扬声器、铃声模式…）只在别的事件碰巧触发 refreshAll 时才会被评估，
        // 模拟器实测这些状态触发器因此永远不响；每 5 秒把开关类都读一遍（都是内存/系统服务读取，很便宜）。
        // 音量四路是 AudioManager 读取、没有观察者可注册，也放进快轮询（原来只在 60 秒轮询里评估）。
        quickTicker = object : Runnable {
            override fun run() {
                SettingSpecs.all.filter { it.id in quickPollIds }.forEach { spec -> refresh(spec.id) }
                mainHandler.postDelayed(this, 5_000L)
            }
        }.also { mainHandler.postDelayed(it, 5_000L) }
    }

    private val quickPollIds: Set<String> = SettingSpecs.all.filter { it.kind == SettingKind.Toggle && it.id !in SettingSpecs.polled.map { p -> p.id } }.map { it.id }.toSet() +
        setOf("volume_ring", "volume_notification", "volume_alarm", "volume_media")

    fun stop() {
        observers.forEach { runCatching { context.contentResolver.unregisterContentObserver(it) } }
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        networkCallback?.let { runCatching { (context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(it) } }
        runCatching { sensorManager.unregisterListener(sensorListener) }
        ticker?.let { mainHandler.removeCallbacks(it) }
        quickTicker?.let { mainHandler.removeCallbacks(it) }
        quickTicker = null
        mainHandler.removeCallbacks(refreshRunnable)
        ticker = null
        refreshRequest = null
        sensorRefreshRequest = null
    }

    private var quickTicker: Runnable? = null

    /**
     * 传感器派生的几个状态（光线/距离/加速度/横竖屏/朝向/折叠角）原来只在 60 秒轮询里评估，传感器变了要等最长一分钟
     * 「变为横屏」才响（模拟器实测）；传感器事件来了就立刻按 lastValues 去重重评，这几个都只是读内存变量，很便宜。
     */
    private fun refreshSensorDerived() {
        SENSOR_DERIVED_STATES.forEach { id -> runCatching { refresh(id) } }
    }

    private fun registerSensor(type: Int) {
        sensorManager.getDefaultSensor(type)?.let { sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    private fun updateCamera() {
        // 相机占用没有公开查询 API：AvailabilityCallback 在有应用占用相机时回调 onCameraUnavailable，这里用「有相机不可用」近似
        cameraInUse = unavailableCameras.isNotEmpty()
        refreshSoon()
    }

    private fun refreshSoon(delayMs: Long = 600L) {
        mainHandler.removeCallbacks(refreshRunnable)
        mainHandler.postDelayed({ refreshAll() }, delayMs)
    }

    private fun refreshAll() {
        // 单个设置读不到（权限/设备不支持）不能拖累后面的设置项
        SettingSpecs.all.forEach { spec -> runCatching { refresh(spec.id) } }
        val ip = SettingIO.read(context, "ip_address_full")
        if (ipBaselineSet && ip != lastIp) {
            dispatch(TriggerContextInfo("network_changed", variables = mapOf("ip" to ip.orEmpty(), "previous_ip" to lastIp.orEmpty())))
        }
        lastIp = ip
        ipBaselineSet = true
    }

    private fun refresh(id: String) {
        val value = SettingIO.read(context, id)
        val previous = lastValues[id]
        lastValues[id] = value
        if (previous != null && previous != value) {
            dispatch(TriggerContextInfo("state_changed", variables = mapOf("setting" to id, "value" to value.orEmpty(), "previous_value" to previous)))
        }
    }

    companion object {
        /** 其他组件（SettingIO 写入、CallMonitor 状态变化）请求尽快重评一遍状态；start() 后才有效。 */
        @Volatile
        private var refreshRequest: (() -> Unit)? = null

        fun requestRefresh() { refreshRequest?.invoke() }

        /** ExtraMonitors 的加速度监听更新 StateMonitor.acceleration 后，经 sensorChanged 请求重评传感器派生状态。 */
        @Volatile
        private var sensorRefreshRequest: (() -> Unit)? = null

        private val SENSOR_DERIVED_STATES = listOf("proximity", "light_level", "acceleration", "orientation", "face", "fold_angle")

        @Volatile var torchOn = false
        @Volatile var cameraInUse = false
        @Volatile var hotspotOn = false
        /** 蜂窝服务是否在网（STATE_IN_SERVICE）；null = 电话服务还没回调过。CallMonitor 更新。 */
        @Volatile var signalInService: Boolean? = null
        @Volatile var cellType = "unknown"
        @Volatile var lightLux: Int? = null

        /** 加速度模长（m/s²），ExtraMonitors 持续更新；传感器触发器用。 */
        @Volatile var acceleration: Double? = null
        /** 距离传感器原始读数（厘米）；「传感器高于/低于」触发器的距离阈值用。 */
        @Volatile var proximityCm: Float? = null
        @Volatile var proximityNear: Boolean? = null
        @Volatile var landscape: Boolean? = null
        @Volatile var faceUp: Boolean? = null
        @Volatile var foldAngle: Int? = null

        private var lastLightSent: Int? = null
        private var lastProximitySent: Float? = null
        private var lastAccelerationSent: Double? = null
        private var lastSensorDispatchAt = 0L

        /**
         * 传感器数值变了就派发 `sensor_changed`（带原始读数 light_level / proximity / acceleration），「传感器高于/低于」触发器据此做边沿判断。
         * 光线/距离来自本类监听，加速度来自 ExtraMonitors 的监听，都调这里。距离是二值型传感器、只在变化时来事件，所以距离变化一定派发；
         * 其余按 250 ms 节流，加速度要差 0.5 m/s² 以上才算变化（重力抖动不至于刷屏）。
         */
        fun sensorChanged(dispatch: (TriggerContextInfo) -> Unit) {
            val light = lightLux
            val proximity = proximityCm
            val accelerationNow = acceleration
            val proximityChanged = proximity != null && proximity != lastProximitySent
            val lightChanged = light != null && light != lastLightSent
            val accelerationChanged = accelerationNow != null && (lastAccelerationSent == null || Math.abs(accelerationNow - lastAccelerationSent!!) > 0.5)
            if (!proximityChanged && !lightChanged && !accelerationChanged) return
            val now = android.os.SystemClock.uptimeMillis()
            if (!proximityChanged && now - lastSensorDispatchAt < 250) return
            lastSensorDispatchAt = now
            lastLightSent = light
            lastProximitySent = proximity
            if (accelerationChanged) lastAccelerationSent = accelerationNow
            sensorRefreshRequest?.invoke()
            dispatch(
                TriggerContextInfo(
                    "sensor_changed",
                    variables = mapOf(
                        "light_level" to (light ?: -1).toString(),
                        "proximity" to (proximity ?: -1f).toInt().toString(),
                        "acceleration" to (accelerationNow ?: -1.0).let { "%.1f".format(it) },
                    ),
                ),
            )
        }

        fun setTorch(context: Context, on: Boolean): String? {
            return try {
                val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val id = manager.cameraIdList.firstOrNull { camera -> manager.getCameraCharacteristics(camera).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
                    ?: return "设备没有闪光灯"
                manager.setTorchMode(id, on)
                null
            } catch (e: SecurityException) {
                "缺少相机权限（手电筒需要）"
            }
        }
    }
}
