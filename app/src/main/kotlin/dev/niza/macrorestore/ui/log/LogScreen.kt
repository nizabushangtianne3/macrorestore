package dev.niza.macrorestore.ui.log

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.niza.macrorestore.macro.LogLevel
import dev.niza.macrorestore.ui.LocalAppViewModel
import dev.niza.macrorestore.ui.common.EmptyState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val log by viewModel.log.collectAsStateWithLifecycle()
    var hideDebug by rememberSaveable { mutableStateOf(true) }
    val visible = if (hideDebug) log.filter { it.level > LogLevel.Debug } else log

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("运行日志") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") } },
                actions = {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
                        Text("隐藏调试", style = MaterialTheme.typography.labelMedium)
                        Switch(checked = hideDebug, onCheckedChange = { hideDebug = it })
                    }
                    IconButton(onClick = { viewModel.clearLog() }) { Icon(Icons.Default.DeleteSweep, contentDescription = "清空") }
                },
            )
        },
    ) { padding ->
        if (visible.isEmpty()) {
            EmptyState(title = "暂无日志", hint = "宏被触发、动作执行成功或失败都会记在这里（最多保留最近 300 条）。", modifier = Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                items(visible, key = { it.id }) { entry ->
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier.size(10.dp).padding(top = 6.dp).background(
                                when (entry.level) {
                                    LogLevel.Debug -> MaterialTheme.colorScheme.outline
                                    LogLevel.Info -> MaterialTheme.colorScheme.primary
                                    LogLevel.Warn -> Color(0xFFE6A700)
                                    LogLevel.Error -> MaterialTheme.colorScheme.error
                                },
                                CircleShape,
                            ),
                        )
                        Box(Modifier.padding(start = 8.dp)) {
                            Column {
                                Text(
                                    "${Instant.ofEpochMilli(entry.time).atZone(ZoneId.systemDefault()).format(timeFormat)}  ${entry.macroName.ifBlank { "（未命名）" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(entry.message, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}
