package com.hmilyld.daytrail.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.hmilyld.daytrail.data.db.entity.DayGapEntity
import com.hmilyld.daytrail.data.db.entity.PlaceEntity
import com.hmilyld.daytrail.data.db.entity.RouteOverrideEntity
import com.hmilyld.daytrail.data.db.entity.StaySegmentEntity
import com.hmilyld.daytrail.data.db.entity.TrackDayEntity
import com.hmilyld.daytrail.data.db.entity.TrackEditEntity
import com.hmilyld.daytrail.data.db.entity.TrackPointEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackPointDao {
    /** 批量写入。冲突忽略，重复点已在过滤器里挡掉，这里是兜底。 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(points: List<TrackPointEntity>): List<Long>

    /** 按天取全部原始点，按时间升序。渲染轨迹用。 */
    @Query("SELECT * FROM track_point WHERE day_key = :dayKey ORDER BY ts ASC")
    suspend fun pointsOfDay(dayKey: String): List<TrackPointEntity>

    /**
     * 统计页的时段分布：只取需要的列。
     *
     * 90 天可能有几万个点，把整行（含 speed / bearing / sync 字段）拉进内存没有必要。
     * 必须带上 `day_key`：统计页按记录时的日边界分组，不能用当前时区重新推算。
     * 调用方依赖 `ORDER BY ts ASC` 做段切分，顺序不能去掉。
     */
    @Query(
        "SELECT day_key, ts, latitude, longitude, accuracy_m FROM track_point " +
            "WHERE day_key BETWEEN :from AND :to ORDER BY ts ASC",
    )
    suspend fun samplesInRange(
        from: String,
        to: String,
    ): List<PointSampleRow>

    /**
     * 观察某天的全部原始点，用于录制过程中实时绘制轨迹。
     *
     * 每次批量写入后 Room 会重新发出整个列表。
     * 一天的典型量级是 150–500 个点，重发成本可接受；
     * 而采样间隔是分钟级，刷新频率很低，不会造成抖动。
     */
    @Query("SELECT * FROM track_point WHERE day_key = :dayKey ORDER BY ts ASC")
    fun observePointsOfDay(dayKey: String): Flow<List<TrackPointEntity>>

    /**
     * 一段时间内所有点的外接框。
     *
     * 总览的密度点云要先知道「多大一片地方」才能决定格子多大，
     * 所以这一步和聚合分成两条查询。没有点时 MIN/MAX 都是 NULL，用可空字段接。
     */
    @Query(
        "SELECT MIN(latitude) AS minLatitude, MAX(latitude) AS maxLatitude, " +
            "MIN(longitude) AS minLongitude, MAX(longitude) AS maxLongitude, " +
            "COUNT(*) AS count " +
            "FROM track_point WHERE ts >= :fromMs AND ts < :toMs",
    )
    suspend fun boundsBetween(
        fromMs: Long,
        toMs: Long,
    ): PointBoundsRow

    /**
     * 按固定步长把点聚成格子。
     *
     * `ROUND` 会用到浮点运算，走不了索引；范围过滤仍然靠 `ts` 索引，
     * 所以全量的代价是一次覆盖该范围的全表扫。这是可以接受的：
     * 结果只有几千行，而位图渲染本身也要这个数量级。
     */
    @Query(
        "SELECT CAST(ROUND(latitude / :latStep) AS INTEGER) AS rowIndex, " +
            "CAST(ROUND(longitude / :lonStep) AS INTEGER) AS colIndex, COUNT(*) AS count " +
            "FROM track_point WHERE ts >= :fromMs AND ts < :toMs GROUP BY rowIndex, colIndex",
    )
    suspend fun densityBetween(
        fromMs: Long,
        toMs: Long,
        latStep: Double,
        lonStep: Double,
    ): List<DensityCellRow>

    /** 观察某天的点数变化，用于今日页实时刷新。 */
    @Query("SELECT COUNT(*) FROM track_point WHERE day_key = :dayKey")
    fun observePointCount(dayKey: String): Flow<Int>

    /** 某天最后一个点，用于接续采样。 */
    @Query("SELECT * FROM track_point WHERE day_key = :dayKey ORDER BY ts DESC LIMIT 1")
    suspend fun lastPointOfDay(dayKey: String): TrackPointEntity?

    /** 全局最后一个点，跨天接续时用。 */
    @Query("SELECT * FROM track_point ORDER BY ts DESC LIMIT 1")
    suspend fun lastPoint(): TrackPointEntity?

    /** 某天的时间范围，用于断点检测。 */
    @Query("SELECT MIN(ts) FROM track_point WHERE day_key = :dayKey")
    suspend fun firstTimestampOfDay(dayKey: String): Long?

    @Query("SELECT MAX(ts) FROM track_point WHERE day_key = :dayKey")
    suspend fun lastTimestampOfDay(dayKey: String): Long?

    /** 数据占用统计。 */
    @Query("SELECT COUNT(*) FROM track_point")
    suspend fun totalPointCount(): Int

    @Query("DELETE FROM track_point WHERE day_key = :dayKey")
    suspend fun deleteDay(dayKey: String)

    @Query("DELETE FROM track_point")
    suspend fun deleteAll()
}

