package dev.niza.macrorestore.service

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.media.AudioManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationManagerCompat
import dev.niza.macrorestore.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import dev.niza.macrorestore.R
import dev.niza.macrorestore.triggers.TriggerContextInfo
import dev.niza.macrorestore.notification.NotificationChannels
import dev.niza.macrorestore.triggers.CallMonitor
import dev.niza.macrorestore.triggers.SystemEventReceiver
import dev.niza.macrorestore.ui.MainActivity

/**
 * 引擎常驻的前台服务：挂一条低优先级通知把进程留住，并在存活期间注册动态监听
 * （屏幕/电源/耳机/蓝牙/飞行模式/电量、通话状态、WiFi 连接变化）。清单里登记的接收器不依赖它。
 */
class MacroService : android.app.Service() {
    private var receiver: SystemEventReceiver? = null
    private var callMonitor: CallMonitor? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var stateMonitor: dev.niza.macrorestore.triggers.StateMonitor? = null
    private var extraMonitors: dev.niza.macrorestore.triggers.ExtraMonitors? = null
    private var recordingCallback: AudioManager.AudioRecordingCallback? = null
    private val dataSmsReceivers = ArrayList<BroadcastReceiver>()
    private val pebbleReceivers = ArrayList<Pair<String, BroadcastReceiver>>()
    private var pebbleUuids: Set<String> = emptySet()
    private val intentReceivers = ArrayList<BroadcastReceiver>()
    private var intentActions: Set<String> = emptySet()
    private var bluetoothDeviceReceiver: BroadcastReceiver? = null
    private var widgetScope: kotlinx.coroutines.CoroutineScope? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        val graph = AppGraph.graph(this)
        receiver = SystemEventReceiver(graph::dispatch).also { it.register(this) }
        // StateMonitor 先起：它的首次 refreshAll 给各状态读基线，之后电话/传感器回调经 requestRefresh 才能构成边沿
        stateMonitor = dev.niza.macrorestore.triggers.StateMonitor(this, graph::dispatch).also { it.start() }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
            callMonitor = CallMonitor(getSystemService(TelephonyManager::class.java), graph::dispatch).also { it.start() }
        }
        registerWifiCallback(graph)
        startExtraMonitors(graph)
        startRecordingCallback(graph)
        startWebhookServer()
        registerDataSmsReceivers(graph)
        registerPebbleReceivers(graph)
        registerIntentReceivers(graph)
        registerBluetoothDeviceReceiver(graph)
        dev.niza.macrorestore.common.ShizukuBridge.start(this, graph::dispatch)
        // 宏跑完就刷新小部件上的「上次运行」
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        widgetScope = scope
        scope.launch {
            // 宏列表一变就重新对齐按配置动态注册的接收器（指定 Intent 广播 / 数据短信端口 / Pebble 消息），新增触发器不用重启服务
            graph.engine.macros.collect { registerIntentReceivers(graph); registerDataSmsReceivers(graph); registerPebbleReceivers(graph) }
        }
        scope.launch {
            var previous: Set<String> = emptySet()
            graph.engine.running.collect { now ->
                (previous - now).forEach { _ -> dev.niza.macrorestore.widget.MacroWidgetProvider.refreshAll(this@MacroService) }
                previous = now
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        // 再次 start 用于刷新常驻通知（「修改应用设置」改了文字/图标）
        startForegroundNotification()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        receiver?.let { runCatching { unregisterReceiver(it) } }
        callMonitor?.stop()
        networkCallback?.let { runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) } }
        stateMonitor?.stop()
        extraMonitors?.stop()
        widgetScope?.cancel()
        recordingCallback?.let { runCatching { getSystemService(AudioManager::class.java).unregisterAudioRecordingCallback(it) } }
        dataSmsReceivers.forEach { runCatching { unregisterReceiver(it) } }
        pebbleReceivers.forEach { runCatching { unregisterReceiver(it.second) } }
        intentReceivers.forEach { runCatching { unregisterReceiver(it) } }
        bluetoothDeviceReceiver?.let { runCatching { unregisterReceiver(it) } }
        super.onDestroy()
    }


    /** 摇晃/设置项/剪贴板/定位/基站/媒体/日历/文件/天气/指纹手势监听。 */
    private fun startExtraMonitors(graph: AppGraph) {
        extraMonitors = dev.niza.macrorestore.triggers.ExtraMonitors(this, graph::dispatch).also { monitors ->
            monitors.macrosProvider = { graph.engine.macros.value }
            monitors.start()
        }
    }

    /** 任何应用开始/停止用麦克风（系统回调，不需要权限）。 */
    private fun startRecordingCallback(graph: AppGraph) {
        val audio = getSystemService(AudioManager::class.java)
        val callback = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: MutableList<android.media.AudioRecordingConfiguration>?) {
                val active = !configs.isNullOrEmpty()
                graph.dispatch(TriggerContextInfo("microphone_recording", variables = mapOf("recording" to active.toString())))
            }
        }
        runCatching { audio.registerAudioRecordingCallback(callback, mainHandler) }
        recordingCallback = callback
    }

    /** Webhook 服务器：宏里有 webhook_received 触发器时才监听（默认 8089，可在应用设置里改端口 webhook_port）。 */
    private fun startWebhookServer() {
        val port = getSharedPreferences("app_settings", MODE_PRIVATE).getInt("webhook_port", 8089)
        WebhookServer.start(this, port)
    }

    /** 数据短信接收器按端口动态注册：宏里的 data_sms_received 触发器各对应一个端口。 */
    private fun registerDataSmsReceivers(graph: AppGraph) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) return
        dataSmsReceivers.forEach { runCatching { unregisterReceiver(it) } }
        dataSmsReceivers.clear()
        val ports = graph.engine.macros.value.flatMap { it.triggers }.filter { it.enabled && it.typeId == "data_sms_received" }
            .mapNotNull { it.config["port"]?.toIntOrNull() }.distinct()
        ports.forEach { port ->
            val receiver = dev.niza.macrorestore.triggers.DataSmsReceiver()
            runCatching {
                // Android 14+ 目标应用注册非纯系统广播的过滤器必须带 exported 标志（否则 SecurityException）
                ContextCompat.registerReceiver(this, receiver, IntentFilter("android.intent.action.DATA_SMS_RECEIVED").apply {
                    addDataScheme("sms")
                }, ContextCompat.RECEIVER_EXPORTED)
                dataSmsReceivers += receiver
            }
        }
    }

    /**
     * Pebble AppMessage：每个配置了的 UUID 一个动态接收器（PebbleKit 的 action 是 RECEIVE_<uuid>）。
     * 原来只在 onCreate 注册一次且塞进 dataSmsReceivers，紧接着 registerDataSmsReceivers 清列表时把它注销了（扫测抓到：广播入队 0 个接收器）；
     * 现在独立列表、按 UUID 集合去重，宏列表变化时重注册。
     */
    private fun registerPebbleReceivers(graph: AppGraph) {
        val wanted = graph.engine.macros.value.flatMap { it.triggers }.filter { it.enabled && it.typeId == "pebble_message" }
            .mapNotNull { it.config["uuid"]?.trim()?.takeIf { uuid -> uuid.isNotEmpty() } }
            .distinct()
            .toSet()
        if (wanted == pebbleUuids) return
        pebbleReceivers.forEach { runCatching { unregisterReceiver(it.second) } }
        pebbleReceivers.clear()
        pebbleUuids = wanted
        wanted
            .forEach { uuid ->
                runCatching {
                    val receiver = dev.niza.macrorestore.triggers.PebbleMessageReceiver()
                    // Pebble 应用发的自定义广播不是系统广播，Android 14+（targetSdk≥34）必须声明导出，否则注册抛 SecurityException
                    androidx.core.content.ContextCompat.registerReceiver(this, receiver, IntentFilter("com.getpebble.action.RECEIVE_$uuid"), androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
                    pebbleReceivers += uuid to receiver
                }
            }
    }

    /** 「收到指定 Intent 广播」：Android 8+ 起清单接收器收不到隐式广播（模拟器 logcat：Background execution not allowed），按宏里配置的 action 动态注册。 */
    private fun registerIntentReceivers(graph: AppGraph) {
        val wanted = graph.engine.macros.value.flatMap { it.triggers }
            .filter { it.enabled && it.typeId == "intent_received" }
            .mapNotNull { it.config["action"]?.trim()?.takeIf { action -> action.isNotEmpty() } }
            .distinct()
            .toSet()
        if (wanted == intentActions) return
        intentReceivers.forEach { runCatching { unregisterReceiver(it) } }
        intentReceivers.clear()
        intentActions = wanted
        wanted.forEach { action ->
            runCatching {
                val receiver = dev.niza.macrorestore.triggers.IntentReceiver()
                androidx.core.content.ContextCompat.registerReceiver(this, receiver, IntentFilter(action), androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
                intentReceivers += receiver
            }
        }
    }

    /** 蓝牙设备 ACL 连接/断开（需要 BLUETOOTH_CONNECT 才拿得到设备名；拿不到时只派发地址）。 */
    private fun registerBluetoothDeviceReceiver(graph: AppGraph) {
        val receiver = dev.niza.macrorestore.triggers.BluetoothDeviceReceiver(graph::dispatch)
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(this, receiver, IntentFilter(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED).apply { addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED) }, androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
            bluetoothDeviceReceiver = receiver
        }
    }

    private fun startForegroundNotification() {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, MacroService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val prefs = getSharedPreferences("app_settings", MODE_PRIVATE)
        val text = prefs.getString("service_notification_text", null) ?: getString(R.string.service_notification_text)
        val icon = if (prefs.getString("status_bar_icon", "default") == "alt") R.drawable.ic_stat_macro_alt else R.drawable.ic_stat_macro
        val notification = NotificationCompat.Builder(this, NotificationChannels.SERVICE)
            .setSmallIcon(icon)
            .setContentTitle(getString(R.string.service_notification_title))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "停止引擎", stop)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun registerWifiCallback(graph: AppGraph) {
        val manager = getSystemService(ConnectivityManager::class.java)
        // registerNetworkCallback 会对当前已满足条件的网络立刻回调一次 onAvailable：这是「现状」不是「变化」。
        // 原版 WifiConnectionTriggerReceiver 只收网络状态变化广播，开机不会触发；这里先记下注册前的连接状态，首个回调与之相同就不派发，否则 WiFi 连着时每次开机都误触发「WiFi 已连接」
        // 基线按「有没有 WiFi 网络」判（与回调的触发条件一致），不能按默认网络判：没有外网的 WiFi 不会成为默认网络，但回调照样会来
        @Suppress("DEPRECATION")
        var connectedAtRegistration: Boolean? = manager.allNetworks.any { network ->
            manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
        // 基线偶发读不到刚注册、还在校验的 WiFi 网络（Android 15 模拟器审计抓到一次）：注册后 3 秒内的首个回调就是系统补发的现状（主线程启动期拥堵时回调可能排队），一并视为回放
        val registeredAt = android.os.SystemClock.elapsedRealtime()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                // 事件里明确带上连接状态：刚连上时 INTERNET 能力可能还没校验完，500 ms 后读实时状态会读成"未连接"（模拟器实测）
                val variables = mapOf("wifi_connected" to "true", "wifi_ssid" to (graph.state.wifiSsid() ?: ""))
                val replay = connectedAtRegistration == true || android.os.SystemClock.elapsedRealtime() - registeredAt < WIFI_REPLAY_WINDOW_MS
                connectedAtRegistration = null
                mainHandler.postDelayed({ if (!replay) graph.dispatch(TriggerContextInfo("wifi_state", variables = variables)) }, 500L)
            }

            override fun onLost(network: Network) {
                mainHandler.postDelayed({ graph.dispatch(TriggerContextInfo("wifi_state", variables = mapOf("wifi_connected" to "false"))) }, 1_500L)
            }
        }
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        manager.registerNetworkCallback(request, callback)
        networkCallback = callback
    }

    companion object {
        const val ACTION_STOP = "dev.niza.macrorestore.STOP_ENGINE"
        private const val NOTIFICATION_ID = 1
        private const val WIFI_REPLAY_WINDOW_MS = 3_000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, MacroService::class.java))
        }
    }
}
