package org.eu.blake7.dayline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import org.eu.blake7.dayline.core.model.ProviderType
import org.eu.blake7.dayline.core.model.School




/**
 * One card for everything about who is signed in: the active login, the child being
 * viewed (caregiver accounts), and the other saved logins on this device. Switching
 * a login or a child never signs anything else out.
 */
@Composable
private fun AccountCard(model: AppModel) {
    PanelCard {
        Column(Modifier.padding(16.dp)) {
            Text("Account", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                model.activeAccount?.let {
                    "Signed in as " + it.name.ifEmpty { "portal account" }
                } ?: "No active login — sign in again below",
                style = MaterialTheme.typography.bodyLarge,
            )

            // Caregiver accounts: which child's data is on screen.
            if (model.students.size > 1) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Viewing",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    model.students.forEach { student ->
                        FilterChip(
                            selected = student.active,
                            onClick = { if (!student.active) model.switchStudent(student) },
                            label = { Text(student.name, maxLines = 1) },
                        )
                    }
                }
            }

            // Saved logins: always listed, so an expired session is never invisible.
            if (model.accounts.size > 1) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Logins on this device",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (model.accounts.size == 1) {
                Spacer(Modifier.height(8.dp))
            }
            model.accounts.forEach { account ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (account.expired) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                account.name.ifEmpty { "Portal account" },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "Session expired",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        TextButton(onClick = {
                            // A fresh login needs an empty cookie jar, or the portal
                            // reconnects the previous session before the user can act.
                            clearWebViewCookies()
                            model.openPortalLogin(reauthId = account.id)
                        }) { Text("Sign in") }
                        IconButton(onClick = { model.removeAccount(account.id) }) {
                            Icon(Icons.Default.Close, contentDescription = "Remove account")
                        }
                    } else {
                        RadioButton(
                            selected = account.id == model.activeAccountId,
                            onClick = { model.switchAccount(account.id) },
                        )
                        Text(
                            account.name.ifEmpty { "Portal account" },
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        if (account.id != model.activeAccountId) {
                            IconButton(onClick = { model.removeAccount(account.id) }) {
                                Icon(Icons.Default.Close, contentDescription = "Remove account")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            // A fresh login needs an empty cookie jar, or the portal reconnects with
            // the previous session and the window closes before the user can act.
            OutlinedButton(onClick = {
                clearWebViewCookies()
                model.openPortalLogin()
            }) { Text("Add another account") }
        }
    }
}





/** Export/import of the local data bundle (JSON via the clipboard). */
@Composable
private fun DataCard(model: AppModel) {
    var exportJson by remember { mutableStateOf<String?>(null) }
    var showImport by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current

    if (exportJson != null) {
        AlertDialog(
            onDismissRequest = { exportJson = null },
            title = { Text("Your data bundle") },
            text = {
                SelectionContainer {
                    Text(
                        exportJson!!,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    // ponytail: clipboard export; platform file pickers when needed.
                    @Suppress("DEPRECATION")
                    clipboard.setText(AnnotatedString(exportJson!!))
                    exportJson = null
                }) { Text("Copy") }
            },
            dismissButton = {
                TextButton(onClick = { exportJson = null }) { Text("Close") }
            },
        )
    }
    if (showImport) {
        AlertDialog(
            onDismissRequest = { showImport = false },
            title = { Text("Import a data bundle") },
            text = {
                Column {
                    Text(
                        "Paste a Dayline export. This replaces your local school, tasks " +
                            "and cached notices. Passwords are never part of a bundle.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        placeholder = { Text("{\"format\":\"dayline-bundle\"…}") },
                        minLines = 3,
                        maxLines = 8,
                    )
                    importError?.let {
                        Spacer(Modifier.height(4.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val error = model.importBundle(importText)
                    if (error == null) {
                        showImport = false
                    } else {
                        importError = error
                    }
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImport = false }) { Text("Cancel") }
            },
        )
    }
    PanelCard {
        Column(Modifier.padding(16.dp)) {
            Text("Your data", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Everything Dayline stores lives on this device. Export it as JSON to " +
                    "move it elsewhere; passwords are never included.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { exportJson = model.exportBundle() }) {
                    Text("Export")
                }
                OutlinedButton(onClick = {
                    importText = ""
                    importError = null
                    showImport = true
                }) { Text("Import") }
            }
        }
    }
}





@Composable
fun MoreScreen(model: AppModel, school: School) {
    var showReset by remember { mutableStateOf(false) }
    if (showReset) {
        ConfirmResetDialog(
            onConfirm = { showReset = false; model.resetApp() },
            onDismiss = { showReset = false },
        )
    }
    ScreenScaffold(title = "More") {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 16.dp, end = 16.dp),
        ) {
            if (school.providerType != ProviderType.PORTAL_ONLY) {
                SignInCard(model, expanded = !model.isSignedIn)
                Spacer(Modifier.height(16.dp))
            }

            if (school.providerType == ProviderType.PUBLIC_FEED && model.accounts.isNotEmpty()) {
                AccountCard(model)
                Spacer(Modifier.height(16.dp))
            }

            // Years with nothing attempted are portal noise; don't list them.
            val nceaYears = model.ncea.sortedByDescending { it.year }.filter { it.totalAttempted > 0 }
            if (nceaYears.isNotEmpty()) {
                PanelCard(onClick = { model.go(Screen.Results) }) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("NCEA credits", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.weight(1f))
                            Text(
                                "View results",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        nceaYears.forEach { year ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(
                                    year.year.toString(),
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "${year.totalCredits} of ${year.totalAttempted} credits",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (year.totalAttempted > 0) {
                                LinearProgressIndicator(
                                    progress = { year.totalCredits.toFloat() / year.totalAttempted },
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            DataCard(model)
            Spacer(Modifier.height(16.dp))

            PanelCard(onClick = { model.go(Screen.Settings) }) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Settings", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${themeModeLabel(model.settings.themeMode)} · starts on " +
                                (Screen.entries.firstOrNull { it.name == model.settings.startScreen }
                                    ?: Screen.Dashboard).label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        Icons.Default.KeyboardArrowRight,
                        contentDescription = "Open settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            if (model.studentDetails.isNotEmpty()) {
                PanelCard {
                    Column(Modifier.padding(16.dp)) {
                        Text("Student details", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        model.studentDetails.forEach { (label, value) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(0.4f),
                                )
                                Text(
                                    value,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(0.6f),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            Text(
                "On the portal",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
            )
            // Primary action: report an absence, surfaced above the lists.
            PanelCard(
                onClick = { model.openPortalPage(PortalPagesModel.PortalPage.Absence) },
                fill = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.extraLarge,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Report an absence",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            "Let the school office know you'll be away",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                        )
                    }
                    Icon(
                        Icons.Default.KeyboardArrowRight,
                        contentDescription = "Report an absence",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            PanelCard {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(
                        "School records",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 2.dp),
                    )
                    nativePortalPages.forEachIndexed { index, destination ->
                        PortalLinkRow(
                            label = destination.label,
                            icon = destination.icon,
                            showDivider = index < nativePortalPages.lastIndex,
                        ) {
                            model.openPortalPage(
                                PortalPagesModel.PortalPage.Tables(destination.label, destination.path),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            PanelCard {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(
                        "Account & enrolment",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 2.dp),
                    )
                    formPortalPages.forEachIndexed { index, destination ->
                        PortalLinkRow(
                            label = destination.label,
                            icon = destination.icon,
                            showDivider = index < formPortalPages.lastIndex,
                        ) {
                            model.openPortalPage(
                                PortalPagesModel.PortalPage.Form(destination.label, destination.path),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            PanelCard {
                Column(Modifier.padding(16.dp)) {
                    Text("School", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(school.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        school.portalUrl.removePrefix("https://") + " · " + providerLabel(school.providerType),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { showReset = true }) { Text("Change school") }
                }
            }
            Spacer(Modifier.height(16.dp))

            PanelCard {
                Column(Modifier.padding(16.dp)) {
                    Text("About", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Dayline — an independent, open-source frontend for school portals.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ---- settings ------------------------------------------------------------------
