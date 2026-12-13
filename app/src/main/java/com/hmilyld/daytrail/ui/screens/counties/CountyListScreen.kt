package com.hmilyld.daytrail.ui.screens.counties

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
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.core.DateLabels
import com.hmilyld.daytrail.domain.CountyCatalog
import com.hmilyld.daytrail.domain.CountyRow
import com.hmilyld.daytrail.domain.CountyVisit
import com.hmilyld.daytrail.ui.appViewModelFactory
import com.hmilyld.daytrail.ui.components.EmptyState
import com.hmilyld.daytrail.ui.components.SectionCard
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import com.hmilyld.daytrail.ui.theme.TrailType
import java.time.Instant
import java.time.ZoneId

/**
 * 去过的县。
 *
 * 三级来自 adcode 的层级，名称来自逆地理编码：**没有任何行政区边界数据**，
 * 因此也不涉及地图审核。同样的原因，这里只列「停留过的县」——
 * 过境枚举不出来，界面上必须把这句话写在数字旁边。
 */
@Composable
fun CountyListScreen(
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: CountiesViewModel = viewModel(factory = appViewModelFactory(container))
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    CountyListContent(state = state, onBack = onBack, modifier = modifier)
}

@Composable
private fun CountyListContent(
    state: CountiesUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        CountyHeader(onBack = onBack)

        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.TopCenter,
        ) {
            when {
                state.loading ->
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                state.countyCount == 0 ->
                    EmptyState(
                        icon = Icons.Outlined.Place,
                        title = stringResource(R.string.counties_empty_title),
                        body = stringResource(R.string.counties_empty_body),
                        modifier = Modifier.fillMaxSize(),
                    )
                else ->
                    CountyBody(
                        state = state,
                        modifier = Modifier.widthIn(max = TrailSpacing.contentMaxWidth),
                    )
            }
        }
    }
}

@Composable
private fun CountyHeader(onBack: () -> Unit) {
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
                text = stringResource(R.string.counties_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun CountyBody(
    state: CountiesUiState,
    modifier: Modifier = Modifier,
) {
    val rows = CountyCatalog.rows(state.groups)

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding =
            PaddingValues(
                start = TrailSpacing.gutter,
                end = TrailSpacing.gutter,
                top = TrailSpacing.xs,
                bottom = TrailSpacing.xl,
            ),
        verticalArrangement = Arrangement.spacedBy(TrailSpacing.xs),
    ) {
        item(key = "summary") {
            SummaryCard(countyCount = state.countyCount)
        }
        items(rows, key = { row -> rowKey(row) }) { row ->
            when (row) {
                is CountyRow.Province ->
                    Text(
                        text =
                            stringResource(
                                R.string.counties_province,
                                row.name.ifBlank { stringResource(R.string.counties_unknown) },
                                row.countyCount,
                            ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier =
                            Modifier.padding(
                                top = TrailSpacing.md,
                                bottom = TrailSpacing.xs,
                            ),
                    )
                is CountyRow.City ->
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = TrailSpacing.sm),
                    )
                is CountyRow.County -> CountyRowView(visit = row.visit)
            }
        }
    }
}

@Composable
private fun SummaryCard(countyCount: Int) {
    SectionCard {
        Text(
            text =
                stringResource(
                    R.string.counties_summary,
                    countyCount,
                    CountyCatalog.TOTAL_COUNTIES,
                ),
            style = TrailType.numericLg,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(R.string.counties_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = TrailSpacing.xs),
        )
    }
}

@Composable
private fun CountyRowView(visit: CountyVisit) {
    val name =
        visit.countyName.ifBlank { stringResource(R.string.counties_unknown) }
    val last =
        Instant
            .ofEpochMilli(visit.lastMs)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
    val detail =
        stringResource(
            R.string.counties_row_detail,
            visit.visitDays,
            visit.stayCount,
            DateLabels.short(last),
        )

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(start = TrailSpacing.md, top = TrailSpacing.xs, bottom = TrailSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** LazyColumn 的 key：省与市用名称，县用 adcode（跨省同名区县不会撞）。 */
private fun rowKey(row: CountyRow): String =
    when (row) {
        is CountyRow.Province -> "p-${row.name}"
        is CountyRow.City -> "c-${row.name}"
        is CountyRow.County -> "x-${row.visit.countyCode}"
    }
