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

    // ---- 第六批：约束/触发器要读的更多设备状态；默认值表示「不知道」，安卓实现在 AndroidSystemState ----

    fun accessibilityServiceEnabled(): Boolean = false

    fun appEnabled(packageName: String): Boolean? = null

    fun appInstalled(packageName: String): Boolean? = null

    /** 此刻日历里有没有正在进行的事件。 */
    fun calendarBusy(): Boolean? = null

    fun categoryEnabled(category: String): Boolean? = null

    /** 基站标识（cid/lac 或 NCID），拿不到返回 null。 */
    fun cellTowerId(): String? = null

    fun clipboardText(): String? = null

    fun lastLocation(): Pair<Double, Double>? = null

    fun isRooted(): Boolean? = null

    fun adbGranted(): Boolean = false

    fun keyboardVisible(): Boolean = false

    fun lastRunTime(macroId: String): Long? = null

    fun launcherForeground(): Boolean = false

    fun microphoneRecording(): Boolean = false

    fun musicActive(): Boolean = false

    fun triggerEnabled(macroId: String, triggerGuid: String): Boolean? = null

    fun usbTethering(): Boolean? = null

    /** 天气缓存（温度/湿度/风速/天气代码），没有缓存返回 null。 */
    fun weatherValue(key: String): String? = null

    fun screenTextContains(text: String): Boolean? = null

    fun notificationPresent(packageOrTitle: String): Boolean? = null

    fun mediaTrack(): String? = null

    /** 直接读一个系统设置项（namespace: system/secure/global）。 */
    fun rawSetting(namespace: String, key: String): String? = null

    /** 本应用 TTS 是否正在播报。 */
    fun speakingText(): Boolean = false

    /** 工作资料当前是否开启（没有工作资料或读不到返回 null）。 */
    fun workProfileOn(): Boolean? = null

    /** 本应用是否已启用为设备管理器。 */
    fun deviceAdminActive(): Boolean = false

    /** Pebble 手表是否已连接（经 Pebble 官方应用的 state 提供者；没装则 null）。 */
    fun pebbleConnected(): Boolean? = null

    /** 快捷设置磁贴 [index]（1 起）的状态：on / off / inactive；不知道返回 null。 */
    fun quickTileState(index: Int): String? = null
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
