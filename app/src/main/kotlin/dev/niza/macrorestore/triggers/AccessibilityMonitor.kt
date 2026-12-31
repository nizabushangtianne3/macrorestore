package dev.niza.macrorestore.triggers

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.FingerprintGestureController
import android.accessibilityservice.GestureDescription
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
        dispatchState(enabled = true)
        registerFingerprintGestures()
    }

    /**
     * 指纹手势（API 26+ 公开接口；设备传感器要支持，且用户在系统设置 → 无障碍里打开「指纹手势」）。
     * 系统给的标志位相对屏幕转了 90°（传感器方向），MacroDroid 在真机上实测的映射是：上→右、下→左、左→上、右→下，这里沿用。
     */
    private fun registerFingerprintGestures() {
        runCatching {
            val controller = fingerprintGestureController
            if (!controller.isGestureDetectionAvailable) return
            controller.registerFingerprintGestureCallback(
                object : FingerprintGestureController.FingerprintGestureCallback() {
                    override fun onGestureDetected(gesture: Int) {
                        listOf(
                            FingerprintGestureController.FINGERPRINT_GESTURE_SWIPE_UP to "swipe_right",
                            FingerprintGestureController.FINGERPRINT_GESTURE_SWIPE_DOWN to "swipe_left",
                            FingerprintGestureController.FINGERPRINT_GESTURE_SWIPE_LEFT to "swipe_up",
                            FingerprintGestureController.FINGERPRINT_GESTURE_SWIPE_RIGHT to "swipe_down",
                        ).filter { gesture and it.first != 0 }.map { it.second }.forEach { direction ->
                            AppGraph.graph(this@AccessibilityMonitor).dispatch(TriggerContextInfo("fingerprint_gesture", variables = mapOf("gesture" to direction)))
                        }
                    }
                },
                Handler(Looper.getMainLooper()),
            )
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) onWindowState(event) else onOtherEvent(event)
    }

    private fun onWindowState(event: AccessibilityEvent) {
        val packageName = event.packageName?.toString() ?: return
        if (packageName == this.packageName) return
        val className = event.className?.toString().orEmpty()
        if (className.contains("Recents", ignoreCase = true) || className.contains("Overview", ignoreCase = true)) {
            AppGraph.graph(this).dispatch(TriggerContextInfo("recent_apps"))
            return
        }
        // 长按电源键弹出的全局操作菜单（SystemUI 的 GlobalActions 窗口）
        if (className.contains("GlobalActions", ignoreCase = true)) {
            AppGraph.graph(this).dispatch(TriggerContextInfo("power_menu"))
            return
        }
        // 助手被唤起（长按主页键/说 Hey Google）：Google 应用或 Gemini 的搜索/助手窗口
        if (packageName in ASSISTANT_PACKAGES && (className.contains("Search", ignoreCase = true) || className.contains("Assistant", ignoreCase = true))) {
            AppGraph.graph(this).dispatch(TriggerContextInfo("assistant_activated", variables = mapOf("assistant_package" to packageName)))
            return
        }
        if (isInputMethod(packageName)) {
            val open = className.contains("InputMethod", ignoreCase = true) || event.isEnabled
            if (open != keyboardVisible) {
                keyboardVisible = open
                AppGraph.graph(this).dispatch(TriggerContextInfo("keyboard_state", variables = mapOf("keyboard" to if (open) "open" else "closed")))
            }
            return
        }
        // 桌面不一定「可启动」：Pixel 系列的 NexusLauncherActivity 在清单里是 disabled，getLaunchIntentForPackage 返回 null（模拟器实测），
        // 按可启动过滤会把回桌面当成「没有应用在前台」，前一个应用就永远等不到 closed。所以 HOME 角色的桌面也算有效前台。
        if (packageName in IGNORED_PACKAGES || !(isLaunchable(packageName) || isLauncher(packageName))) return
        val previous = lastForegroundPackage
        if (packageName == previous) return
        lastForegroundPackage = packageName
        val graph = AppGraph.graph(this)
        graph.dispatch(
            TriggerContextInfo(
                "foreground_app",
                variables = mapOf("app_event" to "opened", "app_package" to packageName, "previous_package" to previous.orEmpty(), "activity_class" to className),
            ),
        )
        if (previous != null) {
            graph.dispatch(
                TriggerContextInfo(
                    "foreground_app",
                    variables = mapOf("app_event" to "closed", "app_package" to previous, "previous_package" to packageName, "activity_class" to ""),
                ),
            )
        }
    }

    private fun onOtherEvent(event: AccessibilityEvent) {
        val packageName = event.packageName?.toString() ?: return
        if (packageName == this.packageName) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED -> {
                val text = event.text?.joinToString(" ") { it.toString() }.orEmpty()
                if (text.isNotBlank() && classNameOf(event) != "android.app.Notification") {
                    AppGraph.graph(this).dispatch(TriggerContextInfo("toast_posted", variables = mapOf("toast_text" to text, "toast_package" to packageName)))
                }
            }
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                val text = event.text?.joinToString(" ") { it.toString() }.orEmpty()
                AppGraph.graph(this).dispatch(TriggerContextInfo("ui_click", variables = mapOf("click_text" to text, "click_package" to packageName, "click_class" to classNameOf(event))))
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                val now = System.currentTimeMillis()
                if (now - lastContentDispatch < 1_500) return
                lastContentDispatch = now
                AppGraph.graph(this).dispatch(TriggerContextInfo("window_content", variables = mapOf("content_package" to packageName)))
            }
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                val now = SystemClock.uptimeMillis()
                if (now - lastScrollAt < 800) return
                lastScrollAt = now
                val dx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) event.scrollDeltaX else 0
                val dy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) event.scrollDeltaY else 0
                val direction = when {
                    Math.abs(dy) >= Math.abs(dx) && dy != 0 -> if (dy > 0) "up" else "down"
                    dx != 0 -> if (dx > 0) "left" else "right"
                    else -> "unknown"
                }
                AppGraph.graph(this).dispatch(TriggerContextInfo("swipe", variables = mapOf("direction" to direction, "swipe_package" to packageName)))
            }
        }
    }

    private fun classNameOf(event: AccessibilityEvent): String = event.className?.toString().orEmpty()

    private fun isInputMethod(packageName: String): Boolean {
        val default = android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD) ?: return false
        return default.substringBefore('/').ifEmpty { default } == packageName
    }

    /** 拦截到的按键（配置里 flagRequestFilterKeyEvents）：音量/媒体键派发给触发器；其余放行。 */
    override fun onKeyEvent(event: android.view.KeyEvent): Boolean {
        val name = when (event.keyCode) {
            android.view.KeyEvent.KEYCODE_VOLUME_UP -> "volume_up"
            android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> "volume_down"
            android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "media_play_pause"
            android.view.KeyEvent.KEYCODE_MEDIA_NEXT -> "media_next"
            android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "media_previous"
            else -> return false
        }
        if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            keyRepeat = 0
        } else if (event.action == android.view.KeyEvent.ACTION_DOWN) {
            keyRepeat = event.repeatCount
        } else {
            return false
        }
        AppGraph.graph(this).dispatch(TriggerContextInfo("key_pressed", variables = mapOf("key" to name, "repeat" to keyRepeat.toString())))
        return false
    }

    private var keyRepeat = 0
    private var lastContentDispatch = 0L
    private var lastScrollAt = 0L

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) instance = null
        dispatchState(enabled = false)
        return super.onUnbind(intent)
    }

    private fun dispatchState(enabled: Boolean) {
        runCatching { AppGraph.graph(this).dispatch(TriggerContextInfo("accessibility_state", variables = mapOf("enabled" to enabled.toString()))) }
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
        return clickNode(target)
    }

    /** 按控件 ID（完整形式 包名:id/名字）点击。 */
    fun clickById(viewId: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = root.findAccessibilityNodeInfosByViewId(viewId).firstOrNull { it.isClickable }
            ?: root.findAccessibilityNodeInfosByViewId(viewId).firstOrNull()
            ?: return false
        return clickNode(target)
    }

    /**
     * 命中的常常是列表项里的标题 TextView，它自己不可点；要往上找最近的可点击祖先（整行/按钮）再点。
     * 模拟器实测：设置首页「Network & internet」按文字命中的 TextView 不可点，原来直接返回 false。
     */
    private fun clickNode(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable) return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            current = current.parent
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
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

    private fun isLauncher(packageName: String): Boolean =
        runCatching {
            packageManager.resolveActivity(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        }.getOrNull() == packageName

    companion object {
        @Volatile
        var instance: AccessibilityMonitor? = null
            private set

        /** 输入法窗口是否在前台（键盘弹出/收起触发器与约束用）。 */
        @Volatile
        var keyboardVisible: Boolean = false
            private set

        @Volatile
        var lastForegroundPackage: String? = null
            private set

        private val IGNORED_PACKAGES = setOf("com.android.systemui", "com.android.inputmethod.latin", "android")

        private val ASSISTANT_PACKAGES = setOf("com.google.android.googlequicksearchbox", "com.google.android.apps.assistant", "com.google.android.apps.bard", "com.microsoft.cortana", "com.amazon.dee.app")
    }
}
