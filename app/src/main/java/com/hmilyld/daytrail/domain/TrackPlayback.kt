package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.GeoPoint
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/** 回放用的一个原始采样点。必须由调用方按时间升序、精度过滤后传入。 */
data class PlaybackSample(
    val tsMs: Long,
    val point: GeoPoint,
)

/** 回放用的数据缺失区间。[startMs] 与 [endMs] 是断点前后的两个采样点时间。 */
data class PlaybackGap(
    val startMs: Long,
    val endMs: Long,
)

/** 一段连续数据。端点就是段内首末采样点的时间。 */
data class PlaybackSpan(
    val startMs: Long,
    val endMs: Long,
    val samples: List<PlaybackSample>,
)

/** 某一时刻回放指针的位置。 */
data class PlaybackFrame(
    val point: GeoPoint,
    val tsMs: Long,
    val spanIndex: Int,
    /** 正停在「数据缺失」的停顿上。界面据此显示提示，不把它当成真实轨迹。 */
    val inGap: Boolean,
    /** 正处在停留时间窗内：指针固定在锚点上不动，界面要说明这不是卡住。 */
    val inStay: Boolean = false,
    /**
     * 正停在一次被跳过的停留上，这是被跳过的那段真实时长（毫秒）。
     *
     * 0 表示不是停留停顿。界面用它显示「停留 · 已跳过 2h14m」，
     * 否则用户看到钟点突然往前跳会以为回放坏了。
     */
    val skippedStayMs: Long = 0L,
)

/** 时间轴上的一个片段。时长已经是**墙上时间**，倍速已经折算进去。 */
sealed interface PlaybackPart {
    val startMs: Long
    val durationMs: Long
}

internal data class PlaybackSpanPart(
    override val startMs: Long,
    override val durationMs: Long,
    val span: PlaybackSpan,
    val spanIndex: Int,
    val stays: List<StaySegment> = emptyList(),
) : PlaybackPart

internal data class PlaybackGapPart(
    override val startMs: Long,
    override val durationMs: Long,
    val anchor: GeoPoint,
    val tsMs: Long,
    val spanIndex: Int,
) : PlaybackPart

/**
 * 一段被跳过的停留。
 *
 * **不按真实时长占用时间轴**：人一天里大半时间在停留，按真实时长播会把
 * 移动段压成几秒钟（见 TrackPlayback 的类注释）。这里只停
 * [TrackPlayback.STAY_PAUSE_MS]，并把真实时长交给界面显示。
 */
internal data class PlaybackStayPart(
    override val startMs: Long,
    override val durationMs: Long,
    val anchor: GeoPoint,
    /** 到达停留的时间：钟点停在这一刻，然后往前跳到离开之后。 */
    val tsMs: Long,
    /** 被跳过的真实时长。 */
    val stayMs: Long,
    val spanIndex: Int,
) : PlaybackPart

/**
 * 段与段之间要插的一个停顿。
 *
 * [stay] 非空表示这里是一段停留（只停 [TrackPlayback.STAY_PAUSE_MS]），
 * 为空表示是数据缺失（停 [TrackPlayback.GAP_PAUSE_MS]）。
 *
 * [slot] 是「插在第几段之前」，等于段数时表示插在末尾；
 * [atMs] 只用于同一个 slot 里排序（先断点后停留，与时间顺序一致）。
 */
internal data class PlaybackHold(
    val slot: Int,
    val atMs: Long,
    val stay: StaySegment? = null,
) {
    val durationMs: Long
        get() = if (stay == null) TrackPlayback.GAP_PAUSE_MS else TrackPlayback.STAY_PAUSE_MS
}

/**
 * 回放时间轴。总时长 = 各段真实时长 / 倍速 + 段间固定停顿。
 *
 * 对外只暴露 [durationMs] 与 [frameAt]；引擎按墙上时间推进 elapsed 即可，
 * 倍速已经在构建时折算好，调用方不需要再乘一次。
 */
