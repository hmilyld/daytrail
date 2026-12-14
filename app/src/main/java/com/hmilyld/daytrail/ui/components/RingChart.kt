package com.hmilyld.daytrail.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.domain.RingYear
import java.time.Year
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 年轮：一圈一年，一天一根柱。
 *
 * 由外向内是「由早到晚」。柱的长度与不透明度都按当天点数的平方根分级——
 * 线性分级时，省电档的一天（20 个点）和高精度档的一天（1500 个点）会差出两个数量级，
 * 绝大多数日子只剩一根看不见的短线。
 *
 * [center] 是环心内容（总里程之类）。整个控件合并成一句读屏摘要：
 * 环与柱本身对 TalkBack 没有意义，逐个读更是灾难。
 *
 * 颜色一律取主题槽位，深色模式不需要额外配置。柱的颜色是即时算出来的，
 * 不像地图覆盖层那样烘焙进位图，所以切换主题会自然跟着变。
 */
@Composable
fun RingChart(
    years: List<RingYear>,
    contentDescription: String,
    modifier: Modifier = Modifier,
    center: @Composable () -> Unit = {},
) {
    val ringColor = MaterialTheme.colorScheme.outline
    val barColor = MaterialTheme.colorScheme.primary
    val maxCount = years.maxOfOrNull { ring -> ring.days.maxOfOrNull { it.pointCount } ?: 0 } ?: 0

    Box(
        modifier = modifier.clearAndSetSemantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (years.isEmpty() || maxCount <= 0) return@Canvas

            val mid = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = (minOf(size.width, size.height) / 2f) - 2.dp.toPx()
            // 环心留白小于这个比例时，中间的总里程会顶到最内圈的柱子上。
            val holeRadius = outerRadius * 0.28f
            val rings = years.takeLast(MAX_RINGS)
            val slot = (outerRadius - holeRadius) / rings.size
            val band = (slot - 2.dp.toPx()).coerceAtLeast(1.5.dp.toPx())
            val stroke = 1.6.dp.toPx()

            rings.forEachIndexed { index, year ->
                val outer = outerRadius - index * slot
                val inner = outer - band
                drawCircle(
                    color = ringColor,
                    radius = (outer + inner) / 2f,
                    center = mid,
                    style = Stroke(width = band),
                )

                val yearLength = Year.of(year.year).length()
                year.days.forEach { day ->
                    val angle =
                        Math.toRadians(
                            -90.0 + (day.dayOfYear - 1).toDouble() / yearLength * 360.0,
                        )
                    val ratio = sqrt(day.pointCount.toFloat() / maxCount)
                    val length = band * (0.3f + 0.7f * ratio)
                    val dx = cos(angle).toFloat()
                    val dy = sin(angle).toFloat()
                    drawLine(
                        color = barColor.copy(alpha = 0.35f + 0.65f * ratio),
                        start = Offset(mid.x + dx * inner, mid.y + dy * inner),
                        end = Offset(mid.x + dx * (inner + length), mid.y + dy * (inner + length)),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
        center()
    }
}

/**
 * 最多画多少圈。
 *
 * 超过这个数量的年份会重叠到看不清，而 20 圈对 220dp 的直径已经是每圈 2dp。
 * 取最近的若干年：用户最常看的是最近这几年，更早的年份在趋势卡里仍然有数据。
 */
private const val MAX_RINGS = 20

/**
 * 月度弧：只有一年数据时用。
 *
 * 12 个扇区，每个扇区的弧长 = 当月有记录的天数 / 最多的那个月。
 * 一天一根柱在「只有 26 天」时 93% 的环是空的；按月时每个扇区都能对上
 * 「这个月出没过几次」，空环的问题自然消失。
 */
@Composable
fun MonthArcChart(
    months: List<Int>,
    contentDescription: String,
    modifier: Modifier = Modifier,
    center: @Composable () -> Unit = {},
) {
    val trackColor = MaterialTheme.colorScheme.outline
    val barColor = MaterialTheme.colorScheme.primary
    val maxCount = months.maxOrNull() ?: 0

    Box(
        modifier = modifier.clearAndSetSemantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (months.isEmpty() || maxCount <= 0) return@Canvas

            val mid = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = (minOf(size.width, size.height) / 2f) - 2.dp.toPx()
            val band = outerRadius * 0.16f
            val radius = outerRadius - band / 2f

            drawCircle(
                color = trackColor,
                radius = radius,
                center = mid,
                style = Stroke(width = band),
            )

            val sectors = months.size
            val gap = 1.5f
            months.forEachIndexed { index, count ->
                if (count <= 0) return@forEachIndexed
                val ratio = count.toFloat() / maxCount
                drawArc(
                    color = barColor.copy(alpha = 0.35f + 0.65f * ratio),
                    startAngle = -90f + index * (360f / sectors) + gap,
                    sweepAngle = (360f / sectors) * ratio - gap * 2,
                    useCenter = false,
                    topLeft = Offset(mid.x - radius, mid.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = band, cap = StrokeCap.Round),
                )
            }
        }
        center()
    }
}
