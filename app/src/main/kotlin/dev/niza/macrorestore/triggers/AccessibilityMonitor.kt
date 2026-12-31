package dev.niza.macrorestore.triggers

import android.accessibilityservice.AccessibilityService
import android.content.pm.PackageManager
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import dev.niza.macrorestore.AppGraph

/**
 * 无障碍服务只做两件事：看窗口切换报前台应用（应用打开/关闭触发器、前台应用约束），以及执行锁屏动作。
 * 不读取屏幕内容，配置里 canRetrieveWindowContent=false。
 */
class AccessibilityMonitor : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        if (packageName == this.packageName) return
        if (packageName in IGNORED_PACKAGES) return
        if (!isLaunchable(packageName)) return
        val previous = lastForegroundPackage
        if (packageName == previous) return
        lastForegroundPackage = packageName
        val graph = AppGraph.graph(this)
        graph.dispatch(
            TriggerContextInfo(
                "foreground_app",
                variables = mapOf("app_event" to "opened", "app_package" to packageName, "previous_package" to previous.orEmpty()),
            ),
        )
        if (previous != null) {
            graph.dispatch(
                TriggerContextInfo(
                    "foreground_app",
                    variables = mapOf("app_event" to "closed", "app_package" to packageName, "previous_package" to previous),
                ),
            )
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    /** 锁屏走系统全局动作；Android 9 以下没有这个动作。 */
    fun lockScreen(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)

    private fun isLaunchable(packageName: String): Boolean =
        packageManager.getLaunchIntentForPackage(packageName) != null

    companion object {
        @Volatile
        var instance: AccessibilityMonitor? = null
            private set

        @Volatile
        var lastForegroundPackage: String? = null
            private set

        private val IGNORED_PACKAGES = setOf("com.android.systemui", "com.android.inputmethod.latin", "android")
    }
}
