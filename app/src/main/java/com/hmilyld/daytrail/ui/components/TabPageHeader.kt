package com.hmilyld.daytrail.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/**
 * 顶层 Tab 页共用的顶部标题行。
 *
 * 今日 / 历史 / 总览 / 我的统一使用：16dp 左右边距、12dp 上边距、8dp 下边距，
 * 内容行固定最小 48dp（右侧控件也按 48dp 触达目标排），标题统一 `headlineSmall`。
 * `padding` 必须在 `heightIn` 外面，否则约束的是含留白的总高度，标题会再高约 9dp。
 */
@Composable
fun TabPageHeader(
    title: String,
    modifier: Modifier = Modifier,
    below: (@Composable () -> Unit)? = null,
    content: @Composable RowScope.() -> Unit = {},
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    start = TrailSpacing.gutter,
                    end = TrailSpacing.gutter,
                    top = TrailSpacing.md,
                    bottom = TrailSpacing.sm,
                ),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = TrailSpacing.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            content()
        }
        if (below != null) {
            Spacer(modifier = Modifier.height(TrailSpacing.sm))
            below()
        }
    }
}