class PlaybackTimeline internal constructor(
    val durationMs: Long,
    private val parts: List<PlaybackPart>,
) {
    /** elapsed 超出范围时停在最后一帧，负时间按 0 处理。 */
    fun frameAt(elapsedMs: Long): PlaybackFrame? {
        val last = parts.lastOrNull() ?: return null
        val elapsed = elapsedMs.coerceAtLeast(0L)
        if (elapsed >= durationMs) return frameAtEnd(last)

        val part = parts.first { elapsed < it.startMs + it.durationMs }
        return when (part) {
            is PlaybackGapPart ->
                PlaybackFrame(part.anchor, part.tsMs, part.spanIndex, inGap = true)
            is PlaybackStayPart ->
                PlaybackFrame(
                    part.anchor,
                    part.tsMs,
                    part.spanIndex,
                    inGap = false,
                    inStay = true,
                    skippedStayMs = part.stayMs,
                )
            is PlaybackSpanPart -> frameInSpan(part, elapsed)
        }
    }

    private fun frameAtEnd(part: PlaybackPart): PlaybackFrame =
        when (part) {
            is PlaybackSpanPart -> {
                // 播完必须停在最后一个真实采样点，不能停在它前一毫秒的插值位置。
                val last = part.span.samples.last()
                PlaybackFrame(last.point, last.tsMs, part.spanIndex, inGap = false)
            }
            is PlaybackStayPart ->
                PlaybackFrame(
                    part.anchor,
                    part.tsMs,
                    part.spanIndex,
                    inGap = false,
                    inStay = true,
                    skippedStayMs = part.stayMs,
                )
            is PlaybackGapPart ->
                PlaybackFrame(part.anchor, part.tsMs, part.spanIndex, inGap = true)
        }

    /** 段内按真实时间线性插值；坐标在相邻两个采样点之间按时间比例取点。 */
    private fun frameInSpan(
        part: PlaybackSpanPart,
        elapsed: Long,
    ): PlaybackFrame {
        val samples = part.span.samples
        if (samples.size == 1) {
            val only = samples[0]
            return PlaybackFrame(
                only.point,
                only.tsMs,
                part.spanIndex,
                inGap = false,
                inStay = part.stays.any { only.tsMs in it.startMs..it.endMs },
            )
        }

        val fraction =
            ((elapsed - part.startMs).toDouble() / part.durationMs).coerceIn(0.0, 1.0)
        val realMs = (part.span.endMs - part.span.startMs).coerceAtLeast(0L)
        val targetTs = part.span.startMs + (fraction * realMs).roundToLong()
        val inStay = part.stays.any { targetTs in it.startMs..it.endMs }

        var index = 0
        while (index < samples.lastIndex && samples[index + 1].tsMs <= targetTs) index++
        val from = samples[index]
        val to = samples[min(index + 1, samples.lastIndex)]
        val between = to.tsMs - from.tsMs
        val ratio =
            if (between <= 0L) {
                0.0
            } else {
                ((targetTs - from.tsMs).toDouble() / between).coerceIn(0.0, 1.0)
            }
        val point =
            GeoPoint(
                latitude = from.point.latitude + (to.point.latitude - from.point.latitude) * ratio,
                longitude =
                    from.point.longitude + (to.point.longitude - from.point.longitude) * ratio,
            )
        return PlaybackFrame(
            point,
            targetTs,
            part.spanIndex,
            inGap = false,
            inStay = inStay,
        )
    }
}

/**
 * 单日轨迹回放的纯逻辑。
 *
 * **只读原始采样点**：手动微调与纠偏只影响地图上画出来的线，不参与回放，
 * 也不改任何统计。
 *
 * **时间轴只算移动段**：人一天里大半时间在停留（在家、在公司），按真实时长
 * 折算会把移动段压成几秒——实测移动 84 分钟的一天，40 秒的预算里只有 2 秒
 * 真正在走路。所以停留窗内的采样点**整段不播**，只在到达处停
 * [STAY_PAUSE_MS]，由界面显示被跳过的时长。
 *
 * 断点两侧不按真实时间匀速穿越，而是固定停顿 [GAP_PAUSE_MS]，
 * 否则 3 小时的缺失会被倍速压成一瞬间，用户根本看不出这里断过。
 */
object TrackPlayback {
    /** 自动倍速的目标：全程约 40 秒。 */
    const val TARGET_PLAYBACK_MS = 40_000L

    /** 数据缺失的停顿（墙上时间，不随倍速缩放）。 */
    const val GAP_PAUSE_MS = 600L

    /** 一段停留被跳过时留在时间轴上的停顿（墙上时间，不随倍速缩放）。 */
    const val STAY_PAUSE_MS = 400L

    /** 一段至少显示的墙上时间，单点段也要看得见。 */
    const val MIN_SPAN_DISPLAY_MS = 200L

    const val MIN_SPEED = 1.0

    /** 手动倍速档位。自动档不设上限（见 DON'T 章节：长轨迹需要几百倍才能 40 秒走完）。 */
    val MANUAL_SPEEDS = listOf(1.0, 2.0, 4.0, 8.0)

