package com.hmilyld.daytrail.ui.components.map

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import com.hmilyld.daytrail.ui.theme.glassRimBorder
import com.hmilyld.daytrail.ui.theme.pressScale
import com.hmilyld.daytrail.ui.theme.softShadow

/**
 * 地图上的圆形控件按钮。
 *
 * 视觉直径 40dp、触达区域 48dp：高 DPI 手机上 48dp 的实心白圆看着过大，
 * 但触达区域不能再缩，所以把外圈 4dp 做成透明命中区。
 *
 * 用暖白半透柔光底 + 顶部亮边 + 柔影，而不是 `FilledTonalIconButton`：tonal 容器是
 * `surfaceContainerHigh`，压在浅色地图瓦片上和底图几乎同色，按钮会「消失」。
 * 按压只缩控件本身（0.97），不移动地图或页面。
 */
@Composable
fun MapControlButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .size(TOUCH_SIZE)
                .pressScale(interactionSource)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                ).semantics(mergeDescendants = true) {
                    this.contentDescription = contentDescription
                },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color =
                MaterialTheme.colorScheme.surfaceContainerLowest.copy(
                    alpha = if (dark) 0.90f else 0.86f,
                ),
            border = glassRimBorder(),
            modifier =
                Modifier
                    .size(
                        VISUAL_SIZE,
                    ).softShadow(CircleShape, elevation = if (dark) 5.dp else 4.dp),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(ICON_SIZE),
                )
            }
        }
    }
}

/** 触达区域。低于 48dp 就不符合无障碍要求。 */
private val TOUCH_SIZE = TrailSpacing.minTouchTarget

/** 可见的白圆直径。 */
private val VISUAL_SIZE = 38.dp

/** 图标尺寸。 */
private val ICON_SIZE = 20.dp
