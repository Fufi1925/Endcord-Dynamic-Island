package dev.fufi.voiceisland

import kotlin.math.abs
import kotlin.math.sin

/**
 * Reine JVM-Logik für Benachrichtigungsinhalt, Teilnehmer, 6-Band-Wellenform und Live Updates.
 */
object VoiceIslandSpec {
    const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
    const val EXTRA_SHORT_CRITICAL_TEXT = "android.shortCriticalText"
    const val EVENT_TTL_MS = 4500L

    data class CallMember(
        val id: String,
        val name: String,
        val avatarUrl: String = "",
        val muted: Boolean = false,
        val deafened: Boolean = false,
        val speaking: Boolean = false,
        val video: Boolean = false,
        val screenShare: Boolean = false,
        val soundboard: Boolean = false,
        val isMe: Boolean = false
    )

    data class CallEvent(
        val type: String,
        val name: String,
        val at: Long
    )

    data class CallState(
        val inCall: Boolean,
        val channelId: String = "",
        val kind: String = "guild",
        val title: String = "Discord-Anruf",
        val guildName: String = "",
        val muted: Boolean = false,
        val deafened: Boolean = false,
        val selfMuted: Boolean = muted,
        val selfDeafened: Boolean = deafened,
        val serverMuted: Boolean = false,
        val serverDeafened: Boolean = false,
        val speaking: Boolean = false,
        val selfSpeaking: Boolean = false,
        val speakingNames: List<String> = emptyList(),
        val memberCount: Int = 0,
        val members: List<CallMember> = emptyList(),
        val lastEvent: CallEvent? = null,
        val video: Boolean = false,
        val screenShare: Boolean = false,
        val startedAt: Long = 0L,
        val showDuration: Boolean = true,
        val showMicStatus: Boolean = true,
        val showSpeakingIndicator: Boolean = true,
        val showMute: Boolean = true,
        val showDeafen: Boolean = true,
        val showLeave: Boolean = true,
        val lockscreenPublic: Boolean = true,
        val allowFallback: Boolean = true
    )

    data class NotificationSpec(
        val channelId: String,
        val title: String,
        val contentText: String,
        val expandedText: String,
        val subText: String,
        val shortCriticalText: String,
        val speaking: Boolean,
        val muted: Boolean,
        val fullMuted: Boolean,
        val showDuration: Boolean,
        val startedAt: Long,
        val lockscreenPublic: Boolean,
        val showMute: Boolean,
        val muteLabel: String,
        val muteTargetValue: Boolean,
        val showDeafen: Boolean,
        val deafenLabel: String,
        val deafenTargetValue: Boolean,
        val showLeave: Boolean,
        val useCallStyle: Boolean,
        val requestPromotion: Boolean,
        val isFallback: Boolean
    )

    fun defaultTitle(kind: String): String = when (kind) {
        "dm" -> "Privater Anruf"
        "group" -> "Gruppenanruf"
        else -> "Discord-Anruf"
    }

    /**
     * Ruhige Statuszeile ohne „Spricht“-Text:
     */
    fun formatMicStatus(state: CallState): String {
        if (!state.showMicStatus) return "Im Anruf"
        return when {
            state.serverDeafened -> "Full-Mute (Server)"
            state.serverMuted -> "Stumm (Server)"
            state.deafened -> "Full-Mute"
            state.muted -> "Stumm"
            state.memberCount > 0 -> "${state.memberCount} im Call"
            else -> "Verbunden"
        }
    }

    // Androids CallStyle hat eine Textzeile unter dem Titel. Die OS-Oberfläche
    // entscheidet über den verfügbaren Platz und die Position der Symbole.
    fun formatCallLine(state: CallState): String {
        val status = formatMicStatus(state)
        if (state.showMicStatus && (state.muted || state.deafened || state.serverMuted || state.serverDeafened)) {
            return status
        }
        state.members.firstOrNull { it.soundboard }?.let { return "Soundboard · ${it.name}" }
        val speakers = if (state.showSpeakingIndicator && state.speaking && !state.deafened)
            state.speakingNames.filter { it.isNotBlank() } else emptyList()
        if (speakers.isNotEmpty()) return "● " + speakers.take(2).joinToString(", ") +
            if (speakers.size > 2) " +${speakers.size - 2}" else ""
        val others = state.members.filterNot { it.isMe }
        if (others.isEmpty()) return status
        val names = others.take(3).joinToString(", ") { it.name }
        val extra = maxOf(others.size, state.memberCount - state.members.count { it.isMe }) - 3
        return if (extra > 0) "$names +$extra" else names
    }

    fun formatSubText(state: CallState): String {
        val parts = mutableListOf<String>()
        if (state.guildName.isNotBlank()) parts.add(state.guildName)
        if (state.video) parts.add("Video")
        if (state.screenShare) parts.add("Stream")
        return parts.joinToString(" · ")
    }

