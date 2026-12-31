package dev.niza.macrorestore.action

import android.content.Context
import android.net.Uri
import android.os.Bundle

/**
 * 三星 Routines（com.samsung.android.app.routines）：例程列表与启停都走它暴露给第三方应用的内容提供者，
 * 新版本是 `externalprovider`，旧版本退到 `domainmodel.routinetestprovider`。只在装了 Routines 的三星设备上有意义。
 */
object SamsungRoutines {
    const val PACKAGE = "com.samsung.android.app.routines"
    private val PROVIDER = "content://$PACKAGE.externalprovider"
    private val LEGACY_PROVIDER = "content://$PACKAGE.domainmodel.routinetestprovider"

    class Routine(val name: String, val uuid: Long, val legacy: Boolean)

    fun installed(context: Context): Boolean = runCatching { context.packageManager.getPackageInfo(PACKAGE, 0); true }.getOrDefault(false)

    /** 列出 Routines 里「手动」触发的例程。 */
    fun listManual(context: Context): List<Routine> {
        val result = ArrayList<Routine>()
        runCatching {
            context.contentResolver.query(Uri.parse("$PROVIDER/routine_list?routine_type=normal&condition_type=manual"), null, null, null, null)?.use { cursor ->
                val nameColumn = listOf("name", "title").firstOrNull { cursor.getColumnIndex(it) >= 0 }?.let { cursor.getColumnIndex(it) } ?: -1
                val uuidColumn = cursor.getColumnIndex("uuid")
                if (nameColumn >= 0 && uuidColumn >= 0) while (cursor.moveToNext()) result += Routine(cursor.getString(nameColumn), cursor.getLong(uuidColumn), false)
            }
        }
        if (result.isNotEmpty()) return result
        runCatching {
            context.contentResolver.query(Uri.parse("$LEGACY_PROVIDER/routine_uuid_list?condition_type=manual"), null, null, null, null)?.use { cursor ->
                val nameColumn = listOf("name", "title").firstOrNull { cursor.getColumnIndex(it) >= 0 }?.let { cursor.getColumnIndex(it) } ?: -1
                val uuidColumn = listOf("_uuid", "uuid").firstOrNull { cursor.getColumnIndex(it) >= 0 }?.let { cursor.getColumnIndex(it) } ?: -1
                if (nameColumn >= 0 && uuidColumn >= 0) while (cursor.moveToNext()) result += Routine(cursor.getString(nameColumn), cursor.getLong(uuidColumn), true)
            }
        }
        return result
    }

    /** 提供者方法名：新版 start/end/toggle_manual_routine；旧版 run_routine/stop_routine（toggle 也用 run_routine）。 */
    fun methodFor(mode: String, legacy: Boolean): String = when {
        legacy -> if (mode == "stop") "stop_routine" else "run_routine"
        mode == "stop" -> "end_manual_routine"
        mode == "toggle" -> "toggle_manual_routine"
        else -> "start_manual_routine"
    }

    /** 按名称（不区分大小写）找例程并执行 start/stop/toggle；返回 null 表示成功，否则是失败原因。 */
    fun run(context: Context, name: String, mode: String): String? {
        if (!installed(context)) return "没有安装三星 Routines（仅三星设备）"
        val routine = listManual(context).firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: return "Routines 里没有名为「$name」的手动例程"
        return try {
            val bundle = Bundle().apply { putLong(if (routine.legacy) "_uuid" else "uuid", routine.uuid) }
            context.contentResolver.call(Uri.parse(if (routine.legacy) LEGACY_PROVIDER else PROVIDER), methodFor(mode, routine.legacy), null, bundle)
            null
        } catch (e: Exception) {
            "Routines 拒绝了请求：${e.message ?: e.javaClass.simpleName}"
        }
    }
}
