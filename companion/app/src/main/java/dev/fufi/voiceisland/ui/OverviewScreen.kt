package dev.fufi.voiceisland.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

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
    onToggleTestSpeak: () -> Unit,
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

    // Stumm / Full Mute nur bestätigen, wenn Discord/Service den neuen Status zurückmeldet.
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

        if (snapshot.isTesting) {
            Spacer(modifier = Modifier.height(ViSpacing.md))
            GlassSecondaryButton(
                text = stringResource(
                    if (snapshot.speaking) R.string.overview_test_speak_off else R.string.overview_test_speak_on
                ),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleTestSpeak()
                }
            )
        }

        Spacer(modifier = Modifier.height(ViSpacing.lg))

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
            .glassCard(shape = RoundedCornerShape(ViRadii.card), elevation = 6.dp)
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
            .glassCard(shape = RoundedCornerShape(ViRadii.card), elevation = 4.dp)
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

/**
 * Grüne Apple-Style Sprechlinie:
 * - Im Leerlauf: eine ruhige gerade Linie in Grün (#34C759)
 * - Beim Sprechen: flüssig ausschlagende Waveform-Balken
 * - Bei Stumm: dezentes Grau; bei Full-Mute: sanftes Rot
 */
@Composable
fun VoiceWaveform(
    speaking: Boolean,
    muted: Boolean,
    fullMuted: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiceIslandColors.current
    val animationsEnabled = LocalAnimationsEnabled.current
    val activeColor by animateColorAsState(
        targetValue = when {
            fullMuted -> Color(0xFFFF6B7A)
            muted -> Color(0xFF8E95A2)
            else -> colors.voiceGreen
        },
        animationSpec = tween(durationMillis = if (animationsEnabled) 180 else 0),
        label = "waveform-color"
    )

    val phase = if (speaking && !fullMuted && animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "voice-wave")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1050, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wave-phase"
        )
        value
    } else {
        0f
    }

    Canvas(modifier = modifier) {
        val barCount = 5
        val centerY = size.height / 2f
        val stroke = 3.dp.toPx()

        if (!speaking || fullMuted) {
            // Ruhige gerade Linie wie bei Apple Dynamic Island ohne Sprache
            drawLine(
                color = activeColor,
                start = Offset(stroke, centerY),
                end = Offset(size.width - stroke, centerY),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        } else {
            val step = size.width / barCount
            val maxHalf = (size.height / 2f) - stroke
            val baseWeights = floatArrayOf(0.42f, 0.78f, 1.0f, 0.72f, 0.38f)
            for (i in 0 until barCount) {
                val x = step * i + step / 2f
                val oscillation = if (animationsEnabled) {
                    0.35f + 0.65f * abs(sin(phase + i * 0.95f))
                } else {
                    0.75f
                }
                val halfHeight = (maxHalf * baseWeights[i] * oscillation).coerceAtLeast(stroke / 2f)
                drawLine(
                    color = activeColor,
                    start = Offset(x, centerY - halfHeight),
                    end = Offset(x, centerY + halfHeight),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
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
    var expanded by remember { mutableStateOf(true) }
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

    val statusText = when {
        !hasActiveCall -> stringResource(R.string.overview_no_call_hint)
        mutePending || deafenPending -> stringResource(R.string.overview_pending)
        snapshot.deafened -> stringResource(R.string.overview_audio_disabled)
        snapshot.muted -> stringResource(R.string.overview_mic_muted)
        snapshot.speaking && snapshot.speakingNames.isNotEmpty() ->
            stringResource(R.string.overview_speaking_names, snapshot.speakingNames.joinToString(", "))
        snapshot.speaking -> stringResource(R.string.overview_speaking)
        else -> stringResource(R.string.overview_mic_on)
    }

    val previewPrimary = Color(0xFFF3F4F6)
    val previewSecondary = Color(0xFFAEB5C0)
    val shape = RoundedCornerShape(ViRadii.preview)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation = 14.dp, shape = shape, clip = false)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(colors.previewSurfaceTop, colors.previewSurfaceBottom)))
            .border(width = 1.dp, color = colors.previewBorder, shape = shape)
            .padding(horizontal = ViSpacing.lg, vertical = ViSpacing.lg)
    ) {
        // Kompakte Island-Kopfzeile (Tippen klappt Detailansicht auf/zu)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    enabled = hasActiveCall,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { expanded = !expanded }
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Grüne Linie / animierte Waveform links oben (wie bei Apple)
            Box(
                modifier = Modifier
                    .size(width = 40.dp, height = 36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        when {
                            snapshot.deafened -> Color(0x33FF6B7A)
                            snapshot.muted -> Color(0x26AEB5C0)
                            else -> colors.voiceGreenBg
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                VoiceWaveform(
                    speaking = hasActiveCall && snapshot.speaking,
                    muted = snapshot.muted,
                    fullMuted = snapshot.deafened,
                    modifier = Modifier.size(width = 26.dp, height = 18.dp)
                )
            }

            Spacer(modifier = Modifier.width(ViSpacing.md))

            Column(modifier = Modifier.weight(1f).padding(end = ViSpacing.sm)) {
                Text(
                    text = if (hasActiveCall) snapshot.activeCallTitle else stringResource(R.string.overview_no_call),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                    color = previewPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                        hasActiveCall && snapshot.deafened -> Color(0xFFFF8E99)
                        hasActiveCall && snapshot.speaking && !snapshot.muted -> colors.voiceGreen
                        else -> previewSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (hasActiveCall) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = durationText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum"
                        ),
                        color = previewPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = stringResource(if (expanded) R.string.overview_collapse else R.string.overview_expand),
                        style = MaterialTheme.typography.labelSmall,
                        color = previewSecondary
                    )
                }
            }
        }

        // Aufgeklappte Detail- und Steuerungsansicht
        AnimatedVisibility(
            visible = hasActiveCall && expanded,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(ViSpacing.md))
                HorizontalDivider(thickness = 0.75.dp, color = Color(0x24FFFFFF))
                Spacer(modifier = Modifier.height(ViSpacing.md))

                // Kompakte Info-Zeile: Server · Teilnehmer · Video/Stream · Test/Fallback
                val infoParts = mutableListOf<String>()
                if (snapshot.activeGuildName.isNotBlank()) infoParts.add(snapshot.activeGuildName)
                if (snapshot.memberCount > 0) {
                    infoParts.add(stringResource(R.string.overview_in_call_count, snapshot.memberCount))
                }
                if (snapshot.video) infoParts.add(stringResource(R.string.overview_video))
                if (snapshot.screenShare) infoParts.add(stringResource(R.string.overview_stream))
                if (snapshot.isTesting) infoParts.add(stringResource(R.string.overview_test_label))
                if (snapshot.isFallback) infoParts.add(stringResource(R.string.overview_fallback_label))

                if (infoParts.isNotEmpty()) {
                    Text(
                        text = infoParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = previewSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(ViSpacing.md))
                }

                // Komplett neue, beschriftete Glas-Buttons: Stumm · Full Mute · Verlassen
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ViSpacing.sm)
                ) {
                    IslandActionButton(
                        iconRes = if (snapshot.muted) R.drawable.ic_mic_off else R.drawable.ic_mic,
                        label = stringResource(if (snapshot.muted) R.string.overview_action_unmute else R.string.overview_action_mute),
                        contentDesc = stringResource(if (snapshot.muted) R.string.cd_unmute else R.string.cd_mute),
                        pending = mutePending,
                        backgroundColor = if (snapshot.muted) colors.previewControlActive else colors.previewControl,
                        contentColor = if (snapshot.muted) Color(0xFF17191E) else previewPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = onToggleMute
                    )
                    IslandActionButton(
                        iconRes = if (snapshot.deafened) R.drawable.ic_headset_off else R.drawable.ic_headset,
                        label = stringResource(if (snapshot.deafened) R.string.overview_action_full_unmute else R.string.overview_action_full_mute),
                        contentDesc = stringResource(if (snapshot.deafened) R.string.cd_undeafen else R.string.cd_deafen),
                        pending = deafenPending,
                        backgroundColor = if (snapshot.deafened) Color(0xFFFF6B7A) else colors.previewControl,
                        contentColor = if (snapshot.deafened) Color(0xFF17191E) else previewPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = onToggleDeafen
                    )
                    IslandActionButton(
                        iconRes = R.drawable.ic_call_end,
                        label = stringResource(R.string.overview_action_leave),
                        contentDesc = stringResource(R.string.cd_leave),
                        pending = false,
                        backgroundColor = colors.previewLeave,
                        contentColor = previewPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = onLeave
                    )
                }
            }
        }
    }
}

@Composable
private fun IslandActionButton(
    iconRes: Int,
    label: String,
    contentDesc: String,
    pending: Boolean,
    backgroundColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val animationsEnabled = LocalAnimationsEnabled.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && animationsEnabled) 0.96f else 1f,
        animationSpec = tween(durationMillis = if (animationsEnabled) 110 else 0),
        label = "island-btn-scale"
    )
    val animatedBg by animateColorAsState(
        targetValue = backgroundColor,
        animationSpec = tween(durationMillis = if (animationsEnabled) 170 else 0),
        label = "island-btn-bg"
    )

    Column(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(18.dp))
            .background(animatedBg)
            .border(width = 0.75.dp, color = Color(0x28FFFFFF), shape = RoundedCornerShape(18.dp))
            .semantics {
                contentDescription = contentDesc
                stateDescription = label
            }
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (pending) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = contentColor
            )
        } else {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun GlassSecondaryButton(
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
        label = "secondary-btn-scale"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(ViSpacing.minTouchTarget)
            .scale(scale)
            .glassCard(shape = RoundedCornerShape(ViRadii.button), elevation = 3.dp)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = colors.textPrimary
        )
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
