package com.hmilyld.daytrail.data.prefs

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hmilyld.daytrail.location.SamplingProfiles
import com.hmilyld.daytrail.location.SamplingProfilesState

/**
 * DataStore 的 key 与采样模式快照之间的纯映射。
 *
 * 不依赖 Android `Context`，便于用 `preferencesOf` / `mutablePreferencesOf` 单测覆盖
 * 旧档位迁移、旧键同步与备份快照的读写接线。
 *
 * - 旧键 `sampling_tier`（ordinal）只在新键缺失时用于迁移；写回时同步维护一份旧 ordinal，
 *   当前选自定义模式时写 0。
 * - 新键损坏或缺失时始终回退到 [SamplingProfiles.defaultState] 的规范化结果。
 */
internal object SamplingPrefs {
    val KEY_SAMPLING_TIER = intPreferencesKey("sampling_tier")
    val KEY_SAMPLING_PROFILES = stringPreferencesKey("sampling_profiles")
    val KEY_SAMPLING_SELECTED_ID = stringPreferencesKey("sampling_selected_id")

    fun readState(
        prefs: Preferences,
        reservedNames: Set<String>,
    ): SamplingProfilesState {
        val stored = SamplingProfiles.decode(prefs[KEY_SAMPLING_PROFILES])
        val selectedId =
            prefs[KEY_SAMPLING_SELECTED_ID]
                ?: SamplingProfiles.legacyIdFromOrdinal(prefs[KEY_SAMPLING_TIER] ?: 0)
        return SamplingProfiles.resolveState(
            rawProfiles = stored,
            selectedId = selectedId,
            reservedNames = reservedNames,
        )
    }

    fun writeState(
        prefs: MutablePreferences,
        state: SamplingProfilesState,
    ) {
        prefs[KEY_SAMPLING_PROFILES] = SamplingProfiles.encode(state.profiles)
        prefs[KEY_SAMPLING_SELECTED_ID] = state.selectedId
        // 旧键同步维护一份，降级或旧逻辑读取时仍能看到对应内置档位。
        prefs[KEY_SAMPLING_TIER] = SamplingProfiles.legacyOrdinalOf(state.selectedId)
    }

    data class BackupFields(
        val legacyTierName: String,
        val selectedId: String,
        val profilesJson: String,
    )

    /** 生成写进设置备份的三个采样字段（含给旧版本兜底的 legacyTierName）。 */
    fun backupFields(
        prefs: Preferences,
        reservedNames: Set<String>,
    ): BackupFields {
        val state = readState(prefs, reservedNames)
        return BackupFields(
            legacyTierName = SamplingProfiles.legacyBackupNameOf(state.selectedId),
            selectedId = state.selectedId,
            profilesJson = SamplingProfiles.encode(state.profiles),
        )
    }

    /**
     * 把备份里的采样字段写进 prefs。
     *
     * 新备份带快照：以清洗后的快照为准；旧备份没有快照：保留本机自定义列表，
     * 按 legacyTierName 选中对应内置项。写回时一并同步旧 `sampling_tier` 键。
     */
    fun restoreFromBackup(
        prefs: MutablePreferences,
        selectedId: String?,
        profilesJson: String?,
        legacyTierName: String?,
        reservedNames: Set<String>,
    ) {
        val current = readState(prefs, reservedNames)
        val restored =
            SamplingProfiles.restoreFromBackup(
                selectedId = selectedId,
                profilesJson = profilesJson,
                legacyTierName = legacyTierName,
                currentProfiles = current.profiles,
                reservedNames = reservedNames,
            )
        writeState(prefs, restored)
    }
}
