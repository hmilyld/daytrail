package com.hmilyld.daytrail.ui.screens.places

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.data.db.dao.PlaceSummary
import com.hmilyld.daytrail.data.geocode.NamingFailure
import com.hmilyld.daytrail.data.geocode.NamingResult
import com.hmilyld.daytrail.data.geocode.primary
import com.hmilyld.daytrail.data.repo.TrackRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 地点页 ViewModel。
 *
 * 地点是派生数据（由停留聚类而来），所以这里只做改名和「删除」两件事：
 * - 改名写进 place 表，所有引用它的停留一起显示新名字
 * - 删除只隐藏，不删行——直接删行的话下一次重算会立刻把同一个地点建回来
 */
class PlacesViewModel(
    private val repository: TrackRepository,
    /** 是否配置了高德 Web 服务 Key。为 false 时「补全名称」不可用。 */
    private val namingAvailable: Boolean = true,
) : ViewModel() {
    /** 与「补全路线」的 canCorrectRoute 对齐：没配 Key 就不给可用的入口。 */
    val canBackfill: Boolean get() = namingAvailable

    private val _loaded = MutableStateFlow(false)

    /**
     * 是否已经收到过第一次地点列表。
     *
     * 没有它，页面只能拿 `places.isEmpty()` 判空态，进页面时会先闪一下
     * 「还没有地点」再显示列表——空态本来就该表达「确实没有数据」。
     */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    val places: StateFlow<List<PlaceSummary>> =
        repository
            .observePlaces()
            .onEach { _loaded.value = true }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    /** 「补全名称」的结果，一次性提示用。 */
    data class NamingOutcome(
        val attempted: Int,
        val named: Int,
        /** 只挑一条最值得说的失败原因；全成功时为 null。 */
        val failure: NamingFailure?,
    )

    private val _naming = MutableStateFlow(false)

    /** 是否正在联网补名字。用于禁用按钮、显示「补全中…」。 */
    val naming: StateFlow<Boolean> = _naming.asStateFlow()

    private val _outcome = MutableStateFlow<NamingOutcome?>(null)
    val outcome: StateFlow<NamingOutcome?> = _outcome.asStateFlow()

    /**
     * 给所有未命名地点补名字。
     *
     * 这是本应用里第二处**主动联网**（第一处是按需纠偏），所以只由用户点按钮触发，
     * 不做后台自动补——离线优先的原则不能被悄悄破坏。
     */
    fun backfillNames() {
        if (_naming.value) return
        viewModelScope.launch {
            _naming.value = true
            // 仓库抛异常是意外的编程/DB 错误，按网络类处理，至少不会假装成功。
            val result =
                runCatching { repository.backfillPlaceNames() }
                    .getOrDefault(
                        NamingResult(0, 0, listOf(NamingFailure.NETWORK)),
                    )
            _naming.value = false
            _outcome.value =
                NamingOutcome(
                    attempted = result.attempted,
                    named = result.named,
                    failure = result.failures.primary(),
                )
        }
    }

    fun consumeOutcome() {
        _outcome.value = null
    }

    fun rename(
        id: Long,
        label: String,
    ) {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch { repository.renamePlace(id, trimmed) }
    }

    fun remove(id: Long) {
        viewModelScope.launch { repository.suppressPlace(id) }
    }

    /**
     * 在地图上手动新增一个地点。
     *
     * 是 suspend 而不是 launch 到 viewModelScope：调用方要**等写库完成再返回**，
     * 否则弹栈会清掉 ViewModel，写入可能被取消——地点就这样静默丢了。
     */
    suspend fun add(
        point: GeoPoint,
        label: String,
    ) {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return
        repository.addPlace(point, trimmed)
    }
}
