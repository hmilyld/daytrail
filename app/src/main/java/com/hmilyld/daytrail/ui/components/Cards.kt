package com.hmilyld.daytrail.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForwardIos
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import com.hmilyld.daytrail.ui.theme.TrailType
import com.hmilyld.daytrail.ui.theme.paperCardBorder
import com.hmilyld.daytrail.ui.theme.softShadow

/**
 * 柔光纸卡：全应用内容卡片的统一外壳。
 *
 * 暖纸底 + 顶部 1dp 内高光（`paperCardBorder`）+ 低对比暖影（`softShadow`）。
 * 新增内容卡一律走这里，不要各自拼 `Surface` 和边框，否则会出现「有的卡有光圈、
 * 有的卡没有」的不一致。内嵌状态条（CalloutBanner 等）、小胶囊和整页背景不是内容卡，
 * 有意不加纸卡光边。
 */
@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    elevation: Dp = 4.dp,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val cardModifier = modifier.softShadow(shape, elevation)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = shape,
            color = color,
            contentColor = contentColor,
            border = paperCardBorder(),
            modifier = cardModifier,
            content = content,
        )
    } else {
        Surface(
            color = color,
            contentColor = contentColor,
            shape = shape,
            border = paperCardBorder(),
            modifier = cardModifier,
            content = content,
        )
    }
}

/**
 * 内容卡片。
 *
 * 这是全应用唯一的分组容器：标题 + 可选右侧动作 + 内容。
 * 外观统一委托给 [PaperCard]（暖纸底 + 顶部内高光 + 轻暖影），
 * 不要在页面里另拼一套卡片样式。
 *
 * [note] 是标题右侧的口径说明（「按累计停留」「每年一圈」）。放在这里而不是
 * 每页各写一个 `CardHeader`：同一个应用里出现过两套卡头（一套带 note 的
 * 自绘、一套用本组件的 title），于是同一页里字号与基线都对不齐。
 */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    note: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    PaperCard(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(
            modifier =
                Modifier.padding(
                    horizontal = TrailSpacing.lg,
                    vertical = TrailSpacing.roomy,
                ),
        ) {
            if (title != null || actionLabel != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title.orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    if (note != null) {
                        Text(
                            text = note,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (actionLabel != null && onAction != null) {
                        TextButton(onClick = onAction) {
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(TrailSpacing.xs))
            }
            content()
        }
    }
}

/** 一条指标：数值 + 单位 + 标签。 */
data class Metric(
    val value: String,
    val label: String,
    val unit: String = "",
)

/**
 * 三宫格指标行。
 *
 * 三项等宽，中间一条 1px 分隔线而不是三个独立卡片：
 * 这三项是一组数据，拆成三块会让人以为彼此无关。
 */
@Composable
fun MetricRow(
    metrics: List<Metric>,
    modifier: Modifier = Modifier,
) {
    PaperCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        elevation = 3.dp,
    ) {
        MetricRowContent(
            metrics = metrics,
            modifier = Modifier.padding(vertical = TrailSpacing.md),
        )
    }
}

/**
 * 三宫格指标的内容部分，不包 Surface。
 *
 * 今日页把它嵌进「地图 + 指标」的 Hero 卡里，避免卡片里再套一张卡片。
 */
@Composable
fun MetricRowContent(
    metrics: List<Metric>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        metrics.forEachIndexed { index, metric ->
            if (index > 0) {
                VerticalDivider(
                    modifier = Modifier.height(36.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(TrailSpacing.hairline),
                ) {
                    Text(
                        text = metric.value,
                        style = TrailType.numericMd,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (metric.unit.isNotEmpty()) {
                        Text(
                            text = metric.unit,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                }
                Text(
                    text = metric.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = TrailSpacing.hairline),
                )
            }
        }
    }
}

/** 提示条的语义。颜色只用来加强，文案本身必须说清发生了什么。 */
enum class CalloutTone { INFO, SUCCESS, WARNING, ERROR }

/**
 * 提示条。
 *
 * 取代散落在各家页面里的「赭石色药丸 / 砖红卡片」：
 * 数据缺失、休眠、权限异常都走这一个组件，颜色与留白才不会各写一套。
 */
@Composable
fun CalloutBanner(
    text: String,
    modifier: Modifier = Modifier,
    tone: CalloutTone = CalloutTone.INFO,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    dismissLabel: String? = null,
) {
    val container: Color
    val content: Color
    when (tone) {
        CalloutTone.INFO -> {
            container = MaterialTheme.colorScheme.surfaceContainerHigh
            content = MaterialTheme.colorScheme.onSurface
        }

        CalloutTone.SUCCESS -> {
            container = MaterialTheme.colorScheme.primaryContainer
            content = MaterialTheme.colorScheme.onPrimaryContainer
        }

        CalloutTone.WARNING -> {
            container = MaterialTheme.colorScheme.tertiaryContainer
            content = MaterialTheme.colorScheme.onTertiaryContainer
        }

        CalloutTone.ERROR -> {
            container = MaterialTheme.colorScheme.errorContainer
            content = MaterialTheme.colorScheme.onErrorContainer
        }
    }

    Surface(
        color = container,
        contentColor = content,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, content.copy(alpha = 0.08f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier.padding(
                    start = TrailSpacing.md,
                    end = TrailSpacing.sm,
                    top = TrailSpacing.snug,
                    bottom = TrailSpacing.snug,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TrailSpacing.sm),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) {
                    Text(text = actionLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (onDismiss != null) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = dismissLabel,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/** 列表行右侧的 "›"，纯装饰。 */
@Composable
internal fun TrailingChevron(modifier: Modifier = Modifier) {
    Icon(
        imageVector = Icons.AutoMirrored.Outlined.ArrowForwardIos,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.size(14.dp),
    )
}
