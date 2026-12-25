package dev.fufi.voiceisland.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.fufi.voiceisland.CallService
import dev.fufi.voiceisland.R
import kotlinx.coroutines.delay

@Composable
fun OverviewScreen(
    snapshot: CallService.ServiceSnapshot,
    connection: ConnectionUiModel,
    notificationsEnabled: Boolean,
    canPromote: Boolean,
    sdkInt: Int,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onStartTestCall: () -> Unit,
    onStopTestCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleDeafen: () -> Unit,
    onLeaveCall: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenLiveUpdateSettings: () -> Unit,
    onOpenPairing: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiceIslandColors.current
    val haptic = LocalHapticFeedback.current
    var pendingMuteTarget by remember { mutableStateOf<Boolean?>(null) }
    var pendingDeafenTarget by remember { mutableStateOf<Boolean?>(null) }

    // Mute/Deafen nur bestätigen, wenn Discord/Service den neuen Status zurückmeldet.
    LaunchedEffect(snapshot.muted, snapshot.activeCallTitle) {
        if (pendingMuteTarget != null && (snapshot.muted == pendingMuteTarget || snapshot.activeCallTitle.isEmpty())) {
            pendingMuteTarget = null
        }
    }
    LaunchedEffect(snapshot.deafened, snapshot.activeCallTitle) {
        if (pendingDeafenTarget != null && (snapshot.deafened == pendingDeafenTarget || snapshot.activeCallTitle.isEmpty())) {
            pendingDeafenTarget = null
        }
    }
    LaunchedEffect(pendingMuteTarget) {
        if (pendingMuteTarget != null) {
            delay(3000)
            pendingMuteTarget = null
        }
    }
    LaunchedEffect(pendingDeafenTarget) {
        if (pendingDeafenTarget != null) {
            delay(3000)
            pendingDeafenTarget = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ViSpacing.pageHorizontal)
    ) {
        Spacer(modifier = Modifier.height(ViSpacing.xl))
        Text(
            text = stringResource(R.string.overview_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(ViSpacing.xl))

        ConnectionStatus(
            snapshot = snapshot,
            connection = connection,
            notificationsEnabled = notificationsEnabled,
            canPromote = canPromote,
            sdkInt = sdkInt
        )

        // Gezielter Hinweis nur bei fehlender Berechtigung (nicht alle Optionen auf einmal).
        if (connection.permissionIssue != null) {
            Spacer(modifier = Modifier.height(ViSpacing.md))
            PermissionBanner(
                issue = connection.permissionIssue,
                onAction = {
                    when (connection.permissionIssue) {
                        PermissionIssue.NOTIFICATIONS_BLOCKED -> onOpenNotificationSettings()
                        PermissionIssue.LIVE_UPDATES_DENIED -> onOpenLiveUpdateSettings()
                    }
                }
            )
        } else if (snapshot.running && !snapshot.connected) {
            Spacer(modifier = Modifier.height(ViSpacing.md))
            Text(
                text = stringResource(R.string.overview_hint_disconnected),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }

        Spacer(modifier = Modifier.height(ViSpacing.xxl))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.overview_preview_heading),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Text(
                text = stringResource(R.string.overview_preview_tag),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
        }
        Spacer(modifier = Modifier.height(ViSpacing.md))

        CallPreview(
            snapshot = snapshot,
            mutePending = pendingMuteTarget != null,
            deafenPending = pendingDeafenTarget != null,
            onToggleMute = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (!snapshot.isTesting && snapshot.activeCallTitle.isNotEmpty()) {
                    pendingMuteTarget = !snapshot.muted
                }
                onToggleMute()
            },
            onToggleDeafen = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (!snapshot.isTesting && snapshot.activeCallTitle.isNotEmpty()) {
                    pendingDeafenTarget = !snapshot.deafened
                }
                onToggleDeafen()
            },
            onLeave = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onLeaveCall()
            }
        )

        Spacer(modifier = Modifier.height(ViSpacing.sm))
        Text(
            text = stringResource(R.string.overview_preview_disclaimer),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary
        )

        Spacer(modifier = Modifier.height(ViSpacing.xxl))

        // Eine klare primäre Aktion pro Ansicht.
        val primaryLabel = when {
            !snapshot.running -> stringResource(R.string.overview_start_service)
            snapshot.isTesting -> stringResource(R.string.overview_stop_test)
            else -> stringResource(R.string.overview_start_test)
        }
        val primaryAction: () -> Unit = when {
            !snapshot.running -> onStartService
            snapshot.isTesting -> onStopTestCall
            else -> onStartTestCall
        }

        PrimaryActionButton(
            text = primaryLabel,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                primaryAction()
            }
        )

        Spacer(modifier = Modifier.height(ViSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            if (snapshot.running && !snapshot.connected) {
                TextButton(
                    onClick = onOpenPairing,
                    modifier = Modifier.height(ViSpacing.minTouchTarget)
                ) {
                    Text(
                        text = stringResource(R.string.nav_pairing),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.accent
                    )
                }
                Spacer(modifier = Modifier.width(ViSpacing.sm))
            }
            if (snapshot.running) {
                TextButton(
                    onClick = onStopService,
                    modifier = Modifier.height(ViSpacing.minTouchTarget)
                ) {
                    Text(
                        text = stringResource(R.string.overview_stop_service),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(ViSpacing.navBottomReserve))
    }
}

@Composable
fun ConnectionStatus(
    snapshot: CallService.ServiceSnapshot,
    connection: ConnectionUiModel,
    notificationsEnabled: Boolean,
    canPromote: Boolean,
    sdkInt: Int,
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiceIslandColors.current
    val dotColor = when (connection.tone) {
        StatusTone.SUCCESS -> colors.success
        StatusTone.ERROR -> colors.error
        StatusTone.WARNING -> colors.warning
        StatusTone.NEUTRAL -> colors.textSecondary
    }
    val liveLabel = when {
        sdkInt < 36 -> stringResource(R.string.status_live_unsupported)
        !notificationsEnabled -> stringResource(R.string.status_notif_denied)
        canPromote -> stringResource(R.string.status_live_allowed)
        else -> stringResource(R.string.status_live_denied)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ViRadii.card))
            .background(colors.surface)
            .padding(horizontal = ViSpacing.lg, vertical = ViSpacing.lg)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics(mergeDescendants = true) {}
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(ViSpacing.md))
            Text(
                text = connection.headline,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(ViSpacing.md))
        HorizontalDivider(thickness = 1.dp, color = colors.divider)
        Spacer(modifier = Modifier.height(ViSpacing.md))

        StatusKeyValueRow(
            label = stringResource(R.string.settings_background),
            value = stringResource(
                if (snapshot.running) R.string.status_service_running else R.string.status_service_stopped
            ),
            valueColor = if (snapshot.running) colors.textPrimary else colors.textSecondary
        )
        Spacer(modifier = Modifier.height(ViSpacing.sm))
        StatusKeyValueRow(
            label = stringResource(R.string.settings_live_updates),
            value = liveLabel,
            valueColor = if (sdkInt >= 36 && canPromote && notificationsEnabled) colors.success else colors.textSecondary
        )
    }
}

