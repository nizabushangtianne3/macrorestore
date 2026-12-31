package dev.niza.macrorestore.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.niza.macrorestore.AppGraph
import dev.niza.macrorestore.macro.Macro
import kotlinx.coroutines.launch

/** 列表页与日志页共用的状态：宏列表、正在运行的宏、运行日志，以及对它们的操作。 */
class AppViewModel(private val graph: AppGraph) : ViewModel() {
    val macros = graph.engine.macros
    val running = graph.engine.running
    val log = graph.engine.log

    fun toggleEnabled(macro: Macro) = update { list -> list.map { if (it.id == macro.id) it.copy(enabled = !it.enabled) else it } }

    fun delete(macroId: String) = update { list -> list.filterNot { it.id == macroId } }

    /** 立即运行：忽略触发器匹配，仍检查宏级约束。任何宏都能用，方便调试。 */
    fun runNow(macroId: String) {
        viewModelScope.launch {
            graph.engine.macros.value.firstOrNull { it.id == macroId }?.let { graph.engine.runNow(it) }
        }
    }

    fun saveAll(macros: List<Macro>) = graph.save(macros)

    fun import(text: String): Int = graph.importMacros(text)

    fun export(): String = graph.exportJson()

    fun clearLog() = graph.engine.clearLog()

    private fun update(transform: (List<Macro>) -> List<Macro>) = graph.save(transform(graph.engine.macros.value))

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer { AppViewModel(AppGraph.graph(context.applicationContext)) }
        }
    }
}
