package com.hmilyld.daytrail.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.data.prefs.NavStyle
import com.hmilyld.daytrail.data.prefs.SettingsStore
import com.hmilyld.daytrail.data.prefs.ThemeAccent
import com.hmilyld.daytrail.data.prefs.ThemeMode
import com.hmilyld.daytrail.data.push.PushStore
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.location.SamplingProfiles
import com.hmilyld.daytrail.location.SamplingProfilesState
import com.hmilyld.daytrail.location.TempoProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 设置页状态。 */
data class SettingsUiState(
    val sampling: SamplingProfilesState = SamplingProfiles.defaultState(),
    val autoSleep: Boolean = true,
    /** 连上 WiFi 时整体暂停采样。 */
    val parkOnWifi: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeAccent: ThemeAccent = ThemeAccent.CAIRN,
    val navStyle: NavStyle = NavStyle.GLASS,
    val navHaptics: Boolean = true,
    val pointCount: Int = 0,
    /** 配好的推送接收方数量。0 表示还没配置，入口显示「未配置接收方」。 */
    val pushChannelCount: Int = 0,
)

/** 记录相关的四个设置，先聚合再与点数和推送合并，避免 combine 超过 5 元重载。 */
private data class RecordingSettings(
    val sampling: SamplingProfilesState,
    val autoSleep: Boolean,
    val parkOnWifi: Boolean,
    val theme: ThemeMode,
)

/**
 * 设置页 ViewModel。
 *
 * 设置项直接写 DataStore，不做本地副本：
 * DataStore 的 Flow 会把新值回传，界面自然刷新。
 */
class SettingsViewModel(
    private val settingsStore: SettingsStore,
    private val repository: TrackRepository,
    private val pushStore: PushStore,
) : ViewModel() {
    private val pointCount = MutableStateFlow(0)

    val uiState: StateFlow<SettingsUiState> =
        combine(
            settingsStore.samplingProfiles,
            settingsStore.autoSleep,
            settingsStore.parkOnWifi,
            settingsStore.themeMode,
        ) { sampling, autoSleep, parkOnWifi, theme ->
            RecordingSettings(sampling, autoSleep, parkOnWifi, theme)
        }.combine(pointCount) { settings, points ->
            settings to points
        }.combine(pushStore.config) { (settings, points), push ->
            SettingsUiState(
                sampling = settings.sampling,
                autoSleep = settings.autoSleep,
                parkOnWifi = settings.parkOnWifi,
                themeMode = settings.theme,
                pointCount = points,
                pushChannelCount = push.channels.count { it.enabled && it.complete },
            )
        }.combine(settingsStore.themeAccent) { state, accent ->
            state.copy(themeAccent = accent)
        }.combine(settingsStore.navStyle) { state, style ->
            state.copy(navStyle = style)
        }.combine(settingsStore.navHaptics) { state, enabled ->
            state.copy(navHaptics = enabled)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SettingsUiState(),
        )

    init {
        refreshPointCount()
    }

    fun selectSamplingProfile(id: String) {
        viewModelScope.launch { settingsStore.selectSamplingProfile(id) }
    }

    fun saveBuiltinSamplingProfile(
        id: String,
        tempo: TempoProfile,
    ) {
        viewModelScope.launch { settingsStore.saveBuiltinSamplingProfile(id, tempo) }
    }

    fun resetBuiltinSamplingProfile(id: String) {
        viewModelScope.launch { settingsStore.resetBuiltinSamplingProfile(id) }
    }

    fun addCustomSamplingProfile(
        id: String,
        rawName: String,
        tempo: TempoProfile,
    ) {
        viewModelScope.launch {
            settingsStore.addCustomSamplingProfile(id, rawName, tempo)
        }
    }

    fun updateCustomSamplingProfile(
        id: String,
        rawName: String,
        tempo: TempoProfile,
    ) {
        viewModelScope.launch {
            settingsStore.updateCustomSamplingProfile(id, rawName, tempo)
        }
    }

    fun deleteCustomSamplingProfile(id: String) {
        viewModelScope.launch { settingsStore.deleteCustomSamplingProfile(id) }
    }

    fun setAutoSleep(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoSleep(enabled) }
    }

    fun setParkOnWifi(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setParkOnWifi(enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    fun setThemeAccent(accent: ThemeAccent) {
        viewModelScope.launch { settingsStore.setThemeAccent(accent) }
    }

    fun setNavStyle(style: NavStyle) {
        viewModelScope.launch { settingsStore.setNavStyle(style) }
    }

    fun setNavHaptics(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setNavHaptics(enabled) }
    }

    /** 清除全部数据。调用方必须先做二次确认。 */
    fun clearAllData() {
        viewModelScope.launch {
            repository.deleteAll()
            refreshPointCount()
        }
    }

    private fun refreshPointCount() {
        viewModelScope.launch {
            pointCount.value = repository.totalPointCount()
        }
    }
}
