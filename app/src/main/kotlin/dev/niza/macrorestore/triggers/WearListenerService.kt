package dev.niza.macrorestore.triggers

import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import dev.niza.macrorestore.AppGraph

/** Wear OS 手表侧（配套应用）发来的消息/数据：手机端只负责接收并派发 wear_message / wear_data 事件。 */
class WearListenerService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        super.onMessageReceived(event)
        AppGraph.graph(this).dispatch(
            TriggerContextInfo(
                "wear_message",
                variables = mapOf("wear_path" to event.path, "wear_payload" to String(event.data, Charsets.UTF_8), "wear_node" to event.requestId.toString()),
            ),
        )
    }

    override fun onDataChanged(events: DataEventBuffer) {
        super.onDataChanged(events)
        for (i in 0 until events.count) {
            val event = events[i]
            if (event.type != com.google.android.gms.wearable.DataEvent.TYPE_CHANGED) continue
            val item = event.dataItem ?: continue
            val map = com.google.android.gms.wearable.DataMap.fromByteArray(item.data ?: continue)
            val data: Map<String, String> = map.keySet().map { key -> key to (map.getString(key) ?: String(map.getByteArray(key) ?: ByteArray(0), Charsets.UTF_8)) }.toMap()
            AppGraph.graph(this).dispatch(TriggerContextInfo("wear_data", variables = mapOf("wear_path" to item.uri.path.orEmpty()) + data))
        }
    }
}

/** Pebble 手表应用（经 Pebble 官方应用）发来的 AppMessage：按 UUID 动态注册 RECEIVE_<uuid>。 */
class PebbleMessageReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
        val variables = intent.extras?.keySet()?.associateWith { key ->
            when (val value = intent.extras?.get(key)) {
                is ByteArray -> String(value, Charsets.UTF_8)
                else -> value?.toString().orEmpty()
            }
        }.orEmpty()
        AppGraph.graph(context).dispatch(TriggerContextInfo("pebble_message", variables = variables))
    }
}
