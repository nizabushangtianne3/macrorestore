package dev.niza.macrorestore.triggers

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Bundle
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import dev.niza.macrorestore.AppGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 无障碍服务：看窗口切换报前台应用（应用打开/关闭触发器、前台应用约束），执行全局动作（锁屏/回桌面/返回），
 * 以及界面自动化（按文字/ID/坐标点击、向输入框写文字、手势、读屏幕文字）。
 * 配置里 canRetrieveWindowContent/canPerformGestures 为真，flagReportViewIds 让按控件 ID 查找可用。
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

    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    /** 截取当前屏幕（Android 11+，配置里 canTakeScreenshot）；硬件缓冲区转成软件位图后立刻关闭。 */
    suspend fun captureScreen(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val deferred = CompletableDeferred<Bitmap?>()
        takeScreenshot(
            android.view.Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val hardware = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                    val software = hardware?.copy(Bitmap.Config.ARGB_8888, false)
                    screenshot.hardwareBuffer.close()
                    deferred.complete(software)
                }

                override fun onFailure(errorCode: Int) {
                    deferred.complete(null)
                }
            },
        )
        return withTimeoutOrNull(5_000) { deferred.await() }
    }

    /** 按文字找节点点击：文字完全相等优先，其次可点击的，其次第一个。 */
    fun clickByText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(text)
        val target = matches.firstOrNull { it.text?.toString() == text }
            ?: matches.firstOrNull { it.isClickable }
            ?: matches.firstOrNull()
            ?: return false
        return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    /** 按控件 ID（完整形式 包名:id/名字）点击。 */
    fun clickById(viewId: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = root.findAccessibilityNodeInfosByViewId(viewId).firstOrNull { it.isClickable } ?: return false
        return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    /** 读控件上的文字（text，没有则 contentDescription）。 */
    fun textById(viewId: String): String? {
        val root = rootInActiveWindow ?: return null
        val node = root.findAccessibilityNodeInfosByViewId(viewId).firstOrNull() ?: return null
        return node.text?.toString()?.takeIf { it.isNotBlank() } ?: node.contentDescription?.toString()
    }

    fun clickAt(x: Float, y: Float): Boolean = gesture(60, x to y)

    fun swipe(fromX: Float, fromY: Float, toX: Float, toY: Float, durationMs: Long): Boolean =
        gesture(durationMs.coerceIn(50, 60_000), fromX to fromY, toX to toY)

    /** 向当前获得焦点的输入框写入文字（替换原有内容）。 */
    fun inputText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val arguments = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
    }

    /** 当前窗口里所有非空文字，按阅读顺序去重；最多遍历 2000 个节点防止卡死。 */
    fun screenText(): List<String>? {
        val root = rootInActiveWindow ?: return null
        val lines = LinkedHashSet<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 2_000) {
            val node = queue.removeFirst()
            visited++
            node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { lines += it }
            for (index in 0 until node.childCount) {
                runCatching { node.getChild(index) }.getOrNull()?.let { queue.add(it) }
            }
        }
        return lines.toList()
    }

    private fun gesture(durationMs: Long, vararg points: Pair<Float, Float>): Boolean {
        val path = Path()
        points.forEachIndexed { index, (x, y) -> if (index == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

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
