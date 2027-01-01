package dev.niza.macrorestore.common

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.telephony.TelephonyManager
import android.hardware.SensorManager
import android.hardware.camera2.CameraManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.niza.macrorestore.triggers.StateMonitor
import java.net.NetworkInterface

/**
 * [SettingSpec] 在 Android 上的读写。读不到（权限、系统版本、硬件）返回 null；写失败抛 SecurityException 或返回 false，
 * 调用方把原因写进日志，不假装成功。传感器、手电筒、相机、信号由 [StateMonitor] 持续更新，这里只取快照。
 */
object SettingIO {
    fun read(context: Context, id: String): String? = runCatching { readUnsafe(context, id) }.getOrNull()

    @Suppress("DEPRECATION")
    private fun readUnsafe(context: Context, id: String): String? {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val resolver = context.contentResolver
        return when (id) {
            "wifi_enabled" -> wifi(context).isWifiEnabled.onOff()
            "data" -> telephony(context)?.isDataEnabled.onOff()
            "bluetooth" -> android.bluetooth.BluetoothAdapter.getDefaultAdapter()?.isEnabled.onOff()
            "airplane_mode" -> (Settings.Global.getInt(resolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1).onOff()
            "gps" -> (context.getSystemService(Context.LOCATION_SERVICE) as LocationManager).isProviderEnabled(LocationManager.GPS_PROVIDER).onOff()
            "location_mode" -> {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                val mode = runCatching { Settings.Secure.getInt(resolver, Settings.Secure.LOCATION_MODE, -1) }.getOrDefault(-1)
                when {
                    mode == 0 -> "off"
                    mode == 1 -> "device"
                    mode == 2 -> "battery"
                    mode == 3 -> "high"
                    else -> {
                        val gpsOn = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                        val netOn = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                        when {
                            gpsOn && netOn -> "high"
                            gpsOn -> "device"
                            netOn -> "battery"
                            else -> "off"
                        }
                    }
                }
            }
            "hotspot" -> StateMonitor.hotspotOn.onOff()
            "nfc" -> (NfcAdapter.getDefaultAdapter(context)?.isEnabled == true).onOff()
            "roaming" -> telephony(context)?.isNetworkRoaming.onOff()
            "vpn" -> networkTransport(context).let { if (it == "vpn") "on" else "off" }
            // 蜂窝信号按「服务是否在网」判（原版 SignalOnOffTrigger 同），不按信号强度等级：飞行模式下电话服务不发强度回调，等级会停在最后的值上。
            // 电话服务还没回调过时读数是「未知」要返回 null：StateMonitor 首读只建基线，否则 CallMonitor 一启动就从假「关」变「开」，每次开机误触发「蜂窝信号开启」
            "signal" -> StateMonitor.signalInService?.onOff()
            "network_transport" -> networkTransport(context)
            // 蜂窝网络制式：按电话服务上报的网络类型实时映射（原来读 StateMonitor.cellType，而它只有声明没人赋值，永远是「未知」）
            "cell_type" -> cellTypeName(telephony(context)?.let { telephony -> runCatching { telephony.networkType }.getOrDefault(0) } ?: 0)
            "data_used" -> DataUsage.mbThisMonth(context)?.toString()
            "ip_address_full" -> currentIpv4(context)
            "battery_saver" -> (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode.onOff()
            "battery_temperature" -> context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)?.takeIf { it != Int.MIN_VALUE }?.div(10)?.toString()
            // 这两个键在 Android 10+ 都搬家了：stay_on_while_plugged_in 在 Global（System 表只剩只读旧值，logcat 会提示 has moved），
            // 息屏显示是 Secure 的 doze_always_on；原来读的键在设备上永远不变（模拟器扫测抓到）
            // Android 10 起在 Global 表，旧设备在 System 表。原来把 System 读数当 getInt 的默认值，Kotlin 会先急切求值，
            // 每次重评都读一遍 System 表并打一条「has moved to Global」警告（Android 15 模拟器 logcat 刷屏）
            "stay_on" -> ((if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) Settings.Global.getInt(resolver, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, 0)
                else Settings.System.getInt(resolver, Settings.System.STAY_ON_WHILE_PLUGGED_IN, 0)) != 0).onOff()
            "ambient_display" -> ambientDisplayOn(resolver).onOff()
            "auto_rotate" -> (Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1).onOff()
            "auto_sync" -> android.content.ContentResolver.getMasterSyncAutomatically().onOff()
            "dark_theme" -> ((context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES).onOff()
            "auto_brightness" -> (Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC).onOff()
            "brightness" -> Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, -1).takeIf { it >= 0 }?.toString()
            "screen_timeout" -> Settings.System.getInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT, -1).takeIf { it >= 0 }?.div(1000)?.toString()
            "daydream" -> (Settings.Secure.getInt(resolver, "screensaver_enabled", 0) == 1).onOff()
            "torch" -> StateMonitor.torchOn.onOff()
            "camera_in_use" -> StateMonitor.cameraInUse.onOff()
            "device_locked" -> (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked.onOff()
            "in_call" -> (telephony(context)?.callState?.let { it != TelephonyManager.CALL_STATE_IDLE } == true).onOff()
            "headphones" -> audio.isWiredHeadsetOn.onOff()
            "usb_device" -> (context.getSystemService(Context.USB_SERVICE) as android.hardware.usb.UsbManager).deviceList.isNotEmpty().onOff()
            "dock" -> context.registerReceiver(null, IntentFilter(Intent.ACTION_DOCK_EVENT))?.getIntExtra(Intent.EXTRA_DOCK_STATE, 0).let { state ->
                when (state) {
                    1 -> "desk"
                    2 -> "car"
                    else -> "none"
                }
            }
            "ringer_mode" -> when (audio.ringerMode) {
                AudioManager.RINGER_MODE_SILENT -> "silent"
                AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
                else -> "normal"
            }
            "priority_mode" -> when ((context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).currentInterruptionFilter) {
                NotificationManager.INTERRUPTION_FILTER_NONE -> "none"
                NotificationManager.INTERRUPTION_FILTER_ALARMS -> "alarms"
                NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "priority"
                else -> "all"
            }
            "vibrate_when_ringing" -> (Settings.System.getInt(resolver, Settings.System.VIBRATE_WHEN_RINGING, 0) == 1).onOff()
            "speakerphone" -> audio.isSpeakerphoneOn.onOff()
            "time_since_boot" -> (SystemClock.elapsedRealtime() / 60_000L).toString()
            "volume_media" -> audio.percent(AudioManager.STREAM_MUSIC)
            "volume_ring" -> audio.percent(AudioManager.STREAM_RING)
            "volume_notification" -> audio.percent(AudioManager.STREAM_NOTIFICATION)
            "volume_alarm" -> audio.percent(AudioManager.STREAM_ALARM)
            "light_level" -> StateMonitor.lightLux?.roundTo10()?.toString()
            "acceleration" -> StateMonitor.acceleration?.let { "%.1f".format(it) }
            "proximity" -> StateMonitor.proximityNear?.let { if (it) "near" else "far" }
            "orientation" -> StateMonitor.landscape?.let { if (it) "landscape" else "portrait" }
            "face" -> StateMonitor.faceUp?.let { if (it) "up" else "down" }
            "fold_angle" -> StateMonitor.foldAngle?.roundTo5()?.toString()
            else -> null
        }
    }

