package dev.niza.macrorestore.action

import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.macro.ExecutionContext

/** 宏控制与变量类动作：运行/启停/删除宏、暂停或恢复引擎、清空/删除变量、写/清/导出日志。 */
class MacroControlActions(private val ctx: ActionContext) : ActionHandler {
    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "run_macro" -> runMacro(action, exec)
            "set_macro_enabled" -> setMacroEnabled(action, exec)
            "delete_macro" -> deleteMacro(action, exec)
            "disable_macrodroid" -> {
                ctx.engine.setPaused(true)
                ActionOutcome(true, "已暂停：系统事件不再触发宏")
            }
            "enable_macrodroid" -> {
                ctx.engine.setPaused(false)
                ActionOutcome(true, "已恢复")
            }
            "clear_variables" -> clearVariables(action, exec)
            "delete_variable" -> deleteVariable(action, exec)
            "log_message" -> {
                ctx.engine.log(exec.macro, exec.magic(action.string("text")))
                ActionOutcome.OK
            }
            "clear_log" -> {
                ctx.engine.clearLog()
                ActionOutcome.OK
            }
            "export_log" -> exportLog(action, exec)
            else -> null
        }

    private suspend fun runMacro(action: Action, exec: ExecutionContext): ActionOutcome {
        val target = exec.magic(action.string("macro_id")).trim()
        if (target.isBlank()) return ActionOutcome.failure("未选择要运行的宏")
        if (action.string("wait", "true") == "false") {
            return if (ctx.engine.launchMacro(target)) ActionOutcome(true, "已排进调度，不等待")
            else ActionOutcome.failure("目标宏不存在或正在运行：$target")
        }
        if (target == exec.macro.id) return ActionOutcome.failure("不能等待自己结束（会死锁）；请改选「不等待」")
        val result = ctx.engine.runMacro(target) ?: return ActionOutcome.failure("目标宏不存在或正在运行：$target")
        return when {
            result.skipped -> ActionOutcome(false, "目标宏未执行：${result.reason}")
            result.failures.isNotEmpty() -> ActionOutcome(false, "目标宏执行了 ${result.actionsRun} 个动作，${result.failures.size} 个失败：${result.failures.first()}")
            else -> ActionOutcome(true, "目标宏执行了 ${result.actionsRun} 个动作")
        }
    }

    private fun setMacroEnabled(action: Action, exec: ExecutionContext): ActionOutcome {
        val target = exec.magic(action.string("macro_id")).trim()
        val before = ctx.engine.macroEnabled(target) ?: return ActionOutcome.failure("宏不存在：$target")
        val wanted = when (action.string("state", "on")) {
            "off" -> false
            "toggle" -> !before
            else -> true
        }
        if (!ctx.engine.setMacroEnabled(target, wanted)) return ActionOutcome(true, "目标宏本来就是${if (wanted) "启用" else "禁用"}状态")
        return ActionOutcome(true, if (wanted) "已启用" else "已禁用")
    }

    private fun deleteMacro(action: Action, exec: ExecutionContext): ActionOutcome {
        val target = exec.magic(action.string("macro_id")).trim().ifBlank { exec.macro.id }
        if (!ctx.engine.deleteMacro(target)) return ActionOutcome.failure("宏不存在：$target")
        return ActionOutcome(true, if (target == exec.macro.id) "当前宏已删除，本次运行继续到结束" else "已删除")
    }

    private fun clearVariables(action: Action, exec: ExecutionContext): ActionOutcome {
        when (action.string("scope", "local")) {
            "local" -> exec.local.clear()
            "global" -> exec.global.names().forEach { exec.global.remove(it) }
            else -> {
                exec.local.clear()
                exec.global.names().forEach { exec.global.remove(it) }
            }
        }
        return ActionOutcome.OK
    }

    private fun deleteVariable(action: Action, exec: ExecutionContext): ActionOutcome {
        val name = exec.magic(action.string("name")).trim()
        if (name.isBlank()) return ActionOutcome.failure("变量名为空")
        if (action.string("scope", "local") == "global") exec.global.remove(name) else exec.local.remove(name)
        return ActionOutcome.OK
    }

    private fun exportLog(action: Action, exec: ExecutionContext): ActionOutcome {
        val text = ctx.engine.logDump()
        if (text.isBlank()) return ActionOutcome(true, "运行日志为空，没有可导出的内容")
        val file = FileActions.resolve(ctx, exec.magic(action.string("path", "Documents/macrorestore-log.txt")))
            ?: return ActionOutcome.failure("路径不合法")
        return try {
            file.parentFile?.mkdirs()
            file.writeText(text)
            ActionOutcome(true, "已导出到 ${file.absolutePath}")
        } catch (e: Exception) {
            ActionOutcome.failure("写入失败：${e.message}")
        }
    }
}
