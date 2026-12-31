package dev.niza.macrorestore.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import dev.niza.macrorestore.AppGraph
import dev.niza.macrorestore.R
import dev.niza.macrorestore.triggers.IntentReceiver
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 桌面小部件：一个按钮显示宏名，点一下以 widget 方式调用；「刷新小部件」动作与宏运行后都会重画。
 * 每个小部件绑定的宏 id 存在 prefs（app_settings: widget_<id>）。
 */
class MacroWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context, it)) }
    }

    companion object {
        fun macroIdFor(context: Context, widgetId: Int): String? =
            context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).getString("widget_$widgetId", null)

        fun bind(context: Context, widgetId: Int, macroId: String) {
            context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).edit().putString("widget_$widgetId", macroId).apply()
            AppWidgetManager.getInstance(context).updateAppWidget(widgetId, build(context, widgetId))
        }

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            manager.getAppWidgetIds(android.content.ComponentName(context, MacroWidgetProvider::class.java)).forEach { manager.updateAppWidget(it, build(context, it)) }
        }

        private fun build(context: Context, widgetId: Int): RemoteViews {
            val macroId = macroIdFor(context, widgetId)
            val macro = macroId?.let { id -> AppGraph.graph(context).engine.macros.value.firstOrNull { it.id == id } }
            val views = RemoteViews(context.packageName, R.layout.widget_macro)
            views.setTextViewText(R.id.widget_macro_name, macro?.let { "${it.icon} ${it.name.ifBlank { "宏" }}" } ?: "点此选择宏")
            val last = macroId?.let { AppGraph.graph(context).engine.lastRunTime(it) }
            views.setTextViewText(R.id.widget_macro_last, last?.let { "上次 " + SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(it)) } ?: "还没运行过")
            val intent = if (macro != null) {
                IntentReceiver.invokeIntent(context, macro.id, "widget").setClass(context, IntentReceiver::class.java)
            } else {
                Intent(context, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            }
            val pending = if (macro != null) {
                PendingIntent.getBroadcast(context, widgetId, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            } else {
                PendingIntent.getActivity(context, widgetId, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            }
            views.setOnClickPendingIntent(R.id.widget_macro_root, pending)
            return views
        }
    }
}

/** 小部件配置：列出全部宏，选一个绑定到这个小部件。 */
class WidgetConfigActivity : android.app.Activity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId: Int = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(android.app.Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        val macros = AppGraph.graph(this).engine.macros.value
        val labels = macros.map { "${it.icon} ${it.name.ifBlank { "（未命名）" }}" }.toTypedArray()
        android.app.AlertDialog.Builder(this)
            .setTitle("选择小部件要运行的宏")
            .setItems(labels) { _, which ->
                MacroWidgetProvider.bind(this, widgetId, macros[which].id)
                setResult(android.app.Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                finish()
            }
            .setOnCancelListener { finish() }
            .show()
    }
}
