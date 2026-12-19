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
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/**
 * 可选中的胶囊：时间范围、筛选条件。
 *
 * 为什么不用 M3 的 `FilterChip`：它的选中态默认吃 `secondaryContainer`，
 * 而本应用把 `secondary` 留给「起点 / 记录中 / 当前位置」（赤陶），
 * 于是筛选胶囊选中后会变成赤陶色，看起来像「记录已开启」。这里统一用实色
 * `primary` / `onPrimary`，与分段按钮、导航选中语义一致。
 *
 * 不用 `modifier` 传权重之外的东西：胶囊本身只负责外观与点击。
 */
@Composable
fun TrailChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val container =
        if (selected) {
            // 选中筛选用实色 primary，不拿 primaryContainer 铺底（它在浅色上太淡、深色上像重块）。
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    val baseContent =
        if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    val content =
        if (enabled) baseContent else baseContent.copy(alpha = 0.38f)

    Box(
        modifier =
            modifier
                .heightIn(min = TrailSpacing.minTouchTarget)
                .clip(MaterialTheme.shapes.small)
                .background(container)
                .clickable(enabled = enabled, onClick = onClick)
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
