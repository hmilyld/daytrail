package com.hmilyld.daytrail.data.prefs

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.preferencesOf
import com.hmilyld.daytrail.location.SamplingProfile
import com.hmilyld.daytrail.location.SamplingProfiles
import com.hmilyld.daytrail.location.TempoProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class SamplingPrefsTest {
    private val reserved = setOf("省电优先", "平衡", "高精度")

    private val customState =
        SamplingProfiles
            .addCustom(
                state = SamplingProfiles.defaultState(),
                id = "custom-1",
                rawName = "通勤",
                tempo = TempoProfile(120_000L, 180_000L, 300_000L),
                reservedNames = reserved,
            )!!
            .copy(selectedId = "custom-1")

    @Test
    fun `legacy tier ordinal selects builtin when new keys are absent`() {
        val empty = SamplingPrefs.readState(preferencesOf(), reserved)
        assertEquals(SamplingProfiles.POWER_SAVER_ID, empty.selectedId)
        assertEquals(SamplingProfiles.defaultProfiles(), empty.profiles)

        val cases =
            listOf(
                0 to SamplingProfiles.POWER_SAVER_ID,
                1 to SamplingProfiles.BALANCED_ID,
                2 to SamplingProfiles.HIGH_ACCURACY_ID,
                9 to SamplingProfiles.POWER_SAVER_ID,
                -1 to SamplingProfiles.POWER_SAVER_ID,
            )
        for ((ordinal, expectedId) in cases) {
            val prefs = preferencesOf(SamplingPrefs.KEY_SAMPLING_TIER to ordinal)
            val state = SamplingPrefs.readState(prefs, reserved)

            assertEquals("ordinal $ordinal", expectedId, state.selectedId)
            assertEquals(SamplingProfiles.defaultProfiles(), state.profiles)
        }
    }

    @Test
    fun `new keys override legacy tier and corrupt snapshot falls back to defaults`() {
        val overlapping =
            mutablePreferencesOf(
                SamplingPrefs.KEY_SAMPLING_TIER to 1,
                SamplingPrefs.KEY_SAMPLING_SELECTED_ID to SamplingProfiles.HIGH_ACCURACY_ID,
            )
        assertEquals(
            SamplingProfiles.HIGH_ACCURACY_ID,
            SamplingPrefs.readState(overlapping, reserved).selectedId,
        )

        val corrupt =
            mutablePreferencesOf(
                SamplingPrefs.KEY_SAMPLING_PROFILES to "{broken",
                SamplingPrefs.KEY_SAMPLING_SELECTED_ID to "custom-1",
            )
        val state = SamplingPrefs.readState(corrupt, reserved)
        assertEquals(SamplingProfiles.POWER_SAVER_ID, state.selectedId)
        assertEquals(SamplingProfiles.defaultProfiles(), state.profiles)
    }

    @Test
    fun `write state stores profiles selected id and legacy ordinal`() {
        val prefs = mutablePreferencesOf()
        SamplingPrefs.writeState(prefs, customState)

        assertEquals("custom-1", prefs[SamplingPrefs.KEY_SAMPLING_SELECTED_ID])
        assertEquals(0, prefs[SamplingPrefs.KEY_SAMPLING_TIER] ?: -1)
        assertEquals(
            customState.profiles,
            SamplingProfiles.decode(prefs[SamplingPrefs.KEY_SAMPLING_PROFILES]),
        )
        assertEquals(customState, SamplingPrefs.readState(prefs, reserved))

        val balanced = mutablePreferencesOf()
        SamplingPrefs.writeState(
            balanced,
            SamplingProfiles.defaultState().copy(selectedId = SamplingProfiles.BALANCED_ID),
        )
        assertEquals(1, balanced[SamplingPrefs.KEY_SAMPLING_TIER] ?: -1)
        assertEquals(
            SamplingProfiles.BALANCED_ID,
            SamplingPrefs.readState(balanced, reserved).selectedId,
        )
    }

    @Test
    fun `backup fields derive legacy name and snapshot from old and custom states`() {
        val legacyPrefs = preferencesOf(SamplingPrefs.KEY_SAMPLING_TIER to 2)
        val legacyFields = SamplingPrefs.backupFields(legacyPrefs, reserved)
        assertEquals("HIGH_ACCURACY", legacyFields.legacyTierName)
        assertEquals(SamplingProfiles.HIGH_ACCURACY_ID, legacyFields.selectedId)
        assertEquals(
            SamplingProfiles.defaultProfiles(),
            SamplingProfiles.decode(legacyFields.profilesJson),
        )

        val customPrefs = mutablePreferencesOf()
        SamplingPrefs.writeState(customPrefs, customState)
        val customFields = SamplingPrefs.backupFields(customPrefs, reserved)
        assertEquals("POWER_SAVER", customFields.legacyTierName)
        assertEquals("custom-1", customFields.selectedId)
        assertEquals(
            customState.profiles,
            SamplingProfiles.decode(customFields.profilesJson),
        )
    }

    @Test
    fun `restoring an old backup keeps local custom modes and selects legacy builtin`() {
        val prefs = mutablePreferencesOf()
        SamplingPrefs.writeState(prefs, customState)

        SamplingPrefs.restoreFromBackup(
            prefs = prefs,
            selectedId = null,
            profilesJson = null,
            legacyTierName = "BALANCED",
            reservedNames = reserved,
        )

        val state = SamplingPrefs.readState(prefs, reserved)
        assertEquals(SamplingProfiles.BALANCED_ID, state.selectedId)
        assertEquals(customState.profiles, state.profiles)
        assertEquals(1, prefs[SamplingPrefs.KEY_SAMPLING_TIER] ?: -1)
    }

    @Test
    fun `restoring a new backup replaces modes and syncs the legacy tier key`() {
        val snapshot =
            SamplingProfiles.encode(
                listOf(
                    SamplingProfile(
                        id = SamplingProfiles.POWER_SAVER_ID,
                        name = null,
                        drivingMs = 120_000L,
                        movingMs = 120_000L,
                        stillMs = 600_000L,
                    ),
                    SamplingProfile(
                        id = "c1",
                        name = "夜跑",
                        drivingMs = 60_000L,
                        movingMs = 120_000L,
                        stillMs = 300_000L,
                    ),
                ),
            )
        val prefs = mutablePreferencesOf()
        SamplingPrefs.writeState(prefs, customState)

        SamplingPrefs.restoreFromBackup(
            prefs = prefs,
            selectedId = "c1",
            profilesJson = snapshot,
            legacyTierName = "POWER_SAVER",
            reservedNames = reserved,
        )

        val state = SamplingPrefs.readState(prefs, reserved)
        assertEquals("c1", state.selectedId)
        assertEquals(
            listOf(
                SamplingProfiles.POWER_SAVER_ID,
                SamplingProfiles.BALANCED_ID,
                SamplingProfiles.HIGH_ACCURACY_ID,
                "c1",
            ),
            state.profiles.map { it.id },
        )
        assertEquals(
            120_000L,
            state.profiles.first { it.id == SamplingProfiles.POWER_SAVER_ID }.drivingMs,
        )
        assertEquals("夜跑", state.profiles.last().name)
        assertEquals("c1", prefs[SamplingPrefs.KEY_SAMPLING_SELECTED_ID])
        assertEquals(0, prefs[SamplingPrefs.KEY_SAMPLING_TIER] ?: -1)
    }

    @Test
    fun `restoring a corrupt snapshot falls back to defaults and cleans keys`() {
        val prefs = mutablePreferencesOf()
        SamplingPrefs.writeState(prefs, customState)

        SamplingPrefs.restoreFromBackup(
            prefs = prefs,
            selectedId = "c1",
            profilesJson = "{broken",
            legacyTierName = "BALANCED",
            reservedNames = reserved,
        )

        val state = SamplingPrefs.readState(prefs, reserved)
        assertEquals(SamplingProfiles.POWER_SAVER_ID, state.selectedId)
        assertEquals(SamplingProfiles.defaultProfiles(), state.profiles)
        assertEquals(
            SamplingProfiles.DEFAULT_ID,
            prefs[SamplingPrefs.KEY_SAMPLING_SELECTED_ID],
        )
        assertEquals(0, prefs[SamplingPrefs.KEY_SAMPLING_TIER] ?: -1)
    }

    @Test
    fun `reserved builtin names drop colliding custom modes while restoring`() {
        val snapshot =
            SamplingProfiles.encode(
                listOf(
                    SamplingProfile(
                        id = "c1",
                        name = "平衡",
                        drivingMs = 60_000L,
                        movingMs = 120_000L,
                        stillMs = 300_000L,
                    ),
                ),
            )
        val prefs = mutablePreferencesOf()

        SamplingPrefs.restoreFromBackup(
            prefs = prefs,
            selectedId = "c1",
            profilesJson = snapshot,
            legacyTierName = "BALANCED",
            reservedNames = reserved,
        )

        val state = SamplingPrefs.readState(prefs, reserved)
        assertEquals(SamplingProfiles.POWER_SAVER_ID, state.selectedId)
        assertEquals(SamplingProfiles.defaultProfiles(), state.profiles)
    }
}
