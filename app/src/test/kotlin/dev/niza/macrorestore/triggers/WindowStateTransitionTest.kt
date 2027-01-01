package dev.niza.macrorestore.triggers

import dev.niza.macrorestore.common.Catalogs
import dev.niza.macrorestore.common.SystemState
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 前台窗口变化 → 事件（MacroDroid 的 AppActivityLaunchedTrigger 按 Activity 类名去重）。模拟器扫测抓到：应用冷启动先来启动窗口、
 * 再来真正的 Activity，包名没变但类名变了，按包名去重把真正的事件丢掉，「打开指定 Activity」永远不触发。
 */
class WindowStateTransitionTest {
    private class NoState : SystemState {
        override fun now() = 0L
        override fun zone(): ZoneId = ZoneId.of("Asia/Shanghai")
        override fun batteryPercent() = 100
        override fun isCharging() = false
        override fun isScreenOn() = true
        override fun isWifiConnected() = false
        override fun wifiSsid(): String? = null
        override fun isBluetoothEnabled() = false
        override fun isAirplaneMode() = false
        override fun isHeadphonesConnected() = false
        override fun foregroundPackage(): String? = null
        override fun settingValue(id: String): String? = null
    }

    private val launcher = "com.google.android.apps.nexuslauncher"
    private val settings = "com.android.settings"
    private val home = "com.android.settings.homepage.SettingsHomepageActivity"

    @Test
    fun samePackageWithNewClassIsReportedAsActivityLaunchNotDropped() {
        val first = AccessibilityMonitor.windowStateTransitions(settings, "$settings.Settings", launcher, "$launcher.NexusLauncherActivity")
        assertEquals(listOf("opened", "closed"), first.map { it["app_event"] })
        assertEquals("$settings.Settings", first.first()["activity_class"])
        assertEquals(launcher, first.last()["app_package"])

        val second = AccessibilityMonitor.windowStateTransitions(settings, home, settings, "$settings.Settings")
        assertEquals(listOf("activity_launched"), second.map { it["app_event"] })
        assertEquals(home, second.single()["activity_class"])
        assertEquals("$settings.Settings", second.single()["previous_activity_class"])

        // 同包同类的重复窗口事件才丢
        assertTrue(AccessibilityMonitor.windowStateTransitions(settings, home, settings, home).isEmpty())

        val back = AccessibilityMonitor.windowStateTransitions(launcher, "$launcher.NexusLauncherActivity", settings, home)
        assertEquals(listOf("opened", "closed"), back.map { it["app_event"] })
        assertEquals(home, back.last()["activity_class"])
    }

    @Test
    fun activityTriggerMatchesLaunchOnOpenedOrClassChangeAndCloseOnLeaving() {
        val info = Catalogs.trigger("app_activity_launched")!!
        val state = NoState()
        val launched = Trigger(typeId = "app_activity_launched", config = mapOf("activity" to "SettingsHomepageActivity"))
        val closed = Trigger(typeId = "app_activity_launched", config = mapOf("activity" to "SettingsHomepageActivity", "state" to "closed"))
        fun event(variables: Map<String, String>) = TriggerContextInfo("foreground_app", variables = variables)

        assertTrue(info.matcher(launched, event(mapOf("app_event" to "opened", "activity_class" to home)), state))
        assertTrue(info.matcher(launched, event(mapOf("app_event" to "activity_launched", "activity_class" to home, "previous_activity_class" to "$settings.Settings")), state))
        assertFalse(info.matcher(launched, event(mapOf("app_event" to "opened", "activity_class" to "$settings.Settings")), state), "启动窗口的类名不匹配")
        assertFalse(info.matcher(launched, event(mapOf("app_event" to "closed", "activity_class" to home)), state))

        assertTrue(info.matcher(closed, event(mapOf("app_event" to "closed", "activity_class" to home)), state), "应用关闭时带它最后的 Activity")
        assertTrue(info.matcher(closed, event(mapOf("app_event" to "activity_launched", "activity_class" to "$settings.Settings", "previous_activity_class" to home)), state), "同应用切走旧 Activity")
        assertFalse(info.matcher(closed, event(mapOf("app_event" to "activity_launched", "activity_class" to home, "previous_activity_class" to "$settings.Settings")), state))
    }
}
