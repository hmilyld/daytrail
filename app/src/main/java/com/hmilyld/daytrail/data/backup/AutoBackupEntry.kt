package com.hmilyld.daytrail.data.backup

/**
 * 目标文件夹里的一个子项。
 *
 * 保留策略只关心名字与时间（[AutoBackupFile]），删除需要 document id，
 * 所以列表结果多带一个 id，避免为了删一个文件再查一遍目录。
 */
data class AutoBackupEntry(
    val documentId: String,
    val name: String,
    val lastModifiedMs: Long,
) {
    fun toFile(): AutoBackupFile = AutoBackupFile(name = name, lastModifiedMs = lastModifiedMs)
}
