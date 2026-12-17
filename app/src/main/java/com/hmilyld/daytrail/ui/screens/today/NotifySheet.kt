package com.hmilyld.daytrail.ui.screens.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.push.PushCoordinator
import com.hmilyld.daytrail.data.push.PushTemplate
import com.hmilyld.daytrail.ui.components.CalloutBanner
import com.hmilyld.daytrail.ui.components.CalloutTone
import com.hmilyld.daytrail.ui.components.DayTrailBottomSheet
import com.hmilyld.daytrail.ui.components.SoftPrimaryButton
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/**
 * 发送前确认面板（只有打开「发送前先看一遍」才会出现）。
 *
 * 正文可以直接改，改完发出去的就是改后的内容：预设文案只是起点，
 * 「今天加班，晚半小时」这种事没法靠模板拼出来。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotifySheet(
    state: PushCoordinator.State,
    onBodyChange: (String) -> Unit,
    onSend: () -> Unit,
    onDismiss: () -> Unit,
) {
    DayTrailBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TrailSpacing.lg)
                    .padding(bottom = TrailSpacing.xxl)
                    .imePadding(),
            verticalArrangement = Arrangement.spacedBy(TrailSpacing.md),
        ) {
            when (state) {
                PushCoordinator.State.Idle -> Unit
                is PushCoordinator.State.Locating -> LocatingContent()
                is PushCoordinator.State.Ready ->
                    ReadyContent(state.draft, onBodyChange, onSend, onDismiss)
                is PushCoordinator.State.Sending -> SendingContent(state.draft)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TemplatePickerSheet(
    templates: List<PushTemplate>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    DayTrailBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = TrailSpacing.xxl)) {
            templates.forEach { template ->
                ListItem(
                    headlineContent = { Text(text = template.title) },
                    supportingContent = {
                        Text(
                            text =
                                template.body
                                    .lineSequence()
                                    .firstOrNull()
                                    .orEmpty(),
                            maxLines = 1,
                        )
                    },
                    colors =
                        ListItemDefaults.colors(
                            containerColor = Color.Transparent,
                        ),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onPick(template.id) }
                            .heightIn(min = 56.dp),
                )
            }
        }
    }
}

@Composable
private fun LocatingContent() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TrailSpacing.md),
    ) {
        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        Text(
            text = stringResource(R.string.push_locating),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun ReadyContent(
    draft: PushCoordinator.Draft,
    onBodyChange: (String) -> Unit,
    onSend: () -> Unit,
    onDismiss: () -> Unit,
) {
    val separator = stringResource(R.string.list_separator)
    val targets =
        stringResource(
            R.string.push_send_targets,
            draft.channels.joinToString(separator) { it.name },
        )
    Text(text = draft.title, style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
        value = draft.body,
        onValueChange = onBodyChange,
        minLines = 4,
        modifier = Modifier.fillMaxWidth(),
    )
    draft.locationNote?.let { note ->
        CalloutBanner(text = note, tone = CalloutTone.WARNING)
    }
    Text(
        text = targets,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TrailSpacing.sm),
    ) {
        TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
            Text(text = stringResource(R.string.action_cancel))
        }
        SoftPrimaryButton(
            onClick = onSend,
            fillWidth = true,
            modifier = Modifier.weight(1f).heightIn(min = TrailSpacing.minTouchTarget),
        ) {
            Text(text = stringResource(R.string.push_send))
        }
    }
}

@Composable
private fun SendingContent(draft: PushCoordinator.Draft) {
    Text(text = draft.title, style = MaterialTheme.typography.titleMedium)
    Text(
        text = draft.body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TrailSpacing.md),
    ) {
        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        Text(
            text = stringResource(R.string.push_sending),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
