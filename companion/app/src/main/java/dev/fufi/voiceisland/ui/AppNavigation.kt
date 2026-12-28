package dev.fufi.voiceisland.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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

@Composable
private fun NavEntry.TabIcon(selected: Boolean) {
    Icon(painterResource(if (selected) iconFilled else iconOutline), contentDescription = null)
}

@Composable
fun AppNavigation(selectedTab: MainTab, onSelect: (MainTab) -> Unit, rail: Boolean) {
    if (rail) {
        NavigationRail {
            NAV_ENTRIES.forEach { entry ->
                val selected = selectedTab == entry.tab
                NavigationRailItem(
                    selected = selected,
                    onClick = { onSelect(entry.tab) },
                    icon = { entry.TabIcon(selected) },
                    label = { Text(stringResource(entry.labelRes)) }
                )
            }
        }
    } else {
        NavigationBar {
            NAV_ENTRIES.forEach { entry ->
                val selected = selectedTab == entry.tab
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(entry.tab) },
                    icon = { entry.TabIcon(selected) },
                    label = { Text(stringResource(entry.labelRes)) }
                )
            }
        }
    }
}
