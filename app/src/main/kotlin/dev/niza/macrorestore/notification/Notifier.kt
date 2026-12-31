package dev.niza.macrorestore.notification

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dev.niza.macrorestore.triggers.IntentReceiver
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.niza.macrorestore.R
import dev.niza.macrorestore.ui.MainActivity

/** 发一条「宏通知」；通知被系统关闭时返回 false。 */
object Notifier {
    fun post(context: Context, title: String, text: String, id: Int, macroId: String? = null): Boolean {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        val open = PendingIntent.getActivity(
            context, id, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, NotificationChannels.EVENTS)
            .setSmallIcon(R.drawable.ic_stat_macro)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(open)
            .apply {
                if (!macroId.isNullOrBlank()) {
                    addAction(
                        0, "运行宏",
                        PendingIntent.getBroadcast(
                            context, id * 7 + 1, IntentReceiver.invokeIntent(context, macroId, "notification"),
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        ),
                    )
                }
            }
            .build()
        return try {
            manager.notify(id, notification)
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
