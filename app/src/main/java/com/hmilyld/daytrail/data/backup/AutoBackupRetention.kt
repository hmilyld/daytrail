package com.hmilyld.daytrail.data.backup

/** 目标文件夹里的一个条目。只保留自动备份需要的三个字段。 */
data class AutoBackupFile(
    val name: String,
    val lastModifiedMs: Long,
)

/**
 * 自动备份的保留策略。纯逻辑，便于单测。
 *
 * 只认 `daytrail-auto-` 前缀 + `.zip` 结尾：用户可能把别的东西放进同一个文件夹
 * （自己的手动备份、其它导出、笔记），**一个都不能删**。
 *
 * 排序用 `lastModified` 而不是文件名：文件名只有到分钟，`立即执行一次` 连点两次
 * 会加 `-2` 后缀，按名字排会把顺序搞乱；时区变化后名字也不一定单调。
 */
object AutoBackupRetention {
    const val PREFIX = "daytrail-auto-"
    const val SUFFIX = ".zip"
    const val PART_SUFFIX = ".zip.part"
    const val PROBE_SUFFIX = ".tmp"

    /** 半成品：写失败或被系统杀死时留下的，不算备份。 */
    fun isPartial(name: String): Boolean = name.startsWith(PREFIX) && name.endsWith(PART_SUFFIX)

    /** 可写探测留下的临时文件。 */
    fun isProbe(name: String): Boolean = name.startsWith(PREFIX) && name.endsWith(PROBE_SUFFIX)

    /**
     * 孤儿：`.part` 与探测文件。
     *
     * 备份是串行的（runner 持锁），运行开始时目录里还留着的半成品一定是上次
     * 被中断留下的——留着只会占地方，而且永远不会被保留策略清理。
     */
    fun isOrphan(name: String): Boolean = isPartial(name) || isProbe(name)

    fun isCompleted(name: String): Boolean = name.startsWith(PREFIX) && name.endsWith(SUFFIX)

    /**
     * 该删掉哪些。保留最新 [keepCount] 份（至少 1），其余返回名字。
     *
     * 不在此列的条目一律不动：调用方只需对返回的名字执行删除。
     */
    fun toDelete(
        files: List<AutoBackupFile>,
        keepCount: Int,
    ): List<String> {
        val keep = keepCount.coerceAtLeast(1)
        return files
            .filter { isCompleted(it.name) }
            .sortedWith(
                compareByDescending<AutoBackupFile> { it.lastModifiedMs }
                    .thenByDescending { it.name },
            ).drop(keep)
            .map { it.name }
    }
}
