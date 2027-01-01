package dev.niza.macrorestore.action

import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.macro.MacroEngine
import dev.niza.macrorestore.triggers.TriggerContextInfo

/** 动作调用引擎能力的桥（运行宏、启停宏、暂停全部、写日志）；由 AppGraph 用真实引擎实现，测试里可用假实现。 */
interface EngineConnector {
    /** 返回 null 表示目标不存在或正在运行（不等待）。 */
    suspend fun runMacro(macroId: String): dev.niza.macrorestore.macro.MacroRunResult?

    /** 「运行宏（不等待）」：排进调度就返回；目标不存在或正在运行返回 false。 */
    fun launchMacro(macroId: String, source: String = "run_macro"): Boolean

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

    /** 「等待触发器」：挂起直到匹配的事件到来或超时（返回 null）。 */
    suspend fun awaitEvent(timeoutMs: Long, matcher: (TriggerContextInfo) -> Boolean): TriggerContextInfo?

    /** 命名互斥锁；wait 为假且被占用时立即返回 false。 */
    suspend fun acquireMutex(name: String, wait: Boolean): Boolean

    fun releaseMutex(name: String)

    fun setCategoryEnabled(category: String, enabled: Boolean): Int

    fun setTriggerEnabled(macroId: String, triggerGuid: String, enabled: Boolean): Boolean

    /** 全部宏的 JSON 文本 / 导入 JSON，返回导入数。 */
    fun macrosJson(): String

    fun importMacros(json: String): Int

    /** 直接派发一个事件（「设置模式」等动作要触发对应触发器）。 */
    fun dispatchEvent(event: TriggerContextInfo)

    /** 「取消活动宏」：取消目标宏的全部运行实例，[except] 指向的实例除外（「仅其他实例」）。返回取消的实例数。 */
    fun cancelMacroInstances(macroId: String, except: ExecutionContext?): Int = 0

    fun setMinLogLevel(level: String)
}

/** 用真实 [MacroEngine] 实现 [EngineConnector]；AppGraph 装配时把它交给执行器。 */
class EngineBridge(
    private val engine: MacroEngine,
    private val encode: () -> String,
    private val import: (String) -> Int,
) : EngineConnector {
    override suspend fun runMacro(macroId: String) = engine.runMacroById(macroId)

    override fun launchMacro(macroId: String, source: String) = engine.launchMacroById(macroId, source)

    override fun macroEnabled(macroId: String) = engine.isEnabled(macroId)

    override fun setMacroEnabled(macroId: String, enabled: Boolean) = engine.setMacroEnabled(macroId, enabled)

    override fun deleteMacro(macroId: String) = engine.deleteMacro(macroId)

    override fun setPaused(paused: Boolean) = engine.setPaused(paused)

    override fun isPaused() = engine.paused

    override fun log(macro: Macro, text: String) = engine.logAction(macro, text)

    override fun clearLog() = engine.clearLog()

    override fun logDump() = engine.logDump()

    override suspend fun awaitEvent(timeoutMs: Long, matcher: (TriggerContextInfo) -> Boolean) = engine.awaitEvent(timeoutMs, matcher)

    override suspend fun acquireMutex(name: String, wait: Boolean) = engine.acquireMutex(name, wait)

    override fun releaseMutex(name: String) = engine.releaseMutex(name)

    override fun setCategoryEnabled(category: String, enabled: Boolean) = engine.setCategoryEnabled(category, enabled)

    override fun setTriggerEnabled(macroId: String, triggerGuid: String, enabled: Boolean) = engine.setTriggerEnabled(macroId, triggerGuid, enabled)

    override fun macrosJson() = encode()

    override fun importMacros(json: String) = import(json)

    override fun dispatchEvent(event: TriggerContextInfo) = engine.onEvent(event)

    override fun cancelMacroInstances(macroId: String, except: ExecutionContext?) = engine.cancelMacroInstances(macroId, except)

    override fun setMinLogLevel(level: String) {
        runCatching { engine.minLogLevel = dev.niza.macrorestore.macro.LogLevel.valueOf(level.uppercase()) }
    }
}
