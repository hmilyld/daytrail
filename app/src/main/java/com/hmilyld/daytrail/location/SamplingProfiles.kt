package com.hmilyld.daytrail.location

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 一个采样模式：用户看见的模式名（内置项为 null，显示名走 `strings.xml`）加三个间隔。
 *
 * 内置项与自定义项共用这一种结构，靠 [id] 区分；内置 id 固定，自定义 id 为随机值。
 * 持久化与备份都只写 id，不写本地化名字。
 */
@Serializable
data class SamplingProfile(
    val id: String,
    val name: String? = null,
    val drivingMs: Long,
    val movingMs: Long,
    val stillMs: Long,
) {
    val tempo: TempoProfile
        get() = TempoProfile(drivingMs, movingMs, stillMs)
}

/** 全部采样模式与当前选中项。始终包含三个内置项。 */
data class SamplingProfilesState(
    val profiles: List<SamplingProfile>,
    val selectedId: String,
) {
    val selected: SamplingProfile
        get() =
            profiles.firstOrNull { it.id == selectedId }
                ?: profiles.first { it.id == SamplingProfiles.POWER_SAVER_ID }
}

enum class ProfileNameError {
    BLANK,
    MULTILINE,
    TOO_LONG,
    DUPLICATE,
}

@Serializable
private data class SamplingProfilesSnapshot(
    val profiles: List<SamplingProfile> = emptyList(),
)

/**
 * 采样模式的默认值、校验、JSON 编解码与纯逻辑操作。
 *
 * 这是采样默认值的**唯一真值来源**：`SettingsStore`、`RecordingService`、界面都从这里取，
 * 不要在别处再抄一份数值或枚举。
 *
 * 硬约束：
 * - 只开放驾车 / 移动 / 静止三个间隔；休眠间隔固定 1 小时。
 * - 可选值只有 [ALLOWED_INTERVALS_MS]，且 `驾车 ≤ 移动 ≤ 静止 ≤ 30 分钟`，全程小于休眠的 1 小时，
 *   否则自动休眠、WiFi 守候窗口和显著运动唤醒的「更快一档」就会失效或反转。
 * - 三个内置项永远存在、名字固定、只允许改间隔与恢复默认。
 * - 自定义名称必填、单行、最多 [MAX_NAME_LENGTH] 字，不与内置名或其他自定义名重复。
 * - 快照 JSON 解码失败不抛异常；脏数据由 [sanitize] 逐项清洗。
 */
object SamplingProfiles {
    const val POWER_SAVER_ID = "power_saver"
    const val BALANCED_ID = "balanced"
    const val HIGH_ACCURACY_ID = "high_accuracy"
    const val DEFAULT_ID = POWER_SAVER_ID
    const val MAX_NAME_LENGTH = 10

    const val MIN_INTERVAL_MS = 30_000L
    const val MAX_INTERVAL_MS = 30 * 60_000L

    /** 30 秒、1 / 2 / 3 / 5 / 10 / 15 / 30 分钟。 */
    val ALLOWED_INTERVALS_MS: List<Long> =
        listOf(
            30_000L,
            60_000L,
            120_000L,
            180_000L,
            300_000L,
            600_000L,
            900_000L,
            1_800_000L,
        )

    private val ALLOWED_SET = ALLOWED_INTERVALS_MS.toSet()

    private val BUILTIN_ORDER = listOf(POWER_SAVER_ID, BALANCED_ID, HIGH_ACCURACY_ID)

    /** 内置默认值：省电优先是产品默认。 */
    private val BUILTIN_DEFAULTS: Map<String, TempoProfile> =
        linkedMapOf(
            POWER_SAVER_ID to
                TempoProfile(drivingMs = 60_000L, movingMs = 120_000L, stillMs = 600_000L),
            BALANCED_ID to
                TempoProfile(
                    drivingMs = 60_000L,
                    movingMs = 60_000L,
                    stillMs = 300_000L,
                ),
            HIGH_ACCURACY_ID to
                TempoProfile(drivingMs = 30_000L, movingMs = 30_000L, stillMs = 120_000L),
        )

    /** 旧备份里的 `samplingTier` 枚举名与内置 id 的对应；顺序同时是旧 ordinal 0/1/2。 */
    private val LEGACY_TIER_NAMES =
        listOf(
            POWER_SAVER_ID to "POWER_SAVER",
            BALANCED_ID to "BALANCED",
            HIGH_ACCURACY_ID to "HIGH_ACCURACY",
        )

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    fun isBuiltin(id: String): Boolean = id in BUILTIN_ORDER

    fun defaultProfiles(): List<SamplingProfile> =
        BUILTIN_ORDER.map { id ->
            val tempo = BUILTIN_DEFAULTS.getValue(id)
            SamplingProfile(
                id = id,
                name = null,
                drivingMs = tempo.drivingMs,
                movingMs = tempo.movingMs,
                stillMs = tempo.stillMs,
            )
        }

    fun defaultState(): SamplingProfilesState =
        SamplingProfilesState(profiles = defaultProfiles(), selectedId = DEFAULT_ID)

