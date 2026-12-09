package com.hmilyld.daytrail.data.backup

/**
 * 目标文件夹的实时状态。
 *
 * 「授权是否还在」必须现查：用户可能在系统设置里撤销了授权，也可能把目录删了。
 * 只看 DataStore 里存的 URI 会让界面一直显示「已就绪」。
 */
data class AutoBackupDestination(
    val displayName: String?,
    val hasPermission: Boolean,
)

/** 选完文件夹后的落授权结果。 */
sealed interface AutoBackupDestinationResult {
    data object Ready : AutoBackupDestinationResult

    data object PermissionDenied : AutoBackupDestinationResult

    data object NotWritable : AutoBackupDestinationResult
}
