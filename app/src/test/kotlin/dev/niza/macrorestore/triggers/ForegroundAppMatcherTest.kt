package dev.niza.macrorestore.triggers

import dev.niza.macrorestore.common.Catalogs
import dev.niza.macrorestore.common.SystemState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 应用打开/关闭触发器：无障碍服务在窗口切换时派发 foreground_app，opened 带新前台应用，
 * closed 带「被关掉的应用」（app_package）和「切过去的应用」（previous_package）——两条都要看 app_package。
 * 背景：模拟器实测回桌面关掉设置时「应用关闭」不触发，原因是 matcher 比对的是 previous_package（桌面）。
 */
class ForegroundAppMatcherTest {
    private val state = object : SystemState {
        override fun now() = 0L
        override fun batteryPercent() = 100
        override fun isCharging() = false
        override fun isScreenOn() = true
        override fun isWifiConnected() = false
        override fun wifiSsid(): String? = null
        override fun isBluetoothEnabled() = false
        override fun isAirplaneMode() = false
        override fun isHeadphonesConnected() = false
        override fun foregroundPackage(): String? = null
    }

    @Test
    fun closedMatchesTheAppThatWasClosedNotTheOneSwitchedTo() {
        val closed = Catalogs.trigger("app_closed")!!
        val opened = Catalogs.trigger("app_opened")!!
        val watchSettings = Trigger(typeId = "app_closed", config = mapOf("app" to "com.android.settings"))
        val settingsClosed = TriggerContextInfo(
            "foreground_app",
            variables = mapOf("app_event" to "closed", "app_package" to "com.android.settings", "previous_package" to "com.google.android.apps.nexuslauncher"),
        )
        assertTrue(closed.matcher(watchSettings, settingsClosed, state), "设置被关掉（切到桌面）时「应用关闭：设置」要触发")
        assertFalse(opened.matcher(watchSettings.copy(typeId = "app_opened"), settingsClosed, state), "关闭事件不能触发「应用打开」")

        val otherClosed = TriggerContextInfo(
            "foreground_app",
            variables = mapOf("app_event" to "closed", "app_package" to "com.android.other", "previous_package" to "com.android.settings"),
        )
        assertFalse(closed.matcher(watchSettings, otherClosed, state), "切到设置不算「设置被关闭」")

        val settingsOpened = TriggerContextInfo(
            "foreground_app",
            variables = mapOf("app_event" to "opened", "app_package" to "com.android.settings", "previous_package" to "com.google.android.apps.nexuslauncher"),
        )
        assertTrue(opened.matcher(watchSettings.copy(typeId = "app_opened"), settingsOpened, state), "打开设置要触发「应用打开：设置」")
        assertFalse(closed.matcher(watchSettings, settingsOpened, state), "打开事件不能触发「应用关闭」")
    }
}
