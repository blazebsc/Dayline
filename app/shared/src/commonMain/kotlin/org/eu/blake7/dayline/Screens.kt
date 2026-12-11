package org.eu.blake7.dayline

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlin.time.Clock
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.todayIn
import kotlinx.datetime.toLocalDateTime
import org.eu.blake7.dayline.core.model.AbsenceForm
import org.eu.blake7.dayline.core.model.AttendanceSummary
import org.eu.blake7.dayline.core.model.CalendarMonth
import org.eu.blake7.dayline.core.model.EventKind
import org.eu.blake7.dayline.core.model.FormField
import org.eu.blake7.dayline.core.model.MonthRef
import org.eu.blake7.dayline.core.model.Notice
import org.eu.blake7.dayline.core.model.PortalBlock
import org.eu.blake7.dayline.core.model.nextSchoolDay
import org.eu.blake7.dayline.core.model.PortalForm
import org.eu.blake7.dayline.core.model.ProviderType
import org.eu.blake7.dayline.core.model.School
import org.eu.blake7.dayline.core.model.Task
import org.eu.blake7.dayline.core.model.ThemeMode
import org.eu.blake7.dayline.core.model.TimetableSlot
import org.eu.blake7.dayline.core.model.julopLabel

/**
 * The five shell screens. Dashboard, Timetable and More render real data when the
 * school provides it; everything else is an honest "not wired yet" state until its
 * roadmap phase. No fake content, ever.
 */

@Composable
fun DashboardScreen(model: AppModel, school: School) {
    ScreenScaffold(title = "Today") {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 8.dp, end = 16.dp),
        ) {
            DashboardHeader(model, school)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = { model.go(Screen.Tasks) },
                    label = { Text("Tasks") },
                    leadingIcon = { Icon(Icons.Default.List, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
                AssistChip(
                    onClick = { model.go(Screen.Notices) },
                    label = { Text("Notices") },
                    leadingIcon = { Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
                AssistChip(
                    onClick = { model.openPortalPage(AppModel.PortalPage.Absence) },
                    label = { Text("Report absence") },
                )
            }
            Spacer(Modifier.height(20.dp))
            NextUpCard(model)
            if (model.settings.showTasksCard) {
                Spacer(Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))
                TasksSummaryCard(model)
            }
            if (model.settings.showNoticesCard) {
                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))
                NoticesSummaryCard(model)
            }
            if (model.settings.showPortalCard) {
                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))
                PortalCard(school)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * Greeting header: school overline, a time-of-day greeting, then the date.
 * "Viewing" appears only for caregiver accounts.
 */
