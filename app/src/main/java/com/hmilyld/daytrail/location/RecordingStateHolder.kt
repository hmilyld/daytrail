package com.hmilyld.daytrail.location

import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.data.prefs.RecordingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 采集无法进行的原因。只在权限或定位开关有问题时出现。 */
enum class LocationFailureReason {
    /** 没有定位权限（精确或大致都没有）。 */
    PERMISSION_DENIED,

    /**
     * 系统定位开关被关掉，或没有任何启用的 provider。
     *
     * 「信号差」不在这里：那不是用户要处理的问题，采集会继续等，
     * 界面用 `fixStale` 单独提示。
     */
    LOCATION_DISABLED,
}

/**
 * 记录状态的内存持有者。
 *
 * 为什么不做持久化：
 * 状态反映的是「服务此刻是否在采集」。进程被杀后服务随之消失，
 * 如果把状态存盘，重开应用会显示「记录中」而实际没有记录——
 * 这比状态归零更糟，用户会以为数据在积累。
 *
 * 因此这里只在内存里保存，进程重启即回到 IDLE，与实际状态一致。
 * 服务在 onCreate/onDestroy 里更新它，界面订阅它。
 */
class RecordingStateHolder {
    private val _state = MutableStateFlow(RecordingState.IDLE)
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    private val _locationIssue = MutableStateFlow<LocationFailureReason?>(null)

    /**
     * 非 null 表示采集无法进行，界面应提示原因并给重试入口。
     *
     * 注意：信号差（室内、地下）**不再**算失败——按间隔的订阅会继续等，
     * 不需要用户操作。这里只放用户必须动手的两种情况：权限、定位开关。
     */
    val locationIssue: StateFlow<LocationFailureReason?> = _locationIssue.asStateFlow()

    private val _lastFix = MutableStateFlow<GeoPoint?>(null)

    /**
     * 最近一个采样点（GCJ-02）。
     *
     * 地图上的位置圆点直接订阅它，不再自己每 15 秒请求一次定位——
     * 两条独立的定位链路既费电，也会让「圆点」和「轨迹末端」对不上。
     */
    val lastFix: StateFlow<GeoPoint?> = _lastFix.asStateFlow()

    private val _lastFixAtMs = MutableStateFlow(0L)

    /**
     * [lastFix] 是什么时候取的。
     *
     * 推送文案要说清「这个位置是 08:12 的」：省电档下一个点可能是十分钟前的，
     * 不能拿它假装是此刻的位置。
     */
    val lastFixAtMs: StateFlow<Long> = _lastFixAtMs.asStateFlow()

    private val _fixStale = MutableStateFlow(false)

    /**
     * 记录中，但已经很久没有拿到新点位。
     *
     * 这不是「失败」：室内、地下都会这样，采集仍在按间隔等。界面据此给一句
     * 琥珀色提示，避免用户看着「记录中」和不变的点数，以为一切正常。
     */
    val fixStale: StateFlow<Boolean> = _fixStale.asStateFlow()

    private val _sleeping = MutableStateFlow(false)

    /**
     * 长时间没动，采样间隔已经降到 1 小时一次。
     *
     * 这不是「停止记录」：每小时仍有心跳，显著运动一触发就恢复。
     * 界面必须显示出来，否则用户看到点不再增加会以为记录断了。
     */
    val sleeping: StateFlow<Boolean> = _sleeping.asStateFlow()

    private val _parked = MutableStateFlow(false)

    /**
     * 连着 WiFi，采样已整体停放。
     *
     * 与 [sleeping] 是两件事：休眠仍有每小时心跳与运动唤醒，停放是**零定位、
     * 零传感器**，只剩被动网络回调。界面必须显示出来（通知 + 状态胶囊），
     * 否则用户看到点数不涨会以为记录断了。
     */
    val parked: StateFlow<Boolean> = _parked.asStateFlow()

    fun update(newState: RecordingState) {
        _state.value = newState
        if (newState != RecordingState.RECORDING) {
            _sleeping.value = false
            _parked.value = false
        }
    }

    fun setLocationIssue(reason: LocationFailureReason?) {
        _locationIssue.value = reason
    }

    fun setLastFix(
        point: GeoPoint?,
        timestampMs: Long = 0L,
    ) {
        _lastFix.value = point
        _lastFixAtMs.value = if (point == null) 0L else timestampMs
    }

    fun setFixStale(stale: Boolean) {
        _fixStale.value = stale
    }

    fun setSleeping(sleeping: Boolean) {
        _sleeping.value = sleeping
    }

    fun setParked(parked: Boolean) {
        _parked.value = parked
        if (parked) {
            // 停放不需要定位。权限 / 定位开关被关掉这件事留到恢复采样时再报
            // （exitParking 会重新检测），否则会同时出现「定位失败」与
            // 「已连 WiFi」两条互相矛盾的提示。
            _locationIssue.value = null
        }
    }
}
