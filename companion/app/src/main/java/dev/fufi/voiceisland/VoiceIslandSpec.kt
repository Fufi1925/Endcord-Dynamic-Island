package dev.fufi.voiceisland

import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

/**
 * Reine JVM-Logik für Benachrichtigungsinhalt, Teilnehmer, 5-Band-Wellenform,
 * Promotion-Entscheidungen und optionale HyperOS-Focus-Parameter.
 */
object VoiceIslandSpec {
    const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
    const val EXTRA_SHORT_CRITICAL_TEXT = "android.shortCriticalText"
    const val EXTRA_MIUI_FOCUS_PARAM = "miui.focus.param"
    const val EXTRA_MIUI_FOCUS_TICKER = "miui.focus.ticker"
    const val HYPEROS_BUSINESS = "endcord_voice"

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
     * Die Sprechaktivität wird ausschließlich über die animierte grüne Waveform gezeigt.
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
                if (m.video) tags.add("Video")
                if (m.screenShare) tags.add("Stream")
                if (tags.isEmpty()) m.name else "${m.name} (${tags.joinToString(", ")})"
            }
            lines.add(formattedMembers)
        } else if (state.memberCount > 0) {
            lines.add("Teilnehmer: ${state.memberCount}")
        }
        return lines.joinToString("\n")
    }

    fun formatShortCriticalText(state: CallState): String = when {
        state.serverDeafened || state.deafened -> "Full-Mute"
        state.serverMuted || state.muted -> "Stumm"
        state.kind == "dm" -> "Anruf"
        state.kind == "group" -> "Gruppe"
        else -> "Voice"
    }

    fun formatCallEventBanner(event: CallEvent?, nowMs: Long, ttlMs: Long = 4500L): String? {
        if (event == null || event.name.isBlank()) return null
        if (event.at <= 0L || nowMs - event.at > ttlMs) return null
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
            contentText = eventBanner ?: formatMicStatus(state),
            expandedText = formatExpandedText(state),
            subText = formatSubText(state),
            shortCriticalText = eventBanner ?: formatShortCriticalText(state),
            speaking = activeSpeaking,
            muted = state.muted,
            fullMuted = state.deafened,
            showDuration = state.showDuration,
            startedAt = effectiveStartedAt,
            lockscreenPublic = state.lockscreenPublic,
            showMute = state.showMute,
            muteLabel = if (state.selfMuted) "Stumm aus" else "Stumm",
            muteTargetValue = nextMute,
            showDeafen = state.showDeafen,
            deafenLabel = if (state.selfDeafened) "Full Mute aus" else "Full Mute",
            deafenTargetValue = nextDeaf,
            showLeave = state.showLeave,
            useCallStyle = state.showLeave,
            requestPromotion = true,
            isFallback = !canPromote
        )
    }

    fun isXiaomiBrand(manufacturer: String, brand: String): Boolean {
        val m = manufacturer.lowercase(Locale.ROOT)
        val b = brand.lowercase(Locale.ROOT)
        return m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") || m.contains("blackshark") ||
            b.contains("xiaomi") || b.contains("redmi") || b.contains("poco") || b.contains("blackshark")
    }

    fun isHyperOsVersion(osVersionName: String, miuiVersionName: String): Boolean {
        if (osVersionName.isNotBlank()) return true
        val digits = miuiVersionName.removePrefix("V").removePrefix("v").takeWhile { it.isDigit() }.toIntOrNull()
        return digits != null && digits >= 816
    }

    private fun jsonEscape(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    fun buildHyperOsFocusParamJson(title: String, contentText: String, shortText: String): String {
        val safeTitle = jsonEscape(title.take(40))
        val safeBody = jsonEscape(contentText.take(60))
        val safeShort = jsonEscape(shortText.take(12))
        return """{"param_v2":{"business":"$HYPEROS_BUSINESS","ticker":"$safeShort","baseInfo":{"type":1,"title":"$safeTitle","content":"$safeBody"},"island":{"text":"$safeShort"}}}"""
    }
}