    /** TelephonyManager 网络类型常量 → 2g/3g/4g/5g/unknown。 */
    fun cellTypeName(networkType: Int): String = when (networkType) {
        1, 2, 4, 7, 16, 17 -> "2g" // GPRS EDGE CDMA 1xRTT GSM TD_SCDMA
        3, 5, 6, 8, 9, 10, 12, 14, 15 -> "3g" // UMTS EVDO_0/A/B HSDPA HSUPA HSPA EHRPD HSPAP
        13, 19 -> "4g" // LTE LTE_CA
        20, 21 -> "5g" // NR NR_NSA
        else -> "unknown"
    }

    /** 返回 null 表示成功；否则是给用户看的失败原因。 */
    fun write(context: Context, id: String, value: String): String? {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val resolver = context.contentResolver
        return try {
            when (id) {
                "wifi_enabled" -> if (wifi(context).setWifiEnabled(value == "on")) null else "系统限制：Android 10+ 普通应用不能直接开关 WiFi"
                "bluetooth" -> {
                    val adapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter() ?: return "设备没有蓝牙"
                    if (value == "on") adapter.enable() else adapter.disable()
                    null
                }
                "airplane_mode" -> { Settings.Global.putInt(resolver, Settings.Global.AIRPLANE_MODE_ON, if (value == "on") 1 else 0); null }
                "gps", "location_mode" -> { Settings.Secure.putInt(resolver, Settings.Secure.LOCATION_MODE, if (id == "gps") (if (value == "on") 3 else 0) else locationModeCode(value)); null }
                "roaming" -> { Settings.Global.putInt(resolver, Settings.Global.DATA_ROAMING, if (value == "on") 1 else 0); null }
                "battery_saver" -> { Settings.Global.putInt(resolver, "low_power", if (value == "on") 1 else 0); null }
                "stay_on" -> { Settings.Global.putInt(resolver, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, if (value == "on") 7 else 0); null }
                "ambient_display" -> { Settings.Secure.putInt(resolver, "doze_always_on", if (value == "on") 1 else 0); null }
                "auto_rotate" -> { Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, if (value == "on") 1 else 0); null }
                "auto_sync" -> { android.content.ContentResolver.setMasterSyncAutomatically(value == "on"); null }
                "dark_theme" -> { Settings.Secure.putInt(resolver, "ui_night_mode", if (value == "on") 2 else 1); null }
                "auto_brightness" -> { Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, if (value == "on") 1 else 0); null }
                "brightness" -> { Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0); Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, value.toIntOrNull()?.coerceIn(0, 255) ?: 128); null }
                "screen_timeout" -> { Settings.System.putInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT, (value.toIntOrNull() ?: 60).coerceIn(5, 1800) * 1000); null }
                "daydream" -> { Settings.Secure.putInt(resolver, "screensaver_enabled", if (value == "on") 1 else 0); null }
                "torch" -> { StateMonitor.setTorch(context, value == "on") }
                "ringer_mode" -> {
                    audio.ringerMode = when (value) { "silent" -> AudioManager.RINGER_MODE_SILENT; "vibrate" -> AudioManager.RINGER_MODE_VIBRATE; else -> AudioManager.RINGER_MODE_NORMAL }
                    null
                }
                "priority_mode" -> {
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    if (!nm.isNotificationPolicyAccessGranted) return "需要授予「勿扰」权限"
                    nm.setInterruptionFilter(when (value) { "none" -> NotificationManager.INTERRUPTION_FILTER_NONE; "alarms" -> NotificationManager.INTERRUPTION_FILTER_ALARMS; "priority" -> NotificationManager.INTERRUPTION_FILTER_PRIORITY; else -> NotificationManager.INTERRUPTION_FILTER_ALL })
                    null
                }
                "vibrate_when_ringing" -> { Settings.System.putInt(resolver, Settings.System.VIBRATE_WHEN_RINGING, if (value == "on") 1 else 0); null }
                "speakerphone" -> { audio.isSpeakerphoneOn = value == "on"; null }
                "volume_media", "volume_ring", "volume_notification", "volume_alarm" -> {
                    val stream = when (id) { "volume_media" -> AudioManager.STREAM_MUSIC; "volume_ring" -> AudioManager.STREAM_RING; "volume_notification" -> AudioManager.STREAM_NOTIFICATION; else -> AudioManager.STREAM_ALARM }
                    audio.setStreamVolume(stream, audio.getStreamMaxVolume(stream) * (value.toIntOrNull() ?: 50).coerceIn(0, 100) / 100, 0)
                    null
                }
                else -> "状态「$id」不可写"
            }
        } catch (e: SecurityException) {
            if (id in SECURE_WRITES) "需要 ADB 授权 WRITE_SECURE_SETTINGS：adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS" else "权限不足：${e.message}"
        }.also { result ->
            // 写成功后让 StateMonitor 立刻重评（铃声模式/扬声器/自动同步这类没有设置表观察器的开关，不触发就永远等不到变化）
            if (result == null) dev.niza.macrorestore.triggers.StateMonitor.requestRefresh()
        }
    }

    /**
     * 息屏显示：三个世代的键（doze_always_on API 29+ / ambient_display_enable API 25–28 / ambient_display_enabled 更早）。
     * 原来三个键「或」起来：模拟器留着旧键 ambient_display_enabled=1 而 doze_always_on=0，状态就永远读成「开」，触发器再也没有边沿；
     * 改为新键存在就只认新键，没有才退回旧键。
     */
    private fun ambientDisplayOn(resolver: android.content.ContentResolver): Boolean {
        Settings.Secure.getString(resolver, "doze_always_on")?.let { return it == "1" }
        Settings.Secure.getString(resolver, "ambient_display_enable")?.let { return it == "1" }
        return Settings.Secure.getString(resolver, "ambient_display_enabled") == "1"
    }

    private val SECURE_WRITES = setOf("airplane_mode", "gps", "location_mode", "roaming", "battery_saver", "ambient_display", "auto_sync", "dark_theme", "daydream")

    private fun locationModeCode(value: String) = when (value) { "off" -> 0; "device" -> 1; "battery" -> 2; else -> 3 }

    private fun wifi(context: Context) = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private fun telephony(context: Context) = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    private fun Boolean?.onOff() = if (this == true) "on" else "off"

    private fun AudioManager.percent(stream: Int): String = if (getStreamMaxVolume(stream) == 0) "0" else (getStreamVolume(stream) * 100 / getStreamMaxVolume(stream)).toString()

    private fun Int.roundTo10() = (this / 10) * 10
    private fun Int.roundTo5() = (this / 5) * 5

    private fun networkTransport(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) } ?: return "none"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            else -> "none"
        }
    }

    private fun currentIpv4(context: Context): String? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val link = cm.getLinkProperties(cm.activeNetwork ?: return null) ?: return null
        return link.linkAddresses.firstOrNull { it.address is java.net.Inet4Address }?.address?.hostAddress
            ?: runCatching {
                NetworkInterface.getNetworkInterfaces().asSequence().filter { it.isUp && !it.isLoopback }
                    .flatMap { it.inetAddresses.asSequence() }.firstOrNull { it is java.net.Inet4Address && !it.isLoopbackAddress }?.hostAddress
            }.getOrNull()
    }
}

/** 本月流量（MB）：NetworkStatsManager 对全部 UID 汇总；没有权限或系统拒绝时返回 null。 */
object DataUsage {
    fun mbThisMonth(context: Context): Long? = runCatching {
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as android.app.usage.NetworkStatsManager
        val now = System.currentTimeMillis()
        val start = java.time.LocalDate.now().withDayOfMonth(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val bucket = nsm.querySummaryForDevice(android.net.ConnectivityManager.TYPE_MOBILE, null, start, now)
        val wifi = nsm.querySummaryForDevice(android.net.ConnectivityManager.TYPE_WIFI, null, start, now)
        ((bucket.rxBytes + bucket.txBytes + wifi.rxBytes + wifi.txBytes) / (1024 * 1024))
    }.getOrNull()
}
