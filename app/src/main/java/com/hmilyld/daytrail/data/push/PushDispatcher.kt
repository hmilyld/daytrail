package com.hmilyld.daytrail.data.push

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** 一个通道发出去的结果。带上通道本身，失败时才能说清是哪一个、发到哪个 host。 */
data class PushDelivery(
    val channel: PushChannel,
    val outcome: PushOutcome,
)

/**
 * 并发发到所有通道。
 *
 * 并发而不是串行：三个通道串起来最长要 30 秒，用户点完会以为卡死。
 * 单通道失败不影响其他通道——两个通道里一个挂了，另一个照样该送到。
 */
class PushDispatcher(
    private val sender: PushChannelSender = PushChannelSender(),
) {
    suspend fun send(
        channels: List<PushChannel>,
        payload: PushPayload,
    ): List<PushDelivery> =
        coroutineScope {
            channels
                .map { channel ->
                    async { PushDelivery(channel, sender.send(channel, payload)) }
                }.awaitAll()
        }
}
