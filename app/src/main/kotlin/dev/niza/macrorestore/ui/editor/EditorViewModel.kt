package dev.niza.macrorestore.ui.editor

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.niza.macrorestore.AppGraph
import dev.niza.macrorestore.action.Action
import dev.niza.macrorestore.constraint.Constraint
import dev.niza.macrorestore.common.IdentifiedItem
import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.macro.MacroVariable
import dev.niza.macrorestore.triggers.Trigger
import dev.niza.macrorestore.common.Catalogs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ItemKind(val label: String) {
    Trigger("触发器"), Action("动作"), Constraint("约束");

    fun fields(typeId: String) = when (this) {
        Trigger -> Catalogs.trigger(typeId)?.fields.orEmpty()
        Action -> Catalogs.action(typeId)?.fields.orEmpty()
        Constraint -> Catalogs.constraint(typeId)?.fields.orEmpty()
    }

    fun name(typeId: String) = when (this) {
        Trigger -> Catalogs.triggerName(typeId)
        Action -> Catalogs.actionName(typeId)
        Constraint -> Catalogs.constraintName(typeId)
    }

    fun icon(typeId: String) = when (this) {
        Trigger -> Catalogs.trigger(typeId)?.icon
        Action -> Catalogs.action(typeId)?.icon
        Constraint -> Catalogs.constraint(typeId)?.icon
    } ?: "•"
}

/** 约束挂在谁身上：宏级，或某个触发器/动作自己。 */
sealed class ConstraintHost {
    data object Macro : ConstraintHost()

    data class Item(val kind: ItemKind, val guid: String) : ConstraintHost()
}

/** 新建条目时用它带默认值；已有条目直接传实例。 */
class ConfigRequest(
    val kind: ItemKind,
    val typeId: String,
    val existing: IdentifiedItem?,
    val host: ConstraintHost,
)

fun IdentifiedItem.copyWith(config: Map<String, String>, enabled: Boolean, constraints: List<Constraint>, label: String): IdentifiedItem = when (this) {
    is Trigger -> copy(config = config, enabled = enabled, constraints = constraints)
    is Action -> copy(config = config, enabled = enabled, constraints = constraints, label = label)
    is Constraint -> copy(config = config, enabled = enabled)
    else -> this
}

fun IdentifiedItem.itemLabel(): String = (this as? Action)?.label.orEmpty()

fun IdentifiedItem.itemConstraints(): List<Constraint> = (this as? dev.niza.macrorestore.common.SelectableItem)?.constraints.orEmpty()

fun IdentifiedItem.summary(): String {
    val kind = when (this) {
        is Trigger -> ItemKind.Trigger
        is Action -> ItemKind.Action
        else -> ItemKind.Constraint
    }
    return dev.niza.macrorestore.common.ItemSummaries.describe(this, kind.fields(typeId))
}

/**
 * 编辑页的工作副本：所有改动只在这个 ViewModel 里，按保存才写回 [AppGraph]。
 */
class EditorViewModel(private val graph: AppGraph, macroId: String) : ViewModel() {
    private val original = graph.engine.macros.value.firstOrNull { it.id == macroId }
    val isNew = original == null

    private val _macro = MutableStateFlow(original ?: Macro())
    val macro: StateFlow<Macro> = _macro.asStateFlow()

    private val _dirty = MutableStateFlow(false)
    val dirty: StateFlow<Boolean> = _dirty.asStateFlow()

    fun update(transform: (Macro) -> Macro) {
        _macro.value = transform(_macro.value)
        _dirty.value = true
    }

    fun items(kind: ItemKind): List<IdentifiedItem> = when (kind) {
        ItemKind.Trigger -> _macro.value.triggers
        ItemKind.Action -> _macro.value.actions
        ItemKind.Constraint -> _macro.value.constraints
    }

    fun upsert(item: IdentifiedItem, host: ConstraintHost = ConstraintHost.Macro) {
        when (item) {
            is Trigger -> update { macro -> macro.copy(triggers = upsertIn(macro.triggers, item)) }
            is Action -> update { macro -> macro.copy(actions = upsertIn(macro.actions, item)) }
            is Constraint -> when (host) {
                ConstraintHost.Macro -> update { macro -> macro.copy(constraints = upsertIn(macro.constraints, item)) }
                is ConstraintHost.Item -> update { macro -> withItem(macro, host.kind, host.guid) { it.copyWith(it.config, it.enabled, upsertIn(it.itemConstraints(), item), it.itemLabel()) } }
            }
            else -> Unit
        }
    }

