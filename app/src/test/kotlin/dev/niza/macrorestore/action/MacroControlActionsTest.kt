package dev.niza.macrorestore.action

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.niza.macrorestore.common.AndroidSystemState
import dev.niza.macrorestore.common.InMemoryVariableStore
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

        override suspend fun runMacro(macroId: String): MacroRunResult? = if (macroId in enabled) runResult else null

        override fun launchMacro(macroId: String): Boolean {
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
}
