package com.hmilyld.daytrail.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupStatusTest {
    @Test
    fun `every status round trips through its name`() {
        AutoBackupStatus.entries.forEach { status ->
            assertEquals(status, AutoBackupStatus.parse(status.name))
        }
    }

    @Test
    fun `unknown or null parses to null instead of guessing`() {
        assertNull(AutoBackupStatus.parse(null))
        assertNull(AutoBackupStatus.parse(""))
        assertNull(AutoBackupStatus.parse("OK ")) // 不做 trim：写坏了就要能看出来
    }

    @Test
    fun `only ok is not a failure`() {
        assertFalse(AutoBackupStatus.OK.isFailure)
        assertTrue(AutoBackupStatus.PERMISSION_LOST.isFailure)
        assertTrue(AutoBackupStatus.NO_SPACE.isFailure)
        assertTrue(AutoBackupStatus.NO_DESTINATION.isFailure)
        assertTrue(AutoBackupStatus.FAILED.isFailure)
    }
}
