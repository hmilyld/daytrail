package com.hmilyld.daytrail.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmilyld.daytrail.data.prefs.NavStyle
import com.hmilyld.daytrail.data.prefs.SamplingTier
import com.hmilyld.daytrail.data.prefs.SettingsStore
import com.hmilyld.daytrail.data.prefs.TabAnimation
import com.hmilyld.daytrail.data.prefs.ThemeAccent
import com.hmilyld.daytrail.data.prefs.ThemeMode
import com.hmilyld.daytrail.data.push.PushStore
import com.hmilyld.daytrail.data.repo.TrackRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 设置页状态。 */
data class SettingsUiState(
    val samplingTier: SamplingTier = SamplingTier.POWER_SAVER,
    val autoSleep: Boolean = true,
    /** 连上 WiFi 时整体暂停采样。 */
    val parkOnWifi: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeAccent: ThemeAccent = ThemeAccent.BLUE,
    val navStyle: NavStyle = NavStyle.GLASS,
    val tabAnimation: TabAnimation = TabAnimation.SLIDE,
    val pointCount: Int = 0,
    /** 配好的推送接收方数量。0 表示还没配置，入口显示「未配置接收方」。 */
    val pushChannelCount: Int = 0,
)

/** 记录相关的四个设置，先聚合再与点数和推送合并，避免 combine 超过 5 元重载。 */
private data class RecordingSettings(
    val tier: SamplingTier,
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
            settingsStore.samplingTier,
            settingsStore.autoSleep,
            settingsStore.parkOnWifi,
            settingsStore.themeMode,
        ) { tier, autoSleep, parkOnWifi, theme ->
            RecordingSettings(tier, autoSleep, parkOnWifi, theme)
        }.combine(pointCount) { settings, points ->
            settings to points
        }.combine(pushStore.config) { (settings, points), push ->
            SettingsUiState(
                samplingTier = settings.tier,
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
        }.combine(settingsStore.tabAnimation) { state, animation ->
            state.copy(tabAnimation = animation)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SettingsUiState(),
        )

    init {
        refreshPointCount()
    }

    fun setSamplingTier(tier: SamplingTier) {
        viewModelScope.launch { settingsStore.setSamplingTier(tier) }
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

    fun setTabAnimation(animation: TabAnimation) {
        viewModelScope.launch { settingsStore.setTabAnimation(animation) }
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
