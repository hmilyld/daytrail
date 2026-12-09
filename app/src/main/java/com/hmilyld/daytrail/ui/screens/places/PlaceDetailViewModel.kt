package com.hmilyld.daytrail.ui.screens.places

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.data.db.dao.PlaceSummary
import com.hmilyld.daytrail.data.db.entity.StaySegmentEntity
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.domain.PlaceNeighbors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 合并候选：另一个地点，以及它离当前地点多远。 */
data class PlaceMergeTarget(
    val id: Long,
    val label: String?,
    val distanceMeters: Double,
)

/**
 * 到访记录的分页状态。
 *
 * `canLoadMore` 用「多取一条」判断，不能只看条数：
 * 刚好 20 条和还有第 21 条，用 `size == limit` 是分不出来的。
 *
 * `loading` 用来避免第一次查询返回前把「还没有到访记录」闪给用户看。
 */
data class PlaceVisitsUiState(
    val visits: List<StaySegmentEntity> = emptyList(),
    val canLoadMore: Boolean = false,
    val loading: Boolean = true,
)

/** 单个地点的详情。 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlaceDetailViewModel(
    private val repository: TrackRepository,
) : ViewModel() {
    private val _place = MutableStateFlow<PlaceSummary?>(null)
    val place: StateFlow<PlaceSummary?> = _place.asStateFlow()

    /**
     * 可以合并进来的地点，按距离升序。
     *
     * 只列 [PlaceNeighbors.PICK_RADIUS_METERS] 以内的：相隔一公里的两个地点
     * 合并没有意义，列出来只会把选择列表拉长。
     */
    private val _targets = MutableStateFlow<List<PlaceMergeTarget>>(emptyList())
    val targets: StateFlow<List<PlaceMergeTarget>> = _targets.asStateFlow()

    /** 当前已加载的地点。到访记录的分页依赖它。 */
    private val loadedId = MutableStateFlow<Long?>(null)

    /** 到访记录一次显示多少条。点「显示更多」时 +[VISIT_PAGE]。 */
    private val visitLimit = MutableStateFlow(VISIT_PAGE)

    val visits: StateFlow<PlaceVisitsUiState> =
        combine(loadedId, visitLimit) { id, limit -> id to limit }
            .flatMapLatest { (id, limit) ->
                if (id == null) {
                    flowOf(PlaceVisitsUiState())
                } else {
                    // 多取一条：用来判断「还有更多」，同时不把 21 条都塞给界面。
                    repository.observePlaceVisits(id, limit + 1).map { rows ->
                        PlaceVisitsUiState(
                            visits = rows.take(limit),
                            canLoadMore = rows.size > limit,
                            loading = false,
                        )
                    }
                }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = PlaceVisitsUiState(),
            )

    private var job: Job? = null

    fun load(id: Long) {
        if (loadedId.value == id) return
        visitLimit.value = VISIT_PAGE
        loadedId.value = id
        job?.cancel()
        job =
            viewModelScope.launch {
                // 同时订阅单个地点和全部地点：合并之后两边都要跟着刷新，
                // 而候选列表本来就依赖全部地点。
                combine(repository.observePlace(id), repository.observePlaces()) { self, all ->
                    self to all
                }.collect { (self, all) ->
                    _place.value = self
                    _targets.value = buildTargets(id, all)
                }
            }
    }

    /** 继续加载 20 条到访记录。 */
    fun showMoreVisits() {
        visitLimit.value += VISIT_PAGE
    }

    private fun buildTargets(
        id: Long,
        all: List<PlaceSummary>,
    ): List<PlaceMergeTarget> {
        val entries =
            all.filter { !it.place.suppressed }.map { summary ->
                PlaceNeighbors.Entry(
                    id = summary.place.id,
                    point = GeoPoint(summary.place.latitude, summary.place.longitude),
                    radiusMeters = summary.place.radiusMeters,
                )
            }
        val labels = all.associate { it.place.id to it.place.label }

        // 距离排序、半径过滤都在 PlaceNeighbors 里，和列表页的「疑似重复」共用同一套，
        // 免得两处半径各写一份（这正是 0.3.2 那次 500/1000 不一致的来由）。
        return PlaceNeighbors
            .around(entries, fromId = id, radiusMeters = PlaceNeighbors.PICK_RADIUS_METERS)
            .map { neighbor ->
                PlaceMergeTarget(
                    id = neighbor.id,
                    label = labels[neighbor.id],
                    distanceMeters = neighbor.distanceMeters,
                )
            }
    }

    fun rename(
        id: Long,
        label: String,
    ) {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch { repository.renamePlace(id, trimmed) }
    }

    /**
     * 标记这个地点是家 / 公司。
     *
     * 用 `NonCancellable` 包住写库：用户点完「家」立刻按返回时，页面的 scope 会被取消，
     * 事务跟着回滚——界面看起来标好了，其实没存。角色是一次明确的用户意图，必须落库。
     * 真正的状态来自 `observePlace`，写成功后分段按钮自己会变，不需要本地副本。
     */
    fun setRole(
        id: Long,
        role: String,
    ) {
        viewModelScope.launch {
            withContext(NonCancellable) { repository.setPlaceRole(id, role) }
        }
    }

    /**
     * 把当前地点合并进 [toId]。
     *
     * suspend：调用方要等写库完成再返回，否则弹栈会取消写入，合并只做了一半
     * （停留改判了、源地点还没删）。
     */
    suspend fun merge(
        fromId: Long,
        toId: Long,
    ): Boolean = repository.mergePlaces(fromId, toId)

    /** 删除地点。suspend：调用方要等写库完成再返回，避免弹栈取消写入。 */
    suspend fun remove(id: Long) {
        repository.suppressPlace(id)
    }

    private companion object {
        /** 一次加载的到访条数。 */
        const val VISIT_PAGE = 20
    }
}
