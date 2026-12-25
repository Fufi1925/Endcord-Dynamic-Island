package dev.fufi.voiceisland.ui

import dev.fufi.voiceisland.CallService

enum class MainTab { OVERVIEW, PAIRING, SETTINGS }

enum class SettingsSubScreen { ROOT, DIAGNOSTICS }

enum class AppearanceMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): AppearanceMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class StatusTone { NEUTRAL, SUCCESS, WARNING, ERROR }

data class ConnectionUiModel(
    val headline: String,
    val tone: StatusTone,
    val serviceRunning: Boolean,
    val pluginConnected: Boolean,
    val permissionIssue: PermissionIssue?
)

enum class PermissionIssue { NOTIFICATIONS_BLOCKED, LIVE_UPDATES_DENIED }

/**
 * Reine JVM-Logik zur Ableitung der echten UI-Zustände aus CallService.ServiceSnapshot.
 * Niemals grüne Zustände ohne bestätigten Dienst/Verbindung.
 */
object AppState {
    fun deriveConnectionModel(
        snapshot: CallService.ServiceSnapshot,
        notificationsEnabled: Boolean,
        canPromote: Boolean,
        sdkInt: Int
    ): ConnectionUiModel {
        val permissionIssue = when {
            !notificationsEnabled -> PermissionIssue.NOTIFICATIONS_BLOCKED
            sdkInt >= 36 && !canPromote -> PermissionIssue.LIVE_UPDATES_DENIED
            else -> null
        }

        val (headline, tone) = when {
            snapshot.lastError.isNotEmpty() -> snapshot.lastError to StatusTone.ERROR
            !snapshot.running -> "Dienst gestoppt" to StatusTone.NEUTRAL
            snapshot.connected -> "Verbunden" to StatusTone.SUCCESS
            snapshot.connectionDetail.contains("stimmt nicht", ignoreCase = true) ->
                "Kopplungscode prüfen" to StatusTone.ERROR
            else -> "Nicht verbunden" to StatusTone.WARNING
        }

        return ConnectionUiModel(
            headline = headline,
            tone = tone,
            serviceRunning = snapshot.running,
            pluginConnected = snapshot.connected,
            permissionIssue = permissionIssue
        )
    }

    fun formatElapsedDuration(startedAtMs: Long, nowMs: Long): String {
        if (startedAtMs <= 0L) return "00:00"
        val totalSeconds = ((nowMs - startedAtMs).coerceAtLeast(0L)) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    fun maskPairingCode(code: String, revealed: Boolean): String =
        if (revealed) code else "••••••••••••"
}
