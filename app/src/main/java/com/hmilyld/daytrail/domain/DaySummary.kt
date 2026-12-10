package com.hmilyld.daytrail.domain

/**
 * 一天的轨迹汇总，**界面层唯一需要的形态**。
 *
 * 为什么不让界面直接读 `TrackDayEntity`：那是 Room 的行定义。
 * 加一个 `device_id`、改一个列名，都会波及 5 个 ViewModel 与它们的预览代码，
 * 而界面其实只需要「里程 / 时长 / 点数 / 起止」这几件事。
 *
 * 这不是为了分层洁癖：`track_day` 里已经有 `trip_id` 这种二期才会用到的列，
 * 界面拿着实体就很容易顺手去读它，然后 schema 一动就牵连一片。
 * 映射只在 `LocalTrackRepository` 一处（`toDaySummary()`），改列名只改那里。
 *
 * 字段全部是不可变值类型，因此这个类是稳定的，可以直接作为 Compose 参数。
 */
data class DaySummary(
    /** `yyyy-MM-dd`，按记录时的本地时区切日。 */
    val dateKey: String,
    val distanceMeters: Double,
    val movingMillis: Long,
    val stoppedMillis: Long,
    val pointCount: Int,
    /** 当天第一个点的时刻；没有点时 null。 */
    val startedAt: Long?,
    /** 当天最后一个点的时刻；没有点时 null。 */
    val endedAt: Long?,
)