    fun defaultTempo(): TempoProfile = BUILTIN_DEFAULTS.getValue(POWER_SAVER_ID)

    fun defaultTempoFor(id: String): TempoProfile? = BUILTIN_DEFAULTS[id]

    fun isValidTempo(
        drivingMs: Long,
        movingMs: Long,
        stillMs: Long,
    ): Boolean =
        drivingMs in ALLOWED_SET &&
            movingMs in ALLOWED_SET &&
            stillMs in ALLOWED_SET &&
            drivingMs <= movingMs &&
            movingMs <= stillMs

    fun legacyIdFromOrdinal(ordinal: Int?): String =
        BUILTIN_ORDER.getOrElse(ordinal ?: 0) { DEFAULT_ID }

    fun legacyOrdinalOf(id: String): Int = BUILTIN_ORDER.indexOf(id).takeIf { it >= 0 } ?: 0

    fun legacyIdFromBackupName(name: String?): String =
        LEGACY_TIER_NAMES.firstOrNull { it.second == name }?.first ?: DEFAULT_ID

    /**
     * 导出备份时仍然写旧版的 `samplingTier` 字段，供旧版本读取。
     *
     * 当前选中的是自定义模式时写省电档：旧版本不认识自定义 id，让它落到默认档，
     * 而不是把未知字符串写进一个期望枚举名的字段。
     */
    fun legacyBackupNameOf(id: String?): String =
        LEGACY_TIER_NAMES.firstOrNull { it.first == id }?.second
            ?: LEGACY_TIER_NAMES.first().second

    fun normalizeName(raw: String): String = raw.trim()

    /**
     * 校验自定义名称。
     *
     * 内置名称由界面 / [SettingsStore] 从字符串资源解析后通过 [reservedNames] 传入，
     * 纯逻辑层不依赖 Android 资源。编辑已有自定义项时传 [editingId]，避免和自己重名。
     */
    fun validateCustomName(
        raw: String,
        profiles: List<SamplingProfile>,
        reservedNames: Set<String>,
        editingId: String? = null,
    ): ProfileNameError? {
        if (raw.contains('\n') || raw.contains('\r')) return ProfileNameError.MULTILINE
        val trimmed = normalizeName(raw)
        if (trimmed.isEmpty()) return ProfileNameError.BLANK
        if (trimmed.length > MAX_NAME_LENGTH) return ProfileNameError.TOO_LONG
        val reserved = reservedNames.map(::normalizeName).filter { it.isNotEmpty() }.toSet()
        val duplicate =
            trimmed in reserved ||
                profiles.any { profile ->
                    profile.id != editingId &&
                        !isBuiltin(profile.id) &&
                        profile.name?.let(::normalizeName) == trimmed
                }
        return if (duplicate) ProfileNameError.DUPLICATE else null
    }

    fun isModifiedBuiltin(profile: SamplingProfile): Boolean {
        if (!isBuiltin(profile.id)) return false
        return profile.tempo != BUILTIN_DEFAULTS[profile.id]
    }

    /**
     * 清洗一组模式：三个内置项必定按固定顺序输出（缺失或数值非法就用默认），
     * 自定义项逐条校验、保留合法项与原始顺序；非法项静默丢弃。
     */
    fun sanitize(
        rawProfiles: List<SamplingProfile>?,
        reservedNames: Set<String> = emptySet(),
    ): List<SamplingProfile> {
        val raw = rawProfiles.orEmpty()
        val builtins =
            BUILTIN_ORDER.map { id ->
                val tempo =
                    raw
                        .firstOrNull { it.id == id }
                        ?.tempo
                        ?.takeIf { isValidTempo(it.drivingMs, it.movingMs, it.stillMs) }
                        ?: BUILTIN_DEFAULTS.getValue(id)
                SamplingProfile(
                    id = id,
                    name = null,
                    drivingMs = tempo.drivingMs,
                    movingMs = tempo.movingMs,
                    stillMs = tempo.stillMs,
                )
            }
        val reserved =
            reservedNames.map(::normalizeName).filter { it.isNotEmpty() }.toSet()
        val seenIds = BUILTIN_ORDER.toMutableSet()
        val seenNames = reserved.toMutableSet()
        val customs = mutableListOf<SamplingProfile>()
        for (item in raw) {
            if (item.id.isBlank() || item.id in seenIds) continue
            val name = item.name ?: continue
            if (name.contains('\n') || name.contains('\r')) continue
            val trimmed = normalizeName(name)
            if (trimmed.isEmpty() || trimmed.length > MAX_NAME_LENGTH) continue
            if (trimmed in seenNames) continue
            if (!isValidTempo(item.drivingMs, item.movingMs, item.stillMs)) continue
            seenIds += item.id
            seenNames += trimmed
            customs += item.copy(name = trimmed)
        }
        return builtins + customs
    }