    fun remove(kind: ItemKind, guid: String, host: ConstraintHost = ConstraintHost.Macro) {
        when (kind) {
            ItemKind.Trigger -> update { it.copy(triggers = it.triggers.filterNot { t -> t.guid == guid }) }
            ItemKind.Action -> update { it.copy(actions = it.actions.filterNot { a -> a.guid == guid }) }
            ItemKind.Constraint -> when (host) {
                ConstraintHost.Macro -> update { it.copy(constraints = it.constraints.filterNot { c -> c.guid == guid }) }
                is ConstraintHost.Item -> update { macro ->
                    withItem(macro, host.kind, host.guid) { it.copyWith(it.config, it.enabled, it.itemConstraints().filterNot { c -> c.guid == guid }, it.itemLabel()) }
                }
            }
        }
    }

    fun move(kind: ItemKind, guid: String, up: Boolean, host: ConstraintHost = ConstraintHost.Macro) {
        fun <T> shifted(list: List<T>, guidOf: (T) -> String): List<T> {
            val index = list.indexOfFirst { guidOf(it) == guid }
            val target = if (up) index - 1 else index + 1
            if (index < 0 || target !in list.indices) return list
            return list.toMutableList().apply {
                val item = removeAt(index)
                add(target, item)
            }
        }
        when (kind) {
            ItemKind.Trigger -> update { it.copy(triggers = shifted(it.triggers) { t -> t.guid }) }
            ItemKind.Action -> update { it.copy(actions = shifted(it.actions) { a -> a.guid }) }
            ItemKind.Constraint -> when (host) {
                ConstraintHost.Macro -> update { it.copy(constraints = shifted(it.constraints) { c -> c.guid }) }
                is ConstraintHost.Item -> update { macro ->
                    withItem(macro, host.kind, host.guid) { item ->
                        item.copyWith(item.config, item.enabled, shifted(item.itemConstraints()) { c -> c.guid }, item.itemLabel())
                    }
                }
            }
        }
    }

    fun setEnabled(kind: ItemKind, guid: String, enabled: Boolean, host: ConstraintHost = ConstraintHost.Macro) {
        when (kind) {
            ItemKind.Trigger -> update { it.copy(triggers = it.triggers.map { t -> if (t.guid == guid) t.copy(enabled = enabled) else t }) }
            ItemKind.Action -> update { it.copy(actions = it.actions.map { a -> if (a.guid == guid) a.copy(enabled = enabled) else a }) }
            ItemKind.Constraint -> when (host) {
                ConstraintHost.Macro -> update { it.copy(constraints = it.constraints.map { c -> if (c.guid == guid) c.copy(enabled = enabled) else c }) }
                is ConstraintHost.Item -> update { macro ->
                    withItem(macro, host.kind, host.guid) { item ->
                        item.copyWith(item.config, item.enabled, item.itemConstraints().map { c -> if (c.guid == guid) c.copy(enabled = enabled) else c }, item.itemLabel())
                    }
                }
            }
        }
    }

    fun addVariable(name: String, value: String) = update { it.copy(variables = it.variables + MacroVariable(name.trim(), value)) }

    fun updateVariable(index: Int, name: String, value: String) = update { macro ->
        macro.copy(variables = macro.variables.mapIndexed { i, variable -> if (i == index) MacroVariable(name, value) else variable })
    }

    fun removeVariable(index: Int) = update { it.copy(variables = it.variables.filterIndexed { i, _ -> i != index }) }

    /** 名称非空才保存；新宏追加到列表末尾。返回是否保存成功。 */
    fun save(): Boolean {
        val current = _macro.value
        if (current.name.isBlank()) return false
        val list = graph.engine.macros.value
        graph.save(if (isNew) list + current else list.map { if (it.id == current.id) current else it })
        _dirty.value = false
        return true
    }

    private fun <T : IdentifiedItem> upsertIn(list: List<T>, item: T): List<T> {
        val index = list.indexOfFirst { it.guid == item.guid }
        return if (index >= 0) list.toMutableList().apply { set(index, item) } else list + item
    }

    private inline fun withItem(macro: Macro, kind: ItemKind, guid: String, transform: (IdentifiedItem) -> IdentifiedItem): Macro = when (kind) {
        ItemKind.Trigger -> macro.copy(triggers = macro.triggers.map { if (it.guid == guid) transform(it) as Trigger else it })
        ItemKind.Action -> macro.copy(actions = macro.actions.map { if (it.guid == guid) transform(it) as Action else it })
        ItemKind.Constraint -> macro
    }

    companion object {
        fun factory(context: Context, macroId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer { EditorViewModel(AppGraph.graph(context.applicationContext), macroId) }
        }
    }
}
