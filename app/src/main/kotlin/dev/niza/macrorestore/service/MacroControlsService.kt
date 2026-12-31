package dev.niza.macrorestore.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.controls.Control
import android.service.controls.ControlsProviderService
import android.service.controls.actions.ControlAction
import androidx.annotation.RequiresApi
import dev.niza.macrorestore.AppGraph
import dev.niza.macrorestore.triggers.IntentReceiver
import java.util.concurrent.Flow
import java.util.function.Consumer

/**
 * 长按电源键的「设备控制」面板（Android 11+）：每个启用的宏一个按钮，点一下就以 power_menu 方式调用。
 * 系统 API 用的是 java.util.concurrent.Flow.Publisher：这里给一个「逐个发出再完成」的最小实现。
 */
@RequiresApi(Build.VERSION_CODES.R)
class MacroControlsService : ControlsProviderService() {
    private fun controls(): List<Control> = AppGraph.graph(this).engine.macros.value.filter { it.enabled }.map { macro ->
        val intent = IntentReceiver.invokeIntent(this, macro.id, "power_menu").setClass(this, IntentReceiver::class.java)
        Control.StatelessBuilder("macro_${macro.id}", PendingIntent.getBroadcast(this, macro.id.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .setTitle("${macro.icon} ${macro.name.ifBlank { "宏" }}")
            .setSubtitle("MacroRestore")
            .setStructure("MacroRestore")
            .build()
    }

    override fun createPublisherForAllAvailable(): Flow.Publisher<Control> = publisher(controls())

    override fun createPublisherFor(controlIds: MutableList<String>): Flow.Publisher<Control> = publisher(controls().filter { it.controlId in controlIds })

    override fun performControlAction(controlId: String, action: ControlAction, consumer: Consumer<Int>) {
        val started = AppGraph.graph(this).engine.launchMacroById(controlId.removePrefix("macro_"), "power_menu")
        consumer.accept(if (started) 0 else 1)
    }

    private fun publisher(list: List<Control>): Flow.Publisher<Control> = Flow.Publisher { subscriber ->
        subscriber.onSubscribe(object : Flow.Subscription {
            override fun request(n: Long) = Unit
            override fun cancel() = Unit
        })
        list.forEach { runCatching { subscriber.onNext(it) } }
        runCatching { subscriber.onComplete() }
    }
}
