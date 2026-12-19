package com.hmilyld.daytrail.ui.screens.today

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.location.SamplingProfilesState
import com.hmilyld.daytrail.ui.components.DayTrailBottomSheet
import com.hmilyld.daytrail.ui.screens.settings.SamplingProfileRow
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/**
 * 采样模式选择面板。
 *
 * 今日页上的入口收成地图角标，点开后才露出全部模式与各自摘要：
 * 切换是高频操作，直接在这里完成；新建、改名、删除与恢复默认放在
 * 「设置 → 记录与省电 → 采样模式」。模式较多时面板内部可滚动。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SamplingSheet(
    state: SamplingProfilesState,
    onSelect: (String) -> Unit,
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
                    .verticalScroll(rememberScrollState())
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
            Column(modifier = Modifier.selectableGroup()) {
                state.profiles.forEach { profile ->
                    SamplingProfileRow(
                        profile = profile,
                        selected = profile.id == state.selectedId,
                        showBuiltinBadge = true,
                        onSelect = {
                            onSelect(profile.id)
                            onDismiss()
                        },
                    )
                }
            }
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
