package dev.niza.macrorestore.triggers

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.niza.macrorestore.AppGraph

/** 通知监听：任何应用发出通知都派发 notification_posted（跳过自己、分组摘要和常驻通知）。 */
class NotificationMonitor : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val notification = sbn.notification ?: return
        if (notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY != 0) return
        if (notification.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0) return
        val extras = notification.extras
        val title = extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = (extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(android.app.Notification.EXTRA_TEXT))?.toString() ?: ""
        AppGraph.graph(this).dispatch(
            TriggerContextInfo(
                "notification_posted",
                variables = mapOf("notif_package" to sbn.packageName, "notif_title" to title, "notif_text" to text),
            ),
        )
    }
}
