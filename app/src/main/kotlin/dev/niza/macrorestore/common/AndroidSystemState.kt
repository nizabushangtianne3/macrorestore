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

    /** 优先用系统广播的电量（粘性 Intent）；`getIntProperty` 在部分设备/模拟器上不随系统状态刷新，只作兜底。 */
    override fun batteryPercent(): Int {
        val sticky = stickyBattery()
        val raw = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        if (raw >= 0 && scale > 0) return raw * 100 / scale
        val level = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return if (level in 0..100) level else 100
    }

    override fun isCharging(): Boolean {
        // 「电源已连接」按插着电源判（原版 PowerConnectedConstraint 同）：只看 status 在模拟器 dumpsys battery unplug 后仍是 CHARGING（2027-01-01 约束扫测抓到）；
        // 没带 plugged 的旧广播才退回 status
        val sticky = stickyBattery() ?: return false
        val plugged = sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        if (plugged >= 0) return plugged != 0
        val status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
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

    @Volatile
    var lastRunProvider: ((String) -> Long?)? = null


    override fun accessibilityServiceEnabled(): Boolean = AccessibilityMonitor.instance != null

    // pm disable-user 的状态是 DISABLED_USER（3）不是 DISABLED（2）：只排 DISABLED 会把用户禁用的应用判成「已启用」（2027-01-01 约束扫测抓到）
    override fun appEnabled(packageName: String): Boolean? =
        runCatching {
            val setting = context.packageManager.getApplicationEnabledSetting(packageName)
            setting != android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED && setting != android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER && setting != android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
        }.getOrNull()

    override fun appInstalled(packageName: String): Boolean? = runCatching { context.packageManager.getPackageInfo(packageName, 0); true }.getOrNull()

    override fun calendarBusy(): Boolean? {
        if (!has(android.Manifest.permission.READ_CALENDAR)) return null
        val now = System.currentTimeMillis()
        return runCatching {
            val builder = android.provider.CalendarContract.Instances.CONTENT_URI.buildUpon()
            android.content.ContentUris.appendId(builder, now - 60_000)
            android.content.ContentUris.appendId(builder, now + 60_000)
            context.contentResolver.query(builder.build(), arrayOf(android.provider.CalendarContract.Instances._ID), null, null, null)?.use { it.count > 0 }
        }.getOrNull()
    }

    override fun categoryEnabled(category: String): Boolean? =
        macrosProvider()?.filter { it.category == category }?.takeIf { it.isNotEmpty() }?.all { it.enabled }

    override fun cellTowerId(): String? {
        if (!has(android.Manifest.permission.ACCESS_FINE_LOCATION)) return null
        val telephony = context.getSystemService(android.telephony.TelephonyManager::class.java) ?: return null
        val info = runCatching { telephony.allCellInfo?.firstOrNull { it.isRegistered } }.getOrNull() ?: return null
        return runCatching {
            when (info) {
                is android.telephony.CellInfoGsm -> info.cellIdentity.cid
                is android.telephony.CellInfoLte -> info.cellIdentity.ci
                is android.telephony.CellInfoWcdma -> info.cellIdentity.cid
                else -> null
            }?.toString()
        }.getOrNull()
    }

    override fun clipboardText(): String? = runCatching {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
    }.getOrNull()

    override fun lastLocation(): Pair<Double, Double>? {
        if (!has(android.Manifest.permission.ACCESS_FINE_LOCATION)) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        val best = manager.getProviders(true).mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time } ?: return null
        return best.latitude to best.longitude
    }

    override fun isRooted(): Boolean? = java.io.File("/system/bin/su").exists() || java.io.File("/system/xbin/su").exists() || java.io.File("/sbin/su").exists()

    override fun adbGranted(): Boolean = has(android.Manifest.permission.WRITE_SECURE_SETTINGS)

    override fun keyboardVisible(): Boolean = AccessibilityMonitor.keyboardVisible

    override fun lastRunTime(macroId: String): Long? = lastRunProvider?.invoke(macroId)

    override fun launcherForeground(): Boolean {
        val foreground = foregroundPackage() ?: return false
        val home = context.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        return home != null && home == foreground
    }

    override fun microphoneRecording(): Boolean = runCatching { audio.activeRecordingConfigurations.isNotEmpty() }.getOrDefault(false)

    override fun musicActive(): Boolean = runCatching { audio.isMusicActive }.getOrDefault(false)

    override fun triggerEnabled(macroId: String, triggerGuid: String): Boolean? =
        macrosProvider()?.firstOrNull { it.id == macroId }?.triggers?.firstOrNull { it.guid == triggerGuid }?.enabled

    override fun usbTethering(): Boolean? = runCatching {
        val ifaces = ConnectivityManager::class.java.getMethod("getTetheredIfaces").invoke(connectivity) as? Array<*> ?: return@runCatching false
        ifaces.isNotEmpty()
    }.getOrNull()

    override fun weatherValue(key: String): String? = dev.niza.macrorestore.triggers.WeatherCache.value(key)

    override fun screenTextContains(text: String): Boolean? =
        AccessibilityMonitor.instance?.screenText()?.any { it.contains(text, ignoreCase = true) }

    override fun notificationPresent(packageOrTitle: String): Boolean? =
        dev.niza.macrorestore.triggers.NotificationMonitor.instance?.snapshot(null)
            ?.any { it.packageName.contains(packageOrTitle, ignoreCase = true) || it.title.contains(packageOrTitle, ignoreCase = true) }

    override fun mediaTrack(): String? = dev.niza.macrorestore.triggers.NotificationMonitor.currentTrack

    override fun rawSetting(namespace: String, key: String): String? = runCatching {
        when (namespace) {
            "secure" -> Settings.Secure.getString(context.contentResolver, key)
            "global" -> Settings.Global.getString(context.contentResolver, key)
            else -> Settings.System.getString(context.contentResolver, key)
        }
    }.getOrNull()

    override fun speakingText(): Boolean = dev.niza.macrorestore.common.SpeechState.speaking

    override fun workProfileOn(): Boolean? {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return null
        val manager = context.getSystemService(Context.USER_SERVICE) as? android.os.UserManager ?: return null
        val work = manager.userProfiles.firstOrNull { it != android.os.Process.myUserHandle() } ?: return null
        return runCatching { !manager.isQuietModeEnabled(work) }.getOrNull()
    }

    override fun deviceAdminActive(): Boolean = Admin.isActive(context)

    override fun quickTileState(index: Int): String? = runCatching { dev.niza.macrorestore.triggers.QuickTiles.state(context, index) }.getOrNull()

    override fun pebbleConnected(): Boolean? {
        val resolver = context.contentResolver
        for (authority in listOf("com.getpebble.android.provider.basalt", "com.getpebble.android.provider")) {
            val connected = runCatching {
                resolver.query(android.net.Uri.parse("content://$authority/state"), null, null, null, null)?.use { cursor -> if (cursor.moveToNext()) cursor.getInt(0) == 1 else null }
            }.getOrNull()
            if (connected != null) return connected
        }
        return null
    }

    private fun has(permission: String) = androidx.core.content.ContextCompat.checkSelfPermission(context, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun recentPackageFromUsageStats(): String? {
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val stats = runCatching { manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 60_000, now) }.getOrNull() ?: return null
        // 不能排除本应用：否则「前台应用为本应用」永远不成立（2027-01-01 约束扫测抓到）
        return stats.filter { it.lastTimeUsed > 0 }.maxByOrNull { it.lastTimeUsed }?.packageName
    }

    private fun stickyBattery(): Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
}
