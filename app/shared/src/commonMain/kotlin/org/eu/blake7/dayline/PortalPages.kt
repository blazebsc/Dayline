package org.eu.blake7.dayline

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import org.eu.blake7.dayline.core.model.AbsenceForm
import org.eu.blake7.dayline.core.model.FormField
import org.eu.blake7.dayline.core.model.PortalBlock
import org.eu.blake7.dayline.core.model.PortalForm
import org.eu.blake7.dayline.core.model.School




/** A portal destination in the More menu: label, path, leading icon. */
internal data class PortalDestination(val label: String, val path: String, val icon: ImageVector)

/** Tappable grouped menu row: leading icon, label, stretch, chevron. */
@Composable
internal fun PortalLinkRow(
    label: String,
    icon: ImageVector,
    showDivider: Boolean = true,
    onClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(14.dp))
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(
                Icons.Default.KeyboardArrowRight,
                contentDescription = "Open $label",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (showDivider) {
            HorizontalDivider(
                Modifier.padding(start = 46.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            )
        }
    }
}


/** Portal pages with native screens: tables, documents and careers. */
internal val nativePortalPages = listOf(
    PortalDestination("School reports", "/reports", Icons.Default.List),
    PortalDestination("Caregiver details", "/caregiver_details", Icons.Default.Person),
    PortalDestination("Medical details", "/medical_details", Icons.Default.Favorite),
    PortalDestination("Groups", "/groups", Icons.Default.Face),
    PortalDestination("Financial", "/financial", Icons.Default.ShoppingCart),
    PortalDestination("Awards", "/results_awards", Icons.Default.Star),
    PortalDestination("Careers and pathways", "/careers_pathways", Icons.Default.Search),
)


/** Portal pages whose form is rendered natively and replayed to the portal. */
internal val formPortalPages = listOf(
    PortalDestination("Change portal password", "/details/change_password", Icons.Default.Lock),
    PortalDestination("Data sharing", "/details/data_sharing", Icons.Default.Share),
    PortalDestination("Course selection", "/courseselection", Icons.Default.CheckCircle),
)





/**
 * A portal page (reports, finances, medical and caregiver details, groups, awards)
 * rendered from its generic blocks: headings, text, tables and links, in document
 * order. Report downloads fetch with the session and open in the platform viewer.
 */
