package com.hmilyld.daytrail.data.backup

/**
 * 自动备份的到期判断。
 *
 * 纯逻辑：不读时钟、不碰 Android，时间一律由调用方传入，便于单测覆盖
 * 「时钟回拨」「从未成功过」「失败后立刻重试」这些真机上很难复现的情况。
 *
 * 两个时间维度缺一不可：
 * - `lastSuccessAtMs` 决定**正常节奏**；
 * - `lastAttemptAtMs` 只是**失败节流**。只看成功时间的话，空间不足时每次打开应用
 *   都会重跑一次全库快照（`VACUUM INTO` + zip），一天能跑几十次。
 */
object AutoBackupPlan {
    const val DAY_MS = 24L * 60 * 60 * 1000

    /**
     * 失败后的重试间隔：6 小时。
     *
     * 固定值而不是「间隔的几分之一」：按间隔缩放会让两周一次的档位失败后等三天，
     * 而失败往往是「SD 卡一时没挂上」「空间刚满」这类可恢复问题。固定 6 小时意味着
     * 一天最多 4 次尝试，既不会每次打开应用都重跑全库快照，也不用等到下一个周期。
     */
    const val RETRY_DELAY_MS = 6L * 60 * 60 * 1000

    /** 频率档位（天）。默认每天，见 [DEFAULT_INTERVAL_DAYS]。 */
    val INTERVAL_OPTIONS = listOf(1, 3, 7, 14)

    /** 保留份数档位。默认 7 份，见 [DEFAULT_KEEP_COUNT]。 */
    val KEEP_OPTIONS = listOf(3, 7, 10)

    const val DEFAULT_INTERVAL_DAYS = 1
    const val DEFAULT_KEEP_COUNT = 7

    /** 判断结果。`NotYet` 带上下次可尝试的时间，界面可以直接显示「下次预计」。 */
    sealed interface Verdict {
        data object Due : Verdict

        data class NotYet(
            val nextAttemptAtMs: Long,
        ) : Verdict
    }

    fun intervalMs(intervalDays: Int): Long = intervalDays.coerceIn(1, 14) * DAY_MS

    /** 正常节奏下的下次时间。从未成功过返回 0，表示「随时可以」。 */
    fun nextRunAtMs(
        lastSuccessAtMs: Long,
        intervalDays: Int,
    ): Long = if (lastSuccessAtMs <= 0L) 0L else lastSuccessAtMs + intervalMs(intervalDays)

    fun isDue(
        nowMs: Long,
        lastSuccessAtMs: Long,
        lastAttemptAtMs: Long,
        intervalDays: Int,
    ): Verdict {
        val scheduled = nextRunAtMs(lastSuccessAtMs, intervalDays)
        val elapsedSinceSuccess = nowMs - lastSuccessAtMs

        // 时钟回拨（或用了不同来源的时钟）说明正常节奏已经不可信，
        // 按「该备份了」处理，避免永远等一个已经过去的时间点。
        val clockWentBack = lastSuccessAtMs > 0L && elapsedSinceSuccess < 0L
        val scheduleDue = scheduled == 0L || nowMs >= scheduled || clockWentBack

        val retryDelay = RETRY_DELAY_MS
        val attemptThrottled =
            lastAttemptAtMs > 0L && nowMs - lastAttemptAtMs in 0 until retryDelay
        if (scheduleDue && !attemptThrottled) return Verdict.Due

        return when {
            // 节奏未到：下次时间由成功时间决定，失败节流不该把正常排期往后推。
            !scheduleDue -> Verdict.NotYet(scheduled)
            // 刚刚失败过：等节流窗口结束。
            else -> Verdict.NotYet(lastAttemptAtMs + retryDelay)
        }
    }
}
