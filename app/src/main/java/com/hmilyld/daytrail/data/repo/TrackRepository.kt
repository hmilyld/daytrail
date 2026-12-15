package com.hmilyld.daytrail.data.repo

import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.data.db.dao.PlaceSummary
import com.hmilyld.daytrail.data.db.entity.TrackPointEntity
import com.hmilyld.daytrail.data.geocode.NamingResult
import com.hmilyld.daytrail.domain.CityPlace
import com.hmilyld.daytrail.domain.CityTotals
import com.hmilyld.daytrail.domain.CityUnit
import com.hmilyld.daytrail.domain.CityVisit
import com.hmilyld.daytrail.domain.DatedTrackPointSample
import com.hmilyld.daytrail.domain.DayGap
import com.hmilyld.daytrail.domain.DaySummary
import com.hmilyld.daytrail.domain.DensityPlan
import com.hmilyld.daytrail.domain.GeoBounds
import com.hmilyld.daytrail.domain.GridCellCount
import com.hmilyld.daytrail.domain.RouteOverride
import com.hmilyld.daytrail.domain.StaySpan
import com.hmilyld.daytrail.domain.TrackEdit
import com.hmilyld.daytrail.domain.TrackPointSample
import com.hmilyld.daytrail.domain.TripSummary
import kotlinx.coroutines.flow.Flow

/**
 * 一天待写入的导入数据。
 *
 * 点已经转换成 **GCJ-02**：坐标系转换在导入层完成（见 `data/import`），
 * 仓库只负责落库与重算，不对坐标做任何解释。
 */
data class DayImportBatch(
    val dayKey: DayKey,
    val points: List<TrackPointEntity>,
)

/**
 * 轨迹数据的唯一入口。
 *
 * 这是**云端接缝 ①**：上层（ViewModel / Service）只依赖这个接口，
 * 二期接入云端时只新增一个 `RemoteBackedTrackRepository`，
 * 不需要改任何调用方。
 */
interface TrackRepository {
    // ---- 写入 ----

    /** 批量写入原始点。返回实际插入条数。 */
    suspend fun appendPoints(points: List<TrackPointEntity>): Int

    /**
     * 批量写入原始点，并在**同一个事务**里重算受影响的每一天。
     *
     * 为什么不能拆成 `appendPoints` + 逐天 `recomputeDay`：
     * `recomputeDay` 是「先删停留段与断点、再全量重写」，两步之间若不在同一事务里，
     * 任何观察者都可能读到一个「停留已清空、尚未写回」的中间态——
     * 今日页的时间轴会短暂变空，进程此时被杀则当天停留段丢失。
     *
     * 返回实际插入条数；为 0（全是重复点）时**跳过重算**：
     * `recomputeDay` 是纯函数，没有新点就不会产出不同的结果。
     *
     * @param dayKeys 这一批点涉及的日期。调用方在入缓冲时算好，见 `TrackRecorder`。
     */
    suspend fun appendAndRecompute(
        points: List<TrackPointEntity>,
        dayKeys: Set<DayKey>,
    ): Int

    /**
     * 批量导入若干天。
     *
     * **原子性**：所有批次在同一个事务里写入并重算，任一天失败整体回滚，
     * 不会留下「导入了一半」的数据。
     *
     * [replaceExisting] 为 true 表示覆盖语义（先清掉这些天的旧数据）；
     * 为 false 表示合并语义（旧点保留，调用方已过滤掉重复时间戳）。
     */
    suspend fun importDays(
        batches: List<DayImportBatch>,
        replaceExisting: Boolean,
    ): Int

    /** 重算某天的汇总与停留段，并写入断点。 */
    suspend fun recomputeDay(dayKey: DayKey)

    /**
     * 记录一段 WiFi 停放，作为停留与地点的证据。
     *
     * **不写 `track_point`**：轨迹、点数、里程、回放与导出轨迹都不受影响。
     * 区间会按本地日界拆到每一天，写入 `track_day.parking_spans` 并重算那些天，
     * 让「在 WiFi 里待了很久」也能形成停留、归到地点。
     */
    suspend fun addParkingSpan(
        startMs: Long,
        endMs: Long,
        point: GeoPoint,
    )

    // ---- 读取 ----

    /** 某天的汇总。返回的是界面模型，不是 Room 实体。 */
    fun observeDay(dayKey: DayKey): Flow<DaySummary?>

    /**
     * 某天全部原始点，按时间升序。返回领域采样点，不是 Room 行。
     *
     * 只带时间戳、坐标、精度——那是画线、回放、纠偏、导出需要的全部。
     * `is_mock` / `speed` / `bearing` / 同步字段属于存储细节，
     * 需要它们的只有记录服务（见 [lastPoint]）。
     */
    suspend fun pointsOfDay(dayKey: DayKey): List<TrackPointSample>

