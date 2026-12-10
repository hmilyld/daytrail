package com.hmilyld.daytrail.location

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 记录中的看门狗：定时检查两件事。
 *
 * 1. **采集是否已经无法进行**（权限被回收、定位开关被关）。只在启动时检查会一直
 *    装作在记录；这里每轮对一次，恢复后自动清掉提示（AGENTS 4.30）。
 * 2. **是否很久没有新点位**。只改提示，**不停采集**——室内、地下连续几分钟
 *    没有回调是正常的，按间隔的订阅会自己等下一轮。
 *
 * 抽成独立的类，是因为这两条都是「界面提示必须与真实状态一致」的约束，
 * 以前只能靠真机盯；现在给一个假时钟与假探针就能测。
 *
 * 节拍跟着档位走：休眠时放宽到 [idleTickMs]——那段时间 [FixSilence] 被整体抑制，
 * 每分钟醒一次只为读一次定位开关，与「1 小时一次心跳」的设计相悖。
 */
class RecordingWatchdog(
    private val scope: CoroutineScope,
    /** 探测当前是否根本无法采集。 */
    private val probeIssue: () -> LocationFailureReason?,
    /** 界面此刻显示的问题。与探针结果不同才回调，避免每轮重复写状态。 */
    private val reportedIssue: () -> LocationFailureReason?,
    /** 距上一次拿到定位过去了多久。 */
    private val silentMs: () -> Long,
    /** 是否处于休眠档。决定节拍与 [FixSilence] 的判定。 */
    private val sleeping: () -> Boolean,
    private val onIssueChanged: (LocationFailureReason?) -> Unit,
    private val onSilence: (FixSilence.Decision) -> Unit,
    private val tickMs: Long = 60_000L,
    private val idleTickMs: Long = 5 * 60_000L,
) {
    private var job: Job? = null

    val isRunning: Boolean get() = job?.isActive == true

    fun start() {
        if (isRunning) return
        job =
            scope.launch {
                while (isActive) {
                    delay(if (sleeping()) idleTickMs else tickMs)

                    val issue = probeIssue()
                    if (issue != reportedIssue()) {
                        onIssueChanged(issue)
                    }

                    // 休眠时「很久没有新点位」是预期行为，FixSilence 内部已整体抑制。
                    onSilence(FixSilence.evaluate(silentMs = silentMs(), sleeping = sleeping()))
                }
            }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}
