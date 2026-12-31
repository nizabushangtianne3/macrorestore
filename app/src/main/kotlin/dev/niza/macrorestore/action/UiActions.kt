package dev.niza.macrorestore.action

import dev.niza.macrorestore.R
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.triggers.AccessibilityMonitor

/** 界面自动化动作：全部经无障碍服务——按文字/控件 ID/坐标点击、向焦点输入框写文字、滑动手势、读取屏幕文字。 */
class UiActions(private val ctx: ActionContext) : ActionHandler {
    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "ui_click" -> click(action, exec)
            "ui_input_text" -> inputText(action, exec)
            "ui_gesture" -> gesture(action)
            "get_screen_text" -> screenText(action, exec)
            "launch_and_press" -> launchAndPress(action, exec)
            else -> null
        }

    private fun missing() = ActionOutcome.failure("需要启用无障碍服务「${ctx.context.getString(R.string.accessibility_label)}」")

    private fun click(action: Action, exec: ExecutionContext): ActionOutcome {
        val service = AccessibilityMonitor.instance ?: return missing()
        val value = exec.magic(action.string("value")).trim()
        if (value.isEmpty()) return ActionOutcome.failure("目标为空")
        val clicked = when (action.string("mode", "text")) {
            "id" -> service.clickById(value)
            "coords" -> {
                val coords = value.split(',').mapNotNull { it.trim().toFloatOrNull() }
                if (coords.size != 2) return ActionOutcome.failure("坐标格式应为 x,y")
                service.clickAt(coords[0], coords[1])
            }
            else -> service.clickByText(value)
        }
        return if (clicked) ActionOutcome.OK else ActionOutcome.failure("没有找到可点击的目标：$value")
    }

    private fun inputText(action: Action, exec: ExecutionContext): ActionOutcome {
        val service = AccessibilityMonitor.instance ?: return missing()
        val text = exec.magic(action.string("text"))
        return if (service.inputText(text)) ActionOutcome.OK else ActionOutcome.failure("当前没有获得焦点的输入框")
    }

    private fun gesture(action: Action): ActionOutcome {
        val service = AccessibilityMonitor.instance ?: return missing()
        val ok = service.swipe(
            action.int("from_x", 500).toFloat(),
            action.int("from_y", 1500).toFloat(),
            action.int("to_x", 500).toFloat(),
            action.int("to_y", 500).toFloat(),
            action.int("duration", 300).toLong(),
        )
        return if (ok) ActionOutcome(true, "手势已派发") else ActionOutcome.failure("系统拒绝了手势（检查无障碍配置里的 canPerformGestures）")
    }

    private fun screenText(action: Action, exec: ExecutionContext): ActionOutcome {
        val service = AccessibilityMonitor.instance ?: return missing()
        val lines = service.screenText() ?: return ActionOutcome.failure("读不到当前窗口内容（屏幕锁定或受保护的应用）")
        exec.setVariable(action.string("scope", "local"), action.string("variable"), lines.joinToString("\n"))
        return ActionOutcome(true, if (lines.isEmpty()) "当前屏幕没有文字" else "读取了 ${lines.size} 段文字")
    }

    /** 打开应用后轮询界面，直到目标出现就点击；超时如实报告。 */
    private suspend fun launchAndPress(action: Action, exec: ExecutionContext): ActionOutcome {
        AccessibilityMonitor.instance ?: return missing()
        val packageName = exec.magic(action.string("app")).trim()
        if (packageName.isEmpty()) return ActionOutcome.failure("未选择应用")
        val launch = ctx.context.packageManager.getLaunchIntentForPackage(packageName) ?: return ActionOutcome.failure("应用未安装：$packageName")
        launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.context.startActivity(launch) }
        val byId = action.string("mode", "text") == "id"
        val value = exec.magic(action.string("value")).trim()
        val deadline = System.currentTimeMillis() + action.int("timeout", 10).coerceIn(1, 120) * 1000L
        while (System.currentTimeMillis() < deadline) {
            if (AccessibilityMonitor.lastForegroundPackage == packageName) {
                val service = AccessibilityMonitor.instance
                val clicked = service != null && (if (byId) service.clickById(value) else service.clickByText(value))
                if (clicked) return ActionOutcome(true, "已点击「$value」")
            }
            kotlinx.coroutines.delay(500)
        }
        return ActionOutcome.failure("${action.int("timeout", 10)} 秒内没有在 $packageName 里找到「$value」")
    }
}
