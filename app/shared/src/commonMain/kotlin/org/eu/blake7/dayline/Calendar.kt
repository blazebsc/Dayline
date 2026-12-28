package org.eu.blake7.dayline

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
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.eu.blake7.dayline.core.model.CalendarMonth
import org.eu.blake7.dayline.core.model.EventKind
import org.eu.blake7.dayline.core.model.MonthRef
import org.eu.blake7.dayline.core.model.School




@Composable
fun CalendarScreen(model: AppModel, school: School) {
    LaunchedEffect(school.id) { model.refreshCalendar() }
    ScreenScaffold(
        title = "Calendar",
        actions = {
            if (model.calendar != null) {
                IconButton(onClick = { model.refreshCalendar() }, modifier = Modifier.gestureSafe()) {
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
                            body = if ((model.calendarState as? LoadState.Error)?.expired == true) {
                                "Sign in again to load the calendar."
                            } else {
                                "The calendar could not be loaded."
                            },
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
        IconButton(
            onClick = { prev?.let(model::showCalendarMonth) },
            enabled = prev != null,
            modifier = Modifier.gestureSafe(),
        ) {
            Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Previous month")
        }
        Spacer(Modifier.weight(1f))
        Text(
            "${monthNames[Month(month)]} $year",
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.weight(1f))
        IconButton(
            onClick = { next?.let(model::showCalendarMonth) },
            enabled = next != null,
            modifier = Modifier.gestureSafe(),
        ) {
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
                    if (date == today) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50)),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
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
                Spacer(Modifier.height(6.dp))
                events.forEach { event ->
                    PanelCard {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(width = 4.dp, height = 22.dp)
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                event.title,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (event.kind != EventKind.Event) {
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    event.kind.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier
                                        .background(
                                            MaterialTheme.colorScheme.secondaryContainer,
                                            RoundedCornerShape(8.dp),
                                        )
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
