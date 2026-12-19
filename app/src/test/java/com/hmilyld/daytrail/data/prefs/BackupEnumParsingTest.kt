package com.hmilyld.daytrail.data.prefs

import com.hmilyld.daytrail.location.SamplingProfiles
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupEnumParsingTest {
    @Test
    fun `known legacy sampling tier names map to builtin ids`() {
        assertEquals(
            SamplingProfiles.POWER_SAVER_ID,
            SamplingProfiles.legacyIdFromBackupName("POWER_SAVER"),
        )
        assertEquals(
            SamplingProfiles.BALANCED_ID,
            SamplingProfiles.legacyIdFromBackupName("BALANCED"),
        )
        assertEquals(
            SamplingProfiles.HIGH_ACCURACY_ID,
            SamplingProfiles.legacyIdFromBackupName("HIGH_ACCURACY"),
        )
    }

    @Test
    fun `unknown or null sampling tier falls back to default`() {
        assertEquals(
            SamplingProfiles.DEFAULT_ID,
            SamplingProfiles.legacyIdFromBackupName(null),
        )
        assertEquals(
            SamplingProfiles.DEFAULT_ID,
            SamplingProfiles.legacyIdFromBackupName(""),
        )
        assertEquals(
            SamplingProfiles.DEFAULT_ID,
            SamplingProfiles.legacyIdFromBackupName("FUTURE_TIER"),
        )
    }

    @Test
    fun `known theme mode names resolve`() {
        assertEquals(ThemeMode.SYSTEM, themeModeFromBackup("SYSTEM"))
        assertEquals(ThemeMode.LIGHT, themeModeFromBackup("LIGHT"))
        assertEquals(ThemeMode.DARK, themeModeFromBackup("DARK"))
    }

    @Test
    fun `unknown or null theme mode falls back to default`() {
        assertEquals(ThemeMode.SYSTEM, themeModeFromBackup(null))
        assertEquals(ThemeMode.SYSTEM, themeModeFromBackup("AUTO"))
    }
}
