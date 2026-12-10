package com.hmilyld.daytrail.data.import

/**
 * 导入失败的类别。
 *
 * 与更新链路同一条原则：**数据层只回传「是哪一类失败」，措辞在 `strings.xml`**。
 *
 * 这里用密封接口而不是枚举，因为几条文案带上下文（大小上限、点数上限、schema 版本、
 * 日期键）。参数必须跟着原因一起传出来，否则界面只能显示一句「导入失败」，
 * 用户不知道是文件太大还是格式不对。这些参数都不是隐私——日期键本来就会出现在预览里。
 */
sealed interface ImportFailure {
    /** 文件是空的（0 字节，或只有空白）。 */
    data object EmptyFile : ImportFailure

    /** 超过单次导入的大小上限。 */
    data class TooLarge(
        val maxMegabytes: Int,
    ) : ImportFailure

    /** 内容嗅探认不出格式：既不是 `{` 开头，也不是 `<` 开头。 */
    data object UnknownFormat : ImportFailure

    /**
     * 解析时抛出意料之外的异常。
     *
     * [detail] 是原始异常的消息，**只用于诊断**：界面仍显示那句通用文案。
     * 不带出来会让这类失败变成「文件可能已损坏」，排查时没有入口。
     */
    data class Unparsable(
        val detail: String? = null,
    ) : ImportFailure

    /** 点数超过上限。 */
    data class TooManyPoints(
        val maxPoints: Int,
    ) : ImportFailure

    /** 清洗后没有任何一天够格导入（每天至少要几个带时间的点）。 */
    data class NoUsableDays(
        val minPointsPerDay: Int,
    ) : ImportFailure

    /** 文件来自更高版本的 schema：直接拒绝，不猜格式。 */
    data class NewerSchema(
        val schema: Int,
    ) : ImportFailure

    /** 找不到 `features` 数组，不是本应用的 GeoJSON。 */
    data object NoFeatures : ImportFailure

    /** 某个 Feature 无法解析。 */
    data object BrokenFeature : ImportFailure

    /** 某一天的点缺少 `times`，无法确定采样时间。 */
    data class MissingTimes(
        val dateKey: String,
    ) : ImportFailure

    /** 读不到文件内容：超过上限，或 provider 没给读取权限。 */
    data class Unreadable(
        val maxMegabytes: Int,
    ) : ImportFailure

    /** 预览之后写库时失败。 */
    data object CommitFailed : ImportFailure
}
