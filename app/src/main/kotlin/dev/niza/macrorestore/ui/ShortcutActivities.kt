package dev.niza.macrorestore.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import dev.niza.macrorestore.R
import dev.niza.macrorestore.macro.Macro
import dev.niza.macrorestore.triggers.TriggerContextInfo
import dev.niza.macrorestore.ui.theme.MacroRestoreTheme

/**
 * 启动器的「创建快捷方式」选择器（ACTION_CREATE_SHORTCUT，MacroDroid「快捷方式」触发器的机制）：
 * 列出启用的宏，选一个就把「点击 = 运行该宏」的快捷方式交还给启动器。
 */
class ShortcutPickerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action != Intent.ACTION_CREATE_SHORTCUT) {
            finish()
            return
        }
        val macros = AppGraph.graph(this).engine.macros.value.filter { it.enabled }
        if (macros.isEmpty()) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }
        setContent {
            MacroRestoreTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.padding(16.dp)) {
                        Text("选择要创建快捷方式的宏", style = MaterialTheme.typography.titleMedium)
                        LazyColumn {
                            items(macros) { macro ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { pick(macro) }
                                        .padding(vertical = 14.dp),
                                ) {
                                    Text("${macro.icon}  ${macro.name.ifBlank { "（未命名宏）" }}", style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun pick(macro: Macro) {
        val run = Intent(this, ShortcutRunActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(ShortcutRunActivity.EXTRA_MACRO_ID, macro.id)
        val result = Intent()
            .putExtra("android.intent.extra.shortcut.INTENT", run)
            .putExtra("android.intent.extra.shortcut.NAME", macro.name.ifBlank { "宏" })
            .putExtra("android.intent.extra.shortcut.ICON_RESOURCE", Intent.ShortcutIconResource.fromContext(this, R.mipmap.ic_launcher))
        setResult(RESULT_OK, result)
        finish()
    }
}

/**
 * 桌面快捷方式被点击：宏里有「桌面快捷方式被点击」触发器就派发 shortcut_pressed（shortcut=宏 id），
 * 否则直接以 shortcut 方式运行它；接着关闭自己。没有宏 id（旧的长按图标入口）就打开主界面。
 */
class ShortcutRunActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.getStringExtra(EXTRA_MACRO_ID).orEmpty()
        val graph = AppGraph.graph(this)
        if (id.isEmpty()) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
            return
        }
        val macros = graph.engine.macros.value
        val listeners = macros.filter { macro ->
            macro.enabled && macro.triggers.any { it.enabled && it.typeId == "shortcut_pressed" && (it.config["shortcut"].isNullOrBlank() || it.config["shortcut"] == id) }
        }
        graph.dispatch(TriggerContextInfo("shortcut_pressed", variables = mapOf("shortcut" to id, "shortcut_name" to macros.firstOrNull { it.id == id }?.name.orEmpty())))
        if (listeners.none { it.id == id }) graph.engine.launchMacroById(id, "shortcut")
        finish()
    }

    companion object {
        const val EXTRA_MACRO_ID = "macro_id"
    }
}