    /**
     * 按断点切段。切点是断点的 [PlaybackGap.endMs]：它之后（含）的点属于下一段。
     * 传进来的 gaps 必须已经按时间排好，调用方直接用 `observeGaps` 的结果。
     */
    fun spans(
        samples: List<PlaybackSample>,
        gaps: List<PlaybackGap>,
    ): List<PlaybackSpan> = spans(samples, gaps, emptyList())

    /**
     * 切出**移动段**：停留窗内的点整段不播，断点处照旧切开。
     *
     * 为什么不再把停留点吸附到锚点：吸附只能让指针「原地不动」，
     * 停留仍按真实时长占满时间轴（见类注释）。
     *
     * 切点同时取断点的 [PlaybackGap.endMs] 和停留的 [StaySegment.endMs]：
     * 只在停留结束后开新段，否则窗两侧的点会被连成一条穿楼的直线。
     *
     * 整天都在停留（或只剩一个移动点）时退回「不跳过」的旧行为，
     * 否则时间轴会空掉，回放按钮点了没有任何反应。这条退化路径里的点**仍然吸附**
     * 到停留锚点：不吸附的话指针会跟着 GPS 漂移，而界面仍写着「指针固定在地点锚点」。
     */
    fun spans(
        samples: List<PlaybackSample>,
        gaps: List<PlaybackGap>,
        stays: List<StaySegment>,
    ): List<PlaybackSpan> {
        if (samples.isEmpty()) return emptyList()
        val sorted = samples.sortedBy { it.tsMs }
        // 吸附只对退化路径有意义：正常路径里窗内的点会被整段丢掉。
        val snapped =
            if (stays.isEmpty()) {
                sorted
            } else {
                sorted.map { sample ->
                    val stay = stays.firstOrNull { sample.tsMs in it.startMs..it.endMs }
                    if (stay == null) sample else sample.copy(point = stay.point)
                }
            }
        if (stays.isEmpty()) return cut(snapped, cutPoints(gaps, emptyList()))
        val moving = snapped.filter { sample -> stays.none { sample.tsMs in it.startMs..it.endMs } }
        if (moving.size < 2) return cut(snapped, cutPoints(gaps, emptyList()))
        return cut(moving, cutPoints(gaps, stays))
    }

    private fun cutPoints(
        gaps: List<PlaybackGap>,
        stays: List<StaySegment>,
    ): List<Long> = (gaps.map { it.endMs } + stays.map { it.endMs }).sorted()

    private fun cut(
        points: List<PlaybackSample>,
        cuts: List<Long>,
    ): List<PlaybackSpan> {
        if (points.isEmpty()) return emptyList()
        val result = mutableListOf<PlaybackSpan>()
        var from = 0
        cuts.forEach { cutMs ->
            val next =
                points.indexOfFirst { it.tsMs >= cutMs }.let {
                    if (it < 0) points.size else it
                }
            if (next > from) result += spanOf(points.subList(from, next))
            from = max(from, next)
        }
        if (from < points.size) result += spanOf(points.subList(from, points.size))
        return result
    }

    private fun spanOf(points: List<PlaybackSample>): PlaybackSpan =
        PlaybackSpan(
            startMs = points.first().tsMs,
            endMs = points.last().tsMs,
            samples = points,
        )

    /**
     * 段与段之间的停顿。停留只停 [STAY_PAUSE_MS]，断点停 [GAP_PAUSE_MS]。
     *
     * 首尾的停留也各留一个停顿：一天通常从「在家」开始、在「回家」结束，
     * 不留的话回放会从半天之后空降、结束时停在半路。
     *
     * 断点和停留可能落在同一个空档里（比如一夜没有点、早上到公司才开始有数据），
     * 两个都要留，否则「数据缺失」会被停留掩盖掉。
     */
    private fun holdsOf(
        spans: List<PlaybackSpan>,
        stays: List<StaySegment>,
        gaps: List<PlaybackGap>,
    ): List<PlaybackHold> {
        if (spans.isEmpty()) return emptyList()
        val orderedStays = stays.sortedBy { it.startMs }
        val result = mutableListOf<PlaybackHold>()

        orderedStays.lastOrNull { it.endMs <= spans.first().startMs }?.let {
            result += PlaybackHold(slot = 0, atMs = it.startMs, stay = it)
        }

        for (index in 1 until spans.size) {
            val previousEnd = spans[index - 1].endMs
            val nextStart = spans[index].startMs
            val between =
                orderedStays
                    .filter { it.startMs >= previousEnd && it.endMs <= nextStart }
                    .map { PlaybackHold(slot = index, atMs = it.startMs, stay = it) } +
                    gaps
                        .filter { it.startMs >= previousEnd && it.endMs <= nextStart }
                        .filterNot { gap ->
                            orderedStays.any { gap.startMs < it.endMs && gap.endMs > it.startMs }
                        }.map { PlaybackHold(slot = index, atMs = it.startMs) }
            if (between.isEmpty()) {
                // 段之间本来就一定是断点或停留，这里只防数据异常。
                result += PlaybackHold(slot = index, atMs = previousEnd)
            } else {
                result += between.sortedBy { it.atMs }
            }
        }

        orderedStays.firstOrNull { it.startMs >= spans.last().endMs }?.let {
            result += PlaybackHold(slot = spans.size, atMs = it.startMs, stay = it)
        }
        return result
    }

