package dev.niza.macrorestore.ui.macros

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.common.Catalogs
import dev.niza.macrorestore.ui.LocalAppViewModel
import dev.niza.macrorestore.ui.common.ChipRow
import dev.niza.macrorestore.ui.common.ConfirmDialog
import dev.niza.macrorestore.ui.common.EmptyState
import dev.niza.macrorestore.ui.permissions.PermissionsCard
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MacroListScreen(onOpenMacro: (String) -> Unit, onOpenLog: () -> Unit, onOpenTiles: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val macros by viewModel.macros.collectAsStateWithLifecycle()
    val running by viewModel.running.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<Macro?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val result = runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(viewModel.export().toByteArray()) } }
            scope.launch { snackbar.showSnackbar(if (result.isSuccess) "已导出 ${macros.size} 个宏" else "导出失败：${result.exceptionOrNull()?.message}") }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val count = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }
                .getOrNull()?.let { viewModel.import(it) } ?: 0
            scope.launch { snackbar.showSnackbar(if (count > 0) "导入了 $count 个宏（同 ID 覆盖）" else "导入失败：不是 MacroRestore 导出的 JSON") }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("宏") },
                actions = {
                    IconButton(onClick = onOpenLog) { Icon(Icons.Default.History, contentDescription = "运行日志") }
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "更多") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("快捷设置磁贴") }, onClick = { menuOpen = false; onOpenTiles() })
                        DropdownMenuItem(text = { Text("导入 JSON") }, onClick = { menuOpen = false; importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) })
                        DropdownMenuItem(text = { Text("导出 JSON") }, onClick = {
                            menuOpen = false
                            exportLauncher.launch("macrorestore-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))}.json")
                        })
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onOpenMacro("new") },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("新建宏") },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PermissionsCard()
            if (macros.isEmpty()) {
                EmptyState(
                    title = "还没有宏",
                    hint = "点右下角「新建宏」，给宏加触发器（什么时候）和动作（做什么），再配约束（满足什么条件才执行）。",
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(macros, key = { it.id }) { macro ->
                        MacroCard(
                            macro = macro,
                            isRunning = macro.id in running,
                            onOpen = { onOpenMacro(macro.id) },
                            onToggle = { viewModel.toggleEnabled(macro) },
                            onRun = { viewModel.runNow(macro.id) },
                            onDelete = { pendingDelete = macro },
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { macro ->
        ConfirmDialog(
            title = "删除宏",
            text = "删除「${macro.name}」？此操作不可撤销。",
            confirmLabel = "删除",
            onConfirm = { viewModel.delete(macro.id); pendingDelete = null },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun MacroCard(
    macro: Macro,
    isRunning: Boolean,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onRun: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(macro.icon, fontSize = 28.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        macro.name.ifBlank { "（未命名）" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (macro.category.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text(macro.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                val triggers = macro.triggers.filter { it.enabled }.map { Catalogs.triggerName(it.typeId) }
                val actions = macro.actions.filter { it.enabled && it.typeId !in setOf("else", "end_if", "repeat_end") }
                    .map { Catalogs.actionName(it.typeId) }
                ChipRow(listOf("触发: " + (triggers.joinToString(" / ").ifEmpty { "无" }), "动作: " + (actions.joinToString(" / ").ifEmpty { "无" })))
                if (isRunning) Text("正在运行…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Switch(checked = macro.enabled, onCheckedChange = { onToggle() })
                Row {
                    IconButton(onClick = onRun) { Icon(Icons.Default.PlayArrow, contentDescription = "立即运行") }
                    IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "删除") }
                }
            }
        }
    }
}
