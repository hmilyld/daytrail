package com.hmilyld.daytrail.location

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.hmilyld.daytrail.DayTrailApplication
import com.hmilyld.daytrail.MainActivity
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.data.prefs.RecordingState
import com.hmilyld.daytrail.data.repo.todayKey
import com.hmilyld.daytrail.permission.Permissions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 记录服务。
 *
 * 采样模型是「手表式」的，只有一句话：
 * **注册一次定位订阅，系统每 N 分钟回调一个点，写库，连线。**
 *
 * 关键约束：
 * - `foregroundServiceType="location"`，Android 14+ 必须声明，否则 startForeground 抛异常
 * - Android 12+ 禁止后台启动前台服务，因此只能由用户点击或通知动作触发
 * - 服务用 START_STICKY，被系统杀掉后尽量恢复
 *
 * 为什么不再「每轮申请一次定位」（见 AGENTS.md 4.x）：
 * 反复 request + remove 会让 GNSS 每轮重新搜星，取不到点时一次要挂满 25–45 秒，
 * 而且失败后 15 秒就重试。改成一次注册、按间隔回调之后，耗电与间隔成正比，
 * 用户也能从设置页算出一天记多少点。
 */
class RecordingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var systemSource: SystemLocationSource
    private lateinit var recorder: TrackRecorder

    /** 采样节奏。只决定「下一次隔多久」，不再推断运动状态。 */
    private val tempo = SamplingTempo(SamplingProfiles.defaultTempo())

    private var loopJob: Job? = null
    private var profileJob: Job? = null
    private var placesJob: Job? = null
    private var sleepSettingJob: Job? = null
    private var motionJob: Job? = null

    /** 显著运动触发器。设备没有该传感器时只能靠每小时心跳兜底。 */
    private val motionGate by lazy { MotionGate(this) }

    /**
     * 定位结果的编排（转坐标系、过滤、节奏判定）。
     *
     * `recorder` 在 [onCreate] 里才赋值，所以这里必须 lazy：
     * 第一次使用发生在开始记录之后，那时 [recorder] 一定已经就绪。
     */
    private val processor by lazy { FixProcessor(recorder, tempo) { knownPlaces } }

    /**
     * 采样循环：一条常驻订阅，档位变了才重新注册。
     *
     * 循环本体在 [SamplingLoop] 里（可单测）；这里只把 Service 侧的依赖接进去。
     * 每次开始记录时重建——它的 `isRunning` 同时也是「是否正在记录」的判据。
     */
    private var samplingLoop: SamplingLoop? = null

    /**
     * 看门狗：权限/开关的持续检查，以及「很久没有新点位」的提示。
     *
     * 判定与节拍在 [RecordingWatchdog] 里（可单测）；这里只负责把结果落到
     * 界面状态与通知上。与 [samplingLoop] 同生命周期。
     */
    private var watchdog: RecordingWatchdog? = null

    private fun newSamplingLoop(): SamplingLoop =
        SamplingLoop(
            source = systemSource,
            scope = scope,
            nextIntervalMs = { tempo.intervalMs },
            onFix = { onFix(it) },
            onSubscribeFailure = { error ->
                log("subscribe", "定位订阅中断：${error.message}")
            },
        )

    private fun newWatchdog(): RecordingWatchdog =
        RecordingWatchdog(
            scope = scope,
            probeIssue = { currentIssue() },
            reportedIssue = { appContainer.recordingState.locationIssue.value },
            silentMs = { System.currentTimeMillis() - lastFixAtMs },
            sleeping = { tempo.tier == TempoTier.SLEEP },
            onIssueChanged = { issue ->
                appContainer.recordingState.setLocationIssue(issue)
                log("issue", issue?.name ?: "已恢复")
                if (issue != null) notify(getString(R.string.record_location_failed))
            },
            onSilence = { decision ->
                appContainer.recordingState.setFixStale(decision.markStale)
                if (decision.switchNotice) {
                    notify(getString(R.string.record_waiting_location))
                }
            },
        )

    /** 默认网络变化（WiFi ↔ 蜂窝）。用作「可能离开某栋楼」的免费线索。 */
    private val networkWatcher by lazy { NetworkWatcher(this) }

    /**
     * 共享的网络快照。
     *
     * 探针与停放判定都要用，但只能有一个 `NetworkCallback`——分别 collect
     * `snapshots()` 会注册两个，每次网络事件各唤醒应用一次。
     */
    private val networkSnapshots by lazy {
        networkWatcher
            .snapshots()
            .shareIn(scope, SharingStarted.WhileSubscribed(5_000L), replay = 1)
    }

    /**
     * 网络切换探针。三个护栏与判定在 [NetworkProbe] 里（可单测），
     * 这里只负责把 Service 侧的依赖接进去。
     */
    private var networkProbe: NetworkProbe? = null

    /** WiFi 停放判定（可单测）。状态由这里持有，Service 只执行动作。 */
    private val parkingPolicy = ParkingPolicy()

    /** 停放判定的采集器。连上与断开都在这里收口。 */
    private var parkingJob: Job? = null

    /**
     * 当前这段停放的开始时间与位置（进入停放时的最后已知位置）。
     *
     * `0L` / `null` 表示没有待收尾的停放。停放期间不采点，这段区间是停留与地点的
     * 唯一证据（见 `docs/wifi-parking.md`）。
     */
    private var parkingStartedAtMs = 0L
    private var parkingPoint: GeoPoint? = null

    private fun newNetworkProbe(): NetworkProbe =
        NetworkProbe(
            source = systemSource,
            tempo = tempo,
            knownPlaces = { knownPlaces },
            onFix = { onFix(it) },
            onSettled = { finishProbe() },
            log = ::log,
            parked = { appContainer.recordingState.parked.value },
        )

    /**
     * 已知地点（家、公司）的坐标。
     *
     * 只用于一件事：判断「是不是已经到目的地了」，到了就早点进休眠。
     * 后台持续订阅地点表，用户刚命名完也不需要重启记录。
     */
    @Volatile
    private var knownPlaces: List<GeoPoint> = emptyList()

    /** 上一次拿到位置的时间（wall clock）。用于判断是否长时间没有回调。 */
    private var lastFixAtMs = 0L

    /** 上一次发出去的通知文案。相同文案不重复 post，避免无谓唤醒。 */
    private var lastNotificationText: String? = null

    private val appContainer
        get() = (application as DayTrailApplication).container

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        systemSource = SystemLocationSource(this)
        recorder =
            TrackRecorder(
                repository = appContainer.trackRepository,
                scope = scope,
            )
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        when (intent?.action) {
            ACTION_START -> startRecording()
            ACTION_PAUSE -> pauseRecording()
            ACTION_STOP -> stopRecording()
            ACTION_RETRY -> retryRecording()
            else -> startRecording()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        // 从最近任务划掉不应中断记录（stopWithTask="false"）。
        // 但这是进程被系统清理前我们唯一还能拿到的回调：把缓冲落盘，
        // 缩小「最多 20 个点只在内存里」的窗口。
        scope.launch { runCatching { recorder.flush() } }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        cancelJobs()
        systemSource.release()
        appContainer.recordingState.setFixStale(false)
        appContainer.recordingState.update(RecordingState.IDLE)
        scope.cancel()
        super.onDestroy()
    }

    // ---- 记录控制 ----

    private fun startRecording() {
        // 判据是「采样循环是否在跑」：loopJob 只负责接线，函数体执行完就结束了，
        // 拿它判断会把「记录中」误判成「未记录」。
        if (samplingLoop?.isRunning == true) return

        // 新会话：清掉上一次的异常状态
        tempo.reset()
        parkingPolicy.reset()
        parkingStartedAtMs = 0L
        parkingPoint = null
        lastFixAtMs = System.currentTimeMillis()
        lastNotificationText = null
        appContainer.recordingState.setLocationIssue(null)
        appContainer.recordingState.setFixStale(false)
        appContainer.recordingState.setSleeping(false)
        appContainer.recordingState.setParked(false)
        appContainer.recordingState.update(RecordingState.RECORDING)
        log("service", "开始记录")
        startForegroundCompat(buildNotification(getString(R.string.record_starting)))

        // 权限或开关有问题时，采集无法进行。这类问题必须让用户去处理，
        // 而不是原地反复请求定位——那只会耗电且永远取不到。
        val issue = currentIssue()
        if (issue != null) {
            appContainer.recordingState.setLocationIssue(issue)
            Log.w(TAG, "无法开始采集：$issue")
            notify(getString(R.string.record_location_failed), ongoing = false)
            appContainer.recordingState.update(RecordingState.IDLE)
            // 保持通知可见，让离开应用的用户也能看到原因
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
            return
        }

        // 组件必须在下面被启动之前创建。上一次会话的实例已由 cancelJobs 停掉并置空。
        // 用局部变量启动而不是 `samplingLoop?.start()`：后者在漏赋值时会静默变成
        // no-op（整条记录链路不采点），而这一行编译期就不可能为空。
        val loop = newSamplingLoop()
        val dog = newWatchdog()
        samplingLoop = loop
        watchdog = dog

        loopJob =
            scope.launch {
                // 当前模式必须在循环开始前读：早期实现写死了省电档，
                // 用户在设置里选「高精度」完全没效果。
                applySamplingProfile(
                    appContainer.settingsStore.samplingProfiles
                        .first()
                        .selected,
                )
                // 记住「用户想记录」这件事，开机时据此提示恢复（不自动启动）
                appContainer.settingsStore.setRecordingIntent(true)
                observeSamplingProfiles()
                observePlaces()
                observeAutoSleep()
                startMotionWake()
                observeNetwork()
                observeParking()

                recorder.restoreLastPoint()
                recorder.startAutoFlush()
                loop.start()
                dog.start()
            }
    }

    /**
     * 应用采样模式。
     *
     * 只改 [SamplingTempo] 的 profile，不重建对象：降档计时与静止计时要保留，
     * 否则切模式会让「已经静止多久」重新计时。只比较三个间隔数值：
     * 改名字、改非当前模式或切到数值相同的模式都不触发重新订阅。
     */
    private fun applySamplingProfile(profile: SamplingProfile) {
        val next = profile.tempo
        if (tempo.profile == next) return
        val detail =
            "采样间隔切换：驾车 ${next.drivingMs / 1000}s / " +
                "移动 ${next.movingMs / 1000}s / 静止 ${next.stillMs / 1000}s"
        Log.d(TAG, detail)
        log("profile", detail)
        tempo.profile = next
        // 只换参数、不重建对象：降档计时必须保住（见上）。
        samplingLoop?.refresh()
    }

    /** 录制过程中切换模式或修改当前模式都要生效，不必等下一次开始记录。 */
    private fun observeSamplingProfiles() {
        profileJob?.cancel()
        profileJob =
            scope.launch {
                appContainer.settingsStore.samplingProfiles
                    .map { it.selected }
                    .distinctUntilChanged()
                    .collect { applySamplingProfile(it) }
            }
    }

    /** 地点表变了（新增、改名、删除）时立刻更新本地缓存。 */
    private fun observePlaces() {
        placesJob?.cancel()
        placesJob =
            scope.launch {
                appContainer.trackRepository.observePlaces().collect { summaries ->
                    knownPlaces =
                        summaries.map { summary ->
                            GeoPoint(summary.place.latitude, summary.place.longitude)
                        }
                }
            }
    }

    /** 「自动休眠」开关。关掉之后采样间隔只由速度决定。 */
    private fun observeAutoSleep() {
        sleepSettingJob?.cancel()
        sleepSettingJob =
            scope.launch {
                appContainer.settingsStore.autoSleep.collect { enabled ->
                    tempo.autoSleepEnabled = enabled
                }
            }
    }

    /**
     * 显著运动唤醒。
     *
     * 休眠（1 小时）和静止档（10 分钟）都会把间隔拉长，**两种都要处理**：
     * 早上出门时人还在静止档，如果只在休眠时响应传感器，下一次回调最坏要等
     * 10 分钟——实测 07:32 出发、07:43 才拿到下一个点，中间 6.4 公里整段丢失。
     *
     * 传感器一响就恢复节奏并主动补一个点；如果其实没动，降档的 5 分钟延迟
     * 会把它自然降回静止档。
     */
    private fun startMotionWake() {
        motionJob?.cancel()
        if (!motionGate.available) {
            Log.d(TAG, "设备没有显著运动传感器，只能靠每小时心跳兜底")
            log("motion", "设备没有显著运动传感器")
            return
        }
        motionJob =
            scope.launch {
                motionGate.events().collect {
                    val tier = tempo.tier
                    if (tier != TempoTier.SLEEP && tier != TempoTier.STILL) return@collect

                    Log.d(
                        TAG,
                        if (tier == TempoTier.SLEEP) "显著运动，退出休眠" else "显著运动，退出静止档",
                    )
                    log("motion", if (tier == TempoTier.SLEEP) "退出休眠" else "退出静止档")
                    val wasSleeping = tier == TempoTier.SLEEP
                    tempo.wake(System.currentTimeMillis())
                    if (wasSleeping) appContainer.recordingState.setSleeping(false)
                    samplingLoop?.refresh()
                    systemSource
                        .requestOnce(highAccuracy = true, timeoutMs = WAKE_FIX_TIMEOUT_MS)
                        ?.let { onFix(it) }
                    samplingLoop?.refresh()
                }
            }
    }

    /**
     * 网络切换探测。
     *
     * 三个护栏（稳定 60 秒才探、5 分钟内最多一次、只在静止/休眠档才探）与
     * 「还在原地只开守候窗口、真离开了才唤醒」的判定都在 [NetworkProbe] 里；
     * 这里只把 Service 侧的依赖接进去。
     */
    private fun observeNetwork() {
        val probe = networkProbe ?: newNetworkProbe().also { networkProbe = it }
        probe.start(
            scope = scope,
            events = networkSnapshots.map { it.transport }.distinctUntilChanged(),
            current = { networkWatcher.current() },
        )
    }

    /**
     * WiFi 停放。
     *
     * 判定在 [ParkingPolicy] 里（纯逻辑、有单测）；这里只把动作落到订阅、传感器、
     * 看门狗与通知上。用 `combine` 读开关，用户中途关掉时能立即解除停放。
     */
    private fun observeParking() {
        parkingJob?.cancel()
        parkingJob =
            scope.launch {
                combine(
                    networkSnapshots.map { it.wifi }.distinctUntilChanged(),
                    appContainer.settingsStore.parkOnWifi,
                ) { wifi, enabled -> wifi to enabled }
                    .collectLatest { (wifi, enabled) ->
                        // 暂停/停止后即使事件到达，也不该继续推进状态机。
                        if (appContainer.recordingState.state.value != RecordingState.RECORDING) {
                            return@collectLatest
                        }

                        val immediate =
                            parkingPolicy.observe(wifi, enabled, System.currentTimeMillis())
                        if (!enabled) {
                            // 关开关要立即解除，不能等稳定期。
                            if (immediate == ParkingAction.UNPARK) exitParking()
                            return@collectLatest
                        }

                        // 稳定期。WiFi 状态在流上只会变一次，所以「到点确认」必须由
                        // 这里 await 出来；否则 observe 永远不会被第二次调用，停放不会发生。
                        // 期间再有任何变化，collectLatest 会取消这里并重新计时。
                        delay(ParkingPolicy.SETTLE_MS)

                        if (appContainer.recordingState.state.value != RecordingState.RECORDING) {
                            return@collectLatest
                        }
                        when (parkingPolicy.settle(System.currentTimeMillis())) {
                            ParkingAction.NONE -> Unit
                            ParkingAction.PARK -> enterParking()
                            ParkingAction.UNPARK -> exitParking()
                        }
                    }
            }
    }

    /**
     * 进入停放：注销定位订阅与运动传感器，只留被动网络回调。
     *
     * 不能保留「一动就醒」：WiFi 覆盖内人本来就会拿着手机来回走，每次唤醒都要
     * 恢复订阅、补一个点、再降回去，比一直睡着更费电，还会留下一堆无意义的点。
     */
    private suspend fun enterParking() {
        // 停放期间不采点，进入时的最后位置就是这段时间唯一的位置证据。
        parkingStartedAtMs = System.currentTimeMillis()
        parkingPoint = appContainer.recordingState.lastFix.value

        // 先置位再悬挂订阅：flatMapLatest 的取消是异步的，队列里可能还有在途的点，
        // onFix 的守卫要能看到 parked = true。
        appContainer.recordingState.setParked(true)
        appContainer.recordingState.setSleeping(false)
        appContainer.recordingState.setFixStale(false)

        samplingLoop?.suspendUpdates()
        motionJob?.cancel()
        motionJob = null
        watchdog?.stop()
        watchdog = null
        tempo.forceStill()

        // 缓冲里最多攒 20 个点；停放后要等 60 秒自动刷盘，先落一次。
        // 取消必须原样抛出：被吞掉的话，停止记录后还会继续执行下面的 notify，
        // 把刚移除的停放通知重新挂回通知栏。
        try {
            recorder.flush()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "停放前落盘失败：${error.message}")
        }

        Log.d(TAG, "连接 WiFi，进入停放")
        log("parking", "连接 WiFi，暂停采样")
        notify(getString(R.string.record_parked))
    }

    /**
     * 解除停放。
     *
     * 顺序不能反：先恢复订阅会让它立刻回调一个点，探针再请求一个，两路并发；
     * 而且探针收尾里的 `refresh()` 在悬挂状态下是无效的。
     */
    private suspend fun exitParking() {
        appContainer.recordingState.setParked(false)
        appContainer.recordingState.setFixStale(false)
        // 把这段停放作为停留证据写入（不写轨迹点）；跨天会按日界拆开。
        recordParkingSpan()
        log("parking", "WiFi 断开，恢复采样")

        val issue = currentIssue()
        if (issue != null) {
            // 停放期间权限/定位开关被关掉：先不恢复订阅，等用户处理。
            appContainer.recordingState.setLocationIssue(issue)
            notify(getString(R.string.record_location_failed), ongoing = false)
            return
        }
        appContainer.recordingState.setLocationIssue(null)

        // 先开守候窗口：别在探针回来之前睡着。
        tempo.watch(System.currentTimeMillis())
        notify(getString(R.string.record_starting))

        // 出门的第一手判断交给探针；它会补一个点（AGENTS 4.48）。
        networkProbe?.probeNow()

        samplingLoop?.resumeUpdates()
        startMotionWake()
        watchdog = newWatchdog().also { it.start() }
    }

    /** 一段待写入的停放区间（进入位置 + 起止时间）。 */
    private data class PendingParkingSpan(
        val startMs: Long,
        val endMs: Long,
        val point: GeoPoint,
    )

    /** 收尾当前停放区间并写入。用于 `exitParking`。 */
    private suspend fun recordParkingSpan() {
        val span = takePendingParkingSpan() ?: return
        writeParkingSpan(span)
    }

    /**
     * 取出并清空待收尾的停放区间。
     *
     * 位置取进入停放时的最后已知位置（不出门时它就是所在的地点），不额外请求定位。
     * 没有位置（进入停放前一个点都没采到）或时长非正就返回 null。
     */
    private fun takePendingParkingSpan(): PendingParkingSpan? {
        val start = parkingStartedAtMs
        val point = parkingPoint
        parkingStartedAtMs = 0L
        parkingPoint = null
        if (start <= 0L || point == null) return null
        val end = System.currentTimeMillis()
        if (end <= start) return null
        return PendingParkingSpan(start, end, point)
    }

    /**
     * 写库失败不能影响恢复采样：只记日志。
     *
     * 取消要原样抛出——`pauseRecording` / `stopRecording` 在应用级 scope 里调用它，
     * 被吞掉会让 `finish()` 与收尾顺序错乱。
     */
    private suspend fun writeParkingSpan(span: PendingParkingSpan) {
        try {
            appContainer.trackRepository.addParkingSpan(span.startMs, span.endMs, span.point)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "停放区间写入失败：${error.message}")
        }
    }

    /**
     * 探针之后的收尾。
     *
     * `onFix` 可能刚把通知改成「已休眠」，而 `watch()` 又把档位拉回静止档；
     * 不刷新的话通知会停在错误的文案上，最长持续到下一个采样点（10 分钟）。
     */
    private suspend fun finishProbe() {
        appContainer.recordingState.setSleeping(false)
        samplingLoop?.refresh()
        updateNotification()
    }

    private fun pauseRecording() {
        // 停放中暂停：先把这段停放收尾（停车证据），否则直接 cancelJobs 会把它丢掉。
        val span = takePendingParkingSpan()
        cancelJobs()
        recorder.stopAutoFlush()
        log("service", "暂停")
        appContainer.recordingState.update(RecordingState.PAUSED)
        appContainer.recordingState.setParked(false)
        appContainer.recordingState.setLocationIssue(null)
        appContainer.recordingState.setFixStale(false)
        scope.launch {
            recorder.finish()
            span?.let { writeParkingSpan(it) }
        }
        notify(getString(R.string.record_paused_status))
    }

    /** 定位异常后的手动重试。重置状态并重新开始采集。 */
    private fun retryRecording() {
        Log.d(TAG, "用户手动重试定位")
        // 采集循环还在跑时 startRecording 会直接返回，所以必须先停掉旧任务。
        // 否则「录制途中被关掉定位」这种情况，点重试等于没点。
        cancelJobs()
        appContainer.recordingState.setLocationIssue(null)
        startRecording()
    }

    private fun stopRecording() {
        // 停放中停止：先把这段停放收尾（停车证据）。
        val span = takePendingParkingSpan()
        cancelJobs()
        recorder.stopAutoFlush()
        log("service", "停止记录")
        scope.launch {
            recorder.finish()
            span?.let { writeParkingSpan(it) }
            appContainer.settingsStore.setRecordingIntent(false)
            appContainer.recordingState.setFixStale(false)
            appContainer.recordingState.setParked(false)
            appContainer.recordingState.update(RecordingState.IDLE)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun cancelJobs() {
        // 三个独立组件先停：它们各自持有自己的 job，不在 loopJob 之下。
        // 漏停 networkProbe 的话，暂停后它仍会在网络切换时请求定位、并刷新通知文案。
        samplingLoop?.stop()
        watchdog?.stop()
        networkProbe?.stop()
        parkingJob?.cancel()
        samplingLoop = null
        watchdog = null
        networkProbe = null
        parkingJob = null
        // 下一次记录会话不能继承这一次的停放状态。
        parkingPolicy.reset()
        loopJob?.cancel()
        loopJob = null
        profileJob?.cancel()
        profileJob = null
        placesJob?.cancel()
        placesJob = null
        sleepSettingJob?.cancel()
        sleepSettingJob = null
        motionJob?.cancel()
        motionJob = null
    }

    // ---- 采样 ----

    /**
     * 处理一个定位结果。
     *
     * 编排本体在 [FixProcessor]（纯逻辑、有单测）；这里只做 Android 侧的事：
     * 写诊断日志、刷新休眠状态、把位置交给地图圆点、更新通知。
     */
    private suspend fun onFix(fix: LocationFix) {
        // 停放中到达的点（在途回调、探针残影）一律丢弃：不入库、不改档位。
        // 必须放在 processor 之前——它已经写库并更新节奏了。
        if (appContainer.recordingState.parked.value) return

        val outcome = processor.onFix(fix) ?: return
        lastFixAtMs = System.currentTimeMillis()

        if (outcome.tierChanged) {
            log(
                "tier",
                "${outcome.previousTier}→${outcome.tier} " +
                    "速度=${String.format(Locale.US, "%.1f", outcome.speedMps)}m/s " +
                    "在已知地点=${outcome.insideKnownPlace}",
            )
        }
        syncSleepState()

        // 地图上的位置圆点跟着这条路走，不再自己轮询定位
        appContainer.recordingState.setLastFix(outcome.point, fix.timestampMs)
        appContainer.recordingState.setFixStale(false)

        // 休眠中不要用「已记录 N 分钟」覆盖休眠文案，否则用户看不出它在省电
        if (outcome.accepted && outcome.tier != TempoTier.SLEEP) {
            updateNotification()
        }
    }

    /** 休眠状态变化时更新界面与通知。 */
    private fun syncSleepState() {
        val sleeping = tempo.tier == TempoTier.SLEEP
        if (appContainer.recordingState.sleeping.value == sleeping) return

        appContainer.recordingState.setSleeping(sleeping)
        appContainer.recordingState.setFixStale(false)
        if (sleeping) {
            Log.d(TAG, "进入休眠：采样间隔固定 ${SamplingTempo.SLEEP_INTERVAL_MS / 60_000} 分钟")
            notify(getString(R.string.record_sleeping))
        }
    }

    /** 判断采集是否根本无法进行。只有权限与定位开关算，信号差不在此列。 */
    private fun currentIssue(): LocationFailureReason? =
        when {
            !Permissions.hasAnyLocation(this) -> LocationFailureReason.PERMISSION_DENIED
            !Permissions.isLocationServiceEnabled(this) -> LocationFailureReason.LOCATION_DISABLED
            !systemSource.hasAnyProvider() -> LocationFailureReason.LOCATION_DISABLED
            else -> null
        }

    // ---- 通知 ----

    /** 写一条诊断日志。失败不影响记录主流程。 */
    private fun log(
        category: String,
        detail: String,
    ) {
        scope.launch { appContainer.diagnosticLog.record(category, detail) }
    }

    /**
     * 刷新通知文案。
     *
     * 用当天的「累积移动 + 静止时长」而不是「距离首个点过了多久」：
     * 后者会把两次记录之间的空档也算进去——早上记完、傍晚再记，
     * 通知会显示「已记录 8 小时」，明显不对。
     */
    private suspend fun updateNotification() {
        val day = appContainer.trackRepository.observeDay(todayKey()).first()
        val minutes = ((day?.movingMillis ?: 0L) + (day?.stoppedMillis ?: 0L)) / 60_000
        val points = day?.pointCount ?: 0
        notify(getString(R.string.record_elapsed, minutes, points))
    }

    /** 文案相同就不重复 post。通知刷屏既吵也费电。 */
    private fun notify(
        text: String,
        ongoing: Boolean = true,
    ) {
        if (text == lastNotificationText) return
        lastNotificationText = text
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(text, ongoing))
    }

    private fun buildNotification(
        statusText: String,
        ongoing: Boolean = true,
    ): Notification {
        val openApp =
            PendingIntent.getActivity(
                this,
                0,
                // singleTask 已经保证只有一个实例，这两个 flag 是第二道保险：
                // 即使有人把 launchMode 改回去，也不会再压出一个新实例来抢地图。
                Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val issue = appContainer.recordingState.locationIssue.value
        val isRecording = appContainer.recordingState.state.value == RecordingState.RECORDING

        // 定位异常时主操作变成「重试」，而不是「暂停」——
        // 此时采集已经停了，暂停没有意义。
        val actionIntent =
            when {
                issue != null -> ACTION_RETRY
                isRecording -> ACTION_PAUSE
                else -> ACTION_START
            }
        val actionLabel =
            when {
                issue != null -> getString(R.string.action_retry)
                isRecording -> getString(R.string.today_action_pause)
                else -> getString(R.string.today_action_start)
            }

        val actionPending =
            PendingIntent.getService(
                this,
                1,
                Intent(this, RecordingService::class.java).setAction(actionIntent),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val stopPending =
            PendingIntent.getService(
                this,
                2,
                Intent(this, RecordingService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusText)
            .setSmallIcon(R.drawable.ic_stat_track)
            .setContentIntent(openApp)
            .setOngoing(ongoing)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, actionLabel, actionPending)
            .addAction(0, getString(R.string.today_action_stop), stopPending)
            .build()
    }

    private fun startForegroundCompat(notification: Notification) {
        // minSdk 31，foregroundServiceType 参数一定可用，无需版本分支
        startForeground(
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
        )
    }

    private fun createNotificationChannel() {
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_recording),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_recording_desc)
                setShowBadge(false)
            }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        private const val TAG = "RecordingService"
        const val CHANNEL_ID = "recording"
        private const val NOTIFICATION_ID = 1001

        /**
         * 会话首个点的等待上限。
         *
         * GPS 冷启动要搜星，通常 30–60 秒。这一次给足，之后完全交给订阅，
         * 不再有「一轮一轮超时」的问题。
         */
        private const val INITIAL_FIX_TIMEOUT_MS = 45_000L

        /** 休眠被运动唤醒后，主动补一个点的等待上限。 */
        private const val WAKE_FIX_TIMEOUT_MS = 20_000L

        /** 网络切换后等多久确认「新网络稳定」，过滤电梯、地库里的反复掉线。 */
        private const val NETWORK_SETTLE_MS = 60_000L

        /** 两次网络探针之间的最短间隔。 */
        private const val NETWORK_PROBE_COOLDOWN_MS = 5 * 60_000L

        /** 网络探针的定位超时。拿不到就进入守候窗口，不重试。 */
        private const val NETWORK_PROBE_TIMEOUT_MS = 20_000L

        /** 看门狗轮询间隔。 */
        private const val WATCHDOG_TICK_MS = 60_000L

        /** 休眠期间的看门狗间隔。此时没有新点属于预期，不需要分钟级检测。 */
        private const val WATCHDOG_SLEEP_TICK_MS = 5 * 60_000L

        const val ACTION_START = "com.hmilyld.daytrail.action.START"
        const val ACTION_PAUSE = "com.hmilyld.daytrail.action.PAUSE"
        const val ACTION_STOP = "com.hmilyld.daytrail.action.STOP"
        const val ACTION_RETRY = "com.hmilyld.daytrail.action.RETRY"

        fun start(context: Context) {
            context.startForegroundService(
                Intent(context, RecordingService::class.java).setAction(ACTION_START),
            )
        }

        fun pause(context: Context) {
            context.startService(
                Intent(context, RecordingService::class.java).setAction(ACTION_PAUSE),
            )
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, RecordingService::class.java).setAction(ACTION_STOP),
            )
        }

        /** 定位异常后的手动重试。 */
        fun retry(context: Context) {
            context.startService(
                Intent(context, RecordingService::class.java).setAction(ACTION_RETRY),
            )
        }
    }
}