@Composable
private fun DashboardHeader(model: AppModel, school: School) {
    val zone = TimeZone.currentSystemDefault()
    val today = Clock.System.todayIn(zone)
    val hour = Clock.System.now().toLocalDateTime(zone).time.hour
    val greeting = when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Hello"
    }
    Column(Modifier.fillMaxWidth()) {
        Text(
            school.name.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Text(greeting, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(2.dp))
        Text(
            "${dayNames[today.dayOfWeek]} ${formatDateShort(today)}",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val active = model.activeStudent
        if (model.students.size > 1 && active != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Viewing ${active.name}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Minutes since midnight for a slot, unparsable times sort last. */
private fun slotMinutes(slot: TimetableSlot): Int =
    slot.startTime?.let { minutesOf(it) } ?: Int.MAX_VALUE

/** Today's next class, from the live week data when a portal session exists. */
@Composable
private fun NextUpCard(model: AppModel) {
    val today: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
    val nowMinutes = Clock.System.now()
        .toLocalDateTime(TimeZone.currentSystemDefault())
        .let { it.time.hour * 60 + it.time.minute }
    val todaySlots = model.week?.days
        ?.firstOrNull { it.date == today }?.slots
        .orEmpty()
        .sortedBy(::slotMinutes)
    val upcoming = todaySlots.filter { slotMinutes(it) > nowMinutes }
    val next = upcoming.firstOrNull()
    val nextAfter = upcoming.getOrNull(1)
    val isWeekend = today.dayOfWeek == DayOfWeek.SATURDAY || today.dayOfWeek == DayOfWeek.SUNDAY

    // The hero: the primary container, the M3 pattern for emphasized content.
    val heroText = MaterialTheme.colorScheme.onPrimaryContainer
    val heroMuted = heroText.copy(alpha = 0.7f)

    PanelCard(fill = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.extraSmall) {
        Column(Modifier.padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .background(heroText, CircleShape),
            )
            Spacer(Modifier.width(8.dp))
            Text("Next class", style = MaterialTheme.typography.labelLarge, color = heroMuted)
        }
        Spacer(Modifier.height(10.dp))
        when {
            next != null -> {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        next.startTime?.let(::shortTime) ?: "",
                        style = MaterialTheme.typography.displayLarge,
                        color = heroText,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        untilLabel(slotMinutes(next) - nowMinutes),
                        style = MaterialTheme.typography.labelLarge,
                        color = heroMuted,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                if (next.period.isNotBlank()) {
                    Text(next.period, style = MaterialTheme.typography.labelLarge, color = heroMuted)
                }
                Text(next.subject, style = MaterialTheme.typography.titleLarge, color = heroText)
                val where = listOfNotNull(next.room, next.teacher).joinToString(" · ")
                if (where.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(where, style = MaterialTheme.typography.bodyMedium, color = heroMuted)
                }
                val firstMin = todaySlots.firstOrNull()?.let(::slotMinutes) ?: nowMinutes
                val lastMin = todaySlots.lastOrNull()?.let(::slotMinutes) ?: nowMinutes
                if (lastMin > firstMin) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = {
                            ((nowMinutes - firstMin).toFloat() / (lastMin - firstMin)).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        color = heroText,
                        trackColor = heroText.copy(alpha = 0.25f),
                    )
                }
                next.attendanceCode?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.labelLarge,
                        color = heroText,
                        modifier = Modifier
                            .background(heroText.copy(alpha = 0.14f), MaterialTheme.shapes.small)
                            .semantics {
                                contentDescription = "Attendance: " + (julopLabel(it) ?: it)
                            }
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
                nextAfter?.let {
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = heroText.copy(alpha = 0.18f))
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            it.startTime?.let(::shortTime) ?: "",
                            style = MaterialTheme.typography.labelLarge,
                            color = heroMuted,
                            modifier = Modifier.width(72.dp),
                        )
                        Text(it.subject, style = MaterialTheme.typography.bodyLarge, color = heroText)
                    }
                }
            }
            !model.isSignedIn -> HeroMessage(
                "Connect your portal account (More tab) to see your day.", heroMuted,
            )
            model.todayHoliday != null -> HeroMessage(
                "School's closed today: ${model.todayHoliday?.title}." + nextSchoolLine(model, today),
                heroMuted,
            )
            isWeekend -> HeroMessage("No school today. It's the weekend." + nextSchoolLine(model, today), heroMuted)
            todaySlots.isNotEmpty() -> HeroMessage(
                "No more classes today." + nextSchoolLine(model, today), heroMuted,
            )
            else -> HeroMessage(
                "No classes on the timetable this week." + nextSchoolLine(model, today), heroMuted,
            )
        }
        }
    }
}

/** "\nNext: Monday 8:45am 10TKC" from the loaded week, or "" when nothing follows. */
private fun nextSchoolLine(model: AppModel, today: LocalDate): String {
    val day = model.week?.days?.let { nextSchoolDay(it, today) } ?: return ""
    val first = day.slots.firstOrNull() ?: return ""
    val time = first.startTime?.let(::shortTime) ?: ""
    return "\nNext class: ${day.dayName} $time ${first.subject}".trimEnd()
}

/** Minutes-until wording for the hero: "in 12 min", "in 1 h 5 min". */
private fun untilLabel(minutes: Int): String = when {
    minutes < 60 -> "in $minutes min"
    minutes % 60 == 0 -> "in ${minutes / 60} h"
    else -> "in ${minutes / 60} h ${minutes % 60} min"
}

@Composable
private fun HeroMessage(text: String, color: Color) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = color)
}

