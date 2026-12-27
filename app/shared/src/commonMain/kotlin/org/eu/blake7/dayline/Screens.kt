package org.eu.blake7.dayline

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import org.eu.blake7.dayline.core.model.ProviderType

fun providerLabel(type: ProviderType): String = when (type) {
    ProviderType.KAMAR_WS -> "KAMAR web services"
    ProviderType.PUBLIC_FEED -> "Public notices feed"
    ProviderType.PORTAL_ONLY -> "Portal link only"
}


internal val dayNames = mapOf(
    DayOfWeek.MONDAY to "Monday", DayOfWeek.TUESDAY to "Tuesday",
    DayOfWeek.WEDNESDAY to "Wednesday", DayOfWeek.THURSDAY to "Thursday",
    DayOfWeek.FRIDAY to "Friday", DayOfWeek.SATURDAY to "Saturday",
    DayOfWeek.SUNDAY to "Sunday",
)


internal val monthNames = mapOf(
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
    // Phones keep the narrow reading column; wide windows (desktop/tablet)
    // use the room they have.
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
        val contentMax = if (maxWidth >= 760.dp) 1120.dp else 720.dp
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Row(
                    Modifier
                        .widthIn(max = contentMax)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    Spacer(Modifier.weight(1f))
                    actions()
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier
                        .widthIn(max = contentMax)
                        .fillMaxSize()
                        .padding(top = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    content()
                }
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
    val elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier, shape = shape, colors = colors, elevation = elevation) {
            Column(Modifier.fillMaxWidth()) { content() }
        }
    } else {
        Card(modifier = modifier, shape = shape, colors = colors, elevation = elevation) {
            Column(Modifier.fillMaxWidth()) { content() }
        }
    }
}





/** Shown next to session-expired errors: recover in place, no trip to the More tab. */
@Composable
internal fun ExpiredSignInRow(model: AppModel) {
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
        Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Tonal icon chip, Material You style.
        Box(
            Modifier
                .size(60.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onPrimaryContainer) {
                icon()
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        trailing()
    }
}
