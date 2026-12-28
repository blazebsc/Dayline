package org.eu.blake7.dayline

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.eu.blake7.dayline.core.model.AttendanceSummary
import org.eu.blake7.dayline.core.model.School
import org.eu.blake7.dayline.core.model.TimetableSlot
import org.eu.blake7.dayline.core.model.julopLabel

/** Minutes since midnight for a slot, unparsable times sort last. */
internal fun slotMinutes(slot: TimetableSlot): Int =
    slot.startTime?.let { minutesOf(it) } ?: Int.MAX_VALUE





@Composable
private fun SlotRow(slot: TimetableSlot, highlight: Boolean) {
    Row(
        Modifier.height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Fixed-width time column keeps every period aligned.
        Text(
            slot.startTime?.let(::shortTime) ?: "",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(56.dp),
        )
        // Timeline: tonal station marker joined by a soft track.
        Column(
            Modifier.padding(horizontal = 11.dp).fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val dotColor = if (slot.attendanceCode != null) {
                attendanceColor(slot.attendanceCode!!)
            } else {
                MaterialTheme.colorScheme.primary
            }
            Box(
                Modifier
                    .size(18.dp)
                    .background(dotColor.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(7.dp).background(dotColor, CircleShape))
            }
            Box(
                Modifier
                    .width(2.dp)
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
        }
        Column(Modifier.weight(1f)) {
            if (slot.period.isNotBlank()) {
                Text(
                    slot.period,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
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
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}


internal fun minutesOf(hhmm: String): Int? {
    val parts = hhmm.split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
    return h * 60 + m
}


/** "08:45" → "8:45am", the way students read times. */
internal fun shortTime(hhmm: String): String {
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





/** "92% attended" for a summary, or null when nothing is marked. */
private fun attendancePercentLine(s: AttendanceSummary): String? =
    s.attendancePercent?.let { "${it.roundToInt()}% attended" }

@Composable
private fun AttendanceWeekCard(summary: AttendanceSummary) {
    PanelCard(Modifier.padding(horizontal = 20.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Attendance this week",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    attendanceLine(summary),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            attendancePercentLine(summary)?.let { pct ->
                Spacer(Modifier.width(12.dp))
                Text(
                    pct.substringBefore(" "),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/**
 * Weekly attendance bars (oldest → newest), percentage under each bar.
 * Green from 90%, amber 80–89%, red below — same scheme roles as the
 * per-period badges. Weeks with nothing marked show an en-dash.
 */
@Composable
private fun AttendanceBarChart(weeks: List<AttendanceSummary>) {
    val values = weeks.map { it.attendancePercent }
    val scheme = MaterialTheme.colorScheme
    val spoken = values.mapIndexedNotNull { i, v ->
        v?.let { "Week ${i + 1}: ${it.roundToInt()}%" }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Weekly attendance. " + spoken.joinToString(", ") },
    ) {
        Canvas(Modifier.fillMaxWidth().height(108.dp)) {
            val slotW = size.width / values.size
            // Cap bar width so a 1–3 week history doesn't render giant slabs.
            val barW = minOf(slotW * 0.55f, 40.dp.toPx())
            values.forEachIndexed { i, v ->
                if (v != null) {
                    val h = (size.height * (v / 100.0).toFloat()).coerceAtLeast(6f)
                    val color = when {
                        v >= 90 -> scheme.primary
                        v >= 80 -> scheme.tertiary
                        else -> scheme.error
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(i * slotW + (slotW - barW) / 2f, size.height - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(6f, 6f),
                    )
                }
            }
            drawLine(
                scheme.outlineVariant,
                Offset(0f, size.height),
                Offset(size.width, size.height),
                strokeWidth = 2f,
            )
        }
        Row(Modifier.fillMaxWidth()) {
            // A full year has ~40 bars; label a subset so they stay readable.
            values.forEachIndexed { i, v ->
                val show = values.size <= 14 || i == values.lastIndex || (i + 1) % 4 == 0
                Text(
                    if (show) v?.let { "${it.roundToInt()}%" } ?: "–" else "",
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}





/**
 * Absence statistics over the last weeks (the portal has no stats page, so this is
 * aggregated from the JULOP codes across the weeks Dayline has fetched).
 */
@Composable
private fun AttendanceStatsCard(model: AppModel) {
    PanelCard(Modifier.padding(horizontal = 20.dp)) {
        Column(Modifier.padding(18.dp)) {
            Text(
                "Attendance history",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(4.dp))
            Text("Absences", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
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
                        attendancePercentLine(stats)?.let { pct ->
                            Text(
                                pct.substringBefore(" "),
                                style = MaterialTheme.typography.displayMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "attended",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                        if (model.attendanceWeeks.any { it.attendancePercent != null }) {
                            AttendanceBarChart(model.attendanceWeeks)
                            Spacer(Modifier.height(8.dp))
                        }
                        Text(
                            attendanceLine(stats),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            when {
                                model.attendanceYearLoaded ->
                                    "Across the full year · ${model.attendanceStatsWeeks} weeks"
                                model.attendanceStatsWeeks == 1 -> "Across 1 week"
                                else -> "Across the last ${model.attendanceStatsWeeks} weeks"
                            },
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
                    TextButton(onClick = { model.loadAttendanceSummary(fullYear = true) }) {
                        Text("Check the full year")
                    }
                    TextButton(onClick = { model.openPortalPage(PortalPagesModel.PortalPage.Absence) }) {
                        Text("Report an absence")
                    }
                }
            }
        }
    }
}





@Composable
fun TimetableScreen(model: AppModel, school: School) {
    LaunchedEffect(school.id) { model.refreshWeek() }
    ScreenScaffold(
        title = "Timetable",
        actions = {
            if (model.week != null) {
                IconButton(onClick = { model.refreshWeek() }, modifier = Modifier.gestureSafe()) {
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
                            body = if ((model.weekState as? LoadState.Error)?.expired == true) {
                                "Sign in again to load your week."
                            } else {
                                "The portal returned no timetable for this week."
                            },
                        ) {}
                    } else {
                        WeekHeader(model, week.weekNumber, week.prevWeek, week.nextWeek)
                        val summary = AttendanceSummary.ofWeek(week)
                        if (summary.periods > 0) {
                            AttendanceWeekCard(summary)
                            Spacer(Modifier.height(12.dp))
                        }
                        // Stats stay reachable even on holiday/empty weeks so the
                        // year/10-week check doesn't disappear outside term time.
                        AttendanceStatsCard(model)
                        Spacer(Modifier.height(12.dp))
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
                                Spacer(Modifier.height(12.dp))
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
        IconButton(
            onClick = { prev?.let(model::showWeek) },
            enabled = prev != null,
            modifier = Modifier.gestureSafe(),
        ) {
            Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Previous week")
        }
        Spacer(Modifier.weight(1f))
        Text(
            weekNumber?.let { "Week $it" } ?: "This week",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.weight(1f))
        IconButton(
            onClick = { next?.let(model::showWeek) },
            enabled = next != null,
            modifier = Modifier.gestureSafe(),
        ) {
            Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Next week")
        }
    }
}





@Composable
private fun DayCard(day: org.eu.blake7.dayline.core.model.TimetableDay) {
    val today: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
    val isToday = day.date == today
    PanelCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(day.dayName, style = MaterialTheme.typography.titleLarge)
                if (isToday) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Today",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .background(
                                MaterialTheme.colorScheme.primaryContainer,
                                CircleShape,
                            )
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    formatDateShort(day.date),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isToday) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (day.slots.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "No classes",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))
                day.slots.forEachIndexed { index, slot ->
                    SlotRow(slot, highlight = false)
                    if (index < day.slots.lastIndex) Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}





/** Attendance status colors from the scheme: primary present, tertiary late, error unjustified. */
@Composable
internal fun attendanceColor(code: String): Color = when (code.uppercase()) {
    "P" -> MaterialTheme.colorScheme.primary
    "L" -> MaterialTheme.colorScheme.tertiary
    "U", "X" -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

// ---- portal pages, rendered natively ----------------------------------------
