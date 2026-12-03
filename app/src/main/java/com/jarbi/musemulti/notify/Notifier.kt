package com.jarbi.musemulti.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.jarbi.musemulti.R
import com.jarbi.musemulti.data.Slots

/**
 * Local notifications for "Muse finished a reply" per account.
 * Channel id is stable ("muse_reply_done") so the user can manage it in
 * system settings. Tapping a notification opens that account's session.
 */
object Notifier {
    const val CHANNEL_ID = "muse_reply_done"

    fun ensureChannel(context: Context) {
        val manager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    fun postReplyDone(context: Context, slot: Int, accountName: String, snippet: String) {
        ensureChannel(context)
        val openIntent = Slots.openIntent(context, slot)
        val pending = PendingIntent.getActivity(
            context,
            slot, // one request code per slot so intents don't overwrite
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = snippet.ifBlank {
            context.getString(R.string.reply_done_fallback)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(accountName)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            // 0.1.5 (LOW-4): reply snippets must not show on the lock
            // screen — anyone glancing at the phone could read chat.
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        val manager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Notification id = slot, so a new reply replaces the old one.
        manager.notify(slot, notification)
    }

    fun cancelForSlot(context: Context, slot: Int) {
        val manager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(slot)
    }
}
