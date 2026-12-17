package com.hmilyld.daytrail.ui.screens.city

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.domain.CityCatalog
import com.hmilyld.daytrail.domain.CityRow
import com.hmilyld.daytrail.ui.appViewModelFactory
import com.hmilyld.daytrail.ui.components.EmptyState
import com.hmilyld.daytrail.ui.components.PaperCard
import com.hmilyld.daytrail.ui.components.SectionCard
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import com.hmilyld.daytrail.ui.theme.TrailType

/**
 * 去过的城市。
 *
 * 三层：省 → 地级市 → 县/县级市。**没有到访的层级不画**；市行只算市区，
 * 县行算自己——与详情页「地市全域」是两个口径，页面上各有说明。
 *
 * 列表里没有分母：分母要把「市 + 县」的口径解释清楚才不至于误导，
 * 而用户真正关心的是「我去过哪些」。
 */
@Composable
fun CityListScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenCity: (String, String) -> Unit,
    onOpenPlaces: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: CityListViewModel = viewModel(factory = appViewModelFactory(container))
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    CityListContent(
        state = state,
        onBack = onBack,
        onToggleCity = viewModel::toggleCity,
        onOpenCity = onOpenCity,
        onOpenPlaces = onOpenPlaces,
        modifier = modifier,
    )
}

@Composable
private fun CityListContent(
    state: CityListUiState,
    onBack: () -> Unit,
    onToggleCity: (String) -> Unit,
    onOpenCity: (String, String) -> Unit,
    onOpenPlaces: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        CityHeader(onBack = onBack)

        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.TopCenter,
        ) {
            when {
                state.loading ->
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                state.unitCount == 0 ->
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        EmptyState(
                            icon = Icons.Outlined.Place,
                            title = stringResource(R.string.cities_empty_title),
                            body = stringResource(R.string.cities_empty_body),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        // 0 座城市通常不是「没去过」，而是地点还没有行政区归属。
                        // 直接给一条去补全的路，别让用户自己找。
                        TextButton(onClick = onOpenPlaces) {
                            Text(
                                text = stringResource(R.string.cities_go_backfill),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                else ->
                    CityBody(
                        state = state,
                        onToggleCity = onToggleCity,
                        onOpenCity = onOpenCity,
                        modifier = Modifier.widthIn(max = TrailSpacing.contentMaxWidth),
                    )
            }
        }
    }
}

@Composable
private fun CityHeader(onBack: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Row(
            modifier =
                Modifier
                    .widthIn(max = TrailSpacing.contentMaxWidth)
                    .fillMaxWidth()
                    .padding(
                        start = TrailSpacing.sm,
                        end = TrailSpacing.gutter,
                        top = TrailSpacing.sm,
                        bottom = TrailSpacing.xs,
                    ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                )
            }
            Text(
                text = stringResource(R.string.cities_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun CityBody(
    state: CityListUiState,
    onToggleCity: (String) -> Unit,
    onOpenCity: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = CityCatalog.rows(state.provinces, state.expandedCities)
    val groups = remember(rows) { groupCityRows(rows) }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding =
            PaddingValues(
                start = TrailSpacing.gutter,
                end = TrailSpacing.gutter,
                top = TrailSpacing.xs,
                bottom = TrailSpacing.xl,
            ),
        // 每个省是一张独立的柔光纸卡，卡片之间留出明确间隔，不再让行直接漂在页底上。
        verticalArrangement = Arrangement.spacedBy(TrailSpacing.md),
    ) {
        item(key = "summary") {
            SectionCard {
                Text(
                    text = stringResource(R.string.cities_summary, state.unitCount),
                    style = TrailType.numericLg,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text =
                        if (state.missingRegionCount > 0) {
                            stringResource(
                                R.string.cities_note_partial,
                                state.missingRegionCount,
                            )
                        } else {
                            stringResource(R.string.cities_note)
                        },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = TrailSpacing.xs),
                )
            }
        }
        items(groups, key = { group -> group.key }) { group ->
            ProvinceCard(
                group = group,
                expandedCities = state.expandedCities,
                onToggleCity = onToggleCity,
                onOpenCity = onOpenCity,
            )
        }
    }
}

/** 一个省连同它下面的城市 / 县行，合成一张卡片。 */
private data class CityGroup(
    val key: String,
    val province: CityRow.Province,
    val children: List<CityRow>,
)

/**
 * 把 [CityCatalog.rows] 的扁平列表按省切回一组组。
 *
 * 组的 key 带序号：省名可能为空（未知省份），不能只拿名字当 LazyColumn key。
 */
private fun groupCityRows(rows: List<CityRow>): List<CityGroup> {
    val groups = mutableListOf<CityGroup>()
    var province: CityRow.Province? = null
    var children = mutableListOf<CityRow>()

    fun flush() {
        val header = province ?: return
        groups +=
            CityGroup(
                key = "p-${groups.size}-${header.name}",
                province = header,
                children = children,
            )
        children = mutableListOf()
    }

    rows.forEach { row ->
        if (row is CityRow.Province) {
            flush()
            province = row
        } else {
            children += row
        }
    }
    flush()
    return groups
}

@Composable
private fun ProvinceCard(
    group: CityGroup,
    expandedCities: Set<String>,
    onToggleCity: (String) -> Unit,
    onOpenCity: (String, String) -> Unit,
) {
    PaperCard(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            ProvinceRow(
                name = group.province.name,
                selfDays = group.province.selfDays,
                unitCount = group.province.unitCount,
                hasChildren = group.children.isNotEmpty(),
            )
            group.children.forEach { row ->
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = TrailSpacing.lg),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                when (row) {
                    is CityRow.City ->
                        CityNodeRow(
                            row = row,
                            expanded = row.code in expandedCities,
                            onToggle = { onToggleCity(row.code) },
                            onOpen = { onOpenCity(row.code, row.name) },
                        )
                    is CityRow.County ->
                        CountyRowView(
                            name = row.name,
                            visitDays = row.visitDays,
                            onOpen = { onOpenCity(row.cityCode, row.cityName) },
                        )
                    // 组内不会再出现省行；保留分支让 when 保持穷尽。
                    is CityRow.Province -> Unit
                }
            }
        }
    }
}

