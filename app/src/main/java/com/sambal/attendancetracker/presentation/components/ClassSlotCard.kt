package com.sambal.attendancetracker.presentation.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import java.time.LocalTime

private val CARD_MIN_HEIGHT = 64.dp
private val CARD_PADDING = 16.dp
private val TIME_GAP = 4.dp
private const val WEIGHT_TWO = 2

@Composable
fun ClassSlotCard(
    item: SlotDisplayItem,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CARD_MIN_HEIGHT)
                    .padding(CARD_PADDING),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.subjectName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(TIME_GAP))
                Text(
                    text = item.formattedTimeRange,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (item.weight == WEIGHT_TWO) {
                Text(
                    text = stringResource(R.string.slot_two_periods_badge),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    if (onClick != null) {
        ElevatedCard(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(),
        ) {
            content()
        }
    } else {
        ElevatedCard(
            modifier = modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(),
        ) {
            content()
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ClassSlotCardPreview() {
    AttendanceTrackerTheme {
        Surface {
            ClassSlotCard(
                item =
                    SlotDisplayItem(
                        id = "1",
                        subjectId = "s1",
                        subjectName = "Physics Lab",
                        weekday = 0,
                        timeRange = TimeRange(LocalTime.of(14, 0), LocalTime.of(15, 40)),
                        formattedTimeRange = "2:00 PM \u2013 3:40 PM",
                        weight = 2,
                    ),
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
