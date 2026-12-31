package dev.niza.macrorestore.action

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.niza.macrorestore.common.AndroidSystemState
import dev.niza.macrorestore.common.Catalogs
import dev.niza.macrorestore.common.InMemoryVariableStore
import dev.niza.macrorestore.common.SettingSpecs
import dev.niza.macrorestore.common.SystemState
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.macro.MacroRunResult
import dev.niza.macrorestore.triggers.TriggerContextInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId
import kotlin.time.Duration.Companion.seconds
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 动作分派回归：目录里每个 `set_*` 动作都必须有归宿——要么是 SettingSpecs 生成的设置项，要么由处理器链认领。
 * 背景：执行器曾按 `set_` 前缀把动作全部交给「设置项」分支，`set_alarm_clock`、`set_immersive_mode`、
 * `set_wallpaper`、`set_macro_enabled` 等 19 个动作在真机路径上全被判成「未知设置」，而直调处理器的测试一直是绿的。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActionRoutingTest {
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

    /** 什么都不做的假引擎：分派测试只关心动作有没有到达处理器，不关心引擎结果。 */
    private class SilentEngine : EngineConnector {
        override suspend fun runMacro(macroId: String): MacroRunResult? = null
        override fun launchMacro(macroId: String, source: String) = false
        override fun macroEnabled(macroId: String): Boolean? = null
        override fun setMacroEnabled(macroId: String, enabled: Boolean) = false
        override fun deleteMacro(macroId: String) = false
        override fun setPaused(paused: Boolean) = Unit
        override fun isPaused() = false
        override fun log(macro: Macro, text: String) = Unit
        override fun clearLog() = Unit
        override fun logDump() = ""
        override suspend fun awaitEvent(timeoutMs: Long, matcher: (TriggerContextInfo) -> Boolean): TriggerContextInfo? = null
        override suspend fun acquireMutex(name: String, wait: Boolean) = true
        override fun releaseMutex(name: String) = Unit
        override fun setCategoryEnabled(category: String, enabled: Boolean) = 0
        override fun setTriggerEnabled(macroId: String, triggerGuid: String, enabled: Boolean) = false
        override fun macrosJson() = "{\"macros\":[]}"
        override fun importMacros(json: String) = 0
        override fun dispatchEvent(event: TriggerContextInfo) = Unit
        override fun setMinLogLevel(level: String) = Unit
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun everySetPrefixedActionReachesItsOwnHandler() = runTest(timeout = 60.seconds) {
        // 执行器用 withContext(Main.immediate) 切主线程；Robolectric 的主 Looper 不自动空转，这里把 Main 换成不排队的调度器
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
        val context: Context = ApplicationProvider.getApplicationContext()
        val executor = AndroidActionExecutor(context, AndroidSystemState(context))
        executor.attachEngine(SilentEngine())
        val exec = ExecutionContext(Macro(id = "m", name = "m"), null, TriggerContextInfo("manual"), InMemoryVariableStore(), BareState(), 1_700_000_000_000L, ZoneId.of("Asia/Shanghai"))

        val checked = ArrayList<String>()
        Catalogs.actions.forEach { info ->
            if (!info.typeId.startsWith("set_")) return@forEach
            if (info.controlFlow == ControlFlow.SetVariable) return@forEach
            if (SettingSpecs.byId(info.typeId.removePrefix("set_")) != null) return@forEach
            val outcome = executor.execute(Action(typeId = info.typeId, config = emptyMap()), exec)
            val message = outcome.message.orEmpty()
            assertFalse(message.startsWith("未知设置"), "${info.typeId} 被「设置项」分支吞掉了：$message")
            assertFalse(message.contains("尚未实现"), "${info.typeId} 没有处理器认领：$message")
            checked += info.typeId
        }
        assertTrue(checked.size >= 19, "只检查到 ${checked.size} 个 set_* 动作：$checked")
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun settingsGeneratedActionsStillGoThroughTheSettingBranch() = runTest(timeout = 60.seconds) {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
        val context: Context = ApplicationProvider.getApplicationContext()
        val executor = AndroidActionExecutor(context, AndroidSystemState(context))
        val exec = ExecutionContext(Macro(id = "m", name = "m"), null, TriggerContextInfo("manual"), InMemoryVariableStore(), BareState(), 1_700_000_000_000L, ZoneId.of("Asia/Shanghai"))
        val outcome = executor.execute(Action(typeId = "set_auto_rotate", config = mapOf("state" to "on")), exec)
        assertFalse(outcome.message.orEmpty().startsWith("未知设置"), outcome.message)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