    fun resolveState(
        rawProfiles: List<SamplingProfile>?,
        selectedId: String?,
        reservedNames: Set<String> = emptySet(),
    ): SamplingProfilesState {
        val profiles = sanitize(rawProfiles, reservedNames)
        val selected =
            selectedId?.takeIf { id -> profiles.any { it.id == id } } ?: DEFAULT_ID
        return SamplingProfilesState(profiles = profiles, selectedId = selected)
    }

    fun encode(profiles: List<SamplingProfile>): String =
        json.encodeToString(
            SamplingProfilesSnapshot.serializer(),
            SamplingProfilesSnapshot(profiles = profiles),
        )

    /** 解码失败或字段形状不对返回 null，由调用方回退默认值。 */
    fun decode(jsonText: String?): List<SamplingProfile>? {
        if (jsonText.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString(SamplingProfilesSnapshot.serializer(), jsonText).profiles
        }.getOrNull()
    }

    /**
     * 从备份恢复模式。
     *
     * - 新备份带 `profilesJson`：以快照为准（解码失败回退默认三档），选中项不存在则回落省电优先。
     * - 旧备份没有快照：保留本机现有自定义模式，只按旧 `samplingTier` 名字选中对应内置项。
     */
    fun restoreFromBackup(
        selectedId: String?,
        profilesJson: String?,
        legacyTierName: String?,
        currentProfiles: List<SamplingProfile>,
        reservedNames: Set<String>,
    ): SamplingProfilesState {
        if (profilesJson == null) {
            return resolveState(
                rawProfiles = currentProfiles,
                selectedId = legacyIdFromBackupName(legacyTierName),
                reservedNames = reservedNames,
            )
        }
        return resolveState(
            rawProfiles = decode(profilesJson),
            selectedId = selectedId,
            reservedNames = reservedNames,
        )
    }

    /** 选中一个存在的模式；不存在或已经选中时返回 null（无需写库）。 */
    fun select(
        state: SamplingProfilesState,
        id: String,
    ): SamplingProfilesState? {
        if (state.profiles.none { it.id == id }) return null
        if (state.selectedId == id) return null
        return state.copy(selectedId = id)
    }

    fun updateBuiltin(
        state: SamplingProfilesState,
        id: String,
        tempo: TempoProfile,
    ): SamplingProfilesState? {
        if (!isBuiltin(id)) return null
        if (!isValidTempo(tempo.drivingMs, tempo.movingMs, tempo.stillMs)) return null
        if (state.profiles.none { it.id == id }) return null
        val next =
            state.profiles.map { profile ->
                if (profile.id == id) {
                    SamplingProfile(
                        id = id,
                        name = null,
                        drivingMs = tempo.drivingMs,
                        movingMs = tempo.movingMs,
                        stillMs = tempo.stillMs,
                    )
                } else {
                    profile
                }
            }
        return state.copy(profiles = next)
    }

    fun resetBuiltin(
        state: SamplingProfilesState,
        id: String,
    ): SamplingProfilesState? {
        val defaults = BUILTIN_DEFAULTS[id] ?: return null
        return updateBuiltin(state, id, defaults)
    }

    fun addCustom(
        state: SamplingProfilesState,
        id: String,
        rawName: String,
        tempo: TempoProfile,
        reservedNames: Set<String>,
    ): SamplingProfilesState? {
        if (id.isBlank() || isBuiltin(id)) return null
        if (state.profiles.any { it.id == id }) return null
        if (!isValidTempo(tempo.drivingMs, tempo.movingMs, tempo.stillMs)) return null
        if (validateCustomName(rawName, state.profiles, reservedNames) != null) return null
        val profile =
            SamplingProfile(
                id = id,
                name = normalizeName(rawName),
                drivingMs = tempo.drivingMs,
                movingMs = tempo.movingMs,
                stillMs = tempo.stillMs,
            )
        return state.copy(profiles = state.profiles + profile)
    }

    fun updateCustom(
        state: SamplingProfilesState,
        id: String,
        rawName: String,
        tempo: TempoProfile,
        reservedNames: Set<String>,
    ): SamplingProfilesState? {
        if (isBuiltin(id)) return null
        val existing = state.profiles.firstOrNull { it.id == id } ?: return null
        if (!isValidTempo(tempo.drivingMs, tempo.movingMs, tempo.stillMs)) return null
        if (validateCustomName(rawName, state.profiles, reservedNames, editingId = id) != null) {
            return null
        }
        val updated =
            existing.copy(
                name = normalizeName(rawName),
                drivingMs = tempo.drivingMs,
                movingMs = tempo.movingMs,
                stillMs = tempo.stillMs,
            )
        return state.copy(
            profiles = state.profiles.map { if (it.id == id) updated else it },
        )
    }

    /** 删除自定义模式；删的是当前选中项时同一次状态变换里回落省电优先。 */
    fun deleteCustom(
        state: SamplingProfilesState,
        id: String,
    ): SamplingProfilesState? {
        if (isBuiltin(id)) return null
        if (state.profiles.none { it.id == id }) return null
        val remaining = state.profiles.filterNot { it.id == id }
        val selected = if (state.selectedId == id) DEFAULT_ID else state.selectedId
        return SamplingProfilesState(profiles = remaining, selectedId = selected)
    }
}
