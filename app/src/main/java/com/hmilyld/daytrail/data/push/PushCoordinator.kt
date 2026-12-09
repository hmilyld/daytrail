package com.hmilyld.daytrail.data.push

import android.content.Context
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.core.DateLabels
import com.hmilyld.daytrail.core.DayKeys
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.core.distanceMeters
import com.hmilyld.daytrail.data.db.dao.PlaceSummary
import com.hmilyld.daytrail.data.db.entity.PlaceRole
import com.hmilyld.daytrail.data.diagnostics.DiagnosticLog
import com.hmilyld.daytrail.data.geocode.ReverseGeocodeClient
import com.hmilyld.daytrail.data.prefs.RecordingState
import com.hmilyld.daytrail.data.repo.TrackRepository
import com.hmilyld.daytrail.data.route.DrivingRouteClient
import com.hmilyld.daytrail.domain.EtaEstimator
import com.hmilyld.daytrail.domain.PushComposer
import com.hmilyld.daytrail.domain.PushMessageBuilder
import com.hmilyld.daytrail.domain.PushPlaceRef
import com.hmilyld.daytrail.domain.PushPlaces
import com.hmilyld.daytrail.domain.PushTexts
import com.hmilyld.daytrail.domain.PushVariables
import com.hmilyld.daytrail.domain.RouteEstimate
import com.hmilyld.daytrail.location.LocationSource
import com.hmilyld.daytrail.location.RecordingStateHolder
import com.hmilyld.daytrail.location.toGcj02
import com.hmilyld.daytrail.permission.Permissions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.coroutineContext

/**
 * 手动推送的编排器。
 *
 * 挂在应用容器上（同 [com.hmilyld.daytrail.data.backup.BackupCoordinator]）：
 * 发送不能绑在某个页面的生命周期上，旋转屏幕不该把已经发出去的请求丢掉。
 *
 * 职责只有四件事：
 * 1. 取一个**新鲜**的位置（记录中跟随服务，否则自己请求一次）
 * 2. 把位置/地点/距离/ETA 翻译成模板变量
 * 3. 并发发到所有可用通道
 * 4. 把结果翻译成人话，写一条诊断日志
 *
 * 所有失败都必须**当场可见**：这是「报平安」，静默失败比发不出去更伤人。
 */
