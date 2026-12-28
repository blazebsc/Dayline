package org.eu.blake7.dayline

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import org.eu.blake7.dayline.core.model.Notice
import org.eu.blake7.dayline.core.model.ProviderType
import org.eu.blake7.dayline.core.model.School




@Composable
fun NoticesScreen(model: AppModel, school: School) {
    LaunchedEffect(school.id) { model.refreshNotices() }
    ScreenScaffold(
        title = "Notices",
        actions = {
            IconButton(onClick = { model.refreshNotices() }, modifier = Modifier.gestureSafe()) {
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
                                icon = { Icon(Icons.Default.Notifications, contentDescription = null) },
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
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    notice.category.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier
                        .background(
                            MaterialTheme.colorScheme.tertiaryContainer,
                            MaterialTheme.shapes.small,
                        )
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    formatDate(notice.date),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(notice.title, style = MaterialTheme.typography.titleLarge)
            if (notice.body.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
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
