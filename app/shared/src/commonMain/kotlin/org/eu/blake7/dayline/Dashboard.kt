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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.time.Clock
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlinx.datetime.toLocalDateTime
import org.eu.blake7.dayline.core.model.School
import org.eu.blake7.dayline.core.model.julopLabel
import org.eu.blake7.dayline.core.model.nextSchoolDay

@Composable
fun DashboardScreen(model: AppModel, school: School) {
    ScreenScaffold(title = "Today") {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 900.dp
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, top = 16.dp, end = 20.dp),
            ) {
                DashboardHeader(model, school)
                Spacer(Modifier.height(20.dp))
                ActionStrip(model, compact = !wide)
                Spacer(Modifier.height(20.dp))
                if (wide) {
                    // Desktop layout: Next Up leads the left column; cards stack on the right.
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1.2f)) {
                            NextUpCard(model)
                        }
                        Spacer(Modifier.width(20.dp))
                        Column(Modifier.weight(1f)) {
                            var first = true
                            if (model.settings.showTasksCard) {
                                TasksSummaryCard(model)
                                first = false
                            }
                            if (model.settings.showNoticesCard) {
                                if (!first) Spacer(Modifier.height(16.dp))
                                NoticesSummaryCard(model)
                                first = false
                            }
                            if (model.settings.showPortalCard) {
                                if (!first) Spacer(Modifier.height(16.dp))
                                PortalCard(school)
                            }
                        }
                    }
                } else {
                    NextUpCard(model)
                    if (model.settings.showTasksCard) {
                        Spacer(Modifier.height(16.dp))
                        TasksSummaryCard(model)
                    }
                    if (model.settings.showNoticesCard) {
                        Spacer(Modifier.height(16.dp))
                        NoticesSummaryCard(model)
                    }
                    if (model.settings.showPortalCard) {
                        Spacer(Modifier.height(16.dp))
                        PortalCard(school)
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

/** Greeting masthead with school overline and a tonal Material You date chip. */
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
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                school.name.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(greeting, style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                "${dayNames[today.dayOfWeek]} ${formatDateShort(today)}",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val active = model.activeStudent
            if (model.students.size > 1 && active != null) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = CircleShape,
                ) {
                    Text(
                        "Viewing ${active.name}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        // Date chip: big day number over short month/weekday.
        val shortMonth = monthNames[today.month]?.take(3)?.uppercase() ?: ""
        Surface(
            modifier = Modifier
                .width(80.dp)
                .semantics { contentDescription = formatDate(today) },
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(22.dp),
        ) {
            Column(
                Modifier.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    today.dayOfMonth.toString(),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    "$shortMonth ${dayNames[today.dayOfWeek]?.take(3)?.uppercase() ?: ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

/** One tonal Material You action bar with three destinations. */
@Composable
private fun ActionStrip(model: AppModel, compact: Boolean) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
            ActionStripItem(
                label = "Tasks",
                icon = Icons.Default.List,
                modifier = Modifier.weight(1f),
            ) { model.go(Screen.Tasks) }
            ActionStripDivider()
            ActionStripItem(
                label = "Notices",
                icon = Icons.Default.Notifications,
                modifier = Modifier.weight(1f),
            ) { model.go(Screen.Notices) }
            ActionStripDivider()
            ActionStripItem(
                label = if (compact) "Absence" else "Report absence",
                icon = Icons.Default.Edit,
                modifier = Modifier.weight(1.25f),
            ) { model.openPortalPage(PortalPagesModel.PortalPage.Absence) }
        }
    }
}

@Composable
private fun ActionStripItem(
    label: String,
    icon: ImageVector,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        Spacer(Modifier.width(7.dp))
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ActionStripDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(24.dp)
            .background(MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.16f)),
    )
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

    val scheme = MaterialTheme.colorScheme
    val heroText = scheme.onPrimaryContainer
    val heroMuted = heroText.copy(alpha = 0.74f)

    PanelCard(fill = scheme.primaryContainer, shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(heroText, CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Next class",
                    style = MaterialTheme.typography.labelLarge,
                    color = heroMuted,
                )
                Spacer(Modifier.weight(1f))
                if (next != null && next.period.isNotBlank()) {
                    Text(
                        next.period,
                        style = MaterialTheme.typography.labelLarge,
                        color = heroText,
                        modifier = Modifier
                            .background(heroText.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            when {
                next != null -> {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            next.startTime?.let(::shortTime) ?: "",
                            style = MaterialTheme.typography.displayMedium,
                            color = heroText,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            untilLabel(slotMinutes(next) - nowMinutes),
                            style = MaterialTheme.typography.labelLarge,
                            color = heroText,
                            modifier = Modifier
                                .padding(bottom = 7.dp)
                                .background(heroText.copy(alpha = 0.14f), CircleShape)
                                .padding(horizontal = 11.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(next.subject, style = MaterialTheme.typography.headlineMedium, color = heroText)
                    val where = listOfNotNull(next.room, next.teacher).joinToString(" · ")
                    if (where.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(where, style = MaterialTheme.typography.bodyMedium, color = heroMuted)
                    }
                    val firstMin = todaySlots.firstOrNull()?.let(::slotMinutes) ?: nowMinutes
                    val lastMin = todaySlots.lastOrNull()?.let(::slotMinutes) ?: nowMinutes
                    if (lastMin > firstMin) {
                        Spacer(Modifier.height(18.dp))
                        LinearProgressIndicator(
                            progress = {
                                ((nowMinutes - firstMin).toFloat() / (lastMin - firstMin)).coerceIn(0f, 1f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape),
                            color = heroText,
                            trackColor = heroText.copy(alpha = 0.22f),
                        )
                    }
                    next.attendanceCode?.let {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.labelLarge,
                            color = heroText,
                            modifier = Modifier
                                .background(heroText.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                                .semantics {
                                    contentDescription = "Attendance: " + (julopLabel(it) ?: it)
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    nextAfter?.let {
                        Spacer(Modifier.height(18.dp))
                        HorizontalDivider(color = heroText.copy(alpha = 0.16f))
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Next",
                                style = MaterialTheme.typography.labelMedium,
                                color = heroMuted,
                                modifier = Modifier.width(46.dp),
                            )
                            Text(
                                it.startTime?.let(::shortTime) ?: "",
                                style = MaterialTheme.typography.labelLarge,
                                color = heroMuted,
                                modifier = Modifier.width(68.dp),
                            )
                            Text(
                                it.subject,
                                style = MaterialTheme.typography.bodyLarge,
                                color = heroText,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                model.school?.providerType == org.eu.blake7.dayline.core.model.ProviderType.PORTAL_ONLY ->
                    HeroMessage("This school only offers a portal link in Dayline. Open the portal below for your day.", heroMuted)
                !model.isSignedIn ->
                    HeroMessage("Connect your portal account in More to see your day.", heroMuted)
                model.todayHoliday != null ->
                    HeroMessage(
                        "School's closed today: ${model.todayHoliday?.title}." + nextSchoolLine(model, today),
                        heroMuted,
                    )
                isWeekend ->
                    HeroMessage("No school today. It's the weekend." + nextSchoolLine(model, today), heroMuted)
                todaySlots.isNotEmpty() ->
                    HeroMessage("No more classes today." + nextSchoolLine(model, today), heroMuted)
                else ->
                    HeroMessage("No classes on the timetable this week." + nextSchoolLine(model, today), heroMuted)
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

/** Card section header: leading icon + title + optional tonal trailing count. */
@Composable
private fun SectionHeading(icon: ImageVector, title: String, trailing: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(19.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(
                trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NoticesSummaryCard(model: AppModel) {
    val scheme = MaterialTheme.colorScheme
    PanelCard(onClick = { model.go(Screen.Notices) }) {
        Column(Modifier.padding(18.dp)) {
            SectionHeading(
                Icons.Default.Notifications,
                "Notices",
                if (model.notices.isEmpty()) null else "${model.notices.size}",
            )
            Spacer(Modifier.height(12.dp))
            when {
                model.notices.isEmpty() -> Text(
                    "No notices loaded yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                else -> {
                    model.notices.take(3).forEachIndexed { index, notice ->
                        if (index > 0) Spacer(Modifier.height(9.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(5.dp).background(scheme.primary, CircleShape))
                            Spacer(Modifier.width(9.dp))
                            Text(
                                notice.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (model.notices.size > 3) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "and ${model.notices.size - 3} more",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PortalCard(school: School) {
    val openUrl = rememberOpenUrl()
    val scheme = MaterialTheme.colorScheme
    PanelCard(onClick = { openUrl(school.portalUrl) }) {
        Column(Modifier.padding(18.dp)) {
            SectionHeading(Icons.Default.Place, "Portal")
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(38.dp)
                        .background(scheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Place,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                        tint = scheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Open the school portal", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(1.dp))
                    Text(
                        school.portalUrl.removePrefix("https://"),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Icon(
                    Icons.Default.KeyboardArrowRight,
                    contentDescription = "Open school portal",
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Due-soon summary; tapping it opens the full task list. */
@Composable
private fun TasksSummaryCard(model: AppModel) {
    val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
    val open = model.tasks.filter { !it.done }.sortedWith(compareBy(nullsLast()) { it.due })
    val scheme = MaterialTheme.colorScheme
    PanelCard(onClick = { model.go(Screen.Tasks) }) {
        Column(Modifier.padding(18.dp)) {
            SectionHeading(Icons.Default.List, "Tasks", "${open.size} open")
            Spacer(Modifier.height(12.dp))
            if (open.isEmpty()) {
                Text(
                    "Nothing due. Add homework and deadlines.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            } else {
                open.take(3).forEachIndexed { index, task ->
                    if (index > 0) Spacer(Modifier.height(9.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            task.title,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            dueLabel(task.due, today),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isOverdue(task.due, today)) scheme.error else scheme.onSurfaceVariant,
                        )
                    }
                }
                if (open.size > 3) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "and ${open.size - 3} more",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.primary,
                    )
                }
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
