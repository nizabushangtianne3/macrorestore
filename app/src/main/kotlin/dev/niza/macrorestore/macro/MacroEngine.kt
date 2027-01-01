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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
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
    /** 每个宏正在运行的实例（原版允许一个宏同时跑多个实例；「取消活动宏」按实例取消）。 */
    private val instances = ConcurrentHashMap<String, CopyOnWriteArrayList<MacroInstance>>()
    private val waiters = CopyOnWriteArrayList<Pair<(TriggerContextInfo) -> Boolean, CompletableDeferred<TriggerContextInfo>>>()
    private val namedMutexes = ConcurrentHashMap<String, Mutex>()
    private val lastRun = ConcurrentHashMap<String, Long>()

    private class MacroInstance(val job: Job, val exec: ExecutionContext)

    private class MacroCallStack(val ids: Set<String>) : kotlin.coroutines.AbstractCoroutineContextElement(Key) {
        companion object Key : kotlin.coroutines.CoroutineContext.Key<MacroCallStack>
    }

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
        // 「等待触发器」的宏挂在总线上：匹配到就唤醒（不受宏启停与触发器配置影响，匹配器由动作自己带）
        waiters.forEach { (matcher, deferred) -> if (runCatching { matcher(stamped) }.getOrDefault(false)) deferred.complete(stamped) }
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
        launch(macro, trigger, TriggerContextInfo("manual", triggerGuid = trigger.guid, macroId = macro.id, variables = mapOf("invoked_by" to "manual"), timestamp = state.now()))
    }

    /** 强制运行：不管触发器是否匹配（用于「试运行」）；[checkConstraints] 为真时仍检查宏级约束。 */
    suspend fun runNow(macro: Macro, checkConstraints: Boolean = true): MacroRunResult {
        val trigger = macro.triggers.firstOrNull { it.enabled }
        val context = TriggerContextInfo("manual", triggerGuid = trigger?.guid, macroId = macro.id, variables = mapOf("invoked_by" to "test_run"), timestamp = state.now())
        return executeMacro(macro, trigger, context, checkConstraints)
    }

    fun clearLog() {
        _log.value = emptyList()
    }

    fun isEnabled(macroId: String): Boolean? = _macros.value.firstOrNull { it.id == macroId }?.enabled

    fun isRunning(macroId: String): Boolean = macroId in _running.value

    /** 某宏最近一次开始的时刻（约束「上次运行距今」与小部件显示用）。 */
    fun lastRunTime(macroId: String): Long? = lastRun[macroId]

    /** 「禁用/启用 MacroDroid」。变化时派发 engine_paused_changed 事件。 */
    fun setPaused(value: Boolean) {
        if (paused == value) return
        paused = value
        dispatch(TriggerContextInfo("engine_paused_changed", variables = mapOf("enabled" to (!value).toString())))
    }

    /** 运行另一个宏（动作「运行宏」）。目标不存在、或在当前调用链里已经在跑（自己等自己、A→B→A 没有尽头，原版 invokeActionsPreventInfiniteLoop）返回 null。 */
    suspend fun runMacroById(macroId: String): MacroRunResult? {
        val macro = _macros.value.firstOrNull { it.id == macroId } ?: return null
        if (macroId in currentCoroutineContext()[MacroCallStack]?.ids.orEmpty()) return null
        val context = TriggerContextInfo(
            "invoked",
            macroId = macro.id,
            variables = mapOf("macro_id" to macro.id, "macro_name" to macro.name, "invoked_by" to "run_macro"),
        )
        return executeMacro(macro, macro.triggers.firstOrNull { it.enabled }, context, true)
    }

    /** 「运行宏（不等待）」：目标不存在返回 false；否则排进调度立即返回（原版允许同一宏多个实例并行，不再因「正在运行」拒绝）。[source] 记录调用来源（场景/悬浮按钮/通知按钮…）。 */
    fun launchMacroById(macroId: String, source: String = "run_macro"): Boolean {
        val macro = _macros.value.firstOrNull { it.id == macroId } ?: return false
        val context = TriggerContextInfo(
            "invoked",
            macroId = macro.id,
            variables = mapOf("macro_id" to macro.id, "macro_name" to macro.name, "invoked_by" to source),
        )
        scope.launch { executeMacro(macro, macro.triggers.firstOrNull { it.enabled }, context, true) }
        return true
    }

    /** 按触发器派发一次事件并立即运行目标宏（悬浮文字/场景等「被调用」入口；不检查宏的触发器是否匹配）。 */
    fun invokeMacro(macroId: String, source: String): Boolean = launchMacroById(macroId, source)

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
        // 原版允许一个宏同时跑多个实例（canInvoke 不看是否正在运行），这里不再按宏加互斥锁串行化；
        // 每个运行中的实例登记在表里，「取消活动宏」动作按实例取消（取消协程 + 置 cancelled 标志）。
        val exec = ExecutionContext(macro, trigger, context, global, state, state.now(), state.zone())
        val instance = MacroInstance(currentCoroutineContext().job, exec)
        instances.getOrPut(macro.id) { CopyOnWriteArrayList() } += instance
        _running.update { it + macro.id }
        try {
            // 调用链：本宏 + 触发它的宏（run_macro 等待）……，供 runMacroById 拒绝自等待
            val stack = currentCoroutineContext()[MacroCallStack]?.ids.orEmpty() + macro.id
            return withContext(MacroCallStack(stack)) { runInstance(macro, trigger, context, checkConstraints, exec) }
        } catch (e: CancellationException) {
            log(LogLevel.Info, macro, "已取消：实例被「取消活动宏」或调用方终止")
            throw e
        } finally {
            exec.onFinish.forEach { runCatching(it) }
            instances[macro.id]?.let { list -> list -= instance; if (list.isEmpty()) instances.remove(macro.id, list) }
            _running.update { current -> if (instances[macro.id]?.isEmpty() != false) current - macro.id else current }
        }
    }

    private suspend fun runInstance(
        macro: Macro,
        trigger: Trigger?,
        context: TriggerContextInfo,
        checkConstraints: Boolean,
        exec: ExecutionContext,
    ): MacroRunResult {
        exec.onGlobalVariableChanged = { name, value ->
            scope.launch { dispatch(TriggerContextInfo("variable_changed", variables = mapOf("variable_name" to name, "variable_value" to value))) }
        }
        val started = exec.startedAt
        lastRun[macro.id] = started
        val triggerName = trigger?.let { catalogs.trigger(it.typeId)?.name }
        val header = buildString {
            append("开始执行")
            if (triggerName != null) append("（触发：").append(triggerName).append("）")
        }
        log(LogLevel.Info, macro, header)
        if (checkConstraints && !checkMacroConstraints(macro, exec)) {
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
        return MacroRunResult(macro.id, triggerName, started, finished, counter.run, counter.failures.toList())
    }

    /** 宏级约束：[Macro.constraintLogic] 为 or 时任一启用的约束满足即可（原版 isConstraintOrCondition）；and 时全部满足。 */
    private fun checkMacroConstraints(macro: Macro, exec: ExecutionContext): Boolean {
        if (macro.constraintLogic != "or") return checkConstraints(macro.constraints, exec, macro, "宏级")
        val enabled = macro.constraints.filter { it.enabled }
        if (enabled.isEmpty()) return true
        val met = enabled.any { constraint ->
            val info = catalogs.constraint(constraint.typeId)
            if (info == null) false else runCatching { info.evaluate(constraint, exec) }.getOrElse { false }
        }
        if (!met) log(LogLevel.Info, macro, "未执行：宏级约束（或）全都不满足")
        return met
    }

    /** 数值转字符串：整数值不带小数点（整数 +1/-1 不变成 "3.0"）。 */
    private fun formatNumber(value: Double): String = if (value.isFinite() && value == Math.floor(value)) value.toLong().toString() else value.toString()

    /** 「取消活动宏」：取消 [macroId] 的全部运行实例，[except] 指向的实例除外（「仅其他实例」）。返回取消的实例数。 */
    fun cancelMacroInstances(macroId: String, except: ExecutionContext? = null): Int {
        val targets = instances[macroId]?.filter { it.exec !== except } ?: return 0
        targets.forEach { instance ->
            instance.exec.cancelled = true
            instance.job.cancel(CancellationException("cancelled by cancel_active_macro"))
        }
        return targets.size
    }

    fun instanceCount(macroId: String): Int = instances[macroId]?.size ?: 0

    /** 「等待触发器」：把匹配器挂到事件总线上，直到事件到来或超时；宏被取消时由调用方的协程取消兜底。 */
    suspend fun awaitEvent(timeoutMs: Long, matcher: (TriggerContextInfo) -> Boolean): TriggerContextInfo? {
        val deferred = CompletableDeferred<TriggerContextInfo>()
        val entry = matcher to deferred
        waiters += entry
        return try {
            withTimeoutOrNull(timeoutMs) { deferred.await() }
        } finally {
            waiters -= entry
        }
    }

    /** 命名互斥锁：wait 为真时挂起直到拿到；为假时占用中直接返回 false。释放必须在宏结束时兜底（ExecutionContext.onFinish）。 */
    suspend fun acquireMutex(name: String, wait: Boolean): Boolean {
        val mutex = namedMutexes.getOrPut(name) { Mutex() }
        if (wait) {
            mutex.lock()
            return true
        }
        return mutex.tryLock()
    }

    fun releaseMutex(name: String) {
        namedMutexes[name]?.let { if (it.isLocked) it.unlock() }
    }

    /** 启用/禁用某分类下的全部宏，返回改动的宏数。 */
    fun setCategoryEnabled(category: String, enabled: Boolean): Int {
        val changed = _macros.value.filter { it.category == category && it.enabled != enabled }
        if (changed.isEmpty()) return 0
        replaceMacros(_macros.value.map { if (it.category == category) it.copy(enabled = enabled) else it })
        return changed.size
    }

    /** 启用/禁用某个宏里的一个触发器；返回是否改动。 */
    fun setTriggerEnabled(macroId: String, triggerGuid: String, enabled: Boolean): Boolean {
        val macro = _macros.value.firstOrNull { it.id == macroId } ?: return false
        val trigger = macro.triggers.firstOrNull { it.guid == triggerGuid } ?: return false
        if (trigger.enabled == enabled) return false
        replaceMacros(_macros.value.map { if (it.id == macroId) it.copy(triggers = it.triggers.map { t -> if (t.guid == triggerGuid) t.copy(enabled = enabled) else t }) else it })
        return true
    }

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
                ControlFlow.If, ControlFlow.ElseIf -> {
                    val condition = action.string("condition")
                    val taken = exec.evaluate(condition)
                    log(LogLevel.Debug, exec.macro, "${info.name}「$condition」→ ${if (taken) "真" else "假"}")
                    if (taken) {
                        // 分支体作为子区间执行：体内的 Break/Continue/Stop 原样向外传；跑完后跳过整条 else-if/else 链
                        val branchEnd = findBranch(actions, index)
                        val flow = runRange(actions, exec, index + 1, branchEnd, counter, depth)
                        if (flow != Flow.Normal) return flow
                        index = chainEnd(actions, branchEnd) + 1
                    } else {
                        val branch = findBranch(actions, index)
                        // 跳到同层的 Else If 继续判断；Else/End If 则越过它
                        index = if (branch < actions.size && actions[branch].typeId == "else_if") branch else branch + 1
                    }
                }
                ControlFlow.Else -> index = findEndIf(actions, index) + 1
                ControlFlow.EndIf -> index++
                ControlFlow.RepeatStart -> {
                    val end = findRepeatEnd(actions, index)
                    val mode = action.string("mode", "count")
                    val outerIndex = exec.loopIndex
                    var flow = Flow.Normal
                    val items = if (mode == "for_each") exec.magic(action.string("list")).lines().filter { it.isNotEmpty() } else emptyList()
                    val itemVariable = action.string("item_variable", "item")
                    val count = action.int("count", 1).coerceIn(0, 10_000)
                    var round = 0
                    var capped = false
                    while (true) {
                        round++
                        val again = when (mode) {
                            "while" -> round <= MAX_UNBOUNDED_ROUNDS && exec.evaluate(action.string("condition"))
                            "until" -> round <= MAX_UNBOUNDED_ROUNDS && !exec.evaluate(action.string("condition"))
                            "for_each" -> round <= items.size
                            else -> round <= count
                        }
                        if (!again) {
                            capped = round > MAX_UNBOUNDED_ROUNDS
                            break
                        }
                        if (exec.cancelled) {
                            flow = Flow.Cancel
                            break
                        }
                        exec.loopIndex = round
                        if (mode == "for_each") exec.local[itemVariable] = items[round - 1]
                        flow = runRange(actions, exec, index + 1, end, counter, depth + 1)
                        if (flow == Flow.Break) {
                            flow = Flow.Normal
                            break
                        }
                        if (flow == Flow.Cancel) break
                    }
                    exec.loopIndex = outerIndex
                    if (capped) {
                        counter.fail("${info.name}：条件始终未变，已到 $MAX_UNBOUNDED_ROUNDS 轮上限")
                        log(LogLevel.Warn, exec.macro, "⚠ ${info.name}：达到 $MAX_UNBOUNDED_ROUNDS 轮上限仍未结束")
                    }
                    if (flow == Flow.Cancel) return Flow.Cancel
                    index = end + 1
                }
                ControlFlow.RepeatEnd -> index++
                ControlFlow.Label -> index++
                ControlFlow.Goto -> {
                    val target = findLabel(actions, index, action.string("name").trim())
                    if (target == null) {
                        counter.fail("跳转标签不存在：${action.string("name")}")
                        log(LogLevel.Warn, exec.macro, "⚠ 跳转标签不存在：${action.string("name")}")
                        index++
                    } else {
                        counter.run++
                        log(LogLevel.Debug, exec.macro, "跳转到标签「${action.string("name")}」")
                        index = target + 1
                    }
                }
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
                        val operation = action.string("operation", "set")
                        // 原版 SetVariableAction 除了直接赋值还有：布尔「取反」、整数「+1」「-1」、「随机值 min -> max」（2027-01-01 对照反编译源码补齐）
                        val value = when (operation) {
                            "invert" -> if (exec.resolve(name)?.equals("true", ignoreCase = true) == true) "false" else "true"
                            "increment", "decrement" -> {
                                val current = exec.resolve(name)?.trim()?.toDoubleOrNull() ?: 0.0
                                formatNumber(if (operation == "increment") current + 1 else current - 1)
                            }
                            "random" -> {
                                val min = exec.magic(action.string("min")).trim().toDoubleOrNull() ?: 0.0
                                val max = exec.magic(action.string("max")).trim().toDoubleOrNull() ?: min
                                if (min == Math.floor(min) && max == Math.floor(max)) min.toLong() + kotlin.random.Random.nextLong((max - min).toLong() + 1)
                                else min + kotlin.random.Random.nextDouble() * (max - min)
                            }
                            else -> exec.magic(action.string("value"))
                        }.toString()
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
                    if (outcome.cancel) {
                        log(LogLevel.Info, exec.macro, "⏹ ${info.name}：${outcome.message ?: "要求结束宏"}")
                        exec.cancelled = true
                        return Flow.Cancel
                    }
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
    /** 动作序列执行后的流向：Normal 继续；Break/Continue 交给最近的 Repeat；Cancel 表示宏被停止或取消。 */
    private enum class Flow { Normal, Break, Continue, Cancel }

    private val MAX_UNBOUNDED_ROUNDS = 100_000

    /** If 为假时要跳到的地方：同层的 Else If / Else / End If。找不到返回 actions.size。 */
    private fun findBranch(actions: List<Action>, ifIndex: Int): Int {
        var depth = 0
        for (index in ifIndex + 1 until actions.size) {
            when (actions[index].typeId) {
                "if" -> depth++
                "end_if" -> if (depth == 0) return index else depth--
                "else" -> if (depth == 0) return index
                "else_if" -> if (depth == 0) return index
            }
        }
        return actions.size
    }

    /** 分支体跑完后要越过的终点：branchEnd 本身是 End If 就是它，否则（Else If/Else）跳到与之配对的 End If。 */
    private fun chainEnd(actions: List<Action>, branchEnd: Int): Int =
        if (branchEnd < actions.size && actions[branchEnd].typeId == "end_if") branchEnd else findEndIf(actions, branchEnd)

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

    /** 同层里名为 [name] 的 Label（只能向后跳，不能跳进/跳出循环或分支体）。找不到返回 null。 */
    private fun findLabel(actions: List<Action>, from: Int, name: String): Int? {
        var depth = 0
        for (index in from + 1 until actions.size) {
            when (catalogs.action(actions[index].typeId)?.controlFlow) {
                ControlFlow.RepeatStart, ControlFlow.If -> depth++
                ControlFlow.RepeatEnd, ControlFlow.EndIf -> if (depth == 0) return null else depth--
                ControlFlow.Label -> if (depth == 0 && actions[index].string("name").trim() == name) return index
                else -> Unit
            }
        }
        return null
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
        // 「系统日志出现条目」触发器（MacroDroid 的 SystemLogTrigger 盯的是它自己的运行日志，不是 logcat）。
        // 由这个触发器触发的宏再写日志时不再派发，避免自己触发自己转圈。
        if (!inSystemLogDispatch.getAndSet(true)) {
            scope.launch {
                try {
                    onEvent(TriggerContextInfo("system_log", variables = mapOf("log_text" to message, "log_macro" to macro.name)))
                } finally {
                    inSystemLogDispatch.set(false)
                }
            }
        }
    }

    private val inSystemLogDispatch = java.util.concurrent.atomic.AtomicBoolean(false)
}