@Composable
private fun StatusKeyValueRow(label: String, value: String, valueColor: Color) {
    val colors = LocalVoiceIslandColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(end = ViSpacing.md)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PermissionBanner(
    issue: PermissionIssue,
    onAction: () -> Unit
) {
    val colors = LocalVoiceIslandColors.current
    val message = when (issue) {
        PermissionIssue.NOTIFICATIONS_BLOCKED -> stringResource(R.string.status_notif_denied)
        PermissionIssue.LIVE_UPDATES_DENIED -> stringResource(R.string.status_live_denied)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ViRadii.card))
            .background(colors.surface)
            .padding(horizontal = ViSpacing.lg, vertical = ViSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.error,
            modifier = Modifier
                .weight(1f)
                .padding(end = ViSpacing.sm)
        )
        TextButton(
            onClick = onAction,
            modifier = Modifier.height(ViSpacing.minTouchTarget)
        ) {
            Text(
                text = stringResource(R.string.overview_open_settings),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.accent
            )
        }
    }
}

@Composable
fun CallPreview(
    snapshot: CallService.ServiceSnapshot,
    mutePending: Boolean,
    deafenPending: Boolean,
    onToggleMute: () -> Unit,
    onToggleDeafen: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiceIslandColors.current
    val hasActiveCall = snapshot.activeCallTitle.isNotEmpty()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(hasActiveCall, snapshot.startedAt) {
        if (!hasActiveCall || snapshot.startedAt <= 0L) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val durationText = if (hasActiveCall) {
        AppState.formatElapsedDuration(snapshot.startedAt, nowMs)
    } else {
        "00:00"
    }

    val audioStatus = when {
        !hasActiveCall -> stringResource(R.string.overview_no_call_hint)
        mutePending || deafenPending -> stringResource(R.string.overview_pending)
        snapshot.deafened -> stringResource(R.string.overview_audio_disabled)
        snapshot.muted -> stringResource(R.string.overview_mic_muted)
        else -> stringResource(R.string.overview_mic_on)
    }

    val previewPrimary = Color(0xFFF3F4F6)
    val previewSecondary = Color(0xFFAEB5C0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ViRadii.preview))
            .background(colors.previewSurface)
            .padding(horizontal = ViSpacing.lg, vertical = ViSpacing.lg)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = ViSpacing.md)) {
                Text(
                    text = if (hasActiveCall) snapshot.activeCallTitle else stringResource(R.string.overview_no_call),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                    color = previewPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append(audioStatus)
                        if (hasActiveCall && snapshot.isTesting) {
                            append(" · ")
                            append(stringResource(R.string.overview_test_label))
                        } else if (hasActiveCall && snapshot.isFallback) {
                            append(" · ")
                            append(stringResource(R.string.overview_fallback_label))
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = previewSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (hasActiveCall) {
                Text(
                    text = durationText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    ),
                    color = previewPrimary,
                    maxLines = 1
                )
            }
        }

        if (hasActiveCall) {
            Spacer(modifier = Modifier.height(ViSpacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ViSpacing.md, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundCallControl(
                    iconRes = if (snapshot.muted) R.drawable.ic_mic_off else R.drawable.ic_mic,
                    label = stringResource(if (snapshot.muted) R.string.cd_unmute else R.string.cd_mute),
                    stateText = stringResource(if (snapshot.muted) R.string.overview_mic_muted else R.string.overview_mic_on),
                    active = snapshot.muted,
                    pending = mutePending,
                    backgroundColor = if (snapshot.muted) Color(0xFFE6E9F2) else colors.previewControl,
                    iconTint = if (snapshot.muted) Color(0xFF17191E) else previewPrimary,
                    onClick = onToggleMute
                )
                RoundCallControl(
                    iconRes = if (snapshot.deafened) R.drawable.ic_headset_off else R.drawable.ic_headset,
                    label = stringResource(if (snapshot.deafened) R.string.cd_undeafen else R.string.cd_deafen),
                    stateText = stringResource(if (snapshot.deafened) R.string.overview_audio_disabled else R.string.overview_mic_on),
                    active = snapshot.deafened,
                    pending = deafenPending,
                    backgroundColor = if (snapshot.deafened) Color(0xFFE6E9F2) else colors.previewControl,
                    iconTint = if (snapshot.deafened) Color(0xFF17191E) else previewPrimary,
                    onClick = onToggleDeafen
                )
                RoundCallControl(
                    iconRes = R.drawable.ic_call_end,
                    label = stringResource(R.string.cd_leave),
                    stateText = null,
                    active = false,
                    pending = false,
                    backgroundColor = colors.previewLeave,
                    iconTint = previewPrimary,
                    onClick = onLeave
                )
            }
        }
    }
}

