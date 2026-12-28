package org.eu.blake7.dayline

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.eu.blake7.dayline.core.model.ThemeMode

internal fun themeModeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "System theme"
    ThemeMode.LIGHT -> "Light theme"
    ThemeMode.DARK -> "Dark theme"
}





@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
    PanelCard {
        Column(Modifier.padding(8.dp)) { content() }
    }
}





@Composable
private fun SettingsRadioRow(
    label: String,
    selected: Boolean,
    description: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(4.dp))
        Column {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}





@Composable
private fun SettingsSwitchRow(
    label: String,
    description: String? = null,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}





/** User choices: appearance, startup, dashboard cards and reminders. */
@Composable
fun SettingsScreen(model: AppModel) {
    BackPressHandler(enabled = true) { model.go(Screen.More) }
    val settings = model.settings
    ScreenScaffold(title = "Settings") {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 8.dp, end = 16.dp),
        ) {
            SettingsSection("Appearance") {
                ThemeMode.entries.forEach { mode ->
                    SettingsRadioRow(
                        label = themeModeLabel(mode),
                        description = when (mode) {
                            ThemeMode.SYSTEM -> "Follows your device light or dark setting"
                            ThemeMode.LIGHT -> "Always light"
                            ThemeMode.DARK -> "Always dark"
                        },
                        selected = settings.themeMode == mode,
                    ) { model.updateSettings { it.copy(themeMode = mode) } }
                }
                if (supportsDynamicColor()) {
                    SettingsSwitchRow(
                        label = "Wallpaper colors",
                        description = "Use your device wallpaper palette (Android 12+)",
                        checked = settings.dynamicColor,
                    ) { on -> model.updateSettings { it.copy(dynamicColor = on) } }
                }
            }
            Spacer(Modifier.height(16.dp))

            SettingsSection("Startup") {
                Text(
                    "Open on",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 4.dp),
                )
                listOf(Screen.Dashboard, Screen.Timetable, Screen.Calendar, Screen.Notices, Screen.More)
                    .forEach { screen ->
                        SettingsRadioRow(
                            label = screen.label,
                            selected = settings.startScreen == screen.name,
                        ) { model.updateSettings { it.copy(startScreen = screen.name) } }
                    }
            }
            Spacer(Modifier.height(16.dp))

            SettingsSection("Dashboard") {
                SettingsSwitchRow(
                    label = "Tasks card",
                    checked = settings.showTasksCard,
                ) { on -> model.updateSettings { it.copy(showTasksCard = on) } }
                SettingsSwitchRow(
                    label = "Notices card",
                    checked = settings.showNoticesCard,
                ) { on -> model.updateSettings { it.copy(showNoticesCard = on) } }
                SettingsSwitchRow(
                    label = "Portal access card",
                    checked = settings.showPortalCard,
                ) { on -> model.updateSettings { it.copy(showPortalCard = on) } }
            }
            if (supportsLocalReminders()) {
                Spacer(Modifier.height(16.dp))

                SettingsSection("Reminders") {
                    SettingsSwitchRow(
                        label = "Reminder notifications",
                        description = "Tasks due today and your next class, checked in the background",
                        checked = settings.remindersEnabled,
                    ) { on -> model.updateSettings { it.copy(remindersEnabled = on) } }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ---- shared bits -----------------------------------------------------------
