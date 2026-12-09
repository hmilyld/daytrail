package com.hmilyld.daytrail.data.backup

/**
 * 一次手动执行的结果。
 *
 * 带 `id` 而不是直接传 [AutoBackupOutcome]：两次结果完全相同时（例如连点两次都成功、
 * 大小一致），`StateFlow` 会认为值没变而不发射，界面上的提示就丢了。
 */
data class AutoBackupEvent(
    val id: Long,
    val outcome: AutoBackupOutcome,
)
