package org.eu.blake7.dayline

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp




/** NCEA grade text → color. */
@Composable
private fun resultColor(result: String) = when {
    result.contains("excellence", ignoreCase = true) ||
        result.contains("exceeding", ignoreCase = true) -> MaterialTheme.colorScheme.primary
    result.contains("merit", ignoreCase = true) ||
        result.contains("proficient", ignoreCase = true) -> MaterialTheme.colorScheme.tertiary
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
            // Always available so a failed/empty first load can be retried in place.
            IconButton(onClick = { model.refreshResults() }, modifier = Modifier.gestureSafe()) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh results")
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
                                            Column(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 7.dp),
                                            ) {
                                                Text(
                                                    standard.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    listOfNotNull(
                                                        standard.id.ifEmpty { null },
                                                        standard.grade,
                                                        "${standard.credits} credits",
                                                    ).joinToString(" · "),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                if (standard.result.isNotBlank()) {
                                                    Spacer(Modifier.height(6.dp))
                                                    val color = resultColor(standard.result)
                                                    Text(
                                                        standard.result,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = color,
                                                        modifier = Modifier
                                                            .background(color.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                                                            .padding(horizontal = 9.dp, vertical = 3.dp),
                                                    )
                                                }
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
