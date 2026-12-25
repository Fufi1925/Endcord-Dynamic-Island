package dev.fufi.voiceisland.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.fufi.voiceisland.R

private data class NavEntry(
    val tab: MainTab,
    val labelRes: Int,
    val iconOutline: Int,
    val iconFilled: Int
)

private val NAV_ENTRIES = listOf(
    NavEntry(MainTab.OVERVIEW, R.string.nav_overview, R.drawable.ic_home, R.drawable.ic_home_filled),
    NavEntry(MainTab.PAIRING, R.string.nav_pairing, R.drawable.ic_link, R.drawable.ic_link),
    NavEntry(MainTab.SETTINGS, R.string.nav_settings, R.drawable.ic_settings, R.drawable.ic_settings_filled)
)

/**
 * Schwebende Liquid-Glass-Navigationsleiste: weicher Glasverlauf, oben hellere
 * 1-dp-Lichtkante, dezenter Schatten, gleitende Glas-Auswahlkapsel.
 * Bei reduzierter Transparenz automatisch opak.
 */
@Composable
fun FloatingGlassNav(
    selectedTab: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiceIslandColors.current
    val reducedTransparency = LocalReducedTransparency.current
    val animationsEnabled = LocalAnimationsEnabled.current
    val shape = RoundedCornerShape(ViRadii.navbar)

    val containerBg = if (reducedTransparency) {
        Modifier
            .clip(shape)
            .background(colors.navOpaque)
            .border(width = 1.dp, color = colors.divider, shape = shape)
    } else {
        Modifier
            .shadow(elevation = 14.dp, shape = shape, clip = false)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(colors.navGlassTop, colors.navGlassBottom)))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(colors.navBorderTop, colors.navBorderBottom)),
                shape = shape
            )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(ViSpacing.navHeight)
                .then(containerBg)
                .padding(5.dp)
                .selectableGroup()
        ) {
            val itemWidth = maxWidth / NAV_ENTRIES.size
            val targetOffset = itemWidth * NAV_ENTRIES.indexOfFirst { it.tab == selectedTab }.coerceAtLeast(0)
            val indicatorOffset by animateDpAsState(
                targetValue = targetOffset,
                animationSpec = if (animationsEnabled) tween(durationMillis = 210) else tween(durationMillis = 0),
                label = "nav-indicator"
            )

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(27.dp))
                    .background(colors.navActivePill)
                    .border(
                        width = 0.75.dp,
                        color = if (reducedTransparency) colors.divider else colors.navBorderTop,
                        shape = RoundedCornerShape(27.dp)
                    )
            )

            Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                NAV_ENTRIES.forEach { entry ->
                    val isSelected = entry.tab == selectedTab
                    val tint = if (isSelected) colors.navActiveContent else colors.navInactiveContent
                    val label = stringResource(entry.labelRes)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(27.dp))
                            .semantics { selected = isSelected }
                            .clickable(
                                role = Role.Tab,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelect(entry.tab) }
                            ),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            painter = painterResource(if (isSelected) entry.iconFilled else entry.iconOutline),
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = label,
                            color = tint,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/** Adaptive NavigationRail für breite Fenster (>= 600 dp). */
@Composable
fun FloatingGlassRail(
    selectedTab: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalVoiceIslandColors.current
    val reducedTransparency = LocalReducedTransparency.current
    val bgColor = if (reducedTransparency) colors.navOpaque else colors.navGlassTop

    NavigationRail(
        modifier = modifier.fillMaxHeight(),
        containerColor = bgColor,
        contentColor = colors.textPrimary
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        NAV_ENTRIES.forEach { entry ->
            val isSelected = entry.tab == selectedTab
            NavigationRailItem(
                selected = isSelected,
                onClick = { onSelect(entry.tab) },
                icon = {
                    Icon(
                        painter = painterResource(if (isSelected) entry.iconFilled else entry.iconOutline),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                },
                label = {
                    Text(
                        text = stringResource(entry.labelRes),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = colors.navActiveContent,
                    selectedTextColor = colors.navActiveContent,
                    indicatorColor = colors.navActivePill,
                    unselectedIconColor = colors.navInactiveContent,
                    unselectedTextColor = colors.navInactiveContent
                )
            )
        }
    }
}