    fun formatExpandedText(state: CallState): String {
        val lines = mutableListOf(formatMicStatus(state))
        if (state.guildName.isNotBlank()) lines.add("Server: ${state.guildName}")
        if (state.members.isNotEmpty()) {
            val formattedMembers = state.members.take(8).joinToString("\n") { m ->
                val tags = mutableListOf<String>()
                if (m.deafened) tags.add("Full-Mute")
                else if (m.muted) tags.add("Stumm")
                if (m.soundboard) tags.add("Soundboard")
                if (m.video) tags.add("Video")
                if (m.screenShare) tags.add("Stream")
                if (tags.isEmpty()) m.name else "${m.name} (${tags.joinToString(", ")})"
            }
            lines.add(formattedMembers)
            if (state.memberCount > 8) lines.add("+${state.memberCount - 8}")
        } else if (state.memberCount > 0) {
            lines.add("Teilnehmer: ${state.memberCount}")
        }
        return lines.joinToString("\n")
    }

    fun formatShortCriticalText(state: CallState): String = when {
        state.showMicStatus && (state.serverDeafened || state.deafened) -> "Ton ×"
        state.showMicStatus && (state.serverMuted || state.muted) -> "Stumm"
        state.kind == "dm" -> "Anruf"
        state.kind == "group" -> "Gruppe"
        else -> "Voice"
    }

    fun formatCallEventBanner(event: CallEvent?, nowMs: Long, ttlMs: Long = EVENT_TTL_MS): String? {
        if (event == null || event.name.isBlank()) return null
        if (event.at <= 0L || nowMs < event.at || nowMs - event.at >= ttlMs) return null
        return when (event.type) {
            "join" -> "${event.name} ist beigetreten"
            "leave" -> "${event.name} hat den Call verlassen"
            else -> null
        }
    }

    /**
     * Erzeugt 6 organisch bewegte Apple-Style Frequenz-Pegel (0f..1f) als Fallback,
     * wenn kein echter FFT-Zugriff verfügbar ist — flüssige Glockenkurve mit Silben-Hüllkurve.
     */
    fun synthesizeSpeechBands(
        timeSec: Double,
        speakerCount: Int = 1,
        fullMuted: Boolean = false
    ): List<Float> {
        if (fullMuted || speakerCount <= 0) return listOf(0f, 0f, 0f, 0f, 0f, 0f)
        val spread = 0.85 + 0.15 * speakerCount.coerceAtMost(3)
        val envelope = (0.38 + 0.62 * abs(sin(timeSec * 3.4 + 0.3)) * (0.68 + 0.32 * sin(timeSec * 1.45))).coerceIn(0.20, 1.0)
        val freqs = doubleArrayOf(5.8, 7.9, 10.6, 12.9, 15.2, 17.6)
        val weights = doubleArrayOf(0.56, 0.84, 1.0, 0.96, 0.78, 0.52)
        return List(6) { idx ->
            val raw = abs(sin(timeSec * freqs[idx] + idx * 1.15)) * 0.62 +
                abs(sin(timeSec * (freqs[idx] * 0.52) + idx * 2.05)) * 0.38
            (raw * weights[idx] * envelope * spread).toFloat().coerceIn(0.10f, 1.0f)
        }
    }

    fun buildNotificationSpec(
        state: CallState?,
        canPromote: Boolean,
        dismissedChannelId: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): NotificationSpec? {
        if (state == null || !state.inCall) return null
        if (state.channelId.isNotEmpty() && state.channelId == dismissedChannelId) return null
        if (!canPromote && !state.allowFallback) return null

        val cleanTitle = state.title.trim().ifEmpty { defaultTitle(state.kind) }.take(80)
        val effectiveStartedAt = if (state.startedAt > 0L) state.startedAt else nowMs
        val nextMute = !state.selfMuted
        val nextDeaf = !state.selfDeafened
        val activeSpeaking = state.showSpeakingIndicator && state.speaking && !state.deafened
        val eventBanner = formatCallEventBanner(state.lastEvent, nowMs)

        return NotificationSpec(
            channelId = state.channelId,
            title = cleanTitle,
            contentText = eventBanner ?: formatCallLine(state),
            expandedText = if (state.showLeave) "" else listOfNotNull(eventBanner, formatExpandedText(state)).joinToString("\n"),
            subText = formatSubText(state),
            shortCriticalText = formatShortCriticalText(state),
            speaking = activeSpeaking,
            muted = state.muted,
            fullMuted = state.deafened,
            showDuration = state.showDuration,
            startedAt = effectiveStartedAt,
            lockscreenPublic = state.lockscreenPublic,
            showMute = state.showMute,
            muteLabel = if (state.selfMuted) "Mikro an" else "Stumm",
            muteTargetValue = nextMute,
            showDeafen = state.showDeafen,
            deafenLabel = if (state.selfDeafened) "Ton an" else "Full Mute",
            deafenTargetValue = nextDeaf,
            showLeave = state.showLeave,
            useCallStyle = state.showLeave,
            requestPromotion = canPromote,
            isFallback = !canPromote
        )
    }
}
