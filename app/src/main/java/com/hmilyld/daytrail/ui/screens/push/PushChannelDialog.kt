package com.hmilyld.daytrail.ui.screens.push

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.push.PushChannel
import com.hmilyld.daytrail.data.push.PushChannelKind
import com.hmilyld.daytrail.ui.components.trailSegmentedColors
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/**
 * 新增 / 编辑一个接收方。
 *
 * 密钥默认打码显示，可以点眼睛看一眼——用户可以自己核对，但不会被旁人一眼看走。
 * 地址只接受 `https://`：`network_security_config.xml` 全局禁止明文，
 * 填 http 之后请求必然失败，不如在这里直接挡住并说明原因。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PushChannelDialog(
    initial: PushChannel,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (PushChannel) -> Unit,
    onDelete: (PushChannel) -> Unit,
    onTest: (PushChannel) -> Unit,
) {
    var name by rememberSaveable(initial.id) { mutableStateOf(initial.name) }
    var kind by rememberSaveable(initial.id) { mutableStateOf(initial.kind.name) }
    var endpoint by rememberSaveable(initial.id) { mutableStateOf(initial.endpoint) }
    var secret by rememberSaveable(initial.id) { mutableStateOf(initial.secret) }
    var topic by rememberSaveable(initial.id) { mutableStateOf(initial.topic) }
    var headerName by rememberSaveable(initial.id) { mutableStateOf(initial.headerName) }
    var secretVisible by remember { mutableStateOf(false) }

    val selectedKind =
        runCatching {
            PushChannelKind.valueOf(
                kind,
            )
        }.getOrDefault(PushChannelKind.BARK)
    val draft =
        initial.copy(
            name = name.trim(),
            kind = selectedKind,
            endpoint = endpoint.trim(),
            secret = secret.trim(),
            topic = topic.trim(),
            headerName = headerName.trim(),
        )
    val httpsOk = draft.endpoint.startsWith("https://", ignoreCase = true)
    val canSave = draft.name.isNotBlank() && httpsOk && draft.complete

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text =
                    stringResource(
                        if (isNew) R.string.push_channel_add else R.string.push_channel_edit,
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
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val kinds = PushChannelKind.entries
                    kinds.forEachIndexed { index, item ->
                        SegmentedButton(
                            selected = item == selectedKind,
                            onClick = { kind = item.name },
                            shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
                            colors = trailSegmentedColors(),
                        ) {
                            Text(text = stringResource(item.labelRes()))
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.push_channel_name)) },
                    placeholder = { Text(stringResource(R.string.push_channel_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    label = { Text(stringResource(R.string.push_channel_endpoint)) },
                    placeholder = { Text(stringResource(selectedKind.endpointHintRes())) },
                    singleLine = true,
                    isError = draft.endpoint.isNotBlank() && !httpsOk,
                    supportingText =
                        if (draft.endpoint.isNotBlank() && !httpsOk) {
                            { Text(stringResource(R.string.push_channel_https_only)) }
                        } else {
                            null
                        },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (selectedKind == PushChannelKind.NTFY) {
                    OutlinedTextField(
                        value = topic,
                        onValueChange = { topic = it },
                        label = { Text(stringResource(R.string.push_channel_topic)) },
                        placeholder = { Text(stringResource(R.string.push_channel_topic_hint)) },
                        singleLine = true,
                        supportingText = { Text(stringResource(R.string.push_channel_ntfy_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (selectedKind == PushChannelKind.WEBHOOK) {
                    OutlinedTextField(
                        value = headerName,
                        onValueChange = { headerName = it },
                        label = { Text(stringResource(R.string.push_channel_header)) },
                        placeholder = { Text(stringResource(R.string.push_channel_header_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = secret,
                    onValueChange = { secret = it },
                    label = { Text(stringResource(R.string.push_channel_secret)) },
                    singleLine = true,
                    visualTransformation =
                        if (secretVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                    trailingIcon = {
                        IconButton(onClick = { secretVisible = !secretVisible }) {
                            Icon(
                                imageVector =
                                    if (secretVisible) {
                                        Icons.Outlined.VisibilityOff
                                    } else {
                                        Icons.Outlined.Visibility
                                    },
                                contentDescription = null,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!isNew) {
                    Row(horizontalArrangement = Arrangement.spacedBy(TrailSpacing.sm)) {
                        TextButton(onClick = { onTest(draft) }) {
                            Text(stringResource(R.string.push_channel_test))
                        }
                        TextButton(onClick = { onDelete(initial) }) {
                            Text(
                                text = stringResource(R.string.action_delete),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = { onSave(draft) },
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

/** 通道类型的显示名。 */
internal fun PushChannelKind.labelRes(): Int =
    when (this) {
        PushChannelKind.BARK -> R.string.push_channel_kind_bark
        PushChannelKind.NTFY -> R.string.push_channel_kind_ntfy
        PushChannelKind.WEBHOOK -> R.string.push_channel_kind_webhook
    }

private fun PushChannelKind.endpointHintRes(): Int =
    when (this) {
        PushChannelKind.BARK -> R.string.push_channel_bark_endpoint_hint
        PushChannelKind.NTFY -> R.string.push_channel_ntfy_endpoint_hint
        PushChannelKind.WEBHOOK -> R.string.push_channel_webhook_endpoint_hint
    }
