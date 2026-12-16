package com.hmilyld.daytrail.ui.screens.today

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.push.PushTemplate
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/**
 * 今日页的「快捷通知」卡。
 *
 * 只有配好接收方才会出现（`TodayUiState.pushEnabled`）：
 * 没配置时今日页不出现任何推送入口——一个点不动的按钮比没有按钮更糟。
 *
 * 压成一行：标题 + 可横滑的模板 chip + 「管理」。行程才是今日页的主角，
 * 快捷通知是偶尔用的动作，不能把指标和时间轴往下推。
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
    val locatingLabel = stringResource(R.string.push_locating)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(start = TrailSpacing.lg, end = TrailSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.push_card_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(start = TrailSpacing.md)
                        .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(TrailSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (templates.isEmpty()) {
                    Text(
                        text = stringResource(R.string.push_templates_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    templates.forEach { template ->
                        AssistChip(
                            onClick = { onPick(template.id) },
                            enabled = !locating,
                            label = {
                                Text(
                                    text = template.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }
            if (locating) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier =
                        Modifier
                            .padding(start = TrailSpacing.sm)
                            .size(16.dp)
                            .semantics { contentDescription = locatingLabel },
                )
            }
            TextButton(onClick = onManage) {
                Text(
                    text = stringResource(R.string.push_manage),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
