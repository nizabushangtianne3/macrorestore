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

    fun register(context: Context) {
        registeredAt = SystemClock.uptimeMillis()
        context.registerReceiver(this, filter())
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_SCREEN_ON -> dispatch(TriggerContextInfo("screen_on"))
            Intent.ACTION_SCREEN_OFF -> dispatch(TriggerContextInfo("screen_off"))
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
            Intent.ACTION_BATTERY_CHANGED -> {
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

    companion object {
        private const val STICKY_GRACE_MS = 800L

        fun filter() = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
    }
}