@Dao
interface TrackDayDao {
    @Upsert
    suspend fun upsert(day: TrackDayEntity)

    @Query("SELECT * FROM track_day WHERE date_key = :dateKey")
    suspend fun findByKey(dateKey: String): TrackDayEntity?

    @Query("SELECT * FROM track_day WHERE date_key = :dateKey")
    fun observe(dateKey: String): Flow<TrackDayEntity?>

    /** 月历用：取一个日期区间的汇总，按日期升序。 */
    @Query(
        "SELECT * FROM track_day WHERE date_key BETWEEN :fromKey AND :toKey ORDER BY date_key ASC",
    )
    suspend fun range(
        fromKey: String,
        toKey: String,
    ): List<TrackDayEntity>

    @Query(
        "SELECT * FROM track_day WHERE date_key BETWEEN :fromKey AND :toKey ORDER BY date_key ASC",
    )
    fun observeRange(
        fromKey: String,
        toKey: String,
    ): Flow<List<TrackDayEntity>>

    /** 有记录的全部日期，倒序。历史页列表用。 */
    @Query("SELECT * FROM track_day WHERE point_count > 0 ORDER BY date_key DESC")
    fun observeAllWithData(): Flow<List<TrackDayEntity>>

    /** 有记录的日期键，升序。地点回填用。 */
    @Query("SELECT date_key FROM track_day WHERE point_count > 0 ORDER BY date_key ASC")
    suspend fun keysWithData(): List<String>

    @Query("DELETE FROM track_day WHERE date_key = :dateKey")
    suspend fun deleteDay(dateKey: String)

    @Query("DELETE FROM track_day")
    suspend fun deleteAll()
}

@Dao
interface StaySegmentDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(segments: List<StaySegmentEntity>)

    @Query("SELECT * FROM stay_segment WHERE day_key = :dayKey ORDER BY start_ts ASC")
    suspend fun ofDay(dayKey: String): List<StaySegmentEntity>

    @Query("SELECT * FROM stay_segment WHERE day_key = :dayKey ORDER BY start_ts ASC")
    fun observeOfDay(dayKey: String): Flow<List<StaySegmentEntity>>

    /** 全部停留段，按天与开始时间升序。行程归并用。 */
    @Query("SELECT * FROM stay_segment ORDER BY day_key ASC, start_ts ASC")
    fun observeAll(): Flow<List<StaySegmentEntity>>

    /** 统计页的地点排行：区间内的全部停留。 */
    @Query(
        "SELECT * FROM stay_segment WHERE day_key BETWEEN :from AND :to ORDER BY start_ts ASC",
    )
    fun observeRange(
        from: String,
        to: String,
    ): Flow<List<StaySegmentEntity>>

    /**
     * 地点详情的到访记录，按时间倒序。
     *
     * 调用方传 `limit + 1` 再截掉最后一条，用来判断「还有更多」——
     * 只取 `limit` 的话无法区分「刚好 20 条」和「还有第 21 条」。
     */
    @Query(
        "SELECT * FROM stay_segment WHERE place_id = :placeId " +
            "ORDER BY start_ts DESC LIMIT :limit",
    )
    fun observePlaceVisits(
        placeId: Long,
        limit: Int,
    ): Flow<List<StaySegmentEntity>>

    @Query("DELETE FROM stay_segment WHERE day_key = :dayKey")
    suspend fun deleteDay(dayKey: String)

    /**
     * 地点合并：把挂在 [fromId] 下的停留全部改判到 [toId]。
     *
     * 不重算天数：`recomputeDay` 每次按距离重新判归属，重算反而会把合并前的判定
     * 再跑一遍。这里只改指针，配合目标半径扩张（见 `PlaceMerge`）就能稳定下来。
     */
    @Query("UPDATE stay_segment SET place_id = :toId WHERE place_id = :fromId")
    suspend fun reassignPlace(
        fromId: Long,
        toId: Long,
    ): Int

    @Query("DELETE FROM stay_segment")
    suspend fun deleteAll()
}

