package dev.niza.macrorestore.triggers

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.SystemClock
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SystemEventReceiverTest {
    private val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<Context>()
    private val events = ArrayList<TriggerContextInfo>()
    private val receiver = SystemEventReceiver { events += it }

    @Test
    fun dataLessBroadcastsMatchThePlainFilterButNotThePackageFilter() {
        // 2027-01-01 模拟器实测：把 addDataScheme("package") 和亮屏/电量放进同一个过滤器，无 data 的广播一个都收不到。
        val plain = SystemEventReceiver.filter()
        for (action in listOf(Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF, Intent.ACTION_BATTERY_CHANGED, Intent.ACTION_USER_PRESENT, "android.nfc.action.ADAPTER_STATE_CHANGE")) {
            assertTrue(plain.match(action, null, null, null, null, null) >= 0, "$action 应该被无 scheme 的过滤器匹配")
        }
        val packages = SystemEventReceiver.packageFilter()
        assertTrue(packages.match(Intent.ACTION_PACKAGE_ADDED, null, "package", Uri.parse("package:dev.niza.macrorestore"), null, null) >= 0)
        assertTrue(packages.match(Intent.ACTION_SCREEN_ON, null, null, null, null, null) < 0)
        assertEquals(0, plain.countDataSchemes())
    }

    @Test
    fun mapsSystemBroadcastsToEventNames() {
        ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
        receiver.onReceive(context, Intent(Intent.ACTION_SCREEN_ON))
        receiver.onReceive(context, Intent(Intent.ACTION_SCREEN_OFF))
        receiver.onReceive(context, Intent(Intent.ACTION_POWER_CONNECTED))
        receiver.onReceive(context, Intent(Intent.ACTION_POWER_DISCONNECTED))
        receiver.onReceive(context, Intent(Intent.ACTION_HEADSET_PLUG).putExtra("state", 1))
        receiver.onReceive(context, Intent(Intent.ACTION_HEADSET_PLUG).putExtra("state", 0))
        receiver.onReceive(context, Intent(BluetoothAdapter.ACTION_STATE_CHANGED).putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_ON))
        receiver.onReceive(context, Intent(Intent.ACTION_AIRPLANE_MODE_CHANGED))

        assertEquals(
            listOf("screen_on", "screen_off", "power_button_presses", "power_connected", "power_disconnected", "headphones_plugged", "headphones_unplugged", "bluetooth_state", "airplane_mode"),
            events.map { it.eventType },
        )
        assertEquals("2", events.single { it.eventType == "power_button_presses" }["presses"])
    }

    @Test
    fun stickyHeadsetBroadcastRightAfterRegistrationIsIgnored() {
        // 刚注册时系统补发的粘性耳机广播不应触发宏
        receiver.onReceive(context, Intent(Intent.ACTION_HEADSET_PLUG).putExtra("state", 1))
        assertEquals(emptyList<TriggerContextInfo>(), events)
    }

    @Test
    fun batteryOnlyDispatchesWhenLevelOrChargingChanges() {
        fun battery(level: Int, charging: Boolean) = Intent(Intent.ACTION_BATTERY_CHANGED)
            .putExtra(BatteryManager.EXTRA_LEVEL, level)
            .putExtra(BatteryManager.EXTRA_SCALE, 100)
            .putExtra(BatteryManager.EXTRA_STATUS, if (charging) BatteryManager.BATTERY_STATUS_CHARGING else BatteryManager.BATTERY_STATUS_DISCHARGING)

        receiver.onReceive(context, battery(50, false))
        receiver.onReceive(context, battery(50, false))
        receiver.onReceive(context, battery(50, true))
        receiver.onReceive(context, battery(49, true))

        assertEquals(listOf("50" to "false", "50" to "true", "49" to "true"), events.map { it.variables["battery_level"]!! to it.variables["battery_charging"]!! })
        assertEquals("battery_changed", events.first().eventType)
    }
}
