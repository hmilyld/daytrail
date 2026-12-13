package com.hmilyld.daytrail.location

/** 停放状态机给出的动作。 */
enum class ParkingAction {
    /** 什么都不做。 */
    NONE,

    /** 进入停放：停止采样与运动唤醒。 */
    PARK,

    /** 解除停放：恢复采样。 */
    UNPARK,
}

/**
 * WiFi 停放状态机（纯逻辑，单测覆盖）。
 *
 * 只回答一个问题：现在该进停放、该退出，还是什么都不做。
 * 真正的副作用（注销订阅、停传感器、刷新通知）全部由 [RecordingService] 执行。
 *
 * 两条规则：
 * - WiFi 连着并持续 [settleMs] 才进停放；断开并持续同样久才退出。
 *   稳定期过滤电梯、地库、mesh 换 AP、路由器重启造成的抖动。
 * - 计时期间条件反转就清零重来，不累计。
 *
 * 为什么不用「WiFi 一断就恢复」：断开不等于出门（电梯口、楼下、地库都会断），
 * 而恢复采样意味着重新拉起 GNSS。稳定期是这条链路唯一的护栏。
 */
class ParkingPolicy(
    private val settleMs: Long = SETTLE_MS,
) {
    private var parked = false

    /** 正在等待的条件。null 表示没有待确认的切换。 */
    private var pendingTarget: Boolean? = null

    private var pendingSinceMs = 0L

    /** 当前是否处于停放。仅供测试与断言，调用方以返回值动作为准。 */
    val isParked: Boolean get() = parked

    /**
     * 输入一次判定。
     *
     * @param wifiConnected 设备是否连着 WiFi（任一网络，见 `NetworkWatcher.wifiConnected`）
     * @param enabled 用户是否开启「连上 WiFi 时暂停记录」
     * @param nowMs 墙钟时间。回拨（小于计时起点）时重新计时
     */
    fun observe(
        wifiConnected: Boolean,
        enabled: Boolean,
        nowMs: Long,
    ): ParkingAction {
        // 开关关掉：已在停放的要立刻解除；没在停放的只清计时，不产生动作。
        if (!enabled) {
            val wasParked = parked
            reset()
            return if (wasParked) ParkingAction.UNPARK else ParkingAction.NONE
        }

        // 已经处于目标状态：清掉待确认的切换。
        if (wifiConnected == parked) {
            pendingTarget = null
            return ParkingAction.NONE
        }

        val since = pendingSinceMs
        val sameTarget = pendingTarget == wifiConnected
        if (!sameTarget || nowMs < since) {
            pendingTarget = wifiConnected
            pendingSinceMs = nowMs
            return ParkingAction.NONE
        }

        if (nowMs - since < settleMs) return ParkingAction.NONE

        parked = wifiConnected
        pendingTarget = null
        return if (parked) ParkingAction.PARK else ParkingAction.UNPARK
    }

    /** 停止记录或服务销毁时调用。避免下一次记录会话继承上一次的停放状态。 */
    fun reset() {
        parked = false
        pendingTarget = null
        pendingSinceMs = 0L
    }

    companion object {
        /** 进入与退出共用的稳定期。 */
        const val SETTLE_MS = 60_000L
    }
}
