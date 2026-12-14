package org.eu.blake7.dayline

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.time.Clock
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlinx.datetime.toLocalDateTime
import org.eu.blake7.dayline.core.model.nextSchoolDay
import org.eu.blake7.dayline.core.model.School
import org.eu.blake7.dayline.core.model.julopLabel




@Composable
fun DashboardScreen(model: AppModel, school: School) {
    ScreenScaffold(title = "Today") {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 900.dp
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
                    onClick = { model.openPortalPage(PortalPagesModel.PortalPage.Absence) },
                    label = { Text("Report absence") },
                )
            }
            Spacer(Modifier.height(20.dp))
            if (wide) {
                // Desktop layout: Next Up takes the main column, summaries the side.
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1.25f)) {
                        NextUpCard(model)
                    }
                    Spacer(Modifier.width(24.dp))
                    Column(Modifier.weight(1f)) {
                        var first = true
                        if (model.settings.showTasksCard) {
                            TasksSummaryCard(model)
                            first = false
                        }
                        if (model.settings.showNoticesCard) {
                            if (!first) {
                                Spacer(Modifier.height(16.dp))
                                HorizontalDivider()
                                Spacer(Modifier.height(16.dp))
                            }
                            NoticesSummaryCard(model)
                            first = false
                        }
                        if (model.settings.showPortalCard) {
                            if (!first) {
                                Spacer(Modifier.height(16.dp))
                                HorizontalDivider()
                                Spacer(Modifier.height(16.dp))
                            }
                            PortalCard(school)
                        }
                    }
                }
            } else {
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
            }
            Spacer(Modifier.height(24.dp))
        }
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
            model.school?.providerType == org.eu.blake7.dayline.core.model.ProviderType.PORTAL_ONLY -> HeroMessage(
                "This school only offers a portal link in Dayline. Open the portal below for your day.",
                heroMuted,
            )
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
internal fun dueLabel(due: LocalDate?, today: LocalDate): String {
    due ?: return ""
    return when (val days = due.toEpochDays() - today.toEpochDays()) {
        0L -> "today"
        1L -> "tomorrow"
        in 2..13 -> "in $days days"
        else -> formatDateShort(due)
    }
}


internal fun isOverdue(due: LocalDate?, today: LocalDate): Boolean =
    due != null && due < today
