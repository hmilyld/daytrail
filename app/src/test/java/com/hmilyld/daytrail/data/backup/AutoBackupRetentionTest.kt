package com.hmilyld.daytrail.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupRetentionTest {
    private fun file(
        name: String,
        modified: Long,
    ) = AutoBackupFile(name = name, lastModifiedMs = modified)

    @Test
    fun `keeps newest and deletes the rest`() {
        val files =
            (1..5).map { day ->
                file("daytrail-auto-2026120$day-0300.zip", modified = day * 1_000L)
            }

        assertEquals(
            listOf(
                "daytrail-auto-20261201-0300.zip",
                "daytrail-auto-20261202-0300.zip",
            ),
            AutoBackupRetention.toDelete(files, keepCount = 3).sorted(),
        )
    }

    @Test
    fun `fewer files than keep count deletes nothing`() {
        val files = listOf(file("daytrail-auto-20261201-0300.zip", 1L))
        assertTrue(AutoBackupRetention.toDelete(files, keepCount = 7).isEmpty())
    }

    @Test
    fun `foreign files are never deleted`() {
        val files =
            listOf(
                file("daytrail-auto-20261201-0300.zip", 1L),
                file("daytrail-auto-20261202-0300.zip", 2L),
                file("daytrail-backup-20261201-1200.zip", 3L),
                file("notes.txt", 4L),
                file("daytrail-auto-20261203-0300.zip.part", 5L),
            )

        assertEquals(
            listOf("daytrail-auto-20261201-0300.zip"),
            AutoBackupRetention.toDelete(files, keepCount = 1),
        )
    }

    @Test
    fun `partial files are never counted as backups`() {
        val files =
            listOf(
                file("daytrail-auto-20261201-0300.zip.part", 99L),
                file("daytrail-auto-20261202-0300.zip", 1L),
            )

        assertTrue(AutoBackupRetention.toDelete(files, keepCount = 1).isEmpty())
        assertTrue(AutoBackupRetention.isPartial("daytrail-auto-20261201-0300.zip.part"))
        assertFalse(AutoBackupRetention.isPartial("daytrail-auto-20261201-0300.zip"))
    }

    @Test
    fun `same timestamp keeps exactly one of the duplicates`() {
        val files =
            listOf(
                file("daytrail-auto-20261201-0300.zip", 1L),
                file("daytrail-auto-20261201-0300-2.zip", 1L),
            )

        // 同一分钟内连点两次，两份内容等价：删哪一份都可以，但只能留一份。
        val deleted = AutoBackupRetention.toDelete(files, keepCount = 1)
        assertEquals(1, deleted.size)
        assertTrue(deleted.single() in files.map { it.name })
    }

    @Test
    fun `missing last modified falls back to name order`() {
        val files =
            listOf(
                file("daytrail-auto-20261201-0300.zip", 0L),
                file("daytrail-auto-20261202-0300.zip", 0L),
            )

        // 有些 provider 不返回修改时间（一律 0），这时按文件名倒序仍能保住最新的。
        assertEquals(
            listOf("daytrail-auto-20261201-0300.zip"),
            AutoBackupRetention.toDelete(files, keepCount = 1),
        )
    }

    @Test
    fun `keep count is at least one`() {
        val files =
            listOf(
                file("daytrail-auto-20261201-0300.zip", 1L),
                file("daytrail-auto-20261202-0300.zip", 2L),
            )

        assertEquals(
            listOf("daytrail-auto-20261201-0300.zip"),
            AutoBackupRetention.toDelete(files, keepCount = 0),
        )
    }
}
