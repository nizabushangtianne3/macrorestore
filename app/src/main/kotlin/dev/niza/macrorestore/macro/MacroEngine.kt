package dev.niza.macrorestore.macro
import dev.niza.macrorestore.common.ActionExecutor
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.common.SystemState
import dev.niza.macrorestore.common.VariableStore

import dev.niza.macrorestore.action.Action
import dev.niza.macrorestore.constraint.Constraint
import dev.niza.macrorestore.triggers.Trigger
import dev.niza.macrorestore.triggers.TriggerContextInfo
import dev.niza.macrorestore.common.Catalogs
import dev.niza.macrorestore.action.ControlFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

enum class LogLevel { Debug, Info, Warn, Error }

data class LogEntry(
    val id: Long,
    val time: Long,
    val macroId: String,
    val macroName: String,
    val level: LogLevel,
    val message: String,
)

data class MacroRunResult(
    val macroId: String,
    val triggerName: String?,
    val startedAt: Long,
    val finishedAt: Long,
    val actionsRun: Int,
    val failures: List<String>,
    val skipped: Boolean = false,
    val reason: String? = null,
)

/**
 * 宏引擎：持有宏列表，接收系统事件，找出匹配的宏并执行动作序列。
 *
 * - 事件分发：[onEvent] 对每个启用宏的每个触发器查注册表，事件类型在它的监听集合里且 matcher 为真才算命中；
   边沿触发的触发器只在「不满足→满足」的那一次命中，避免电量、WiFi 这类状态每变化一次就重复执行。
 * - 同一宏的事件串行执行（同一宏的第二次触发排队，不会并行跑两份）；不同宏并行。
 * - 控制流 If/Else/End If、Repeat/End Repeat、Stop 由引擎自己处理，普通动作交给 [ActionExecutor]。
 * - 动作失败不会中断宏（记录错误后继续），与 MacroDroid 的默认行为一致。
 */
