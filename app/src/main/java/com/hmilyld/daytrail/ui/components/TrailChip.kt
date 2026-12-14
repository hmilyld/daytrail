package com.hmilyld.daytrail.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/**
 * 可选中的胶囊：时间范围、筛选条件。
 *
 * 为什么不用 M3 的 `FilterChip`：它的选中态默认吃 `secondaryContainer`，
 * 而本应用把 `secondary` 留给「起点 / 记录中」，于是筛选胶囊选中后会变成绿色，
 * 看起来像「记录已开启」。这里统一用 `primaryContainer`，与导航选中态同一语义。
 *
 * 不用 `modifier` 传权重之外的东西：胶囊本身只负责外观与点击。
 */
@Composable
fun TrailChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container =
        if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    val content =
        if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }

    Box(
        modifier =
            modifier
                .heightIn(min = TrailSpacing.minTouchTarget)
                .clip(MaterialTheme.shapes.small)
                .background(container)
                .clickable(onClick = onClick)
                .semantics {
                    role = Role.RadioButton
                    this.selected = selected
                },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = content,
            modifier = Modifier.padding(horizontal = TrailSpacing.roomy),
        )
    }
}

/** 胶囊之间的间距，调用方在 Row/LazyRow 里统一取这个值。 */
val TrailChipSpacing = TrailSpacing.sm

/** 供预览与调试：胶囊的最小高度。 */
internal val TrailChipMinHeight = 48.dp
