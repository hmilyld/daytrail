package com.hmilyld.daytrail.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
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

/** 纸卡上缘亮边的渐变画刷：光从上方来，往下淡出，不画整圈描边。 */
@Composable
internal fun paperCardRimBrush(): Brush {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val highlight =
        if (dark) {
            Color.White.copy(alpha = 0.10f)
        } else {
            Color.White.copy(alpha = 0.88f)
        }
    return Brush.verticalGradient(
        0f to highlight,
        0.55f to Color.Transparent,
    )
}

/** 卡片上缘的 1dp 亮边：光从上方来，往下淡出，不画整圈描边。 */
@Composable
internal fun paperCardBorder(): BorderStroke = BorderStroke(1.dp, paperCardRimBrush())

/** 浮层的内高光边画刷：比纸卡更亮，用来提示它压在地图/内容之上。 */
@Composable
internal fun glassRimBrush(): Brush {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return Brush.verticalGradient(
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
    )
}

/** 浮层的内高光边：比纸卡更亮、更细，用来提示它压在地图/内容之上。 */
@Composable
internal fun glassRimBorder(): BorderStroke = BorderStroke(1.dp, glassRimBrush())

/**
 * 沿着形状描一圈亮边，画在内容之上。
 *
 * 给 `AlertDialog` / `ModalBottomSheet` / `DatePickerDialog` 这类真实容器在
 * `Modifier` 上的弹层用：它们没有 `border` 参数，只能在绘制后补一圈描边。
 */
@Composable
internal fun Modifier.rimOutline(
    shape: Shape,
    brush: Brush = glassRimBrush(),
): Modifier {
    val strokeWidth = 1.dp
    return drawWithContent {
        drawContent()
        drawOutline(
            outline = shape.createOutline(size, layoutDirection, this),
            brush = brush,
            style = Stroke(width = strokeWidth.toPx()),
        )
    }
}

/** 弹层（对话框 / 日期选择）统一外壳：大圆角 + 柔光浮起 + 顶部亮边。 */
@Composable
internal fun Modifier.dialogSurface(shape: Shape = MaterialTheme.shapes.extraLarge): Modifier =
    softShadow(shape, elevation = 10.dp).rimOutline(shape)

/**
 * 导航选中托盘：surfaceContainerLow 混入主题色，浅色 16% / 深色 24%，保持近不透明。
 * 玻璃底栏、标准底栏、宽屏导航栏与设置页预览共用这一份颜色与光边规则。
 */
@Composable
internal fun navigationPlatterColor(): Color {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    return lerp(
        scheme.surfaceContainerLow,
        scheme.primary,
        if (dark) 0.24f else 0.16f,
    ).copy(alpha = 0.94f)
}

/** 导航选中托盘外壳：主题混合底色 + 顶部亮边，供自绘指示层（玻璃底栏、设置预览）复用。 */
@Composable
internal fun Modifier.navigationPlatter(shape: Shape): Modifier =
    background(navigationPlatterColor(), shape).rimOutline(shape)

/** 标准底栏 / 导航栏的容器色（设置页预览与真实底栏共用）。 */
@Composable
internal fun navigationBarContainerColor(): Color = MaterialTheme.colorScheme.surfaceContainerLow

/** 玻璃底栏的近似底色：预览无法做实时模糊，用同样的表面色与主题色调混合示意。 */
@Composable
internal fun glassNavigationBarPreviewColor(): Color {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    return if (dark) {
        lerp(scheme.surfaceContainerLowest, scheme.primaryContainer, 0.28f)
    } else {
        lerp(scheme.surfaceContainerLow, scheme.primary, 0.08f)
    }
}

/**
 * 给 Material 组件自带的底部导航 / 导航栏选中指示器补一圈光边。
 *
 * `NavigationBarItem` / `NavigationRailItem` 只接受 `indicatorColor`，无法注入边框；
 * 在图标上按 M3 指示器尺寸（底栏 64×32、导航栏 56×32）对着图标中心描一圈亮边，
 * 与玻璃底栏的选中托盘保持同一套「底色 + 光边」材质。
 */
@Composable
internal fun Modifier.navigationIndicatorRim(
    width: Dp,
    height: Dp,
    shape: Shape = CircleShape,
): Modifier {
    val brush = glassRimBrush()
    val strokeWidth = 1.dp
    return drawWithContent {
        drawContent()
        val w = width.toPx()
        val h = height.toPx()
        val outline = shape.createOutline(Size(w, h), layoutDirection, this)
        translate(
            left = (size.width - w) / 2f,
            top = (size.height - h) / 2f,
        ) {
            drawOutline(
                outline = outline,
                brush = brush,
                style = Stroke(width = strokeWidth.toPx()),
            )
        }
    }
}

/** 可调底色的柔光按钮渐变：上缘略亮、底部回到容器色。 */
@Composable
internal fun softButtonBrush(base: Color): Brush =
    Brush.verticalGradient(
        0f to lerp(base, Color.White, 0.14f),
        1f to base,
    )

/** 主操作按钮的同色系微渐变：上缘略亮、底部回到主题色，配 1dp 亮边就有柔光感。 */
@Composable
internal fun primaryButtonBrush(): Brush = softButtonBrush(MaterialTheme.colorScheme.primary)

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
