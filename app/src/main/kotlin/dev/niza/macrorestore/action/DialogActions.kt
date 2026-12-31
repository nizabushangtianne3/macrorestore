package dev.niza.macrorestore.action

import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.notification.Notifier
import dev.niza.macrorestore.ui.DialogBus
import dev.niza.macrorestore.ui.DialogRequest
import dev.niza.macrorestore.ui.DialogResult

/**
 * 对话框类动作：消息、选择、输入、确认。都经 [DialogBus] 由透明宿主 Activity 弹出并阻塞到用户操作或超时；
 * 没有悬浮窗权限且应用在后台时，消息退化为通知，其余如实报错。
 */
class DialogActions(private val ctx: ActionContext) : ActionHandler {
    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "dialog_message" -> message(action, exec)
            "dialog_choice" -> choice(action, exec)
            "dialog_input" -> input(action, exec)
            "dialog_confirm" -> confirm(action, exec)
            else -> null
        }

    private fun timeoutMs(action: Action, defaultSeconds: Int): Long {
        val seconds = action.int("timeout", defaultSeconds).coerceIn(0, 86_400)
        return if (seconds == 0) 0L else seconds * 1000L
    }

    private suspend fun message(action: Action, exec: ExecutionContext): ActionOutcome {
        val title = exec.magic(action.string("title", "MacroRestore"))
        val text = exec.magic(action.string("text"))
        if (!DialogBus.canShow(ctx.context)) {
            val posted = Notifier.post(ctx.context, title, text, id = 2001)
            return if (posted) {
                ActionOutcome(true, "后台弹窗需要「显示在其他应用上层」权限，已改为通知显示")
            } else {
                ActionOutcome.failure("后台弹窗需要「显示在其他应用上层」权限，且通知权限未开启")
            }
        }
        return when (val result = DialogBus.show(ctx.context, DialogRequest.Message(title, text, timeoutMs(action, 30)))) {
            is DialogResult.Value -> ActionOutcome(true, if (result.value == null) "对话框超时自动关闭" else "用户已关闭对话框")
            DialogResult.Refused -> ActionOutcome.failure("无法弹出对话框：后台启动需要「显示在其他应用上层」权限")
        }
    }

    private suspend fun choice(action: Action, exec: ExecutionContext): ActionOutcome {
        val options = exec.magic(action.string("options")).lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (options.isEmpty()) return ActionOutcome.failure("没有可选项")
        if (!DialogBus.canShow(ctx.context)) return ActionOutcome.failure("后台弹出选择对话框需要「显示在其他应用上层」权限")
        val request = DialogRequest.Choice(exec.magic(action.string("title", "请选择")), options, timeoutMs(action, 60))
        val value = (DialogBus.show(ctx.context, request) as? DialogResult.Value)?.value
            ?: return ActionOutcome.failure("无法弹出选择对话框：后台启动被系统拦截")
        exec.setVariable(action.string("scope", "local"), action.string("variable"), value.orEmpty())
        return if (value.isNullOrEmpty()) ActionOutcome(true, "未选择（超时或取消），变量置空") else ActionOutcome.OK
    }

    private suspend fun input(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!DialogBus.canShow(ctx.context)) return ActionOutcome.failure("后台弹出输入对话框需要「显示在其他应用上层」权限")
        val request = DialogRequest.Input(
            exec.magic(action.string("title", "请输入")),
            exec.magic(action.string("hint")),
            numberOnly = action.string("input_type", "text") == "number",
            timeoutMs = timeoutMs(action, 120),
        )
        val value = (DialogBus.show(ctx.context, request) as? DialogResult.Value)?.value
            ?: return ActionOutcome.failure("无法弹出输入对话框：后台启动被系统拦截")
        exec.setVariable(action.string("scope", "local"), action.string("variable"), value.orEmpty())
        return if (value.isNullOrEmpty()) ActionOutcome(true, "未输入（超时或取消），变量置空") else ActionOutcome.OK
    }

    private suspend fun confirm(action: Action, exec: ExecutionContext): ActionOutcome {
        if (!DialogBus.canShow(ctx.context)) return ActionOutcome.failure("后台弹出确认对话框需要「显示在其他应用上层」权限")
        val request = DialogRequest.Confirm(
            exec.magic(action.string("title", "确认")),
            exec.magic(action.string("text")),
            timeoutMs(action, 60),
        )
        val value = (DialogBus.show(ctx.context, request) as? DialogResult.Value)?.value ?: "false"
        exec.setVariable(action.string("scope", "local"), action.string("variable"), value)
        return ActionOutcome(true, if (value == "true") "用户确认" else "用户取消或超时")
    }
}
