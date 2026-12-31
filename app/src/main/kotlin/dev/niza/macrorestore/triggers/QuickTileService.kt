package dev.niza.macrorestore.triggers

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.niza.macrorestore.AppGraph

/** 快捷设置磁贴：点一下就派发 quick_tile 事件（磁贴本身不切换状态）；added/pressed 供约束读取。 */
class QuickTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        added = true
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = "MacroRestore"
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        AppGraph.graph(this).dispatch(TriggerContextInfo("quick_tile"))
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            updateTile()
        }
        pressed = true
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            qsTile?.apply {
                state = Tile.STATE_INACTIVE
                updateTile()
            }
            pressed = false
        }, 1_000)
    }

    override fun onDestroy() {
        added = false
        super.onDestroy()
    }

    companion object {
        /** 磁贴是否已添加到快捷设置（onStartListening 后为真）；是否处于按下后的一秒高亮。 */
        @Volatile
        var added: Boolean = false
            private set

        @Volatile
        var pressed: Boolean = false
            private set
    }
}