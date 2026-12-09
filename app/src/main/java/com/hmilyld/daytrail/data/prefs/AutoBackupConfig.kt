package com.hmilyld.daytrail.data.prefs

import com.hmilyld.daytrail.data.backup.AutoBackupPlan

/**
 * 自动备份里由用户决定的部分。
 *
 * 与「上次备份时间」「上次失败原因」分开：那些是运行结果，不是配置。
 * 也**不进备份包**——目录 URI 是设备相关的，跟着备份走只会得到
 * 「恢复后又失效」的困惑（见 AGENTS 的自动备份小节）。
 */
data class AutoBackupConfig(
    val enabled: Boolean = false,
    val intervalDays: Int = AutoBackupPlan.DEFAULT_INTERVAL_DAYS,
    /** SAF 目录树的 `uri.toString()`；null 表示还没选过文件夹。 */
    val treeUri: String? = null,
    val keepCount: Int = AutoBackupPlan.DEFAULT_KEEP_COUNT,
) {
    /** 开关打开且选过文件夹才算真正可运行：只开开关没选目录，跑起来也只会失败。 */
    val ready: Boolean
        get() = enabled && !treeUri.isNullOrBlank()
}

/**
 * 运行结果，供 runner 判断是否到期。
 *
 * 成功时间与尝试时间必须分开：只记成功时间的话，写失败时会每次进前台都重跑一次
 * 全库快照（见 [AutoBackupPlan]）。
 */
data class AutoBackupState(
    val config: AutoBackupConfig = AutoBackupConfig(),
    val lastSuccessAtMs: Long = 0L,
    val lastAttemptAtMs: Long = 0L,
)
