package com.hmilyld.daytrail.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.core.DistanceFormat
import com.hmilyld.daytrail.domain.TripSummary
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/**
 * 行程列表的一行：标题（城市序列）+ 日期 / 天数 / 里程。
 *
 * 历史页的「最近行程」与「全部行程」共用，避免两处各写一套。
 */
@Composable
fun TripListRow(
    trip: TripSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val untitled = stringResource(R.string.trip_untitled, trip.dayCount)
    val title = TripFormat.title(trip, untitled, stringResource(R.string.trip_route_separator))
    val range = TripFormat.dateRange(trip, stringResource(R.string.trip_date_separator))
    val meta =
        stringResource(
            R.string.trip_row_meta,
            range,
            trip.dayCount,
            DistanceFormat.kilometers(trip.distanceMeters),
        )
    val spoken = stringResource(R.string.trip_row_desc, title, meta)
    val openLabel = stringResource(R.string.trip_open)

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .heightIn(min = 64.dp)
                .clearAndSetSemantics {
                    contentDescription = spoken
                    onClick(label = openLabel) {
                        onClick()
                        true
                    }
                }.padding(vertical = TrailSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = TrailSpacing.hairline),
            )
        }
        TrailingChevron()
    }
}
