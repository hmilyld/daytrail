package com.hmilyld.daytrail.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.ui.theme.pressScale
import com.hmilyld.daytrail.ui.theme.softButtonBrush
import com.hmilyld.daytrail.ui.theme.softShadow

/**
 * 柔光按钮：同色系纵向微渐变 + 顶部 1dp 亮边 + 柔影 + 按压微缩。
 *
 * 页面级主操作用 [SoftPrimaryButton]；同一组控制里的中性 / 危险动作（如记录中的
 * 暂停与结束）用这个通用版本，保证所有胶囊按钮的材质、圆角和按压反馈一致。
 * TextButton / OutlinedButton 继续承担次要动作。
 */
@Composable
fun SoftButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fillWidth: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    elevation: Dp = 7.dp,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraLarge
    val dark = scheme.surface.luminance() < 0.5f
    val interactionSource = remember { MutableInteractionSource() }
    val rim =
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (dark) 0.28f else 0.42f),
            0.55f to Color.Transparent,
        )

    Box(
        // 把外层的最小高度（56 / 52 / 48dp）传给内层 Button：
        // 否则可见胶囊比 Button 高，上下边缘点不到，触达高度还会低于 48dp。
        propagateMinConstraints = true,
        modifier =
            modifier
                .alpha(if (enabled) 1f else 0.55f)
                .pressScale(interactionSource)
                .softShadow(shape, elevation = if (dark) elevation + 1.dp else elevation)
                .clip(shape)
                .background(softButtonBrush(containerColor), shape)
                .border(BorderStroke(1.dp, rim), shape),
        contentAlignment = Alignment.Center,
    ) {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = shape,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = contentColor,
                    disabledContainerColor = Color.Transparent,
                    disabledContentColor = contentColor.copy(alpha = 0.72f),
                ),
            elevation =
                ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    focusedElevation = 0.dp,
                    hoveredElevation = 0.dp,
                    disabledElevation = 0.dp,
                ),
            interactionSource = interactionSource,
            contentPadding = contentPadding,
            modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier,
            content = content,
        )
    }
}

/** 柔光主操作按钮：页面里最重要的那一个动作（开始/继续记录、完成引导、保存/发送等）。 */
@Composable
fun SoftPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fillWidth: Boolean = false,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    SoftButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        fillWidth = fillWidth,
        containerColor = scheme.primary,
        contentColor = scheme.onPrimary,
        contentPadding = contentPadding,
        content = content,
    )
}
