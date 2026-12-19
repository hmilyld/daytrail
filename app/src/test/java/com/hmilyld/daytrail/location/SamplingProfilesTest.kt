package com.hmilyld.daytrail.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SamplingProfilesTest {
    private val reserved = setOf("省电优先", "平衡", "高精度")

    private fun customProfile(
        id: String = "custom-1",
        name: String? = "通勤",
        drivingMs: Long = 120_000L,
        movingMs: Long = 180_000L,
        stillMs: Long = 300_000L,
    ) = SamplingProfile(id, name, drivingMs, movingMs, stillMs)

    private val stateWithCustom: SamplingProfilesState =
        SamplingProfiles.addCustom(
            state = SamplingProfiles.defaultState(),
            id = "custom-1",
            rawName = "通勤",
            tempo = TempoProfile(120_000L, 180_000L, 300_000L),
            reservedNames = reserved,
        )!!

    @Test
    fun `defaults are the three builtin profiles with power saver selected`() {
        val state = SamplingProfiles.defaultState()

        assertEquals(
            listOf(
                SamplingProfiles.POWER_SAVER_ID,
                SamplingProfiles.BALANCED_ID,
                SamplingProfiles.HIGH_ACCURACY_ID,
            ),
            state.profiles.map { it.id },
        )
        assertTrue(state.profiles.all { it.name == null })
        assertEquals(SamplingProfiles.POWER_SAVER_ID, state.selectedId)
        assertEquals(
            TempoProfile(60_000L, 120_000L, 600_000L),
            state.selected.tempo,
        )
        assertEquals(
            TempoProfile(60_000L, 60_000L, 300_000L),
            SamplingProfiles.defaultTempoFor(SamplingProfiles.BALANCED_ID),
        )
        assertEquals(
            TempoProfile(30_000L, 30_000L, 120_000L),
            SamplingProfiles.defaultTempoFor(SamplingProfiles.HIGH_ACCURACY_ID),
        )
        assertNull(SamplingProfiles.defaultTempoFor("custom-1"))
    }

    @Test
    fun `interval validation enforces allowed values and ordering`() {
        assertTrue(SamplingProfiles.isValidTempo(30_000L, 30_000L, 30_000L))
        assertTrue(SamplingProfiles.isValidTempo(30_000L, 1_800_000L, 1_800_000L))

        // 29 秒、45 秒、31 分钟都不在可选集合里
        assertFalse(SamplingProfiles.isValidTempo(29_000L, 60_000L, 60_000L))
        assertFalse(SamplingProfiles.isValidTempo(45_000L, 60_000L, 60_000L))
        assertFalse(SamplingProfiles.isValidTempo(60_000L, 60_000L, 1_860_000L))

        // 驾车 ≤ 移动 ≤ 静止
        assertFalse(SamplingProfiles.isValidTempo(120_000L, 60_000L, 60_000L))
        assertFalse(SamplingProfiles.isValidTempo(60_000L, 120_000L, 60_000L))
    }

    @Test
    fun `sanitize fills missing builtins and resets invalid builtin overrides`() {
        val raw =
            listOf(
                customProfile(
                    id = SamplingProfiles.POWER_SAVER_ID,
                    name = null,
                    drivingMs = 120_000L,
                    movingMs = 60_000L,
                    stillMs = 120_000L,
                ),
                customProfile(
                    id = SamplingProfiles.BALANCED_ID,
                    name = "改名",
                    drivingMs = 1_000L,
                    movingMs = 1_000L,
                    stillMs = 1_000L,
                ),
            )

        val profiles = SamplingProfiles.sanitize(raw, reserved)

        assertEquals(3, profiles.size)
        assertEquals(
            SamplingProfiles.defaultTempoFor(SamplingProfiles.POWER_SAVER_ID),
            profiles.first { it.id == SamplingProfiles.POWER_SAVER_ID }.tempo,
        )
        // 内置名固定且非法数值回默认
        val balanced = profiles.first { it.id == SamplingProfiles.BALANCED_ID }
        assertNull(balanced.name)
        assertEquals(
            SamplingProfiles.defaultTempoFor(SamplingProfiles.BALANCED_ID),
            balanced.tempo,
        )
        // 缺失的第三项补默认
        assertEquals(
            SamplingProfiles.defaultTempoFor(SamplingProfiles.HIGH_ACCURACY_ID),
            profiles.first { it.id == SamplingProfiles.HIGH_ACCURACY_ID }.tempo,
        )
    }

    @Test
    fun `sanitize keeps valid customs in order and drops invalid ones`() {
        val raw =
            listOf(
                customProfile(id = "c1", name = "  通勤  "),
                customProfile(id = "c1", name = "重复 id"),
                customProfile(id = SamplingProfiles.POWER_SAVER_ID, name = "撞内置 id"),
                customProfile(
                    id = "c2",
                    name = "平衡",
                    drivingMs = 60_000L,
                    movingMs = 60_000L,
                    stillMs = 60_000L,
                ),
                customProfile(
                    id = "c3",
                    name = null,
                    drivingMs = 60_000L,
                    movingMs = 60_000L,
                    stillMs = 60_000L,
                ),
                customProfile(
                    id = "c4",
                    name = "太长太长太长太长太长太长",
                    drivingMs = 60_000L,
                    movingMs = 60_000L,
                    stillMs = 60_000L,
                ),
                customProfile(
                    id = "c5",
                    name = "换\n行",
                    drivingMs = 60_000L,
                    movingMs = 60_000L,
                    stillMs = 60_000L,
                ),
                customProfile(
                    id = "c6",
                    name = "   ",
                    drivingMs = 60_000L,
                    movingMs = 60_000L,
                    stillMs = 60_000L,
                ),
                customProfile(
                    id = "c7",
                    name = "通勤",
                    drivingMs = 60_000L,
                    movingMs = 60_000L,
                    stillMs = 60_000L,
                ),
                customProfile(
                    id = "c8",
                    name = "乱序",
                    drivingMs = 120_000L,
                    movingMs = 60_000L,
                    stillMs = 60_000L,
                ),
                customProfile(
                    id = "c9",
                    name = "非法值",
                    drivingMs = 45_000L,
                    movingMs = 60_000L,
                    stillMs = 60_000L,
                ),
                customProfile(
                    id = "c10",
                    name = "夜跑",
                    drivingMs = 60_000L,
                    movingMs = 300_000L,
                    stillMs = 900_000L,
                ),
            )

        val profiles = SamplingProfiles.sanitize(raw, reserved)

        assertEquals(
            listOf(
                SamplingProfiles.POWER_SAVER_ID,
                SamplingProfiles.BALANCED_ID,
                SamplingProfiles.HIGH_ACCURACY_ID,
                "c1",
                "c10",
            ),
            profiles.map { it.id },
        )
        assertEquals("通勤", profiles.first { it.id == "c1" }.name)
        assertEquals("夜跑", profiles.first { it.id == "c10" }.name)
    }

    @Test
    fun `resolve state falls back when selected id is missing`() {
        val profiles = samplingState().profiles

        val missing = SamplingProfiles.resolveState(profiles, "no-such-id", reserved)
        assertEquals(SamplingProfiles.POWER_SAVER_ID, missing.selectedId)

        val custom = SamplingProfiles.resolveState(profiles, "custom-1", reserved)
        assertEquals("custom-1", custom.selectedId)
        assertEquals("通勤", custom.selected.name)

        val fromNull = SamplingProfiles.resolveState(null, "custom-1", reserved)
        assertEquals(SamplingProfiles.POWER_SAVER_ID, fromNull.selectedId)
        assertEquals(3, fromNull.profiles.size)
    }

    private fun samplingState(): SamplingProfilesState =
        SamplingProfiles.resolveState(stateWithCustom.profiles, "custom-1", reserved)

    @Test
    fun `encode and decode round trip and corrupt json returns null`() {
        val json = SamplingProfiles.encode(stateWithCustom.profiles)
        val decoded = SamplingProfiles.decode(json)

        assertNotNull(decoded)
        assertEquals(stateWithCustom.profiles, decoded)
        assertNull(SamplingProfiles.decode("not json"))
        assertNull(SamplingProfiles.decode(""))
        assertNull(SamplingProfiles.decode(null))
        assertNull(SamplingProfiles.decode("""{"profiles":[{"id":1}]}"""))
    }

    @Test
    fun `legacy tier mapping covers ordinal names and export fallback`() {
        assertEquals(SamplingProfiles.POWER_SAVER_ID, SamplingProfiles.legacyIdFromOrdinal(null))
        assertEquals(SamplingProfiles.POWER_SAVER_ID, SamplingProfiles.legacyIdFromOrdinal(0))
        assertEquals(SamplingProfiles.BALANCED_ID, SamplingProfiles.legacyIdFromOrdinal(1))
        assertEquals(SamplingProfiles.HIGH_ACCURACY_ID, SamplingProfiles.legacyIdFromOrdinal(2))
        assertEquals(SamplingProfiles.POWER_SAVER_ID, SamplingProfiles.legacyIdFromOrdinal(9))

        assertEquals(0, SamplingProfiles.legacyOrdinalOf(SamplingProfiles.POWER_SAVER_ID))
        assertEquals(1, SamplingProfiles.legacyOrdinalOf(SamplingProfiles.BALANCED_ID))
        assertEquals(2, SamplingProfiles.legacyOrdinalOf(SamplingProfiles.HIGH_ACCURACY_ID))
        assertEquals(0, SamplingProfiles.legacyOrdinalOf("custom-1"))

        assertEquals(
            "POWER_SAVER",
            SamplingProfiles.legacyBackupNameOf(SamplingProfiles.POWER_SAVER_ID),
        )
        assertEquals("BALANCED", SamplingProfiles.legacyBackupNameOf(SamplingProfiles.BALANCED_ID))
        assertEquals(
            "HIGH_ACCURACY",
            SamplingProfiles.legacyBackupNameOf(SamplingProfiles.HIGH_ACCURACY_ID),
        )
        assertEquals("POWER_SAVER", SamplingProfiles.legacyBackupNameOf("custom-1"))
    }

    @Test
    fun `custom name validation rejects blank multiline too long and duplicates`() {
        val profiles = stateWithCustom.profiles

        assertEquals(
            ProfileNameError.BLANK,
            SamplingProfiles.validateCustomName("   ", profiles, reserved),
        )
        assertEquals(
            ProfileNameError.MULTILINE,
            SamplingProfiles.validateCustomName("通\n勤", profiles, reserved),
        )
        assertEquals(
            ProfileNameError.TOO_LONG,
            SamplingProfiles.validateCustomName("一二三四五六七八九十十", profiles, reserved),
        )
        assertNull(SamplingProfiles.validateCustomName("一二三四五六七八九十", profiles, reserved))
        assertEquals(
            ProfileNameError.DUPLICATE,
            SamplingProfiles.validateCustomName(" 通勤 ", profiles, reserved),
        )
        assertEquals(
            ProfileNameError.DUPLICATE,
            SamplingProfiles.validateCustomName("高精度", profiles, reserved),
        )
        // 编辑自己时可以保持原名
        assertNull(
            SamplingProfiles.validateCustomName(
                "通勤",
                profiles,
                reserved,
                editingId = "custom-1",
            ),
        )
    }

    @Test
    fun `select only changes when target exists and differs`() {
        val state = SamplingProfiles.defaultState()

        assertEquals(
            SamplingProfiles.BALANCED_ID,
            SamplingProfiles.select(state, SamplingProfiles.BALANCED_ID)?.selectedId,
        )
        assertNull(SamplingProfiles.select(state, SamplingProfiles.POWER_SAVER_ID))
        assertNull(SamplingProfiles.select(state, "missing"))
    }

    @Test
    fun `builtin update and reset only accept valid tempos for builtins`() {
        val state = SamplingProfiles.defaultState()
        val updated =
            SamplingProfiles.updateBuiltin(
                state,
                SamplingProfiles.BALANCED_ID,
                TempoProfile(120_000L, 120_000L, 600_000L),
            )!!
        val balanced = updated.profiles.first { it.id == SamplingProfiles.BALANCED_ID }

        assertEquals(TempoProfile(120_000L, 120_000L, 600_000L), balanced.tempo)
        assertTrue(SamplingProfiles.isModifiedBuiltin(balanced))
        assertFalse(
            SamplingProfiles.isModifiedBuiltin(
                updated.profiles.first { it.id == SamplingProfiles.POWER_SAVER_ID },
            ),
        )

        assertNull(
            SamplingProfiles.updateBuiltin(
                state,
                SamplingProfiles.BALANCED_ID,
                TempoProfile(120_000L, 60_000L, 60_000L),
            ),
        )
        assertNull(
            SamplingProfiles.updateBuiltin(
                state,
                "custom-1",
                TempoProfile(60_000L, 60_000L, 60_000L),
            ),
        )

        val reset = SamplingProfiles.resetBuiltin(updated, SamplingProfiles.BALANCED_ID)!!
        assertEquals(
            SamplingProfiles.defaultTempoFor(SamplingProfiles.BALANCED_ID),
            reset.profiles.first { it.id == SamplingProfiles.BALANCED_ID }.tempo,
        )
        assertNull(SamplingProfiles.resetBuiltin(updated, "custom-1"))
    }

    @Test
    fun `add and update custom validate id name and tempo`() {
        val state = SamplingProfiles.defaultState()
        val tempo = TempoProfile(120_000L, 180_000L, 300_000L)

        assertNull(
            SamplingProfiles.addCustom(state, "", "通勤", tempo, reserved),
        )
        assertNull(
            SamplingProfiles.addCustom(
                state,
                SamplingProfiles.POWER_SAVER_ID,
                "通勤",
                tempo,
                reserved,
            ),
        )
        assertNull(
            SamplingProfiles.addCustom(state, "c1", "平衡", tempo, reserved),
        )
        assertNull(
            SamplingProfiles.addCustom(
                state,
                "c1",
                "通勤",
                TempoProfile(180_000L, 120_000L, 300_000L),
                reserved,
            ),
        )

        val added =
            SamplingProfiles.addCustom(state, "c1", " 通勤 ", tempo, reserved)!!
        assertEquals("通勤", added.profiles.last().name)
        assertNull(SamplingProfiles.addCustom(added, "c1", "另一个", tempo, reserved))

        val renamed =
            SamplingProfiles.updateCustom(
                added,
                "c1",
                "夜跑",
                TempoProfile(60_000L, 300_000L, 900_000L),
                reserved,
            )!!
        assertEquals("夜跑", renamed.profiles.last().name)
        assertEquals(
            TempoProfile(60_000L, 300_000L, 900_000L),
            renamed.profiles.last().tempo,
        )
        // 保留原 ID，且顺序不变
        assertEquals(added.profiles.map { it.id }, renamed.profiles.map { it.id })

        assertNull(
            SamplingProfiles.updateCustom(added, "c1", "平衡", tempo, reserved),
        )
        assertNull(
            SamplingProfiles.updateCustom(
                added,
                SamplingProfiles.BALANCED_ID,
                "夜跑",
                tempo,
                reserved,
            ),
        )
        assertNull(
            SamplingProfiles.updateCustom(added, "missing", "夜跑", tempo, reserved),
        )
    }

    @Test
    fun `deleting the selected custom falls back to power saver`() {
        val custom = samplingState()
        val balanced = SamplingProfiles.select(custom, SamplingProfiles.BALANCED_ID)!!

        val deletedOther = SamplingProfiles.deleteCustom(balanced, "custom-1")!!
        assertEquals(3, deletedOther.profiles.size)
        assertEquals(SamplingProfiles.BALANCED_ID, deletedOther.selectedId)

        val deletedSelected = SamplingProfiles.deleteCustom(custom, "custom-1")!!
        assertEquals(3, deletedSelected.profiles.size)
        assertEquals(SamplingProfiles.POWER_SAVER_ID, deletedSelected.selectedId)

        assertNull(SamplingProfiles.deleteCustom(custom, SamplingProfiles.BALANCED_ID))
        assertNull(SamplingProfiles.deleteCustom(custom, "missing"))
    }

    @Test
    fun `restore from new backup uses sanitized snapshot and selected id`() {
        val snapshot =
            SamplingProfiles.encode(
                listOf(
                    customProfile(
                        id = SamplingProfiles.POWER_SAVER_ID,
                        name = null,
                        drivingMs = 120_000L,
                        movingMs = 120_000L,
                        stillMs = 120_000L,
                    ),
                    customProfile(
                        id = "c1",
                        name = " 通勤 ",
                        drivingMs = 60_000L,
                        movingMs = 120_000L,
                        stillMs = 300_000L,
                    ),
                    customProfile(
                        id = "bad",
                        name = "平衡",
                        drivingMs = 60_000L,
                        movingMs = 60_000L,
                        stillMs = 60_000L,
                    ),
                ),
            )

        val restored =
            SamplingProfiles.restoreFromBackup(
                selectedId = "c1",
                profilesJson = snapshot,
                legacyTierName = "POWER_SAVER",
                currentProfiles = SamplingProfiles.defaultProfiles(),
                reservedNames = reserved,
            )

        assertEquals("c1", restored.selectedId)
        assertEquals(
            listOf(
                SamplingProfiles.POWER_SAVER_ID,
                SamplingProfiles.BALANCED_ID,
                SamplingProfiles.HIGH_ACCURACY_ID,
                "c1",
            ),
            restored.profiles.map { it.id },
        )
        assertEquals(
            TempoProfile(120_000L, 120_000L, 120_000L),
            restored.profiles.first { it.id == SamplingProfiles.POWER_SAVER_ID }.tempo,
        )
    }

    @Test
    fun `restore from corrupt snapshot falls back to defaults without throwing`() {
        val restored =
            SamplingProfiles.restoreFromBackup(
                selectedId = "custom-1",
                profilesJson = "{ broken",
                legacyTierName = "BALANCED",
                currentProfiles = stateWithCustom.profiles,
                reservedNames = reserved,
            )

        assertEquals(SamplingProfiles.DEFAULT_ID, restored.selectedId)
        assertEquals(SamplingProfiles.defaultProfiles(), restored.profiles)
    }

    @Test
    fun `restore from old backup keeps local customs and selects legacy builtin`() {
        val current = stateWithCustom.profiles

        val restored =
            SamplingProfiles.restoreFromBackup(
                selectedId = null,
                profilesJson = null,
                legacyTierName = "BALANCED",
                currentProfiles = current,
                reservedNames = reserved,
            )

        assertEquals(SamplingProfiles.BALANCED_ID, restored.selectedId)
        assertEquals(current.map { it.id }, restored.profiles.map { it.id })
        assertEquals("通勤", restored.profiles.last().name)

        val unknown =
            SamplingProfiles.restoreFromBackup(
                selectedId = null,
                profilesJson = null,
                legacyTierName = "FUTURE_TIER",
                currentProfiles = current,
                reservedNames = reserved,
            )
        assertEquals(SamplingProfiles.DEFAULT_ID, unknown.selectedId)
    }
}
