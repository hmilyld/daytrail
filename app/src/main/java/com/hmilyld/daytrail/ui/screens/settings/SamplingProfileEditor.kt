package com.hmilyld.daytrail.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.location.ProfileNameError
import com.hmilyld.daytrail.location.SamplingProfile
import com.hmilyld.daytrail.location.SamplingProfiles
import com.hmilyld.daytrail.location.TempoProfile
import com.hmilyld.daytrail.ui.components.DayTrailDialog
import com.hmilyld.daytrail.ui.components.PaperCard
import com.hmilyld.daytrail.ui.components.SoftPrimaryButton
import com.hmilyld.daytrail.ui.components.TrailChip
import com.hmilyld.daytrail.ui.components.TrailChipSpacing
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import java.util.UUID

/**
 * 新建或编辑一个采样模式。
 *
 * [editing] 为 null 表示新建自定义模式；否则是三个内置项之一或已存在的自定义项。
 * 草稿按 `editing?.id ?: "new"` 存入 `rememberSaveable`，旋转屏幕不会丢编辑内容，
 * 返回即丢弃。只有合法且有改动时保存按钮才可用。
 */
@Composable
internal fun SamplingProfileEditor(
    editing: SamplingProfile?,
    profiles: List<SamplingProfile>,
    reservedNames: Set<String>,
    actions: SamplingProfileActions,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val editorKey = editing?.id ?: "new"
    val initialTempo = editing?.tempo ?: SamplingProfiles.defaultTempo()
    var name by rememberSaveable(editorKey) { mutableStateOf(editing?.name.orEmpty()) }
    var drivingMs by rememberSaveable(editorKey) { mutableLongStateOf(initialTempo.drivingMs) }
    var movingMs by rememberSaveable(editorKey) { mutableLongStateOf(initialTempo.movingMs) }
    var stillMs by rememberSaveable(editorKey) { mutableLongStateOf(initialTempo.stillMs) }
    var showResetConfirm by rememberSaveable(editorKey) { mutableStateOf(false) }
    val newId =
        rememberSaveable(editorKey) { "custom-" + UUID.randomUUID().toString() }

    val isBuiltin = editing != null && SamplingProfiles.isBuiltin(editing.id)
    val tempo = TempoProfile(drivingMs, movingMs, stillMs)
    val nameError =
        if (isBuiltin) {
            null
        } else {
            SamplingProfiles.validateCustomName(
                raw = name,
                profiles = profiles,
                reservedNames = reservedNames,
                editingId = editing?.id,
            )
        }
    val tempoValid = SamplingProfiles.isValidTempo(drivingMs, movingMs, stillMs)
    val changed =
        when {
            editing == null -> true
            isBuiltin -> tempo != editing.tempo
            else ->
                tempo != editing.tempo ||
                    SamplingProfiles.normalizeName(name) != editing.name
        }
    val canSave = tempoValid && nameError == null && changed

    Column(
        modifier = modifier.fillMaxWidth().padding(top = TrailSpacing.md),
        verticalArrangement = Arrangement.spacedBy(TrailSpacing.md),
    ) {
        PaperCard(
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(TrailSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(TrailSpacing.md),
            ) {
                if (editing != null && isBuiltin) {
                    Column(verticalArrangement = Arrangement.spacedBy(TrailSpacing.xs)) {
                        Text(
                            text = samplingProfileName(editing),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.sampling_builtin_name_fixed),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        isError = nameError != null,
                        label = {
                            Text(text = stringResource(R.string.sampling_editor_name_label))
                        },
                        supportingText =
                            nameError?.let { error ->
                                {
                                    Text(text = stringResource(error.messageRes()))
                                }
                            },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                IntervalOptionRow(
                    title = stringResource(R.string.sampling_editor_driving),
                    selectedMs = drivingMs,
                    enabled = { option -> option <= movingMs },
                    onSelect = { drivingMs = it },
                )
                IntervalOptionRow(
                    title = stringResource(R.string.sampling_editor_moving),
                    selectedMs = movingMs,
                    enabled = { option -> option >= drivingMs && option <= stillMs },
                    onSelect = { movingMs = it },
                )
                IntervalOptionRow(
                    title = stringResource(R.string.sampling_editor_still),
                    selectedMs = stillMs,
                    enabled = { option -> option >= movingMs },
                    onSelect = { stillMs = it },
                )
                Text(
                    text = stringResource(R.string.sampling_editor_order_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        SoftPrimaryButton(
            onClick = {
                val normalized = SamplingProfiles.normalizeName(name)
                when {
                    editing == null -> actions.addCustom(newId, normalized, tempo)
                    isBuiltin -> actions.saveBuiltin(editing.id, tempo)
                    else -> actions.updateCustom(editing.id, normalized, tempo)
                }
                onDone()
            },
            enabled = canSave,
            fillWidth = true,
        ) {
            Text(text = stringResource(R.string.sampling_action_save))
        }

        if (editing != null && isBuiltin && SamplingProfiles.isModifiedBuiltin(editing)) {
            TextButton(
                onClick = { showResetConfirm = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.sampling_action_reset),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showResetConfirm && editing != null) {
        DayTrailDialog(
            onDismissRequest = { showResetConfirm = false },
            title = {
                Text(text = stringResource(R.string.sampling_reset_confirm_title))
            },
            text = {
                Text(
                    text =
                        stringResource(
                            R.string.sampling_reset_confirm_body,
                            samplingProfileName(editing),
                        ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        actions.resetBuiltin(editing.id)
                        onDone()
                    },
                ) {
                    Text(text = stringResource(R.string.sampling_action_reset))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IntervalOptionRow(
    title: String,
    selectedMs: Long,
    enabled: (Long) -> Boolean,
    onSelect: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TrailSpacing.xs)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TrailChipSpacing),
            verticalArrangement = Arrangement.spacedBy(TrailChipSpacing),
        ) {
            SamplingProfiles.ALLOWED_INTERVALS_MS.forEach { option ->
                TrailChip(
                    label = samplingIntervalLabel(option),
                    selected = option == selectedMs,
                    enabled = enabled(option),
                    onClick = { onSelect(option) },
                )
            }
        }
    }
}

private fun ProfileNameError.messageRes(): Int =
    when (this) {
        ProfileNameError.BLANK -> R.string.sampling_editor_name_blank
        ProfileNameError.MULTILINE -> R.string.sampling_editor_name_multiline
        ProfileNameError.TOO_LONG -> R.string.sampling_editor_name_too_long
        ProfileNameError.DUPLICATE -> R.string.sampling_editor_name_duplicate
    }
