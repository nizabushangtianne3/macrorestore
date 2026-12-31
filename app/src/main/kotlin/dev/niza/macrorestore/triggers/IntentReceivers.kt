package dev.niza.macrorestore.triggers

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import dev.niza.macrorestore.AppGraph
import dev.niza.macrorestore.triggers.AlarmScheduler

/** 清单里的通用接收器：外部应用/快捷方式/通知按钮用 action=dev.niza.macrorestore.INTENT 发广播即可触发「收到 Intent」。 */
class IntentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // 清单只登记了 INVOKE/INTENT 两个 action；其他 action 只会来自 MacroService 按宏配置动态注册的接收器，同样按「收到 Intent」派发
        val graph = AppGraph.graph(context)
        val variables = intent.extras?.keySet()?.associateWith { key -> intent.extras?.get(key)?.toString().orEmpty() }.orEmpty()
        if (intent.action == ACTION_INVOKE) {
            val macroId = variables["macro_id"].orEmpty()
            if (macroId.isNotEmpty()) {
                graph.engine.launchMacroById(macroId, variables["source"].orEmpty().ifBlank { "notification" })
                return
            }
        }
        graph.dispatch(
            TriggerContextInfo(
                "intent_received",
                // 匹配用的是 Intent 自身的 action（extras 里同名键只作补充）；隐式广播由 MacroService 按配置的 action 动态注册接收
                variables = variables + mapOf("intent_action" to (intent.action ?: variables["intent_action"].orEmpty())),
            ),
        )
    }

    companion object {
        const val ACTION_INVOKE = "dev.niza.macrorestore.INVOKE_MACRO"
        const val ACTION_INTENT_RECEIVED = "dev.niza.macrorestore.INTENT"

        fun invokeIntent(context: Context, macroId: String, source: String): Intent =
            Intent(ACTION_INVOKE).setPackage(context.packageName).putExtra("macro_id", macroId).putExtra("source", source)
    }
}

/** Locale/Tasker 插件协议：其他应用对本包发 FIRE_SETTING 广播并带 Bundle，就成了「插件触发」。 */
class LocalePluginReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "com.twofortyfouram.locale.intent.action.FIRE_SETTING") return
        val bundle: Bundle? = runCatching { intent.getBundleExtra("com.twofortyfouram.locale.intent.extra.BUNDLE") }.getOrNull()
        val variables = bundle?.keySet()?.associateWith { key -> bundle.get(key)?.toString().orEmpty() }.orEmpty()
        AppGraph.graph(context).dispatch(TriggerContextInfo("locale_plugin", variables = variables + mapOf("plugin_package" to intent.`package`.orEmpty())))
    }
}

/** 数据短信：按宏里配置的端口动态注册（端口必须写进 IntentFilter，所以不能写在清单里）。 */
class DataSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "android.intent.action.DATA_SMS_RECEIVED") return
        val messages = android.provider.Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val port = intent.getIntExtra("port", -1).toString()
        messages.groupBy { it.displayOriginatingAddress ?: "" }.forEach { (sender, parts) ->
            AppGraph.graph(context).dispatch(
                TriggerContextInfo("data_sms_received", variables = mapOf("port" to port, "sms_sender" to sender, "sms_body" to parts.joinToString("") { it.displayMessageBody ?: "" })),
            )
        }
    }
}

/** 收到分享：清单里登记 ACTION_SEND，把文字或文件 URI 交给「收到分享」触发器，然后关闭。 */
class ShareReceiverActivity : android.app.Activity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action == Intent.ACTION_VIEW) {
            val uri = intent.data
            val isLink = uri?.scheme in setOf("http", "https")
            AppGraph.graph(this).dispatch(
                TriggerContextInfo(
                    if (isLink) "link_opened" else "file_opened",
                    variables = mapOf(
                        "open_uri" to uri?.toString().orEmpty(), "open_mime" to intent.type.orEmpty(),
                        "open_scheme" to uri?.scheme.orEmpty(), "open_title" to intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty(),
                    ),
                ),
            )
            finish()
            return
        }
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.clipData?.getItemAt(0)?.text?.toString().orEmpty()
        val uri = if (Intent.ACTION_SEND == intent.action) (intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM) ?: intent.clipData?.getItemAt(0)?.uri) else null
        AppGraph.graph(this).dispatch(
            TriggerContextInfo(
                "share_received",
                variables = mapOf("share_type" to if (uri != null) "file" else "text", "share_text" to text, "share_uri" to uri?.toString().orEmpty(), "share_mime" to intent.type.orEmpty()),
            ),
        )
        finish()
    }
}