@Dao
interface DayGapDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(gaps: List<DayGapEntity>)

    @Query("SELECT * FROM day_gap WHERE day_key = :dayKey ORDER BY start_ts ASC")
    suspend fun ofDay(dayKey: String): List<DayGapEntity>

    /** 观察某天的断点，详情页实时刷新用。 */
    @Query("SELECT * FROM day_gap WHERE day_key = :dayKey ORDER BY start_ts ASC")
    fun observeOfDay(dayKey: String): Flow<List<DayGapEntity>>

    @Query("DELETE FROM day_gap WHERE day_key = :dayKey")
    suspend fun deleteDay(dayKey: String)

    @Query("DELETE FROM day_gap")
    suspend fun deleteAll()
}

/** 统计页的轻量点：只包含时段分布需要的字段。 */
data class PointSampleRow(
    @ColumnInfo(name = "day_key")
    val dayKey: String,
    @ColumnInfo(name = "ts")
    val timestampMs: Long,
    val latitude: Double,
    val longitude: Double,
    @ColumnInfo(name = "accuracy_m")
    val accuracyMeters: Float,
)

/**
 * 一段时间的内外接框。没有点时四个极值是 NULL，[count] 为 0。
 *
 * 可空是 SQLite 的原始语义：`MIN()` 在空集合上返回 NULL，不是 0。
 * 声明成非空会被 Room 直接判成「列不存在于结果集」之外的第二类错误。
 */
data class PointBoundsRow(
    val minLatitude: Double?,
    val maxLatitude: Double?,
    val minLongitude: Double?,
    val maxLongitude: Double?,
    val count: Int,
)

/** 聚合后的一个格子：行列号与点数。 */
data class DensityCellRow(
    val rowIndex: Int,
    val colIndex: Int,
    val count: Int,
)

/** 一个县和它的到访统计。 */
data class CityUnitRow(
    val unitCode: String,
    /** 只有县级单位有；市辖区归到地级市时为 null。 */
    val countyName: String?,
    val provinceCode: String?,
    val provinceName: String?,
    val cityCode: String?,
    val cityName: String?,
    val visitDays: Int,
    val stayCount: Int,
    val lastMs: Long,
)

/** 一个地级市的全域汇总。[lastMs] 在没有任何停顿时为 null。 */
data class CityTotalsRow(
    val visitDays: Int,
    val stayCount: Int,
    val lastMs: Long?,
)

/** 城市详情里的一条到访。 */
data class CityVisitRow(
    val dayKey: String,
    val startMs: Long,
    val endMs: Long,
    val countyName: String?,
    val cityName: String?,
)

/** 地点 + 去过的天数。地点页列表用。 */
data class PlaceSummary(
    @Embedded val place: PlaceEntity,
    @ColumnInfo(name = "visit_days") val visitDays: Int,
)

@Dao
interface PlaceDao {
    @Insert
    suspend fun insert(place: PlaceEntity): Long

    /** 全部地点，**包含**被删除的：它们还要参与匹配，否则会被重算重新创建。 */
    @Query("SELECT * FROM place")
    suspend fun all(): List<PlaceEntity>

