package dev.fufi.voiceisland

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Icon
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
            .setSmallIcon(R.drawable.ic_stat_voice)
            .setContentTitle("Voice Island bereit")
            .setContentText("Wartet auf Endcord-Anruf")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setContentIntent(openSettingsIntent)
            .build()
    }

    /**
     * Rendert die echte Apple-Style 6-Pillen-Wellenform als farbiges Bitmap:
     * - Niemand spricht: 6 ganz feine, ruhige WEISSE Mini-Pillen (#FFFFFF)
     * - Jemand spricht: 6 grüne (#34C759) Pillen exakt nach `waveLevels`
     * - Full-Mute: sanftes Rot (#FF6B7A)
     * - Stumm (Ruhe): dezentes Grau (#9CA3AF)
     */
    private fun drawWaveformBitmap(
        speaking: Boolean,
        muted: Boolean,
        fullMuted: Boolean,
        waveLevels: List<Float>,
        maskOnly: Boolean = false
    ): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val isActiveWave = speaking && !fullMuted
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when {
                fullMuted -> Color.parseColor("#2A1519")
                isActiveWave -> Color.parseColor("#0B2214")
                else -> Color.parseColor("#181C24")
            }
        }
        if (!maskOnly) canvas.drawCircle(size / 2f, size / 2f, size / 2f, bgPaint)

        val barColor = when {
            fullMuted -> Color.parseColor("#FF6B7A")
            isActiveWave -> Color.parseColor("#34C759")
            muted -> Color.parseColor("#9CA3AF")
            else -> Color.parseColor("#FFFFFF")
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (maskOnly) Color.WHITE else barColor
            strokeWidth = 6.5f
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }

        val midY = size / 2f
        val xs = floatArrayOf(17f, 29.4f, 41.8f, 54.2f, 66.6f, 79f)
        val maxHalf = 28f
        for (i in xs.indices) {
            val halfHeight = if (isActiveWave) {
                val lvl = waveLevels.getOrNull(i)?.coerceIn(0f, 1f) ?: 0.2f
                (3.5f + maxHalf * lvl).coerceAtMost(maxHalf)
            } else {
                // Apple-Style Ruhe: 6 feine gleichmäßige Punkte / Mini-Pillen
                2.6f
            }
            canvas.drawLine(xs[i], midY - halfHeight, xs[i], midY + halfHeight, paint)
        }
        return bmp
    }

    private fun participantIcon(members: List<VoiceIslandSpec.CallMember>, memberCount: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val count = minOf(members.size, 8)
        val slots = count + if (memberCount > count) 1 else 0
        val columns = if (slots > 4) 3 else minOf(slots, 2)
        val rows = (slots + columns - 1) / columns
        val step = 168f / columns
        val radius = step * .43f
        repeat(slots) { index ->
            val row = index / columns
            val rowSize = minOf(columns, slots - row * columns)
            val x = 96f + (index % columns - (rowSize - 1) / 2f) * step
            val y = 96f + (row - (rows - 1) / 2f) * step
            if (index == count) {
                paint.color = Color.WHITE
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = radius * .72f
                canvas.drawText("+${memberCount - count}", x, y + radius * .25f, paint)
                return@repeat
            }
            val member = members[index]
            paint.color = when {
                member.soundboard -> Color.rgb(66, 155, 255)
                member.speaking -> Color.rgb(52, 220, 130)
                else -> Color.DKGRAY
            }
            canvas.drawCircle(x, y, radius + 3f, paint)
            val avatar = AvatarLoader.cached(member.avatarUrl)
            canvas.save()
            canvas.clipPath(android.graphics.Path().apply {
                addCircle(x, y, radius, android.graphics.Path.Direction.CW)
            })
            if (avatar != null) {
                canvas.drawBitmap(avatar, null, android.graphics.RectF(x-radius, y-radius, x+radius, y+radius), paint)
            } else {
                paint.color = Color.WHITE
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = radius
                canvas.drawText(member.name.take(1), x, y + radius * .35f, paint)
            }
            canvas.restore()
            if (member.deafened || member.muted) {
                val cx = x + radius * .55f
                val cy = y + radius * .55f
                paint.color = if (member.deafened) Color.rgb(190, 36, 55) else Color.BLACK
                canvas.drawCircle(cx, cy, radius * .48f, paint)
                val icon = if (member.deafened) R.drawable.ic_headset_off else R.drawable.ic_mic_off
                context.getDrawable(icon)?.mutate()?.apply {
                    setTint(Color.WHITE)
                    val half = radius * .37f
                    setBounds((cx-half).toInt(), (cy-half).toInt(), (cx+half).toInt(), (cy+half).toInt())
                    draw(canvas)
                }
            }
        }
        return bitmap
    }

    fun buildCallNotification(
        spec: VoiceIslandSpec.NotificationSpec,
        openAppIntent: PendingIntent,
        deleteIntent: PendingIntent,
        muteIntent: PendingIntent?,
        deafenIntent: PendingIntent?,
        leaveIntent: PendingIntent?,
        experimentalHyperOsFocus: Boolean,
        members: List<VoiceIslandSpec.CallMember> = emptyList(),
        memberCount: Int = members.size,
        waveLevels: List<Float> = emptyList()
    ): Notification {
        ensureChannels()
        val visibility = if (spec.lockscreenPublic) {
            Notification.VISIBILITY_PUBLIC
        } else {
            Notification.VISIBILITY_SECRET
        }
        val accentColor = when {
            spec.fullMuted -> Color.parseColor("#FF6B7A")
            spec.speaking -> Color.parseColor("#34C759")
            spec.muted -> Color.parseColor("#9CA3AF")
            else -> Color.parseColor("#FFFFFF")
        }
        val smallIcon = Icon.createWithBitmap(drawWaveformBitmap(
            spec.speaking, spec.muted, spec.fullMuted, waveLevels, maskOnly = true
        ))
        val waveformIcon = Icon.createWithBitmap(
            if (members.isEmpty()) drawWaveformBitmap(spec.speaking, spec.muted, spec.fullMuted, waveLevels)
            else participantIcon(members, memberCount)
        )

        val builder = Notification.Builder(context, CALL_CHANNEL_ID)
            .setSmallIcon(smallIcon)
            .setLargeIcon(waveformIcon)
            .setColor(accentColor)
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
                .setIcon(waveformIcon)
                .setImportant(true)
                .build()
            builder.style = Notification.CallStyle.forOngoingCall(person, leaveIntent)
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

        fun isHyperOsDevice(): Boolean {
            if (!VoiceIslandSpec.isXiaomiBrand(Build.MANUFACTURER, Build.BRAND)) return false
            return VoiceIslandSpec.isHyperOsVersion(
                readSystemProperty("ro.mi.os.version.name"),
                readSystemProperty("ro.miui.ui.version.name")
            )
        }
    }
}
