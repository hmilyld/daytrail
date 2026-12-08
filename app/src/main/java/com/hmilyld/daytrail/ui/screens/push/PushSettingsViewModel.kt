package com.hmilyld.daytrail.ui.screens.push

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.data.db.dao.PlaceSummary
import com.hmilyld.daytrail.data.db.entity.PlaceRole
import com.hmilyld.daytrail.data.push.PushChannel
import com.hmilyld.daytrail.data.push.PushConfig
import com.hmilyld.daytrail.data.push.PushCoordinator
import com.hmilyld.daytrail.data.push.PushOutcome
import com.hmilyld.daytrail.data.push.PushStore
import com.hmilyld.daytrail.data.push.PushTemplate
import com.hmilyld.daytrail.data.repo.TrackRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 保存 / 测试的结果提示。文案由界面拼：ViewModel 里不出现界面中文。 */
sealed interface PushTestResult {
    data object Sent : PushTestResult

    data class Failed(
        val reason: String,
    ) : PushTestResult
}

data class PushSettingsUiState(
    val config: PushConfig = PushConfig(),
    /** 全部地点（含被删除的），用来判断「家」是否还在。 */
    val places: List<PlaceSummary> = emptyList(),
    /** 标成「家」的那个地点。读的是地点表上的角色，不是推送配置。 */
    val home: PlaceSummary? = null,
    /** 高德 Web 服务 Key 是否配置：没配就不提示「去命名地点能自动取名」。 */
    val namingAvailable: Boolean = false,
) {
    /** 可选作「家」的地点。隐藏（删除）过的不算。 */
    val selectablePlaces: List<PlaceSummary>
        get() = places.filterNot { it.place.suppressed }
}

/**
 * 推送设置页的状态与动作。
 *
 * 配置在 DataStore、地点在 Room，两条流直接 combine 成界面状态——
 * 地点改名或删除后，「家」的显示会立刻跟着变，不需要手动刷新。
 */
class PushSettingsViewModel(
    private val store: PushStore,
    private val repository: TrackRepository,
    private val coordinator: PushCoordinator,
    private val defaults: List<PushTemplate>,
    namingAvailable: Boolean,
) : ViewModel() {
    init {
        // 首次进入时播一次内置文案。用 seeded 标志而不是「列表为空」：
        // 用户删光模板之后不该自己再长回来。
        viewModelScope.launch {
            val config = store.current()
            if (!config.seeded) {
                store.update { it.copy(templates = defaults, seeded = true) }
            }
        }
    }

    val uiState: StateFlow<PushSettingsUiState> =
        combine(
            store.config,
            repository.observePlaces(),
            repository.observePlaceByRole(PlaceRole.HOME),
        ) { config, places, home ->
            PushSettingsUiState(config, places, home, namingAvailable)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = PushSettingsUiState(namingAvailable = namingAvailable),
        )

    private val _testResult = MutableSharedFlow<PushTestResult>(extraBufferCapacity = 4)
    val testResult: SharedFlow<PushTestResult> = _testResult.asSharedFlow()

    fun acknowledgeConsent() {
        viewModelScope.launch { store.update { it.copy(consentAcknowledged = true) } }
    }

    fun saveChannel(channel: PushChannel) {
        viewModelScope.launch {
            store.update { config -> config.copy(channels = config.channels.upsert(channel)) }
        }
    }

    fun setChannelEnabled(
        id: String,
        enabled: Boolean,
    ) {
        viewModelScope.launch {
            store.update { config ->
                config.copy(
                    channels =
                        config.channels.map { channel ->
                            if (channel.id == id) channel.copy(enabled = enabled) else channel
                        },
                )
            }
        }
    }

    fun deleteChannel(id: String) {
        viewModelScope.launch {
            store.update { config ->
                config.copy(channels = config.channels.filterNot { it.id == id })
            }
        }
    }

    /** 把某个地点标成「家」。传 null 表示取消标记（改的是地点表上的角色）。 */
    fun setHome(placeId: Long?) {
        viewModelScope.launch {
            val current =
                uiState.value.home
                    ?.place
                    ?.id
            when {
                placeId != null -> repository.setPlaceRole(placeId, PlaceRole.HOME)
                current != null -> repository.setPlaceRole(current, PlaceRole.NONE)
            }
        }
    }

    fun setConfirmBeforeSend(enabled: Boolean) {
        viewModelScope.launch { store.update { it.copy(confirmBeforeSend = enabled) } }
    }

    fun saveTemplate(template: PushTemplate) {
        viewModelScope.launch {
            store.update { config -> config.copy(templates = config.templates.upsert(template)) }
        }
    }

    fun deleteTemplate(id: String) {
        viewModelScope.launch {
            store.update { config ->
                config.copy(templates = config.templates.filterNot { it.id == id })
            }
        }
    }

    /** 把内置的三条加回来。已经存在的按 `builtinId` 判重，不会重复。 */
    fun restoreDefaultTemplates() {
        viewModelScope.launch {
            store.update { config ->
                val missing =
                    defaults.filter { preset ->
                        config.templates.none { it.id == preset.id }
                    }
                config.copy(templates = config.templates + missing)
            }
        }
    }

    fun clearRecent() {
        viewModelScope.launch { store.update { it.copy(recent = emptyList()) } }
    }

    fun testChannel(channel: PushChannel) {
        viewModelScope.launch {
            val outcome = coordinator.test(channel)
            _testResult.emit(
                if (outcome is PushOutcome.Sent) {
                    PushTestResult.Sent
                } else {
                    PushTestResult.Failed(coordinator.describeFailure(outcome))
                },
            )
        }
    }

    private fun List<PushChannel>.upsert(channel: PushChannel): List<PushChannel> =
        if (any { it.id == channel.id }) {
            map { existing -> if (existing.id == channel.id) channel else existing }
        } else {
            this + channel
        }

    private fun List<PushTemplate>.upsert(template: PushTemplate): List<PushTemplate> =
        if (any { it.id == template.id }) {
            map { existing -> if (existing.id == template.id) template else existing }
        } else {
            this + template
        }
}
