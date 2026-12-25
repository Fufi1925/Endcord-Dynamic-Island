package dev.fufi.voiceisland

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import dev.fufi.voiceisland.ui.AppState
import dev.fufi.voiceisland.ui.AppearanceMode
import dev.fufi.voiceisland.ui.DiagnosticsScreen
import dev.fufi.voiceisland.ui.FloatingGlassNav
import dev.fufi.voiceisland.ui.FloatingGlassRail
import dev.fufi.voiceisland.ui.LocalAnimationsEnabled
import dev.fufi.voiceisland.ui.LocalVoiceIslandColors
import dev.fufi.voiceisland.ui.MainTab
import dev.fufi.voiceisland.ui.OverviewScreen
import dev.fufi.voiceisland.ui.PairingScreen
import dev.fufi.voiceisland.ui.SettingsScreen
import dev.fufi.voiceisland.ui.SettingsSubScreen
import dev.fufi.voiceisland.ui.VoiceIslandTheme

class MainActivity : ComponentActivity() {
    private val refreshTick = mutableIntStateOf(0)

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            refreshTick.intValue++
        }

    private var onAudioPermissionResult: ((Boolean) -> Unit)? = null
    private val requestRecordAudio =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            onAudioPermissionResult?.invoke(granted)
            onAudioPermissionResult = null
            refreshTick.intValue++
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val initialToken = CallService.token(this)
        val initialAppearance = AppearanceMode.fromKey(CallService.appearanceMode(this))
        val initialReducedTransparency = CallService.isReducedTransparency(this)
        val initialExperimentalFocus = CallService.isExperimentalFocusEnabled(this)
        val initialAudioPitch = CallService.isAudioPitchEnabled(this)

        setContent {
            var appearanceMode by remember { mutableStateOf(initialAppearance) }
            var reducedTransparency by remember { mutableStateOf(initialReducedTransparency) }
            var experimentalFocus by remember { mutableStateOf(initialExperimentalFocus) }
            var audioPitchEnabled by remember { mutableStateOf(initialAudioPitch) }
            var pairingCode by remember { mutableStateOf(initialToken) }
            var snapshot by remember { mutableStateOf(CallService.currentSnapshot) }
            var selectedTab by remember { mutableStateOf(MainTab.OVERVIEW) }
            var settingsSub by remember { mutableStateOf(SettingsSubScreen.ROOT) }
            val tick = refreshTick.intValue
            val notifier = remember { VoiceLiveNotification(this) }

            DisposableEffect(Unit) {
                val listener: (CallService.ServiceSnapshot) -> Unit = { next ->
                    runOnUiThread { snapshot = next }
                }
                CallService.addStatusListener(listener)
                onDispose { CallService.removeStatusListener(listener) }
            }

            // System-Zurück-Geste sauber auflösen.
            BackHandler(enabled = selectedTab == MainTab.SETTINGS && settingsSub == SettingsSubScreen.DIAGNOSTICS) {
                settingsSub = SettingsSubScreen.ROOT
            }
            BackHandler(enabled = selectedTab != MainTab.OVERVIEW && settingsSub == SettingsSubScreen.ROOT) {
                selectedTab = MainTab.OVERVIEW
            }

            val notificationsEnabled = remember(tick, snapshot) {
                if (Build.VERSION.SDK_INT >= 33) {
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                } else {
                    notifier.notificationsEnabled()
                }
            }
            val canPromote = remember(tick, snapshot) {
                notifier.canPostPromoted()
            }
            val hyperOsInfo = remember {
                VoiceLiveNotification.hyperOsVersion()
            }

            VoiceIslandTheme(
                appearanceMode = appearanceMode,
                reducedTransparency = reducedTransparency
            ) {
                VoiceIslandRoot(
                    snapshot = snapshot,
                    pairingCode = pairingCode,
                    appearanceMode = appearanceMode,
                    reducedTransparency = reducedTransparency,
                    experimentalFocus = experimentalFocus,
                    audioPitchEnabled = audioPitchEnabled,
                    notificationsEnabled = notificationsEnabled,
                    canPromote = canPromote,
                    hyperOsInfo = hyperOsInfo,
                    selectedTab = selectedTab,
                    settingsSub = settingsSub,
                    onSelectTab = { tab ->
                        selectedTab = tab
                        if (tab != MainTab.SETTINGS) settingsSub = SettingsSubScreen.ROOT
                    },
                    onOpenDiagnostics = { settingsSub = SettingsSubScreen.DIAGNOSTICS },
                    onBackFromDiagnostics = { settingsSub = SettingsSubScreen.ROOT },
                    onStartService = { startCallService() },
                    onStopService = { sendServiceAction(CallService.ACTION_STOP) },
                    onStartTestCall = {
                        ensureServiceStartedThen(CallService.ACTION_TEST)
                    },
                    onToggleTestSpeak = { sendServiceAction(CallService.ACTION_TEST_SPEAK) },
                    onTriggerTestEvent = { sendServiceAction(CallService.ACTION_TEST_EVENT) },
                    onStopTestCall = { sendServiceAction(CallService.ACTION_TEST_STOP) },
                    onToggleMute = {
                        sendControlAction(CallService.ACTION_MUTE, !snapshot.muted, snapshot.activeChannelId)
                    },
                    onToggleDeafen = {
                        sendControlAction(CallService.ACTION_DEAFEN, !snapshot.deafened, snapshot.activeChannelId)
                    },
                    onLeaveCall = {
                        sendControlAction(CallService.ACTION_LEAVE, true, snapshot.activeChannelId)
                    },
                    onCopyCode = { copyToClipboard("Voice Island Code", pairingCode, sensitive = true) },
                    onCopyPluginLink = {
                        copyToClipboard("Endcord Plugin URL", getString(R.string.plugin_url), sensitive = false)
                    },
                    onRegenerateCode = {
                        pairingCode = CallService.generateAndSaveToken(this)
                        if (CallService.currentSnapshot.running) {
                            sendServiceAction(CallService.ACTION_RELOAD_TOKEN)
                        }
                    },
                    onChangeAppearance = { mode ->
                        appearanceMode = mode
                        CallService.setAppearanceMode(this, mode.key)
                    },
                    onToggleReducedTransparency = { enabled ->
                        reducedTransparency = enabled
                        CallService.setReducedTransparency(this, enabled)
                    },
                    onToggleExperimentalFocus = { enabled ->
                        experimentalFocus = enabled
                        CallService.setExperimentalFocusEnabled(this, enabled)
                        if (CallService.currentSnapshot.running) {
                            sendServiceAction(CallService.ACTION_REFRESH)
                        }
                    },
                    onToggleAudioPitch = { enabled ->
                        if (enabled && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                            onAudioPermissionResult = { granted ->
                                audioPitchEnabled = granted
                                CallService.setAudioPitchEnabled(this, granted)
                                if (CallService.currentSnapshot.running) {
                                    sendServiceAction(CallService.ACTION_REFRESH)
                                }
                            }
                            requestRecordAudio.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            audioPitchEnabled = enabled
                            CallService.setAudioPitchEnabled(this, enabled)
                            if (CallService.currentSnapshot.running) {
                                sendServiceAction(CallService.ACTION_REFRESH)
                            }
                        }
                    },
                    onOpenNotificationSettings = { openNotificationSettings() },
                    onOpenLiveUpdateSettings = { openLiveUpdateSettings() },
                    onOpenBatterySettings = { openBatterySettings() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshTick.intValue++
    }

    private fun startCallService() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        startForegroundService(Intent(this, CallService::class.java))
    }

    private fun ensureServiceStartedThen(action: String) {
        val intent = Intent(this, CallService::class.java).setAction(action)
        if (CallService.currentSnapshot.running) {
            startService(intent)
        } else {
            startForegroundService(intent)
        }
    }

    private fun sendServiceAction(action: String) {
        startService(Intent(this, CallService::class.java).setAction(action))
    }

    private fun sendControlAction(action: String, value: Boolean, channelId: String) {
        val intent = Intent(this, CallService::class.java)
            .setAction(action)
            .putExtra("value", value)
            .putExtra("channelId", channelId)
        startService(intent)
    }

    private fun copyToClipboard(label: String, text: String, sensitive: Boolean) {
        val clipboard = getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText(label, text)
        if (sensitive && Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
        clipboard.setPrimaryClip(clip)
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        runCatching { startActivity(intent) }
    }

    private fun openLiveUpdateSettings() {
        val opened = if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                startActivity(
                    Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS")
                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                )
            }.isSuccess || runCatching {
                startActivity(Intent("android.settings.MANAGE_APP_PROMOTED_NOTIFICATIONS"))
            }.isSuccess
        } else {
            false
        }
        if (!opened) openNotificationSettings()
    }

    private fun openBatterySettings() {
        val opened = runCatching {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.parse("package:$packageName"))
            )
        }.isSuccess
        if (!opened) {
            runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
    }
}

