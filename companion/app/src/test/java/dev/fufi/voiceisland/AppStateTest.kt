package dev.fufi.voiceisland

import dev.fufi.voiceisland.ui.AppState
import dev.fufi.voiceisland.ui.AppearanceMode
import dev.fufi.voiceisland.ui.PermissionIssue
import dev.fufi.voiceisland.ui.StatusTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppStateTest {
    @Test
    fun derivesNeutralStateWhenServiceStopped() {
        val snapshot = CallService.ServiceSnapshot(running = false, connected = false)
        val model = AppState.deriveConnectionModel(snapshot, notificationsEnabled = true, canPromote = true, sdkInt = 36)
        assertEquals("Dienst gestoppt", model.headline)
        assertEquals(StatusTone.NEUTRAL, model.tone)
        assertNull(model.permissionIssue)
    }

    @Test
    fun derivesWarningWhenServiceRunningWithoutPlugin() {
        val snapshot = CallService.ServiceSnapshot(running = true, connected = false)
        val model = AppState.deriveConnectionModel(snapshot, notificationsEnabled = true, canPromote = true, sdkInt = 36)
        assertEquals("Nicht verbunden", model.headline)
        assertEquals(StatusTone.WARNING, model.tone)
    }

    @Test
    fun derivesSuccessOnlyWhenPluginConfirmedConnected() {
        val snapshot = CallService.ServiceSnapshot(running = true, connected = true)
        val model = AppState.deriveConnectionModel(snapshot, notificationsEnabled = true, canPromote = true, sdkInt = 36)
        assertEquals("Verbunden", model.headline)
        assertEquals(StatusTone.SUCCESS, model.tone)
    }

    @Test
    fun flagsPairingCodeMismatchClearly() {
        val snapshot = CallService.ServiceSnapshot(
            running = true,
            connected = false,
            connectionDetail = "Kopplungscode stimmt nicht"
        )
        val model = AppState.deriveConnectionModel(snapshot, notificationsEnabled = true, canPromote = true, sdkInt = 36)
        assertEquals("Kopplungscode prüfen", model.headline)
        assertEquals(StatusTone.ERROR, model.tone)
    }

    @Test
    fun surfacesSpecificPermissionIssueOnlyWhenMissing() {
        val snapshot = CallService.ServiceSnapshot(running = true, connected = true)
        val notifMissing = AppState.deriveConnectionModel(snapshot, notificationsEnabled = false, canPromote = false, sdkInt = 36)
        assertEquals(PermissionIssue.NOTIFICATIONS_BLOCKED, notifMissing.permissionIssue)

        val liveMissing = AppState.deriveConnectionModel(snapshot, notificationsEnabled = true, canPromote = false, sdkInt = 36)
        assertEquals(PermissionIssue.LIVE_UPDATES_DENIED, liveMissing.permissionIssue)

        val olderSdk = AppState.deriveConnectionModel(snapshot, notificationsEnabled = true, canPromote = false, sdkInt = 35)
        assertNull(olderSdk.permissionIssue)
    }

    @Test
    fun formatsElapsedDurationWithTabularZeroPadding() {
        assertEquals("00:00", AppState.formatElapsedDuration(0L, 10_000L))
        assertEquals("00:05", AppState.formatElapsedDuration(1_000L, 6_000L))
        assertEquals("04:28", AppState.formatElapsedDuration(1_000L, 269_000L))
        assertEquals("1:02:03", AppState.formatElapsedDuration(1_000L, 3_724_000L))
        assertEquals("00:00", AppState.formatElapsedDuration(50_000L, 10_000L))
    }

    @Test
    fun masksPairingCodeByDefault() {
        assertEquals("••••••••••••", AppState.maskPairingCode("abcdef123456", revealed = false))
        assertEquals("abcdef123456", AppState.maskPairingCode("abcdef123456", revealed = true))
    }

    @Test
    fun resolvesAppearanceModeWithSafeFallback() {
        assertEquals(AppearanceMode.SYSTEM, AppearanceMode.fromKey(null))
        assertEquals(AppearanceMode.SYSTEM, AppearanceMode.fromKey("unknown"))
        assertEquals(AppearanceMode.LIGHT, AppearanceMode.fromKey("light"))
        assertEquals(AppearanceMode.DARK, AppearanceMode.fromKey("dark"))
    }
}
