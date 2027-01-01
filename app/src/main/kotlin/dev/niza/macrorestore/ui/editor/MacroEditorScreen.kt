package dev.niza.macrorestore.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.niza.macrorestore.common.IdentifiedItem
import dev.niza.macrorestore.common.Catalogs
import dev.niza.macrorestore.ui.common.ConfirmDialog
import dev.niza.macrorestore.ui.common.EmptyState

private val icons = listOf(
    "⚡", "🔋", "🔔", "📱", "📶", "🔵", "✈️", "🔌", "🎧", "🕐", "⏱️", "🔆", "🌙", "💬", "📞", "🌐",
    "🔊", "🎵", "📩", "🧭", "🧩", "🛠️", "🔒", "🧠", "📂", "📷", "🎮", "🏠", "🚗", "☕", "🌈", "⭐",
)

class PickerRequest(val kind: ItemKind, val host: ConstraintHost)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MacroEditorScreen(macroId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val viewModel: EditorViewModel = viewModel(factory = EditorViewModel.factory(context, macroId))
    val macro by viewModel.macro.collectAsStateWithLifecycle()
    val dirty by viewModel.dirty.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var nameError by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<PickerRequest?>(null) }
    var configuring by remember { mutableStateOf<ConfigRequest?>(null) }
    var iconDialog by remember { mutableStateOf(false) }
    var discardDialog by remember { mutableStateOf(false) }

    fun saveAndExit() {
        if (viewModel.save()) onBack() else nameError = true
    }

    fun handleBack() {
        when {
            !dirty -> onBack()
            macro.name.isNotBlank() -> saveAndExit()
            else -> discardDialog = true
        }
    }

    BackHandler { handleBack() }

    val tabs = listOf(
        "触发器 ${macro.triggers.size}",
        "动作 ${macro.actions.size}",
        "约束 ${macro.constraints.size}",
        "变量 ${macro.variables.size}",
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (viewModel.isNew) "新建宏" else "编辑宏") },
                navigationIcon = { IconButton(onClick = ::handleBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") } },
                actions = { IconButton(onClick = ::saveAndExit) { Icon(Icons.Default.Check, contentDescription = "保存") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = macro.name,
                    onValueChange = { nameError = false; viewModel.update { m -> m.copy(name = it) } },
                    label = { Text("宏名称") },
                    isError = nameError,
                    supportingText = if (nameError) {
                        { Text("名称不能为空") }
                    } else {
                        null
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { iconDialog = true }) { Text(macro.icon, fontSize = 24.sp) }
            }
            OutlinedTextField(
                value = macro.category,
                onValueChange = { value -> viewModel.update { m -> m.copy(category = value) } },
                label = { Text("分类（可选）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            TabRow(selectedTabIndex = tab) {
                tabs.forEachIndexed { index, title ->
                    Tab(selected = tab == index, onClick = { tab = index }, text = { Text(title) })
                }
            }
            when (tab) {
                0 -> ItemListPanel(
                    kind = ItemKind.Trigger,
                    hint = "任何一个启用的触发器命中都会运行这个宏。",
                    items = macro.triggers,
                    onAdd = { picker = PickerRequest(ItemKind.Trigger, ConstraintHost.Macro) },
                    onEdit = { item -> configuring = ConfigRequest(ItemKind.Trigger, item.typeId, item, ConstraintHost.Macro) },
                    onAddConstraint = { item -> picker = PickerRequest(ItemKind.Constraint, ConstraintHost.Item(ItemKind.Trigger, item.guid)) },
                    onToggle = { item, enabled -> viewModel.setEnabled(ItemKind.Trigger, item.guid, enabled) },
                    onMove = { item, up -> viewModel.move(ItemKind.Trigger, item.guid, up) },
                    onRemove = { item -> viewModel.remove(ItemKind.Trigger, item.guid) },
                    onRemoveConstraint = { item, constraint -> viewModel.remove(ItemKind.Constraint, constraint.guid, ConstraintHost.Item(ItemKind.Trigger, item.guid)) },
                )
                1 -> ItemListPanel(
                    kind = ItemKind.Action,
                    hint = "动作从上到下依次执行；If / Else / End If 与 Repeat 开始 / 结束要成对使用。",
                    items = macro.actions,
                    onAdd = { picker = PickerRequest(ItemKind.Action, ConstraintHost.Macro) },
                    onEdit = { item -> configuring = ConfigRequest(ItemKind.Action, item.typeId, item, ConstraintHost.Macro) },
                    onAddConstraint = { item -> picker = PickerRequest(ItemKind.Constraint, ConstraintHost.Item(ItemKind.Action, item.guid)) },
                    onToggle = { item, enabled -> viewModel.setEnabled(ItemKind.Action, item.guid, enabled) },
                    onMove = { item, up -> viewModel.move(ItemKind.Action, item.guid, up) },
                    onRemove = { item -> viewModel.remove(ItemKind.Action, item.guid) },
                    onRemoveConstraint = { item, constraint -> viewModel.remove(ItemKind.Constraint, constraint.guid, ConstraintHost.Item(ItemKind.Action, item.guid)) },
                )
                2 -> Column {
                    ItemListPanel(
                        kind = ItemKind.Constraint,
                        hint = if (macro.constraintLogic == "or") "任一启用的约束满足，宏就会执行（或）。" else "所有启用的约束都满足，宏才会执行（与）。",
                        items = macro.constraints,
                        onAdd = { picker = PickerRequest(ItemKind.Constraint, ConstraintHost.Macro) },
                        onEdit = { item -> configuring = ConfigRequest(ItemKind.Constraint, item.typeId, item, ConstraintHost.Macro) },
                        onAddConstraint = null,
                        onToggle = { item, enabled -> viewModel.setEnabled(ItemKind.Constraint, item.guid, enabled) },
                        onMove = { item, up -> viewModel.move(ItemKind.Constraint, item.guid, up) },
                        onRemove = { item -> viewModel.remove(ItemKind.Constraint, item.guid) },
                        onRemoveConstraint = null,
                    )
                    // 宏级约束的组合方式（原版 Macro.isConstraintOrCondition）：多个约束时才有「或」的意义
                    if (macro.constraints.size >= 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("任一约束满足即可（或）", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = macro.constraintLogic == "or", onCheckedChange = { or -> viewModel.update { it.copy(constraintLogic = if (or) "or" else "and") } })
                        }
                    }
                }
                else -> VariablesPanel(viewModel)
            }
        }
    }

    picker?.let { request ->
        ItemPickerDialog(
            kind = request.kind,
            onPick = { typeId -> configuring = ConfigRequest(request.kind, typeId, null, request.host) },
            onDismiss = { picker = null },
        )
    }
    configuring?.let { request ->
        ItemConfigDialog(
            request = request,
            onConfirm = { item, host ->
                viewModel.upsert(item, host)
                configuring = null
            },
            onDismiss = { configuring = null },
        )
    }
    if (iconDialog) {
        IconPickerDialog(
            current = macro.icon,
            onPick = { icon -> viewModel.update { m -> m.copy(icon = icon) }; iconDialog = false },
            onDismiss = { iconDialog = false },
        )
    }
    if (discardDialog) {
        ConfirmDialog(
            title = "放弃修改？",
            text = "宏还没有名称，无法保存。要放弃这次修改吗？",
            confirmLabel = "放弃",
            onConfirm = { discardDialog = false; onBack() },
            onDismiss = { discardDialog = false },
        )
    }
}

@Composable
private fun ItemListPanel(
    kind: ItemKind,
    hint: String,
    items: List<IdentifiedItem>,
    onAdd: () -> Unit,
    onEdit: (IdentifiedItem) -> Unit,
    onAddConstraint: ((IdentifiedItem) -> Unit)?,
    onToggle: (IdentifiedItem, Boolean) -> Unit,
    onMove: (IdentifiedItem, Boolean) -> Unit,
    onRemove: (IdentifiedItem) -> Unit,
    onRemoveConstraint: ((IdentifiedItem, dev.niza.macrorestore.constraint.Constraint) -> Unit)?,
) {
    Column(Modifier.fillMaxSize()) {
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        if (items.isEmpty()) {
            EmptyState(title = "还没有${kind.label}", hint = "点下面的「添加${kind.label}」开始。", modifier = Modifier.fillMaxWidth())
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(items, key = { it.guid }) { item ->
                    ItemRow(kind, item, onEdit, onAddConstraint, onToggle, onMove, onRemove, onRemoveConstraint)
                    HorizontalDivider()
                }
            }
        }
        TextButton(onClick = onAdd, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Text("+ 添加${kind.label}") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemRow(
    kind: ItemKind,
    item: IdentifiedItem,
    onEdit: (IdentifiedItem) -> Unit,
    onAddConstraint: ((IdentifiedItem) -> Unit)?,
    onToggle: (IdentifiedItem, Boolean) -> Unit,
    onMove: (IdentifiedItem, Boolean) -> Unit,
    onRemove: (IdentifiedItem) -> Unit,
    onRemoveConstraint: ((IdentifiedItem, dev.niza.macrorestore.constraint.Constraint) -> Unit)?,
) {
    Row(Modifier.fillMaxWidth().clickable { onEdit(item) }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(kind.icon(item.typeId), fontSize = 20.sp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            val label = item.itemLabel()
            Text(
                kind.name(item.typeId) + (if (label.isNotBlank()) "（$label）" else "") + if (!item.enabled) " · 已禁用" else "",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val summary = item.summary()
            if (summary.isNotBlank()) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val constraints = item.itemConstraints()
            if (constraints.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("约束:", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                    constraints.forEach { constraint ->
                        AssistChip(
                            onClick = { onRemoveConstraint?.invoke(item, constraint) },
                            label = { Text((if (constraint.enabled) "" else "⊘") + Catalogs.constraintName(constraint.typeId), style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }
            if (onAddConstraint != null) {
                TextButton(onClick = { onAddConstraint(item) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text("+ 条目约束", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Switch(checked = item.enabled, onCheckedChange = { onToggle(item, it) })
            Row {
                IconButton(onClick = { onMove(item, true) }) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "上移") }
                IconButton(onClick = { onMove(item, false) }) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "下移") }
            }
        }
        Column {
            IconButton(onClick = { onEdit(item) }) { Icon(Icons.Default.Edit, contentDescription = "编辑") }
            IconButton(onClick = { onRemove(item) }) { Icon(Icons.Default.Delete, contentDescription = "删除") }
        }
    }
}

@Composable
private fun VariablesPanel(viewModel: EditorViewModel) {
    val macro by viewModel.macro.collectAsStateWithLifecycle()
    var newName by remember { mutableStateOf("") }
    var newValue by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        Text(
            "局部变量每次运行宏时从初值开始，用「设置变量」动作改写，在文本里写 {名字} 引用。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(Modifier.weight(1f)) {
            items(macro.variables.size) { index ->
                val variable = macro.variables[index]
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = variable.name,
                        onValueChange = { viewModel.updateVariable(index, it, variable.initialValue) },
                        label = { Text("名字") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = variable.initialValue,
                        onValueChange = { viewModel.updateVariable(index, variable.name, it) },
                        label = { Text("初值") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.removeVariable(index) }) { Icon(Icons.Default.Delete, contentDescription = "删除变量") }
                }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("名字") }, singleLine = true, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(value = newValue, onValueChange = { newValue = it }, label = { Text("初值") }, singleLine = true, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            TextButton(
                onClick = {
                    if (newName.isNotBlank()) {
                        viewModel.addVariable(newName, newValue)
                        newName = ""
                        newValue = ""
                    }
                },
            ) { Text("添加") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconPickerDialog(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择图标") },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                icons.forEach { icon ->
                    FilterChip(selected = icon == current, onClick = { onPick(icon) }, label = { Text(icon, fontSize = 20.sp) })
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}
