package dev.niza.macrorestore.triggers

import android.telephony.PhoneStateListener
import android.telephony.ServiceState
import android.telephony.TelephonyManager

/** 跨接收器共享的通话状态：去电接收器记下号码，PhoneStateListener 结束时用它。 */
object CallState {
    @Volatile
    var lastNumber: String = ""

    /** 是否正有来电振铃；「接听/拒接」动作用它给出更准确的结果说明。 */
    @Volatile
    var ringing: Boolean = false
        private set

    fun update(state: Int) {
        ringing = state == TelephonyManager.CALL_STATE_RINGING
    }
}

/**
 * 通话状态：RINGING → 来电；IDLE（之前不是 IDLE）→ 通话结束。去电由 [OutgoingCallReceiver] 单独派发，这里不重复。
 */
class CallMonitor(private val telephony: TelephonyManager, private val dispatch: (TriggerContextInfo) -> Unit) {
    private var lastState = TelephonyManager.CALL_STATE_IDLE

    @Suppress("DEPRECATION")
    private val listener = object : PhoneStateListener() {
        @Deprecated("Deprecated in Java")
        override fun onCallStateChanged(state: Int, phoneNumber: String?) {
            CallState.update(state)
            val number = phoneNumber?.takeIf { it.isNotBlank() } ?: CallState.lastNumber
            when {
                state == TelephonyManager.CALL_STATE_RINGING && lastState != TelephonyManager.CALL_STATE_RINGING ->
                    dispatch(TriggerContextInfo("call_state", variables = mapOf("call_state" to "incoming", "call_number" to number)))
                state == TelephonyManager.CALL_STATE_IDLE && lastState == TelephonyManager.CALL_STATE_RINGING ->
                    dispatch(TriggerContextInfo("call_state", variables = mapOf("call_state" to "missed", "call_number" to number)))
                state == TelephonyManager.CALL_STATE_IDLE && lastState != TelephonyManager.CALL_STATE_IDLE ->
                    dispatch(TriggerContextInfo("call_state", variables = mapOf("call_state" to "ended", "call_number" to number)))
                state == TelephonyManager.CALL_STATE_OFFHOOK && lastState != TelephonyManager.CALL_STATE_OFFHOOK ->
                    dispatch(TriggerContextInfo("call_state", variables = mapOf("call_state" to "active", "call_number" to number)))
            }
            if (number.isNotBlank()) CallState.lastNumber = number
            lastState = state
            // 「通话中」这类状态触发器没有设置表观察器，状态变了要让 StateMonitor 重评
            StateMonitor.requestRefresh()
        }

        // 蜂窝信号开/关：原版 PhoneStateMonitorService 就是 listen(listener, LISTEN_SERVICE_STATE)，Android 15 模拟器实测旧版路径有回调
        //（只注册新接口 ServiceStateListener 的那一轮开关飞行模式零回调；而 LISTEN_SIGNAL_STRENGTH 相反、旧版零回调，所以强度不能当信号开关的判据）
        @Deprecated("Deprecated in Java")
        override fun onServiceStateChanged(serviceState: ServiceState) = updateServiceState(serviceState)
    }

    fun start() {
        @Suppress("DEPRECATION")
        // API 31+ 目标应用：LISTEN_CALL_STATE 要 READ_PHONE_STATE（调用方已检查）；缺权限时 listen 直接抛 SecurityException 把服务搞崩，所以兜底
        val events = PhoneStateListener.LISTEN_CALL_STATE or PhoneStateListener.LISTEN_SERVICE_STATE
        runCatching { telephony.listen(listener, events) }
    }

    /**
     * 蜂窝信号开/关按「服务是否在网」判：原版 SignalOnOffTrigger 的 PhoneStateMonitorService 盯的就是 onServiceStateChanged，state == STATE_IN_SERVICE。
     * 不能按信号强度等级判：飞行模式下电话服务不发信号强度回调，等级停在最后一个值上，开关飞行模式都没有边沿（Android 15 模拟器实测）。
     */
    private fun updateServiceState(serviceState: ServiceState) {
        StateMonitor.signalInService = serviceState.state == ServiceState.STATE_IN_SERVICE
        StateMonitor.requestRefresh()
    }

    fun stop() {
        @Suppress("DEPRECATION")
        telephony.listen(listener, PhoneStateListener.LISTEN_NONE)
    }
}
