package com.hmilyld.daytrail.data.backup

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 备份文件名。纯函数，便于单测。 */
object BackupNaming {
    private val formatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern(
            "yyyyMMdd-HHmm",
            Locale.US,
        )

    fun suggestedFileName(
        timestampMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String =
        "daytrail-backup-${formatter.format(Instant.ofEpochMilli(timestampMs).atZone(zone))}.zip"

    /**
     * 自动备份的文件名。
     *
     * 前缀必须与 [AutoBackupRetention.PREFIX] 一致：自动备份的保留策略只删自己的文件，
     * 用户在同一个文件夹里放的手动备份、笔记都必须原样留着。
     */
    fun autoFileName(
        timestampMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String =
        "${AutoBackupRetention.PREFIX}" +
            "${formatter.format(Instant.ofEpochMilli(timestampMs).atZone(zone))}" +
            "${AutoBackupRetention.SUFFIX}"

    /**
     * 目标文件夹里已有同名文件时加序号。
     *
     * 「立即执行一次」连点两次会落在同一分钟；直接覆盖会悄悄丢掉上一次备份，
     * 虽然内容一样，但用户看到「点数没变、文件也没多」会以为按钮没生效。
     */
    fun uniqueFileName(
        base: String,
        existing: Collection<String>,
    ): String {
        if (base !in existing) return base
        val stem = base.removeSuffix(AutoBackupRetention.SUFFIX)
        var index = 2
        while ("$stem-$index${AutoBackupRetention.SUFFIX}" in existing) {
            index++
        }
        return "$stem-$index${AutoBackupRetention.SUFFIX}"
    }
}
