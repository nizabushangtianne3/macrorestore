package dev.niza.macrorestore.action

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.niza.macrorestore.common.AndroidSystemState
import dev.niza.macrorestore.common.InMemoryVariableStore
import dev.niza.macrorestore.common.Stopwatches
import dev.niza.macrorestore.common.SystemState
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.macro.MacroRunResult
import dev.niza.macrorestore.triggers.TriggerContextInfo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.ZoneId

/** 宏控制/变量/日志类动作：用假引擎验证「运行宏」的等待与自锁保护、启停切换、删除当前宏、变量清空与日志导出。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MacroControlActionsTest {
    private class BareState : SystemState {
        override fun now() = 1_700_000_000_000L
        override fun zone(): ZoneId = ZoneId.of("Asia/Shanghai")
        override fun batteryPercent() = 100
        override fun isCharging() = false
        override fun isScreenOn() = true
        override fun isWifiConnected() = true
        override fun wifiSsid(): String? = null
        override fun isBluetoothEnabled() = false
        override fun isAirplaneMode() = false
        override fun isHeadphonesConnected() = false
        override fun foregroundPackage(): String? = null
    }

    private class FakeEngine : EngineConnector {
        val enabled = LinkedHashMap<String, Boolean>()
        val deleted = ArrayList<String>()
        val launched = ArrayList<String>()
        val logs = ArrayList<Pair<String, String>>()
        var paused: Boolean? = null
        var runResult: MacroRunResult? = null
        var mutexFree = true
        var mutexReleases = 0
        var awaited: TriggerContextInfo? = null
        var categoryChanged = 0
        var importCount = 0

        override suspend fun runMacro(macroId: String): MacroRunResult? = if (macroId in enabled) runResult else null

        override fun launchMacro(macroId: String, source: String): Boolean {
            launched += macroId
            return macroId in enabled
        }

        override fun macroEnabled(macroId: String) = enabled[macroId]

        override fun setMacroEnabled(macroId: String, enabled: Boolean): Boolean {
            val before = this.enabled[macroId] ?: return false
            if (before == enabled) return false
            this.enabled[macroId] = enabled
            return true
        }

        override fun deleteMacro(macroId: String): Boolean {
            if (macroId !in enabled) return false
            enabled.remove(macroId)
            deleted += macroId
            return true
        }

        override fun setPaused(paused: Boolean) {
            this.paused = paused
        }

        override fun isPaused() = paused == true

        override fun log(macro: Macro, text: String) {
            logs += macro.id to text
        }

        override fun clearLog() {
            logs.clear()
        }

        override fun logDump() = logs.joinToString("\n") { "${it.first}: ${it.second}" }

        override suspend fun awaitEvent(timeoutMs: Long, matcher: (TriggerContextInfo) -> Boolean): TriggerContextInfo? = awaited

        override suspend fun acquireMutex(name: String, wait: Boolean): Boolean {
            if (!mutexFree) return false
            mutexFree = false
            return true
        }

        override fun releaseMutex(name: String) {
            mutexReleases++
            mutexFree = true
        }

        override fun setCategoryEnabled(category: String, enabled: Boolean): Int {
            categoryChanged = 1
            return categoryChanged
        }

        override fun setTriggerEnabled(macroId: String, triggerGuid: String, enabled: Boolean): Boolean = true

        override fun macrosJson() = "{\"macros\":[{\"id\":\"x\"}]}"

        override fun importMacros(json: String): Int = importCount

        val dispatched = ArrayList<TriggerContextInfo>()
        var logLevel: String? = null

        override fun dispatchEvent(event: TriggerContextInfo) {
            dispatched += event
        }

        override fun setMinLogLevel(level: String) {
            logLevel = level
        }
    }

    private class Fixture {
        val context: Context = ApplicationProvider.getApplicationContext()
        val engine = FakeEngine()
        val global = InMemoryVariableStore()
        val macro = Macro(id = "self", name = "自己", variables = listOf(dev.niza.macrorestore.macro.MacroVariable("local_a", "1")))
        val exec = ExecutionContext(macro, null, TriggerContextInfo("manual"), global, BareState(), 1_700_000_000_000L, ZoneId.of("Asia/Shanghai"))
        val handler: MacroControlActions

        init {
            val actionContext = ActionContext(context, AndroidSystemState(context))
            actionContext.engine = engine
            handler = MacroControlActions(actionContext)
        }

        fun action(typeId: String, vararg config: Pair<String, String>) = Action(typeId = typeId, config = config.toMap())
    }

    @Test
    fun runMacroWaitsReportsTargetResultOrLaunchesWithoutWaiting() = runTest {
        val f = Fixture()
        f.engine.enabled["target"] = true
        f.engine.runResult = MacroRunResult("target", null, 0, 0, 3, emptyList())
        val waited = f.handler.handle(f.action("run_macro", "macro_id" to "target", "wait" to "true"), f.exec)!!
        assertTrue(waited.success)
        assertTrue(waited.message!!.contains("3 个动作"))

        f.engine.runResult = MacroRunResult("target", null, 0, 0, 2, listOf("拍照被取消"))
        val failed = f.handler.handle(f.action("run_macro", "macro_id" to "target"), f.exec)!!
        assertFalse(failed.success)
        assertTrue(failed.message!!.contains("拍照被取消"))

        val launched = f.handler.handle(f.action("run_macro", "macro_id" to "target", "wait" to "false"), f.exec)!!
        assertTrue(launched.success)
        assertEquals(listOf("target"), f.engine.launched)

        val missing = f.handler.handle(f.action("run_macro", "macro_id" to "nowhere"), f.exec)!!
        assertFalse(missing.success)

        val self = f.handler.handle(f.action("run_macro", "macro_id" to "self"), f.exec)!!
        assertFalse(self.success)
        assertTrue(self.message!!.contains("自己"))

        assertNull("不属于本处理器的动作返回 null", f.handler.handle(f.action("toast"), f.exec))
    }

    @Test
    fun setMacroEnabledTogglesAndReportsUnchangedState() = runTest {
        val f = Fixture()
        f.engine.enabled["b"] = true
        assertTrue(f.handler.handle(f.action("set_macro_enabled", "macro_id" to "b", "state" to "toggle"), f.exec)!!.success)
        assertEquals(false, f.engine.enabled["b"])
        val again = f.handler.handle(f.action("set_macro_enabled", "macro_id" to "b", "state" to "off"), f.exec)!!
        assertTrue(again.success)
        assertTrue(again.message!!.contains("本来就是"))
        assertFalse(f.handler.handle(f.action("set_macro_enabled", "macro_id" to "zzz"), f.exec)!!.success)
    }

    @Test
    fun deleteMacroWithoutTargetDeletesTheRunningMacro() = runTest {
        val f = Fixture()
        f.engine.enabled["self"] = true
        f.engine.enabled["other"] = true
        val own = f.handler.handle(f.action("delete_macro", "macro_id" to ""), f.exec)!!
        assertTrue(own.success)
        assertEquals(listOf("self"), f.engine.deleted)
        assertTrue(f.handler.handle(f.action("delete_macro", "macro_id" to "other"), f.exec)!!.success)
        assertFalse(f.handler.handle(f.action("delete_macro", "macro_id" to "other"), f.exec)!!.success)
    }

    @Test
    fun pauseVariablesAndLogActions() = runTest {
        val f = Fixture()
        f.global.set("g1", "x")
        f.exec.local["tmp"] = "y"
        assertTrue(f.handler.handle(f.action("disable_macrodroid"), f.exec)!!.success)
        assertEquals(true, f.engine.paused)
        assertTrue(f.handler.handle(f.action("enable_macrodroid"), f.exec)!!.success)
        assertEquals(false, f.engine.paused)

        assertTrue(f.handler.handle(f.action("clear_variables", "scope" to "local"), f.exec)!!.success)
        assertTrue(f.exec.local.isEmpty())
        assertEquals("x", f.global.get("g1"))
        f.exec.local["tmp"] = "y"
        assertTrue(f.handler.handle(f.action("clear_variables", "scope" to "all"), f.exec)!!.success)
        assertTrue(f.exec.local.isEmpty())
        assertNull(f.global.get("g1"))

        f.global.set("g2", "z")
        assertTrue(f.handler.handle(f.action("delete_variable", "name" to "g2", "scope" to "global"), f.exec)!!.success)
        assertNull(f.global.get("g2"))
        assertFalse(f.handler.handle(f.action("delete_variable", "name" to " ", "scope" to "global"), f.exec)!!.success)

        assertTrue(f.handler.handle(f.action("log_message", "text" to "电量 {battery_level}%"), f.exec)!!.success)
        assertEquals(listOf("self" to "电量 100%"), f.engine.logs)
        val exported = f.handler.handle(f.action("export_log", "path" to "logs/run.txt"), f.exec)!!
        assertTrue(exported.success)
        val file = File(f.context.getExternalFilesDir(null), "logs/run.txt")
        assertEquals("self: 电量 100%", file.readText())
        assertTrue(f.handler.handle(f.action("clear_log"), f.exec)!!.success)
        assertTrue(f.engine.logs.isEmpty())
    }

    @Test
    fun relativePathsStayInsideTheAppDirectory() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val actionContext = ActionContext(context, AndroidSystemState(context))
        val base = context.getExternalFilesDir(null)!!.canonicalFile
        assertEquals(File(base, "a/b.txt").canonicalPath, FileActions.resolve(actionContext, "a/b.txt")!!.path)
        assertEquals(File(base, "a/b.txt").canonicalPath, FileActions.resolve(actionContext, "a/../a/b.txt")!!.path)
        assertTrue("越出目录的相对路径要拒绝", FileActions.resolve(actionContext, "../escape.txt") == null)
        assertTrue("空路径要拒绝", FileActions.resolve(actionContext, "   ") == null)
        val absolute = File(base, "abs.txt")
        assertEquals(absolute.canonicalPath, FileActions.resolve(actionContext, absolute.absolutePath)!!.path)
    }

    @Test
    fun mutexSkipCancelsWhileWaitReleasesOnlyWhatIsStillHeld() = runTest {
        val f = Fixture()
        f.engine.mutexFree = false
        val skipped = f.handler.handle(f.action("mutex", "name" to "m", "mode" to "skip"), f.exec)!!
        assertTrue("占用中且选「跳过」时要求结束宏", skipped.cancel)
        assertTrue(skipped.success)
        f.engine.mutexFree = true
        val waited = f.handler.handle(f.action("mutex", "name" to "m"), f.exec)!!
        assertFalse(waited.cancel)
        assertEquals(0, f.engine.mutexReleases)
        assertTrue(f.handler.handle(f.action("mutex_end", "name" to "m"), f.exec)!!.success)
        assertEquals("显式离开释放一次", 1, f.engine.mutexReleases)
        f.exec.onFinish.forEach { it() }
        assertEquals("宏结束只释放仍持有的锁，不重复释放", 1, f.engine.mutexReleases)
        assertTrue(f.handler.handle(f.action("mutex", "name" to "n"), f.exec)!!.success)
        f.exec.onFinish.forEach { it() }
        assertEquals("没显式离开的锁在宏结束时兜底释放", 2, f.engine.mutexReleases)
    }

    @Test
    fun waitUntilTriggerReportsTimeoutOrTheEvent() = runTest {
        val f = Fixture()
        val timedOut = f.handler.handle(f.action("wait_until_trigger", "event" to "screen_on", "timeout" to "5"), f.exec)!!
        assertFalse(timedOut.success)
        assertTrue(timedOut.message!!.contains("超时"))
        f.engine.awaited = TriggerContextInfo("screen_on", variables = mapOf("k" to "v"))
        val woken = f.handler.handle(f.action("wait_until_trigger", "event" to "screen_on"), f.exec)!!
        assertTrue(woken.success)
        assertTrue(woken.message!!.contains("k=v"))
    }

    @Test
    fun stopwatchIsReadableThroughMagicText() = runTest {
        val f = Fixture()
        assertTrue(f.handler.handle(f.action("stopwatch", "operation" to "start"), f.exec)!!.success)
        assertTrue(Regex("\\d+:\\d{2}\\.\\d{3}").matches(f.exec.magic("{stopwatch_default}")))
        assertTrue(f.handler.handle(f.action("stopwatch", "operation" to "reset"), f.exec)!!.success)
        assertEquals("0:00.000", Stopwatches.format("default", 1_700_000_000_000L))
        Stopwatches.start("tick", 1_700_000_000_000L, reset = true)
        assertEquals("1:01.500", Stopwatches.format("tick", 1_700_000_000_000L + 61_500L))
    }

    @Test
    fun exportAndImportMacrosThroughTheEngine() = runTest {
        val f = Fixture()
        val exported = f.handler.handle(f.action("export_macros", "path" to "backup/macros.json"), f.exec)!!
        assertTrue(exported.success)
        assertEquals("{\"macros\":[{\"id\":\"x\"}]}", File(f.context.getExternalFilesDir(null), "backup/macros.json").readText())
        f.engine.importCount = 0
        assertFalse(f.handler.handle(f.action("import_macros", "path" to "backup/macros.json"), f.exec)!!.success)
        f.engine.importCount = 2
        val imported = f.handler.handle(f.action("import_macros", "path" to "backup/macros.json"), f.exec)!!
        assertTrue(imported.success)
        assertTrue(imported.message!!.contains("2 个宏"))
        assertFalse(f.handler.handle(f.action("import_macros", "path" to "nope.json"), f.exec)!!.success)
    }
}
