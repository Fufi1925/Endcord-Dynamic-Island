package dev.fufi.voiceisland.ui

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class VoiceIslandColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val previewSurface: Color,
    val previewControl: Color,
    val previewLeave: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val success: Color,
    val error: Color,
    val warning: Color,
    val divider: Color,
    val navGlassTint: Color,
    val navOpaque: Color,
    val navBorder: Color,
    val navActivePill: Color,
    val navActiveContent: Color,
    val navInactiveContent: Color
)

private val DarkTokens = VoiceIslandColors(
    isDark = true,
    background = Color(0xFF101216),
    surface = Color(0xFF1C2026),
    previewSurface = Color(0xFF050506),
    previewControl = Color(0xFF292D34),
    previewLeave = Color(0xFFA83C46),
    textPrimary = Color(0xFFF3F4F6),
    textSecondary = Color(0xFFAEB5C0),
    accent = Color(0xFFC1C9FF),
    onAccent = Color(0xFF191D33),
    success = Color(0xFF69D6A0),
    error = Color(0xFFFF909A),
    warning = Color(0xFFE7C27D),
    divider = Color(0xFF30353F),
    navGlassTint = Color(0xE023272F),
    navOpaque = Color(0xFF1C2026),
    navBorder = Color(0x3DFFFFFF),
    navActivePill = Color(0xFF474F5E),
    navActiveContent = Color(0xFFF3F4F6),
    navInactiveContent = Color(0xFFAEB5C0)
)

private val LightTokens = VoiceIslandColors(
    isDark = false,
    background = Color(0xFFF5F6F8),
    surface = Color(0xFFFFFFFF),
    previewSurface = Color(0xFF0C0E12),
    previewControl = Color(0xFF2A2F38),
    previewLeave = Color(0xFFA62939),
    textPrimary = Color(0xFF17191E),
    textSecondary = Color(0xFF535B68),
    accent = Color(0xFF4654B8),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF176B45),
    error = Color(0xFFA62939),
    warning = Color(0xFF8C5B00),
    divider = Color(0xFFDDE1E7),
    navGlassTint = Color(0xE6FFFFFF),
    navOpaque = Color(0xFFFFFFFF),
    navBorder = Color(0x2217191E),
    navActivePill = Color(0xFFE4E7F2),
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
    val card = 20.dp
    val dialog = 24.dp
    val preview = 24.dp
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
