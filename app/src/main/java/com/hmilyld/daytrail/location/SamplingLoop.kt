package com.hmilyld.daytrail.location

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch

/**
 * 采样循环：**一条常驻订阅**，档位变了才重新注册。
 *
 * 为什么单独成类：这段逻辑踩过两个坑，而它们当时都只能靠真机发现——
 * - 早期每轮都 `request + remove`，GNSS 反复启停、取不到点时一次挂满 25–45 秒（AGENTS 4.43）
 * - 订阅本身失败时必须重试而不是退出，否则关一次定位开关就再也不采了（4.30）
 *
 * 抽出来之后它可以被单测覆盖：给一个假的 [LocationSource]，
 * 就能验证「同值不重订阅」「换档重订阅」「失败后重试」这三件事。
 */
class SamplingLoop(
    private val source: LocationSource,
    private val scope: CoroutineScope,
    /** 每次回调后重算间隔：档位可能刚在 `onFix` 里变了。 */
    private val nextIntervalMs: () -> Long,
    private val onFix: suspend (LocationFix) -> Unit,
    /**
     * 会话首个点的等待上限。GPS 冷启动要搜星，通常 30–60 秒（AGENTS 4.21）。
     * 这一次给足，之后完全交给订阅。
     */
    private val initialTimeoutMs: Long = 45_000L,
    /** 订阅中断后的重试间隔。 */
    private val retryDelayMs: Long = 30_000L,
    private val onSubscribeFailure: (Throwable) -> Unit = {},
) {
    private val interval = MutableStateFlow(0L)
    private var job: Job? = null

    val isRunning: Boolean get() = job?.isActive == true

    /** 启动：先主动取一次，再进入按间隔的订阅。重复调用不会叠加。 */
    fun start() {
        if (isRunning) return
        job =
            scope.launch {
                source
                    .requestOnce(highAccuracy = true, timeoutMs = initialTimeoutMs)
                    ?.let { onFix(it) }
                refresh()
                subscribe()
            }
    }

    /** 档位变化后调用。间隔没变时不会重新注册。 */
    fun refresh() {
        val next = nextIntervalMs()
        if (next > 0) interval.value = next
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun subscribe() {
        interval
            .filter { it > 0 }
            .distinctUntilChanged()
            .flatMapLatest { ms -> source.updates(ms) }
            .retryWhen { cause, _ ->
                onSubscribeFailure(cause)
                delay(retryDelayMs)
                true
            }.collect { fix ->
                onFix(fix)
                // 档位可能在 onFix 里变了。同值不会触发重新注册。
                refresh()
            }
    }
}
