package dev.niza.macrorestore.triggers

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock

/**
 * 动态注册的系统事件接收器（屏幕、电源、耳机、蓝牙、飞行模式、电量）。
 * 注册后系统会立刻补发一次粘性广播（电量、耳机），所以耳机事件在注册后的短时间内忽略，避免开机就误触发。
 */
class SystemEventReceiver(private val dispatch: (TriggerContextInfo) -> Unit) : BroadcastReceiver() {
    private var registeredAt = 0L
    private var lastBatteryPercent = -1
    private var lastCharging: Boolean? = null
    private val powerPresses = PowerPressCounter(POWER_PRESS_WINDOW_MS)

    fun register(context: Context) {
        registeredAt = SystemClock.uptimeMillis()
        // 两个过滤器分开注册：声明了 data scheme 的过滤器不匹配没有 data 的 Intent，混在一起会让亮屏/电量/解锁全部收不到（模拟器实测）。
        // Android 14+ 目标应用注册「不全是系统广播」的过滤器必须显式声明 exported/not exported，否则 SecurityException → 服务创建失败 → 打开即闪退
        // （真机 Android 15 实测；API 31 模拟器不查这条，扫测一直没暴露）。这些广播都来自系统或别的应用，用 EXPORTED。
        androidx.core.content.ContextCompat.registerReceiver(context, this, filter(), androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
        androidx.core.content.ContextCompat.registerReceiver(context, this, packageFilter(), androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_SCREEN_ON -> {
                dispatch(TriggerContextInfo("screen_on"))
                countPowerPress()
            }
            Intent.ACTION_SCREEN_OFF -> {
                dispatch(TriggerContextInfo("screen_off"))
                countPowerPress()
            }
            Intent.ACTION_POWER_CONNECTED -> dispatch(TriggerContextInfo("power_connected"))
            Intent.ACTION_POWER_DISCONNECTED -> dispatch(TriggerContextInfo("power_disconnected"))
            Intent.ACTION_HEADSET_PLUG -> {
                if (SystemClock.uptimeMillis() - registeredAt < STICKY_GRACE_MS) return
                val plugged = intent.getIntExtra("state", 0) == 1
                dispatch(TriggerContextInfo(if (plugged) "headphones_plugged" else "headphones_unplugged"))
            }
            BluetoothAdapter.ACTION_STATE_CHANGED -> {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
                if (state == BluetoothAdapter.STATE_ON || state == BluetoothAdapter.STATE_OFF) dispatch(TriggerContextInfo("bluetooth_state"))
            }
            Intent.ACTION_AIRPLANE_MODE_CHANGED -> dispatch(TriggerContextInfo("airplane_mode"))
            Intent.ACTION_USER_PRESENT -> dispatch(TriggerContextInfo("device_unlocked"))
            Intent.ACTION_PACKAGE_ADDED -> if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false).not()) packageEvent("app_installed", intent)
            Intent.ACTION_PACKAGE_REMOVED -> if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false).not()) packageEvent("app_removed", intent)
            Intent.ACTION_PACKAGE_CHANGED -> packageEvent("app_changed", intent, enabled = runCatching {
                context.packageManager.getApplicationEnabledSetting(intent.data?.schemeSpecificPart.orEmpty()) != android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }.getOrDefault(true))
            "android.nfc.action.ADAPTER_STATE_CHANGE" -> {
                val state = intent.getIntExtra("android.nfc.extra.ADAPTER_STATE", 0)
                if (state == 1 || state == 3) dispatch(TriggerContextInfo("nfc_state", variables = mapOf("nfc" to if (state == 3) "on" else "off")))
            }
            "android.net.conn.TETHER_STATE_CHANGED" -> {
                val tethered = intent.getStringArrayExtra("tetherArray")?.toList().orEmpty()
                val usb = tethered.any { it.startsWith("rndis") || it.startsWith("usb") || it.startsWith("ncm") }
                // 非_usb 的共享接口就是 WiFi 热点（ap0/wlan1/softap0…）：热点开关没有别的公开信号，这里顺带更新 StateMonitor.hotspotOn
                dev.niza.macrorestore.triggers.StateMonitor.hotspotOn = tethered.any { !(it.startsWith("rndis") || it.startsWith("usb") || it.startsWith("ncm")) }
                dev.niza.macrorestore.triggers.StateMonitor.requestRefresh()
                dispatch(TriggerContextInfo("tethering_state", variables = mapOf("usb" to usb.toString(), "interfaces" to tethered.joinToString(","))))
            }
            "android.telephony.action.CARRIER_CONFIG_CHANGED" -> dispatch(TriggerContextInfo("sim_changed"))
            Intent.ACTION_BATTERY_CHANGED -> {
                // 电量/电压/温度/状态任一字段变了系统都会发这条广播：借机把状态重评一遍，电池温度/电量百分比类状态触发器不必等 60 秒轮询
                dev.niza.macrorestore.triggers.StateMonitor.requestRefresh()
                val raw = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                val percent = if (raw >= 0 && scale > 0) raw * 100 / scale else -1
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
                if (percent == lastBatteryPercent && charging == lastCharging) return
                lastBatteryPercent = percent
                lastCharging = charging
                dispatch(
                    TriggerContextInfo(
                        "battery_changed",
                        variables = mapOf("battery_level" to percent.toString(), "battery_charging" to charging.toString()),
                    ),
                )
            }
        }
    }

    /** 连按电源键（MacroDroid 的 PowerButtonToggle）：每按一次屏幕切换一次，亮屏和灭屏都算一次按压，3.5 秒内（MacroDroid 的默认窗口）的切换次数就是按压次数。 */
    private fun countPowerPress() {
        val presses = powerPresses.onPress(SystemClock.uptimeMillis())
        if (presses >= 2) dispatch(TriggerContextInfo("power_button_presses", variables = mapOf("presses" to presses.toString())))
    }

    private fun packageEvent(type: String, intent: Intent, enabled: Boolean = true) {
        val packageName = intent.data?.schemeSpecificPart ?: return
        if (packageName == "android") return
        dispatch(TriggerContextInfo(type, variables = mapOf("app_package" to packageName, "app_enabled" to enabled.toString())))
    }

    companion object {
        private const val STICKY_GRACE_MS = 800L
        private const val POWER_PRESS_WINDOW_MS = 3500L

        fun filter() = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction("android.nfc.action.ADAPTER_STATE_CHANGE")
            addAction("android.net.conn.TETHER_STATE_CHANGED")
            addAction("android.telephony.action.CARRIER_CONFIG_CHANGED")
        }

        /** 包安装/卸载/启停的广播自带 package: 数据，必须单独一个带 scheme 的过滤器。 */
        fun packageFilter() = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
    }
}