@Composable
private fun RoundCallControl(
    iconRes: Int,
    label: String,
    stateText: String?,
    active: Boolean,
    pending: Boolean,
    backgroundColor: Color,
    iconTint: Color,
    onClick: () -> Unit
) {
    val animationsEnabled = LocalAnimationsEnabled.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && animationsEnabled) 0.96f else 1f,
        animationSpec = tween(durationMillis = if (animationsEnabled) 110 else 0),
        label = "control-scale"
    )
    val animatedBg by animateColorAsState(
        targetValue = backgroundColor,
        animationSpec = tween(durationMillis = if (animationsEnabled) 170 else 0),
        label = "control-bg"
    )

    Box(
        modifier = Modifier
            .size(ViSpacing.minTouchTarget)
            .scale(scale)
            .clip(CircleShape)
            .background(animatedBg)
            .semantics {
                contentDescription = label
                if (stateText != null) stateDescription = stateText
            }
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (pending) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = iconTint
            )
        } else {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiceIslandColors.current
    val animationsEnabled = LocalAnimationsEnabled.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && animationsEnabled) 0.97f else 1f,
        animationSpec = tween(durationMillis = if (animationsEnabled) 110 else 0),
        label = "primary-btn-scale"
    )

    Button(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(ViRadii.button),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accent,
            contentColor = colors.onAccent
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .scale(scale)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
        )
    }
}
