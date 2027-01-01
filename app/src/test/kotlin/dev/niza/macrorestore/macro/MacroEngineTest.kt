package dev.niza.macrorestore.macro
import dev.niza.macrorestore.common.ActionExecutor
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.common.InMemoryVariableStore
import dev.niza.macrorestore.common.SystemState
import dev.niza.macrorestore.common.VariableStore

import dev.niza.macrorestore.action.Action
import dev.niza.macrorestore.constraint.Constraint
import dev.niza.macrorestore.triggers.Trigger
import dev.niza.macrorestore.triggers.TriggerContextInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class MacroEngineTest {
    private class FakeState : SystemState {
        var nowMs = 1_700_000_000_000L
        var battery = 50
        var charging = false
        var screen = true
        var wifi = true
        var ssid: String? = "Home"
        var bluetooth = false
        var airplane = false
        var headphones = false
        var foreground: String? = "com.example"

        override fun now() = nowMs
        override fun zone(): ZoneId = ZoneId.of("Asia/Shanghai")
        override fun batteryPercent() = battery
        override fun isCharging() = charging
        override fun isScreenOn() = screen
        override fun isWifiConnected() = wifi
        override fun wifiSsid() = ssid
        override fun isBluetoothEnabled() = bluetooth
        override fun isAirplaneMode() = airplane
        override fun isHeadphonesConnected() = headphones
        override fun foregroundPackage() = foreground
    }

    private open class RecordingExecutor : ActionExecutor {
        val executed = ArrayList<Pair<String, Map<String, String>>>()
        /** 执行当时解析好 {变量} 的 toast 文案——循环结束后 loopIndex 会恢复，不能事后才算。 */
        val resolvedMessages = ArrayList<String>()
        var failFor: String? = null
        var delayMs = 0L
        var concurrent = 0
        var maxConcurrent = 0
        val seenContexts = ArrayList<ExecutionContext>()

        override suspend fun execute(action: Action, context: ExecutionContext): ActionOutcome {
            concurrent++
            maxConcurrent = maxOf(maxConcurrent, concurrent)
            try {
                if (delayMs > 0) delay(delayMs)
                executed += action.typeId to action.config
                seenContexts += context
                if (action.typeId == "toast" || action.typeId == "notification") {
                    resolvedMessages += context.magic(action.string("message", action.string("text")))
                }
                return if (action.typeId == failFor) ActionOutcome.failure("模拟失败") else ActionOutcome.OK
            } finally {
                concurrent--
            }
        }

        fun types() = executed.map { it.first }
    }

    private fun TestScope.engine(state: FakeState, executor: RecordingExecutor, store: VariableStore = InMemoryVariableStore()): MacroEngine {
        val engine = MacroEngine(state, executor, store, CoroutineScope(UnconfinedTestDispatcher(testScheduler)))
        engine.minLogLevel = LogLevel.Debug
        return engine
    }

    private fun smsEvent(sender: String = "10086", body: String = "余额不足") =
        TriggerContextInfo("sms_received", variables = mapOf("sms_sender" to sender, "sms_body" to body))

    @Test
    fun eventMatchesTriggerByTypeAndFilterAndPassesVariablesToActions() = runTest {
        val state = FakeState()
        val executor = RecordingExecutor()
        val engine = engine(state, executor)
        engine.submit(
            listOf(
                Macro(
                    id = "m1",
                    name = "短信提醒",
                    triggers = listOf(Trigger(typeId = "sms_received", config = mapOf("sender" to "10086"))),
                    actions = listOf(Action(typeId = "toast", config = mapOf("message" to "{sms_sender}: {sms_body}"))),
                ),
            ),
        )

        engine.onEvent(smsEvent(sender = "10010"))
        assertTrue(executor.executed.isEmpty(), "发件人不匹配不应触发")

        engine.onEvent(smsEvent())
        assertEquals(listOf("toast"), executor.types())
        assertEquals("10086: 余额不足", executor.seenContexts.single().magic("{sms_sender}: {sms_body}"))
        assertFalse(engine.log.value.isEmpty())
    }

    @Test
    fun disabledTriggerOrMacroNeverRuns() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        engine.submit(
            listOf(
                Macro(id = "a", triggers = listOf(Trigger(typeId = "screen_on", enabled = false)), actions = listOf(Action(typeId = "toast"))),
                Macro(id = "b", enabled = false, triggers = listOf(Trigger(typeId = "screen_on")), actions = listOf(Action(typeId = "toast"))),
                Macro(id = "c", triggers = listOf(Trigger(typeId = "screen_on")), actions = listOf(Action(typeId = "toast", enabled = false))),
            ),
        )
        engine.onEvent(TriggerContextInfo("screen_on"))
        assertTrue(executor.executed.isEmpty())
    }

    @Test
    fun macroConstraintBlocksWholeRun() = runTest {
        val state = FakeState().apply { nowMs = 1_700_000_000_000L } // 东八区 14:13
        val executor = RecordingExecutor()
        val engine = engine(state, executor)
        val macro = Macro(
            id = "m",
            triggers = listOf(Trigger(typeId = "manual")),
            actions = listOf(Action(typeId = "toast")),
            constraints = listOf(Constraint(typeId = "time_range", config = mapOf("start" to "22:00", "end" to "06:00"))),
        )
        engine.submit(listOf(macro))

        val blocked = engine.runNow(macro)
        assertTrue(blocked.skipped)
        assertEquals("宏级约束不满足", blocked.reason)
        assertTrue(executor.executed.isEmpty())

        val forced = engine.runNow(macro, checkConstraints = false)
        assertFalse(forced.skipped)
        assertEquals(1, forced.actionsRun)
    }

    @Test
    fun actionConstraintSkipsOnlyThatAction() = runTest {
        val state = FakeState().apply { wifi = false }
        val executor = RecordingExecutor()
        val engine = engine(state, executor)
        val macro = Macro(
            id = "m",
            triggers = listOf(Trigger(typeId = "manual")),
            actions = listOf(
                Action(typeId = "toast"),
                Action(typeId = "notification", constraints = listOf(Constraint(typeId = "wifi_connected"))),
                Action(typeId = "vibrate"),
            ),
        )
        val result = engine.runNow(macro)
        assertEquals(listOf("toast", "vibrate"), executor.types())
        assertEquals(2, result.actionsRun)
        assertTrue(result.failures.isEmpty())
    }

    @Test
    fun ifElseTakesTrueBranchAndSkipsElse() = runTest {
        val state = FakeState().apply { battery = 15 }
        val executor = RecordingExecutor()
        val engine = engine(state, executor)
        val macro = Macro(
            id = "m",
            triggers = listOf(Trigger(typeId = "manual")),
            actions = listOf(
                Action(typeId = "if", config = mapOf("condition" to "{battery_level} <= 20")),
                Action(typeId = "toast", config = mapOf("message" to "低")),
                Action(typeId = "else"),
                Action(typeId = "toast", config = mapOf("message" to "高")),
                Action(typeId = "end_if"),
                Action(typeId = "vibrate"),
            ),
        )
        engine.submit(listOf(macro))
        engine.fireManual("m")
        assertEquals(listOf("toast", "vibrate"), executor.types())
        assertEquals("低", executor.executed.first().second["message"])
    }

    @Test
    fun ifFalseJumpsIntoElseBranch() = runTest {
        val state = FakeState().apply { battery = 80 }
        val executor = RecordingExecutor()
        val engine = engine(state, executor)
        val macro = Macro(
            id = "m",
            triggers = listOf(Trigger(typeId = "manual")),
            actions = listOf(
                Action(typeId = "if", config = mapOf("condition" to "{battery_level} <= 20")),
                Action(typeId = "toast", config = mapOf("message" to "低")),
                Action(typeId = "else"),
                Action(typeId = "toast", config = mapOf("message" to "高")),
                Action(typeId = "end_if"),
                Action(typeId = "vibrate"),
            ),
        )
        val result = engine.runNow(macro)
        assertEquals(listOf("toast", "vibrate"), executor.types())
        assertEquals("高", executor.executed.first().second["message"])
        assertEquals(2, result.actionsRun)
    }

    @Test
    fun nestedIfInsideElseBlock() = runTest {
        val state = FakeState().apply { battery = 80; wifi = false }
        val executor = RecordingExecutor()
        val engine = engine(state, executor)
        val macro = Macro(
            id = "m",
            triggers = listOf(Trigger(typeId = "manual")),
            actions = listOf(
                Action(typeId = "if", config = mapOf("condition" to "{battery_level} <= 20")),
                Action(typeId = "toast", config = mapOf("message" to "外-真")),
                Action(typeId = "else"),
                Action(typeId = "if", config = mapOf("condition" to "{wifi_connected} == true")),
                Action(typeId = "toast", config = mapOf("message" to "内-真")),
                Action(typeId = "else"),
                Action(typeId = "toast", config = mapOf("message" to "内-假")),
                Action(typeId = "end_if"),
                Action(typeId = "toast", config = mapOf("message" to "外-假尾")),
                Action(typeId = "end_if"),
            ),
        )
        engine.runNow(macro)
        // Else 分支里先执行内层 If，再执行内层 End If 之后的那条
        assertEquals(listOf("内-假", "外-假尾"), executor.executed.map { it.second["message"] })
    }

    @Test
    fun ifWithoutElseSkipsToBlockEnd() = runTest {
        val state = FakeState().apply { battery = 80 }
        val executor = RecordingExecutor()
        val engine = engine(state, executor)
        val macro = Macro(
            id = "m",
            triggers = listOf(Trigger(typeId = "manual")),
            actions = listOf(
                Action(typeId = "if", config = mapOf("condition" to "{battery_level} <= 20")),
                Action(typeId = "toast"),
                Action(typeId = "end_if"),
                Action(typeId = "vibrate"),
            ),
        )
        engine.runNow(macro)
        assertEquals(listOf("vibrate"), executor.types())
    }

    @Test
    fun repeatRunsBlockWithLoopIndexAndSetVariable() = runTest {
        val executor = RecordingExecutor()
        val store = InMemoryVariableStore()
        val engine = engine(FakeState(), executor, store)
        val macro = Macro(
            id = "m",
            triggers = listOf(Trigger(typeId = "manual")),
            actions = listOf(
                Action(typeId = "repeat_start", config = mapOf("count" to "3")),
                Action(typeId = "toast", config = mapOf("message" to "第 {loop_index} 次")),
                Action(typeId = "set_variable", config = mapOf("name" to "last", "value" to "{loop_index}", "scope" to "local")),
                Action(typeId = "repeat_end"),
                Action(typeId = "notification", config = mapOf("text" to "最后 {last}")),
            ),
        )
        val result = engine.runNow(macro)
        assertEquals(7, result.actionsRun) // 3 轮 ×（toast + 设置变量）+ 通知
        assertEquals(listOf("第 1 次", "第 2 次", "第 3 次"), executor.resolvedMessages.take(3))
        assertEquals("最后 3", executor.resolvedMessages.last())
        assertEquals("3", executor.seenContexts.last().local["last"])
    }

    @Test
    fun stopMacroHaltsRemainingActions() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val macro = Macro(
            id = "m",
            triggers = listOf(Trigger(typeId = "manual")),
            actions = listOf(Action(typeId = "toast"), Action(typeId = "stop_macro"), Action(typeId = "vibrate")),
        )
        engine.runNow(macro)
        assertEquals(listOf("toast"), executor.types())
    }

    @Test
    fun edgeTriggeredFiresOnlyWhenConditionBecomesTrue() = runTest {
        val state = FakeState().apply { battery = 25 }
        val executor = RecordingExecutor()
        val engine = engine(state, executor)
        engine.submit(
            listOf(
                Macro(
                    id = "m",
                    triggers = listOf(Trigger(typeId = "battery_level", config = mapOf("mode" to "below", "level" to "30"))),
                    actions = listOf(Action(typeId = "toast")),
                ),
            ),
        )
        engine.onEvent(TriggerContextInfo("battery_changed", variables = mapOf("battery_level" to "25")))
        engine.onEvent(TriggerContextInfo("battery_changed", variables = mapOf("battery_level" to "24")))
        state.battery = 24
        engine.onEvent(TriggerContextInfo("battery_changed"))
        assertEquals(1, executor.executed.size, "持续满足只触发一次")

        state.battery = 40
        engine.onEvent(TriggerContextInfo("battery_changed"))
        assertEquals(1, executor.executed.size, "条件恢复不触发")

        state.battery = 25
        engine.onEvent(TriggerContextInfo("battery_changed"))
        assertEquals(2, executor.executed.size, "再次跌破应再触发一次")
    }

    @Test
    fun actionFailureIsRecordedAndMacroContinues() = runTest {
        val executor = RecordingExecutor().apply { failFor = "open_app" }
        val engine = engine(FakeState(), executor)
        val macro = Macro(
            id = "m",
            triggers = listOf(Trigger(typeId = "manual")),
            actions = listOf(Action(typeId = "open_app"), Action(typeId = "toast")),
        )
        val result = engine.runNow(macro)
        assertEquals(listOf("open_app", "toast"), executor.types())
        assertEquals(listOf("打开应用：模拟失败"), result.failures)
        assertTrue(engine.log.value.any { it.level == LogLevel.Error && it.message.contains("打开应用") })
    }

    @Test
    fun unknownActionTypeIsSkippedWithWarning() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val macro = Macro(
            id = "m",
            triggers = listOf(Trigger(typeId = "manual")),
            actions = listOf(Action(typeId = "teleport"), Action(typeId = "toast")),
        )
        val result = engine.runNow(macro)
        assertEquals(listOf("toast"), executor.types())
        assertEquals(1, result.failures.size)
        assertTrue(engine.log.value.any { it.level == LogLevel.Warn })
    }

    @Test
    fun timerEventOnlyMatchesItsOwnTrigger() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val timerA = Trigger(typeId = "timer", config = mapOf("every" to "5"))
        val timerB = Trigger(typeId = "timer", config = mapOf("every" to "10"))
        engine.submit(listOf(Macro(id = "a", triggers = listOf(timerA), actions = listOf(Action(typeId = "toast"))), Macro(id = "b", triggers = listOf(timerB), actions = listOf(Action(typeId = "vibrate")))))
        engine.onEvent(TriggerContextInfo("timer", triggerGuid = timerB.guid))
        assertEquals(listOf("vibrate"), executor.types())
    }

    @Test
    fun runNowIgnoresTriggersAndManualFireNeedsManualTrigger() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val withoutManual = Macro(id = "a", triggers = listOf(Trigger(typeId = "screen_on")), actions = listOf(Action(typeId = "toast")))
        engine.submit(listOf(withoutManual))
        engine.fireManual("a")
        assertTrue(executor.executed.isEmpty())

        val result = engine.runNow(withoutManual)
        assertEquals(listOf("toast"), executor.types())
        assertEquals(1, result.actionsRun)
    }

    @Test
    fun sameMacroRunsInParallelLikeMacroDroidAndDifferentMacrosToo() = runTest {
        val executor = RecordingExecutor().apply { delayMs = 1_000 }
        val engine = engine(FakeState(), executor)
        val slow = Macro(id = "slow", triggers = listOf(Trigger(typeId = "manual")), actions = listOf(Action(typeId = "wait")))
        val other = Macro(id = "other", triggers = listOf(Trigger(typeId = "manual")), actions = listOf(Action(typeId = "wait")))
        engine.submit(listOf(slow, other))
        engine.fireManual("slow")
        engine.fireManual("slow")
        runCurrent()
        assertEquals(2, engine.instanceCount("slow"), "原版 canInvoke 不看是否在运行：同一宏的两个实例并行")
        advanceUntilIdle()
        assertEquals(2, executor.executed.size)
        assertEquals(2, executor.maxConcurrent, "同一宏的两次触发并行（原版允许多实例）")
        assertEquals(0, engine.instanceCount("slow"), "跑完后实例表清空")
        assertFalse("slow" in engine.running.value)

        executor.executed.clear()
        engine.fireManual("slow")
        engine.fireManual("other")
        advanceUntilIdle()
        assertEquals(2, executor.maxConcurrent, "不同宏可以并行")
    }

    @Test
    fun cancelActiveMacroCancelsEveryOtherInstance() = runTest {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val executor = object : RecordingExecutor() {
            override suspend fun execute(action: Action, context: ExecutionContext): ActionOutcome {
                executed += action.typeId to action.config
                // 第一个动作后挂起直到门打开（模拟 wait / 等待触发器）；被取消时协程在这里抛 CancellationException
                gate.await()
                return ActionOutcome.OK
            }
        }
        val engine = engine(FakeState(), executor)
        val slow = Macro(id = "slow", triggers = listOf(Trigger(typeId = "manual")), actions = listOf(Action(typeId = "wait"), Action(typeId = "toast")))
        engine.submit(listOf(slow))
        engine.fireManual("slow")
        engine.fireManual("slow")
        runCurrent()
        assertEquals(2, engine.instanceCount("slow"))

        assertEquals(2, engine.cancelMacroInstances("slow"), "「取消活动宏」取消目标宏的全部实例")
        advanceUntilIdle()
        assertEquals(0, engine.instanceCount("slow"))
        assertTrue(engine.running.value.isEmpty())
        assertEquals(0, executor.executed.count { it.first == "toast" }, "取消后后面的动作不再执行")
        assertTrue(engine.log.value.any { it.message.contains("已取消") })
    }

    @Test
    fun macroConstraintLogicOrRunsWhenAnyConstraintMet() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val never = Constraint(guid = "c1", typeId = "expression", config = mapOf("expression" to "1 == 2"))
        val always = Constraint(guid = "c2", typeId = "expression", config = mapOf("expression" to "2 == 2"))
        engine.submit(
            listOf(
                Macro(id = "or", constraintLogic = "or", triggers = listOf(Trigger(typeId = "manual")), constraints = listOf(never, always), actions = listOf(Action(typeId = "toast", config = mapOf("message" to "or")))),
                Macro(id = "and", triggers = listOf(Trigger(typeId = "manual")), constraints = listOf(never, always), actions = listOf(Action(typeId = "toast", config = mapOf("message" to "and")))),
                Macro(id = "or-none", constraintLogic = "or", triggers = listOf(Trigger(typeId = "manual")), constraints = listOf(never), actions = listOf(Action(typeId = "toast", config = mapOf("message" to "or-none")))),
                Macro(id = "or-empty", constraintLogic = "or", triggers = listOf(Trigger(typeId = "manual")), constraints = emptyList(), actions = listOf(Action(typeId = "toast", config = mapOf("message" to "or-empty")))),
            ),
        )
        engine.fireManual("or"); engine.fireManual("and"); engine.fireManual("or-none"); engine.fireManual("or-empty")
        advanceUntilIdle()
        assertEquals(listOf("or", "or-empty"), executor.executed.map { it.second["message"] }, "或：任一满足就跑；全不满足不跑；没有约束照常跑；与：全部满足才跑")
        assertTrue(engine.log.value.any { it.message.contains("宏级约束") })
    }

    @Test
    fun setVariableSupportsInvertIncrementDecrementAndRandom() = runTest {
        val executor = RecordingExecutor()
        val store = InMemoryVariableStore()
        val engine = engine(FakeState(), executor, store)
        fun set(name: String, operation: String, value: String = "") = Action(typeId = "set_variable", config = mapOf("name" to name, "scope" to "global", "operation" to operation, "value" to value, "min" to "5", "max" to "7"))
        engine.submit(
            listOf(
                Macro(
                    id = "v", triggers = listOf(Trigger(typeId = "manual")),
                    actions = listOf(
                        set("flag", "set", "false"), set("flag", "invert"),
                        set("count", "set", "41"), set("count", "increment"), set("count", "increment"), set("count", "decrement"),
                        set("missing", "increment"),
                        set("dice", "random"),
                        set("text", "set", "{count}%"),
                    ),
                ),
            ),
        )
        engine.fireManual("v")
        advanceUntilIdle()
        assertEquals("true", store.get("flag"), "布尔取反")
        assertEquals("42", store.get("count"), "整数 +1 +1 -1，结果不带小数点")
        assertEquals("1", store.get("missing"), "没设过的变量按 0 起算")
        assertTrue(store.get("dice")!!.toInt() in 5..7, "随机值落在 [min, max] 内：${store.get("dice")}")
        assertEquals("42%", store.get("text"), "赋值仍支持 {变量}")
    }

    @Test
    fun globalVariableWrittenByOneMacroIsVisibleToTheNext() = runTest {
        val executor = RecordingExecutor()
        val store = InMemoryVariableStore()
        val engine = engine(FakeState(), executor, store)
        val writer = Macro(id = "w", triggers = listOf(Trigger(typeId = "manual")), actions = listOf(Action(typeId = "set_variable", config = mapOf("name" to "greet", "value" to "hi", "scope" to "global"))))
        val reader = Macro(id = "r", triggers = listOf(Trigger(typeId = "screen_on")), actions = listOf(Action(typeId = "toast", config = mapOf("message" to "{greet}!"))))
        engine.submit(listOf(writer, reader))
        engine.fireManual("w")
        engine.onEvent(TriggerContextInfo("screen_on"))
        assertEquals("hi", store.get("greet"))
        assertEquals("hi!", executor.seenContexts.last().magic(executor.executed.last().second["message"]!!))
    }

    @Test
    fun logIsCappedAndCanBeCleared() = runTest {
        val executor = RecordingExecutor()
        val engine = MacroEngine(FakeState(), executor, InMemoryVariableStore(), CoroutineScope(UnconfinedTestDispatcher(testScheduler)), logCapacity = 5)
        val macro = Macro(id = "m", triggers = listOf(Trigger(typeId = "manual")), actions = listOf(Action(typeId = "toast")))
        engine.submit(listOf(macro))
        repeat(5) { engine.runNow(macro) }
        assertEquals(5, engine.log.value.size)
        engine.clearLog()
        assertTrue(engine.log.value.isEmpty())
    }

    @Test
    fun macroFinishedTriggersOtherMacrosButNeverItself() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val worker = Macro(id = "worker", triggers = listOf(Trigger(typeId = "manual")), actions = listOf(Action(typeId = "toast", config = mapOf("message" to "worker"))))
        val watcher = Macro(
            id = "watcher",
            triggers = listOf(Trigger(typeId = "macro_finished", config = mapOf("macro_id" to "worker"))),
            actions = listOf(Action(typeId = "toast", config = mapOf("message" to "watcher"))),
        )
        // 监听自己的结束事件：引擎必须跳过自己，否则无限自触发
        val selfish = Macro(
            id = "selfish",
            triggers = listOf(Trigger(typeId = "macro_finished", config = mapOf("macro_id" to "selfish"))),
            actions = listOf(Action(typeId = "toast", config = mapOf("message" to "selfish"))),
        )
        engine.submit(listOf(worker, watcher, selfish))
        engine.fireManual("worker")
        advanceUntilIdle()
        assertEquals(listOf("worker", "watcher"), executor.resolvedMessages, "selfish 永不触发，watcher 只在 worker 结束后跑一次")
    }

    @Test
    fun enablingAMacroDispatchesEnabledChanged() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val target = Macro(id = "target", name = "目标", enabled = false, triggers = listOf(Trigger(typeId = "manual")), actions = listOf(Action(typeId = "toast", config = mapOf("message" to "target"))))
        val watcher = Macro(
            id = "watcher",
            triggers = listOf(Trigger(typeId = "macro_enabled", config = mapOf("macro_id" to "target", "mode" to "enabled"))),
            actions = listOf(Action(typeId = "toast", config = mapOf("message" to "enabled!"))),
        )
        engine.submit(listOf(target, watcher))
        assertTrue(executor.resolvedMessages.isEmpty(), "首次提交不应触发")
        engine.submit(listOf(target.copy(enabled = true), watcher))
        advanceUntilIdle()
        assertEquals(listOf("enabled!"), executor.resolvedMessages)
        assertTrue(engine.isEnabled("target") == true)
    }

    @Test
    fun breakAndContinueSteerTheNearestRepeat() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val macro = Macro(
            id = "m",
            actions = listOf(
                Action(typeId = "repeat_start", config = mapOf("count" to "3")),
                Action(typeId = "toast", config = mapOf("message" to "loop {loop_index}")),
                Action(typeId = "if", config = mapOf("condition" to "{loop_index} == 1")),
                Action(typeId = "continue_loop"),
                Action(typeId = "end_if"),
                Action(typeId = "toast", config = mapOf("message" to "after {loop_index}")),
                Action(typeId = "if", config = mapOf("condition" to "{loop_index} == 2")),
                Action(typeId = "break_loop"),
                Action(typeId = "end_if"),
                Action(typeId = "repeat_end"),
                Action(typeId = "toast", config = mapOf("message" to "done")),
                Action(typeId = "break_loop"),
                Action(typeId = "toast", config = mapOf("message" to "still here")),
            ),
        )
        val result = engine.runNow(macro)
        assertEquals(listOf("loop 1", "loop 2", "after 2", "done", "still here"), executor.resolvedMessages)
        assertEquals(1, result.failures.size, "循环外的 break 记为一条配置错误，但不吞掉后面的动作")
    }

    @Test
    fun pausingEngineStillNotifiesWatchersAndBlocksSystemEvents() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val watcher = Macro(
            id = "watcher",
            triggers = listOf(Trigger(typeId = "engine_enabled", config = mapOf("mode" to "disabled"))),
            actions = listOf(Action(typeId = "toast", config = mapOf("message" to "engine now paused"))),
        )
        val screenMacro = Macro(id = "screen", triggers = listOf(Trigger(typeId = "screen_on")), actions = listOf(Action(typeId = "toast", config = mapOf("message" to "screen"))))
        engine.submit(listOf(watcher, screenMacro))
        engine.setPaused(true)
        advanceUntilIdle()
        assertTrue(engine.paused)
        assertEquals(listOf("engine now paused"), executor.resolvedMessages, "「禁用」这件事本身要能被宏感知")
        engine.onEvent(TriggerContextInfo("screen_on"))
        advanceUntilIdle()
        assertEquals(listOf("engine now paused"), executor.resolvedMessages, "暂停期间系统事件不触发宏")
        engine.setPaused(true)
        advanceUntilIdle()
        assertEquals(1, executor.resolvedMessages.size, "重复设置不派发")
        engine.setPaused(false)
        advanceUntilIdle()
        assertFalse(engine.paused)
        assertEquals(1, executor.resolvedMessages.size, "watcher 只关心 disabled，恢复不应触发它")
        engine.onEvent(TriggerContextInfo("screen_on"))
        advanceUntilIdle()
        assertEquals(listOf("engine now paused", "screen"), executor.resolvedMessages, "恢复后系统事件重新生效")
    }

    @Test
    fun runMacroByIdWaitsForTargetAndRefusesRunningTargets() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val target = Macro(id = "target", name = "目标", triggers = listOf(Trigger(typeId = "manual")), actions = listOf(Action(typeId = "toast", config = mapOf("message" to "target ran"))))
        engine.submit(listOf(target))
        val result = engine.runMacroById("target")
        assertEquals(1, result?.actionsRun)
        assertEquals(listOf("toast"), executor.types())
        assertEquals(null, engine.runMacroById("missing"))
        assertFalse(engine.launchMacroById("missing"))
        assertTrue(engine.launchMacroById("target"))
        advanceUntilIdle()
        assertEquals(listOf("toast", "toast"), executor.types(), "不等待的运行也要真的跑起来")

        lateinit var recursiveEngine: MacroEngine
        val selfResults = ArrayList<MacroRunResult?>()
        val recursive = object : ActionExecutor {
            override suspend fun execute(action: Action, context: ExecutionContext): ActionOutcome {
                if (action.string("message") == "self") selfResults += recursiveEngine.runMacroById("selfish")
                return ActionOutcome.OK
            }
        }
        recursiveEngine = MacroEngine(FakeState(), recursive, InMemoryVariableStore(), CoroutineScope(UnconfinedTestDispatcher(testScheduler)))
        val selfish = Macro(id = "selfish", actions = listOf(Action(typeId = "toast", config = mapOf("message" to "self"))))
        recursiveEngine.submit(listOf(selfish))
        recursiveEngine.runNow(selfish)
        assertEquals(listOf<MacroRunResult?>(null), selfResults, "目标正在运行（这里是它自己）时返回 null，绝不等待")
    }

    @Test
    fun engineSideMacroChangesNotifyHostAndWatchers() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val saved = ArrayList<List<Macro>>()
        engine.onMacrosChanged = { saved += it }
        val watcher = Macro(
            id = "watcher",
            triggers = listOf(Trigger(typeId = "macro_enabled", config = mapOf("macro_id" to "b", "mode" to "disabled"))),
            actions = listOf(Action(typeId = "toast", config = mapOf("message" to "b disabled"))),
        )
        engine.submit(listOf(Macro(id = "a"), Macro(id = "b"), watcher))
        assertTrue(saved.isEmpty(), "界面 submit 不算引擎改动，不回调宿主")
        assertTrue(engine.setMacroEnabled("b", false))
        advanceUntilIdle()
        assertEquals(listOf("b disabled"), executor.resolvedMessages, "引擎内启停也要派发 macro_enabled_changed")
        assertFalse(engine.isEnabled("b")!!)
        assertFalse(engine.setMacroEnabled("b", false), "已是该状态返回 false")
        assertFalse(engine.setMacroEnabled("zzz", true))
        assertTrue(engine.deleteMacro("a"))
        assertFalse(engine.deleteMacro("a"))
        assertEquals(listOf("b", "watcher"), engine.macros.value.map { it.id })
        assertEquals(2, saved.size, "启停与删除各通知宿主一次")
    }

    @Test
    fun elseIfChainPicksTheFirstTrueBranchAndSkipsTheRest() = runTest {
        val state = FakeState()
        val executor = RecordingExecutor()
        val engine = engine(state, executor)
        val macro = Macro(
            id = "chain",
            actions = listOf(
                Action(typeId = "if", config = mapOf("condition" to "{battery_level} > 90")),
                Action(typeId = "toast", config = mapOf("message" to "high")),
                Action(typeId = "toast", config = mapOf("message" to "high-2")),
                Action(typeId = "else_if", config = mapOf("condition" to "{battery_level} > 40")),
                Action(typeId = "if", config = mapOf("condition" to "{battery_level} > 60")),
                Action(typeId = "toast", config = mapOf("message" to "mid-high")),
                Action(typeId = "else"),
                Action(typeId = "toast", config = mapOf("message" to "mid-low")),
                Action(typeId = "end_if"),
                Action(typeId = "else"),
                Action(typeId = "toast", config = mapOf("message" to "low")),
                Action(typeId = "end_if"),
                Action(typeId = "toast", config = mapOf("message" to "after")),
            ),
        )
        state.battery = 95
        engine.runNow(macro)
        assertEquals(listOf("high", "high-2", "after"), executor.resolvedMessages)
        executor.resolvedMessages.clear()
        state.battery = 50
        engine.runNow(macro)
        assertEquals(listOf("mid-low", "after"), executor.resolvedMessages, "第二个 else_if 为真、其内嵌 if 为假")
        executor.resolvedMessages.clear()
        state.battery = 20
        engine.runNow(macro)
        assertEquals(listOf("low", "after"), executor.resolvedMessages, "整条 else-if 链都为假时走 else")
    }

    @Test
    fun repeatSupportsWhileUntilForEachAndCapsInfiniteLoops() = runTest {
        val state = FakeState().apply { battery = 0 }
        val executor = object : ActionExecutor {
            val messages = ArrayList<String>()
            override suspend fun execute(action: Action, context: ExecutionContext): ActionOutcome {
                if (action.typeId == "toast") {
                    state.battery = state.battery + 1
                    messages += context.magic(action.string("message"))
                }
                return ActionOutcome.OK
            }
        }
        val engine = MacroEngine(state, executor, InMemoryVariableStore(), CoroutineScope(UnconfinedTestDispatcher(testScheduler)))
        val whileLoop = Macro(id = "w", actions = listOf(Action(typeId = "repeat_start", config = mapOf("mode" to "while", "condition" to "{battery_level} < 3")), Action(typeId = "toast", config = mapOf("message" to "w")), Action(typeId = "repeat_end")))
        engine.runNow(whileLoop)
        assertEquals(3, state.battery, "while：条件不满足时停止")
        state.battery = 0
        val untilLoop = Macro(id = "u", actions = listOf(Action(typeId = "repeat_start", config = mapOf("mode" to "until", "condition" to "{battery_level} >= 2")), Action(typeId = "toast", config = mapOf("message" to "u")), Action(typeId = "repeat_end")))
        engine.runNow(untilLoop)
        assertEquals(2, state.battery, "until：条件满足时停止")
        assertEquals(listOf("w", "w", "w", "u", "u"), executor.messages)
        val forEach = Macro(
            id = "each",
            actions = listOf(
                Action(typeId = "repeat_start", config = mapOf("mode" to "for_each", "list" to "a\nb\nc", "item_variable" to "item")),
                Action(typeId = "toast", config = mapOf("message" to "{item}")),
                Action(typeId = "repeat_end"),
            ),
        )
        engine.runNow(forEach)
        assertEquals(listOf("w", "w", "w", "u", "u", "a", "b", "c"), executor.messages)
        val capped = Macro(id = "cap", actions = listOf(Action(typeId = "repeat_start", config = mapOf("mode" to "while", "condition" to "1 == 1")), Action(typeId = "repeat_end")))
        val result = engine.runNow(capped)
        assertEquals(1, result.failures.size, "死循环到达上限时记一条失败而不是卡死")
    }

    @Test
    fun awaitEventWakesOnMatchingEventAndGivesUpAtTimeout() = runTest {
        val engine = engine(FakeState(), RecordingExecutor())
        val waiting = async { engine.awaitEvent(5_000) { it.eventType == "screen_on" } }
        runCurrent()
        engine.onEvent(TriggerContextInfo("screen_off"))
        runCurrent()
        assertTrue(waiting.isCompleted.not(), "不匹配的事件不该唤醒")
        engine.onEvent(TriggerContextInfo("screen_on", variables = mapOf("k" to "v")))
        runCurrent()
        assertEquals("screen_on", waiting.await()?.eventType)
        val timedOut = async { engine.awaitEvent(1_000) { it.eventType == "never" } }
        advanceUntilIdle()
        assertNull(timedOut.await(), "超时返回 null，宏继续往下走")
    }

    @Test
    fun stopMacroHaltsImmediatelyAndMutexLocksCanBeReused() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val holder = Macro(
            id = "holder",
            actions = listOf(
                Action(typeId = "toast", config = mapOf("message" to "before")),
                Action(typeId = "repeat_start", config = mapOf("count" to "1")),
                Action(typeId = "toast", config = mapOf("message" to "inside")),
                Action(typeId = "repeat_end"),
                Action(typeId = "toast", config = mapOf("message" to "after")),
            ),
        )
        assertTrue(engine.acquireMutex("m", wait = false))
        val skipper = Macro(id = "skipper", actions = listOf(Action(typeId = "stop_macro"), Action(typeId = "toast", config = mapOf("message" to "never"))))
        val result = engine.runNow(skipper)
        assertEquals(1, result.actionsRun, "Stop 之后的动作不执行")
        engine.releaseMutex("m")
        engine.runNow(holder)
        assertEquals(listOf("before", "inside", "after"), executor.resolvedMessages)
    }

    @Test
    fun categoryAndTriggerTogglesGoThroughTheEngine() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val saved = ArrayList<List<Macro>>()
        engine.onMacrosChanged = { saved += it }
        engine.submit(listOf(Macro(id = "a", category = "work"), Macro(id = "b", category = "home"), Macro(id = "c", category = "work", triggers = listOf(Trigger(guid = "t1", typeId = "manual")))))
        assertEquals(2, engine.setCategoryEnabled("work", false))
        assertTrue(engine.isEnabled("a") == false && engine.isEnabled("c") == false && engine.isEnabled("b") == true)
        assertEquals(0, engine.setCategoryEnabled("nothing", true))
        assertTrue(engine.setTriggerEnabled("c", "t1", false))
        assertFalse(engine.setTriggerEnabled("c", "t1", false), "已是该状态")
        assertFalse(engine.setTriggerEnabled("zzz", "t1", true))
        assertEquals(listOf("c"), engine.macros.value.filter { it.triggers.any { t -> !t.enabled } }.map { it.id })
        assertEquals(2, saved.size)
    }

    @Test
    fun globalVariableWritesDispatchVariableChanged() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val watcher = Macro(
            id = "watcher",
            triggers = listOf(Trigger(typeId = "variable_changed", config = mapOf("name" to "counter"))),
            actions = listOf(Action(typeId = "toast", config = mapOf("message" to "counter={variable_value}"))),
        )
        val writer = Macro(id = "writer", actions = listOf(Action(typeId = "set_variable", config = mapOf("name" to "counter", "value" to "7", "scope" to "global")), Action(typeId = "set_variable", config = mapOf("name" to "other", "value" to "x", "scope" to "global"))))
        engine.submit(listOf(watcher, writer))
        engine.runNow(writer)
        advanceUntilIdle()
        assertEquals(listOf("counter=7"), executor.resolvedMessages, "只对名字匹配的全局变量触发，局部变量不触发")
    }

    @Test
    fun invokedBySourceIsPassedThroughAndMatched() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val fromScene = Macro(
            id = "scene_macro",
            triggers = listOf(Trigger(typeId = "invoked_by", config = mapOf("source" to "scene"))),
            actions = listOf(Action(typeId = "toast", config = mapOf("message" to "scene!"))),
        )
        val fromAny = Macro(
            id = "any_macro",
            triggers = listOf(Trigger(typeId = "invoked_by", config = mapOf("source" to "any"))),
            actions = listOf(Action(typeId = "toast", config = mapOf("message" to "any!"))),
        )
        engine.submit(listOf(fromScene, fromAny))
        assertTrue(engine.launchMacroById("scene_macro", "floating_button"))
        advanceUntilIdle()
        assertEquals(listOf("scene!"), executor.resolvedMessages, "launchMacroById 直接运行目标宏，不经过 invoked_by 触发器匹配")
        engine.onEvent(TriggerContextInfo("invoked", variables = mapOf("invoked_by" to "floating_button")))
        advanceUntilIdle()
        assertEquals(listOf("scene!", "any!"), executor.resolvedMessages, "invoked 事件按来源匹配触发器")
        assertEquals("floating_button", executor.seenContexts.last().triggerContext["invoked_by"])
    }

    @Test
    fun distanceMetersFollowsHaversine() {
        val beijing = 39.9042 to 116.4074
        val shanghai = 31.2304 to 121.4737
        val distance = dev.niza.macrorestore.common.ScheduleCalc.distanceMeters(beijing.first, beijing.second, shanghai.first, shanghai.second)
        assertTrue(distance in 1_060_000.0..1_080_000.0, "北京到上海约 1068 km，实际 $distance")
        assertEquals(0.0, dev.niza.macrorestore.common.ScheduleCalc.distanceMeters(1.0, 1.0, 1.0, 1.0), 0.001)
    }

    @Test
    fun gotoJumpsForwardToSameLevelLabelOnly() = runTest {
        val executor = RecordingExecutor()
        val engine = engine(FakeState(), executor)
        val macro = Macro(
            id = "goto",
            actions = listOf(
                Action(typeId = "toast", config = mapOf("message" to "start")),
                Action(typeId = "goto_label", config = mapOf("name" to "skip")),
                Action(typeId = "toast", config = mapOf("message" to "skipped")),
                Action(typeId = "label", config = mapOf("name" to "skip")),
                Action(typeId = "toast", config = mapOf("message" to "landed")),
                Action(typeId = "goto_label", config = mapOf("name" to "nowhere")),
            ),
        )
        val result = engine.runNow(macro)
        assertEquals(listOf("start", "landed"), executor.resolvedMessages)
        assertEquals(1, result.failures.size, "不存在的标签记一条失败")
    }

    @Test
    fun logicConstraintCombinesSubExpressions() {
        val state = FakeState().apply { battery = 50; screen = true }
        val exec = ExecutionContext(Macro(id = "m"), null, TriggerContextInfo("manual"), InMemoryVariableStore(), state, 1_700_000_000_000L, ZoneId.of("Asia/Shanghai"))
        val logic = dev.niza.macrorestore.common.Catalogs.constraint("logic")!!
        fun combined(combination: String, a: String, b: String, c: String = "") =
            logic.evaluate(dev.niza.macrorestore.constraint.Constraint(typeId = "logic", config = mapOf("logic" to combination, "a" to a, "b" to b, "c" to c)), exec)
        assertTrue(combined("a && (b || !c)", "{battery_level} > 20", "{screen_on} == false", "{battery_level} > 90"))
        assertFalse(combined("a && b", "{battery_level} > 20", "{screen_on} == false"))
        assertTrue(combined("a", "", ""), "空条件视为真")
        assertTrue(combined("!b", "", "{screen_on} == false"))
    }
}
