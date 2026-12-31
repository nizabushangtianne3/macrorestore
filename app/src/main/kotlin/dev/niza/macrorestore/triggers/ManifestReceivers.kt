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
            // 「设备启动完成」触发器：记下这次是开机拉起的，等宏加载完再派发。进程通常已被无障碍服务先拉起（start() 跑在前面），
            // 所以记完标志要自己派发一次；AppGraph.start() 里也会查一次，兜住进程在接收器和服务之间被杀的情况。
            if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
                context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).edit().putBoolean("pending_boot_event", true).apply()
                AppGraph.graph(context).dispatchPendingBootEvent()
            }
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
        val graph = AppGraph.graph(context)
        val event = TriggerContextInfo("call_state", variables = mapOf("call_state" to "outgoing", "call_number" to number))
        graph.dispatch(event)
        // 「拨打电话」触发器配置了「拦截不拨出」：MacroDroid 在这里 setResultData(null)+abortBroadcast()。
        // Android 10+ 普通应用的拦截会被系统忽略（要用 CallRedirectionService），所以只尽力而为，宏照常触发。
        val info = dev.niza.macrorestore.common.Catalogs.trigger("dial_number")
        val block = graph.engine.macros.value.any { macro ->
            macro.enabled && macro.triggers.any { trigger ->
                trigger.enabled && trigger.typeId == "dial_number" && trigger.config["make_call"] == "false" &&
                    (info?.matcher?.invoke(trigger, event, graph.state) ?: false)
            }
        }
        if (block) runCatching {
            setResultData(null)
            abortBroadcast()
        }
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
