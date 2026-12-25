package dev.fufi.voiceisland

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.os.Build
import android.os.Bundle

/**
 * Überarbeitete und in die Begleit-App integrierte Version des ursprünglichen
 * `native/VoiceLiveNotification.kt`.
 *
 * Wichtige Korrekturen gegenüber dem ersten Entwurf:
 * - Kanal `voice_island_call` nutzt `IMPORTANCE_DEFAULT` (lautlos, ohne Vibration), da
 *   `IMPORTANCE_MIN`/`LOW` die Promotion zu Android Live Updates verhindern kann.
 * - Nutzt offiziell `android.requestPromotedOngoing` + `android.shortCriticalText` (SDK 36+/37)
 *   und verzichtet auf `setColorized(true)`, `RemoteViews` und `setGroupSummary(true)`.
 * - Verwendet `Notification.CallStyle.forOngoingCall` (mit Auflegen-Taste), andernfalls
 *   `Notification.BigTextStyle` (beides förderfähige Live-Update-Vorlagen).
 * - Prüft `canPostPromotedNotifications()`, `hasPromotableCharacteristics()` und
 *   `FLAG_PROMOTED_ONGOING` sauber über API/Reflection.
 */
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
        ensureChannels()
        return Notification.Builder(context, IDLE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_phone_call)
            .setContentTitle("Voice Island wartet auf einen Anruf")
            .setContentText("Verbunden mit lokalem Dienst (127.0.0.1:${Protocol.DEFAULT_PORT})")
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
        experimentalHyperOsFocus: Boolean
    ): Notification {
        ensureChannels()
        val visibility = if (spec.lockscreenPublic) {
            Notification.VISIBILITY_PUBLIC
        } else {
            Notification.VISIBILITY_SECRET
        }
        val builder = Notification.Builder(context, CALL_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_phone_call)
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

        if (spec.requestPromotion) {
            val extras = Bundle().apply {
                putBoolean(VoiceIslandSpec.EXTRA_REQUEST_PROMOTED_ONGOING, true)
                putString(VoiceIslandSpec.EXTRA_SHORT_CRITICAL_TEXT, spec.shortCriticalText)
            }
            builder.addExtras(extras)
        }

        if (experimentalHyperOsFocus && isHyperOsDevice()) {
            val focusJson = VoiceIslandSpec.buildHyperOsFocusParamJson(
                title = spec.title,
                contentText = spec.contentText,
                shortText = spec.shortCriticalText
            )
            builder.addExtras(Bundle(2).apply {
                putString(VoiceIslandSpec.EXTRA_MIUI_FOCUS_PARAM, focusJson)
                putString(VoiceIslandSpec.EXTRA_MIUI_FOCUS_TICKER, spec.shortCriticalText)
            })
        }

        fun addSecureAction(label: String, intent: PendingIntent) {
            val actionBuilder = Notification.Action.Builder(null, label, intent)
            if (Build.VERSION.SDK_INT >= 31) actionBuilder.setAuthenticationRequired(true)
            builder.addAction(actionBuilder.build())
        }

        if (spec.showMute && muteIntent != null) {
            addSecureAction(spec.muteLabel, muteIntent)
        }
        if (spec.showDeafen && deafenIntent != null) {
            addSecureAction(spec.deafenLabel, deafenIntent)
        }

        if (spec.useCallStyle && leaveIntent != null) {
            val person = Person.Builder()
                .setName(spec.title)
                .setImportant(true)
                .build()
            builder.style = Notification.CallStyle.forOngoingCall(person, leaveIntent)
        } else {
            builder.style = Notification.BigTextStyle().bigText(spec.contentText)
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

        fun isHyperOsDevice(): Boolean {
            if (!VoiceIslandSpec.isXiaomiBrand(Build.MANUFACTURER, Build.BRAND)) return false
            return VoiceIslandSpec.isHyperOsVersion(
                readSystemProperty("ro.mi.os.version.name"),
                readSystemProperty("ro.miui.ui.version.name")
            )
        }
    }
}
