package dev.fufi.voiceisland

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle

/** Only Android SystemUI renders the ongoing call and status chip. */
class VoiceLiveNotification(private val context: Context) {
    private val manager: NotificationManager = context.getSystemService(NotificationManager::class.java)

    data class PromotionDiagnostics(
        val notificationsEnabled: Boolean,
        val canPostPromoted: Boolean,
        val hasPromotableCharacteristics: Boolean?,
        val isFlagPromotedOngoing: Boolean?
    )

    fun ensureChannels() {
        val idleChannel = NotificationChannel(
            IDLE_CHANNEL_ID,
            "Bereitschaft",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        val callChannel = NotificationChannel(
            CALL_CHANNEL_ID,
            "Aktive Discord-Anrufe",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Live-Update- und Anrufbenachrichtigungen für Endcord Voice Island"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(idleChannel)
        manager.createNotificationChannel(callChannel)
    }

    fun notificationsEnabled(): Boolean = manager.areNotificationsEnabled()

    fun canPostPromoted(): Boolean =
        Build.VERSION.SDK_INT >= 36 && runCatching { manager.canPostPromotedNotifications() }.getOrDefault(false)

    fun buildIdleNotification(openSettingsIntent: PendingIntent): Notification {
        return Notification.Builder(context, IDLE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_voice)
            .setContentTitle("Voice Island bereit")
            .setContentText("Wartet auf Endcord-Anruf")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setContentIntent(openSettingsIntent)
            .build()
    }

    fun buildCallNotification(
        spec: VoiceIslandSpec.NotificationSpec,
        openAppIntent: PendingIntent,
        deleteIntent: PendingIntent,
        muteIntent: PendingIntent?,
        deafenIntent: PendingIntent?,
        leaveIntent: PendingIntent?,
    ): Notification {
        val visibility = if (spec.lockscreenPublic) {
            Notification.VISIBILITY_PUBLIC
        } else {
            Notification.VISIBILITY_SECRET
        }
        // SystemUI can animate an AnimationDrawable locally. Its first frame
        // also works as the speaking glyph on systems that render a still icon.
        val smallIcon = if (spec.speaking) R.drawable.ic_stat_voice_speaking else R.drawable.ic_stat_voice_line
        val builder = Notification.Builder(context, CALL_CHANNEL_ID)
            .setSmallIcon(smallIcon)
            .setColor(Color.rgb(45, 114, 223))
            .setContentTitle(spec.title)
            .setContentText(spec.contentText)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(visibility)
            .setContentIntent(openAppIntent)
            .setDeleteIntent(deleteIntent)
            .setShowWhen(spec.showDuration)
            .setUsesChronometer(spec.showDuration)
            .setWhen(spec.startedAt)

        if (spec.subText.isNotBlank()) {
            builder.setSubText(spec.subText)
        }

        if (spec.requestPromotion) {
            val extras = Bundle().apply {
                putBoolean(VoiceIslandSpec.EXTRA_REQUEST_PROMOTED_ONGOING, true)
                if (!spec.showDuration) putString(VoiceIslandSpec.EXTRA_SHORT_CRITICAL_TEXT, spec.shortCriticalText)
            }
            builder.addExtras(extras)
        }

        fun addSecureAction(icon: Int, label: String, intent: PendingIntent) {
            builder.addAction(Notification.Action.Builder(Icon.createWithResource(context, icon), label, intent)
                .setAuthenticationRequired(true)
                .build())
        }

        if (spec.showMute && muteIntent != null) {
            addSecureAction(if (spec.muteTargetValue) R.drawable.ic_mic_off else R.drawable.ic_mic,
                spec.muteLabel, muteIntent)
        }
        if (spec.showDeafen && deafenIntent != null) {
            addSecureAction(if (spec.deafenTargetValue) R.drawable.ic_headset_off else R.drawable.ic_headset,
                spec.deafenLabel, deafenIntent)
        }

        if (spec.useCallStyle && leaveIntent != null) {
            val person = Person.Builder()
                .setName(spec.title)
                .setImportant(true)
                .build()
            builder.style = Notification.CallStyle.forOngoingCall(person, leaveIntent)
                .setDeclineButtonColorHint(Color.rgb(207, 48, 77))
        } else {
            builder.style = Notification.BigTextStyle()
                .setBigContentTitle(spec.title)
                .bigText(spec.expandedText)
        }

        return builder.build()
    }

    fun inspectPromotion(notification: Notification?): PromotionDiagnostics {
        val enabled = notificationsEnabled()
        val canPromote = canPostPromoted()
        if (notification == null || Build.VERSION.SDK_INT < 36) {
            return PromotionDiagnostics(enabled, canPromote, null, null)
        }
        val hasChars = runCatching {
            val method = Notification::class.java.getMethod("hasPromotableCharacteristics")
            method.invoke(notification) as? Boolean
        }.getOrNull()
        val isFlagSet = runCatching {
            val flag = Notification::class.java.getField("FLAG_PROMOTED_ONGOING").getInt(null)
            (notification.flags and flag) != 0
        }.getOrNull()
        return PromotionDiagnostics(enabled, canPromote, hasChars, isFlagSet)
    }

    fun cancel(id: Int) {
        manager.cancel(id)
    }

    companion object {
        const val IDLE_CHANNEL_ID = "voice_island_idle"
        const val CALL_CHANNEL_ID = "voice_island_call"
        const val IDLE_ID = 1
        const val CALL_ID = 2

        fun readSystemProperty(key: String): String = runCatching {
            val sysProps = Class.forName("android.os.SystemProperties")
            val get = sysProps.getMethod("get", String::class.java, String::class.java)
            (get.invoke(null, key, "") as? String).orEmpty()
        }.getOrDefault("")

        fun hyperOsVersion(): String {
            val os = readSystemProperty("ro.mi.os.version.name")
            if (os.isNotBlank()) return os
            return readSystemProperty("ro.miui.ui.version.name")
        }
    }
}
