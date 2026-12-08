package com.hmilyld.daytrail.ui.screens.push

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.push.PushTemplate
import com.hmilyld.daytrail.domain.PushVariables
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import com.hmilyld.daytrail.domain.PushTemplate as TemplateRenderer

/**
 * 编辑一条快捷消息。
 *
 * 变量用 chip 插入而不是让用户手打：`{距离}` 打成 `{距离 }` 就永远渲染成空，
 * 而界面上看不出任何异常——这种错误不该由用户来踩。
 */
@Composable
internal fun PushTemplateDialog(
    initial: PushTemplate,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (PushTemplate) -> Unit,
    onDelete: (PushTemplate) -> Unit,
) {
    var title by rememberSaveable(initial.id) { mutableStateOf(initial.title) }
    var body by rememberSaveable(initial.id) { mutableStateOf(initial.body) }

    val unknown = TemplateRenderer.unknownVariables(body)
    val canSave = title.isNotBlank() && body.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text =
                    stringResource(
                        if (isNew) R.string.push_template_add else R.string.push_template_edit,
                    ),
            )
        },
        text = {
            Column(
                modifier =
                    Modifier
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(TrailSpacing.md),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.push_template_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text(stringResource(R.string.push_template_body_label)) },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.push_template_variables),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(TrailSpacing.xs),
                ) {
                    PushVariables.all.forEach { variable ->
                        AssistChip(
                            onClick = { body = body + "{$variable}" },
                            label = { Text("{$variable}") },
                        )
                    }
                }
                if (unknown.isNotEmpty()) {
                    Text(
                        text =
                            stringResource(
                                R.string.push_template_unknown,
                                unknown.joinToString(" ") { "{$it}" },
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (!isNew) {
                    TextButton(
                        onClick = { onDelete(initial) },
                        modifier = Modifier.padding(top = TrailSpacing.xs),
                    ) {
                        Text(
                            text = stringResource(R.string.action_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = { onSave(initial.copy(title = title.trim(), body = body.trim())) },
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
