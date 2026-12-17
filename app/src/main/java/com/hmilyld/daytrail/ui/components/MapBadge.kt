package com.hmilyld.daytrail.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import com.hmilyld.daytrail.ui.theme.glassRimBorder
import com.hmilyld.daytrail.ui.theme.softShadow

/**
 * 压在地图上的小徽标：一段范围的里程与天数、或「4 处地点 · 3 个区县」。
 *
 * 为什么不复用 `RecordingStatusChip`：那个组件绑定记录状态（颜色随状态变），
 * 这里只是中性信息。两者的共同点是「浮在图上」，所以尺寸与不透明度按同一档取，
 * 差别只在颜色——徽标永远是 `surface` 底，不抢地图。
 */
@Composable
fun MapBadge(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
        border = glassRimBorder(),
        modifier = modifier.softShadow(CircleShape, elevation = 3.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier.padding(
                    horizontal = TrailSpacing.sm,
                    vertical = TrailSpacing.xs,
                ),
        )
    }
}
