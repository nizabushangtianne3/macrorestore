package dev.niza.macrorestore.triggers

import android.telephony.PhoneStateListener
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
    }

    fun start() {
        @Suppress("DEPRECATION")
        telephony.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
    }

    fun stop() {
        @Suppress("DEPRECATION")
        telephony.listen(listener, PhoneStateListener.LISTEN_NONE)
    }
}
