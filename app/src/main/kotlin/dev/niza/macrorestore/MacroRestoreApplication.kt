package dev.niza.macrorestore

import android.app.Application
import android.content.Context

class MacroRestoreApplication : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        graph.start()
    }

    companion object {
        fun graph(context: Context): AppGraph = (context.applicationContext as MacroRestoreApplication).graph
    }
}