@Composable
private fun ProvinceRow(
    name: String,
    selfDays: Int?,
    unitCount: Int,
    hasChildren: Boolean,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(
                    start = TrailSpacing.lg,
                    end = TrailSpacing.lg,
                    top = TrailSpacing.md,
                    bottom = if (hasChildren) TrailSpacing.sm else TrailSpacing.md,
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name.ifBlank { stringResource(R.string.cities_unknown) },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text =
                if (selfDays != null) {
                    stringResource(R.string.cities_days, selfDays)
                } else {
                    stringResource(R.string.cities_units, unitCount)
                },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CityNodeRow(
    row: CityRow.City,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(onClick = onOpen)
                .padding(
                    start = TrailSpacing.lg,
                    end = if (row.expandable) TrailSpacing.xs else TrailSpacing.lg,
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text =
                    if (row.countyCount > 0) {
                        stringResource(
                            R.string.cities_city_subtitle,
                            row.selfDays,
                            row.countyCount,
                        )
                    } else {
                        stringResource(R.string.cities_days, row.selfDays)
                    },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (row.expandable) {
            IconButton(onClick = onToggle) {
                Icon(
                    imageVector =
                        if (expanded) {
                            Icons.Outlined.ExpandLess
                        } else {
                            Icons.Outlined.ExpandMore
                        },
                    contentDescription =
                        stringResource(
                            if (expanded) R.string.cities_collapse else R.string.cities_expand,
                        ),
                )
            }
        }
    }
}

@Composable
private fun CountyRowView(
    name: String,
    visitDays: Int,
    onOpen: () -> Unit,
) {
    val label = stringResource(R.string.cities_days, visitDays)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onOpen)
                .semantics(mergeDescendants = true) {
                    contentDescription = "$name，$label"
                    role = Role.Button
                }.padding(start = TrailSpacing.xl, end = TrailSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