    /**
     * 自动倍速：让**移动段**的真实时长加起来约等于
     * [TARGET_PLAYBACK_MS] 扣除固定停顿（段、断点、停留）。
     *
     * 停留不参与这条公式：它们本来就不占时间轴（见类注释）。
     * **不设上限**：一整天跨度常有几小时，卡在 8× 会让「约 40 秒」永远不成立。
     * 界面在自动档只显示「自动」两个字，不显示这个倍数。
     */
    fun autoSpeed(
        spans: List<PlaybackSpan>,
        stays: List<StaySegment> = emptyList(),
        gaps: List<PlaybackGap> = emptyList(),
    ): Double {
        if (spans.isEmpty()) return MIN_SPEED
        val realMs = spans.sumOf { (it.endMs - it.startMs).coerceAtLeast(0L) }
        val fixedMs =
            spans.size * MIN_SPAN_DISPLAY_MS + holdsOf(spans, stays, gaps).sumOf { it.durationMs }
        val budget = TARGET_PLAYBACK_MS - fixedMs
        if (budget <= 0 || realMs <= 0L) return MIN_SPEED
        return max(MIN_SPEED, realMs.toDouble() / budget)
    }

    /** 折算倍速并构造时间轴。倍速小于 [MIN_SPEED] 时按 [MIN_SPEED] 处理。 */
    fun timeline(
        spans: List<PlaybackSpan>,
        speed: Double,
    ): PlaybackTimeline = timeline(spans, speed, emptyList(), emptyList())

    /**
     * 带上停留与断点，界面才能分清「跳过了一段停留」和「这段没有数据」。
     *
     * 停留段的时长固定为 [STAY_PAUSE_MS]，不按真实时长折算。
     */
    fun timeline(
        spans: List<PlaybackSpan>,
        speed: Double,
        stays: List<StaySegment>,
        gaps: List<PlaybackGap> = emptyList(),
    ): PlaybackTimeline {
        val effective = max(MIN_SPEED, speed)
        val holds = holdsOf(spans, stays, gaps)
        val parts = mutableListOf<PlaybackPart>()
        var cursor = 0L
        var holdIndex = 0

        spans.forEachIndexed { index, span ->
            while (holdIndex < holds.size && holds[holdIndex].slot == index) {
                val hold = holds[holdIndex]
                parts += holdPart(hold, cursor, spans)
                cursor += hold.durationMs
                holdIndex++
            }
            val real = (span.endMs - span.startMs).coerceAtLeast(0L)
            val duration = max(MIN_SPAN_DISPLAY_MS, (real / effective).toLong())
            parts +=
                PlaybackSpanPart(
                    startMs = cursor,
                    durationMs = duration,
                    span = span,
                    spanIndex = index,
                    stays = stays,
                )
            cursor += duration
        }
        while (holdIndex < holds.size) {
            val hold = holds[holdIndex]
            parts += holdPart(hold, cursor, spans)
            cursor += hold.durationMs
            holdIndex++
        }
        return PlaybackTimeline(cursor, parts)
    }

    private fun holdPart(
        hold: PlaybackHold,
        startMs: Long,
        spans: List<PlaybackSpan>,
    ): PlaybackPart {
        val stay = hold.stay
        if (stay != null) {
            return PlaybackStayPart(
                startMs = startMs,
                durationMs = hold.durationMs,
                anchor = stay.point,
                tsMs = stay.startMs,
                stayMs = stay.durationMs,
                spanIndex = hold.slot.coerceIn(0, spans.lastIndex),
            )
        }
        // 断点的锚点用上一段最后一个采样点：看起来像「在这里等了几分钟」。
        val previousIndex = (hold.slot - 1).coerceIn(0, spans.lastIndex)
        return PlaybackGapPart(
            startMs = startMs,
            durationMs = hold.durationMs,
            anchor = spans[previousIndex].samples.last().point,
            tsMs = spans[previousIndex].endMs,
            spanIndex = previousIndex,
        )
    }
}
