package com.hmilyld.daytrail.ui.screens.places

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.Marker
import com.amap.api.maps.model.MarkerOptions
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.core.DateLabels
import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.DistanceFormat
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.core.formatDuration
import com.hmilyld.daytrail.data.db.dao.PlaceSummary
import com.hmilyld.daytrail.data.db.entity.PlaceEntity
import com.hmilyld.daytrail.data.db.entity.PlaceRole
import com.hmilyld.daytrail.domain.PlaceNeighbors
import com.hmilyld.daytrail.domain.StaySpan
import com.hmilyld.daytrail.ui.appViewModelFactory
import com.hmilyld.daytrail.ui.components.SectionCard
import com.hmilyld.daytrail.ui.components.TrailingChevron
import com.hmilyld.daytrail.ui.components.map.AmapView
import com.hmilyld.daytrail.ui.components.map.MapUnavailablePlaceholder
import com.hmilyld.daytrail.ui.components.map.rememberAmapAvailable
import com.hmilyld.daytrail.ui.components.trailSegmentedColors
import com.hmilyld.daytrail.ui.theme.DayTrailTheme
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 地点详情：把地点放回地图上。
 *
 * 列表里只有名字和次数是不够的——「这个未命名地点到底在哪」必须看一眼地图。
 * 这里还能改名和删除，列表就只负责浏览。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceDetailScreen(
    placeId: Long,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDay: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: PlaceDetailViewModel = viewModel(factory = appViewModelFactory(container))
    val place by viewModel.place.collectAsStateWithLifecycle()
    val targets by viewModel.targets.collectAsStateWithLifecycle()
    val visits by viewModel.visits.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val shareLabel = stringResource(R.string.places_share)
    val shareChooserTitle = stringResource(R.string.places_share_chooser)

    LaunchedEffect(placeId) { viewModel.load(placeId) }

    var renaming by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var pickingTarget by remember { mutableStateOf(false) }
    var pendingTarget by remember { mutableStateOf<PlaceMergeTarget?>(null) }
    val scope = rememberCoroutineScope()
    val mapAvailable = rememberAmapAvailable()

    val point =
        place?.place?.let { entity ->
            GeoPoint(entity.latitude, entity.longitude)
        }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(place?.place?.label ?: stringResource(R.string.places_unnamed))
                        val region = place?.place?.regionLabel()
                        if (!region.isNullOrBlank()) {
                            Text(
                                text = region,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val summary = place ?: return@IconButton
                            val send =
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        container.placeExportManager.shareText(summary),
                                    )
                                }
                            context.startActivity(Intent.createChooser(send, shareChooserTitle))
                        },
                        enabled = place != null,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.IosShare,
                            contentDescription = shareLabel,
                        )
                    }
                    IconButton(onClick = { renaming = true }, enabled = place != null) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.places_rename),
                        )
                    }
                    IconButton(onClick = { removing = true }, enabled = place != null) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.places_delete),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        ) {
            val summary = place
            // 面板本身是滚动区：地图固定占一段，名字/角色/到访记录在下面滚。
            // 信息卡以前浮在地图上，会压住左下角的高德 logo，这次顺手移出来。
            val panel: @Composable (Modifier) -> Unit = { panelModifier ->
                if (summary != null) {
                    PlacePanel(
                        summary = summary,
                        targets = targets,
                        visits = visits,
                        onMergeClick = { pickingTarget = true },
                        onRoleChange = { role -> viewModel.setRole(placeId, role) },
                        onOpenDay = onOpenDay,
                        onShowMore = viewModel::showMoreVisits,
                        modifier = panelModifier,
                    )
                }
            }

            if (maxWidth >= TrailSpacing.wideBreakpoint) {
                Row(modifier = Modifier.fillMaxSize()) {
                    PlaceMapPane(
                        point = point,
                        mapAvailable = mapAvailable,
                        modifier = Modifier.weight(0.6f).fillMaxHeight(),
                    )
                    VerticalDivider()
                    panel(Modifier.weight(0.4f).fillMaxHeight())
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    PlaceMapPane(
                        point = point,
                        mapAvailable = mapAvailable,
                        modifier = Modifier.fillMaxWidth().weight(0.55f),
                    )
                    panel(Modifier.fillMaxWidth().weight(0.45f))
                }
            }
        }
    }

    if (renaming) {
        val current = place
        PlaceNameDialog(
            title = stringResource(R.string.places_rename_title),
            initial = current?.place?.label.orEmpty(),
            onDismiss = { renaming = false },
            onConfirm = { label ->
                viewModel.rename(placeId, label)
                renaming = false
            },
        )
    }

    if (removing) {
        AlertDialog(
            onDismissRequest = { removing = false },
            title = { Text(stringResource(R.string.places_delete_title)) },
            text = { Text(stringResource(R.string.places_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        removing = false
                        // 等写库完成再返回，避免弹栈取消写入
                        scope.launch {
                            viewModel.remove(placeId)
                            onBack()
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { removing = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (pickingTarget) {
        AlertDialog(
            onDismissRequest = { pickingTarget = false },
            title = { Text(stringResource(R.string.places_merge_title)) },
            text = {
                if (targets.isEmpty()) {
                    Text(stringResource(R.string.places_merge_empty))
                } else {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            text = stringResource(R.string.places_merge_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        targets.forEach { target ->
                            TextButton(
                                onClick = {
                                    pickingTarget = false
                                    pendingTarget = target
                                },
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = TrailSpacing.minTouchTarget),
                                contentPadding =
                                    PaddingValues(
                                        horizontal = TrailSpacing.sm,
                                        vertical = TrailSpacing.xs,
                                    ),
                            ) {
                                Text(
                                    text =
                                        stringResource(
                                            R.string.places_merge_target,
                                            target.displayName(),
                                            DistanceFormat.roundedMeters(target.distanceMeters),
                                        ),
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickingTarget = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    pendingTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingTarget = null },
            title = {
                Text(
                    stringResource(R.string.places_merge_confirm_title, target.displayName()),
                )
            },
            text = {
                Text(
                    stringResource(
                        R.string.places_merge_confirm_body,
                        target.displayName(),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingTarget = null
                        // 等写库完成再返回，避免弹栈取消写入。
                        // 合并被拒（源/目标已不存在，或距离超出半径上限）时留在本页，
                        // 别让用户以为合并成功了。
                        scope.launch {
                            if (viewModel.merge(placeId, target.id)) onBack()
                        }
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

/** 地图区。x86_64 上高德不可用时显示占位说明，不留黑屏。 */
@Composable
private fun PlaceMapPane(
    point: GeoPoint?,
    mapAvailable: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        if (mapAvailable) {
            PlaceMap(point = point, modifier = Modifier.fillMaxSize())
        } else {
            MapUnavailablePlaceholder(modifier = Modifier.fillMaxSize())
        }
    }
}

/** 地图下方 / 右侧的滚动面板：角色、合并、到访记录。 */
@Composable
private fun PlacePanel(
    summary: PlaceSummary,
    targets: List<PlaceMergeTarget>,
    visits: PlaceVisitsUiState,
    onMergeClick: () -> Unit,
    onRoleChange: (String) -> Unit,
    onOpenDay: (String) -> Unit,
    onShowMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = TrailSpacing.lg,
                    vertical = TrailSpacing.md,
                ),
        verticalArrangement = Arrangement.spacedBy(TrailSpacing.md),
    ) {
        PlaceInfoCard(
            summary = summary,
            suspect = targets.firstOrNull()?.takeIf { it.isSuspect() },
            canMerge = targets.isNotEmpty(),
            onMergeClick = onMergeClick,
            onRoleChange = onRoleChange,
        )
        PlaceVisitsCard(
            visits = visits,
            onOpenDay = onOpenDay,
            onShowMore = onShowMore,
        )
    }
}

/** 到访记录：一段停留一行。跨午夜会拆成两行，和单日时间轴一致。 */
@Composable
private fun PlaceVisitsCard(
    visits: PlaceVisitsUiState,
    onOpenDay: (String) -> Unit,
    onShowMore: () -> Unit,
) {
    SectionCard(title = stringResource(R.string.place_visits_title)) {
        when {
            visits.loading -> {
                Text(
                    text = stringResource(R.string.place_visits_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = TrailSpacing.xs),
                )
            }

            visits.visits.isEmpty() -> {
                Text(
                    text = stringResource(R.string.place_visits_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.place_visits_empty_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = TrailSpacing.xs),
                )
            }

            else -> {
                visits.visits.forEachIndexed { index, visit ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    PlaceVisitRow(visit = visit, onOpenDay = onOpenDay)
                }
                if (visits.canLoadMore) {
                    TextButton(
                        onClick = onShowMore,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = stringResource(R.string.place_visits_more))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceVisitRow(
    visit: StaySpan,
    onOpenDay: (String) -> Unit,
) {
    val date = runCatching { LocalDate.parse(visit.dayKey.value) }.getOrNull()
    val dateLabel = date?.let(DateLabels::full) ?: visit.dayKey.value
    val start = DateLabels.time(visit.startMs)
    val end = DateLabels.time(visit.endMs)
    val timeRange = stringResource(R.string.place_visits_time, start, end)
    val duration = formatDuration(((visit.endMs - visit.startMs) / 1000).coerceAtLeast(0))
    val spoken = stringResource(R.string.place_visits_row_desc, dateLabel, timeRange, duration)
    val openLabel = stringResource(R.string.place_visits_open)

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onOpenDay(visit.dayKey.value) }
                .heightIn(min = 56.dp)
                .clearAndSetSemantics {
                    contentDescription = spoken
                    onClick(label = openLabel) {
                        onOpenDay(visit.dayKey.value)
                        true
                    }
                }.padding(vertical = TrailSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = dateLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = timeRange,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        Text(
            text = duration,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(TrailSpacing.xs))
        TrailingChevron()
    }
}

/** 距得够近才提示「疑似同一个地方」。 */
private fun PlaceMergeTarget.isSuspect(): Boolean =
    distanceMeters <= PlaceNeighbors.SUSPECT_RADIUS_METERS

/** 候选的显示名。未命名的地点在界面上不能显示空白。 */
@Composable
private fun PlaceMergeTarget.displayName(): String =
    label?.takeIf { it.isNotBlank() } ?: stringResource(R.string.places_unnamed)

/**
 * 只画一个标记。
 *
 * 不调用 `map.clear()`：地图实例是全局复用的，清空会把别的图层的覆盖物一起清掉。
 */
@Composable
private fun PlaceMap(
    point: GeoPoint?,
    modifier: Modifier = Modifier,
) {
    var amap by remember { mutableStateOf<AMap?>(null) }
    var marker by remember { mutableStateOf<Marker?>(null) }

    AmapView(
        modifier = modifier,
        onMapReady = { map -> amap = map },
    )

    LaunchedEffect(amap, point) {
        val map = amap ?: return@LaunchedEffect
        val target = point ?: return@LaunchedEffect
        val position = LatLng(target.latitude, target.longitude)

        marker?.remove()
        marker = map.addMarker(MarkerOptions().position(position))
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(position, PLACE_ZOOM))
    }

    DisposableEffect(Unit) {
        onDispose { marker?.remove() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaceInfoCard(
    summary: com.hmilyld.daytrail.data.db.dao.PlaceSummary,
    suspect: PlaceMergeTarget?,
    canMerge: Boolean,
    onMergeClick: () -> Unit,
    onRoleChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val zone = ZoneId.systemDefault()
    val lastSeen = Instant.ofEpochMilli(summary.place.lastSeenMs).atZone(zone).toLocalDate()
    val text =
        if (summary.visitDays > 0) {
            stringResource(R.string.places_visit_days, summary.visitDays) +
                " · " +
                stringResource(R.string.places_last_seen, lastSeen.monthValue, lastSeen.dayOfMonth)
        } else {
            stringResource(R.string.places_never_visited)
        }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = TrailSpacing.lg, vertical = TrailSpacing.md),
        ) {
            // 角色：家 / 公司。这是「家」的唯一来源，推送里的距离和预计到达都读它。
            Text(
                text = stringResource(R.string.place_role_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = TrailSpacing.xs),
            )
            SingleChoiceSegmentedButtonRow(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = TrailSpacing.xs),
            ) {
                val roles = PlaceRole.assignable
                roles.forEachIndexed { index, role ->
                    SegmentedButton(
                        selected = summary.place.role == role,
                        onClick = { onRoleChange(role) },
                        shape = SegmentedButtonDefaults.itemShape(index, roles.size),
                        colors = trailSegmentedColors(),
                    ) {
                        Text(text = stringResource(placeRoleLabelRes(role)))
                    }
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = TrailSpacing.sm),
            )
            if (suspect != null) {
                Text(
                    text =
                        stringResource(
                            R.string.places_merge_hint,
                            suspect.displayName(),
                            stringResource(
                                R.string.places_merge_distance,
                                DistanceFormat.roundedMeters(suspect.distanceMeters),
                            ),
                        ),
                    style = MaterialTheme.typography.labelMedium,
                    // 同 PlacesScreen：琥珀色文字在浅色背景上只有 2.0:1，不可用于文字
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (canMerge) {
                TextButton(
                    onClick = onMergeClick,
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                ) {
                    Text(stringResource(R.string.places_merge))
                }
            }
        }
    }
}

private const val PLACE_ZOOM = 16f

@Preview(showBackground = true, name = "地点详情 - 到访记录")
@Composable
private fun PlaceVisitsPreview() {
    DayTrailTheme {
        Column(modifier = Modifier.padding(TrailSpacing.lg)) {
            PlaceVisitsCard(
                visits =
                    PlaceVisitsUiState(
                        visits =
                            listOf(
                                StaySpan(
                                    dayKey = DayKey("2026-12-09"),
                                    startMs = 0L,
                                    endMs = 33_840_000L,
                                    point = GeoPoint(31.2304, 121.4737),
                                    radiusMeters = 80.0,
                                    placeId = null,
                                ),
                                StaySpan(
                                    dayKey = DayKey("2026-12-08"),
                                    startMs = 0L,
                                    endMs = 27_840_000L,
                                    point = GeoPoint(31.2304, 121.4737),
                                    radiusMeters = 80.0,
                                    placeId = null,
                                ),
                            ),
                        canLoadMore = true,
                        loading = false,
                    ),
                onOpenDay = {},
                onShowMore = {},
            )
        }
    }
}

/** 省 · 市 · 县，去掉重复（直辖市省市同名）。没有归属时返回 null。 */
internal fun PlaceEntity.regionLabel(): String? {
    val parts =
        listOf(provinceName, cityName, countyName)
            .filterNotNull()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}
