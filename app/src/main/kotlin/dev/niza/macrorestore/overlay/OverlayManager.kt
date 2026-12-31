package dev.niza.macrorestore.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * 悬浮层管理：所有「场景/悬浮文字/气泡/遮罩/对话框叠层/悬浮按钮」都经这里挂到 WindowManager，
 * 以 tag 区分，重复 show 同 tag 先移除旧的；「清除」动作按 tag 或前缀移除。需要「显示在其他应用上层」权限。
 */
object OverlayManager {
    private val views = LinkedHashMap<String, View>()

    fun show(context: Context, tag: String, view: View, params: WindowManager.LayoutParams) {
        val manager = windowManager(context)
        dismiss(context, tag)
        params.apply {
            type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            format = PixelFormat.TRANSLUCENT
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        manager.addView(view, params)
        views[tag] = view
    }

    fun dismiss(context: Context, tag: String): Boolean {
        val view = views.remove(tag) ?: return false
        return runCatching { windowManager(context).removeView(view) }.isSuccess
    }

    fun dismissByPrefix(context: Context, prefix: String): Int {
        val targets = views.keys.filter { it.startsWith(prefix) }.toList()
        targets.forEach { dismiss(context, it) }
        return targets.size
    }

    fun has(tag: String): Boolean = views.containsKey(tag)

    fun dismissAll(context: Context) = dismissByPrefix(context, "")

    private fun windowManager(context: Context): WindowManager =
        context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    /** 全屏铺满（遮罩/场景/点击捕获）；[touchable] 为假时触摸穿透。 */
    fun fullScreen(touchable: Boolean): WindowManager.LayoutParams =
        WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, 0, 0, Gravity.CENTER).apply {
            if (!touchable) flags = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        }

    /** 居中卡片（对话框叠层），后面加一层半透明遮罩。 */
    fun card(dim: Float): WindowManager.LayoutParams =
        WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply {
            flags = WindowManager.LayoutParams.FLAG_DIM_BEHIND
            dimAmount = dim
        }

    /** 固定在某个边缘的小件（悬浮文字/气泡/按钮）。 */
    fun edge(gravity: Int, x: Int, y: Int): WindowManager.LayoutParams =
        WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, gravity, x, y)
}
