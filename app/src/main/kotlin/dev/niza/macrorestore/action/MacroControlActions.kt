package dev.niza.macrorestore.action

import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.common.Stopwatches
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.ui.MainActivity
import java.util.WeakHashMap

/**
 * 宏控制与变量类动作：运行/启停/删除宏、暂停或恢复引擎、清空/删除变量、写/清/导出日志，
 * 以及流程类：互斥锁、等待触发器、秒表、分类/触发器启停、宏导入导出、打开日志界面。
 */
class MacroControlActions(private val ctx: ActionContext) : ActionHandler {
    /** 每次运行仍持有的互斥锁：宏结束时只释放这些，避免误放别的宏后来拿到的锁。 */
    private val heldMutexes = WeakHashMap<ExecutionContext, MutableSet<String>>()

    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "run_macro" -> runMacro(action, exec)
            "cancel_active_macro" -> cancelActiveMacro(action, exec)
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
            "mutex" -> mutex(action, exec)
            "mutex_end" -> mutexEnd(action, exec)
            "wait_until_trigger" -> waitUntilTrigger(action, exec)
            "stopwatch" -> stopwatch(action, exec)
            "set_category_enabled" -> setCategoryEnabled(action, exec)
            "set_trigger_enabled" -> setTriggerEnabled(action, exec)
            "export_macros" -> exportMacros(action, exec)
            "import_macros" -> importMacros(action, exec)
            "open_log" -> openLog()
            else -> null
        }

    private suspend fun runMacro(action: Action, exec: ExecutionContext): ActionOutcome {
        val target = exec.magic(action.string("macro_id")).trim()
        if (target.isBlank()) return ActionOutcome.failure("未选择要运行的宏")
        if (action.string("wait", "true") == "false") {
            return if (ctx.engine.launchMacro(target)) ActionOutcome(true, "已排进调度，不等待")
            else ActionOutcome.failure("目标宏不存在：$target")
        }
        if (target == exec.macro.id) return ActionOutcome.failure("不能等待自己结束（会死锁）；请改选「不等待」")
        val result = ctx.engine.runMacro(target) ?: return ActionOutcome.failure("目标宏不存在：$target")
        return when {
            result.skipped -> ActionOutcome(false, "目标宏未执行：${result.reason}")
            result.failures.isNotEmpty() -> ActionOutcome(false, "目标宏执行了 ${result.actionsRun} 个动作，${result.failures.size} 个失败：${result.failures.first()}")
            else -> ActionOutcome(true, "目标宏执行了 ${result.actionsRun} 个动作")
        }
    }

    /**
     * 「取消活动宏」（原版 CancelActiveMacroAction）：取消目标宏还没执行的动作。宏留空 = 本宏；
     * scope=all 取消包括本实例在内的全部实例（本实例走到下一个动作前就停），scope=other 只取消其他实例、本实例继续。
     */
    private fun cancelActiveMacro(action: Action, exec: ExecutionContext): ActionOutcome {
        val target = exec.magic(action.string("macro_id")).trim().ifBlank { exec.macro.id }
        val includeCurrent = action.string("scope", "all") == "all"
        if (ctx.engine.macroEnabled(target) == null) return ActionOutcome.failure("宏不存在：$target")
        // 本实例不取消协程（取消后这条动作的说明就没了），只置 cancelled 标志，引擎在下一个动作前停下；其他实例直接取消协程
        val except = if (target == exec.macro.id) exec else null
        val count = ctx.engine.cancelMacroInstances(target, except)
        val message = "已取消「$target」的 $count 个其他实例"
        return if (target == exec.macro.id && includeCurrent) ActionOutcome.cancel("$message，并终止本实例的后续动作") else ActionOutcome(true, message)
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

    private suspend fun mutex(action: Action, exec: ExecutionContext): ActionOutcome {
        val name = exec.magic(action.string("name")).trim().ifBlank { "default" }
        val wait = action.string("mode", "wait") != "skip"
        if (!ctx.engine.acquireMutex(name, wait)) return ActionOutcome.cancel("互斥锁「$name」正被占用，跳过本宏余下部分")
        synchronized(heldMutexes) { heldMutexes.getOrPut(exec) { LinkedHashSet() } += name }
        exec.onFinish += {
            val stillHeld = synchronized(heldMutexes) { heldMutexes.remove(exec)?.toList() }.orEmpty()
            stillHeld.forEach { ctx.engine.releaseMutex(it) }
        }
        return ActionOutcome(true, if (wait) "已持有互斥锁「$name」" else "互斥锁「$name」空闲，已持有")
    }

    private fun mutexEnd(action: Action, exec: ExecutionContext): ActionOutcome {
        val name = exec.magic(action.string("name")).trim().ifBlank { "default" }
        val owned = synchronized(heldMutexes) { heldMutexes[exec]?.remove(name) } == true
        if (owned) ctx.engine.releaseMutex(name)
        return ActionOutcome(true, if (owned) "已释放互斥锁「$name」" else "本宏没有持有互斥锁「$name」，无需释放")
    }

    private suspend fun waitUntilTrigger(action: Action, exec: ExecutionContext): ActionOutcome {
        val event = action.string("event", "screen_on")
        val filter = exec.magic(action.string("filter")).trim()
        val timeoutMs = action.int("timeout", 60).coerceIn(1, 86_400) * 1000L
        val result = ctx.engine.awaitEvent(timeoutMs) { info ->
            info.eventType == event && (filter.isEmpty() || info.variables.values.any { it.contains(filter, ignoreCase = true) })
        }
        val label = ActionCatalog.WAIT_EVENTS.firstOrNull { it.id == event }?.label ?: event
        return if (result == null) {
            ActionOutcome.failure("等待「$label」超时（${timeoutMs / 1000} 秒），继续执行")
        } else {
            ActionOutcome(true, "等到「$label」" + result.variables.entries.joinToString(prefix = "：", separator = "，") { "${it.key}=${it.value}" })
        }
    }

    private fun stopwatch(action: Action, exec: ExecutionContext): ActionOutcome {
        val name = exec.magic(action.string("name", "default")).trim().ifBlank { "default" }
        val now = exec.state.now()
        when (action.string("operation", "start")) {
            "pause" -> Stopwatches.pause(name, now)
            "reset" -> Stopwatches.reset(name)
            "restart" -> Stopwatches.start(name, now, reset = true)
            else -> Stopwatches.start(name, now, reset = false)
        }
        return ActionOutcome(true, "{stopwatch_$name} = ${Stopwatches.format(name, now)}")
    }

    private fun setCategoryEnabled(action: Action, exec: ExecutionContext): ActionOutcome {
        val category = exec.magic(action.string("category")).trim()
        if (category.isEmpty()) return ActionOutcome.failure("分类名为空")
        val wanted = action.string("state", "on") != "off"
        val changed = ctx.engine.setCategoryEnabled(category, wanted)
        return ActionOutcome(true, if (changed == 0) "分类「$category」里没有需要改动的宏" else "已${if (wanted) "启用" else "禁用"} $changed 个宏")
    }

    private fun setTriggerEnabled(action: Action, exec: ExecutionContext): ActionOutcome {
        val macroId = exec.magic(action.string("macro_id")).trim()
        val guid = exec.magic(action.string("trigger_guid")).trim()
        val wanted = action.string("state", "on") != "off"
        if (guid.isEmpty()) return ActionOutcome.failure("触发器 GUID 为空")
        return if (ctx.engine.setTriggerEnabled(macroId, guid, wanted)) {
            ActionOutcome(true, if (wanted) "触发器已启用" else "触发器已禁用")
        } else {
            ActionOutcome(true, "触发器本来就是该状态，或宏/GUID 不存在")
        }
    }

    private fun exportMacros(action: Action, exec: ExecutionContext): ActionOutcome {
        val json = ctx.engine.macrosJson()
        val file = FileActions.resolve(ctx, exec.magic(action.string("path", "Documents/macrorestore-macros.json")))
            ?: return ActionOutcome.failure("路径不合法")
        return try {
            file.parentFile?.mkdirs()
            file.writeText(json)
            ActionOutcome(true, "已导出到 ${file.absolutePath}（${json.length / 1024} KB）")
        } catch (e: Exception) {
            ActionOutcome.failure("写入失败：${e.message}")
        }
    }

    private fun importMacros(action: Action, exec: ExecutionContext): ActionOutcome {
        val file = FileActions.resolve(ctx, exec.magic(action.string("path"))) ?: return ActionOutcome.failure("路径不合法")
        if (!file.isFile) return ActionOutcome.failure("文件不存在：${file.name}")
        val text = try { file.readText() } catch (e: Exception) { return ActionOutcome.failure("读取失败：${e.message}") }
        val count = ctx.engine.importMacros(text)
        return if (count == 0) ActionOutcome.failure("文件里没有可导入的宏") else ActionOutcome(true, "导入了 $count 个宏")
    }

    private fun openLog(): ActionOutcome {
        return try {
            ctx.context.startActivity(
                android.content.Intent(ctx.context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_OPEN_LOG, true)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            ActionOutcome.OK
        } catch (e: Exception) {
            ActionOutcome.failure("打开失败：${e.message}")
        }
    }
}