    /**
     * 观察某天的原始点，录制中实时绘制轨迹用。
     *
     * 这是今日页能看到自己走过的路的前提。
     * 若不提供这个流，ViewModel 只能拿到一次快照，
     * 录制过程中地图上不会出现新的轨迹。
     */
    fun observePoints(dayKey: DayKey): Flow<List<TrackPointSample>>

    /** 某天的停留段。 */
    suspend fun staysOfDay(dayKey: DayKey): List<StaySpan>

    /** 某天的停留段，可观察。今日页与单日详情用。 */
    fun observeStays(dayKey: DayKey): Flow<List<StaySpan>>

    /**
     * 日期区间内的停留段。
     *
     * 统计页的地点排行用。只按 `day_key` 过滤，不做毫秒级裁剪：
     * 停留本来就是按天识别的，整天的数据都在区间内。
     */
    fun observeStaysRange(
        from: DayKey,
        to: DayKey,
    ): Flow<List<StaySpan>>

    /**
     * 日期区间内的原始点，只包含时段分布需要的列，并带上记录时写入的 `day_key`。
     *
     * 结果按时间升序。统计页必须按这个 `day_key` 分组，不能用当前时区重新推算日期：
     * 跨时区查看时，重新推算会和 `track_day`、单日详情的日边界不一致。
     */
    suspend fun pointSamples(
        from: DayKey,
        to: DayKey,
    ): List<DatedTrackPointSample>

    /**
     * 区间内采样点的外接框。没有点时返回 null。
     *
     * 总览的密度点云靠它决定格子多大：同一片地方在「城市」尺度下用 140 米，
     * 缩到全国时会自动放大到几公里。
     */
    suspend fun pointBounds(
        from: DayKey,
        to: DayKey,
    ): GeoBounds?

    /**
     * 区间内按 [plan] 的步长聚合出的格子。
     *
     * 聚合在 SQL 里做：一天的原始点有几百个，十年的点有几十万，
     * 把它们全部读进内存再分组既慢又占内存，而界面只需要「哪一格有几个点」。
     */
    suspend fun densityCells(
        from: DayKey,
        to: DayKey,
        plan: DensityPlan,
    ): List<GridCellCount>

    /**
     * 某个地点的到访记录，按时间倒序，最多 [limit] 条。
     *
     * 每段停留是一行，跨午夜会被拆成两行——和单日时间轴的口径一致。
     */
    fun observePlaceVisits(
        placeId: Long,
        limit: Int,
    ): Flow<List<StaySpan>>

    /** 某天的断点。 */
    suspend fun gapsOfDay(dayKey: DayKey): List<DayGap>

    /** 某天的断点，可观察。详情页实时刷新用。 */
    fun observeGaps(dayKey: DayKey): Flow<List<DayGap>>

    /** 日期区间内的汇总，月历用。 */
    fun observeRange(
        from: DayKey,
        to: DayKey,
    ): Flow<List<DaySummary>>

    /** 有记录的全部日期，倒序。 */
    fun observeDaysWithData(): Flow<List<DaySummary>>

    /**
     * 观察自动归并出的多日行程，按起始日倒序。
     *
     * 行程是**派生数据**：由 `track_day`、`stay_segment`、`place` 实时归并，不落库。
     * 基准优先取用户标成「家」的地点，没有就取访问天数最多的地点。
     * 规则见 `TripPlanner`。
     */
    fun observeTrips(): Flow<List<TripSummary>>

    /** 今日页实时点数。 */
    fun observePointCount(dayKey: DayKey): Flow<Int>

    /**
     * 全局最后一个点，跨天接续用。
     *
     * **这一处仍然返回实体**：记录服务要拿 `speed` / `bearing` / `isMock`
     * 恢复过滤器与节奏判定的上下文，这些字段不属于界面需要的数据。
     * 换成领域模型会逼着采样链路多一次往返，得不偿失。
     */
    suspend fun lastPoint(): TrackPointEntity?

    // ---- 地点 ----

    /**
     * 地点列表（含去过的天数），按天数倒序。
     *
     * 地点是**派生物**：由 [`recomputeDay`] 把每天的停留聚到最近的已有地点，
     * 没有匹配的就新建一个。锚点一旦确定就不再漂移，这样「家」在地图上
     * 每天都是同一个坐标。
     */
    fun observePlaces(): Flow<List<PlaceSummary>>

    /**
     * 去过的城市，按到访天数倒序。
     *
     * 单位是「县 / 县级市 / 旗 / 林区 / 特区本身，否则是所属地级市」。
     * 口径是「在该单位有停留」：没有县界数据就枚举不出途经，过境不计入。
     * 只在有区县代码的地点上统计——未联网取名的新地点不参与，
     * 界面要把这一点说清楚，而不是给出一个偏小的数字让人以为丢数据。
     */
    fun observeCityUnits(): Flow<List<CityUnit>>

