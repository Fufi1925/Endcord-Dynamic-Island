package dev.fufi.voiceisland

import java.util.Locale

/**
 * Reine JVM-Logik für Benachrichtigungsinhalt, Promotion-Entscheidungen und optionale
 * HyperOS-Focus-Parameter. Bewusst ohne Android- oder org.json-Abhängigkeit für Unit-Tests.
 */
object VoiceIslandSpec {
    const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
    const val EXTRA_SHORT_CRITICAL_TEXT = "android.shortCriticalText"
    const val EXTRA_MIUI_FOCUS_PARAM = "miui.focus.param"
    const val EXTRA_MIUI_FOCUS_TICKER = "miui.focus.ticker"
    const val HYPEROS_BUSINESS = "endcord_voice"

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

    fun formatMicStatus(state: CallState): String {
        if (!state.showMicStatus) return "Im Anruf"
        return when {
            state.serverDeafened -> "Full-Mute (Server)"
            state.serverMuted -> "Stumm (Server)"
            state.deafened -> "Full-Mute"
            state.muted -> "Stumm"
            state.showSpeakingIndicator && state.speaking && state.speakingNames.isNotEmpty() ->
                "Spricht: ${state.speakingNames.joinToString(", ")}"
            state.showSpeakingIndicator && state.speaking -> "Aktiv im Gespräch"
            else -> "Verbunden · Ruhe"
        }
    }

    fun formatSubText(state: CallState): String {
        val parts = mutableListOf<String>()
        if (state.memberCount > 0) parts.add("${state.memberCount} im Call")
        if (state.video) parts.add("Video")
        if (state.screenShare) parts.add("Stream")
        if (parts.isEmpty() && state.guildName.isNotBlank()) parts.add(state.guildName)
        return parts.joinToString(" · ")
    }

    fun formatExpandedText(state: CallState): String {
        val lines = mutableListOf(formatMicStatus(state))
        if (state.guildName.isNotBlank()) lines.add("Server: ${state.guildName}")
        if (state.memberCount > 0) lines.add("Teilnehmer: ${state.memberCount}")
        if (state.speakingNames.isNotEmpty()) lines.add("Es spricht: ${state.speakingNames.joinToString(", ")}")
        val mediaFlags = mutableListOf<String>()
        if (state.video) mediaFlags.add("Video an")
        if (state.screenShare) mediaFlags.add("Bildschirmfreigabe")
        if (mediaFlags.isNotEmpty()) lines.add(mediaFlags.joinToString(" · "))
        return lines.joinToString("\n")
    }

    fun formatShortCriticalText(state: CallState): String = when {
        state.serverDeafened || state.deafened -> "Full-Mute"
        state.serverMuted || state.muted -> "Stumm"
        state.showSpeakingIndicator && state.speaking -> "Spricht"
        state.kind == "dm" -> "Anruf"
        state.kind == "group" -> "Gruppe"
        else -> "Voice"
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
        // Die Tasten steuern den lokalen Self-Status (kein FakeMute).
        val nextMute = !state.selfMuted
        val nextDeaf = !state.selfDeafened
        val activeSpeaking = state.showSpeakingIndicator && state.speaking && !state.deafened

        return NotificationSpec(
            channelId = state.channelId,
            title = cleanTitle,
            contentText = formatMicStatus(state),
            expandedText = formatExpandedText(state),
            subText = formatSubText(state),
            shortCriticalText = formatShortCriticalText(state),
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

    fun isXiaomiBrand(manufacturer: String?, brand: String?): Boolean {
        val combined = "${manufacturer.orEmpty()} ${brand.orEmpty()}".lowercase(Locale.US)
        return combined.contains("xiaomi") ||
            combined.contains("redmi") ||
            combined.contains("poco") ||
            combined.contains("blackshark")
    }

    fun isHyperOsVersion(miOsVersion: String?, miuiVersion: String?): Boolean {
        val osName = miOsVersion?.trim().orEmpty()
        if (osName.isNotEmpty() && (osName.startsWith("OS", ignoreCase = true) || osName.any(Char::isDigit))) {
            return true
        }
        val miui = miuiVersion?.trim().orEmpty()
        if (miui.startsWith("OS", ignoreCase = true)) return true
        if (miui.startsWith("V", ignoreCase = true)) {
            val number = miui.drop(1).takeWhile(Char::isDigit).toIntOrNull()
            if (number != null && number >= 816) return true
        }
        return false
    }

    /**
     * Optionales JSON für `miui.focus.param` (param_v2). Wird nur angehängt, wenn der Nutzer
     * den experimentellen Schalter in der Begleit-App ausdrücklich aktiviert.
     */
    fun buildHyperOsFocusParamJson(
        title: String,
        contentText: String,
        shortText: String,
        business: String = HYPEROS_BUSINESS
    ): String {
        val t = jsonEscape(title.trim().ifEmpty { "Discord-Anruf" }.take(64))
        val c = jsonEscape(contentText.trim().take(120))
        val s = jsonEscape(shortText.trim().ifEmpty { "Voice" }.take(16))
        val b = jsonEscape(business.trim().ifEmpty { HYPEROS_BUSINESS }.take(40))
        return """{"param_v2":{"protocol":1,"business":"$b","ticker":"$s","enableFloat":false,"updatable":true,"baseInfo":{"type":1,"title":"$t","content":"$c"},"island":{"text":"$s"}}}"""
    }

    internal fun jsonEscape(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000c' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
    }
}
