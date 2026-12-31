package dev.niza.macrorestore.common

import android.content.Context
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
}
