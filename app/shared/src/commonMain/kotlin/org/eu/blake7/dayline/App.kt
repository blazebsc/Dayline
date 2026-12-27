package org.eu.blake7.dayline

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.eu.blake7.dayline.core.model.ProviderType
import org.eu.blake7.dayline.core.model.School

@Composable
fun App() {
    val model = remember { AppModel() }
    LaunchedEffect(Unit) { model.boot() }

    DaylineTheme(
        themeMode = model.settings.themeMode,
        useDynamicColor = model.settings.dynamicColor,
    ) {
        // One themed background behind everything, onboarding included: without it
        // dark-mode onboarding shows light window chrome behind dark components.
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        val school = model.school
        if (model.onboardingStep == OnboardingStep.Done && school != null) {
            Shell(model, school)
        } else {
            OnboardingScreen(model)
        }
        // Hosted at the root so both onboarding and the shell can open it.
        if (model.portalLoginOpen && school != null && school.providerType == ProviderType.PUBLIC_FEED) {
            val reauthId = model.portalLoginReauthId
            PortalLoginDialog(
                school = school,
                onSession = { cookies, name ->
                    model.connectPortal(cookies.cookies, name, reauthId)
                    model.closePortalLogin()
                },
                onDismiss = { model.closePortalLogin() },
            )
        }
        }
    }
}

private data class Tab(val screen: Screen, val icon: ImageVector)

private val tabs = listOf(
    Tab(Screen.Dashboard, Icons.Default.Home),
    Tab(Screen.Timetable, Icons.Default.List),
    Tab(Screen.Calendar, Icons.Default.DateRange),
    Tab(Screen.Notices, Icons.Default.Notifications),
    Tab(Screen.More, Icons.Default.MoreVert),
)

/**
 * A floating menu bar, docked bottom-center: the selected tab is a filled icon
 * button, the rest are plain. Content stays clear of it via bottom padding.
 */
@Composable
private fun Shell(model: AppModel, school: School) {
    // Tabs the school itself disabled (KAMAR UserAccess) are not offered.
    val visibleTabs = tabs.filter { tab ->
        val capability = when (tab.screen) {
            Screen.Timetable -> org.eu.blake7.dayline.core.provider.Capability.Timetable
            Screen.Calendar -> org.eu.blake7.dayline.core.provider.Capability.Calendar
            Screen.Notices -> org.eu.blake7.dayline.core.provider.Capability.Notices
            else -> null
        }
        capability == null || school.availability[capability.name] != false
    }
    // Pushed (non-tab) screens close with system back.
    BackPressHandler(enabled = model.screen != Screen.More && !visibleTabs.any { it.screen == model.screen }) {
        model.go(Screen.Dashboard)
    }
    // One window background for the whole shell, so the palette reads as a surface.
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
    // Wide windows (desktop, tablets) get a sidebar instead of the bottom bar:
    // same destinations, but shaped for a pointer and a big screen.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 760.dp) {
            Row(
                Modifier
                    .fillMaxSize()
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.isCtrlPressed) {
                            val index = when (event.key) {
                                Key.One -> 0
                                Key.Two -> 1
                                Key.Three -> 2
                                Key.Four -> 3
                                Key.Five -> 4
                                else -> -1
                            }
                            if (index in visibleTabs.indices) {
                                model.go(visibleTabs[index].screen)
                                true
                            } else false
                        } else false
                    },
            ) {
                if (model.portalPage == null) {
                    Sidebar(visibleTabs, model, school, Modifier.width(252.dp).fillMaxHeight())
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    ScreenContent(model, school)
                }
            }
        } else {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().padding(bottom = if (model.portalPage == null) 88.dp else 0.dp)) {
                    ScreenContent(model, school)
                }
                // Standard bottom navigation: label + icon per destination. Portal pages
                // open over the shell, so the bar steps aside while one is up.
                if (model.portalPage == null) {
                    Column(Modifier.align(Alignment.BottomCenter)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            tonalElevation = 0.dp,
                        ) {
                            visibleTabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = model.screen == tab.screen,
                                    onClick = { model.go(tab.screen) },
                                    icon = { Icon(tab.icon, contentDescription = tab.screen.label) },
                                    label = { Text(tab.screen.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

/** Desktop/tablet navigation, Material You: tonal active pill, brand mark, school chip. */
@Composable
private fun Sidebar(tabs: List<Tab>, model: AppModel, school: School, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier) {
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 14.dp, vertical = 18.dp)) {
                Row(
                    Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "D",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Dayline", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "School planner",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                tabs.forEach { tab ->
                    val selected = model.screen == tab.screen
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.extraLarge)
                            .background(
                                if (selected) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                            )
                            .clickable { model.go(tab.screen) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            tab.icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            tab.screen.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                school.name.trim().take(1).uppercase().ifEmpty { "S" },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                school.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                providerLabel(school.providerType),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Ctrl 1–5 to jump",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
        }
    }
}

@Composable
private fun ScreenContent(model: AppModel, school: School) {
    when (model.portalPage) {
        is PortalPagesModel.PortalPage.Tables -> PortalPageScreen(model)
        is PortalPagesModel.PortalPage.Form -> PortalFormScreen(model)
        PortalPagesModel.PortalPage.Absence -> AbsenceReportScreen(model)
        null -> Crossfade(targetState = model.screen, label = "screen") { screen ->
            when (screen) {
                Screen.Dashboard -> DashboardScreen(model, school)
                Screen.Timetable -> TimetableScreen(model, school)
                Screen.Calendar -> CalendarScreen(model, school)
                Screen.Notices -> NoticesScreen(model, school)
                Screen.More -> MoreScreen(model, school)
                Screen.Tasks -> TasksScreen(model)
                Screen.Results -> ResultsScreen(model)
                Screen.Settings -> SettingsScreen(model)
            }
        }
    }
}
