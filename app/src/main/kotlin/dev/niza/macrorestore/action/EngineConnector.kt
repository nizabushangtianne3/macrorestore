package dev.niza.macrorestore.action

import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.macro.MacroEngine

/** 动作调用引擎能力的桥（运行宏、启停宏、暂停全部、写日志）；由 AppGraph 用真实引擎实现，测试里可用假实现。 */
interface EngineConnector {
    /** 返回 null 表示目标不存在或正在运行（不等待）。 */
    suspend fun runMacro(macroId: String): dev.niza.macrorestore.macro.MacroRunResult?

    /** 「运行宏（不等待）」：排进调度就返回；目标不存在或正在运行返回 false。 */
    fun launchMacro(macroId: String): Boolean

    /** 另一个宏是否启用；不存在返回 null。 */
    fun macroEnabled(macroId: String): Boolean?

    fun setMacroEnabled(macroId: String, enabled: Boolean): Boolean

    fun deleteMacro(macroId: String): Boolean

    fun setPaused(paused: Boolean)

    fun isPaused(): Boolean

    fun log(macro: Macro, text: String)

    fun clearLog()

    /** 运行日志全文，每行一条。 */
    fun logDump(): String
}

/** 用真实 [MacroEngine] 实现 [EngineConnector]；AppGraph 装配时把它交给执行器。 */
class EngineBridge(private val engine: MacroEngine) : EngineConnector {
    override suspend fun runMacro(macroId: String) = engine.runMacroById(macroId)

    override fun launchMacro(macroId: String) = engine.launchMacroById(macroId)

    override fun macroEnabled(macroId: String) = engine.isEnabled(macroId)

    override fun setMacroEnabled(macroId: String, enabled: Boolean) = engine.setMacroEnabled(macroId, enabled)

    override fun deleteMacro(macroId: String) = engine.deleteMacro(macroId)

    override fun setPaused(paused: Boolean) = engine.setPaused(paused)

    override fun isPaused() = engine.paused

    override fun log(macro: Macro, text: String) = engine.logAction(macro, text)

    override fun clearLog() = engine.clearLog()

    override fun logDump() = engine.logDump()
}
