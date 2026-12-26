package dev.fufi.voiceisland.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.fufi.voiceisland.CallService
import dev.fufi.voiceisland.Protocol
import dev.fufi.voiceisland.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    snapshot: CallService.ServiceSnapshot,
    appearanceMode: AppearanceMode,
    reducedTransparency: Boolean,
    experimentalFocusEnabled: Boolean,
    audioPitchEnabled: Boolean,
    notificationsEnabled: Boolean,
    canPromote: Boolean,
    onChangeAppearance: (AppearanceMode) -> Unit,
    onToggleReducedTransparency: (Boolean) -> Unit,
    onToggleExperimentalFocus: (Boolean) -> Unit,
    onToggleAudioPitch: (Boolean) -> Unit,
    onOpenLiveUpdateSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onStopService: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiceIslandColors.current
    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showLockscreenSheet by remember { mutableStateOf(false) }
    var showBackgroundSheet by remember { mutableStateOf(false) }

    val appearanceValue = when (appearanceMode) {
        AppearanceMode.SYSTEM -> stringResource(R.string.settings_appearance_system)
        AppearanceMode.LIGHT -> stringResource(R.string.settings_appearance_light)
        AppearanceMode.DARK -> stringResource(R.string.settings_appearance_dark)
    }
    val liveValue = when {
        Build.VERSION.SDK_INT < 36 -> "Android < 16"
        !notificationsEnabled -> stringResource(R.string.diag_no)
        canPromote -> stringResource(R.string.status_live_allowed)
        else -> stringResource(R.string.diag_no)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ViSpacing.pageHorizontal)
    ) {
        Spacer(modifier = Modifier.height(ViSpacing.xl))
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(ViSpacing.xl))

        val context = androidx.compose.ui.platform.LocalContext.current
        val prefs = remember(context) { context.getSharedPreferences("floating", 0) }
        var floating by remember { mutableStateOf(prefs.getBoolean("enabled", false) && android.provider.Settings.canDrawOverlays(context)) }
        fun setFloating(enabled: Boolean) {
            floating = enabled
            prefs.edit().putBoolean("enabled", enabled).apply()
            if (CallService.currentSnapshot.running) {
                context.startService(android.content.Intent(context, CallService::class.java).setAction(CallService.ACTION_REFRESH))
            }
        }
        val permission = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
        ) { setFloating(android.provider.Settings.canDrawOverlays(context)) }

        // Gruppierte Einstellungsliste im ruhigen Liquid-Glass-Stil
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .glassCard(shape = RoundedCornerShape(ViRadii.card), elevation = 6.dp)
                .padding(horizontal = ViSpacing.lg, vertical = ViSpacing.xs)
        ) {
            Row(Modifier.fillMaxWidth().padding(vertical = ViSpacing.md), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = ViSpacing.sm)) {
                    Text("Flüssige Island", color = colors.textPrimary, style = MaterialTheme.typography.bodyLarge)
                    Text("Über anderen Apps anzeigen. Tippe auf die Welle für Profile und Anrufsteuerung.",
                        color = colors.textSecondary, style = MaterialTheme.typography.bodyMedium)
                }
                Switch(checked = floating, onCheckedChange = { enabled ->
                    if (!enabled || android.provider.Settings.canDrawOverlays(context)) setFloating(enabled)
                    else {
                        val intent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:" + context.packageName))
                        runCatching { permission.launch(intent) }.onFailure { onOpenBatterySettings() }
                    }
                })
            }
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            SettingsNavRow(
                title = stringResource(R.string.settings_appearance),
                value = appearanceValue,
                onClick = { showAppearanceSheet = true }
            )
            HorizontalDivider(thickness = 1.dp, color = colors.divider)

            SettingsNavRow(
                title = stringResource(R.string.settings_live_updates),
                value = liveValue,
                onClick = {
                    if (Build.VERSION.SDK_INT >= 36) onOpenLiveUpdateSettings() else onOpenNotificationSettings()
                }
            )
            HorizontalDivider(thickness = 1.dp, color = colors.divider)

            SettingsNavRow(
                title = stringResource(R.string.settings_lockscreen),
                value = null,
                onClick = { showLockscreenSheet = true }
            )
            HorizontalDivider(thickness = 1.dp, color = colors.divider)

            SettingsNavRow(
                title = stringResource(R.string.settings_background),
                value = stringResource(
                    if (snapshot.running) R.string.status_service_running else R.string.status_service_stopped
                ),
                onClick = { showBackgroundSheet = true }
            )
            HorizontalDivider(thickness = 1.dp, color = colors.divider)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = ViSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = ViSpacing.md)) {
                    Text(
                        text = stringResource(R.string.settings_fft_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_fft_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = audioPitchEnabled,
                    onCheckedChange = onToggleAudioPitch,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accent,
                        uncheckedThumbColor = colors.textSecondary,
                        uncheckedTrackColor = colors.surface,
                        uncheckedBorderColor = colors.divider
                    )
                )
            }
            HorizontalDivider(thickness = 1.dp, color = colors.divider)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = ViSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = ViSpacing.md)) {
                    Text(
                        text = stringResource(R.string.settings_focus_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_focus_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = experimentalFocusEnabled,
                    onCheckedChange = onToggleExperimentalFocus,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accent,
                        uncheckedThumbColor = colors.textSecondary,
                        uncheckedTrackColor = colors.surface,
                        uncheckedBorderColor = colors.divider
                    )
                )
            }
            HorizontalDivider(thickness = 1.dp, color = colors.divider)

            SettingsNavRow(
                title = stringResource(R.string.settings_diagnostics),
                value = null,
                onClick = onOpenDiagnostics
            )
        }

        Spacer(modifier = Modifier.height(ViSpacing.xxl))
        Text(
            text = "Voice Island 0.7.0",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(ViSpacing.navBottomReserve))
    }

    if (showAppearanceSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAppearanceSheet = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = ViRadii.dialog, topEnd = ViRadii.dialog),
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ViSpacing.pageHorizontal)
                    .padding(bottom = ViSpacing.xxl)
            ) {
                Text(
                    text = stringResource(R.string.settings_appearance),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(ViSpacing.md))

                listOf(
                    AppearanceMode.SYSTEM to R.string.settings_appearance_system,
                    AppearanceMode.LIGHT to R.string.settings_appearance_light,
                    AppearanceMode.DARK to R.string.settings_appearance_dark
                ).forEach { (mode, labelRes) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(ViSpacing.minRowHeight)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.RadioButton) { onChangeAppearance(mode) }
                            .padding(horizontal = ViSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = appearanceMode == mode,
                            onClick = { onChangeAppearance(mode) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = colors.accent,
                                unselectedColor = colors.textSecondary
                            )
                        )
                        Spacer(modifier = Modifier.width(ViSpacing.sm))
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(ViSpacing.sm))
                HorizontalDivider(thickness = 1.dp, color = colors.divider)
                Spacer(modifier = Modifier.height(ViSpacing.sm))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = ViSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = ViSpacing.md)) {
                        Text(
                            text = stringResource(R.string.settings_reduced_transparency),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_reduced_transparency_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                    Switch(
                        checked = reducedTransparency,
                        onCheckedChange = onToggleReducedTransparency,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onAccent,
                            checkedTrackColor = colors.accent,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.surface,
                            uncheckedBorderColor = colors.divider
                        )
                    )
                }
            }
        }
    }

    if (showLockscreenSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showLockscreenSheet = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = ViRadii.dialog, topEnd = ViRadii.dialog),
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ViSpacing.pageHorizontal)
                    .padding(bottom = ViSpacing.xxl)
            ) {
                Text(
                    text = stringResource(R.string.settings_lockscreen),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(ViSpacing.md))
                Text(
                    text = stringResource(R.string.settings_lockscreen_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(ViSpacing.lg))
                PrimaryActionButton(
                    text = stringResource(R.string.settings_open_android),
                    onClick = {
                        showLockscreenSheet = false
                        onOpenNotificationSettings()
                    }
                )
            }
        }
    }

    if (showBackgroundSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showBackgroundSheet = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = ViRadii.dialog, topEnd = ViRadii.dialog),
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ViSpacing.pageHorizontal)
                    .padding(bottom = ViSpacing.xxl)
            ) {
                Text(
                    text = stringResource(R.string.settings_background),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(ViSpacing.md))
                Text(
                    text = stringResource(R.string.settings_background_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(ViSpacing.lg))
                PrimaryActionButton(
                    text = stringResource(R.string.settings_battery_open),
                    onClick = {
                        showBackgroundSheet = false
                        onOpenBatterySettings()
                    }
                )
                if (snapshot.running) {
                    Spacer(modifier = Modifier.height(ViSpacing.md))
                    Text(
                        text = stringResource(R.string.settings_stop_consequence),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                    TextButton(
                        onClick = {
                            showBackgroundSheet = false
                            onStopService()
                        },
                        modifier = Modifier.height(ViSpacing.minTouchTarget)
                    ) {
                        Text(
                            text = stringResource(R.string.overview_stop_service),
                            color = colors.error,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    value: String?,
    onClick: () -> Unit
) {
    val colors = LocalVoiceIslandColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ViSpacing.minRowHeight)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = ViSpacing.md)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (value != null) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(ViSpacing.xs))
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun DiagnosticsScreen(
    snapshot: CallService.ServiceSnapshot,
    hyperOsInfo: String,
    canPromote: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiceIslandColors.current
    val yes = stringResource(R.string.diag_yes)
    val no = stringResource(R.string.diag_no)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ViSpacing.pageHorizontal)
    ) {
        Spacer(modifier = Modifier.height(ViSpacing.md))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(ViSpacing.minTouchTarget)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.cd_back),
                    tint = colors.textPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(ViSpacing.xs))
            Text(
                text = stringResource(R.string.diag_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )
        }

        Spacer(modifier = Modifier.height(ViSpacing.xl))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .glassCard(shape = RoundedCornerShape(ViRadii.card), elevation = 6.dp)
                .padding(horizontal = ViSpacing.lg, vertical = ViSpacing.sm)
        ) {
            DiagRow(stringResource(R.string.diag_device), "${Build.MANUFACTURER} ${Build.MODEL}")
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            DiagRow(stringResource(R.string.diag_android), "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            DiagRow(stringResource(R.string.diag_hyperos), hyperOsInfo.ifEmpty { stringResource(R.string.diag_not_detected) })
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            DiagRow(stringResource(R.string.diag_port), "127.0.0.1:${Protocol.DEFAULT_PORT}")
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            DiagRow(
                stringResource(R.string.diag_fft),
                stringResource(if (snapshot.usingRealFft) R.string.diag_fft_active else R.string.diag_fft_fallback)
            )
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            DiagRow(stringResource(R.string.diag_members), "${snapshot.memberCount}")
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            DiagRow(stringResource(R.string.diag_can_promote), if (canPromote) yes else no)
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            DiagRow(stringResource(R.string.diag_promotable), snapshot.hasPromotableCharacteristics?.let { if (it) yes else no } ?: "—")
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            DiagRow(stringResource(R.string.diag_promoted_flag), snapshot.isFlagPromotedOngoing?.let { if (it) yes else no } ?: "—")
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            DiagRow(
                stringResource(R.string.diag_last_error),
                snapshot.lastError.ifEmpty { stringResource(R.string.diag_none) }
            )
        }

        Spacer(modifier = Modifier.height(ViSpacing.md))
        Text(
            text = stringResource(R.string.diag_token_note),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(ViSpacing.navBottomReserve))
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    val colors = LocalVoiceIslandColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = ViSpacing.md)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary
        )
    }
}
