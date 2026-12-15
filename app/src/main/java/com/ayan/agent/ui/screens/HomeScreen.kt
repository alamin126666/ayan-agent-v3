package com.ayan.agent.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.ayan.agent.R
import com.ayan.agent.Routes
import com.ayan.agent.mtmanager.MtManagerScreen

/**
 * Home with warm-cached tab rendering and always-visible bottom NavigationBar.
 * Consumes Scaffold bottom padding so Terminal imePadding() cleanly moves Terminal
 * extra-keys directly above the soft keyboard without hiding/animating the NavigationBar.
 */
@Composable
fun HomeScreen(navController: NavController) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.CHAT) }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(tab) {
        if (tab != HomeTab.TERMINAL) {
            keyboardController?.hide()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0)
            ) { padding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .consumeWindowInsets(padding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        header = {
                            Image(
                                painter = painterResource(id = R.drawable.app_icon),
                                contentDescription = "Ayan Agent",
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                        RoundedCornerShape(11.dp)
                                    )
                            )
                        }
                    ) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HomeTab.entries.forEach { item ->
                            val selected = tab == item
                            NavigationRailItem(
                                selected = selected,
                                onClick = { tab = item },
                                modifier = Modifier.testTag("home_tab_${item.name.lowercase()}"),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
                                )
                            )
                        }
                    }
                    VerticalDivider(
                        modifier = Modifier.fillMaxHeight(),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        HomeTabContent(
                            tab = tab,
                            navController = navController,
                            onSelectTab = { tab = it }
                        )
                    }
                }
            }
        } else {
            Scaffold(
                contentWindowInsets = WindowInsets.navigationBars,
                bottomBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 2.dp
                    ) {
                        Column {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            )
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                tonalElevation = 0.dp
                            ) {
                                HomeTab.entries.forEach { item ->
                                    val selected = tab == item
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { tab = item },
                                        modifier = Modifier.testTag("home_tab_${item.name.lowercase()}"),
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = item.label,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            ) { padding ->
                HomeTabContent(
                    tab = tab,
                    navController = navController,
                    onSelectTab = { tab = it },
                    modifier = Modifier
                        .padding(padding)
                        .consumeWindowInsets(padding)
                )
            }
        }
    }
}

@Composable
private fun HomeTabContent(
    tab: HomeTab,
    navController: NavController,
    onSelectTab: (HomeTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val mountedTabs = remember { mutableStateListOf(tab) }
    LaunchedEffect(tab) {
        if (tab !in mountedTabs) mountedTabs.add(tab)
    }

    Box(modifier = modifier.fillMaxSize()) {
        mountedTabs.forEach { item ->
            val active = item == tab
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layout { measurable, constraints ->
                        if (!active) {
                            layout(0, 0) {}
                        } else {
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                placeable.place(0, 0)
                            }
                        }
                    }
            ) {
                when (item) {
                    HomeTab.CHAT -> ChatScreen(
                        onOpenSession = { sessionId ->
                            navController.navigate(Routes.chatRoute(sessionId))
                        }
                    )
                    HomeTab.MT_MANAGER -> MtManagerScreen(
                        onOpenInTerminal = { onSelectTab(HomeTab.TERMINAL) }
                    )
                    HomeTab.TERMINAL -> TerminalScreen()
                    HomeTab.SETTINGS -> SettingsScreen(
                        onOpenSetup = { navController.navigate(Routes.SETUP) },
                        onOpenDeveloperInfo = { navController.navigate(Routes.DEVELOPER_INFO) }
                    )
                }
            }
        }
    }
}

enum class HomeTab(
    val label: String,
    val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector
) {
    CHAT("Chat", Icons.AutoMirrored.Filled.Chat, Icons.AutoMirrored.Outlined.Chat),
    MT_MANAGER("MT Manager", Icons.Default.FolderCopy, Icons.Outlined.FolderCopy),
    TERMINAL("Terminal", Icons.Default.Terminal, Icons.Outlined.Terminal),
    SETTINGS("Settings", Icons.Default.Settings, Icons.Outlined.Settings)
}
