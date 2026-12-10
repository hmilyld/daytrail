package com.hmilyld.daytrail.data.update

import java.io.IOException

/**
 * 更新链路的失败原因。
 *
 * **数据层只回答「是哪一类失败」，不负责措辞**：文案在 `strings.xml`，
 * 由 `UpdateCoordinator` 翻译成 `UiText`。数据层写中文的后果是同一条原因
 * 在 checker、installer、coordinator 三处各写一遍，改一处必然漏另两处，
 * 而且换语言时得去改 `data` 包。
 *
 * 与 [UpdateInstaller.Rejection] 的区别：`Rejection` 是「安装包校验没过」（有明确的
 * 三种成因，界面各给一句解释），这里是「流程本身失败」。
 */
enum class UpdateFailure {
    /** 网络根本不通（DNS、超时、连接被拒）。 */
    NETWORK,

    /** GitHub 答复了但拒绝了这次请求（匿名配额耗尽）。 */
    RATE_LIMITED,

    /** GitHub 答复了非 2xx。 */
    REJECTED,

    /** 未分类的失败。 */
    UNKNOWN,

    /** 这个版本没有附带安装包。 */
    NO_APK,

    /** 下载返回非 2xx。 */
    DOWNLOAD,

    /** 下载完成但文件为空。 */
    EMPTY,

    /** 无法把安装包写进缓存目录。 */
    SAVE,

    /** 下载字节与公布哈希不符。 */
    CHECKSUM,
}

/**
 * 带原因码的失败异常。
 *
 * 用异常而不是密封返回值，是因为下载过程里失败点分散在 IO 流中间，
 * 每层都返回 `Result` 会把成功路径也写复杂。异常只在本模块内部流转，
 * 到 `UpdateCoordinator` 就被翻译成界面状态。
 *
 * `message` 保持英文/枚举名，只进日志：用户看的是 `strings.xml` 里的那句。
 */
class UpdateFailureException(
    val failure: UpdateFailure,
    val httpCode: Int? = null,
) : IOException(if (httpCode == null) failure.name else "${failure.name} ($httpCode)")