@Composable
fun PortalPageScreen(model: AppModel) {
    val page = model.portalPage
    if (page !is PortalPagesModel.PortalPage.Tables) return
    BackPressHandler(enabled = true) { model.closePortalPage() }
    ScreenScaffold(
        title = page.title,
        actions = {
            IconButton(onClick = { model.closePortalPage() }, modifier = Modifier.gestureSafe()) {
                Icon(Icons.Default.Close, contentDescription = "Close ${page.title}")
            }
        },
    ) {
        when (model.portalBlocksState) {
            LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            else -> {
                val error = (model.portalBlocksState as? LoadState.Error)?.message
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                ) {
                    error?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                    }
                    if (model.portalBlocks.isEmpty() && error == null) {
                        Text(
                            "Nothing on this page.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PortalBlocksContent(model, model.portalBlocks)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}





/**
 * Ordered blocks (headings, text, tables, links) shared by the tables screen and
 * a form page's intro. Links go three ways: in-page anchors stay as plain text,
 * document downloads fetch with the session, anything else opens in the browser.
 */
@Composable
private fun PortalBlocksContent(model: AppModel, blocks: List<PortalBlock>) {
    val openUrl = rememberOpenUrl()
    // Report titles sit in a text block right before their Download link.
    var lastText = ""
    blocks.forEach { block ->
        when (block) {
            is PortalBlock.Heading -> {
                Spacer(Modifier.height(16.dp))
                Text(block.text, style = MaterialTheme.typography.titleMedium)
                lastText = block.text
            }
            is PortalBlock.Text -> {
                Spacer(Modifier.height(6.dp))
                Text(block.text, style = MaterialTheme.typography.bodyMedium)
                lastText = block.text
            }
            is PortalBlock.Link -> {
                val isDocument = block.href.contains("/download/") || block.href.endsWith(".pdf", ignoreCase = true)
                when {
                    block.href.startsWith("#") -> {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            block.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    isDocument -> {
                        val name = if (lastText.isNotBlank() && !lastText.equals("download", true)) {
                            lastText
                        } else {
                            "document"
                        }
                        TextButton(
                            onClick = { model.downloadDocument(block.href, name) },
                            enabled = model.openingDocument == null,
                        ) {
                            if (model.openingDocument == block.href) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(if (block.text.equals("download", true)) "Download" else block.text)
                        }
                    }
                    else -> TextButton(onClick = { openUrl(block.href) }) {
                        Text(block.text)
                    }
                }
            }
            is PortalBlock.Table -> PortalTableCard(model, block)
        }
    }
}





@Composable
private fun PortalTableCard(model: AppModel, table: PortalBlock.Table) {
    PanelCard(Modifier.padding(vertical = 8.dp)) {
        Column(Modifier.padding(12.dp)) {
            if (table.headers.any { it.isNotBlank() }) {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    table.headers.forEach { h ->
                        Text(
                            h,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            table.rows.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    row.forEach { cell ->
                        val modifier = if (row.size > 1) Modifier.weight(1f) else Modifier.fillMaxWidth()
                        val href = cell.href
                        if (href != null) {
                            TextButton(
                                onClick = { model.downloadDocument(href, cell.text) },
                                enabled = model.openingDocument == null,
                            ) { Text(cell.text.ifEmpty { "Open" }) }
                        } else {
                            Text(cell.text, style = MaterialTheme.typography.bodySmall, modifier = modifier)
                        }
                    }
                }
            }
        }
    }
}





/**
 * A portal page with a form (change password, data sharing, course selection when
 * programmes are open): intro blocks first, then the parsed fields, submitted
 * back exactly as the browser would. Pages with no form render as plain blocks.
 */
@Composable
fun PortalFormScreen(model: AppModel) {
    val page = model.portalPage
    if (page !is PortalPagesModel.PortalPage.Form) return
    BackPressHandler(enabled = true) { model.closePortalPage() }
    ScreenScaffold(
        title = page.title,
        actions = {
            IconButton(onClick = { model.closePortalPage() }, modifier = Modifier.gestureSafe()) {
                Icon(Icons.Default.Close, contentDescription = "Close ${page.title}")
            }
        },
    ) {
        when (model.portalBlocksState) {
            LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            else -> {
                val error = (model.portalBlocksState as? LoadState.Error)?.message
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                ) {
                    error?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                    }
                    val formPage = model.portalFormPage
                    if (formPage != null) {
                        PortalBlocksContent(model, formPage.intro)
                        val form = formPage.form
                        if (form == null) {
                            if (formPage.intro.isEmpty() && error == null) {
                                Text(
                                    "Nothing on this page.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else if (model.portalSubmitState == LoadState.Ready) {
                            Spacer(Modifier.height(16.dp))
                            PanelCard(fill = MaterialTheme.colorScheme.primaryContainer) {
                                Column(Modifier.padding(16.dp)) {
                                    Text("Done.", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "The portal accepted the form.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { model.closePortalPage() }) { Text("Done") }
                        } else {
                            Spacer(Modifier.height(16.dp))
                            PortalFormContent(form, model)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}





@Composable
private fun PortalFormContent(form: PortalForm, model: AppModel) {
    val values = remember(form) {
        mutableStateMapOf<String, String>().apply {
            form.sections.forEach { section ->
                section.fields.forEach { field ->
                    when (field) {
                        is FormField.Text -> put(field.name, field.initial)
                        is FormField.Textarea -> put(field.name, field.initial)
                        is FormField.Select -> put(field.name, field.selected)
                        is FormField.RadioGroup -> put(field.name, field.selected ?: "")
                        is FormField.Checkbox -> put(field.name, if (field.checked) "true" else "false")
                        else -> Unit
                    }
                }
            }
        }
    }
    val busy = model.portalSubmitState == LoadState.Loading

    form.sections.forEach { section ->
        // Sections holding only hidden fields (the CSRF pair) render nothing.
        val visible = section.fields.filter { it !is FormField.Hidden }
        if (visible.isEmpty()) return@forEach
        if (section.heading.isNotEmpty()) {
            Text(
                section.heading,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
            )
        }
        PanelCard {
            Column(Modifier.padding(12.dp)) {
                visible.forEach { field ->
                    when (field) {
                        is FormField.Text -> OutlinedTextField(
                            value = values[field.name] ?: "",
                            onValueChange = { values[field.name] = it },
                            label = { Text(field.label) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        )
                        is FormField.Password -> OutlinedTextField(
                            value = values[field.name] ?: "",
                            onValueChange = { values[field.name] = it },
                            label = { Text(field.label) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        )
                        is FormField.Textarea -> OutlinedTextField(
                            value = values[field.name] ?: "",
                            onValueChange = { values[field.name] = it },
                            label = { Text(field.label) },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        )
                        is FormField.Select -> {
                            Text(field.label, style = MaterialTheme.typography.labelLarge)
                            field.options.forEach { (value, label) ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(
                                        selected = values[field.name] == value,
                                        onClick = { values[field.name] = value },
                                    )
                                    Text(label, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        is FormField.RadioGroup -> {
                            if (field.label.isNotEmpty()) {
                                Text(field.label, style = MaterialTheme.typography.labelLarge)
                            }
                            field.options.forEach { (value, label) ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(
                                        selected = values[field.name] == value,
                                        onClick = { values[field.name] = value },
                                    )
                                    Text(label, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        is FormField.Checkbox -> Row(
                            Modifier.clickable { values[field.name] = if (values[field.name] == "true") "false" else "true" },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = values[field.name] == "true",
                                onCheckedChange = { values[field.name] = it.toString() },
                            )
                            Text(field.label, style = MaterialTheme.typography.bodyMedium)
                        }
                        is FormField.Hidden -> Unit
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    Button(
        onClick = { model.submitPortalForm(values.toMap()) },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            Text(form.submitLabel)
        }
    }
    (model.portalSubmitState as? LoadState.Error)?.let { err ->
        Spacer(Modifier.height(8.dp))
        Text(err.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        if (err.expired) {
            Spacer(Modifier.height(4.dp))
            ExpiredSignInRow(model)
        }
    }
}





/** The portal's absence-reporting form, native: same fields, same submission. */
@Composable
fun AbsenceReportScreen(model: AppModel) {
    BackPressHandler(enabled = true) { model.closePortalPage() }
    ScreenScaffold(
        title = "Report an absence",
        actions = {
            IconButton(onClick = { model.closePortalPage() }, modifier = Modifier.gestureSafe()) {
                Icon(Icons.Default.Close, contentDescription = "Close absence report")
            }
        },
    ) {
        when (model.absenceState) {
            LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            else -> {
                val error = (model.absenceState as? LoadState.Error)?.message
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                ) {
                    error?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                    }
                    if ((model.absenceState as? LoadState.Error)?.expired == true) {
                        ExpiredSignInRow(model)
                        Spacer(Modifier.height(12.dp))
                    }
                    val form = model.absenceForm
                    if (model.absenceSubmitState == LoadState.Ready) {
                        PanelCard(fill = MaterialTheme.colorScheme.primaryContainer) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Absence reported.", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "The school office received the same report the portal sends.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { model.closePortalPage() }) { Text("Done") }
                    } else if (form != null) {
                        AbsenceFormUi(form, model)
                    } else if (error == null) {
                        Text(
                            "The absence form could not be read. Report the absence on the portal instead.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}





@Composable
private fun AbsenceFormUi(form: AbsenceForm, model: AppModel) {
    var day by remember(form) { mutableStateOf(form.defaultDay ?: form.days.firstOrNull()?.first ?: "today") }
    var type by remember(form) { mutableStateOf(form.types.firstOrNull()?.value ?: "") }
    var reason by remember(form) { mutableStateOf("") }
    var name by remember(form) { mutableStateOf(model.activeAccount?.name ?: "") }

    Column {
        Text("This absence is for:", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth()) {
            form.days.forEach { (value, label) ->
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = day == value, onClick = { day = value })
                    Text(label, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Absence type", style = MaterialTheme.typography.labelLarge)
        form.types.forEach { option ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = type == option.value, onClick = { type = option.value })
                Column {
                    Text(option.label, style = MaterialTheme.typography.bodyMedium)
                    if (type == option.value && option.helper.isNotBlank()) {
                        Text(
                            option.helper,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = reason,
            onValueChange = { reason = it },
            label = { Text("Absence message") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Your name (caregiver)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        val busy = model.absenceSubmitState == LoadState.Loading
        Button(
            onClick = { model.submitAbsence(day, type, reason, name) },
            enabled = !busy && type.isNotEmpty() && reason.isNotBlank() && name.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text("Submit absence")
            }
        }
        (model.absenceSubmitState as? LoadState.Error)?.let { err ->
            Spacer(Modifier.height(8.dp))
            Text(err.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(24.dp))
    }
}