@Composable
private fun SlotRow(slot: TimetableSlot, highlight: Boolean) {
    Row(
        Modifier.height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Fixed-width departure column keeps every station aligned inline.
        Text(
            slot.startTime?.let(::shortTime) ?: "",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(64.dp),
        )
        // The line: a station dot, then track down to the next dot.
        Column(
            Modifier.padding(horizontal = 10.dp).fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(10.dp)
                    .background(
                        if (slot.attendanceCode != null) {
                            attendanceColor(slot.attendanceCode!!)
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        CircleShape,
                    ),
            )
            Box(
                Modifier
                    .width(3.dp)
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
        }
        Column(Modifier.weight(1f)) {
            if (slot.period.isNotBlank()) {
                Text(
                    slot.period,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                slot.subject,
                style = if (highlight) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            )
            val where = listOfNotNull(slot.room, slot.teacher).joinToString(" · ")
            if (where.isNotBlank()) {
                Text(
                    where,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        slot.attendanceCode?.let { code ->
            // Platform badge: the attendance letter in its status color, spoken in full.
            Text(
                code,
                style = MaterialTheme.typography.labelLarge,
                color = attendanceColor(code),
                modifier = Modifier
                    .background(attendanceColor(code).copy(alpha = 0.14f), CircleShape)
                    .semantics {
                        contentDescription = "Attendance: " + (julopLabel(code) ?: code)
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

private fun minutesOf(hhmm: String): Int? {
    val parts = hhmm.split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
    return h * 60 + m
}

/** "08:45" → "8:45am", the way students read times. */
private fun shortTime(hhmm: String): String {
    val minutes = minutesOf(hhmm) ?: return hhmm
    val h24 = minutes / 60
    val m = minutes % 60
    val am = h24 < 12
    val h12 = when {
        h24 == 0 -> 12
        h24 > 12 -> h24 - 12
        else -> h24
    }
    return if (m == 0) "$h12${if (am) "am" else "pm"}" else "$h12:${m.toString().padStart(2, '0')}${if (am) "am" else "pm"}"
}

/** Week attendance as human words: "18 present · 2 late · 1 unjustified · 21 periods". */
private fun attendanceLine(s: AttendanceSummary): String {
    val parts = listOf(
        s.present.takeIf { it > 0 }?.let { "$it present" },
        s.late.takeIf { it > 0 }?.let { "$it late" },
        s.justified.takeIf { it > 0 }?.let { "$it justified" },
        s.unjustified.takeIf { it > 0 }?.let { "$it unjustified" },
        s.other.takeIf { it > 0 }?.let { "$it other" },
        s.unmarked.takeIf { it > 0 }?.let { "$it unmarked" },
    ).filterNotNull()
    return if (parts.isEmpty()) {
        "No attendance marked."
    } else {
        (parts + "${s.periods} periods").joinToString(" · ")
    }
}

@Composable
private fun AttendanceWeekCard(summary: AttendanceSummary) {
    PanelCard(Modifier.padding(horizontal = 16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Attendance this week", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                attendanceLine(summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Absence statistics over the last weeks (the portal has no stats page, so this is
 * aggregated from the JULOP codes across the weeks Dayline has fetched).
 */
@Composable
private fun AttendanceStatsCard(model: AppModel) {
    PanelCard(Modifier.padding(horizontal = 16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Absences", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            when (model.attendanceStatsState) {
                LoadState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Checking the last weeks…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LoadState.Ready -> {
                    val stats = model.attendanceStats
                    if (stats == null || stats.periods == 0) {
                        Text(
                            "No marked periods in the weeks checked.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            attendanceLine(stats),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "Across the last ${model.attendanceStatsWeeks} week" +
                                if (model.attendanceStatsWeeks == 1) "" else "s",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    (model.attendanceStatsState as? LoadState.Error)?.let {
                        Text(
                            it.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(4.dp))
                        if (it.expired) ExpiredSignInRow(model)
                    }
                    TextButton(onClick = { model.loadAttendanceSummary() }) {
                        Text("Check the last 10 weeks")
                    }
                    TextButton(onClick = { model.openPortalPage(AppModel.PortalPage.Absence) }) {
                        Text("Report an absence")
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticesSummaryCard(model: AppModel) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { model.go(Screen.Notices) }
            .padding(vertical = 4.dp),
    ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text("Notices", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(4.dp))
            when {
                model.notices.isEmpty() -> Text(
                    "No notices loaded yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> {
                    model.notices.take(3).forEach { notice ->
                        Text(
                            notice.title,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                        )
                    }
                    if (model.notices.size > 3) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "and ${model.notices.size - 3} more",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
    }
}

@Composable
private fun PortalCard(school: School) {
    val openUrl = rememberOpenUrl()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { openUrl(school.portalUrl) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Portal access", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                school.portalUrl.removePrefix("https://"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Default.KeyboardArrowRight,
            contentDescription = "Open school portal",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---- official results --------------------------------------------------------

/** NCEA grade text → color. */
@Composable
private fun resultColor(result: String) = when {
    result.contains("excellence", ignoreCase = true) -> MaterialTheme.colorScheme.primary
    result.contains("merit", ignoreCase = true) -> MaterialTheme.colorScheme.tertiary
    result.contains("not achieved", ignoreCase = true) -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurface
}

@Composable
fun ResultsScreen(model: AppModel) {
    BackPressHandler(enabled = true) { model.go(Screen.More) }
    LaunchedEffect(Unit) { model.refreshResults() }
    ScreenScaffold(
        title = "Results",
        actions = {
            if (model.results.isNotEmpty()) {
                IconButton(onClick = { model.refreshResults() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh results")
                }
            }
        },
    ) {
        when (model.resultsState) {
            LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            LoadState.Idle -> {}
            else -> {
                val error = (model.resultsState as? LoadState.Error)?.message
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                ) {
                    // This year's sections, or the whole history.
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !model.showAllResults,
                            onClick = { model.setAllResults(false) },
                            label = { Text("This year") },
                        )
                        FilterChip(
                            selected = model.showAllResults,
                            onClick = { model.setAllResults(true) },
                            label = { Text("All years") },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    error?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if ((model.resultsState as? LoadState.Error)?.expired == true) {
                        ExpiredSignInRow(model)
                        Spacer(Modifier.height(8.dp))
                    }
                    if (model.showAllResults && model.allResultsState is LoadState.Error) {
                        Text(
                            (model.allResultsState as LoadState.Error).message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if (model.showAllResults && model.allResultsState == LoadState.Loading) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Loading every year…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (model.displayResults.isEmpty()) {
                        EmptyState(
                            icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                            title = "No results",
                            body = "The school has not published any results for this " +
                                "account yet.",
                        ) {}
                    } else {
                        model.displayResults.forEach { section ->
                            Spacer(Modifier.height(16.dp))
                            PanelCard {
                                Column(Modifier.padding(16.dp)) {
                                    Text(section.level, style = MaterialTheme.typography.titleMedium)
                                    section.creditsEarned?.let {
                                        Text(
                                            "$it credits earned",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    section.groups.forEach { group ->
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            group.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        group.standards.forEach { standard ->
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 6.dp),
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        standard.name,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                    )
                                                    Text(
                                                        listOfNotNull(
                                                            standard.id.ifEmpty { null },
                                                            standard.grade,
                                                            "${standard.credits} credits",
                                                        ).joinToString(" · "),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                Text(
                                                    standard.result,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = resultColor(standard.result),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

// ---- tasks (local, no account) ----------------------------------------------

/** Due-soon summary; tapping it opens the full task list. */
@Composable
private fun TasksSummaryCard(model: AppModel) {
    val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
    val open = model.tasks.filter { !it.done }.sortedWith(compareBy(nullsLast()) { it.due })
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { model.go(Screen.Tasks) }
            .padding(vertical = 4.dp),
    ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.List,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text("Tasks", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                Text(
                    "${open.size} open",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(4.dp))
            if (open.isEmpty()) {
                Text(
                    "Nothing due. Tap to add homework and deadlines.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                open.take(3).forEach { task ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            task.title,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            dueLabel(task.due, today),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isOverdue(task.due, today)) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
                if (open.size > 3) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "and ${open.size - 3} more",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
    }
}

/** Days-until wording: "today", "tomorrow", "in 3 days", "overdue". */
private fun dueLabel(due: LocalDate?, today: LocalDate): String {
    due ?: return ""
    return when (val days = due.toEpochDays() - today.toEpochDays()) {
        0L -> "today"
        1L -> "tomorrow"
        in 2..13 -> "in $days days"
        else -> formatDateShort(due)
    }
}

private fun isOverdue(due: LocalDate?, today: LocalDate): Boolean =
    due != null && due < today

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(model: AppModel) {
    BackPressHandler(enabled = true) { model.go(Screen.Dashboard) }
    var newTitle by remember { mutableStateOf("") }
    var due by remember { mutableStateOf<LocalDate?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = due?.atStartOfDayIn(TimeZone.UTC)?.toEpochMilliseconds(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    due = pickerState.selectedDateMillis?.let { millisToDate(it) }
                    showDatePicker = false
                }) { Text("Set due date") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
    ScreenScaffold(title = "Tasks") {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Add a task") },
                    singleLine = true,
                )
                Spacer(Modifier.width(8.dp))
                AssistChip(
                    onClick = { showDatePicker = true },
                    label = { Text(due?.let(::formatDateShort) ?: "No due date") },
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Button(
                    onClick = {
                        model.addTask(newTitle, due)
                        newTitle = ""
                        due = null
                    },
                    enabled = newTitle.isNotBlank(),
                ) { Text("Add task") }
            }
            if (model.tasks.isEmpty()) {
                EmptyState(
                    icon = { Icon(Icons.Default.List, contentDescription = null) },
                    title = "No tasks",
                    body = "Homework and deadlines you add here stay on this device. " +
                        "Nothing is shared with your school.",
                ) {}
            } else {
                val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                ) {
                    items(model.tasks, key = { it.id }) { task ->
                        TaskRow(
                            task = task,
                            today = today,
                            onToggle = { model.toggleTask(task.id) },
                            onDelete = { model.deleteTask(task.id) },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskRow(task: Task, today: LocalDate, onToggle: () -> Unit, onDelete: () -> Unit) {
    PanelCard {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = task.done, onCheckedChange = { onToggle() })
            Column(Modifier.weight(1f)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (task.done) TextDecoration.LineThrough else null,
                    color = if (task.done) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                val taskDue = task.due
                if (taskDue != null) {
                    Text(
                        if (task.done) formatDateShort(taskDue) else dueLabel(taskDue, today),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (!task.done && isOverdue(taskDue, today)) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Close, contentDescription = "Delete task")
            }
        }
    }
}

/** Epoch millis (the DatePicker's unit) ↔ LocalDate, pinned to UTC so the day is stable. */
private fun millisToDate(millis: Long): LocalDate =
    kotlinx.datetime.Instant.fromEpochMilliseconds(millis)
        .toLocalDateTime(TimeZone.UTC).date

@Composable
fun TimetableScreen(model: AppModel, school: School) {
    LaunchedEffect(school.id) { model.refreshWeek() }
    ScreenScaffold(
        title = "Timetable",
        actions = {
            if (model.week != null) {
                IconButton(onClick = { model.refreshWeek() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh timetable")
                }
            }
        },
    ) {
        when (model.weekState) {
            LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            LoadState.Idle -> {
                val openUrl = rememberOpenUrl()
                EmptyState(
                    icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                    title = "Not connected",
                    body = "Connect your portal account from the More tab to load your week.",
                ) {
                    OutlinedButton(onClick = { openUrl(school.portalUrl) }) { Text("Open the portal") }
                }
            }
            else -> {
                val error = (model.weekState as? LoadState.Error)?.message
                val week = model.week
                Column(Modifier.fillMaxWidth()) {
                    error?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    if ((model.weekState as? LoadState.Error)?.expired == true) {
                        Row(Modifier.padding(horizontal = 16.dp)) { ExpiredSignInRow(model) }
                    }
                    if (week == null || week.days.isEmpty()) {
                        EmptyState(
                            icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                            title = "No week loaded",
                            body = "The portal returned no timetable for this week.",
                        ) {}
                    } else {
                        WeekHeader(model, week.weekNumber, week.prevWeek, week.nextWeek)
                        val summary = AttendanceSummary.ofWeek(week)
                        if (summary.periods > 0) {
                            AttendanceWeekCard(summary)
                            Spacer(Modifier.height(12.dp))
                            AttendanceStatsCard(model)
                            Spacer(Modifier.height(12.dp))
                        }
                        val listState = rememberLazyListState()
                        // Open on today, when today is in the loaded week.
                        LaunchedEffect(week.weekNumber) {
                            val w = week
                            if (model.viewingCurrentWeek && w != null) {
                                val idx = w.days.indexOfFirst {
                                    it.date == Clock.System.todayIn(TimeZone.currentSystemDefault())
                                }
                                if (idx > 0) listState.scrollToItem(idx)
                            }
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                        ) {
                            items(week.days, key = { it.date.toString() }) { day ->
                                DayCard(day)
                                Spacer(Modifier.height(8.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekHeader(model: AppModel, weekNumber: Int?, prev: Int?, next: Int?) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { prev?.let(model::showWeek) }, enabled = prev != null) {
            Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Previous week")
        }
        Spacer(Modifier.weight(1f))
        Text(
            weekNumber?.let { "Week $it" } ?: "This week",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.weight(1f))
        IconButton(onClick = { next?.let(model::showWeek) }, enabled = next != null) {
            Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Next week")
        }
    }
}

@Composable
private fun DayCard(day: org.eu.blake7.dayline.core.model.TimetableDay) {
    val today: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(day.dayName, style = MaterialTheme.typography.titleMedium)
                if (day.date == today) {
                    Spacer(Modifier.width(8.dp))
                    AssistChip(onClick = {}, label = { Text("Today") })
                }
                Spacer(Modifier.weight(1f))
                Text(
                    formatDateShort(day.date),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (day.date == today) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (day.slots.isEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "No classes",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Spacer(Modifier.height(8.dp))
                day.slots.forEach { slot ->
                    SlotRow(slot, highlight = false)
                    Spacer(Modifier.height(4.dp))
                }
            }
    }
}

@Composable
fun CalendarScreen(model: AppModel, school: School) {
    LaunchedEffect(school.id) { model.refreshCalendar() }
    ScreenScaffold(
        title = "Calendar",
        actions = {
            if (model.calendar != null) {
                IconButton(onClick = { model.refreshCalendar() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh calendar")
                }
            }
        },
    ) {
        when (model.calendarState) {
            LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            LoadState.Idle -> {
                val openUrl = rememberOpenUrl()
                EmptyState(
                    icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                    title = "Not connected",
                    body = "Connect your portal account from the More tab to see the " +
                        "school calendar.",
                ) {
                    OutlinedButton(onClick = { openUrl(school.portalUrl) }) { Text("Open the portal") }
                }
            }
            else -> {
                val error = (model.calendarState as? LoadState.Error)?.message
                val cal = model.calendar
                Column(Modifier.fillMaxWidth()) {
                    error?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    if ((model.calendarState as? LoadState.Error)?.expired == true) {
                        Row(Modifier.padding(horizontal = 16.dp)) { ExpiredSignInRow(model) }
                    }
                    if (cal == null) {
                        EmptyState(
                            icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                            title = "No calendar",
                            body = "The calendar could not be loaded.",
                        ) {}
                    } else {
                        MonthHeader(model, cal.year, cal.month, cal.prevMonth, cal.nextMonth)
                        if (cal.events.isEmpty()) {
                            EmptyState(
                                icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                                title = "Nothing this month",
                                body = "The school has not published any events for " +
                                    "${monthNames[Month(cal.month)]} ${cal.year}.",
                            ) {}
                        } else {
                            CalendarEventList(cal)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthHeader(model: AppModel, year: Int, month: Int, prev: MonthRef?, next: MonthRef?) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { prev?.let(model::showCalendarMonth) }, enabled = prev != null) {
            Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Previous month")
        }
        Spacer(Modifier.weight(1f))
        Text(
            "${monthNames[Month(month)]} $year",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.weight(1f))
        IconButton(onClick = { next?.let(model::showCalendarMonth) }, enabled = next != null) {
            Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Next month")
        }
    }
}

@Composable
private fun CalendarEventList(cal: CalendarMonth) {
    val today: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
    val byDate = cal.events.groupBy { it.date }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    ) {
        byDate.forEach { (date, events) ->
            item(key = date.toString()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        formatDate(date),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (date == today) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
                Spacer(Modifier.height(4.dp))
                events.forEach { event ->
                    PanelCard {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(event.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            if (event.kind != EventKind.Event) {
                                AssistChip(onClick = {}, label = { Text(event.kind.name.lowercase()) })
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
fun NoticesScreen(model: AppModel, school: School) {
    LaunchedEffect(school.id) { model.refreshNotices() }
    ScreenScaffold(
        title = "Notices",
        actions = {
            IconButton(onClick = { model.refreshNotices() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh notices")
            }
        },
    ) {
        Column(Modifier.fillMaxWidth()) {
            if (model.noticeHistory.isNotEmpty()) {
                OutlinedTextField(
                    value = model.noticeQuery,
                    onValueChange = model::searchNotices,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text("Search your notice history") },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = "Search notices")
                    },
                    singleLine = true,
                )
            }
            when (model.noticesState) {
                LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                LoadState.Idle -> {}
                else -> {
                    val error = (model.noticesState as? LoadState.Error)?.message
                    Column(Modifier.fillMaxWidth()) {
                        error?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        if (model.notices.isEmpty()) {
                            EmptyState(
                                icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                                title = "No notices",
                                body = when {
                                    model.noticeQuery.isNotBlank() ->
                                        "Nothing in your notice history matches \"${model.noticeQuery}\"."
                                    school.providerType == ProviderType.KAMAR_WS ->
                                        "Sign in on the More tab to read your school's daily notices."
                                    else -> "Nothing published for today."
                                },
                            ) {}
                        } else {
                            LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
                                items(model.notices, key = { it.id }) { notice ->
                                    NoticeCard(notice)
                                    Spacer(Modifier.height(12.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A bulletin: category tag up top, headline, then the body, date to the right. */
@Composable
private fun NoticeCard(notice: Notice) {
    PanelCard {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    notice.category.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier
                        .background(
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f),
                            MaterialTheme.shapes.small,
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    formatDate(notice.date),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(notice.title, style = MaterialTheme.typography.titleMedium)
            if (notice.body.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    notice.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                )
            }
        }
    }
}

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
                "Signed in as " +
                    (model.activeAccount?.name?.ifEmpty { null } ?: "portal account"),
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

            PanelCard {
                Column(Modifier.padding(16.dp)) {
                    Text("On the portal", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "The school's own pages, with your session. Absence reports " +
                            "reach the office exactly like the portal's form.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    PortalLinkRow("Report an absence") {
                        model.openPortalPage(AppModel.PortalPage.Absence)
                    }
                    nativePortalPages.forEach { (label, path) ->
                        PortalLinkRow(label) {
                            model.openPortalPage(AppModel.PortalPage.Tables(label, path))
                        }
                    }
                    formPortalPages.forEach { (label, path) ->
                        PortalLinkRow(label) {
                            model.openPortalPage(AppModel.PortalPage.Form(label, path))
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
                        "Dayline 0.1. An independent, open-source frontend for school portals.",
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

private fun themeModeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "System theme"
    ThemeMode.LIGHT -> "Light theme"
    ThemeMode.DARK -> "Dark theme"
}

/** A full-width tappable row for portal destinations: label, stretch, chevron. */
@Composable
private fun PortalLinkRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(
            Icons.Default.KeyboardArrowRight,
            contentDescription = "Open $label",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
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
                SettingsSwitchRow(
                    label = "Wallpaper colors",
                    description = "Use your device wallpaper palette (Android 12+)",
                    checked = settings.dynamicColor,
                ) { on -> model.updateSettings { it.copy(dynamicColor = on) } }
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
            Spacer(Modifier.height(16.dp))

            SettingsSection("Reminders") {
                SettingsSwitchRow(
                    label = "Reminder notifications",
                    description = "Tasks due today and your next class, checked in the background",
                    checked = settings.remindersEnabled,
                ) { on -> model.updateSettings { it.copy(remindersEnabled = on) } }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ---- shared bits -----------------------------------------------------------

fun providerLabel(type: ProviderType): String = when (type) {
    ProviderType.KAMAR_WS -> "KAMAR web services"
    ProviderType.PUBLIC_FEED -> "Public notices feed"
    ProviderType.PORTAL_ONLY -> "Portal link only"
}

/** Portal pages with native screens: tables, documents, careers and the absence form. */
private val nativePortalPages = listOf(
    "School reports" to "/reports",
    "Caregiver details" to "/caregiver_details",
    "Medical details" to "/medical_details",
    "Groups" to "/groups",
    "Financial" to "/financial",
    "Awards" to "/results_awards",
    "Careers and pathways" to "/careers_pathways",
)

/** Portal pages whose form is rendered natively and replayed to the portal. */
private val formPortalPages = listOf(
    "Change portal password" to "/details/change_password",
    "Data sharing" to "/details/data_sharing",
    "Course selection" to "/courseselection",
)

private val dayNames = mapOf(
    DayOfWeek.MONDAY to "Monday", DayOfWeek.TUESDAY to "Tuesday",
    DayOfWeek.WEDNESDAY to "Wednesday", DayOfWeek.THURSDAY to "Thursday",
    DayOfWeek.FRIDAY to "Friday", DayOfWeek.SATURDAY to "Saturday",
    DayOfWeek.SUNDAY to "Sunday",
)

private val monthNames = mapOf(
    Month.JANUARY to "January", Month.FEBRUARY to "February", Month.MARCH to "March",
    Month.APRIL to "April", Month.MAY to "May", Month.JUNE to "June",
    Month.JULY to "July", Month.AUGUST to "August", Month.SEPTEMBER to "September",
    Month.OCTOBER to "October", Month.NOVEMBER to "November", Month.DECEMBER to "December",
)

fun formatDate(date: LocalDate): String =
    "${dayNames[date.dayOfWeek]} ${date.dayOfMonth} ${monthNames[date.month]}"

/** "30 November", without the weekday (the day title already carries it). */
fun formatDateShort(date: LocalDate): String =
    "${date.dayOfMonth} ${monthNames[date.month]}"

/** Screen frame: title row over width-constrained content. */
@Composable
fun ScreenScaffold(
    title: String,
    actions: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.weight(1f))
            actions()
        }
        HorizontalDivider()
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                content()
            }
        }
    }
}

/**
 * The one card style used across the app: a standard Material card with default
 * tonal styling. [onClick] makes it clickable; [fill] recolors it (the hero uses
 * the primary container).
 */
@Composable
internal fun PanelCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    fill: Color? = null,
    shape: Shape = MaterialTheme.shapes.large,
    content: @Composable () -> Unit,
) {
    val colors = fill?.let { CardDefaults.cardColors(containerColor = it) } ?: CardDefaults.cardColors()
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier, shape = shape, colors = colors) {
            Column(Modifier.fillMaxWidth()) { content() }
        }
    } else {
        Card(modifier = modifier, shape = shape, colors = colors) {
            Column(Modifier.fillMaxWidth()) { content() }
        }
    }
}

/** Attendance status colors from the scheme: primary present, tertiary late, error unjustified. */
@Composable
private fun attendanceColor(code: String): Color = when (code.uppercase()) {
    "P" -> MaterialTheme.colorScheme.primary
    "L" -> MaterialTheme.colorScheme.tertiary
    "U", "X" -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

// ---- portal pages, rendered natively ----------------------------------------

/**
 * A portal page (reports, finances, medical and caregiver details, groups, awards)
 * rendered from its generic blocks: headings, text, tables and links, in document
 * order. Report downloads fetch with the session and open in the platform viewer.
 */
@Composable
fun PortalPageScreen(model: AppModel) {
    val page = model.portalPage
    if (page !is AppModel.PortalPage.Tables) return
    BackPressHandler(enabled = true) { model.closePortalPage() }
    ScreenScaffold(
        title = page.title,
        actions = {
            IconButton(onClick = { model.closePortalPage() }) {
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
    if (page !is AppModel.PortalPage.Form) return
    BackPressHandler(enabled = true) { model.closePortalPage() }
    ScreenScaffold(
        title = page.title,
        actions = {
            IconButton(onClick = { model.closePortalPage() }) {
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
            IconButton(onClick = { model.closePortalPage() }) {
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

/** Shown next to session-expired errors: recover in place, no trip to the More tab. */
@Composable
private fun ExpiredSignInRow(model: AppModel) {
    if (model.school?.providerType != ProviderType.PUBLIC_FEED) return
    OutlinedButton(onClick = { model.openPortalLogin() }) { Text("Sign in again") }
}

@Composable
fun EmptyState(
    icon: @Composable () -> Unit,
    title: String,
    body: String,
    trailing: @Composable () -> Unit,
) {
    Column(
        Modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The icon sits in a tonal chip so every empty state reads the same way.
        Box(
            Modifier
                .size(56.dp)
                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            icon()
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        trailing()
    }
}
