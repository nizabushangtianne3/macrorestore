package dev.niza.macrorestore.triggers

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.niza.macrorestore.AppGraph
import dev.niza.macrorestore.data.MacroJson.json
import kotlinx.serialization.Serializable

/** 一个可配置磁贴：文字、点击时运行的宏、按下后是否收起快捷设置（对齐原版 QuickSettingButton 的 label / collapseOnPress）。 */
@Serializable
data class QuickTileConfig(
    val label: String = "",
    val macroId: String = "",
    val collapseOnPress: Boolean = true,
)

/**
 * 快捷设置磁贴（对齐原版 QuickSettingsData / MacroDroidTileService1~3 + MacroDroidOnOffTileService）：
 * 3 个可配置磁贴 + 1 个「引擎开关」磁贴。每个磁贴有 on / off / inactive 三态，由「设置快捷设置磁贴状态」动作改、
 * 「快捷图块状态」约束读，持久化在 shared_prefs 里（重启后磁贴状态不变）。`sysui_qs_tiles` 系统设置对 targetSdk≥34 不可读，
 * 所以「磁贴是否已添加」没法可靠判定（2027-01-01 模拟器实测 `cmd statusbar add-tile` 也不回调 onTileAdded）——原版没有这个概念，不做。
 */
object QuickTiles {
    const val COUNT = 3
    const val STATE_ON = "on"
    const val STATE_OFF = "off"
    const val STATE_INACTIVE = "inactive"
    private const val PREFS = "quick_tiles"
    private const val PRESSED_WINDOW_MS = 1_000L

    @Volatile
    private var pressedAtNanos = 0L

    /** 任一磁贴在 1 秒内被点过（「快捷图块刚被点击」约束用）。 */
    val pressed: Boolean get() = pressedAtNanos != 0L && System.nanoTime() - pressedAtNanos < PRESSED_WINDOW_MS * 1_000_000

    fun notePressed() { pressedAtNanos = System.nanoTime() }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun config(context: Context, index: Int): QuickTileConfig =
        runCatching { json.decodeFromString<QuickTileConfig>(prefs(context).getString("tile${index}_config", null) ?: return QuickTileConfig()) }.getOrDefault(QuickTileConfig())

    fun saveConfig(context: Context, index: Int, config: QuickTileConfig) {
        prefs(context).edit().putString("tile${index}_config", json.encodeToString(QuickTileConfig.serializer(), config)).apply()
        requestUpdate(context, index)
    }

    fun label(context: Context, index: Int): String = config(context, index).label.ifBlank { "MacroRestore $index" }

    fun state(context: Context, index: Int): String = prefs(context).getString("tile${index}_state", STATE_OFF) ?: STATE_OFF

    /** 写入磁贴状态；返回是否有变化，并让系统刷新磁贴。 */
    fun setState(context: Context, index: Int, state: String): Boolean {
        if (state !in listOf(STATE_ON, STATE_OFF, STATE_INACTIVE) || index !in 1..COUNT) return false
        val changed = prefs(context).getString("tile${index}_state", STATE_OFF) != state
        prefs(context).edit().putString("tile${index}_state", state).apply()
        requestUpdate(context, index)
        return changed
    }

    fun componentName(context: Context, index: Int): ComponentName = ComponentName(
        context,
        when (index) {
            1 -> QuickTileService1::class.java
            2 -> QuickTileService2::class.java
            else -> QuickTileService3::class.java
        },
    )

    /** 让系统重新调用 onStartListening（磁贴文字/状态变了要刷）。 */
    fun requestUpdate(context: Context, index: Int) {
        runCatching { TileService.requestListeningState(context, componentName(context, index)) }
    }

    fun tileStateOf(state: String): Int = when (state) {
        STATE_ON -> Tile.STATE_ACTIVE
        STATE_INACTIVE -> Tile.STATE_UNAVAILABLE
        else -> Tile.STATE_INACTIVE
    }
}

/** 三个可配置磁贴共用的实现：显示配置的文字与三态，点击时派发 quick_tile 事件并运行绑定的宏。 */
abstract class QuickTileServiceBase(private val index: Int) : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        render()
    }

    override fun onClick() {
        val config = QuickTiles.config(this, index)
        val graph = AppGraph.graph(this)
        QuickTiles.notePressed()
        graph.dispatch(TriggerContextInfo("quick_tile", variables = mapOf("tile" to index.toString(), "tile_label" to QuickTiles.label(this, index))))
        if (config.macroId.isNotBlank()) graph.engine.launchMacroById(config.macroId, "quick_tile")
        render()
        if (config.collapseOnPress) collapse()
    }

    private fun render() {
        qsTile?.apply {
            label = QuickTiles.label(this@QuickTileServiceBase, index)
            state = QuickTiles.tileStateOf(QuickTiles.state(this@QuickTileServiceBase, index))
            updateTile()
        }
    }
}

class QuickTileService1 : QuickTileServiceBase(1)
class QuickTileService2 : QuickTileServiceBase(2)
class QuickTileService3 : QuickTileServiceBase(3)

/** 「引擎开关」磁贴（原版 MacroDroidOnOffTileService）：亮 = 引擎启用，点一下暂停/恢复。 */
class EngineTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        render()
    }

    override fun onClick() {
        val graph = AppGraph.graph(this)
        graph.engine.setPaused(!graph.engine.paused)
        render()
    }

    private fun render() {
        qsTile?.apply {
            label = getString(dev.niza.macrorestore.R.string.app_name)
            state = if (AppGraph.graph(this@EngineTileService).engine.paused) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            updateTile()
        }
    }
}

private fun TileService.collapse() {
    run {
        // 公开接口只有 startActivityAndCollapse：启动一个立刻 finish 的透明 Activity 作为收起通知栏的跳板
        runCatching { startActivityAndCollapse(Intent(this, TileCollapseActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
