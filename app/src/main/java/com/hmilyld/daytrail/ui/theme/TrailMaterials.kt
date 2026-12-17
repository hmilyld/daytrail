package com.hmilyld.daytrail.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * 柔光材质的小工具，供纸卡、浮层与主按钮共用。
 *
 * 只做「轻拟物」：柔和暖影、顶部内高光、按压微缩；
 * 不做写实纹理、刷新式模糊或大面积玻璃。所有颜色仍从 colorScheme 取。
 */

/** 暖色柔和投影：浅色用低对比暖褐影，深色用更聚拢的黑影。 */
@Composable
internal fun Modifier.softShadow(
    shape: Shape,
    elevation: Dp = 5.dp,
): Modifier {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor =
            if (dark) {
                Color.Black.copy(alpha = 0.42f)
            } else {
                Color(0xFF5A3A1E).copy(alpha = 0.24f)
            },
        spotColor =
            if (dark) {
                Color.Black.copy(alpha = 0.52f)
            } else {
                Color(0xFF4A2E18).copy(alpha = 0.20f)
            },
    )
}

/** 卡片上缘的 1dp 亮边：光从上方来，往下淡出，不画整圈描边。 */
@Composable
internal fun paperCardBorder(): BorderStroke {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val highlight =
        if (dark) {
            Color.White.copy(alpha = 0.10f)
        } else {
            Color.White.copy(alpha = 0.88f)
        }
    return BorderStroke(
        width = 1.dp,
        brush =
            Brush.verticalGradient(
                0f to highlight,
                0.55f to Color.Transparent,
            ),
    )
}

/** 浮层的内高光边：比纸卡更亮、更细，用来提示它压在地图/内容之上。 */
@Composable
internal fun glassRimBorder(): BorderStroke {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return BorderStroke(
        width = 1.dp,
        brush =
            Brush.verticalGradient(
                0f to
                    if (dark) {
                        Color.White.copy(alpha = 0.20f)
                    } else {
                        Color.White.copy(alpha = 0.86f)
                    },
                0.6f to
                    if (dark) {
                        Color.White.copy(alpha = 0.03f)
                    } else {
                        Color(0xFF8A6A4A).copy(alpha = 0.08f)
                    },
            ),
    )
}

/** 主操作按钮的同色系微渐变：上缘略亮、底部回到主题色，配 1dp 亮边就有柔光感。 */
@Composable
internal fun primaryButtonBrush(): Brush {
    val base = MaterialTheme.colorScheme.primary
    return Brush.verticalGradient(
        0f to lerp(base, Color.White, 0.14f),
        1f to base,
    )
}

/** 按压时轻微回弹缩到 0.97；只作用在控件本身，不移动页面内容。 */
@Composable
internal fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by
        animateFloatAsState(
            targetValue = if (pressed) pressedScale else 1f,
            animationSpec =
                spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            label = "trailPressScale",
        )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
