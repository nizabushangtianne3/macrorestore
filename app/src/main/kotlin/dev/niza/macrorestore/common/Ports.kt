package dev.niza.macrorestore.common

import dev.niza.macrorestore.action.Action
import dev.niza.macrorestore.macro.ExecutionContext
import java.time.ZoneId

/**
 * 引擎读取设备状态的端口。匹配与约束只经这里看设备；安卓实现在 [AndroidSystemState]，测试用假实现。
 */
interface SystemState {
    fun now(): Long
    fun zone(): ZoneId = ZoneId.systemDefault()
    fun batteryPercent(): Int
    fun isCharging(): Boolean
    fun isScreenOn(): Boolean
    fun isWifiConnected(): Boolean
    fun wifiSsid(): String?
    fun isBluetoothEnabled(): Boolean
    fun isAirplaneMode(): Boolean
    fun isHeadphonesConnected(): Boolean
    fun foregroundPackage(): String?

    /** 按 [SettingSpec.id] 读设备状态；未知或读不到返回 null。 */
    fun settingValue(id: String): String? = null

    /** 另一个宏的（启用, 正在运行）状态；不知道返回 null。 */
    fun macroState(macroId: String): Pair<Boolean, Boolean>? = null

    /** 「禁用 MacroDroid」是否生效（引擎暂停）。 */
    fun enginePaused(): Boolean = false
}

/** 全局变量存储：跨宏共享、重启后仍在。 */
interface VariableStore {
    fun get(name: String): String?
    fun set(name: String, value: String)
    fun remove(name: String)
    fun names(): Set<String>
}

class InMemoryVariableStore : VariableStore {
    private val values = LinkedHashMap<String, String>()

    @Synchronized
    override fun get(name: String): String? = values[name]

    @Synchronized
    override fun set(name: String, value: String) {
        values[name] = value
    }

    @Synchronized
    override fun remove(name: String) {
        values.remove(name)
    }

    @Synchronized
    override fun names(): Set<String> = values.keys.toSet()
}

/**
 * 一次动作的结果。[cancel] 为真表示动作要求宏到此为止（例如互斥锁「占用时跳过」）：引擎记日志后结束宏，不算失败。
 */
data class ActionOutcome(val success: Boolean, val message: String? = null, val cancel: Boolean = false) {
    companion object {
        val OK = ActionOutcome(true)

        fun failure(message: String) = ActionOutcome(false, message)

        fun cancel(message: String) = ActionOutcome(true, message, cancel = true)
    }
}

/**
 * 动作执行端口：控制流（If/Else/Repeat/Stop/SetVariable）由引擎自己处理，其余动作按 typeId 交给这里。
 * 安卓实现是 [dev.niza.macrorestore.action.AndroidActionExecutor]，测试里是记录调用的假实现。
 */
interface ActionExecutor {
    suspend fun execute(action: Action, context: ExecutionContext): ActionOutcome
}
