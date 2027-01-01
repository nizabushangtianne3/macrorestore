package dev.niza.macrorestore.ui.tiles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.niza.macrorestore.triggers.QuickTileConfig
import dev.niza.macrorestore.triggers.QuickTiles
import dev.niza.macrorestore.ui.LocalAppViewModel

/** 「快捷设置磁贴」页：3 个磁贴的文字、点击运行的宏、按下后是否收起快捷设置（对齐原版 QuickSettingsActivity）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickTilesScreen(onBack: () -> Unit) {
    val viewModel = LocalAppViewModel.current
    val macros by viewModel.macros.collectAsStateWithLifecycle()
    val macroNames = macros.map { it.id to it.name.ifBlank { "（未命名）" } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("快捷设置磁贴") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") } },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "把磁贴拖进系统的快捷设置后：点一下会触发「快捷设置磁贴」触发器（变量 {tile}、{tile_label}），并运行这里绑定的宏。" +
                        "磁贴的开/关/未激活三态由「设置快捷设置磁贴状态」动作改、「快捷图块状态」约束读，重启后保持。「引擎开关」磁贴点一下暂停/恢复引擎。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            items((1..QuickTiles.COUNT).toList(), key = { it }) { index -> TileCard(index, macroNames) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TileCard(index: Int, macroNames: List<Pair<String, String>>) {
    val context = LocalContext.current
    var config by remember(index) { mutableStateOf(QuickTiles.config(context, index)) }
    var menuOpen by remember { mutableStateOf(false) }
    fun save(updated: QuickTileConfig) {
        config = updated
        QuickTiles.saveConfig(context, index, updated)
    }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("磁贴 $index", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = config.label,
                onValueChange = { save(config.copy(label = it)) },
                label = { Text("磁贴文字") },
                placeholder = { Text("MacroRestore $index") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            val macroName = macroNames.firstOrNull { it.first == config.macroId }?.second ?: "（不运行宏）"
            Box {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { menuOpen = true }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("点击时运行", style = MaterialTheme.typography.labelMedium)
                        Text(macroName, style = MaterialTheme.typography.bodyLarge)
                    }
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("（不运行宏）") }, onClick = { menuOpen = false; save(config.copy(macroId = "")) })
                    macroNames.forEach { (id, name) ->
                        DropdownMenuItem(text = { Text(name) }, onClick = { menuOpen = false; save(config.copy(macroId = id)) })
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("按下后收起快捷设置", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = config.collapseOnPress, onCheckedChange = { save(config.copy(collapseOnPress = it)) })
            }
        }
    }
}
