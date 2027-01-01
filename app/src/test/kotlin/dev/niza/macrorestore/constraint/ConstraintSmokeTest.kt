package dev.niza.macrorestore.constraint

import dev.niza.macrorestore.common.Catalogs
import dev.niza.macrorestore.common.InMemoryVariableStore
import dev.niza.macrorestore.common.SystemState
import dev.niza.macrorestore.macro.ExecutionContext
import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.triggers.TriggerContextInfo
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * 约束冒烟：目录里 100 种约束逐个用默认配置求值，不许抛异常。
 * 引擎对约束的 evaluate 是 runCatching → 异常被当成「不满足」静默吞掉，所以逻辑错误在设备上只表现为「宏总是不跑」，单元测试全绿。
 */
class ConstraintSmokeTest {
    private class State(private val setting: String?) : SystemState {
        override fun now() = 1_700_000_000_000L
        override fun zone(): ZoneId = ZoneId.of("Asia/Shanghai")
        override fun batteryPercent() = 50
        override fun isCharging() = false
        override fun isScreenOn() = true
        override fun isWifiConnected() = true
        override fun wifiSsid(): String? = "ssid"
        override fun isBluetoothEnabled() = true
        override fun isAirplaneMode() = false
        override fun isHeadphonesConnected() = false
        override fun foregroundPackage(): String? = "com.android.settings"
        override fun settingValue(id: String): String? = setting
        override fun macroState(macroId: String): Pair<Boolean, Boolean>? = true to false
        override fun accessibilityServiceEnabled(): Boolean = true
        override fun appEnabled(packageName: String): Boolean? = true
        override fun appInstalled(packageName: String): Boolean? = true
    }

    private fun exec(state: SystemState) = ExecutionContext(
        Macro(id = "m", name = "m"), null,
        TriggerContextInfo("manual", variables = mapOf("call_number" to "5551234", "sms_sender" to "5551234", "sms_body" to "hi", "app_package" to "com.android.settings", "battery_level" to "50")),
        InMemoryVariableStore(), state, 1_700_000_000_000L, ZoneId.of("Asia/Shanghai"),
    )

    @Test
    fun everyConstraintEvaluatesWithoutThrowing() {
        val failures = ArrayList<String>()
        var count = 0
        listOf(State("1"), State(null)).forEach { state ->
            val context = exec(state)
            Catalogs.constraints.forEach { info ->
                val defaults = info.fields.associate { it.key to it.default }
                val filled = info.fields.associate { field -> field.key to field.default.ifEmpty { if (field.required) placeholder(field.key) else "" } }
                listOf(defaults, filled).forEach { config ->
                    count++
                    runCatching { info.evaluate(Constraint(typeId = info.typeId, config = config), context) }
                        .onFailure { failures += "${info.typeId} 配置=$config → ${it::class.java.simpleName}: ${it.message}" }
                }
            }
        }
        assertTrue(failures.isEmpty(), "${count} 次求值里有异常：\n${failures.joinToString("\n")}")
        assertTrue(count >= 200, "只求值了 $count 次")
    }

    private fun placeholder(key: String): String = when (key) {
        "condition" -> "{battery_level} > 0"
        "value", "level", "count", "seconds", "minutes", "days", "threshold" -> "1"
        else -> "x"
    }
}
