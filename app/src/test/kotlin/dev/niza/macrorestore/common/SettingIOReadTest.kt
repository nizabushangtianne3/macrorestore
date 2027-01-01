package dev.niza.macrorestore.common

import android.content.Context
import android.provider.Settings
import dev.niza.macrorestore.triggers.StateMonitor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 每条规格都必须能在 Android 上读一次而不抛异常（读不到允许返回 null）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingIOReadTest {
    @Test
    fun everySettingIsReadableWithoutThrowing() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<Context>()
        SettingSpecs.all.forEach { spec ->
            val value = SettingIO.read(context, spec.id)
            assertTrue("${spec.id} 读出了空串", value == null || value.isNotBlank())
        }
    }

    @Test
    fun ambientDisplayPrefersNewestKey() {
        // 回归：原来三个世代的键「或」起来，旧键 ambient_display_enabled=1 会让 doze_always_on=0 的设备也读成「开」，触发器永远没有边沿
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<Context>()
        val resolver = context.contentResolver
        Settings.Secure.putInt(resolver, "doze_always_on", 0)
        Settings.Secure.putInt(resolver, "ambient_display_enabled", 1)
        assertEquals("off", SettingIO.read(context, "ambient_display"))
        Settings.Secure.putInt(resolver, "doze_always_on", 1)
        assertEquals("on", SettingIO.read(context, "ambient_display"))
        // 没有新键（API 25–28 设备）才退回旧键
        Settings.Secure.putString(resolver, "doze_always_on", null)
        assertEquals("on", SettingIO.read(context, "ambient_display"))
        Settings.Secure.putInt(resolver, "ambient_display_enabled", 0)
        assertEquals("off", SettingIO.read(context, "ambient_display"))
    }

    @Test
    fun cellularNetworkTypeMapsToGeneration() {
        // TelephonyManager 常量：GPRS=1 EDGE=2 UMTS=3 CDMA=4 EVDO_0=5 EVDO_A=6 1xRTT=7 HSDPA=8 HSUPA=9 HSPA=10 EVDO_B=12 LTE=13 EHRPD=14 HSPAP=15 GSM=16
        assertEquals("2g", SettingIO.cellTypeName(1))
        assertEquals("2g", SettingIO.cellTypeName(2))
        assertEquals("3g", SettingIO.cellTypeName(3))
        assertEquals("3g", SettingIO.cellTypeName(8))
        assertEquals("4g", SettingIO.cellTypeName(13))
        assertEquals("5g", SettingIO.cellTypeName(20))
        assertEquals("unknown", SettingIO.cellTypeName(0))
    }

    @Test
    fun signalIsUnknownUntilTelephonyReports() {
        // 2027-01-01 模拟器实测：StateMonitor 先于 CallMonitor 起步读基线，电话服务还没回调时若把未知读成「关」，首次服务状态回调就成了假边沿，每次开机误触发「蜂窝信号开启」
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<Context>()
        StateMonitor.signalInService = null
        org.junit.Assert.assertNull(SettingIO.read(context, "signal"))
        StateMonitor.signalInService = false
        assertEquals("off", SettingIO.read(context, "signal"))
        StateMonitor.signalInService = true
        assertEquals("on", SettingIO.read(context, "signal"))
        StateMonitor.signalInService = null
    }
}
