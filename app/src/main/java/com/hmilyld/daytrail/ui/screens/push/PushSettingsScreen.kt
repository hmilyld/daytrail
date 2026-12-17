package com.hmilyld.daytrail.ui.screens.push

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.db.dao.PlaceSummary
import com.hmilyld.daytrail.data.push.PushChannel
import com.hmilyld.daytrail.data.push.PushChannelKind
import com.hmilyld.daytrail.data.push.PushRecord
import com.hmilyld.daytrail.data.push.PushTemplate
import com.hmilyld.daytrail.domain.PushUrlMask
import com.hmilyld.daytrail.ui.appViewModelFactory
import com.hmilyld.daytrail.ui.components.CalloutBanner
import com.hmilyld.daytrail.ui.components.CalloutTone
import com.hmilyld.daytrail.ui.components.DayTrailDialog
import com.hmilyld.daytrail.ui.screens.settings.SettingsNavRow
import com.hmilyld.daytrail.ui.screens.settings.SettingsSection
import com.hmilyld.daytrail.ui.screens.settings.SettingsSwitchRow
import com.hmilyld.daytrail.ui.theme.DayTrailTheme
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * 消息推送设置。
 *
 * 分组顺序按「越靠前越需要用户先做决定」排：
 * 先看说明（这是唯一会把数据发出去的功能），再配接收方，
 * 然后是「家」（没有它就没有距离与预计到达），最后才是模板与发送选项。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PushSettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenPlaces: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: PushSettingsViewModel = viewModel(factory = appViewModelFactory(container))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var channelDraft by remember { mutableStateOf<PushChannel?>(null) }
    var channelIsNew by remember { mutableStateOf(false) }
    var showConsent by remember { mutableStateOf(false) }
    var templateDraft by remember { mutableStateOf<PushTemplate?>(null) }
    var templateIsNew by remember { mutableStateOf(false) }
    var showHomePicker by remember { mutableStateOf(false) }
    var deletingChannel by remember { mutableStateOf<PushChannel?>(null) }
    var deletingTemplate by remember { mutableStateOf<PushTemplate?>(null) }

    val testSentText = stringResource(R.string.push_test_sent)
    val testFailedTemplate = stringResource(R.string.push_test_failed)
    LaunchedEffect(Unit) {
        viewModel.testResult.collect { result ->
            val message =
                when (result) {
                    PushTestResult.Sent -> testSentText
                    is PushTestResult.Failed ->
                        String.format(Locale.getDefault(), testFailedTemplate, result.reason)
                }
            snackbarHostState.showSnackbar(message)
        }
    }

    fun openNewChannel() {
        channelIsNew = true
        channelDraft =
            PushChannel(
                id = UUID.randomUUID().toString(),
                name = "",
                kind = PushChannelKind.BARK,
                endpoint = "https://api.day.app",
            )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.push_settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = TrailSpacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(modifier = Modifier.widthIn(max = TrailSpacing.contentMaxWidth)) {
                    CalloutBanner(
                        text = stringResource(R.string.push_intro),
                        tone = CalloutTone.INFO,
                        icon = Icons.Outlined.Lock,
                        modifier = Modifier.padding(top = TrailSpacing.md),
                    )

                    // ---- 接收方 ----
                    SettingsSection(title = stringResource(R.string.push_channels_title)) {
                        if (state.config.channels.isEmpty()) {
                            SettingsInfoText(
                                text = stringResource(R.string.push_channels_empty),
                            )
                        }
                        state.config.channels.forEachIndexed { index, channel ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                            ChannelRow(
                                channel = channel,
                                onClick = {
                                    channelIsNew = false
                                    channelDraft = channel
                                },
                                onEnabledChange = { enabled ->
                                    viewModel.setChannelEnabled(channel.id, enabled)
                                },
                            )
                        }
                        TextButton(
                            onClick = {
                                if (state.config.consentAcknowledged) {
                                    openNewChannel()
                                } else {
                                    showConsent = true
                                }
                            },
                            modifier = Modifier.padding(horizontal = TrailSpacing.sm),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.push_channel_add),
                                modifier = Modifier.padding(start = TrailSpacing.sm),
                            )
                        }
                    }

                    // ---- 家的位置 ----
                    SettingsSection(title = stringResource(R.string.push_home_title)) {
                        val home = state.home
                        if (state.selectablePlaces.isEmpty()) {
                            // 一个地点都没有时，距离和 ETA 根本算不出来，
                            // 引导用户去地点页，而不是给一个点不动的空选项。
                            SettingsNavRow(
                                icon = Icons.Outlined.Place,
                                title = stringResource(R.string.push_home_unset),
                                subtitle = stringResource(R.string.push_home_missing),
                                onClick = onOpenPlaces,
                            )
                            TextButton(
                                onClick = onOpenPlaces,
                                modifier = Modifier.padding(horizontal = TrailSpacing.sm),
                            ) {
                                Text(text = stringResource(R.string.push_home_action))
                            }
                        } else {
                            // 「家」是地点表上的角色，这里只是它的另一个入口
                            SettingsNavRow(
                                icon = Icons.Outlined.Home,
                                title =
                                    home?.place?.label?.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.push_home_unset),
                                subtitle =
                                    if (home == null) {
                                        stringResource(R.string.push_home_pick)
                                    } else {
                                        stringResource(R.string.push_home_set)
                                    },
                                onClick = { showHomePicker = true },
                            )
                        }
                    }

                    // ---- 快捷消息 ----
                    SettingsSection(title = stringResource(R.string.push_templates_title)) {
                        if (state.config.templates.isEmpty()) {
                            SettingsInfoText(text = stringResource(R.string.push_templates_empty))
                        }
                        state.config.templates.forEachIndexed { index, template ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                            TemplateRow(
                                template = template,
                                onClick = {
                                    templateIsNew = false
                                    templateDraft = template
                                },
                            )
                        }
                        Row {
                            TextButton(
                                onClick = {
                                    templateIsNew = true
                                    templateDraft =
                                        PushTemplate(
                                            id = UUID.randomUUID().toString(),
                                            title = "",
                                            body = "",
                                        )
                                },
                                modifier = Modifier.padding(horizontal = TrailSpacing.sm),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.push_template_add),
                                    modifier = Modifier.padding(start = TrailSpacing.sm),
                                )
                            }
                            TextButton(onClick = viewModel::restoreDefaultTemplates) {
                                Text(text = stringResource(R.string.push_template_restore))
                            }
                        }
                    }

                    // ---- 发送方式 ----
                    SettingsSection(title = stringResource(R.string.push_send_section)) {
                        SettingsSwitchRow(
                            icon = Icons.Outlined.Visibility,
                            title = stringResource(R.string.push_confirm_before_send),
                            subtitle = stringResource(R.string.push_confirm_before_send_desc),
                            checked = state.config.confirmBeforeSend,
                            onCheckedChange = viewModel::setConfirmBeforeSend,
                        )
                    }

                    // ---- 最近发送 ----
                    SettingsSection(title = stringResource(R.string.push_recent_title)) {
                        if (state.config.recent.isEmpty()) {
                            SettingsInfoText(text = stringResource(R.string.push_recent_empty))
                        } else {
                            state.config.recent.take(RECENT_LIMIT).forEach { record ->
                                RecentRow(record = record)
                            }
                            TextButton(
                                onClick = viewModel::clearRecent,
                                modifier = Modifier.padding(horizontal = TrailSpacing.sm),
                            ) {
                                Text(text = stringResource(R.string.push_recent_clear))
                            }
                        }
                    }

                    Column(modifier = Modifier.padding(bottom = TrailSpacing.xxl)) {}
                }
            }
        }
    }

    channelDraft?.let { draft ->
        PushChannelDialog(
            initial = draft,
            isNew = channelIsNew,
            onDismiss = { channelDraft = null },
            onSave = { channel ->
                viewModel.saveChannel(channel)
                channelDraft = null
            },
            onDelete = { channel ->
                channelDraft = null
                deletingChannel = channel
            },
            onTest = viewModel::testChannel,
        )
    }

    templateDraft?.let { draft ->
        PushTemplateDialog(
            initial = draft,
            isNew = templateIsNew,
            onDismiss = { templateDraft = null },
            onSave = { template ->
                viewModel.saveTemplate(template)
                templateDraft = null
            },
            onDelete = { template ->
                templateDraft = null
                deletingTemplate = template
            },
        )
    }

    if (showConsent) {
        DayTrailDialog(
            onDismissRequest = { showConsent = false },
            title = { Text(text = stringResource(R.string.push_consent_title)) },
            text = { Text(text = stringResource(R.string.push_consent_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConsent = false
                        viewModel.acknowledgeConsent()
                        openNewChannel()
                    },
                ) {
                    Text(text = stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConsent = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    deletingChannel?.let { channel ->
        DayTrailDialog(
            onDismissRequest = { deletingChannel = null },
            title = { Text(text = stringResource(R.string.push_channel_delete_title)) },
            text = { Text(text = stringResource(R.string.push_channel_delete_body, channel.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteChannel(channel.id)
                        deletingChannel = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingChannel = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    deletingTemplate?.let { template ->
        DayTrailDialog(
            onDismissRequest = { deletingTemplate = null },
            title = { Text(text = stringResource(R.string.push_template_delete_title)) },
            text = {
                Text(text = stringResource(R.string.push_template_delete_body, template.title))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteTemplate(template.id)
                        deletingTemplate = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTemplate = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showHomePicker) {
        HomePickerDialog(
            places = state.selectablePlaces,
            selectedId = state.home?.place?.id,
            onPick = { id ->
                viewModel.setHome(id)
                showHomePicker = false
            },
            onDismiss = { showHomePicker = false },
        )
    }
}

@Composable
private fun ChannelRow(
    channel: PushChannel,
    onClick: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
) {
    val host = PushUrlMask.hostOf(channel.endpoint)
    val kindLabel = stringResource(channel.kind.labelRes())
    val incompleteLabel = stringResource(R.string.push_channel_incomplete)
    val detail =
        buildString {
            append(kindLabel)
            if (channel.kind == PushChannelKind.WEBHOOK && channel.method.isNotBlank()) {
                append(" · ").append(channel.method)
            }
            if (host.isNotEmpty()) append(" · ").append(host)
            if (!channel.complete) append(" · ").append(incompleteLabel)
        }
    ListItem(
        headlineContent = {
            Text(text = channel.name.ifBlank { stringResource(R.string.push_channel_name) })
        },
        supportingContent = { Text(text = detail) },
        trailingContent = {
            // 开关自己处理点击；整行点击才是「编辑」
            Switch(checked = channel.enabled, onCheckedChange = onEnabledChange)
        },
        colors =
            ListItemDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 56.dp),
    )
}

@Composable
private fun TemplateRow(
    template: PushTemplate,
    onClick: () -> Unit,
) {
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
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 56.dp),
    )
}

@Composable
private fun RecentRow(record: PushRecord) {
    Column(modifier = Modifier.padding(horizontal = TrailSpacing.lg, vertical = TrailSpacing.md)) {
        Text(
            text =
                "${DATE_FORMAT.format(
                    Instant.ofEpochMilli(record.atMs).atZone(ZoneId.systemDefault()),
                )}" +
                    " · ${record.channelName}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text =
                if (record.ok) {
                    stringResource(R.string.push_recent_sent)
                } else {
                    stringResource(R.string.push_recent_failed) +
                        record.detail
                            .takeIf { it.isNotBlank() }
                            ?.let { " · $it" }
                            .orEmpty()
                },
            style = MaterialTheme.typography.bodySmall,
            color =
                if (record.ok) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.error
                },
        )
    }
}

@Composable
private fun SettingsInfoText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            Modifier.padding(
                start = TrailSpacing.lg,
                end = TrailSpacing.lg,
                top = TrailSpacing.md,
                bottom = TrailSpacing.md,
            ),
    )
}

@Composable
private fun HomePickerDialog(
    places: List<PlaceSummary>,
    selectedId: Long?,
    onPick: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    DayTrailDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.push_home_title)) },
        text = {
            Column(
                modifier =
                    Modifier
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(TrailSpacing.xs),
            ) {
                TextButton(onClick = { onPick(null) }) {
                    Text(text = stringResource(R.string.push_home_unset))
                }
                places.forEach { summary ->
                    val label = summary.place.label?.takeIf { it.isNotBlank() }
                    ListItem(
                        headlineContent = {
                            Text(
                                text =
                                    label
                                        ?: stringResource(R.string.places_unnamed),
                            )
                        },
                        trailingContent = {
                            if (summary.place.id == selectedId) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                        colors =
                            ListItemDefaults.colors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { onPick(summary.place.id) }
                                .heightIn(min = 56.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

/** 最近发送只展示这么多条，完整记录没有查看价值。 */
private const val RECENT_LIMIT = 8

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

@Preview(showBackground = true, name = "推送设置")
@Composable
private fun PushSettingsPreview() {
    DayTrailTheme {
        // 预览只画静态说明，依赖容器的部分在真机上看
        CalloutBanner(
            text = stringResource(R.string.push_intro),
            tone = CalloutTone.INFO,
            icon = Icons.Outlined.Lock,
            modifier = Modifier.padding(TrailSpacing.lg),
        )
    }
}
