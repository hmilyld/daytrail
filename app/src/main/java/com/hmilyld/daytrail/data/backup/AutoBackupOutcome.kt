package com.hmilyld.daytrail.data.backup

/** 触发来源。只影响诊断日志，不改变是否执行——三条路径共用同一套判断。 */
enum class AutoBackupTrigger {
    /** WorkManager 周期任务。 */
    WORKER,

    /** 打开应用时的补跑。 */
    APP_OPEN,

    /** 用户在设置页点「立即执行一次」。 */
    MANUAL,
}

/** 没执行的原因。跳过不是失败：不写状态、不累加连续失败。 */
enum class AutoBackupSkip {
    DISABLED,
    NOT_DUE,
    NO_DESTINATION,
    PRIVACY_NOT_ACCEPTED,
    PENDING_RESTORE,
    BUSY,
}

/** 一次自动备份的结果。界面据此提示，runner 据此写状态。 */
sealed interface AutoBackupOutcome {
    data class Done(
        val sizeBytes: Long,
        val deletedOldFiles: Int,
    ) : AutoBackupOutcome

    data class Failed(
        val status: AutoBackupStatus,
    ) : AutoBackupOutcome

    data class Skipped(
        val reason: AutoBackupSkip,
    ) : AutoBackupOutcome
}
