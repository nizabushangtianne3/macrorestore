package dev.niza.macrorestore.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.niza.macrorestore.AppGraph
import dev.niza.macrorestore.common.SpeechState
import dev.niza.macrorestore.triggers.TriggerContextInfo
import dev.niza.macrorestore.ui.theme.MacroRestoreTheme

/**
 * 「抽屉」：半透明的快速宏面板，列出自左面启用的宏，点一下就以 drawer 方式调用。
 * 打开/关闭时派发 drawer_state 事件（「抽屉被打开/关闭」触发器与约束用）。
 */
class DrawerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = AppGraph.graph(this)
        setContent {
            MacroRestoreTheme {
                Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("MacroRestore", style = MaterialTheme.typography.titleMedium)
                        LazyColumn {
                            items(graph.engine.macros.value.filter { it.enabled }, key = { it.id }) { macro ->
                                Text(
                                    text = "${macro.icon} ${macro.name.ifBlank { "（未命名）" }}",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            graph.engine.launchMacroById(macro.id, "drawer")
                                            finish()
                                        }
                                        .padding(vertical = 12.dp),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        SpeechState.drawerOpen = true
        AppGraph.graph(this).dispatch(TriggerContextInfo("drawer_state", variables = mapOf("drawer" to "open")))
    }

    override fun onPause() {
        SpeechState.drawerOpen = false
        AppGraph.graph(this).dispatch(TriggerContextInfo("drawer_state", variables = mapOf("drawer" to "closed")))
        super.onPause()
    }
}