@Composable
private fun VoiceIslandRoot(
    snapshot: CallService.ServiceSnapshot,
    pairingCode: String,
    appearanceMode: AppearanceMode,
    reducedTransparency: Boolean,
    experimentalFocus: Boolean,
    audioPitchEnabled: Boolean,
    notificationsEnabled: Boolean,
    canPromote: Boolean,
    hyperOsInfo: String,
    selectedTab: MainTab,
    settingsSub: SettingsSubScreen,
    onSelectTab: (MainTab) -> Unit,
    onOpenDiagnostics: () -> Unit,
    onBackFromDiagnostics: () -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onStartTestCall: () -> Unit,
    onToggleTestSpeak: () -> Unit,
    onTriggerTestEvent: () -> Unit,
    onStopTestCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleDeafen: () -> Unit,
    onLeaveCall: () -> Unit,
    onCopyCode: () -> Unit,
    onCopyPluginLink: () -> Unit,
    onRegenerateCode: () -> Unit,
    onChangeAppearance: (AppearanceMode) -> Unit,
    onToggleReducedTransparency: (Boolean) -> Unit,
    onToggleExperimentalFocus: (Boolean) -> Unit,
    onToggleAudioPitch: (Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenLiveUpdateSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit
) {
    val colors = LocalVoiceIslandColors.current
    val animationsEnabled = LocalAnimationsEnabled.current
    val connection = remember(snapshot, notificationsEnabled, canPromote) {
        AppState.deriveConnectionModel(
            snapshot = snapshot,
            notificationsEnabled = notificationsEnabled,
            canPromote = canPromote,
            sdkInt = Build.VERSION.SDK_INT
        )
    }
    val topInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)

    val reducedTransparency = dev.fufi.voiceisland.ui.LocalReducedTransparency.current
    val backgroundModifier = if (reducedTransparency) {
        Modifier.background(colors.background)
    } else {
        Modifier.background(
            Brush.verticalGradient(
                colors = listOf(colors.backgroundWashTop, colors.backgroundWashMid, colors.background)
            )
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .then(backgroundModifier)
            .imePadding()
    ) {
        val useRail = maxWidth >= 600.dp

        val content: @Composable (Modifier) -> Unit = { contentModifier ->
            AnimatedContent(
                targetState = selectedTab to settingsSub,
                transitionSpec = {
                    if (!animationsEnabled) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (fadeIn(tween(210)) + slideInHorizontally(tween(210)) { it / 28 }) togetherWith
                            (fadeOut(tween(170)) + slideOutHorizontally(tween(170)) { -it / 28 })
                    }
                },
                label = "main-content",
                modifier = contentModifier
                    .windowInsetsPadding(topInsets)
            ) { (tab, sub) ->
                when {
                    tab == MainTab.OVERVIEW -> OverviewScreen(
                        snapshot = snapshot,
                        connection = connection,
                        notificationsEnabled = notificationsEnabled,
                        canPromote = canPromote,
                        sdkInt = Build.VERSION.SDK_INT,
                        onStartService = onStartService,
                        onStopService = onStopService,
                        onStartTestCall = onStartTestCall,
                        onToggleTestSpeak = onToggleTestSpeak,
                        onTriggerTestEvent = onTriggerTestEvent,
                        onStopTestCall = onStopTestCall,
                        onToggleMute = onToggleMute,
                        onToggleDeafen = onToggleDeafen,
                        onLeaveCall = onLeaveCall,
                        onOpenNotificationSettings = onOpenNotificationSettings,
                        onOpenLiveUpdateSettings = onOpenLiveUpdateSettings,
                        onOpenPairing = { onSelectTab(MainTab.PAIRING) }
                    )
                    tab == MainTab.PAIRING -> PairingScreen(
                        pairingCode = pairingCode,
                        connection = connection,
                        onCopyCode = onCopyCode,
                        onCopyPluginLink = onCopyPluginLink,
                        onRegenerateCode = onRegenerateCode
                    )
                    sub == SettingsSubScreen.DIAGNOSTICS -> DiagnosticsScreen(
                        snapshot = snapshot,
                        hyperOsInfo = hyperOsInfo,
                        canPromote = canPromote,
                        onBack = onBackFromDiagnostics
                    )
                    else -> SettingsScreen(
                        snapshot = snapshot,
                        appearanceMode = appearanceMode,
                        reducedTransparency = reducedTransparency,
                        experimentalFocusEnabled = experimentalFocus,
                        audioPitchEnabled = audioPitchEnabled,
                        notificationsEnabled = notificationsEnabled,
                        canPromote = canPromote,
                        onChangeAppearance = onChangeAppearance,
                        onToggleReducedTransparency = onToggleReducedTransparency,
                        onToggleExperimentalFocus = onToggleExperimentalFocus,
                        onToggleAudioPitch = onToggleAudioPitch,
                        onOpenLiveUpdateSettings = onOpenLiveUpdateSettings,
                        onOpenNotificationSettings = onOpenNotificationSettings,
                        onOpenBatterySettings = onOpenBatterySettings,
                        onStopService = onStopService,
                        onOpenDiagnostics = onOpenDiagnostics
                    )
                }
            }
        }

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                FloatingGlassRail(
                    selectedTab = selectedTab,
                    onSelect = onSelectTab
                )
                content(Modifier.weight(1f).fillMaxSize())
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                content(Modifier.fillMaxSize())
                FloatingGlassNav(
                    selectedTab = selectedTab,
                    onSelect = onSelectTab,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}