    /** 地点页列表。按去过的天数倒序，家/公司自然排在最前。 */
    @Query(
        "SELECT p.*, (SELECT COUNT(DISTINCT s.day_key) FROM stay_segment s " +
            "WHERE s.place_id = p.id) AS visit_days " +
            "FROM place p WHERE p.suppressed = 0 " +
            "ORDER BY visit_days DESC, p.last_seen_ms DESC",
    )
    fun observeSummaries(): Flow<List<PlaceSummary>>

    /** 单个地点的详情。地图页用。 */
    @Query(
        "SELECT p.*, (SELECT COUNT(DISTINCT s.day_key) FROM stay_segment s " +
            "WHERE s.place_id = p.id) AS visit_days " +
            "FROM place p WHERE p.id = :id",
    )
    fun observeSummary(id: Long): Flow<PlaceSummary?>

    /**
     * 某个角色（家 / 公司）对应的地点。
     *
     * 正常情况下最多一行；`LIMIT 1` + 按最近去过排序是防御性的：
     * 万一出现过两行同角色（老数据、手工改库），也给出一个确定的答案，
     * 而不是让调用方拿到一堆行再自己挑。
     */
    @Query(
        "SELECT p.*, (SELECT COUNT(DISTINCT s.day_key) FROM stay_segment s " +
            "WHERE s.place_id = p.id) AS visit_days " +
            "FROM place p WHERE p.place_role = :role AND p.suppressed = 0 " +
            "ORDER BY p.last_seen_ms DESC LIMIT 1",
    )
    fun observeByRole(role: String): Flow<PlaceSummary?>

    /**
     * 清掉同角色的其它行。
     *
     * 读取 → 清旧 → 写新 必须在一个事务里（见 `LocalTrackRepository.setPlaceRole`），
     * 否则中途失败会留下两个「家」。
     */
    @Query("UPDATE place SET place_role = 'NONE' WHERE place_role = :role AND id != :keepId")
    suspend fun clearRole(
        role: String,
        keepId: Long,
    )

    @Query("UPDATE place SET place_role = 'NONE' WHERE id = :id")
    suspend fun clearRoleOf(id: Long)

    @Query("UPDATE place SET place_role = :role WHERE id = :id")
    suspend fun setRole(
        id: Long,
        role: String,
    )

    @Query("UPDATE place SET label = :label, label_source = :source WHERE id = :id")
    suspend fun rename(
        id: Long,
        label: String,
        source: String,
    )

    /**
     * 只在「还没有名字」时写入。
     *
     * 逆地理编码是自动触发的，绝不能覆盖用户自己起的名字——把条件写进 SQL 里，
     * 比先查再改更省事，也不会和用户的改名操作打架。
     */
    @Query(
        "UPDATE place SET label = :label, label_source = :source " +
            "WHERE id = :id AND (label IS NULL OR label = '')",
    )
    suspend fun renameIfUnnamed(
        id: Long,
        label: String,
        source: String,
    )

    /**
     * 合并时把源地点的归属搬到目标：**无条件写**，调用方自己判断目标是否为空。
     *
     * 与 [setRegionIfEmpty] 分开：自动补县不能覆盖已有归属，而合并不搬就会让
     * 某个县从统计里消失——而且很难复现。
     */
    @Query(
        "UPDATE place SET province_code = :provinceCode, province_name = :provinceName, " +
            "city_code = :cityCode, city_name = :cityName, " +
            "county_code = :countyCode, county_name = :countyName WHERE id = :id",
    )
    suspend fun setRegion(
        id: Long,
        provinceCode: String?,
        provinceName: String?,
        cityCode: String?,
        cityName: String?,
        countyCode: String?,
        countyName: String?,
    )

    /**
     * 自动补县。只写还没有归属的行：已经补过一次、或用户手动改过归属的地点，
     * 不会被下一次请求改写。
     */
    @Query(
        "UPDATE place SET province_code = :provinceCode, province_name = :provinceName, " +
            "city_code = :cityCode, city_name = :cityName, " +
            "county_code = :countyCode, county_name = :countyName " +
            "WHERE id = :id AND county_code IS NULL",
    )
    suspend fun setRegionIfEmpty(
        id: Long,
        provinceCode: String?,
        provinceName: String?,
        cityCode: String?,
        cityName: String?,
        countyCode: String?,
        countyName: String?,
    )

