package dev.fufi.voiceisland.ui

import androidx.compose.foundation.background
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.fufi.voiceisland.R
import kotlinx.coroutines.delay

@Composable
fun PairingScreen(
    pairingCode: String,
    connection: ConnectionUiModel,
    onCopyCode: () -> Unit,
    onCopyPluginLink: () -> Unit,
    onRegenerateCode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiceIslandColors.current
    val haptic = LocalHapticFeedback.current
    var revealed by remember { mutableStateOf(false) }
    var codeCopied by remember { mutableStateOf(false) }
    var linkCopied by remember { mutableStateOf(false) }
    var confirmRegen by remember { mutableStateOf(false) }

    LaunchedEffect(codeCopied) {
        if (codeCopied) {
            delay(2200L)
            codeCopied = false
        }
    }
    LaunchedEffect(linkCopied) {
        if (linkCopied) {
            delay(2200L)
            linkCopied = false
        }
    }

    val dotColor = when (connection.tone) {
        StatusTone.SUCCESS -> colors.success
        StatusTone.ERROR -> colors.error
        StatusTone.WARNING -> colors.warning
        StatusTone.NEUTRAL -> colors.textSecondary
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ViSpacing.pageHorizontal)
    ) {
        Spacer(modifier = Modifier.height(ViSpacing.xl))
        Text(
            text = stringResource(R.string.pairing_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(ViSpacing.xs))
        Text(
            text = stringResource(R.string.pairing_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(ViSpacing.xl))

        // Live-Verbindungsstatus
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ViRadii.card))
                .background(colors.surface)
                .padding(horizontal = ViSpacing.lg, vertical = ViSpacing.md),
            verticalAlignment = Alignment.CenterVertically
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
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary
            )
        }

        Spacer(modifier = Modifier.height(ViSpacing.md))

        // Kopplungscode-Block (standardmäßig maskiert)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ViRadii.card))
                .background(colors.surface)
                .padding(ViSpacing.lg)
        ) {
            Text(
                text = stringResource(R.string.pairing_code_label),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(ViSpacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = AppState.maskPairingCode(pairingCode, revealed),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium
                    ),
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f).padding(end = ViSpacing.sm)
                )
                IconButton(
                    onClick = { revealed = !revealed },
                    modifier = Modifier.size(ViSpacing.minTouchTarget)
                ) {
                    Icon(
                        painter = painterResource(if (revealed) R.drawable.ic_eye_off else R.drawable.ic_eye),
                        contentDescription = stringResource(
                            if (revealed) R.string.cd_hide_code else R.string.cd_show_code
                        ),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(ViSpacing.lg))

            PrimaryActionButton(
                text = stringResource(if (codeCopied) R.string.pairing_copied else R.string.pairing_copy_code),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCopyCode()
                    codeCopied = true
                }
            )
        }

        Spacer(modifier = Modifier.height(ViSpacing.xxl))

        // Drei knappe nummerierte Schritte
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ViRadii.card))
                .background(colors.surface)
                .padding(horizontal = ViSpacing.lg, vertical = ViSpacing.md)
        ) {
            StepRow(stringResource(R.string.pairing_step_1))
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            StepRow(stringResource(R.string.pairing_step_2))
            HorizontalDivider(thickness = 1.dp, color = colors.divider)
            StepRow(stringResource(R.string.pairing_step_3))
        }

        Spacer(modifier = Modifier.height(ViSpacing.lg))

        // Sekundäre Aktionen
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(
                onClick = {
                    onCopyPluginLink()
                    linkCopied = true
                },
                modifier = Modifier.height(ViSpacing.minTouchTarget)
            ) {
                Text(
                    text = stringResource(
                        if (linkCopied) R.string.pairing_link_copied else R.string.pairing_copy_link
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.accent
                )
            }
            TextButton(
                onClick = { confirmRegen = true },
                modifier = Modifier.height(ViSpacing.minTouchTarget)
            ) {
                Text(
                    text = stringResource(R.string.pairing_regenerate),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.error
                )
            }
        }

        Spacer(modifier = Modifier.height(ViSpacing.navBottomReserve))
    }

    if (confirmRegen) {
        AlertDialog(
            onDismissRequest = { confirmRegen = false },
            shape = RoundedCornerShape(ViRadii.dialog),
            containerColor = colors.surface,
            title = {
                Text(
                    text = stringResource(R.string.pairing_regen_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.pairing_regen_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRegen = false
                        revealed = false
                        codeCopied = false
                        onRegenerateCode()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.pairing_regen_confirm),
                        color = colors.error,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRegen = false }) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = colors.textSecondary
                    )
                }
            }
        )
    }
}

@Composable
private fun StepRow(text: String) {
    val colors = LocalVoiceIslandColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ViSpacing.minRowHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textPrimary
        )
    }
}
