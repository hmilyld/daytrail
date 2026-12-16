package com.hmilyld.daytrail.location

import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.core.distanceMeters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 网络切换探测。
 *
 * WiFi 掉 ≠ 出门（电梯口、楼下、地库都会掉），所以这里只做一次定位：
 * 人还在原地就开 15 分钟守候窗口（按静止档采、不许睡），真离开了才按出发处理。
 *
 * 四个护栏，每一个都对应一类误判：
 * - 新网络稳定 [settleMs] 才探 —— 过滤电梯里反复掉线
 * - 两次探针至少隔 [cooldownMs] —— 过滤「WiFi 与蜂窝来回跳」
 * - 只在静止/休眠档才探 —— 已经在移动时本来就在密集采样，没必要再烧一次定位
 * - 停放中不探 —— 停放是「零定位」，网络事件不能把它打破；退出停放时由
 *   [probeNow] 主动补一次
 *
 * 抽成独立的类是为了能测：给假的网络事件与假的定位源，就能验证
 * 「冷却期内不重复探」「还在原地只开守候窗口」「离开了才唤醒」「停放中不探」。
 */
class NetworkProbe(
    private val source: LocationSource,
    private val tempo: SamplingTempo,
    /** 已知地点（家、公司）。用来判断「人还在不在原来的地方」。 */
    private val knownPlaces: () -> List<GeoPoint>,
    private val onFix: suspend (LocationFix) -> Unit,
    /** 探针结束后的收尾：刷新采样间隔与通知。无论结果如何都会调用。 */
    private val onSettled: suspend () -> Unit,
    /** 诊断日志。只记决策，不记坐标。 */
    private val log: (category: String, detail: String) -> Unit,
    /** 是否处于 WiFi 停放。停放中一律不探。 */
    private val parked: () -> Boolean = { false },
    private val now: () -> Long = System::currentTimeMillis,
    private val settleMs: Long = 60_000L,
    private val cooldownMs: Long = 5 * 60_000L,
    private val timeoutMs: Long = 20_000L,
) {
    private var lastProbeAtMs = 0L
    private var job: Job? = null

    /** 事件触发的探针与 [probeNow] 串行，避免两路同时请求定位。 */
    private val mutex = Mutex()

    val isRunning: Boolean get() = job?.isActive == true

    /**
     * 开始监听网络变化。
     *
     * @param events 默认网络的传输方式变化（已去重）
     * @param current 当前传输方式。等待 [settleMs] 之后要再对一次，确认没有又切走
     */
    fun start(
        scope: CoroutineScope,
        events: Flow<NetworkTransport>,
        current: () -> NetworkTransport,
    ) {
        if (isRunning) return
        job =
            scope.launch {
                events.collect { transport ->
                    // 停放中到达的事件直接忽略：退出停放时由 probeNow() 主动探一次。
                    // 不能等到 delay 之后再判——那时 parked 可能已被 exitParking 置回 false，
                    // 同一个断开事件就会和 probeNow 各探一次（0.16.0 的双重探针）。
                    if (parked()) return@collect

                    delay(settleMs)
                    if (current() != transport) return@collect
                    // 稳定期内进入了停放：同样不能再探。
                    if (parked()) return@collect

                    val at = now()
                    if (at - lastProbeAtMs < cooldownMs) return@collect
                    if (tempo.tier != TempoTier.STILL && tempo.tier != TempoTier.SLEEP) {
                        return@collect
                    }

                    lastProbeAtMs = at
                    log("network", "网络切换为 $transport")
                    mutex.withLock { probe() }
                }
            }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    /**
     * 主动探一次。用于解除停放。
     *
     * 停放已经保证 60 秒稳定，所以跳过 settle 与冷却——这里要的是「出门了没有」
     * 的第一手判断，而不是再等一分钟。只在非停放状态下生效。
     */
    suspend fun probeNow() {
        mutex.withLock {
            if (parked()) return
            lastProbeAtMs = now()
            log("network", "解除停放，探测当前位置")
            probe()
        }
    }

    /** 取一个点，判断是不是真的离开了。 */
    private suspend fun probe() {
        // 排队等锁期间可能又进了停放（例如用户在电梯里连回了 WiFi）。
        if (parked()) return

        val fix = source.requestOnce(highAccuracy = true, timeoutMs = timeoutMs)
        if (fix == null) {
            // 电梯、地库拿不到位置：不确定，先别睡，等下一次采样判断
            log("probe", "探针失败，进入守候窗口")
            enterWatch()
            return
        }

        onFix(fix)

        val nearest = knownPlaces().minOfOrNull { place -> distanceMeters(place, fix.toGcj02()) }
        val distanceText = nearest?.toInt()?.toString() ?: "未知"

        when (PlaceProbe.decide(nearest)) {
            ProbeAction.WATCH -> {
                log("probe", "距地点 $distanceText m，进入守候窗口")
                enterWatch()
            }

            ProbeAction.WAKE -> {
                log(
                    "probe",
                    if (nearest == null) "没有已知地点，按出发处理" else "距地点 $distanceText m，按出发处理",
                )
                tempo.wake(now())
                onSettled()
            }
        }
    }

    /** 守候：不唤醒，只保证 15 分钟内不睡。 */
    private suspend fun enterWatch() {
        tempo.watch(now())
        onSettled()
    }
}
