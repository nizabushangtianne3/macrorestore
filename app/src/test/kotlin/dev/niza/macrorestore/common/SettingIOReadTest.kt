package dev.niza.macrorestore.common

import android.content.Context
import android.provider.Settings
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
}
