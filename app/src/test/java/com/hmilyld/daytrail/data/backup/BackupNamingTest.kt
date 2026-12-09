package com.hmilyld.daytrail.data.backup

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class BackupNamingTest {
    @Test
    fun `file name uses local date and minute`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val timestamp =
            ZonedDateTime
                .of(2026, 11, 26, 12, 34, 56, 0, zone)
                .toInstant()
                .toEpochMilli()

        assertEquals(
            "daytrail-backup-20261126-1234.zip",
            BackupNaming.suggestedFileName(timestamp, zone),
        )
    }

    @Test
    fun `auto file name uses the auto prefix`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val timestamp =
            ZonedDateTime
                .of(2026, 12, 9, 21, 5, 0, 0, zone)
                .toInstant()
                .toEpochMilli()

        val name = BackupNaming.autoFileName(timestamp, zone)

        assertEquals("daytrail-auto-20261209-2105.zip", name)
        // 前缀是保留策略「只删自己的文件」的依据，必须两边一致。
        assertEquals(true, AutoBackupRetention.isCompleted(name))
    }

    @Test
    fun `unique name adds a counter only when needed`() {
        val base = "daytrail-auto-20261209-2105.zip"

        assertEquals(base, BackupNaming.uniqueFileName(base, emptySet()))
        assertEquals(base, BackupNaming.uniqueFileName(base, setOf("other.zip")))
        assertEquals(
            "daytrail-auto-20261209-2105-2.zip",
            BackupNaming.uniqueFileName(base, setOf(base)),
        )
        assertEquals(
            "daytrail-auto-20261209-2105-3.zip",
            BackupNaming.uniqueFileName(
                base,
                setOf(base, "daytrail-auto-20261209-2105-2.zip"),
            ),
        )
        // 加后缀的那份仍然是自动备份，保留策略必须认得出来。
        assertEquals(
            true,
            AutoBackupRetention.isCompleted("daytrail-auto-20261209-2105-2.zip"),
        )
    }
}
