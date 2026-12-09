package com.hmilyld.daytrail.ui.screens.today

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.push.PushTemplate
import com.hmilyld.daytrail.ui.components.SectionCard
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/**
 * 今日页的「快捷通知」卡。
 *
 * 只有配好接收方才会出现（`TodayUiState.pushEnabled`）：
 * 没配置时今日页不出现任何推送入口——一个点不动的按钮比没有按钮更糟。
 *
 * 默认点一下就发（见 `PushCoordinator.start(review = ...)`），
 * 所以在取位置的那几秒要把 chip 禁掉，否则连点会发多条。
 */
@Composable
internal fun QuickNotifyCard(
    templates: List<PushTemplate>,
    locating: Boolean,
    onPick: (String) -> Unit,
    onManage: () -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.push_card_title),
        actionLabel = stringResource(R.string.push_manage),
        onAction = onManage,
    ) {
        if (templates.isEmpty()) {
            Text(
                text = stringResource(R.string.push_templates_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SectionCard
        }
        Text(
            text = stringResource(R.string.push_card_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = TrailSpacing.sm)
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(TrailSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            templates.forEach { template ->
                AssistChip(
                    onClick = { onPick(template.id) },
                    enabled = !locating,
                    label = { Text(text = template.title) },
                )
            }
        }
        if (locating) {
            Row(
                modifier = Modifier.padding(top = TrailSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TrailSpacing.sm),
            ) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.push_locating),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
