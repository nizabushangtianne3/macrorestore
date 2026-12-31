package dev.niza.macrorestore.triggers

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.niza.macrorestore.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 通知监听：任何应用发出通知都派发 notification_posted（跳过自己、分组摘要和常驻通知）。 */
class NotificationMonitor : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        updateTrack()
    }


    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        updateTrack(sbn.notification)
        val notification = sbn.notification ?: return
        if (notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY != 0) return
        if (notification.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0) return
        val extras = notification.extras
        val title = extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = (extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(android.app.Notification.EXTRA_TEXT))?.toString() ?: ""
        // 系统截图通知：稍等再截一张当前屏幕做 OCR，给「截图内容」触发器用
        if (sbn.packageName == "com.android.systemui" && (title + text).let { it.contains("截图") || it.contains("Screenshot", ignoreCase = true) }) {
            scope.launch {
                delay(800)
                val screenText = AccessibilityMonitor.instance?.captureScreen()?.let { bitmap -> dev.niza.macrorestore.action.Ocr.extract(bitmap).also { bitmap.recycle() } } ?: ""
                AppGraph.graph(this@NotificationMonitor).dispatch(
                    TriggerContextInfo("screenshot_taken", variables = mapOf("screenshot_title" to title, "screenshot_text" to screenText.orEmpty())),
                )
            }
        }
        AppGraph.graph(this).dispatch(
            TriggerContextInfo(
                "notification_posted",
                variables = mapOf("notif_package" to sbn.packageName, "notif_title" to title, "notif_text" to text),
            ),
        )
    }

    /** 当前通知快照（不含自己），[packageFilter] 非空时只看该应用。 */
    fun snapshot(packageFilter: String?): List<Snapshot> =
        runCatching { activeNotifications }.getOrDefault(emptyArray())
            .filter { it.packageName != packageName && (packageFilter.isNullOrEmpty() || it.packageName == packageFilter) }
            .map { sbn ->
                val extras = sbn.notification?.extras
                Snapshot(
                    key = sbn.key,
                    packageName = sbn.packageName,
                    title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
                    text = (extras?.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras?.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty(),
                    actions = sbn.notification?.actions?.map { action -> action.title?.toString().orEmpty() }.orEmpty(),
                    notification = sbn.notification,
                    postedAt = sbn.postTime,
                )
            }

    fun clear(packageFilter: String?): Int {
        val targets = snapshot(packageFilter)
        clearedSnapshot = targets
        if (packageFilter.isNullOrEmpty()) cancelAllNotifications() else targets.forEach { cancelNotification(it.key) }
        return targets.size
    }

    /** 「清除通知」时记下的快照，供「恢复通知」按原样重发（图标可能因资源归属显示为默认图标）。 */
    @Volatile
    var clearedSnapshot: List<Snapshot> = emptyList()
        private set

    /** 把快照里的通知按原样重发到本应用名下；返回成功的条数。 */
    fun restore(): Int {
        val manager = androidx.core.app.NotificationManagerCompat.from(this)
        var restored = 0
        clearedSnapshot.forEachIndexed { index, snapshot ->
            val notification = snapshot.notification ?: return@forEachIndexed
            runCatching { manager.notify(50_000 + index, notification) }.onSuccess { restored++ }
        }
        return restored
    }

    /** 媒体类通知里带 MediaSession 令牌：读出「标题 - 艺术家」作为当前曲目。 */
    fun updateTrack(notification: Notification? = null) {
        runCatching {
            val candidates = if (notification != null) listOf(notification) else activeNotifications.mapNotNull { it.notification }
            for (candidate in candidates) {
                val extras = candidate.extras ?: continue
                @Suppress("DEPRECATION")
                val token = extras.getParcelable<android.media.session.MediaSession.Token>("android.mediaSession") ?: continue
                val metadata = android.media.session.MediaController(this, token).metadata ?: continue
                val title = metadata.getString(android.media.MediaMetadata.METADATA_KEY_TITLE).orEmpty()
                val artist = metadata.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
                if (title.isNotBlank()) {
                    currentTrack = if (artist.isBlank()) title else "$title - $artist"
                    return
                }
            }
        }
    }

    /** 按「包名或标题包含」找通知；match 为空取最新一条。 */
    fun find(match: String): Snapshot? {
        val all = snapshot(null).sortedByDescending { it.postedAt }
        if (match.isBlank()) return all.firstOrNull()
        return all.firstOrNull { it.packageName.contains(match, ignoreCase = true) || it.title.contains(match, ignoreCase = true) }
    }

    class Snapshot(
        val key: String,
        val packageName: String,
        val title: String,
        val text: String,
        val actions: List<String>,
        val notification: Notification?,
        val postedAt: Long,
    )

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        @Volatile
        var instance: NotificationMonitor? = null
            private set

        @Volatile
        var currentTrack: String? = null
            private set
    }
}
