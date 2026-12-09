package com.hmilyld.daytrail.data.backup

/**
 * 上一次自动备份的结果。
 *
 * 存枚举 name 而不是 ordinal，也不存中文文案：
 * - 文案在 `strings.xml`，数据层不写界面文本；
 * - 恢复或升级后枚举顺序变化也不会把状态读成另一个意思。
 */
enum class AutoBackupStatus {
    OK,

    /** 开关开着但没选文件夹（正常流程走不到，属于配置被写坏时的兜底）。 */
    NO_DESTINATION,

    /** 持久授权失效，或目录已被删除。 */
    PERMISSION_LOST,

    /** 目标卷空间不足。 */
    NO_SPACE,

    /** 其余写入失败（云盘离线、provider 异常等）。 */
    FAILED,
    ;

    val isFailure: Boolean
        get() = this != OK

    companion object {
        fun parse(value: String?): AutoBackupStatus? = entries.firstOrNull { it.name == value }
    }
}
