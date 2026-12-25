package dev.fufi.voiceisland.ui

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class VoiceIslandColors(
    val isDark: Boolean,
    val background: Color,
    val backgroundWashTop: Color,
    val backgroundWashMid: Color,
    val surface: Color,
    val glassSurfaceTop: Color,
    val glassSurfaceBottom: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val previewSurfaceTop: Color,
    val previewSurfaceBottom: Color,
    val previewBorder: Color,
    val previewControl: Color,
    val previewControlActive: Color,
    val previewLeave: Color,
    val voiceGreen: Color,
    val voiceGreenBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val success: Color,
    val error: Color,
    val warning: Color,
    val divider: Color,
    val navGlassTop: Color,
    val navGlassBottom: Color,
    val navOpaque: Color,
    val navBorderTop: Color,
    val navBorderBottom: Color,
    val navActivePill: Color,
    val navActiveContent: Color,
    val navInactiveContent: Color
)

private val DarkTokens = VoiceIslandColors(
    isDark = true,
    background = Color(0xFF0E1116),
    backgroundWashTop = Color(0xFF1D2634),
    backgroundWashMid = Color(0xFF131820),
    surface = Color(0xFF1C2026),
    glassSurfaceTop = Color(0xD9272D38),
    glassSurfaceBottom = Color(0xC21A1E26),
    glassBorderTop = Color(0x47FFFFFF),
    glassBorderBottom = Color(0x14FFFFFF),
    previewSurfaceTop = Color(0xF012151B),
    previewSurfaceBottom = Color(0xFA050608),
    previewBorder = Color(0x38FFFFFF),
    previewControl = Color(0x33FFFFFF),
    previewControlActive = Color(0xFFE8ECF5),
    previewLeave = Color(0xFFC23C4B),
    voiceGreen = Color(0xFF34C759),
    voiceGreenBg = Color(0x2B34C759),
    textPrimary = Color(0xFFF3F4F6),
    textSecondary = Color(0xFFAEB5C0),
    accent = Color(0xFFC1C9FF),
    onAccent = Color(0xFF191D33),
    success = Color(0xFF69D6A0),
    error = Color(0xFFFF909A),
    warning = Color(0xFFE7C27D),
    divider = Color(0xFF30353F),
    navGlassTop = Color(0xDB2D3442),
    navGlassBottom = Color(0xCC1E222B),
    navOpaque = Color(0xFF1C2026),
    navBorderTop = Color(0x52FFFFFF),
    navBorderBottom = Color(0x1CFFFFFF),
    navActivePill = Color(0x38FFFFFF),
    navActiveContent = Color(0xFFF3F4F6),
    navInactiveContent = Color(0xFFAEB5C0)
)

private val LightTokens = VoiceIslandColors(
    isDark = false,
    background = Color(0xFFF2F4F8),
    backgroundWashTop = Color(0xFFDDE5F2),
    backgroundWashMid = Color(0xFFE9EEF5),
    surface = Color(0xFFFFFFFF),
    glassSurfaceTop = Color(0xE0FFFFFF),
    glassSurfaceBottom = Color(0xC4F6F8FC),
    glassBorderTop = Color(0xFFFFFFFF),
    glassBorderBottom = Color(0x1F17191E),
    previewSurfaceTop = Color(0xF5151820),
    previewSurfaceBottom = Color(0xFA090B0F),
    previewBorder = Color(0x2EFFFFFF),
    previewControl = Color(0x30FFFFFF),
    previewControlActive = Color(0xFFE8ECF5),
    previewLeave = Color(0xFFC23C4B),
    voiceGreen = Color(0xFF34C759),
    voiceGreenBg = Color(0x2634C759),
    textPrimary = Color(0xFF17191E),
    textSecondary = Color(0xFF535B68),
    accent = Color(0xFF4654B8),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF176B45),
    error = Color(0xFFA62939),
    warning = Color(0xFF8C5B00),
    divider = Color(0xFFDDE1E7),
    navGlassTop = Color(0xE8FFFFFF),
    navGlassBottom = Color(0xCEF2F5FA),
    navOpaque = Color(0xFFFFFFFF),
    navBorderTop = Color(0xFFFFFFFF),
    navBorderBottom = Color(0x2617191E),
    navActivePill = Color(0x2417191E),
    navActiveContent = Color(0xFF17191E),
    navInactiveContent = Color(0xFF535B68)
)

object ViSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
    val pageHorizontal = 20.dp
    val minRowHeight = 56.dp
    val minTouchTarget = 48.dp
    val navHeight = 68.dp
    val navBottomReserve = 104.dp
}

object ViRadii {
    val button = 16.dp
    val card = 22.dp
    val dialog = 26.dp
    val preview = 26.dp
    val navbar = 32.dp
}

val VoiceIslandTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

val LocalVoiceIslandColors = staticCompositionLocalOf { DarkTokens }
val LocalReducedTransparency = staticCompositionLocalOf { false }
val LocalAnimationsEnabled = staticCompositionLocalOf { true }

/**
 * Dezente Liquid-Glass-Oberfläche: transluzenter Verlauf, feine 1-dp-Lichtkante
 * (oben heller, unten weicher) und sanfte Tiefe. Bei reduzierter Transparenz
 * automatisch 100 % opak.
 */
@Composable
fun Modifier.glassCard(
    shape: Shape = RoundedCornerShape(ViRadii.card),
    elevation: Dp = 6.dp
): Modifier {
    val colors = LocalVoiceIslandColors.current
    val reducedTransparency = LocalReducedTransparency.current
    if (reducedTransparency) {
        return this
            .clip(shape)
            .background(colors.surface)
            .border(width = 1.dp, color = colors.divider, shape = shape)
    }
    val fillBrush = Brush.verticalGradient(
        colors = listOf(colors.glassSurfaceTop, colors.glassSurfaceBottom)
    )
    val rimBrush = Brush.verticalGradient(
        colors = listOf(colors.glassBorderTop, colors.glassBorderBottom)
    )
    return this
        .shadow(elevation = elevation, shape = shape, clip = false)
        .clip(shape)
        .background(fillBrush)
        .border(width = 1.dp, brush = rimBrush, shape = shape)
}

@Composable
fun VoiceIslandTheme(
    appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    reducedTransparency: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (appearanceMode) {
        AppearanceMode.SYSTEM -> systemDark
        AppearanceMode.DARK -> true
        AppearanceMode.LIGHT -> false
    }
    val tokens = if (useDark) DarkTokens else LightTokens

    val context = LocalContext.current
    val animationsEnabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) > 0f
        }.getOrDefault(true)
    }

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.onAccent,
            background = tokens.background,
            onBackground = tokens.textPrimary,
            surface = tokens.surface,
            onSurface = tokens.textPrimary,
            onSurfaceVariant = tokens.textSecondary,
            outline = tokens.divider,
            error = tokens.error
        )
    } else {
        lightColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.onAccent,
            background = tokens.background,
            onBackground = tokens.textPrimary,
            surface = tokens.surface,
            onSurface = tokens.textPrimary,
            onSurfaceVariant = tokens.textSecondary,
            outline = tokens.divider,
            error = tokens.error
        )
    }

    CompositionLocalProvider(
        LocalVoiceIslandColors provides tokens,
        LocalReducedTransparency provides reducedTransparency,
        LocalAnimationsEnabled provides animationsEnabled
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VoiceIslandTypography,
            content = content
        )
    }
}