class MacroEngine(
    private val state: SystemState,
    private val executor: ActionExecutor,
    private val global: VariableStore,
    private val scope: CoroutineScope,
    private val catalogs: Catalogs = Catalogs,
    private val logCapacity: Int = 300,
) {
    private val _macros = MutableStateFlow<List<Macro>>(emptyList())
    val macros: StateFlow<List<Macro>> = _macros.asStateFlow()

    private val _log = MutableStateFlow<List<LogEntry>>(emptyList())
    val log: StateFlow<List<LogEntry>> = _log.asStateFlow()

    private val _running = MutableStateFlow<Set<String>>(emptySet())
    val running: StateFlow<Set<String>> = _running.asStateFlow()

    @Volatile
    var minLogLevel: LogLevel = LogLevel.Debug

    /** 「禁用 MacroDroid」：为真时系统事件不再触发任何宏（手动/强制运行仍可）。 */
    @Volatile
    var paused: Boolean = false
        private set

    /** 宏列表被引擎自身改动（启停、删除）时的回调，宿主用它落盘；界面保存仍走 submit。 */
    @Volatile
    var onMacrosChanged: ((List<Macro>) -> Unit)? = null

    private val lock = Any()
    private var logCounter = 0L
    private val edgeMemory = HashMap<String, Boolean>()
    private val macroLocks = ConcurrentHashMap<String, Mutex>()

    private class RunCounter {
        var run = 0
        val failures = ArrayList<String>()

        fun fail(message: String) {
            failures += message
        }
    }

    /** 替换宏列表（界面保存、导入后调用）。被删掉的触发器不再占用边沿记忆。 */
    fun submit(macros: List<Macro>) {
        applyMacros(macros)
    }

    /** 启用状态变化要派发 macro_enabled_changed（给「宏已启用/禁用」触发器和约束用），submit 与引擎内改动共用。 */
    private fun applyMacros(macros: List<Macro>) {
        val before = _macros.value.associateBy { it.id }
        _macros.value = macros
        synchronized(lock) {
            val aliveTriggers = macros.flatMap { macro -> macro.triggers.map { "${macro.id}:${it.guid}" } }.toHashSet()
            edgeMemory.keys.retainAll(aliveTriggers)
            val aliveMacros = macros.map { it.id }.toHashSet()
            macroLocks.keys.retainAll(aliveMacros)
        }
        macros.filter { other -> before[other.id]?.enabled != null && before[other.id]?.enabled != other.enabled }.forEach { macro ->
            onEvent(
                TriggerContextInfo(
                    "macro_enabled_changed",
                    macroId = macro.id,
                    variables = mapOf("macro_id" to macro.id, "macro_name" to macro.name, "enabled" to macro.enabled.toString()),
                ),
            )
        }
    }

    /** 系统事件入口。非挂起：匹配到的宏在引擎的协程作用域里启动；引擎暂停（「禁用」）时系统事件一概不触发。 */
    fun onEvent(event: TriggerContextInfo) {
        if (paused) return
        dispatch(event)
    }

    /** 不看暂停开关的派发：引擎自身的状态变化（禁用/启用）要能被宏感知。 */
    private fun dispatch(event: TriggerContextInfo) {
        val stamped = event.withTimestamp(state.now())
        val snapshot = _macros.value
        val matches = ArrayList<Pair<Macro, Trigger>>()
        synchronized(lock) {
            for (macro in snapshot) {
                for (trigger in macro.triggers) {
                    val info = catalogs.trigger(trigger.typeId) ?: continue
                    if (stamped.eventType !in info.eventTypes) continue
                    if (!info.appliesTo(stamped)) continue
                    // 宏结束事件不触发宏自己（否则会无限自触发）
                    if (stamped.eventType == "macro_finished" && stamped.macroId == macro.id) continue
                    val matched = runCatching { info.matcher(trigger, stamped, state) }.getOrElse { false }
                    if (info.edgeTriggered(trigger)) {
                        val key = "${macro.id}:${trigger.guid}"
                        val previouslyMatched = edgeMemory[key] ?: false
                        edgeMemory[key] = matched
                        if (!matched || previouslyMatched) continue
                    }
                    if (matched && trigger.enabled && macro.enabled) matches += macro to trigger
                }
            }
        }
        for ((macro, trigger) in matches) {
            launch(macro, trigger, stamped.copy(macroId = macro.id))
        }
    }

    /** 手动触发：宏里要有启用的「手动触发」触发器，和界面上按运行按钮一致。 */
    fun fireManual(macroId: String) {
        val macro = _macros.value.firstOrNull { it.id == macroId } ?: return
        val trigger = macro.triggers.firstOrNull { it.enabled && it.typeId == "manual" } ?: return
        launch(macro, trigger, TriggerContextInfo("manual", triggerGuid = trigger.guid, macroId = macro.id, timestamp = state.now()))
    }

    /** 强制运行：不管触发器是否匹配（用于「试运行」）；[checkConstraints] 为真时仍检查宏级约束。 */
    suspend fun runNow(macro: Macro, checkConstraints: Boolean = true): MacroRunResult {
        val trigger = macro.triggers.firstOrNull { it.enabled }
        val context = TriggerContextInfo("manual", triggerGuid = trigger?.guid, macroId = macro.id, timestamp = state.now())
        return executeMacro(macro, trigger, context, checkConstraints)
    }

    fun clearLog() {
        _log.value = emptyList()
    }

    fun isEnabled(macroId: String): Boolean? = _macros.value.firstOrNull { it.id == macroId }?.enabled

    fun isRunning(macroId: String): Boolean = macroId in _running.value

    /** 「禁用/启用 MacroDroid」。变化时派发 engine_paused_changed 事件。 */
    fun setPaused(value: Boolean) {
        if (paused == value) return
        paused = value
        dispatch(TriggerContextInfo("engine_paused_changed", variables = mapOf("enabled" to (!value).toString())))
    }

    /** 运行另一个宏（动作「运行宏」）。目标正在运行时返回 null，不等待——调用方若就是它自己会死锁。 */
    suspend fun runMacroById(macroId: String): MacroRunResult? {
        val macro = _macros.value.firstOrNull { it.id == macroId } ?: return null
        if (macroId in _running.value) return null
        val context = TriggerContextInfo(
            "invoked",
            macroId = macro.id,
            variables = mapOf("macro_id" to macro.id, "macro_name" to macro.name),
        )
        return executeMacro(macro, macro.triggers.firstOrNull { it.enabled }, context, true)
    }

    /** 「运行宏（不等待）」：目标不存在或正在运行返回 false；否则排进调度立即返回。 */
    fun launchMacroById(macroId: String): Boolean {
        val macro = _macros.value.firstOrNull { it.id == macroId } ?: return false
        if (macroId in _running.value) return false
        val context = TriggerContextInfo(
            "invoked",
            macroId = macro.id,
            variables = mapOf("macro_id" to macro.id, "macro_name" to macro.name),
        )
        scope.launch { executeMacro(macro, macro.triggers.firstOrNull { it.enabled }, context, true) }
        return true
    }

    /** 启用/禁用一个宏；返回是否有变化。 */
    fun setMacroEnabled(macroId: String, enabled: Boolean): Boolean {
        val current = _macros.value.firstOrNull { it.id == macroId } ?: return false
        if (current.enabled == enabled) return false
        replaceMacros(_macros.value.map { if (it.id == macroId) it.copy(enabled = enabled) else it })
        return true
    }

    fun deleteMacro(macroId: String): Boolean {
        if (_macros.value.none { it.id == macroId }) return false
        replaceMacros(_macros.value.filterNot { it.id == macroId })
        return true
    }

    /** 动作「写入运行日志」：以 Info 级别挂在指定宏名下。 */
    fun logAction(macro: Macro, text: String) = log(LogLevel.Info, macro, text)

    /** 日志全文（动作「导出运行日志」）：每行「本地时间 [级别] 宏名: 内容」。 */
    fun logDump(): String {
        val zone = state.zone()
        return _log.value.joinToString("\n") { entry ->
            val time = java.time.Instant.ofEpochMilli(entry.time).atZone(zone).toLocalDateTime()
            "[$time] [${entry.level}] ${entry.macroName}: ${entry.message}"
        }
    }

    private fun replaceMacros(macros: List<Macro>) {
        applyMacros(macros)
        onMacrosChanged?.invoke(macros)
    }

    private fun launch(macro: Macro, trigger: Trigger, context: TriggerContextInfo) {
        scope.launch { executeMacro(macro, trigger, context, true) }
    }

    private suspend fun executeMacro(
        macro: Macro,
        trigger: Trigger?,
        context: TriggerContextInfo,
        checkConstraints: Boolean,
    ): MacroRunResult {
        val mutex = macroLocks.getOrPut(macro.id) { Mutex() }
        return mutex.withLock {
            _running.update { it + macro.id }
            try {
                val started = state.now()
                val exec = ExecutionContext(macro, trigger, context, global, state, started, state.zone())
                val triggerName = trigger?.let { catalogs.trigger(it.typeId)?.name }
                val header = buildString {
                    append("开始执行")
                    if (triggerName != null) append("（触发：").append(triggerName).append("）")
                }
                log(LogLevel.Info, macro, header)
                if (checkConstraints && !checkConstraints(macro.constraints, exec, macro, "宏级")) {
                    val result = MacroRunResult(macro.id, triggerName, started, state.now(), 0, emptyList(), skipped = true, reason = "宏级约束不满足")
                    log(LogLevel.Info, macro, "未执行：宏级约束不满足")
                    return result
                }
                val counter = RunCounter()
                runRange(macro.actions, exec, 0, macro.actions.size, counter, 0)
                val finished = state.now()
                val summary = if (counter.failures.isEmpty()) {
                    "执行完成：${counter.run} 个动作"
                } else {
                    "执行完成：${counter.run} 个动作，${counter.failures.size} 个失败"
                }
                log(if (counter.failures.isEmpty()) LogLevel.Info else LogLevel.Warn, macro, summary)
                scope.launch {
                    onEvent(
                        TriggerContextInfo(
                            "macro_finished",
                            macroId = macro.id,
                            variables = mapOf(
                                "macro_id" to macro.id, "macro_name" to macro.name,
                                "failures" to counter.failures.size.toString(), "actions_run" to counter.run.toString(),
                            ),
                        ),
                    )
                }
                MacroRunResult(macro.id, triggerName, started, finished, counter.run, counter.failures.toList())
            } finally {
                _running.update { it - macro.id }
            }
        }
    }

    /** 动作序列执行后的流向：Normal 继续；Break/Continue 交给最近的 Repeat；Cancel 表示宏被停止或取消。 */
    private enum class Flow { Normal, Break, Continue, Cancel }

    private suspend fun runRange(
        actions: List<Action>,
        exec: ExecutionContext,
        from: Int,
        to: Int,
        counter: RunCounter,
        depth: Int,
    ): Flow {
        var index = from
        while (index < to) {
            if (exec.cancelled) return Flow.Cancel
            val action = actions[index]
            val info = catalogs.action(action.typeId)
            if (info == null) {
                counter.fail("未知动作 ${action.typeId}")
                log(LogLevel.Warn, exec.macro, "未知动作类型：${action.typeId}，已跳过")
                index++
                continue
            }
            if (!action.enabled) {
                index++
                continue
            }
            when (info.controlFlow) {
                ControlFlow.If -> {
                    val condition = action.string("condition")
                    val taken = exec.evaluate(condition)
                    log(LogLevel.Debug, exec.macro, "If「$condition」→ ${if (taken) "真" else "假"}")
                    if (taken) index++ else index = findBranch(actions, index) + 1
                }
                ControlFlow.Else -> index = findEndIf(actions, index) + 1
                ControlFlow.EndIf -> index++
                ControlFlow.RepeatStart -> {
                    val end = findRepeatEnd(actions, index)
                    val count = action.int("count", 1).coerceIn(0, 10_000)
                    val outerIndex = exec.loopIndex
                    var flow = Flow.Normal
                    for (round in 1..count) {
                        if (exec.cancelled) {
                            flow = Flow.Cancel
                            break
                        }
                        exec.loopIndex = round
                        flow = runRange(actions, exec, index + 1, end, counter, depth + 1)
                        if (flow == Flow.Break) {
                            flow = Flow.Normal
                            break
                        }
                        if (flow == Flow.Cancel) break
                        // Continue：直接进入下一轮
                    }
                    exec.loopIndex = outerIndex
                    if (flow == Flow.Cancel) return Flow.Cancel
                    index = end + 1
                }
                ControlFlow.RepeatEnd -> index++
                ControlFlow.Break, ControlFlow.Continue -> {
                    counter.run++
                    if (depth == 0) {
                        // 宏顶层没有循环可跳：当作配置错误记一笔，但不能把后面的动作整个吞掉
                        val reason = "${info.name}：不在循环体内，已忽略"
                        counter.fail(reason)
                        log(LogLevel.Warn, exec.macro, "⚠ $reason")
                        index++
                    } else {
                        log(LogLevel.Debug, exec.macro, if (info.controlFlow == ControlFlow.Break) "跳出当前循环" else "进入下一轮循环")
                        return if (info.controlFlow == ControlFlow.Break) Flow.Break else Flow.Continue
                    }
                }
                ControlFlow.Stop -> {
                    counter.run++
                    log(LogLevel.Info, exec.macro, "动作要求停止宏，提前结束")
                    exec.cancelled = true
                    return Flow.Cancel
                }
                ControlFlow.SetVariable -> {
                    if (!checkConstraints(action.constraints, exec, exec.macro, "动作「${info.name}」")) {
                        index++
                        continue
                    }
                    counter.run++
                    val name = action.string("name")
                    if (name.isBlank()) {
                        counter.fail("${info.name}：变量名为空")
                        log(LogLevel.Error, exec.macro, "✗ ${info.name}：变量名为空")
                    } else {
                        val value = exec.magic(action.string("value"))
                        exec.setVariable(action.string("scope", "local"), name, value)
                        log(LogLevel.Debug, exec.macro, "✓ ${info.name}：$name = $value")
                    }
                    index++
                }
                ControlFlow.None -> {
                    if (!checkConstraints(action.constraints, exec, exec.macro, "动作「${info.name}」")) {
                        log(LogLevel.Debug, exec.macro, "跳过「${info.name}」：条目约束不满足")
                        index++
                        continue
                    }
                    counter.run++
                    val outcome = runCatching { executor.execute(action, exec) }
                        .getOrElse { ActionOutcome.failure(it.message ?: it::class.java.simpleName) }
                    if (outcome.success) {
                        log(LogLevel.Debug, exec.macro, "✓ ${info.name}" + (outcome.message?.let { "：$it" } ?: ""))
                    } else {
                        val reason = outcome.message ?: "失败"
                        counter.fail("${info.name}：$reason")
                        log(LogLevel.Error, exec.macro, "✗ ${info.name}：$reason")
                    }
                    index++
                }
            }
        }
        return Flow.Normal
    }
    /** If 为假时要跳到的地方：同层的 Else（进去执行 Else 分支）或 End If（整块跳过）。找不到返回 actions.size。 */
    private fun findBranch(actions: List<Action>, ifIndex: Int): Int {
        var depth = 0
        for (index in ifIndex + 1 until actions.size) {
            when (actions[index].typeId) {
                "if" -> depth++
                "end_if" -> if (depth == 0) return index else depth--
                "else" -> if (depth == 0) return index
            }
        }
        return actions.size
    }

    /** 从 Else 起跳到与之配对的 End If。找不到返回 actions.size。 */
    private fun findEndIf(actions: List<Action>, elseIndex: Int): Int {
        var depth = 0
        for (index in elseIndex + 1 until actions.size) {
            when (actions[index].typeId) {
                "if" -> depth++
                "end_if" -> if (depth == 0) return index else depth--
            }
        }
        return actions.size
    }

    private fun findRepeatEnd(actions: List<Action>, startIndex: Int): Int {
        var depth = 0
        for (index in startIndex + 1 until actions.size) {
            when (actions[index].typeId) {
                "repeat_start" -> depth++
                "repeat_end" -> if (depth == 0) return index else depth--
            }
        }
        return actions.size
    }

    private fun checkConstraints(list: List<Constraint>, exec: ExecutionContext, macro: Macro, owner: String): Boolean {
        for (constraint in list) {
            if (!constraint.enabled) continue
            val info = catalogs.constraint(constraint.typeId)
            if (info == null) {
                log(LogLevel.Warn, macro, "未知约束类型：${constraint.typeId}，按不满足处理")
                return false
            }
            val met = runCatching { info.evaluate(constraint, exec) }.getOrElse { false }
            if (!met) {
                log(LogLevel.Debug, macro, "$owner 约束未满足：${info.name}")
                return false
            }
        }
        return true
    }

    private fun log(level: LogLevel, macro: Macro, message: String) {
        if (level < minLogLevel) return
        val entry = LogEntry(++logCounter, state.now(), macro.id, macro.name, level, message)
        _log.update { (listOf(entry) + it).take(logCapacity) }
    }
}