    /** 一个地级市范围内的到访单位，城市详情的区县列表用。 */
    fun observeCityUnitsOf(cityCode: String): Flow<List<CityUnit>>

    /** 一个地级市的全域汇总（按天去重）。 */
    fun observeCityTotals(cityCode: String): Flow<CityTotals>

    /** 一个市里的地点，用作详情页地图标记。 */
    fun observeCityPlaces(cityCode: String): Flow<List<CityPlace>>

    /** 一个市里最近的到访。 */
    fun observeCityVisits(
        cityCode: String,
        limit: Int,
    ): Flow<List<CityVisit>>

    /** 给地点改名。写入后所有引用这个地点的停留一起显示新名字。 */
    suspend fun renamePlace(
        id: Long,
        label: String,
    )

    /** 删除地点。只隐藏，保留行继续参与匹配，避免被下一次重算重新创建。 */
    suspend fun suppressPlace(id: Long)

    /**
     * 把 [fromId] 合并进 [toId]：停留改判到目标、目标半径撑大、源行删除。
     *
     * 用户在详情页明确选择时才调用。返回是否真的发生了合并（id 相同、行不存在时为 false）。
     *
     * 为什么半径必须一起改：`recomputeDay` 按距离重判归属，源行删掉后
     * 半径不够就会把同样的地点重新建出来，见 `PlaceMerge`。
     */
    suspend fun mergePlaces(
        fromId: Long,
        toId: Long,
    ): Boolean

    /**
     * 用逆地理编码给所有未命名地点补名字，返回结构化结果（成功数 + 失败原因）。
     *
     * 这是**联网**操作，只有用户在列表页点「补全名称」时才会调用。
     */
    suspend fun backfillPlaceNames(): NamingResult

    /** 单个地点的详情（含去过天数）。 */
    fun observePlace(id: Long): Flow<PlaceSummary?>

    /**
     * 某个角色（[com.hmilyld.daytrail.data.db.entity.PlaceRole.HOME] /
     * [com.hmilyld.daytrail.data.db.entity.PlaceRole.WORK]）对应的地点。
     *
     * 「家」以后只从这里取：推送的距离与预计到达、二期的离开公司提醒，
     * 都读同一个字段，不再各存一份 place id（存 id 的会在合并/删除后悬空）。
     */
    fun observePlaceByRole(role: String): Flow<PlaceSummary?>

    /**
     * 标记地点的角色。
     *
     * 同一个角色只会有一个地点：标记新的会把旧的清回 `NONE`。
     * 名字不是用户手动起的时候顺手改成「家 / 公司」，并写成 `MANUAL`，
     * 免得之后被「补全名称」再覆盖一次。
     */
    suspend fun setPlaceRole(
        id: Long,
        role: String,
    )

    /**
     * 手动新增地点。
     *
     * 和自动聚出来的地点一样参与停留归并：以后在附近停留会自动挂到它下面。
     * 手动地点没有「去过」记录，`visitDays` 从 0 开始。
     */
    suspend fun addPlace(
        point: GeoPoint,
        label: String,
    ): Long

    /**
     * 老数据回填：数据库还是一个地点都没有、但已经有多天停留时，
     * 把已有日期重算一遍，补上地点归属。
     *
     * 为什么需要它：升级前录的停留 `place_id` 是空的，而 [recomputeDay]
     * 只在新数据写入时触发，不补的话地点页会一直空着。
     * 幂等，已经有地点时立刻返回。
     */
    suspend fun backfillPlaces()

    // ---- 纠偏 ----

    /** 纠偏后的路线。没有就是 null。 */
    fun observeRoute(dayKey: DayKey): Flow<RouteOverride?>

    /** 保存纠偏结果。不覆盖原始点，也不改里程。 */
    suspend fun saveRoute(
        dayKey: DayKey,
        route: RouteOverride,
    )

    /** 清除纠偏结果，回到原始折线。 */
    suspend fun clearRoute(dayKey: DayKey)

    // ---- 手动微调 ----

    /**
     * 手动微调后的折线。没有就是 null。
     *
     * 和 [observeRoute] 一样是**派生数据**：只影响地图上画出来的线，
     * 不参与里程、时长、停留、断点、地点的计算，也不进导出文件。
     */
    fun observeEdit(dayKey: DayKey): Flow<TrackEdit?>

    /** 保存手动微调结果。原始点与 `track_day` 一个字段都不动。 */
    suspend fun saveEdit(
        dayKey: DayKey,
        edit: TrackEdit,
    )

    /** 还原成自动画出来的线。 */
    suspend fun clearEdit(dayKey: DayKey)

    // ---- 维护 ----

    /** 删除某天全部数据。 */
    suspend fun deleteDay(dayKey: DayKey)

    /** 清空全部数据。 */
    suspend fun deleteAll()

    /** 原始点总数，用于数据占用显示。 */
    suspend fun totalPointCount(): Int
}
