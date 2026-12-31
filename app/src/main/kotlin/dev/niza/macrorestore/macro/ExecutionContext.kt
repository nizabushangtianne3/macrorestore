package dev.niza.macrorestore.macro
import dev.niza.macrorestore.common.SystemState
import dev.niza.macrorestore.common.VariableStore

import dev.niza.macrorestore.common.Expression
import dev.niza.macrorestore.common.MagicText
import dev.niza.macrorestore.common.Stopwatches
import dev.niza.macrorestore.triggers.Trigger
import dev.niza.macrorestore.triggers.TriggerContextInfo
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 一次宏运行期间的作用域：局部变量、当前循环下标、取消标志，以及把 {变量} 解析成值的入口。
 * 解析顺序：loop_index/宏名 → 局部变量 → 全局变量 → 触发上下文数据 → 设备状态变量 → 内置时间变量。
 */
class ExecutionContext(
    val macro: Macro,
    val trigger: Trigger?,
    val triggerContext: TriggerContextInfo,
    val global: VariableStore,
    val state: SystemState,
    val startedAt: Long,
    val zone: ZoneId,
) {
    val local: MutableMap<String, String> = LinkedHashMap<String, String>().apply {
        macro.variables.forEach { put(it.name, it.initialValue) }
    }

    /** 最内层循环的当前次数（从 1 起），不在循环里时为 null。 */
    var loopIndex: Int? = null

    @Volatile
    var cancelled: Boolean = false

    /** 宏结束（正常、停止或取消）时必须执行清理的动作登记在这里，例如释放持有的互斥锁。 */
    val onFinish = ArrayList<() -> Unit>()

    /** 全局变量被本宏改写时的回调（引擎用它派发 variable_changed 事件）。 */
    var onGlobalVariableChanged: ((String, String) -> Unit)? = null

    fun now(): ZonedDateTime = Instant.ofEpochMilli(startedAt).atZone(zone)

    fun resolve(name: String): String? = when {
        name == "loop_index" -> loopIndex?.toString()
        name == "macro_name" -> macro.name
        name.startsWith("stopwatch_") -> Stopwatches.format(name.removePrefix("stopwatch_"), state.now())
        local.containsKey(name) -> local[name]
        else -> global.get(name) ?: triggerContext[name] ?: deviceVariable(name) ?: MagicText.builtin(name, startedAt, zone)
    }

    /**
     * 设备状态类内置变量：If 条件和表达式约束里直接写 {battery_level} <= 20、{wifi_connected} == true，
     * 不要求触发器先把它们带进上下文。触发上下文里有同名数据时以上下文为准（先于这里解析）。
     */
    private fun deviceVariable(name: String): String? = when (name) {
        "battery_level" -> state.batteryPercent().toString()
        "battery_charging", "power_connected" -> state.isCharging().toString()
        "screen_on" -> state.isScreenOn().toString()
        "wifi_connected" -> state.isWifiConnected().toString()
        "wifi_ssid" -> state.wifiSsid()
        "bluetooth_enabled" -> state.isBluetoothEnabled().toString()
        "airplane_mode" -> state.isAirplaneMode().toString()
        "headphones_connected" -> state.isHeadphonesConnected().toString()
        "foreground_app" -> state.foregroundPackage()
        else -> null
    }

    fun magic(text: String): String = MagicText.apply(text, ::resolve)

    fun evaluate(expression: String): Boolean = Expression.evaluate(expression, ::resolve)

    fun setVariable(scope: String, name: String, value: String) {
        if (scope == "global") {
            global.set(name, value)
            onGlobalVariableChanged?.invoke(name, value)
        } else {
            local[name] = value
        }
    }
}