class PushCoordinator(
    private val context: Context,
    private val store: PushStore,
    private val dispatcher: PushDispatcher,
    private val location: LocationSource,
    private val recordingState: RecordingStateHolder,
    private val repository: TrackRepository,
    private val geocoder: ReverseGeocodeClient,
    private val routeClient: DrivingRouteClient,
    private val log: DiagnosticLog,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** 发送面板的状态。 */
    sealed interface State {
        data object Idle : State

        /** 正在取位置 / 反向查地名。界面显示「正在获取位置…」。 */
        data class Locating(
            val templateId: String,
        ) : State

        data class Ready(
            val draft: Draft,
        ) : State

        data class Sending(
            val draft: Draft,
        ) : State
    }

    /** 一条可编辑的草稿。正文在界面上可以直接改，改完发出去的就是改后的。 */
    data class Draft(
        val templateId: String,
        val title: String,
        val body: String,
        /** 「位置是 08:12 的」「没有取到位置」这类提示，null 表示位置是新鲜的。 */
        val locationNote: String?,
        val point: GeoPoint?,
        val mapUrl: String?,
        val sentAtMs: Long,
        val channels: List<PushChannel>,
        /**
         * 消息级变量（地点、距离、ETA…）。
         *
         * 自定义请求体要用它，而 `{正文}` 必须取**用户改过之后**的正文，
         * 所以这里存变量、发送时再拼标题与正文。
         */
        val values: Map<String, String> = emptyMap(),
    )

    /** 一次发送的结果。失败原因已经本地化并脱敏。 */
    data class Summary(
        val sent: List<String>,
        val failures: List<Failure>,
    ) {
        data class Failure(
            val channel: String,
            val reason: String,
        )

        /** 一个都没发出去。界面要给「重试」，不能只说一句失败。 */
        val nothingSent: Boolean get() = sent.isEmpty() && failures.isNotEmpty()
    }

    private data class ResolvedFix(
        val point: GeoPoint,
        val timeMs: Long,
    )

    private data class Attempt(
        val payload: PushPayload,
        val channels: List<PushChannel>,
    )

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _events = MutableSharedFlow<Summary>(extraBufferCapacity = 4)

    /** 一次性的发送结果，界面拿它弹 Snackbar。 */
    val events: SharedFlow<Summary> = _events.asSharedFlow()

    private var prepareJob: Job? = null
    private var lastSentAtMs = 0L
    private var lastTemplateId: String? = null
    private var lastAttempt: Attempt? = null

    /** 打开发送面板：取位置、渲染模板。重复点击同一个模板不会重复触发。 */
    fun start(
        templateId: String,
        review: Boolean,
    ) {
        if (_state.value is State.Locating || _state.value is State.Sending) return
        prepareJob?.cancel()
        prepareJob =
            scope.launch {
                try {
                    prepare(templateId, review)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // 读配置、取位置、查地名都可能抛。兜住：不能因为一次推送把进程带走，
                    // 也不能让状态卡在 Locating。
                    reportFailure(context.getString(R.string.push_prepare_failed))
                }
            }
    }

    /** 用户在面板里改了正文。 */
    fun updateBody(text: String) {
        val ready = _state.value as? State.Ready ?: return
        _state.value = State.Ready(ready.draft.copy(body = text))
    }

    /** 发送当前草稿。同一模板 5 秒内只发一次，避免连点发两条。 */
    fun send() {
        val draft = (_state.value as? State.Ready)?.draft ?: return
        val now = clock()
        val duplicated = lastTemplateId == draft.templateId && now - lastSentAtMs < DEDUP_MS
        if (duplicated) return
        lastSentAtMs = now
        lastTemplateId = draft.templateId
        dispatch(draft)
    }

    /** 失败后的「重试」。绕过 5 秒去重，但发的还是上一次的内容。 */
    fun retry() {
        val attempt = lastAttempt ?: return
        if (_state.value is State.Sending) return
        dispatch(attempt)
    }

    /** 给某个通道发一条测试消息。设置页用它验证地址与密钥是否正确。 */
    suspend fun test(channel: PushChannel): PushOutcome {
        val title = context.getString(R.string.push_test_title)
        val body = context.getString(R.string.push_test_body)
        val payload =
            PushPayload(
                title = title,
                body = body,
                sentAtMs = clock(),
                values =
                    mapOf(
                        PushVariables.TITLE to title,
                        PushVariables.BODY to body,
                    ),
            )
        return dispatcher
            .send(listOf(channel), payload)
            .firstOrNull()
            ?.outcome
            ?: PushOutcome.Failed(PushFailureKind.INVALID_CONFIG)
    }

    /** 失败原因转成人话。设置页的测试发送与正式发送共用一套。 */
    fun describeFailure(outcome: PushOutcome): String =
        when (outcome) {
            PushOutcome.Sent -> ""
            is PushOutcome.Failed -> describe(outcome.kind, outcome.code)
        }

    fun dismiss() {
        if (_state.value is State.Sending) return
        prepareJob?.cancel()
        _state.value = State.Idle
    }

    private suspend fun prepare(
        templateId: String,
        review: Boolean,
    ) {
        val config = store.current()
        val template = config.templates.firstOrNull { it.id == templateId }
        if (template == null) {
            // 快捷消息被删掉了但卡片还在：不能点了没反应
            reportFailure(context.getString(R.string.push_template_missing))
            return
        }
        val channels = config.channels.filter { it.enabled && it.complete }
        if (channels.isEmpty()) {
            reportFailure(context.getString(R.string.push_no_channel))
            return
        }

        _state.value = State.Locating(templateId)

        val now = clock()
        val places = repository.observePlaces().first().toPushPlaceRefs()
        // 「家」是地点表上的角色，不再在推送配置里单独存一份 id
        val homePlaceId =
            repository
                .observePlaceByRole(PlaceRole.HOME)
                .first()
                ?.place
                ?.id
        val fix = resolveFix(now)
        val day = repository.observeDay(DayKeys.of(now)).first()

        // 模板里没有距离/分钟/到达/行程时不必调路径规划：省一次配额，也省几秒
        val needsTrip =
            PushVariables.needsTrip(
                listOf(template.title, template.body) + channels.map { it.bodyTemplate },
            )
        // 地名与路线互不依赖，并发取：最坏情况少等一截（两者各自还有超时）
        val (label, route) =
            coroutineScope {
                val routeJob =
                    if (needsTrip) {
                        async {
                            resolveRoute(
                                fix?.point,
                                PushPlaces.byId(places, homePlaceId)?.point,
                            )
                        }
                    } else {
                        null
                    }
                val resolvedLabel = resolveLabel(fix?.point, places)
                resolvedLabel to routeJob?.await()
            }
        val mapUrl = fix?.point?.let { AmapLink.marker(it, label) }

        val resolved =
            PushMessageBuilder.context(
                point = fix?.point,
                fixTimeMs = fix?.timeMs,
                places = places,
                homePlaceId = homePlaceId,
                todayDistanceMeters = day?.distanceMeters ?: 0.0,
                todayMovingMillis = day?.movingMillis ?: 0L,
                nowMs = now,
                mapUrl = mapUrl,
                route = route,
            )
        // 逆地理编码出来的名字不在地点表里，要单独盖回去
        val contextWithName = if (label != null) resolved.copy(placeLabel = label) else resolved
        val composed =
            PushComposer.compose(template.title, template.body, contextWithName, texts())

        val draft =
            Draft(
                templateId = template.id,
                title = composed.title,
                body = composed.body,
                locationNote = locationNote(fix, now),
                point = fix?.point,
                mapUrl = mapUrl,
                sentAtMs = now,
                channels = channels,
                values = PushComposer.values(contextWithName, texts()),
            )

        // 用户可能在上面的网络请求期间点了取消。cancel() 只在挂起点生效，
        // 尾段没有挂起点，所以这里显式检查一次，别把面板又顶回来。
        coroutineContext.ensureActive()
        _state.value = State.Ready(draft)

        if (!review) {
            // 「一键」的默认路径：不停在面板上，直接发。
            coroutineContext.ensureActive()
            dispatch(draft)
            lastSentAtMs = clock()
            lastTemplateId = template.id
        }
    }

    /**
     * 取一个尽量新鲜的位置。
     *
     * 记录中跟随 `RecordingStateHolder.lastFix`，**不另开一条定位链路**：
     * 两条链路会让「地图上的圆点」和「推出去的位置」对不上（见 AGENTS 4.19）。
     * 但只在点够新（5 分钟内）时才直接用——省电档下一个点可能是十分钟前的。
     */
    private suspend fun resolveFix(nowMs: Long): ResolvedFix? {
        val recording = recordingState.state.value == RecordingState.RECORDING
        val remembered =
            recordingState.lastFix.value?.let { point ->
                ResolvedFix(point, recordingState.lastFixAtMs.value)
            }
        if (recording && remembered != null && nowMs - remembered.timeMs <= FRESH_FIX_MS) {
            return remembered
        }
        // 没有定位权限时不要去请求：requestOnce 会抛 SecurityException。
        if (!Permissions.hasAnyLocation(context)) return remembered

        val fresh = location.requestOnce(highAccuracy = false, timeoutMs = LOCATE_TIMEOUT_MS)
        if (fresh != null) return ResolvedFix(fresh.toGcj02(), fresh.timestampMs)
        return remembered
    }

    /**
     * 取一次驾车路线。
     *
     * 只在用户点快捷通知时调用；失败、没配 Key、或者本来就很近时返回 null，
     * 由调用方退回直线估算。**不能因为这一次请求失败就不发消息。**
     */
    private suspend fun resolveRoute(
        origin: GeoPoint?,
        destination: GeoPoint?,
    ): RouteEstimate? {
        if (origin == null || destination == null) return null
        if (!routeClient.configured) return null
        // 太近就不查了：文案本来就是「就在家附近」，查一次路网纯属浪费配额
        if (distanceMeters(origin, destination) < EtaEstimator.NEAR_METERS) return null
        return withTimeoutOrNull(ROUTE_TIMEOUT_MS) {
            routeClient.route(origin, destination)
        }?.getOrNull()
    }

    /** 先在已知地点里找名字（零网络），找不到才查一次高德。 */
    private suspend fun resolveLabel(
        point: GeoPoint?,
        places: List<PushPlaceRef>,
    ): String? {
        if (point == null) return null
        val known = PushPlaces.nearest(point, places)?.label?.takeIf { it.isNotBlank() }
        if (known != null) return known
        if (!geocoder.configured) return null
        val result = withTimeoutOrNull(GEOCODE_TIMEOUT_MS) { geocoder.lookup(point) }
        return result?.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun locationNote(
        fix: ResolvedFix?,
        nowMs: Long,
    ): String? =
        when {
            fix == null -> context.getString(R.string.push_location_missing)
            nowMs - fix.timeMs > FRESH_FIX_MS ->
                context.getString(R.string.push_location_old, DateLabels.time(fix.timeMs))
            else -> null
        }

    private fun dispatch(draft: Draft) {
        _state.value = State.Sending(draft)
        dispatch(
            Attempt(
                payload =
                    PushPayload(
                        title = draft.title,
                        body = draft.body,
                        mapUrl = draft.mapUrl,
                        latitude = draft.point?.latitude,
                        longitude = draft.point?.longitude,
                        sentAtMs = draft.sentAtMs,
                        // `{正文}` 必须跟着用户在面板上的编辑走，所以在这里拼，不在预览时拼
                        values =
                            draft.values +
                                mapOf(
                                    PushVariables.TITLE to draft.title,
                                    PushVariables.BODY to draft.body,
                                ),
                    ),
                channels = draft.channels,
            ),
        )
    }

    private fun dispatch(attempt: Attempt) {
        lastAttempt = attempt
        scope.launch {
            try {
                val deliveries = dispatcher.send(attempt.channels, attempt.payload)
                val sent = mutableListOf<String>()
                val failures = mutableListOf<Summary.Failure>()
                deliveries.forEach { delivery ->
                    when (val outcome = delivery.outcome) {
                        PushOutcome.Sent -> {
                            sent += delivery.channel.name
                            recordSafely(delivery, attempt.payload, true, "")
                        }

                        is PushOutcome.Failed -> {
                            val reason = describe(outcome.kind, outcome.code)
                            failures += Summary.Failure(delivery.channel.name, reason)
                            recordSafely(delivery, attempt.payload, false, reason)
                        }
                    }
                }
                // 只记通道名、host 与结果：正文里有坐标，日志里不再存一份
                log.record(
                    "push",
                    buildString {
                        append("${attempt.channels.size} 个通道，成功 ${sent.size}")
                        failures.forEach { append("；${it.channel} 失败：${it.reason}") }
                    },
                )
                _state.value = State.Idle
                _events.emit(Summary(sent, failures))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // 传输层抛了没接住的异常时也要有结果：不能把状态卡在 Sending
                // （那样 start()/send() 全被挡住），更不能让进程崩在「报平安」这一刻。
                reportFailure(context.getString(R.string.push_send_failed))
            }
        }
    }

    /**
     * 记一条发送结果。
     *
     * 写盘失败不能影响这次发送本身——消息可能已经发出去了，
     * 只是「最近发送」里少一条。
     */
    private suspend fun recordSafely(
        delivery: PushDelivery,
        payload: PushPayload,
        ok: Boolean,
        detail: String,
    ) {
        try {
            store.appendRecord(recordOf(delivery, payload, ok, detail))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // 忽略：发送结果以本次会话的 Snackbar 为准
        }
    }

    /** 一次失败的结果，走和正常发送相同的 Snackbar 通道。 */
    private fun reportFailure(reason: String) {
        _state.value = State.Idle
        _events.tryEmit(
            Summary(
                sent = emptyList(),
                failures = listOf(Summary.Failure(channel = "", reason = reason)),
            ),
        )
    }

    private fun recordOf(
        delivery: PushDelivery,
        payload: PushPayload,
        ok: Boolean,
        detail: String,
    ): PushRecord =
        PushRecord(
            atMs = clock(),
            title = payload.title,
            body = payload.body,
            channelName = delivery.channel.name,
            ok = ok,
            detail = detail,
        )

    private fun describe(
        kind: PushFailureKind,
        code: Int?,
    ): String =
        when (kind) {
            PushFailureKind.TIMEOUT -> context.getString(R.string.push_error_timeout)
            PushFailureKind.NETWORK -> context.getString(R.string.push_error_network)
            PushFailureKind.HTTP_STATUS ->
                context.getString(R.string.push_error_http, code ?: 0)
            PushFailureKind.INVALID_CONFIG -> context.getString(R.string.push_error_config)
        }

    private fun texts(): PushTexts =
        PushTexts(
            tripNear = context.getString(R.string.push_trip_near),
            tripWithEta = context.getString(R.string.push_trip_with_eta),
            tripWithoutEta = context.getString(R.string.push_trip_without_eta),
            etaSuffix = context.getString(R.string.push_trip_eta_suffix),
        )

    private companion object {
        /** 自己请求一次定位的超时。用户就站在屏幕前，超过这个时间不如先发文字。 */
        const val LOCATE_TIMEOUT_MS = 8_000L

        /** 逆地理编码的超时。查不到名字不影响发送。 */
        const val GEOCODE_TIMEOUT_MS = 5_000L

        /** 路径规划的超时。超时就退回直线估算，不能让用户干等。 */
        const val ROUTE_TIMEOUT_MS = 4_000L

        /** 超过这个时间的位置要如实标注「是几点几分的位置」。 */
        const val FRESH_FIX_MS = 5L * 60 * 1000

        /** 同一模板的连点保护。 */
        const val DEDUP_MS = 5_000L
    }
}

/** 地点实体 → 推送用的最小引用。隐藏（删除）的地点不参与匹配。 */
internal fun List<PlaceSummary>.toPushPlaceRefs(): List<PushPlaceRef> =
    filterNot { it.place.suppressed }.map { summary ->
        val place = summary.place
        PushPlaceRef(
            id = place.id,
            label = place.label,
            point = GeoPoint(place.latitude, place.longitude),
            radiusMeters = place.radiusMeters,
        )
    }