    /**
     * 需要补名字或补归属的地点。
     *
     * **不能只查 `label IS NULL`**：v8 之前创建的地点都已经有名字，
     * 只查未命名的会让老用户的县列表永远是空的，看起来就是功能没做。
     */
    @Query(
        "SELECT * FROM place WHERE suppressed = 0 " +
            "AND (label IS NULL OR label = '' OR county_code IS NULL)",
    )
    suspend fun needsBackfill(): List<PlaceEntity>

    /** 「删除」只是隐藏：行留着参与匹配，见 [PlaceEntity.suppressed]。 */
    @Query("UPDATE place SET suppressed = 1 WHERE id = :id")
    suspend fun suppress(id: Long)

    @Query("UPDATE place SET last_seen_ms = :lastSeenMs WHERE id = :id")
    suspend fun touch(
        id: Long,
        lastSeenMs: Long,
    )

    /** 合并后撑大目标地点的归属半径，见 `PlaceMerge`。 */
    @Query("UPDATE place SET radius_m = :radiusMeters WHERE id = :id")
    suspend fun updateRadius(
        id: Long,
        radiusMeters: Double,
    )

    /**
     * 合并后删掉源地点行。
     *
     * 与 [suppress] 不同：被隐藏的行还参与匹配，留着会让下一次重算继续把停留
     * 判给源地点；合并必须真的删掉，靠目标半径把它覆盖住。
     */
    @Query("DELETE FROM place WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM place")
    suspend fun count(): Int

    /**
     * 去过的城市：按「到访单位」聚合停留段。
     *
     * 单位 = 县 / 县级市 / 旗 / 林区 / 特区本身，否则是它所属的地级市。
     * 判定只用名称后缀：没有行政区划码表可查，也不引入任何边界数据。
     *
     * 不建派生表：十年停留记录是万级，一次查询毫秒级，而且改名 / 合并 / 删除地点
     * 之后列表自动正确，没有第二份真相要维护。
     *
     * 口径：有停留段才算到访。没有县界就枚举不出「途经」，过境不计入。
     */
    @Query(
        "SELECT CASE WHEN p.county_name LIKE '%市' OR p.county_name LIKE '%县' " +
            "OR p.county_name LIKE '%旗' OR p.county_name LIKE '%林区' " +
            "OR p.county_name LIKE '%特区' " +
            "THEN p.county_code ELSE p.city_code END AS unitCode, " +
            "MAX(CASE WHEN p.county_name LIKE '%市' OR p.county_name LIKE '%县' " +
            "OR p.county_name LIKE '%旗' OR p.county_name LIKE '%林区' " +
            "OR p.county_name LIKE '%特区' THEN p.county_name END) AS countyName, " +
            "MAX(p.province_code) AS provinceCode, MAX(p.province_name) AS provinceName, " +
            "MAX(p.city_code) AS cityCode, MAX(p.city_name) AS cityName, " +
            "COUNT(DISTINCT s.day_key) AS visitDays, " +
            "COUNT(*) AS stayCount, MAX(s.end_ts) AS lastMs " +
            "FROM stay_segment s JOIN place p ON s.place_id = p.id " +
            "WHERE p.suppressed = 0 AND p.city_code IS NOT NULL AND p.county_code IS NOT NULL " +
            "GROUP BY unitCode " +
            "ORDER BY visitDays DESC, lastMs DESC",
    )
    fun observeCityUnits(): Flow<List<CityUnitRow>>

