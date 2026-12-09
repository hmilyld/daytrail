package com.hmilyld.daytrail.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 柱状图的一根柱。 */
data class ChartBar(
    val value: Float,
    /** 这根柱对应的日期没有记录：画一条灰色短柱，和「有记录但里程为 0」区分开。 */
    val missing: Boolean = false,
    /** 有记录但数值为 0：画一条很短的主色柱，避免和「没有记录」看起来一样。 */
    val zeroStub: Boolean = false,
    /** 横轴文字。为 null 时不画，避免 30 根柱挤成一排字。 */
    val label: String? = null,
)

/**
 * 手写柱状图。
 *
 * 不引图表库：这里只有两个非常具体的需求（日里程、24 小时分布），
 * 一个 Canvas 足够，还能保证颜色完全走主题、深色模式不用额外配置。
 *
 * 读屏只读一句摘要。柱子本身不做可点击——30 根柱在手机上每根不到 48dp，
 * 做成点击目标既点不中，也会让读屏用户在一个个柱子里迷路。
 */
@Composable
fun BarChart(
    bars: List<ChartBar>,
    contentDescription: String,
    modifier: Modifier = Modifier,
    height: Dp = 128.dp,
) {
    val barColor = MaterialTheme.colorScheme.primary
    val stubColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val baselineColor = MaterialTheme.colorScheme.outlineVariant
    val labelStyle =
        MaterialTheme.typography.labelSmall.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
        )
    val textMeasurer = rememberTextMeasurer()

    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(height)
                .clearAndSetSemantics { this.contentDescription = contentDescription },
    ) {
        if (bars.isEmpty()) return@Canvas

        val labelSpace = 16.dp.toPx()
        val plotBottom = size.height - labelSpace
        val maxValue = bars.maxOf { it.value }.coerceAtLeast(0.0001f)
        val step = size.width / bars.size
        val barWidth = (step * 0.55f).coerceAtLeast(2.dp.toPx())

        drawLine(
            color = baselineColor,
            start = Offset(0f, plotBottom),
            end = Offset(size.width, plotBottom),
            strokeWidth = 1.dp.toPx(),
        )

        bars.forEachIndexed { index, bar ->
            val left = index * step + (step - barWidth) / 2f
            if (bar.value > 0f) {
                val barHeight = (bar.value / maxValue) * plotBottom
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(left, plotBottom - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            } else if (bar.missing) {
                drawRoundRect(
                    color = stubColor,
                    topLeft = Offset(left, plotBottom - 3.dp.toPx()),
                    size = Size(barWidth, 3.dp.toPx()),
                    cornerRadius = CornerRadius(1.5.dp.toPx()),
                )
            } else if (bar.zeroStub) {
                // 有记录但当天没有里程（例如只采到一个点）：给一条主色短柱，
                // 否则和「没有记录」的灰柱在图上完全分不出来。
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(left, plotBottom - 3.dp.toPx()),
                    size = Size(barWidth, 3.dp.toPx()),
                    cornerRadius = CornerRadius(1.5.dp.toPx()),
                )
            }

            bar.label?.let { label ->
                val layout = textMeasurer.measure(text = label, style = labelStyle)
                drawText(
                    textLayoutResult = layout,
                    topLeft =
                        Offset(
                            x = left + (barWidth - layout.size.width) / 2f,
                            y = plotBottom + 2.dp.toPx(),
                        ),
                )
            }
        }
    }
}
