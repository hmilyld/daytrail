package com.hmilyld.daytrail.data.backup

import kotlinx.serialization.Serializable

/**
 * 进入备份的设置白名单。
 *
 * 枚举一律写 **name 字符串**，不写 ordinal：以后在中间插一个新档位，
 * ordinal 会全体错位，老备份恢复回来就变成了另一个档位。
 *
 * 不进白名单：privacy_accepted（同意状态必须在每台设备重新取得）、
 * onboarding_completed、recording_intent、last_update_check_at、skipped_update_version。
 */
@Serializable
data class BackupSettings(
    val samplingTier: String,
    /**
     * 已退役的「自我学习」开关。**代码里没有任何逻辑读它**，写出来只是为了线格式兼容。
     *
     * 0.8.0 起设置页不再有这个开关。但如果备份里不写这个键，**旧版本** App 的
     * [BackupSettings] 会缺必填字段解析失败，`BackupManager` 会把整份备份判成
     * 「设置文件无效」——数据库明明是好的，用户却恢复不了。所以这里固定写 `true`。
     *
     * 删除它之前必须先把 [BackupManifest.FORMAT_VERSION] 提上去：那样旧版本会用
     * `FORMAT_TOO_NEW`（「备份来自更新的版本」）拒绝，而不是给出一个看不懂的设置错误。
     */
    val learningEnabled: Boolean,
    val autoSleep: Boolean,
    /**
     * 连上 WiFi 时整体暂停采样。
     *
     * 带默认值：旧备份没有这个键时按「开」解析。关掉时（false）会被写进文件，
     * 所以换机恢复能带回用户的选择；开着的默认值不写，省掉一个冗余键。
     */
    val parkOnWifi: Boolean = true,
    val autoUpdateCheck: Boolean,
    val themeMode: String,
    /** 备份时间。恢复后「上次备份」显示的是这个时间，不是恢复时间。 */
    val lastBackupAt: Long,
    /**
     * 采样模式快照与当前选中项。
     *
     * 快照存成 JSON 字符串而不是嵌套对象：内部一条脏数据不能把整份设置文件判成无效。
     * 旧备份没有这两个键（null）：恢复时保留本机已有自定义模式，只按 [samplingTier] 选中内置项。
     */
    val samplingSelectedId: String? = null,
    val samplingProfilesJson: String? = null,
)