    /** 一个地级市范围内的到访单位，城市详情页的区县列表用。 */
    @Query(
        "SELECT CASE WHEN p.county_name LIKE '%市' OR p.county_name LIKE '%县' " +
            "OR p.county_name LIKE '%旗' OR p.county_name LIKE '%林区' " +
            "OR p.county_name LIKE '%特区' " +
            "THEN p.county_code ELSE p.city_code END AS unitCode, " +
            "MAX(CASE WHEN p.county_name LIKE '%市' OR p.county_name LIKE '%县' " +
            "OR p.county_name LIKE '%旗' OR p.county_name LIKE '%林区' " +
            "OR p.county_name LIKE '%特区' THEN p.county_name END) AS countyName, " +
            "MAX(p.province_code) AS provinceCode, MAX(p.province_name) AS provinceName, " +
            "MAX(p.city_code) AS cityCode, MAX(p.city_name) AS cityName, " +
            "COUNT(DISTINCT s.day_key) AS visitDays, " +
            "COUNT(*) AS stayCount, MAX(s.end_ts) AS lastMs " +
            "FROM stay_segment s JOIN place p ON s.place_id = p.id " +
            "WHERE p.suppressed = 0 AND p.city_code = :cityCode " +
            "GROUP BY unitCode " +
            "ORDER BY visitDays DESC, lastMs DESC",
    )
    fun observeCityUnitsOf(cityCode: String): Flow<List<CityUnitRow>>

    /**
     * 一个地级市的全域汇总。
     *
     * 不能用各区县天数相加：同一天在两个单位都有停留时会被算两次。
     * `COUNT(DISTINCT day_key)` 才是「这个市去过多少天」。
     */
    @Query(
        "SELECT COUNT(DISTINCT s.day_key) AS visitDays, COUNT(*) AS stayCount, " +
            "MAX(s.end_ts) AS lastMs " +
            "FROM stay_segment s JOIN place p ON s.place_id = p.id " +
            "WHERE p.suppressed = 0 AND p.city_code = :cityCode",
    )
    fun observeCityTotals(cityCode: String): Flow<CityTotalsRow>

    /** 一个市里的地点，用作详情页地图上的标记。 */
    @Query(
        "SELECT * FROM place WHERE suppressed = 0 AND city_code = :cityCode " +
            "ORDER BY last_seen_ms DESC",
    )
    fun observeCityPlaces(cityCode: String): Flow<List<PlaceEntity>>

    /** 一个市里最近的停留，时间倒序。 */
    @Query(
        "SELECT s.day_key AS dayKey, s.start_ts AS startMs, s.end_ts AS endMs, " +
            "p.county_name AS countyName, p.city_name AS cityName " +
            "FROM stay_segment s JOIN place p ON s.place_id = p.id " +
            "WHERE p.suppressed = 0 AND p.city_code = :cityCode AND s.place_id IS NOT NULL " +
            "ORDER BY s.start_ts DESC LIMIT :limit",
    )
    fun observeCityVisits(
        cityCode: String,
        limit: Int,
    ): Flow<List<CityVisitRow>>

    @Query("DELETE FROM place")
    suspend fun deleteAll()
}

@Dao
interface RouteOverrideDao {
    @Upsert
    suspend fun upsert(route: RouteOverrideEntity)

    @Query("SELECT * FROM route_override WHERE day_key = :dayKey")
    suspend fun ofDay(dayKey: String): RouteOverrideEntity?

    @Query("SELECT * FROM route_override WHERE day_key = :dayKey")
    fun observeOfDay(dayKey: String): Flow<RouteOverrideEntity?>

    @Query("DELETE FROM route_override WHERE day_key = :dayKey")
    suspend fun deleteDay(dayKey: String)

    @Query("DELETE FROM route_override")
    suspend fun deleteAll()
}

/**
 * 手动微调的折线。
 *
 * 一天最多一行：编辑结果就是「这一天最终画出来的线」，
 * 不是一个可以叠加的补丁。
 */
@Dao
interface TrackEditDao {
    @Upsert
    suspend fun upsert(edit: TrackEditEntity)

    @Query("SELECT * FROM track_edit WHERE day_key = :dayKey")
    suspend fun ofDay(dayKey: String): TrackEditEntity?

    @Query("SELECT * FROM track_edit WHERE day_key = :dayKey")
    fun observeOfDay(dayKey: String): Flow<TrackEditEntity?>

    @Query("DELETE FROM track_edit WHERE day_key = :dayKey")
    suspend fun deleteDay(dayKey: String)

    @Query("DELETE FROM track_edit")
    suspend fun deleteAll()
}
