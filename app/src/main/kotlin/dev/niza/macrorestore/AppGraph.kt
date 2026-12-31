package dev.niza.macrorestore

import dev.niza.macrorestore.action.AndroidActionExecutor
import dev.niza.macrorestore.common.AndroidSystemState
import dev.niza.macrorestore.data.MacroFile
import dev.niza.macrorestore.data.MacroFileStore
import dev.niza.macrorestore.data.MacroJson
import dev.niza.macrorestore.data.SharedPreferencesVariableStore
import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.macro.MacroEngine
import dev.niza.macrorestore.notification.NotificationChannels
import dev.niza.macrorestore.triggers.AlarmScheduler
import dev.niza.macrorestore.triggers.TriggerContextInfo
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * 手工装配的对象图（不引入 DI 框架）：
 * 引擎、存储、调度器都是进程级单例，由 Application 持有；界面和各监听器都从这里取同一个引擎。
 */
class AppGraph(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val state = AndroidSystemState(context)
    val global = SharedPreferencesVariableStore(context.getSharedPreferences("global_variables", Context.MODE_PRIVATE))
    val store = MacroFileStore(File(context.filesDir, "macros.json"))
    val executor = AndroidActionExecutor(context, state)
    val engine = MacroEngine(state, executor, global, scope)
    val scheduler = AlarmScheduler(context)

    private var started = false

    fun start() {
        if (started) return
        started = true
        NotificationChannels.ensure(context)
        // 宏列表一变（加载、保存、导入）就重新对齐闹钟：定时触发器的下一次时刻由 core 算，这里只交给系统。
        scope.launch { engine.macros.collect { scheduler.reconcile(it) } }
        state.macrosProvider = { engine.macros.value }
        state.runningProvider = { id -> engine.isRunning(id) }
        engine.submit(store.load())
    }

    fun save(macros: List<Macro>) {
        val now = System.currentTimeMillis()
        val stamped = macros.map { macro ->
            if (macro.createdAt == 0L) macro.copy(createdAt = now, updatedAt = now) else macro.copy(updatedAt = now)
        }
        store.save(stamped)
        engine.submit(stamped)
    }

    fun dispatch(event: TriggerContextInfo) = engine.onEvent(event)

    /** 导入：按 id 合并，返回导入的宏数；文本不是合法文件时返回 0。 */
    fun importMacros(text: String): Int {
        val incoming = MacroJson.decodeOrEmpty(text).macros
        if (incoming.isEmpty()) return 0
        save(MacroJson.merge(engine.macros.value, incoming))
        return incoming.size
    }

    fun exportJson(): String = MacroJson.encode(MacroFile(exportedAt = System.currentTimeMillis(), macros = engine.macros.value))

    companion object {
        fun graph(context: Context): AppGraph = MacroRestoreApplication.graph(context)
    }
}
