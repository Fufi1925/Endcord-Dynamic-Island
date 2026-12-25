package dev.fufi.voiceisland

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var statusView: TextView
    private lateinit var deviceView: TextView
    private val statusListener: (CallService.ServiceSnapshot) -> Unit = { snap ->
        runOnUiThread { renderStatus(snap) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }

        val title = TextView(this).apply {
            text = "Endcord Voice Island"
            textSize = 22f
            setPadding(0, 0, 0, 12)
        }
        val subtitle = TextView(this).apply {
            text = "Nutzt offizielle Android Live Updates (ohne Root, ohne Discord-Tokens)."
            textSize = 14f
            setPadding(0, 0, 0, 28)
        }
        statusView = TextView(this).apply {
            textSize = 15f
            setPadding(0, 0, 0, 24)
        }
        deviceView = TextView(this).apply {
            textSize = 13f
            setPadding(0, 24, 0, 12)
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(statusView)

        fun addButton(label: String, action: () -> Unit) {
            root.addView(Button(this).apply {
                text = label
                isAllCaps = false
                setOnClickListener { action() }
            })
        }

        fun sendServiceAction(action: String?) {
            val intent = Intent(this, CallService::class.java).apply { this.action = action }
            runCatching { startForegroundService(intent) }
                .onFailure { Toast.makeText(this, "Dienst konnte nicht gestartet werden: ${it.message}", Toast.LENGTH_LONG).show() }
        }

        addButton("1. Dienst starten") { sendServiceAction(null) }
        addButton("2. Kopplungscode kopieren") {
            val clip = ClipData.newPlainText("Voice Island Kopplungscode", CallService.token(this))
            if (Build.VERSION.SDK_INT >= 33) {
                clip.description.extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
            }
            getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
            Toast.makeText(this, "Kopplungscode kopiert", Toast.LENGTH_SHORT).show()
        }
        addButton("3. Testanruf / Island testen") { sendServiceAction(CallService.ACTION_TEST) }
        addButton("Testanruf beenden") { sendServiceAction(CallService.ACTION_TEST_STOP) }
        addButton("Live-Update-Einstellungen") { openPromotionSettings() }
        addButton("Akku- & App-Einstellungen (HyperOS)") { openAppDetails() }
        addButton("Kopplungscode neu generieren") { confirmRegenerateToken() }
        addButton("Dienst beenden") { sendServiceAction(CallService.ACTION_STOP) }

        val focusSwitch = Switch(this).apply {
            text = "Experimentell: Xiaomi HyperOS Focus-Extras (miui.focus.param)"
            isChecked = CallService.isExperimentalFocusEnabled(this@MainActivity)
            setPadding(0, 28, 0, 12)
            setOnCheckedChangeListener { _, checked ->
                CallService.setExperimentalFocusEnabled(this@MainActivity, checked)
                if (CallService.currentSnapshot.running) {
                    sendServiceAction(CallService.ACTION_REFRESH)
                }
            }
        }
        val focusNote = TextView(this).apply {
            text = "Standard: AUS. Offizielle Android-16/17-Live-Updates sind empfohlen. Xiaomi-Focus-Extras funktionieren ohne Store-Freigabe auf den meisten Geräten nicht."
            textSize = 12f
        }
        root.addView(focusSwitch)
        root.addView(focusNote)
        root.addView(deviceView)

        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(root)
        })

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onStart() {
        super.onStart()
        CallService.addStatusListener(statusListener)
    }

    override fun onStop() {
        CallService.removeStatusListener(statusListener)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        renderStatus(CallService.currentSnapshot)
    }

    private fun renderStatus(snap: CallService.ServiceSnapshot) {
        val manager = getSystemService(NotificationManager::class.java)
        val notifOk = manager.areNotificationsEnabled()
        val promotedOk = Build.VERSION.SDK_INT >= 36 &&
            runCatching { manager.canPostPromotedNotifications() }.getOrDefault(false)

        val promoLabel = when {
            Build.VERSION.SDK_INT < 36 -> "nicht verfügbar (benötigt Android 16+ / SDK 36+)"
            promotedOk -> "erlaubt"
            else -> "nicht erlaubt (in Live-Update-Einstellungen prüfen)"
        }
        val promotedFlag = when (snap.isFlagPromotedOngoing) {
            true -> "JA (FLAG_PROMOTED_ONGOING gesetzt)"
            false -> "NEIN (System zeigt Fallback/normale Notification)"
            null -> "—"
        }
        val hasChars = when (snap.hasPromotableCharacteristics) {
            true -> "JA"
            false -> "NEIN"
            null -> "—"
        }

        statusView.text = buildString {
            appendLine("Benachrichtigungen: ${if (notifOk) "erlaubt" else "blockiert"}")
            appendLine("Live Updates: $promoLabel")
            appendLine("Begleitdienst: ${if (snap.running) "läuft" else "gestoppt"}")
            appendLine("Plugin-Verbindung: ${snap.connectionDetail}")
            if (snap.activeCallTitle.isNotEmpty()) {
                val mode = if (snap.isTesting) " [Test]" else if (snap.isFallback) " [Fallback]" else ""
                appendLine("Aktiver Anruf: ${snap.activeCallTitle}$mode")
                appendLine("Status: ${if (snap.deafened) "Taub" else if (snap.muted) "Stumm" else "Mikrofon an"}")
                appendLine("Förderfähig (hasPromotableCharacteristics): $hasChars")
                appendLine("Vom System promoviert: $promotedFlag")
            }
            if (snap.lastError.isNotEmpty()) {
                appendLine("Fehler: ${snap.lastError}")
            }
        }.trimEnd()

        val hyperOs = VoiceLiveNotification.hyperOsVersion().ifBlank { "nicht erkannt" }
        deviceView.text = "Gerät: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) · HyperOS/MIUI: $hyperOs"
    }

    private fun openPromotionSettings() {
        val candidates = listOf(
            Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS").putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        )
        for (intent in candidates) {
            if (runCatching { startActivity(intent) }.isSuccess) return
        }
        openAppDetails()
    }

    private fun openAppDetails() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        runCatching { startActivity(intent) }
    }

    private fun confirmRegenerateToken() {
        AlertDialog.Builder(this)
            .setTitle("Kopplungscode neu generieren?")
            .setMessage("Der alte Code wird ungültig. Du musst den neuen Code in den Endcord-Plugin-Einstellungen einfügen.")
            .setPositiveButton("Neu generieren") { _, _ ->
                CallService.generateAndSaveToken(this)
                if (CallService.currentSnapshot.running) {
                    startForegroundService(Intent(this, CallService::class.java).setAction(CallService.ACTION_RELOAD_TOKEN))
                }
                Toast.makeText(this, "Neuer Kopplungscode erzeugt", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }
}
