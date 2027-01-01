package dev.niza.macrorestore.triggers

import android.app.Activity
import android.os.Bundle

/** API 34 以前收起快捷设置的跳板：startActivityAndCollapse 会收起通知栏并启动它，它立刻结束，不留界面。 */
class TileCollapseActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        finish()
    }
}
