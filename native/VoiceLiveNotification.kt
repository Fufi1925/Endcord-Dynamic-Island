package dev.fufi.voiceisland

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build

/**
 * Integration component, not a standalone Endcord plugin.
 * Host must supply real call state and authenticated, explicit action intents.
 */
class VoiceLiveNotification(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val channel = "voice_island"
    private val id = 0x564f49

    fun show(muted: Boolean, startedAt: Long, muteAction: PendingIntent,
             leaveAction: PendingIntent, openAction: PendingIntent) {
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(NotificationChannel(
            channel, "Voice Island", NotificationManager.IMPORTANCE_LOW
        ))
        val builder = Notification.Builder(context, channel)
            .setSmallIcon(android.R.drawable.stat_sys_phone_call)
            .setContentTitle("Discord Voice")
            .setContentText(if (muted) "Microphone muted" else "Microphone active")
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setWhen(startedAt)
            .setUsesChronometer(true)
            .setContentIntent(openAction)
            .addAction(Notification.Action.Builder(null,
                if (muted) "Unmute" else "Mute", muteAction)
                .setAuthenticationRequired(true).build())
            .addAction(Notification.Action.Builder(null, "Leave", leaveAction)
                .setAuthenticationRequired(true).build())
        if (Build.VERSION.SDK_INT >= 36) {
            builder.setRequestPromotedOngoing(true)
        }
        manager.notify(id, builder.build())
    }

    fun hide() { manager.cancel(id) }
}
