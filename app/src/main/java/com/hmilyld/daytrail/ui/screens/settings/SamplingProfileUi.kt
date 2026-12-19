package com.hmilyld.daytrail.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.location.SamplingProfile
import com.hmilyld.daytrail.location.SamplingProfiles
import com.hmilyld.daytrail.location.TempoProfile
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/** 内置模式的本地化名字；自定义模式的名字直接存在 [SamplingProfile.name] 里。 */
@Composable
internal fun samplingBuiltinName(id: String): String =
    when (id) {
        SamplingProfiles.POWER_SAVER_ID -> stringResource(R.string.tier_power)
        SamplingProfiles.BALANCED_ID -> stringResource(R.string.tier_balanced)
        SamplingProfiles.HIGH_ACCURACY_ID -> stringResource(R.string.tier_high)
        else -> id
    }

@Composable
internal fun samplingProfileName(profile: SamplingProfile): String =
    if (SamplingProfiles.isBuiltin(profile.id)) {
        samplingBuiltinName(profile.id)
    } else {
        profile.name ?: profile.id
    }

@Composable
internal fun samplingIntervalLabel(ms: Long): String =
    if (ms < 60_000L) {
        stringResource(R.string.sampling_interval_seconds, (ms / 1000L).toInt())
    } else {
        stringResource(R.string.sampling_interval_minutes, (ms / 60_000L).toInt())
    }

@Composable
internal fun samplingProfileSummary(profile: SamplingProfile): String =
    stringResource(
        R.string.sampling_profile_summary,
        samplingIntervalLabel(profile.drivingMs),
        samplingIntervalLabel(profile.movingMs),
        samplingIntervalLabel(profile.stillMs),
    )

/** 提供给设置页内采样模式管理与编辑页的回调集合；预览可用默认空实现。 */
internal class SamplingProfileActions(
    val select: (String) -> Unit = {},
    val saveBuiltin: (String, TempoProfile) -> Unit = { _, _ -> },
    val resetBuiltin: (String) -> Unit = {},
    val addCustom: (String, String, TempoProfile) -> Unit = { _, _, _ -> },
    val updateCustom: (String, String, TempoProfile) -> Unit = { _, _, _ -> },
    val deleteCustom: (String) -> Unit = {},
)

/**
 * 采样模式单选行：名称 + 摘要，右侧可留操作按钮（编辑 / 删除）。
 *
 * 选中区域与右侧操作按钮是并列的可点击目标，不把按钮嵌进可点击整行里，
 * 避免读屏与点击命中互相抢。
 */
@Composable
internal fun SamplingProfileRow(
    profile: SamplingProfile,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    showBuiltinBadge: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = onSelect,
                    ).padding(
                        start = TrailSpacing.lg,
                        end = TrailSpacing.sm,
                        top = TrailSpacing.sm,
                        bottom = TrailSpacing.sm,
                    ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = selected,
                onClick = null,
            )
            Column(
                modifier = Modifier.padding(start = TrailSpacing.md),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TrailSpacing.xs),
                ) {
                    Text(
                        text = samplingProfileName(profile),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (showBuiltinBadge && SamplingProfiles.isBuiltin(profile.id)) {
                        BuiltinBadge()
                    }
                }
                Text(
                    text = samplingProfileSummary(profile),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing()
    }
}

@Composable
internal fun SamplingProfileEditButton(
    profile: SamplingProfile,
    onClick: () -> Unit,
) {
    val name = samplingProfileName(profile)
    IconButton(onClick = onClick) {
        Icon(
            imageVector = Icons.Outlined.Edit,
            contentDescription = stringResource(R.string.sampling_edit_named, name),
        )
    }
}

@Composable
internal fun SamplingProfileDeleteButton(
    profile: SamplingProfile,
    onClick: () -> Unit,
) {
    val name = samplingProfileName(profile)
    IconButton(onClick = onClick) {
        Icon(
            imageVector = Icons.Outlined.DeleteOutline,
            contentDescription = stringResource(R.string.sampling_delete_named, name),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BuiltinBadge() {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = stringResource(R.string.sampling_builtin_badge),
            style = MaterialTheme.typography.labelSmall,
            modifier =
                Modifier.padding(
                    horizontal = TrailSpacing.xs,
                    vertical = 2.dp,
                ),
        )
    }
}
