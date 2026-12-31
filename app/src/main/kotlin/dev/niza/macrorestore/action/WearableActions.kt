package dev.niza.macrorestore.action

import android.content.Intent
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import dev.niza.macrorestore.common.ActionOutcome
import dev.niza.macrorestore.macro.ExecutionContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.util.UUID

/** 手表侧动作（手机端发往 Wear/Pebble 配套应用）：Wear 消息与数据项、Pebble AppMessage。 */
class WearableActions(private val ctx: ActionContext) : ActionHandler {
    override suspend fun handle(action: Action, exec: ExecutionContext): ActionOutcome? =
        when (action.typeId) {
            "wear_message" -> wearMessage(action, exec)
            "wear_data" -> wearData(action, exec)
            "pebble_message" -> pebbleMessage(action, exec)
            else -> null
        }

    /** 向所有已连接的 Wear 节点发 Message（配套手表应用按 path 接收）。 */
    private suspend fun wearMessage(action: Action, exec: ExecutionContext): ActionOutcome {
        val path = exec.magic(action.string("path", "/macrorestore")).ifBlank { "/macrorestore" }
        val payload = exec.magic(action.string("payload")).toByteArray(Charsets.UTF_8)
        return withContext(Dispatchers.IO) {
            try {
                val nodes = Wearable.getNodeClient(ctx.context).connectedNodes.await()
                if (nodes.isEmpty()) return@withContext ActionOutcome.failure("没有已连接的 Wear 节点")
                nodes.forEach { node -> Wearable.getMessageClient(ctx.context).sendMessage(node.id, path, payload).await() }
                ActionOutcome(true, "已发送到 ${nodes.size} 个节点")
            } catch (e: Exception) {
                ActionOutcome.failure("发送失败：${e.message}")
            }
        }
    }

    /** 写 DataItem（表盘 complication 常用这种方式刷新）。 */
    private suspend fun wearData(action: Action, exec: ExecutionContext): ActionOutcome {
        val path = exec.magic(action.string("path", "/macrorestore/data")).ifBlank { "/macrorestore/data" }
        return withContext(Dispatchers.IO) {
            try {
                val request = PutDataMapRequest.create(path)
                exec.magic(action.string("pairs")).lines().forEach { line ->
                    val separator = line.indexOf('=')
                    if (separator > 0) request.dataMap.putString(line.substring(0, separator).trim(), line.substring(separator + 1).trim())
                }
                request.dataMap.putLong("updated", System.currentTimeMillis())
                request.setUrgent()
                Wearable.getDataClient(ctx.context).putDataItem(request.asPutDataRequest()).await()
                ActionOutcome(true, "数据项已写入 $path")
            } catch (e: Exception) {
                ActionOutcome.failure("写入失败：${e.message}")
            }
        }
    }

    /** Pebble AppMessage：按 PebbleKit 约定发 SEND_C 广播给 Pebble 官方应用（需已安装）。 */
    private fun pebbleMessage(action: Action, exec: ExecutionContext): ActionOutcome {
        val uuidText = exec.magic(action.string("uuid")).trim()
        val uuid = runCatching { UUID.fromString(uuidText) }.getOrNull() ?: return ActionOutcome.failure("UUID 格式不对：$uuidText")
        val bytes = ByteBuffer.allocate(16).putLong(uuid.mostSignificantBits).putLong(uuid.leastSignificantBits).array()
        val intent = Intent("com.getpebble.action.SEND_C")
            .putExtra("message_type", "C")
            .putExtra("uuid", bytes)
        exec.magic(action.string("pairs")).lines().forEach { line ->
            val separator = line.indexOf('=')
            if (separator <= 0) return@forEach
            val key = line.substring(0, separator).trim()
            val value = line.substring(separator + 1).trim()
            intent.putExtra(key, value.toIntOrNull()?.let { "\"$it\"" } ?: "\"${value.replace("\"", "\\\"")}\"")
        }
        val installed = runCatching { ctx.context.packageManager.getPackageInfo("com.getpebble.android.basalt", 0); true }.getOrDefault(false)
        if (!installed) return ActionOutcome.failure("没有安装 Pebble 官方应用（com.getpebble.android.basalt）")
        return try {
            ctx.context.sendBroadcast(intent)
            ActionOutcome(true, "已发送 AppMessage")
        } catch (e: Exception) {
            ActionOutcome.failure("发送失败：${e.message}")
        }
    }
}
