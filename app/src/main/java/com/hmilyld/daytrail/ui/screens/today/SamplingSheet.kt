package com.hmilyld.daytrail.ui.screens.today

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.prefs.SamplingTier
import com.hmilyld.daytrail.ui.components.DayTrailBottomSheet
import com.hmilyld.daytrail.ui.screens.settings.SamplingTierSelector
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/**
 * 采样档位选择面板。
 *
 * 今日页上的入口收成地图角标，点开后才露出三档与各自说明：
 * 档位不是高频操作，但「今天怎么点这么少」时能当场改，不必跳去设置。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SamplingSheet(
    tier: SamplingTier,
    onSelect: (SamplingTier) -> Unit,
    onDismiss: () -> Unit,
) {
    DayTrailBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = TrailSpacing.xxl),
        ) {
            Text(
                text = stringResource(R.string.today_sampling_title),
                style = MaterialTheme.typography.titleMedium,
                modifier =
                    Modifier.padding(
                        start = TrailSpacing.lg,
                        end = TrailSpacing.lg,
                        bottom = TrailSpacing.xs,
                    ),
            )
            SamplingTierSelector(
                selected = tier,
                onSelect = { selected ->
                    onSelect(selected)
                    onDismiss()
                },
            )
            Text(
                text = stringResource(R.string.today_sampling_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier.padding(
                        start = TrailSpacing.lg,
                        end = TrailSpacing.lg,
                        top = TrailSpacing.sm,
                    ),
            )
        }
    }
}
