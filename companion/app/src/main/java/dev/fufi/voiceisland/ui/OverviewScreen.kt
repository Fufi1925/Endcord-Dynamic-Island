package dev.fufi.voiceisland.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.fufi.voiceisland.AudioLevelMonitor
import dev.fufi.voiceisland.AvatarLoader
import dev.fufi.voiceisland.CallService
import dev.fufi.voiceisland.R
import dev.fufi.voiceisland.VoiceIslandSpec
import kotlinx.coroutines.delay
import kotlin.math.abs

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
    onTriggerTestEvent: () -> Unit,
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
    LaunchedEffect(snapshot.selfMuted, snapshot.activeCallTitle) {
        if (pendingMuteTarget != null && (snapshot.selfMuted == pendingMuteTarget || snapshot.activeCallTitle.isEmpty())) {
            pendingMuteTarget = null
        }
    }
    LaunchedEffect(snapshot.selfDeafened, snapshot.activeCallTitle) {
        if (pendingDeafenTarget != null && (snapshot.selfDeafened == pendingDeafenTarget || snapshot.activeCallTitle.isEmpty())) {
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
        } else if (snapshot.running && !snapshot.connected && !snapshot.isTesting) {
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
                    pendingMuteTarget = !snapshot.selfMuted
                }
                onToggleMute()
            },
            onToggleDeafen = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (!snapshot.isTesting && snapshot.activeCallTitle.isNotEmpty()) {
                    pendingDeafenTarget = !snapshot.selfDeafened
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ViSpacing.sm)
            ) {
                GlassSecondaryButton(
                    text = stringResource(
                        if (snapshot.speaking) R.string.overview_test_speak_off else R.string.overview_test_speak_on
                    ),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleTestSpeak()
                    }
                )
                GlassSecondaryButton(
                    text = stringResource(R.string.overview_test_event),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTriggerTestEvent()
                    }
                )
            }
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
            if (snapshot.running && !snapshot.connected && !snapshot.isTesting) {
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

        Spacer(modifier = Modifier.height(ViSpacing.xl))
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
 * Apple-Style 6-Pillen-Wellenform mit echten 60 FPS (Choreographer withFrameNanos):
 * - Niemand spricht: 6 ganz feine, ruhige WEISSE Mini-Pillen (#FFFFFF)
 * - Jemand spricht: 6 flüssige GRÜNE Pillen (#34C759) — nutzt echte FFT-Pegel wenn aktiv,
 *   sonst butterweiche 60-FPS-Synthese mit organischer Glockenkurve
 * - Stumm (Ruhe): dezentes Grau (#9CA3AF)
 * - Full-Mute: sanftes Rot (#FF6B7A)
 */
@Composable
fun VoiceWaveform(
    speaking: Boolean,
    muted: Boolean,
    fullMuted: Boolean,
    remoteSpeech: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiceIslandColors.current
    val animationsEnabled = LocalAnimationsEnabled.current
    val isActiveWave = speaking && !fullMuted
    val activeColor by animateColorAsState(
        targetValue = when {
            fullMuted -> Color(0xFFFF6B7A)
            isActiveWave -> colors.voiceGreen
            muted -> Color(0xFF9CA3AF)
            else -> Color(0xFFFFFFFF)
        },
        animationSpec = tween(durationMillis = if (animationsEnabled) 160 else 0),
        label = "waveform-color"
    )

    var frameTimeSec by remember { mutableDoubleStateOf(0.0) }
    val context = LocalContext.current
    val monitor = remember(context) { AudioLevelMonitor(context) }
    val measure = isActiveWave && remoteSpeech && animationsEnabled
    LifecycleResumeEffect(measure) {
        if (measure && CallService.isAudioPitchEnabled(context)) monitor.start()
        onPauseOrDispose { monitor.stop() }
    }
    LaunchedEffect(isActiveWave, animationsEnabled) {
        if (!isActiveWave || !animationsEnabled) {
            frameTimeSec = 0.0
            return@LaunchedEffect
        }
        val startNanos = System.nanoTime()
        while (true) {
            withFrameNanos { now ->
                frameTimeSec = (now - startNanos) / 1_000_000_000.0
            }
        }
    }

    val time = frameTimeSec
    val targetLevels = when {
        !isActiveWave -> listOf(0f, 0f, 0f, 0f, 0f, 0f)
        measure && monitor.isActive && monitor.hasSignal -> monitor.lastLevels.toList()
        else -> VoiceIslandSpec.synthesizeSpeechBands(timeSec = time, speakerCount = 1, fullMuted = false)
    }

    Canvas(modifier = modifier) {
        val barCount = 6
        val centerY = size.height / 2f
        val stroke = 2.6.dp.toPx()
        val step = size.width / barCount
        val maxHalf = (size.height / 2f) - stroke

        for (i in 0 until barCount) {
            val x = step * i + step / 2f
            val level = if (isActiveWave) targetLevels.getOrNull(i)?.coerceIn(0f, 1f) ?: 0.12f else 0f
            // In Ruhe: 6 feine Apple-Mini-Pillen (sehr dezent und sauber zentriert)
            val halfHeight = if (isActiveWave) {
                (maxHalf * level).coerceAtLeast(stroke * 0.45f)
            } else {
                stroke * 0.35f
            }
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
    var expanded by remember(snapshot.activeChannelId) { mutableStateOf(true) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(hasActiveCall, snapshot.startedAt, snapshot.lastEvent) {
        if (!hasActiveCall) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(500L)
        }
    }

    val durationText = if (hasActiveCall) {
        AppState.formatElapsedDuration(snapshot.startedAt, nowMs)
    } else {
        "00:00"
    }

    val eventBanner = remember(snapshot.lastEvent, nowMs) {
        VoiceIslandSpec.formatCallEventBanner(snapshot.lastEvent, nowMs)
    }

    // Ruhiger Status ohne „Spricht“-Text; Join/Leave-Event hat kurz Vorrang!
    val statusText = when {
        !hasActiveCall -> stringResource(R.string.overview_no_call_hint)
        eventBanner != null -> eventBanner
        mutePending || deafenPending -> stringResource(R.string.overview_pending)
        snapshot.deafened -> stringResource(R.string.overview_audio_disabled)
        snapshot.muted -> stringResource(R.string.overview_mic_muted)
        else -> stringResource(R.string.overview_mic_on)
    }

    val previewPrimary = Color(0xFFF3F4F6)
    val previewSecondary = Color(0xFFAEB5C0)
    val shape = RoundedCornerShape(ViRadii.preview)
    val waveChipBg = when {
        snapshot.deafened -> Color(0x33FF6B7A)
        hasActiveCall && snapshot.speaking && !snapshot.deafened -> colors.voiceGreenBg
        else -> Color(0x18FFFFFF)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation = 14.dp, shape = shape, clip = false)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(colors.previewSurfaceTop, colors.previewSurfaceBottom)))
            .border(width = 1.dp, color = colors.previewBorder, shape = shape)
            .padding(horizontal = ViSpacing.lg, vertical = ViSpacing.lg)
    ) {
        // Kompakte Island-Kopfzeile (identische 60-FPS-Apple-Wellenform)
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
            Box(
                modifier = Modifier
                    .size(width = 46.dp, height = 36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(waveChipBg),
                contentAlignment = Alignment.Center
            ) {
                VoiceWaveform(
                    speaking = hasActiveCall && snapshot.speaking,
                    muted = snapshot.muted,
                    fullMuted = snapshot.deafened,
                    remoteSpeech = !snapshot.selfSpeaking && !snapshot.isTesting,
                    modifier = Modifier.size(width = 32.dp, height = 20.dp)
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
                    modifier = if (eventBanner == null) Modifier else Modifier
                        .background(if (snapshot.lastEvent?.type == "join") Color(0x2227DB92) else Color(0x22FFAB60), RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    style = if (eventBanner == null) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.labelMedium,
                    color = when {
                        eventBanner != null && snapshot.lastEvent?.type == "join" -> colors.voiceGreen
                        eventBanner != null && snapshot.lastEvent?.type == "leave" -> Color(0xFFFFB070)
                        hasActiveCall && snapshot.deafened -> Color(0xFFFF8E99)
                        else -> previewSecondary
                    },
                    maxLines = if (eventBanner != null) 2 else 1,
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

        // Aufgeklappte Ansicht mit Profilbildern, Stumm/Full-Mute neben jedem Avatar & Buttons
        AnimatedVisibility(
            visible = hasActiveCall && expanded,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(8.dp))

                val infoParts = mutableListOf<String>()
                if (snapshot.activeGuildName.isNotBlank() && !snapshot.activeCallTitle.endsWith(" · " + snapshot.activeGuildName)) infoParts.add(snapshot.activeGuildName)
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
                    Spacer(modifier = Modifier.height(ViSpacing.sm))
                }

                // Profilbilder + Status (Stumm / Full-Mute direkt neben dem Profilbild)
                if (snapshot.members.isNotEmpty()) {
                    ParticipantGrid(snapshot.members, snapshot.memberCount)
                    Spacer(Modifier.height(10.dp))
                }

                // Beschriftete Glas-Buttons: Verlassen · Stumm · Full Mute
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ViSpacing.sm)
                ) {
                    IslandActionButton(
                        iconRes = R.drawable.ic_call_end,
                        label = stringResource(R.string.overview_action_leave),
                        contentDesc = stringResource(R.string.cd_leave),
                        pending = false,
                        backgroundColor = Color(0xFFC22E4A),
                        contentColor = previewPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = onLeave
                    )
                    IslandActionButton(
                        iconRes = if (snapshot.selfMuted) R.drawable.ic_mic_off else R.drawable.ic_mic,
                        label = stringResource(if (snapshot.selfMuted) R.string.overview_action_unmute else R.string.overview_action_mute),
                        contentDesc = stringResource(if (snapshot.selfMuted) R.string.cd_unmute else R.string.cd_mute),
                        pending = mutePending,
                        backgroundColor = if (snapshot.selfMuted) colors.previewControlActive else Color(0xFF245BCC),
                        contentColor = if (snapshot.selfMuted) Color(0xFF17191E) else previewPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = onToggleMute
                    )
                    IslandActionButton(
                        iconRes = if (snapshot.selfDeafened) R.drawable.ic_headset_off else R.drawable.ic_headset,
                        label = stringResource(if (snapshot.selfDeafened) R.string.overview_action_full_unmute else R.string.overview_action_full_mute),
                        contentDesc = stringResource(if (snapshot.selfDeafened) R.string.cd_undeafen else R.string.cd_deafen),
                        pending = deafenPending,
                        backgroundColor = if (snapshot.selfDeafened) Color(0xFFFF6B7A) else Color(0xFF6543BD),
                        contentColor = if (snapshot.selfDeafened) Color(0xFF17191E) else previewPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = onToggleDeafen
                    )
                }
            }
        }
    }
}

private val AVATAR_PALETTE = listOf(
    Color(0xFF4654B8),
    Color(0xFF2B6F5E),
    Color(0xFF7B4F8F),
    Color(0xFF8C5B32),
    Color(0xFF3E6A8F),
    Color(0xFF6B5B95)
)

@Composable
private fun MemberAvatar(
    member: VoiceIslandSpec.CallMember,
    size: Dp = 32.dp
) {
    val colors = LocalVoiceIslandColors.current
    var bitmap by remember(member.avatarUrl) { mutableStateOf(AvatarLoader.cached(member.avatarUrl)) }
    LaunchedEffect(member.avatarUrl) {
        if (member.avatarUrl.isNotEmpty() && bitmap == null) {
            AvatarLoader.load(member.avatarUrl) { loaded -> bitmap = loaded }
        }
    }
    val ringColor by animateColorAsState(when {
        member.soundboard -> Color(0xFF429BFF)
        member.deafened -> Color(0xFFFF6B7A)
        member.speaking -> colors.voiceGreen
        else -> Color(0x33FFFFFF)
    }, tween(150), label = "participant-ring")
    val active = member.soundboard || member.speaking
    val fallbackBg = AVATAR_PALETTE[Math.floorMod(member.name.hashCode(), AVATAR_PALETTE.size)]
    val initial = member.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    Box(
        modifier = Modifier
            .size(size)
            .background(ringColor.copy(alpha = if (active) .3f else 0f), CircleShape)
            .padding(2.dp)
            .border(width = if (active) 2.dp else 1.dp, color = ringColor, shape = CircleShape)
            .padding(2.dp)
            .clip(CircleShape)
            .background(fallbackBg),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = member.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        } else {
            Text(
                text = initial,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
        }
    }
}

@Composable
private fun ParticipantGrid(members: List<VoiceIslandSpec.CallMember>, total: Int) {
    val visible = members.take(8)
    val extra = total - visible.size
    val columns = if (visible.size > 4) (visible.size + 1) / 2 else visible.size
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Color(0x18000000)).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        visible.chunked(columns.coerceAtLeast(1)).forEachIndexed { index, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically) {
                row.forEach { member ->
                    Column(Modifier.weight(1f, fill = false).width(62.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                            MemberAvatar(member, 40.dp)
                            if (member.deafened || member.muted) {
                                Icon(
                                    painterResource(if (member.deafened) R.drawable.ic_headset_off else R.drawable.ic_mic_off),
                                    stringResource(if (member.deafened) R.string.overview_audio_disabled else R.string.overview_mic_muted),
                                    Modifier.align(Alignment.BottomEnd).size(19.dp)
                                        .background(if (member.deafened) Color(0xFFBD3656) else Color(0xFF384457), CircleShape)
                                        .padding(3.dp),
                                    tint = Color.White
                                )
                            }
                        }
                        Text(member.name, color = Color.White, style = MaterialTheme.typography.labelSmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val detail = when {
                            member.soundboard -> "Soundboard"
                            member.screenShare -> stringResource(R.string.overview_stream)
                            member.video -> stringResource(R.string.overview_video)
                            else -> null
                        }
                        if (detail != null) Text(detail, color = Color(0xFF91CCFF), fontSize = 10.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (extra > 0 && index == 1) {
                    Text("+$extra", color = Color(0xFFDCE7FF), style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.background(Color(0x334D88FF), CircleShape).padding(6.dp))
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
