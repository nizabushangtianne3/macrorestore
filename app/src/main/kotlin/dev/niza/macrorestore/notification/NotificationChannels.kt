package dev.niza.macrorestore.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import dev.niza.macrorestore.R

object NotificationChannels {
    const val SERVICE = "service"
    const val EVENTS = "events"

    fun ensure(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannel(SERVICE, context.getString(R.string.service_channel_name), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.service_channel_description)
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(EVENTS, context.getString(R.string.event_channel_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.event_channel_description)
            },
        )
    }
}
