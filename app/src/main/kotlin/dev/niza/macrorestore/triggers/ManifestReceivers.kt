package dev.niza.macrorestore.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import dev.niza.macrorestore.AppGraph
import dev.niza.macrorestore.service.MacroService

/** 清单里登记的接收器：开机/升级后拉起引擎服务；短信与去电在进程被杀后也能把宏跑起来。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            MacroService.start(context)
        }
    }
}

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        messages.groupBy { it.displayOriginatingAddress ?: "" }.forEach { (sender, parts) ->
            val body = parts.joinToString("") { it.displayMessageBody ?: "" }
            AppGraph.graph(context).dispatch(
                TriggerContextInfo("sms_received", variables = mapOf("sms_sender" to sender, "sms_body" to body)),
            )
        }
    }
}

class OutgoingCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_NEW_OUTGOING_CALL) return
        val number = intent.getStringExtra(Intent.EXTRA_PHONE_NUMBER) ?: resultData ?: ""
        CallState.lastNumber = number
        AppGraph.graph(context).dispatch(
            TriggerContextInfo("call_state", variables = mapOf("call_state" to "outgoing", "call_number" to number)),
        )
    }
}

/** 定时触发器到点：按触发器 GUID 找到所属宏与类型，派发事件，然后让调度器排下一次。 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val guid = intent.getStringExtra(AlarmScheduler.EXTRA_TRIGGER_GUID) ?: return
        val graph = AppGraph.graph(context)
        val macros = graph.engine.macros.value
        for (macro in macros) {
            val trigger = macro.findTrigger(guid) ?: continue
            if (!macro.enabled || !trigger.enabled) continue
            if (trigger.typeId in setOf("timer", "day_time", "day_of_month", "day_of_week", "sunrise_sunset")) {
                graph.dispatch(TriggerContextInfo(trigger.typeId, triggerGuid = guid, macroId = macro.id))
            }
        }
        graph.scheduler.reconcile(macros)
    }
}
