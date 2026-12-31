package dev.niza.macrorestore.common

/** 命名秒表（动作「秒表」）：进程内保存起点与累计值，{stopwatch_名字} 读成 分:秒.毫秒。 */
object Stopwatches {
    private class Watch(var startedAt: Long, var accumulated: Long, var running: Boolean)

    private val watches = HashMap<String, Watch>()

    @Synchronized
    fun start(name: String, now: Long, reset: Boolean) {
        val watch = watches.getOrPut(name) { Watch(0L, 0L, false) }
        if (reset || !watch.running) {
            watch.startedAt = now
            watch.accumulated = if (reset) 0L else watch.accumulated
            watch.running = true
        }
    }

    @Synchronized
    fun pause(name: String, now: Long) {
        val watch = watches[name] ?: return
        if (watch.running) {
            watch.accumulated += now - watch.startedAt
            watch.running = false
        }
    }

    @Synchronized
    fun reset(name: String) {
        watches.remove(name)
    }

    @Synchronized
    fun elapsedMs(name: String, now: Long): Long {
        val watch = watches[name] ?: return 0L
        return watch.accumulated + if (watch.running) now - watch.startedAt else 0L
    }

    fun format(name: String, now: Long): String {
        val total = elapsedMs(name, now)
        val minutes = total / 60_000
        val seconds = (total % 60_000) / 1000
        val millis = total % 1000
        return "%d:%02d.%03d".format(minutes, seconds, millis)
    }
}
