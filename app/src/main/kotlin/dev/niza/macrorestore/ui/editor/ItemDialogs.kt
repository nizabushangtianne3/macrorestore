package dev.niza.macrorestore.ui.editor

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.niza.macrorestore.action.Action
import dev.niza.macrorestore.constraint.Constraint
import dev.niza.macrorestore.common.ItemConfig
import dev.niza.macrorestore.triggers.Trigger
import dev.niza.macrorestore.common.Catalogs
import dev.niza.macrorestore.common.Category
import dev.niza.macrorestore.common.FieldSpec
import dev.niza.macrorestore.common.FieldType
import dev.niza.macrorestore.common.ItemSummaries
import dev.niza.macrorestore.common.ScheduleCalc

/** 从目录里选一种类型：按分类分组、带搜索。选中后打开配置表单。 */
@Composable
fun ItemPickerDialog(kind: ItemKind, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val groups: List<Pair<Category, List<String>>> = when (kind) {
        ItemKind.Trigger -> Catalogs.group(
            Catalogs.triggerCategories, Catalogs.triggers, { it.category },
            { "${it.name} ${it.searchTerms.joinToString(" ")}" }, query,
        ).map { (category, infos) -> category to infos.map { it.typeId } }
        ItemKind.Action -> Catalogs.group(
            Catalogs.actionCategories, Catalogs.actions, { it.category },
            { "${it.name} ${it.searchTerms.joinToString(" ")}" }, query,
        ).map { (category, infos) -> category to infos.map { it.typeId } }
        ItemKind.Constraint -> Catalogs.group(
            Catalogs.constraintCategories, Catalogs.constraints, { it.category },
            { "${it.name} ${it.searchTerms.joinToString(" ")}" }, query,
        ).map { (category, infos) -> category to infos.map { it.typeId } }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加${kind.label}") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("搜索") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (groups.isEmpty()) {
                    Text("没有匹配的${kind.label}", modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    groups.forEach { (category, typeIds) ->
                        item(key = "cat-${category.id}") {
                            Text(
                                category.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                            )
                        }
                        typeIds.forEach { typeId ->
                            item(key = typeId) {
                                Row(
                                    Modifier.fillMaxWidth().clickable { onPick(typeId) }.padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(kind.icon(typeId), fontSize = 20.sp)
                                    Text(kind.name(typeId), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private data class RawConfig(override val typeId: String, override val config: Map<String, String>) : ItemConfig

/** 表单由目录里的字段声明生成；触发器/动作还可以在这里挂条目级约束（新建的条目要先保存再挂）。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ItemConfigDialog(
    request: ConfigRequest,
    onConfirm: (dev.niza.macrorestore.common.IdentifiedItem, ConstraintHost) -> Unit,
    onDismiss: () -> Unit,
) {
    val kind = request.kind
    val fields = kind.fields(request.typeId)
    val existing = request.existing
    var config by remember(request) { mutableStateOf(existing?.config ?: fields.associate { it.key to it.default }) }
    var enabled by remember(request) { mutableStateOf(existing?.enabled ?: true) }
    var label by remember(request) { mutableStateOf(existing?.itemLabel().orEmpty()) }
    var constraints by remember(request) { mutableStateOf(existing?.itemConstraints().orEmpty()) }
    var nestedPicker by remember(request) { mutableStateOf(false) }
    var nestedConfig by remember(request) { mutableStateOf<String?>(null) }
    var appPickerField by remember(request) { mutableStateOf<FieldSpec?>(null) }
    var macroPickerField by remember(request) { mutableStateOf<FieldSpec?>(null) }

    val error = ItemSummaries.validate(RawConfig(request.typeId, config), fields)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text((if (existing == null) "添加" else "编辑") + kind.name(request.typeId)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("启用", modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                if (kind == ItemKind.Action) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("备注（可选，只在编辑器里显示）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    )
                }
                fields.forEach { field ->
                    FieldEditor(
                        field = field,
                        value = config[field.key].orEmpty(),
                        onChange = { config = config + (field.key to it) },
                        onPickApp = { if (field.type is FieldType.Macro) macroPickerField = field else appPickerField = field },
                    )
                }
                if (kind != ItemKind.Constraint) {
                    HorizontalDividerLike()
                    Text("条目约束（都满足才执行这一项）", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                    if (constraints.isEmpty()) {
                        Text("没有约束", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            constraints.forEach { constraint ->
                                AssistChip(
                                    onClick = { constraints = constraints.filterNot { it.guid == constraint.guid } },
                                    label = {
                                        Text(
                                            "✕ " + (if (constraint.enabled) "" else "⊘") + Catalogs.constraintName(constraint.typeId),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    },
                                )
                            }
                        }
                    }
                    if (existing != null) {
                        TextButton(onClick = { nestedPicker = true }) { Text("+ 添加约束") }
                    } else {
                        Text("保存后可添加条目约束", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = error == null,
                onClick = {
                    val base = existing ?: when (kind) {
                        ItemKind.Trigger -> Trigger(typeId = request.typeId)
                        ItemKind.Action -> Action(typeId = request.typeId)
                        ItemKind.Constraint -> Constraint(typeId = request.typeId)
                    }
                    onConfirm(base.copyWith(config, enabled, constraints, label), request.host)
                },
            ) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )

    if (nestedPicker) {
        ItemPickerDialog(
            kind = ItemKind.Constraint,
            onPick = { typeId -> nestedPicker = false; nestedConfig = typeId },
            onDismiss = { nestedPicker = false },
        )
    }
    nestedConfig?.let { typeId ->
        ItemConfigDialog(
            request = ConfigRequest(ItemKind.Constraint, typeId, null, ConstraintHost.Item(kind, existing?.guid.orEmpty())),
            onConfirm = { item, _ -> constraints = constraints + (item as Constraint); nestedConfig = null },
            onDismiss = { nestedConfig = null },
        )
    }
    appPickerField?.let { field ->
        AppPickerDialog(
            onPick = { packageName -> config = config + (field.key to packageName); appPickerField = null },
            onDismiss = { appPickerField = null },
        )
    }
    macroPickerField?.let { field ->
        MacroPickerDialog(
            onPick = { id -> config = config + (field.key to id); macroPickerField = null },
            onDismiss = { macroPickerField = null },
        )
    }
}

@Composable
private fun HorizontalDividerLike() {
    androidx.compose.material3.HorizontalDivider(Modifier.padding(top = 12.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldEditor(field: FieldSpec, value: String, onChange: (String) -> Unit, onPickApp: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
    when (val type = field.type) {
        FieldType.Text -> OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(field.label) },
            supportingText = if (field.help.isNotBlank()) {
                { Text(field.help, style = MaterialTheme.typography.bodySmall) }
            } else {
                null
            },
            minLines = 1,
            maxLines = 3,
            modifier = modifier,
        )
        FieldType.Number -> OutlinedTextField(
            value = value,
            onValueChange = { onChange(it.filter { c -> c.isDigit() }) },
            label = { Text(field.label) },
            supportingText = if (field.help.isNotBlank()) {
                { Text(field.help, style = MaterialTheme.typography.bodySmall) }
            } else {
                null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = modifier,
        )
        FieldType.Toggle -> Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Text(field.label, modifier = Modifier.weight(1f))
            Switch(checked = value == "true", onCheckedChange = { onChange(if (it) "true" else "false") })
        }
        is FieldType.Choice -> Column(modifier) {
            Text(field.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                type.options.forEach { option ->
                    FilterChip(selected = value == option.id, onClick = { onChange(option.id) }, label = { Text(option.label) })
                }
            }
        }
        FieldType.App -> Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(field.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value.ifBlank { "未选择" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = onPickApp) { Text("选择应用") }
        }
        FieldType.Macro -> Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(field.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val macros = dev.niza.macrorestore.AppGraph.graph(LocalContext.current).engine.macros.value
                val picked = macros.firstOrNull { it.id == value }
                Text(picked?.name ?: value.ifBlank { "未选择（=任何宏）" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = onPickApp) { Text("选择宏") }
        }
        FieldType.Time -> OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(field.label) },
            placeholder = { Text("HH:mm") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = modifier,
        )
        FieldType.DaysOfWeek -> Column(modifier) {
            Text(field.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val selected = ScheduleCalc.parseDays(value)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..7).forEach { day ->
                    FilterChip(
                        selected = day in selected,
                        onClick = {
                            val next = if (day in selected) selected - day else selected + day
                            onChange(next.sorted().joinToString(","))
                        },
                        label = { Text(ScheduleCalc.dayNames[day - 1]) },
                    )
                }
            }
        }
    }
}

private data class AppEntry(val label: String, val packageName: String)

/** 从宏列表里选一个宏（留空表示任何宏）。 */
@Composable
fun MacroPickerDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val macros = dev.niza.macrorestore.AppGraph.graph(context).engine.macros.value
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择宏") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().clickable { onPick("") }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("任何宏", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(macros.size) { index ->
                    val macro = macros[index]
                    Row(Modifier.fillMaxWidth().clickable { onPick(macro.id) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(macro.icon, fontSize = 18.sp)
                        Text(macro.name.ifBlank { "（未命名）" }, modifier = Modifier.padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 列出有启动入口的应用，按应用名排序，可搜索。 */
@Composable
fun AppPickerDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val apps = remember {
        val manager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        runCatching {
            manager.queryIntentActivities(intent, 0)
                .map { AppEntry(it.loadLabel(manager).toString(), it.activityInfo.packageName) }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        }.getOrDefault(emptyList())
    }
    var query by remember { mutableStateOf("") }
    val visible = apps.filter { query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择应用") },
        text = {
            Column {
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("搜索") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (apps.isEmpty()) {
                    Text("没有列出任何应用（需要「读取应用列表」权限）", modifier = Modifier.padding(16.dp))
                }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(visible.size) { index ->
                        val app = visible[index]
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(app.packageName) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(androidx.compose.material.icons.Icons.Default.Apps, contentDescription = null)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
