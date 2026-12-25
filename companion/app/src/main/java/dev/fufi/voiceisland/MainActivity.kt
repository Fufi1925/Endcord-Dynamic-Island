package dev.fufi.voiceisland

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.RenderEffect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.os.SystemClock
import android.provider.Settings
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Chronometer
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val uiHandler = Handler(Looper.getMainLooper())
    private var tokenVisible = false
    private var diagnosticsExpanded = false
    private var lastCallActive = false
    private var lastChronoStart = 0L

    private lateinit var contentColumn: LinearLayout
    private lateinit var heroCard: ViewGroup
    private lateinit var headerDot: View
    private lateinit var headerPillText: TextView

    private lateinit var heroBadge: TextView
    private lateinit var heroChronometer: Chronometer
    private lateinit var heroTitle: TextView
    private lateinit var heroSubtitle: TextView
    private lateinit var heroCallControls: View
    private lateinit var btnCallMute: View
    private lateinit var iconCallMute: ImageView
    private lateinit var labelCallMute: TextView
    private lateinit var btnCallDeafen: View
    private lateinit var iconCallDeafen: ImageView
    private lateinit var labelCallDeafen: TextView
    private lateinit var btnCallLeave: View
    private lateinit var btnToggleService: TextView
    private lateinit var btnTestIsland: TextView

    private lateinit var tokenText: TextView
    private lateinit var btnRevealToken: ImageView
    private lateinit var btnRegenToken: ImageView
    private lateinit var btnCopyToken: View
    private lateinit var labelCopyToken: TextView
    private lateinit var btnCopyPluginUrl: View

    private lateinit var rowNotif: View
    private lateinit var subNotif: TextView
    private lateinit var stateNotif: ImageView
    private lateinit var rowLiveUpdates: View
    private lateinit var subLiveUpdates: TextView
    private lateinit var stateLiveUpdates: ImageView
    private lateinit var rowBattery: View

    private lateinit var switchFocus: Switch
    private lateinit var rowDiagnosticsToggle: View
    private lateinit var diagToggleLabel: TextView
    private lateinit var diagText: TextView
    private lateinit var footerText: TextView

    private val statusListener: (CallService.ServiceSnapshot) -> Unit = { snap ->
        runOnUiThread { render(snap) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        setContentView(R.layout.activity_main)

        bindViews()
        applyGlassBlurBackdrop()
        applyEdgeToEdgeInsets()
        wireActions()
        updateTokenDisplay()

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    private fun bindViews() {
        contentColumn = findViewById(R.id.contentColumn)
        heroCard = findViewById(R.id.heroCard)
        headerDot = findViewById(R.id.headerDot)
        headerPillText = findViewById(R.id.headerPillText)

        heroBadge = findViewById(R.id.heroBadge)
        heroChronometer = findViewById(R.id.heroChronometer)
        heroTitle = findViewById(R.id.heroTitle)
        heroSubtitle = findViewById(R.id.heroSubtitle)
        heroCallControls = findViewById(R.id.heroCallControls)
        btnCallMute = findViewById(R.id.btnCallMute)
        iconCallMute = findViewById(R.id.iconCallMute)
        labelCallMute = findViewById(R.id.labelCallMute)
        btnCallDeafen = findViewById(R.id.btnCallDeafen)
        iconCallDeafen = findViewById(R.id.iconCallDeafen)
        labelCallDeafen = findViewById(R.id.labelCallDeafen)
        btnCallLeave = findViewById(R.id.btnCallLeave)
        btnToggleService = findViewById(R.id.btnToggleService)
        btnTestIsland = findViewById(R.id.btnTestIsland)

        tokenText = findViewById(R.id.tokenText)
        btnRevealToken = findViewById(R.id.btnRevealToken)
        btnRegenToken = findViewById(R.id.btnRegenToken)
        btnCopyToken = findViewById(R.id.btnCopyToken)
        labelCopyToken = findViewById(R.id.labelCopyToken)
        btnCopyPluginUrl = findViewById(R.id.btnCopyPluginUrl)

        rowNotif = findViewById(R.id.rowNotif)
        subNotif = findViewById(R.id.subNotif)
        stateNotif = findViewById(R.id.stateNotif)
        rowLiveUpdates = findViewById(R.id.rowLiveUpdates)
        subLiveUpdates = findViewById(R.id.subLiveUpdates)
        stateLiveUpdates = findViewById(R.id.stateLiveUpdates)
        rowBattery = findViewById(R.id.rowBattery)

        switchFocus = findViewById(R.id.switchFocus)
        rowDiagnosticsToggle = findViewById(R.id.rowDiagnosticsToggle)
        diagToggleLabel = findViewById(R.id.diagToggleLabel)
        diagText = findViewById(R.id.diagText)
        footerText = findViewById(R.id.footerText)

        switchFocus.isChecked = CallService.isExperimentalFocusEnabled(this)
        val versionName = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrDefault("0.3.0")
        footerText.text = "Voice Island v$versionName · Lokal · Kein Tracking · Kein Root"
    }

    private fun applyGlassBlurBackdrop() {
        val ambient = findViewById<View>(R.id.ambientLayer)
        ambient.setRenderEffect(RenderEffect.createBlurEffect(90f, 90f, Shader.TileMode.CLAMP))
    }

    private fun applyEdgeToEdgeInsets() {
        val baseH = dp(20)
        val baseTop = dp(24)
        val baseBottom = dp(36)
        findViewById<View>(R.id.rootFrame).setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            contentColumn.setPadding(
                baseH + bars.left,
                baseTop + bars.top,
                baseH + bars.right,
                baseBottom + bars.bottom
            )
            insets
        }
    }

    private fun wireActions() {
        btnToggleService.setOnClickListener { view ->
            haptic(view)
            val snap = CallService.currentSnapshot
            sendServiceAction(if (snap.running) CallService.ACTION_STOP else null)
        }

        btnTestIsland.setOnClickListener { view ->
            haptic(view)
            val snap = CallService.currentSnapshot
            if (snap.isTesting) {
                sendServiceAction(CallService.ACTION_TEST_STOP)
            } else {
                sendServiceAction(CallService.ACTION_TEST)
            }
        }

        btnCallMute.setOnClickListener { view ->
            haptic(view)
            val snap = CallService.currentSnapshot
            sendServiceAction(
                action = CallService.ACTION_MUTE,
                extras = { putExtra("value", !snap.selfMuted).putExtra("channelId", snap.activeChannelId) }
            )
        }

        btnCallDeafen.setOnClickListener { view ->
            haptic(view)
            val snap = CallService.currentSnapshot
            sendServiceAction(
                action = CallService.ACTION_DEAFEN,
                extras = { putExtra("value", !snap.selfDeafened).putExtra("channelId", snap.activeChannelId) }
            )
        }

        btnCallLeave.setOnClickListener { view ->
            haptic(view)
            val snap = CallService.currentSnapshot
            sendServiceAction(
                action = CallService.ACTION_LEAVE,
                extras = { putExtra("channelId", snap.activeChannelId) }
            )
        }

        btnRevealToken.setOnClickListener { view ->
            haptic(view)
            tokenVisible = !tokenVisible
            updateTokenDisplay()
        }

        btnRegenToken.setOnClickListener { view ->
            haptic(view)
            confirmRegenerateToken()
        }

        btnCopyToken.setOnClickListener { view ->
            haptic(view)
            copyToClipboard("Voice Island Kopplungscode", CallService.token(this), sensitive = true)
            flashCopyLabel()
        }

        btnCopyPluginUrl.setOnClickListener { view ->
            haptic(view)
            copyToClipboard("Endcord Plugin-Link", getString(R.string.plugin_url), sensitive = false)
            Toast.makeText(this, "Plugin-Link kopiert", Toast.LENGTH_SHORT).show()
        }

        rowNotif.setOnClickListener { openNotificationSettings() }
        rowLiveUpdates.setOnClickListener { openPromotionSettings() }
        rowBattery.setOnClickListener { openAppDetails() }

        switchFocus.setOnCheckedChangeListener { _, checked ->
            CallService.setExperimentalFocusEnabled(this, checked)
            if (CallService.currentSnapshot.running) {
                sendServiceAction(CallService.ACTION_REFRESH)
            }
        }

        rowDiagnosticsToggle.setOnClickListener {
            diagnosticsExpanded = !diagnosticsExpanded
            TransitionManager.beginDelayedTransition(contentColumn, AutoTransition().setDuration(180))
            diagText.visibility = if (diagnosticsExpanded) View.VISIBLE else View.GONE
            diagToggleLabel.text = if (diagnosticsExpanded) "Ausblenden" else "Anzeigen"
        }
    }

    override fun onStart() {
        super.onStart()
        CallService.addStatusListener(statusListener)
    }

    override fun onStop() {
        CallService.removeStatusListener(statusListener)
        heroChronometer.stop()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        updateTokenDisplay()
        render(CallService.currentSnapshot)
    }

    override fun onDestroy() {
        uiHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun render(snap: CallService.ServiceSnapshot) {
        val manager = getSystemService(NotificationManager::class.java)
        val notifOk = manager.areNotificationsEnabled()
        val liveOk = Build.VERSION.SDK_INT >= 36 &&
            runCatching { manager.canPostPromotedNotifications() }.getOrDefault(false)

        val callActive = snap.activeCallTitle.isNotEmpty()
        if (callActive != lastCallActive) {
            TransitionManager.beginDelayedTransition(heroCard, AutoTransition().setDuration(220))
            lastCallActive = callActive
        }

        // Header Status Pill
        val (dotColor, pillLabel) = when {
            snap.lastError.isNotEmpty() -> getColor(R.color.vi_danger) to "Fehler"
            callActive && snap.isTesting -> getColor(R.color.vi_accent) to "Test"
            callActive -> getColor(R.color.vi_ok) to "Im Call"
            snap.connected -> getColor(R.color.vi_ok) to "Verbunden"
            snap.running -> getColor(R.color.vi_warn) to "Wartet"
            else -> getColor(R.color.vi_text_muted) to "Aus"
        }
        headerDot.backgroundTintList = ColorStateList.valueOf(dotColor)
        headerPillText.text = pillLabel

        // Hero Card
        if (callActive) {
            heroBadge.text = when {
                snap.isTesting -> "TEST-ISLAND"
                snap.isFlagPromotedOngoing == true -> "DYNAMIC ISLAND AKTIV"
                snap.isFallback -> "FALLBACK-BENACHRICHTIGUNG"
                else -> "ANRUF AKTIV"
            }
            heroBadge.setTextColor(
                when {
                    snap.isTesting -> getColor(R.color.vi_accent)
                    snap.isFlagPromotedOngoing == true -> getColor(R.color.vi_ok)
                    else -> getColor(R.color.vi_warn)
                }
            )
            heroTitle.text = snap.activeCallTitle
            heroSubtitle.text = when {
                snap.serverDeafened && snap.serverMuted -> "Vom Server taub & stummgeschaltet"
                snap.serverDeafened -> "Vom Server taubgestellt"
                snap.serverMuted -> "Vom Server stummgeschaltet"
                snap.deafened -> "Taub und stumm · tippe oben zum Öffnen"
                snap.muted -> "Mikrofon stumm · echtes Mute aktiv"
                else -> "Mikrofon an · synchronisiert mit Endcord"
            }
            heroCallControls.visibility = View.VISIBLE
            heroChronometer.visibility = View.VISIBLE
            if (snap.startedAt > 0L && snap.startedAt != lastChronoStart) {
                lastChronoStart = snap.startedAt
                val elapsed = (System.currentTimeMillis() - snap.startedAt).coerceAtLeast(0L)
                heroChronometer.base = SystemClock.elapsedRealtime() - elapsed
                heroChronometer.start()
            }

            iconCallMute.setImageResource(if (snap.selfMuted) R.drawable.ic_mic_off else R.drawable.ic_mic)
            val muteTint = getColor(if (snap.selfMuted) R.color.vi_danger else R.color.vi_text_primary)
            iconCallMute.imageTintList = ColorStateList.valueOf(muteTint)
            labelCallMute.setTextColor(muteTint)
            labelCallMute.text = if (snap.selfMuted) "Unmute" else "Mute"

            val deafTint = getColor(if (snap.selfDeafened) R.color.vi_danger else R.color.vi_text_primary)
            iconCallDeafen.imageTintList = ColorStateList.valueOf(deafTint)
            labelCallDeafen.setTextColor(deafTint)
            labelCallDeafen.text = if (snap.selfDeafened) "Undeafen" else "Deafen"
        } else {
            lastChronoStart = 0L
            heroChronometer.stop()
            heroChronometer.visibility = View.GONE
            heroCallControls.visibility = View.GONE

            heroBadge.text = when {
                snap.lastError.isNotEmpty() -> "PROBLEM"
                snap.connected -> "VERBUNDEN"
                snap.running -> "BEREITSCHAFT"
                else -> "GESTOPPT"
            }
            heroBadge.setTextColor(
                when {
                    snap.lastError.isNotEmpty() -> getColor(R.color.vi_danger)
                    snap.connected -> getColor(R.color.vi_ok)
                    else -> getColor(R.color.vi_text_secondary)
                }
            )
            heroTitle.text = when {
                snap.lastError.isNotEmpty() -> "Start fehlgeschlagen"
                snap.connected -> "Endcord verbunden"
                snap.running -> "Warte auf Anruf"
                else -> "Voice Island ist aus"
            }
            heroSubtitle.text = when {
                snap.lastError.isNotEmpty() -> snap.lastError
                snap.connected -> "Sobald du einem Voice-Channel beitrittst, erscheint automatisch deine Island."
                snap.running -> "Lokaler Server läuft auf 127.0.0.1:${Protocol.DEFAULT_PORT}. Füge den Code in Endcord ein."
                else -> "Starte den lokalen Dienst, um Discord-Anrufe als natives Live Update anzuzeigen."
            }
        }

        // Primary & Test Buttons
        if (snap.running) {
            btnToggleService.text = "Dienst stoppen"
            btnToggleService.setBackgroundResource(R.drawable.bg_btn_danger)
            btnToggleService.setTextColor(getColor(R.color.vi_danger))
        } else {
            btnToggleService.text = "Dienst starten"
            btnToggleService.setBackgroundResource(R.drawable.bg_btn_primary)
            btnToggleService.setTextColor(getColor(R.color.vi_on_accent))
        }
        btnTestIsland.text = if (snap.isTesting) "Test beenden" else "Island testen"

        // Checklist Rows
        if (notifOk) {
            subNotif.text = "Erlaubt"
            stateNotif.setImageResource(R.drawable.ic_check)
            stateNotif.imageTintList = ColorStateList.valueOf(getColor(R.color.vi_ok))
        } else {
            subNotif.text = "Tippen zum Aktivieren"
            stateNotif.setImageResource(R.drawable.ic_chevron_right)
            stateNotif.imageTintList = ColorStateList.valueOf(getColor(R.color.vi_warn))
        }

        when {
            Build.VERSION.SDK_INT < 36 -> {
                subLiveUpdates.text = "Benötigt Android 16+ (Fallback aktiv)"
                stateLiveUpdates.setImageResource(R.drawable.ic_chevron_right)
                stateLiveUpdates.imageTintList = ColorStateList.valueOf(getColor(R.color.vi_text_muted))
            }
            liveOk -> {
                subLiveUpdates.text = "Erlaubt (Android ${Build.VERSION.RELEASE})"
                stateLiveUpdates.setImageResource(R.drawable.ic_check)
                stateLiveUpdates.imageTintList = ColorStateList.valueOf(getColor(R.color.vi_ok))
            }
            else -> {
                subLiveUpdates.text = "Deaktiviert · tippen zum Erlauben"
                stateLiveUpdates.setImageResource(R.drawable.ic_chevron_right)
                stateLiveUpdates.imageTintList = ColorStateList.valueOf(getColor(R.color.vi_warn))
            }
        }

        // Diagnostics text
        val hyperOs = VoiceLiveNotification.hyperOsVersion().ifBlank { "nicht erkannt" }
        val promoChar = when (snap.hasPromotableCharacteristics) {
            true -> "ja"
            false -> "nein"
            null -> "—"
        }
        val promoFlag = when (snap.isFlagPromotedOngoing) {
            true -> "ja (FLAG_PROMOTED_ONGOING)"
            false -> "nein (Fallback)"
            null -> "—"
        }
        diagText.text = buildString {
            appendLine("Gerät: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("OS: Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("HyperOS/MIUI: $hyperOs")
            appendLine("Verbindung: ${snap.connectionDetail}")
            appendLine("Port: 127.0.0.1:${Protocol.DEFAULT_PORT} (HMAC-SHA256)")
            appendLine("Förderfähig: $promoChar")
            appendLine("Promoviert: $promoFlag")
            if (snap.lastError.isNotEmpty()) appendLine("Fehler: ${snap.lastError}")
        }.trimEnd()
    }

    private fun updateTokenDisplay() {
        val tok = CallService.token(this)
        tokenText.text = if (tokenVisible) tok else "••••  ••••  ••••  ••••"
        btnRevealToken.imageTintList = ColorStateList.valueOf(
            getColor(if (tokenVisible) R.color.vi_accent else R.color.vi_text_secondary)
        )
    }

    private fun flashCopyLabel() {
        labelCopyToken.text = "Kopiert"
        uiHandler.removeCallbacksAndMessages(null)
        uiHandler.postDelayed({ labelCopyToken.text = "Code kopieren" }, 1800L)
    }

    private fun copyToClipboard(label: String, text: String, sensitive: Boolean) {
        val clip = ClipData.newPlainText(label, text)
        if (sensitive && Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }

    private fun sendServiceAction(action: String?, extras: (Intent.() -> Unit)? = null) {
        val intent = Intent(this, CallService::class.java).apply {
            this.action = action
            extras?.invoke(this)
        }
        runCatching { startForegroundService(intent) }
            .onFailure {
                Toast.makeText(this, "Dienstfehler: ${it.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        if (runCatching { startActivity(intent) }.isFailure) openAppDetails()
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
            .setTitle("Kopplungscode erneuern?")
            .setMessage("Der alte Code wird sofort ungültig. Füge den neuen Code danach in Endcord unter Voice Island ein.")
            .setPositiveButton("Erneuern") { _, _ ->
                CallService.generateAndSaveToken(this)
                updateTokenDisplay()
                if (CallService.currentSnapshot.running) {
                    sendServiceAction(CallService.ACTION_RELOAD_TOKEN)
                }
                Toast.makeText(this, "Neuer Kopplungscode erzeugt", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun haptic(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
