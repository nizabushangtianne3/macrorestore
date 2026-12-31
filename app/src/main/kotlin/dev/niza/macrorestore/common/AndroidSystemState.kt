package dev.niza.macrorestore.common

import android.app.usage.UsageStatsManager
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.PowerManager
import android.provider.Settings
import dev.niza.macrorestore.triggers.AccessibilityMonitor

/** core 的 [SystemState] 在 Android 上的实现：每个属性只读一次系统服务，供触发器匹配与约束求值。 */
class AndroidSystemState(private val context: Context) : SystemState {
    private val batteryManager = context.getSystemService(BatteryManager::class.java)
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    override fun now(): Long = System.currentTimeMillis()

    override fun batteryPercent(): Int {
        val level = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (level in 0..100) return level
        val sticky = stickyBattery() ?: return 100
        val raw = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        return if (raw >= 0 && scale > 0) raw * 100 / scale else 100
    }

    override fun isCharging(): Boolean {
        val status = stickyBattery()?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: return false
        return status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    }

    override fun isScreenOn(): Boolean = powerManager.isInteractive

    override fun isWifiConnected(): Boolean {
        val network = connectivity.activeNetwork ?: return false
        val caps = connectivity.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    override fun wifiSsid(): String? = runCatching {
        wifi.connectionInfo?.ssid?.removeSurrounding("\"")?.takeIf { it.isNotEmpty() && it != "<unknown ssid>" }
    }.getOrNull()

    override fun isBluetoothEnabled(): Boolean = runCatching { BluetoothAdapter.getDefaultAdapter()?.isEnabled == true }.getOrNull() == true

    override fun isAirplaneMode(): Boolean =
        Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0

    @Suppress("DEPRECATION")
    override fun isHeadphonesConnected(): Boolean {
        val types = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLE_HEADSET,
        )
        return audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in types }
    }

    /** 前台包名：优先无障碍服务看到的最后一个窗口；没开无障碍时退回到最近使用记录（需要使用情况访问权限）。 */
    override fun foregroundPackage(): String? = AccessibilityMonitor.lastForegroundPackage ?: recentPackageFromUsageStats()

    override fun settingValue(id: String): String? = SettingIO.read(context, id)

    /** 宏状态由 AppGraph 注入（引擎持有宏列表与运行集合）；没有注入时返回 null。 */
    @Volatile
    var macrosProvider: (() -> List<dev.niza.macrorestore.macro.Macro>?) = { null }

    @Volatile
    var runningProvider: ((String) -> Boolean)? = null

    override fun macroState(macroId: String): Pair<Boolean, Boolean>? {
        val macro = macrosProvider()?.firstOrNull { it.id == macroId } ?: return null
        return macro.enabled to (runningProvider?.invoke(macroId) == true)
    }

    @Volatile
    var pausedProvider: (() -> Boolean)? = null

    override fun enginePaused(): Boolean = pausedProvider?.invoke() == true

    private fun recentPackageFromUsageStats(): String? {
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val stats = runCatching { manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 60_000, now) }.getOrNull() ?: return null
        return stats.filter { it.lastTimeUsed > 0 && it.packageName != context.packageName }
            .maxByOrNull { it.lastTimeUsed }?.packageName
    }

    private fun stickyBattery(): Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
}
