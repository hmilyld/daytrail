package com.hmilyld.daytrail.ui.screens.push

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/**
 * 可点击插入的变量条。
 *
 * 变量用 chip 插入而不是让用户手打：`{距离}` 打成 `{距离 }` 就永远渲染成空，
 * 而界面上看不出任何异常——这种错误不该由用户来踩。
 */
@Composable
internal fun VariableChips(
    variables: List<String>,
    onInsert: (String) -> Unit,
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(TrailSpacing.xs),
    ) {
        variables.forEach { variable ->
            AssistChip(
                onClick = { onInsert(variable) },
                label = { Text("{$variable}") },
            )
        }
    }
}
