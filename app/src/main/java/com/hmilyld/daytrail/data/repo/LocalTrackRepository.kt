package com.hmilyld.daytrail.data.repo

import androidx.room.withTransaction
import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.DayKeys
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.core.distanceMeters
import com.hmilyld.daytrail.data.db.DayTrailDatabase
import com.hmilyld.daytrail.data.db.dao.CityUnitRow
import com.hmilyld.daytrail.data.db.dao.PlaceSummary
import com.hmilyld.daytrail.data.db.entity.DayGapEntity
import com.hmilyld.daytrail.data.db.entity.LabelSource
import com.hmilyld.daytrail.data.db.entity.PlaceEntity
import com.hmilyld.daytrail.data.db.entity.PlaceRole
import com.hmilyld.daytrail.data.db.entity.RouteOverrideEntity
import com.hmilyld.daytrail.data.db.entity.StaySegmentEntity
import com.hmilyld.daytrail.data.db.entity.TrackDayEntity
import com.hmilyld.daytrail.data.db.entity.TrackEditEntity
import com.hmilyld.daytrail.data.db.entity.TrackPointEntity
import com.hmilyld.daytrail.data.geocode.NamingResult
import com.hmilyld.daytrail.data.geocode.PlaceAutoNamer
import com.hmilyld.daytrail.domain.CityLookup
import com.hmilyld.daytrail.domain.CityPlace
import com.hmilyld.daytrail.domain.CityTotals
import com.hmilyld.daytrail.domain.CityUnit
import com.hmilyld.daytrail.domain.CityUnitRules
import com.hmilyld.daytrail.domain.CityVisit
import com.hmilyld.daytrail.domain.DatedTrackPointSample
import com.hmilyld.daytrail.domain.DayAggregator
import com.hmilyld.daytrail.domain.DayGap
import com.hmilyld.daytrail.domain.DaySummary
import com.hmilyld.daytrail.domain.DensityPlan
import com.hmilyld.daytrail.domain.GapDetector
import com.hmilyld.daytrail.domain.GeoBounds
import com.hmilyld.daytrail.domain.GridCellCount
import com.hmilyld.daytrail.domain.ParkingSpans
import com.hmilyld.daytrail.domain.PlaceMerge
import com.hmilyld.daytrail.domain.PlaceResolver
import com.hmilyld.daytrail.domain.RouteOverride
import com.hmilyld.daytrail.domain.StayDetector
import com.hmilyld.daytrail.domain.StayMarkers
import com.hmilyld.daytrail.domain.StaySegment
import com.hmilyld.daytrail.domain.StaySpan
import com.hmilyld.daytrail.domain.TrackEdit
import com.hmilyld.daytrail.domain.TrackPointSample
import com.hmilyld.daytrail.domain.TripDay
import com.hmilyld.daytrail.domain.TripPlanner
import com.hmilyld.daytrail.domain.TripStay
import com.hmilyld.daytrail.domain.TripSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 纯本地的 [TrackRepository] 实现。
 *
 * 所有写操作都在这里收口，上层不直接碰 DAO。
 * `recomputeDay` 是幂等的：重复调用只会得到相同结果，
 * 因此可以在每次批量写入后无条件调用，不需要维护增量状态。
 */
class LocalTrackRepository(
    private val database: DayTrailDatabase,
    private val stayDetector: StayDetector = StayDetector(),
    private val gapDetector: GapDetector = GapDetector(),
    /** 新建地点时顺手补个名字。为空表示不做逆地理编码（单测里就是空的）。 */
    private val autoNamer: PlaceAutoNamer? = null,
    /** 角色对应的默认名字（家 / 公司），由容器注入。 */
    private val roleLabels: PlaceRoleLabels = PlaceRoleLabels(home = "", work = ""),
) : TrackRepository {
    private val pointDao = database.trackPointDao()
    private val dayDao = database.trackDayDao()
    private val stayDao = database.staySegmentDao()
    private val gapDao = database.dayGapDao()
    private val placeDao = database.placeDao()
    private val routeDao = database.routeOverrideDao()
    private val editDao = database.trackEditDao()

    override suspend fun appendPoints(points: List<TrackPointEntity>): Int {
        if (points.isEmpty()) return 0
        val ids = pointDao.insertAll(points)
        return ids.count { it > 0 }
    }

    override suspend fun appendAndRecompute(
        points: List<TrackPointEntity>,
        dayKeys: Set<DayKey>,
    ): Int {
        if (points.isEmpty()) return 0
        // 写点与重算必须同一个事务：`recomputeDay` 是先删停留段/断点再重写，
        // 两步之间不在事务里的话，观察者会读到「停留已清空、尚未写回」的中间态。
        return database.withTransaction {
            val inserted = appendPoints(points)
            // 全是重复点（INSERT IGNORE 全部命中）时跳过重算：
            // recomputeDay 是纯函数，没有新点就不会产出不同的结果。
            if (inserted > 0) {
                dayKeys.forEach { recomputeDay(it) }
            }
            inserted
        }
    }

    override suspend fun importDays(
        batches: List<DayImportBatch>,
        replaceExisting: Boolean,
    ): Int {
        if (batches.isEmpty()) return 0
        return database.withTransaction {
            var inserted = 0
            batches.forEach { batch ->
                if (replaceExisting) {
                    // 与 deleteDay 保持一致：点、停留、断点、纠偏一起清，
                    // 否则会留下指向已删除点的停留段。
                    pointDao.deleteDay(batch.dayKey.value)
                    stayDao.deleteDay(batch.dayKey.value)
                    gapDao.deleteDay(batch.dayKey.value)
                    dayDao.deleteDay(batch.dayKey.value)
                    routeDao.deleteDay(batch.dayKey.value)
                }
                val insertedForDay = pointDao.insertAll(batch.points).count { it > 0 }
                inserted += insertedForDay
                // 手动微调是针对「原来那条线」画的。覆盖语义下旧点全换了；
                // 合并语义下新点的时间戳通常早于截断点，会被尾部条件过滤掉、
                // 根本画不出来——用户会以为导入没生效。所以只要这一天真的被改了
                // （写入了新点或整体替换）就清掉修正；全是重复点的空合并则保留。
                if (replaceExisting || insertedForDay > 0) {
                    editDao.deleteDay(batch.dayKey.value)
                }
                // 在事务内重算：导入完成后界面立刻能看到汇总，
                // 也避免出现「点写进去了、track_day 还是空的」的中间态。
                //
                // **不自动命名**：一次导入可能新建几十个地点，逐个发起逆地理编码
                // 会在导入期间打出成批网络请求、消耗日配额，而且这些坐标是在用户
                // 没有逐个要求的情况下发出的。导入完成后由「补全名称」按钮统一补。
                recomputeDay(batch.dayKey, autoNamePlace = false)
            }
            inserted
        }
    }

    override suspend fun recomputeDay(dayKey: DayKey) {
        recomputeDay(dayKey, autoNamePlace = true)
    }

    /**
     * 按天全量重算，**必须在事务里**：停留段与断点是「先删后插」，
     * 中间态不能被任何观察者看到（今日页时间轴会短暂变空）。
     *
     * 调用方可能已经在事务里（导入、批量落库），Room 的嵌套 `withTransaction`
     * 会复用同一个事务，不会重复开。
     */
    private suspend fun recomputeDay(
        dayKey: DayKey,
        autoNamePlace: Boolean,
    ) = database.withTransaction {
        val entities = pointDao.pointsOfDay(dayKey.value)
        val samples =
            entities.map {
                TrackPointSample(
                    timestampMs = it.timestampMs,
                    point = it.toGeoPoint(),
                    accuracyMeters = it.accuracyMeters,
                )
            }

        val stats = DayAggregator.aggregate(samples)
        // 停放证据由 addParkingSpan 写入、由重算读取；这里的 upsert 必须原样保留，
        // 否则每次落点后的重算都会把当天的停放区间清空。
        val parkingRaw = dayDao.findByKey(dayKey.value)?.parkingSpans ?: ""
        dayDao.upsert(
            TrackDayEntity(
                dateKey = dayKey.value,
                distanceMeters = stats.distanceMeters,
                movingMillis = stats.movingMillis,
                stoppedMillis = stats.stoppedMillis,
                pointCount = stats.pointCount,
                startedAt = stats.startedAt,
                endedAt = stats.endedAt,
                parkingSpans = parkingRaw,
            ),
        )

        // 停留段与断点都是「按天全量重算」，先清后写，避免累积脏数据
        stayDao.deleteDay(dayKey.value)
        // 停放区间转成两点证据一起参与停留识别（不写 track_point）。
        // 跨天停放已在写入时按日界拆开，所以这里只会看到落在当天的那一段。
        val parkingSpans = ParkingSpans.decode(parkingRaw)
        val stayInput =
            (
                samples.map { StayDetector.TimedPoint(it.timestampMs, it.point) } +
                    ParkingSpans.evidencePoints(parkingSpans)
            ).sortedBy { it.timestampMs }
        val detected = stayDetector.detect(stayInput)
        val knownPlaces = placeDao.all().toMutableList()
        val stays =
            detected.map { stay ->
                val placeId = resolvePlace(stay, knownPlaces, autoNamePlace)
                StaySegmentEntity(
                    dayKey = dayKey.value,
                    startMs = stay.startMs,
                    endMs = stay.endMs,
                    latitude = stay.point.latitude,
                    longitude = stay.point.longitude,
                    radiusMeters = stay.radiusMeters,
                    // 被用户删掉的地点不显示名字；行还留着，下一次重算不会再建一个
                    placeId =
                        placeId.takeIf { id ->
                            knownPlaces.none { it.id == id && it.suppressed }
                        },
                )
            }
        if (stays.isNotEmpty()) {
            stayDao.insertAll(stays)
        }

        gapDao.deleteDay(dayKey.value)
        val gaps =
            gapDetector.detect(samples).map { gap ->
                DayGapEntity(
                    dayKey = dayKey.value,
                    startMs = gap.startMs,
                    endMs = gap.endMs,
                    reason = gap.reason,
                )
            }
        if (gaps.isNotEmpty()) {
            gapDao.insertAll(gaps)
        }
    }

    override suspend fun addParkingSpan(
        startMs: Long,
        endMs: Long,
        point: GeoPoint,
    ) {
        val slices = ParkingSpans.splitByDay(startMs, endMs, point)
        if (slices.isEmpty()) return
        database.withTransaction {
            slices.forEach { slice ->
                val existing = dayDao.findByKey(slice.dayKey.value)
                val current = ParkingSpans.decode(existing?.parkingSpans ?: "")
                val merged = ParkingSpans.merge(current + slice.span)
                dayDao.upsert(
                    (existing ?: TrackDayEntity(dateKey = slice.dayKey.value))
                        .copy(parkingSpans = ParkingSpans.encode(merged)),
                )
                recomputeDay(slice.dayKey)
            }
        }
    }

    override fun observeDay(dayKey: DayKey): Flow<DaySummary?> =
        dayDao.observe(dayKey.value).map { it?.toDaySummary() }

    override suspend fun pointsOfDay(dayKey: DayKey): List<TrackPointSample> =
        pointDao.pointsOfDay(dayKey.value).map { it.toSample() }

    override fun observePoints(dayKey: DayKey): Flow<List<TrackPointSample>> =
        pointDao.observePointsOfDay(dayKey.value).map { rows -> rows.map { it.toSample() } }

    override suspend fun staysOfDay(dayKey: DayKey): List<StaySpan> =
        stayDao.ofDay(dayKey.value).map { it.toSpan() }

    override fun observeStays(dayKey: DayKey): Flow<List<StaySpan>> =
        stayDao.observeOfDay(dayKey.value).map { rows -> rows.map { it.toSpan() } }

    override fun observeStaysRange(
        from: DayKey,
        to: DayKey,
    ): Flow<List<StaySpan>> =
        stayDao.observeRange(from.value, to.value).map { rows -> rows.map { it.toSpan() } }

    override suspend fun pointSamples(
        from: DayKey,
        to: DayKey,
    ): List<DatedTrackPointSample> =
        pointDao.samplesInRange(from.value, to.value).map { row ->
            DatedTrackPointSample(
                dayKey = DayKey(row.dayKey),
                sample =
                    TrackPointSample(
                        timestampMs = row.timestampMs,
                        point = GeoPoint(row.latitude, row.longitude),
                        accuracyMeters = row.accuracyMeters,
                    ),
            )
        }

    override suspend fun pointBounds(
        from: DayKey,
        to: DayKey,
    ): GeoBounds? {
        val row = pointDao.boundsBetween(DayKeys.startOfDay(from), DayKeys.startOfNextDay(to))
        if (row.count <= 0) return null
        return GeoBounds(
            minLatitude = row.minLatitude ?: return null,
            maxLatitude = row.maxLatitude ?: return null,
            minLongitude = row.minLongitude ?: return null,
            maxLongitude = row.maxLongitude ?: return null,
        )
    }

    override suspend fun densityCells(
        from: DayKey,
        to: DayKey,
        plan: DensityPlan,
    ): List<GridCellCount> =
        pointDao
            .densityBetween(
                fromMs = DayKeys.startOfDay(from),
                toMs = DayKeys.startOfNextDay(to),
                latStep = plan.latStep,
                lonStep = plan.lonStep,
            ).map { GridCellCount(row = it.rowIndex, col = it.colIndex, count = it.count) }

    override fun observePlaceVisits(
        placeId: Long,
        limit: Int,
    ): Flow<List<StaySpan>> =
        stayDao.observePlaceVisits(placeId, limit).map { rows -> rows.map { it.toSpan() } }

    override suspend fun gapsOfDay(dayKey: DayKey): List<DayGap> =
        gapDao.ofDay(dayKey.value).map { it.toDayGap() }

    override fun observeGaps(dayKey: DayKey): Flow<List<DayGap>> =
        gapDao.observeOfDay(dayKey.value).map { rows -> rows.map { it.toDayGap() } }

    override fun observeRange(
        from: DayKey,
        to: DayKey,
    ): Flow<List<DaySummary>> =
        dayDao.observeRange(from.value, to.value).map { rows -> rows.map { it.toDaySummary() } }

    override fun observeDaysWithData(): Flow<List<DaySummary>> =
        dayDao.observeAllWithData().map { rows -> rows.map { it.toDaySummary() } }

    override fun observeTrips(): Flow<List<TripSummary>> =
        combine(
            observeDaysWithData(),
            stayDao.observeAll().map { rows -> rows.map { it.toSpan() } },
            placeDao.observeSummaries(),
            placeDao.observeByRole(PlaceRole.HOME),
            placeDao.observeByRole(PlaceRole.WORK),
        ) { days, stays, places, home, work ->
            buildTrips(days, stays, places, home, work)
        }.flowOn(Dispatchers.Default)

    override fun observePointCount(dayKey: DayKey): Flow<Int> =
        pointDao.observePointCount(dayKey.value)

    override suspend fun lastPoint(): TrackPointEntity? = pointDao.lastPoint()

    override fun observePlaces(): Flow<List<PlaceSummary>> = placeDao.observeSummaries()

    override fun observeCityUnits(): Flow<List<CityUnit>> =
        placeDao.observeCityUnits().map { rows -> rows.map { it.toCityUnit() } }

    override fun observeCityUnitsOf(cityCode: String): Flow<List<CityUnit>> =
        placeDao.observeCityUnitsOf(cityCode).map { rows -> rows.map { it.toCityUnit() } }

    override fun observeCityTotals(cityCode: String): Flow<CityTotals> =
        placeDao.observeCityTotals(cityCode).map { row ->
            CityTotals(visitDays = row.visitDays, stayCount = row.stayCount, lastMs = row.lastMs)
        }

    override fun observeCityPlaces(cityCode: String): Flow<List<CityPlace>> =
        placeDao.observeCityPlaces(cityCode).map { rows ->
            rows.map { place ->
                CityPlace(
                    id = place.id,
                    label = place.label,
                    latitude = place.latitude,
                    longitude = place.longitude,
                )
            }
        }

    override fun observeCityVisits(
        cityCode: String,
        limit: Int,
    ): Flow<List<CityVisit>> =
        placeDao.observeCityVisits(cityCode, limit).map { rows ->
            rows.map { row ->
                CityVisit(
                    dayKey = DayKey(row.dayKey),
                    startMs = row.startMs,
                    endMs = row.endMs,
                    unitName =
                        CityUnitRules.unitName(
                            district = row.countyName,
                            city = row.cityName,
                            province = null,
                        ),
                )
            }
        }

    override suspend fun renamePlace(
        id: Long,
        label: String,
    ) {
        placeDao.rename(id, label.trim(), LabelSource.MANUAL)
    }

    override suspend fun suppressPlace(id: Long) {
        database.withTransaction {
            placeDao.suppress(id)
            // 「家」被删掉之后就不能再拿它算距离：观察方看到的是一个隐藏地点。
            // 软删的行还参与停留匹配，所以角色必须单独清掉。
            placeDao.clearRoleOf(id)
        }
    }

    override suspend fun setPlaceRole(
        id: Long,
        role: String,
    ) {
        val target = if (role in PlaceRole.assignable) role else PlaceRole.NONE
        // 读 → 清同角色 → 写，必须在同一个事务里，否则中途失败会留下两个「家」。
        database.withTransaction {
            val place = placeDao.all().firstOrNull { it.id == id } ?: return@withTransaction
            if (target == PlaceRole.NONE) {
                placeDao.clearRoleOf(id)
                return@withTransaction
            }
            placeDao.clearRole(target, id)
            placeDao.setRole(id, target)
            // 自动名（「大世界(地铁站)」）换成人话；用户自己起的名字不动
            val label = roleLabels.of(target)
            if (label != null && roleLabels.shouldRelabel(place.labelSource)) {
                placeDao.rename(id, label, LabelSource.MANUAL)
            }
        }
    }

    override fun observePlaceByRole(role: String): Flow<PlaceSummary?> =
        placeDao.observeByRole(role)

    override suspend fun mergePlaces(
        fromId: Long,
        toId: Long,
    ): Boolean {
        if (fromId == toId) return false

        // 读和写放在同一个事务里：中途被取消（合并后立刻按返回键）或进程被杀时，
        // 不能停在「停留已改判、源行还在」这种半完成状态。
        return database.withTransaction {
            val all = placeDao.all()
            val from = all.firstOrNull { it.id == fromId } ?: return@withTransaction false
            val to = all.firstOrNull { it.id == toId } ?: return@withTransaction false

            val distance = distanceMeters(from.toGeoPoint(), to.toGeoPoint())
            // 候选列表只给可覆盖的距离，这里再挡一次：超过半径上限的合并注定被下一次
            // 重算重建出来，宁可不做，也不要把源地点删掉。
            if (!PlaceMerge.isCoverable(distance)) return@withTransaction false

            // 半径要先撑大：源行删掉之后，重算只能靠这个半径把停留判回目标。
            placeDao.updateRadius(
                to.id,
                PlaceMerge.mergedRadius(
                    toRadiusMeters = to.radiusMeters,
                    distanceMeters = distance,
                    fromRadiusMeters = from.radiusMeters,
                ),
            )
            stayDao.reassignPlace(from.id, to.id)
            // 用户给源地点起过名字、目标还没名字时，把名字接过来，别让命名白丢
            if (to.label.isNullOrBlank() && !from.label.isNullOrBlank()) {
                placeDao.rename(to.id, from.label, from.labelSource)
            }
            // 角色也跟着搬：标过的「家」不能因为合并就消失。
            // 两边都标过时保留目标那个，源行的角色随行一起删掉即可。
            if (PlaceRole.isAssigned(from.role) && !PlaceRole.isAssigned(to.role)) {
                placeDao.clearRole(from.role, to.id)
                placeDao.setRole(to.id, from.role)
            }
            // 行政区归属同理：目标没有县时从源行搬过来。
            // 不搬的话，合并之后那个县会从「去过的县」里凭空消失，而且很难复现。
            if (to.countyCode == null && from.countyCode != null) {
                placeDao.setRegion(
                    id = to.id,
                    provinceCode = from.provinceCode,
                    provinceName = from.provinceName,
                    cityCode = from.cityCode,
                    cityName = from.cityName,
                    countyCode = from.countyCode,
                    countyName = from.countyName,
                )
            }
            placeDao.touch(to.id, maxOf(to.lastSeenMs, from.lastSeenMs))
            placeDao.delete(from.id)
            true
        }
    }

    override fun observePlace(id: Long): Flow<PlaceSummary?> = placeDao.observeSummary(id)

    override suspend fun addPlace(
        point: GeoPoint,
        label: String,
    ): Long {
        val now = System.currentTimeMillis()
        val id =
            placeDao.insert(
                PlaceEntity(
                    latitude = point.latitude,
                    longitude = point.longitude,
                    label = label.trim(),
                    labelSource = LabelSource.MANUAL,
                    firstSeenMs = now,
                    lastSeenMs = now,
                ),
            )
        // 手动新增的地点也必须补归属：`enrich` 只在 label 为空时改名，
        // 所以这里不会动用户起的名字，但会把省 / 市 / 县写进去。
        // 少了这一步，手动加的地点永远缺席县级统计。
        autoNamer?.enrich(id, point)
        return id
    }

    override fun observeRoute(dayKey: DayKey): Flow<RouteOverride?> =
        routeDao.observeOfDay(dayKey.value).map { entity -> entity?.toRouteOverride() }

    override suspend fun saveRoute(
        dayKey: DayKey,
        route: RouteOverride,
    ) {
        routeDao.upsert(
            RouteOverrideEntity(
                dayKey = dayKey.value,
                startMs = route.startMs,
                endMs = route.endMs,
                points = encodePoints(route.segments),
                distanceMeters = route.distanceMeters,
                createdAtMs = route.createdAtMs,
            ),
        )
    }

    override suspend fun clearRoute(dayKey: DayKey) {
        routeDao.deleteDay(dayKey.value)
    }

    override fun observeEdit(dayKey: DayKey): Flow<TrackEdit?> =
        editDao.observeOfDay(dayKey.value).map { entity -> entity?.toTrackEdit() }

    override suspend fun saveEdit(
        dayKey: DayKey,
        edit: TrackEdit,
    ) {
        editDao.upsert(
            TrackEditEntity(
                dayKey = dayKey.value,
                segments = encodePoints(edit.segments),
                cutoffMs = edit.cutoffMs,
                updatedAtMs = edit.updatedAtMs,
            ),
        )
    }

    override suspend fun clearEdit(dayKey: DayKey) {
        editDao.deleteDay(dayKey.value)
    }

    override suspend fun backfillPlaces() {
        // 已经有地点说明回填过了。用户把所有地点都删掉的情况也走这里：
        // suppress 只置标志、行还在，count 依然 > 0，不会把删掉的地点重建回来。
        if (placeDao.count() > 0) return

        dayDao.keysWithData().forEach { key ->
            DayKeys.parse(key)?.let { recomputeDay(it) }
        }
    }

    override suspend fun deleteDay(dayKey: DayKey) {
        pointDao.deleteDay(dayKey.value)
        stayDao.deleteDay(dayKey.value)
        gapDao.deleteDay(dayKey.value)
        dayDao.deleteDay(dayKey.value)
        routeDao.deleteDay(dayKey.value)
        editDao.deleteDay(dayKey.value)
    }

    override suspend fun deleteAll() {
        pointDao.deleteAll()
        stayDao.deleteAll()
        gapDao.deleteAll()
        dayDao.deleteAll()
        placeDao.deleteAll()
        routeDao.deleteAll()
        editDao.deleteAll()
    }

    override suspend fun totalPointCount(): Int = pointDao.totalPointCount()

    /**
     * 把天、停留与地点拼成行程。
     *
     * 基准优先「家」，没有就取访问天数最多的地点。没有地点时无法判断「离开常驻地」，
     * 行程列表为空——界面上会提示把常去的地方标成家。
     *
     * 标记成「公司」的地点不参与出发判定：家在 A 城、公司在 B 城时，
     * 每个工作日的通勤都会满足「超过 30 km + 换城市」，不排除就会把行程列表塞满。
     */
    private fun buildTrips(
        days: List<DaySummary>,
        stays: List<StaySpan>,
        places: List<PlaceSummary>,
        home: PlaceSummary?,
        work: PlaceSummary?,
    ): List<TripSummary> {
        val basePlace = home?.place ?: places.firstOrNull()?.place ?: return emptyList()
        val base = basePlace.toGeoPoint()
        val baseName = CityLookup.nearest(base) ?: basePlace.label
        val labels = places.associate { it.place.id to it.place.label }
        val excludedPlaceIds = setOfNotNull(work?.place?.id)
        val staysByDay = stays.groupBy { it.dayKey.value }

        val tripDays =
            days.mapNotNull { day ->
                val key = DayKeys.parse(day.dateKey) ?: return@mapNotNull null
                TripDay(
                    dateKey = key,
                    distanceMeters = day.distanceMeters,
                    pointCount = day.pointCount,
                    stays =
                        staysByDay[day.dateKey].orEmpty().map { stay ->
                            TripStay(
                                dayKey = key,
                                startMs = stay.startMs,
                                endMs = stay.endMs,
                                point = stay.point,
                                label = stay.placeId?.let { id -> labels[id] },
                                placeId = stay.placeId,
                            )
                        },
                )
            }

        return TripPlanner.build(
            days = tripDays,
            base = base,
            baseName = baseName,
            excludedPlaceIds = excludedPlaceIds,
        )
    }

    /**
     * 把一段停留归到最近的地点，没有匹配就新建。
     *
     * 幂等：同一段停留被重复重算时，第二次会匹配到上一次建的地点，不会重复创建。
     * 新建的地点要立刻加进 [knownPlaces]，否则同一天的第二次停留会再建一个。
     */
    private suspend fun resolvePlace(
        stay: StaySegment,
        knownPlaces: MutableList<PlaceEntity>,
        autoName: Boolean,
    ): Long {
        val match =
            PlaceResolver.nearest(
                knownPlaces.map {
                    PlaceResolver.Candidate(
                        id = it.id,
                        point = it.toGeoPoint(),
                        radiusMeters = it.radiusMeters,
                    )
                },
                stay.point,
            )
        if (match != null) {
            placeDao.touch(match.id, stay.endMs)
            return match.id
        }

        val created =
            PlaceEntity(
                latitude = stay.point.latitude,
                longitude = stay.point.longitude,
                firstSeenMs = stay.startMs,
                lastSeenMs = stay.endMs,
            )
        val id = placeDao.insert(created)
        knownPlaces += created.copy(id = id)
        // 顺手取个名字。fire-and-forget，失败就保持「未命名」，不阻塞重算。
        // 导入期间传 false：那时可能一次新建几十个地点，联网请求应当由用户
        // 之后点「补全名称」触发。
        if (autoName) autoNamer?.enrich(id, stay.point)
        return id
    }

    override suspend fun backfillPlaceNames(): NamingResult =
        autoNamer?.backfill() ?: NamingResult(attempted = 0, named = 0)
}

/** 实体到领域模型的转换。集中放这里，避免各处重复写。 */
internal fun TrackPointEntity.toGeoPoint() =
    com.hmilyld.daytrail.core
        .GeoPoint(latitude = latitude, longitude = longitude)

/**
 * `track_point` 行 → 领域采样点。
 *
 * 画线、回放、纠偏、导出只需要时间戳、坐标与精度；
 * `is_mock` / `speed` / `bearing` / 同步字段留在存储层，别漏到界面上。
 */
internal fun TrackPointEntity.toSample() =
    TrackPointSample(
        timestampMs = timestampMs,
        point =
            com.hmilyld.daytrail.core
                .GeoPoint(latitude = latitude, longitude = longitude),
        accuracyMeters = accuracyMeters,
    )

/**
 * `track_day` 行 → 界面模型。
 *
 * 界面层不该看见 `TrackDayEntity` 的其余列（`trip_id`、以及将来可能加的列）。
 * 映射只在这里出现一次，改列名时只改这一处。
 */
internal fun TrackDayEntity.toDaySummary() =
    DaySummary(
        dateKey = dateKey,
        distanceMeters = distanceMeters,
        movingMillis = movingMillis,
        stoppedMillis = stoppedMillis,
        pointCount = pointCount,
        startedAt = startedAt,
        endedAt = endedAt,
    )

/** 地点实体到坐标。 */
internal fun PlaceEntity.toGeoPoint() =
    com.hmilyld.daytrail.core
        .GeoPoint(latitude = latitude, longitude = longitude)

/** 纠偏折线的 JSON 编解码。用 [lon, lat] 顺序，与 GeoJSON 一致。 */
private val routeJson = Json { ignoreUnknownKeys = true }

internal fun encodePoints(segments: List<List<GeoPoint>>): String =
    routeJson.encodeToString(
        segments.map { segment -> segment.map { listOf(it.longitude, it.latitude) } },
    )

internal fun decodePoints(text: String): List<List<GeoPoint>> =
    runCatching { routeJson.decodeFromString<List<List<List<Double>>>>(text) }
        .getOrDefault(emptyList())
        .map { segment ->
            segment.mapNotNull { pair ->
                if (pair.size >= 2) GeoPoint(pair[1], pair[0]) else null
            }
        }.filter { it.size >= 2 }

private fun RouteOverrideEntity.toRouteOverride(): RouteOverride =
    RouteOverride(
        startMs = startMs,
        endMs = endMs,
        segments = decodePoints(points),
        distanceMeters = distanceMeters,
        createdAtMs = createdAtMs,
    )

private fun TrackEditEntity.toTrackEdit(): TrackEdit =
    TrackEdit(
        segments = decodePoints(segments),
        cutoffMs = cutoffMs,
        updatedAtMs = updatedAtMs,
    )

/**
 * 停留行 → 界面模型。
 *
 * `label_source` 不进 [StaySpan]：它是「这个名字谁起的」，属于展示策略，
 * 需要时从 `place` 上取。把列全塞进界面模型，等于把 schema 的负担搬到界面。
 */
internal fun StaySegmentEntity.toSpan() =
    StaySpan(
        dayKey = DayKey(dayKey),
        startMs = startMs,
        endMs = endMs,
        point =
            com.hmilyld.daytrail.core
                .GeoPoint(latitude = latitude, longitude = longitude),
        radiusMeters = radiusMeters,
        placeId = placeId,
    )

/** 断点行 → 领域模型（`GapDetector` 产出的就是同一种形状）。 */
internal fun DayGapEntity.toDayGap() =
    com.hmilyld.daytrail.domain.DayGap(
        startMs = startMs,
        endMs = endMs,
        reason = reason,
    )

/**
 * 停留 → 地图标记的输入。
 *
 * 锚点取**地点坐标**而不是当天质心：同一天里出门前、回来后是两段停留，
 * 但落在同一个地点上，标记必须落在同一个像素（见 `StayMarkers`）。
 */
internal fun StaySpan.toMarkerStay(places: List<PlaceSummary>): StayMarkers.Stay {
    val anchor =
        placeId?.let { id ->
            places.firstOrNull { it.place.id == id }?.place?.let {
                com.hmilyld.daytrail.core
                    .GeoPoint(latitude = it.latitude, longitude = it.longitude)
            }
        }
    return StayMarkers.Stay(
        placeId = placeId,
        point = point,
        durationMs = durationMs,
        anchor = anchor,
    )
}

/** 今天（本地时区）的日期键。 */
fun todayKey(): DayKey = DayKeys.of(System.currentTimeMillis())

/** 到访城市：数据库行 → 领域模型。名称回退与后缀判定都走 [CityUnitRules]。 */
internal fun CityUnitRow.toCityUnit(): CityUnit {
    val province = provinceName.orEmpty()
    val city = CityUnitRules.cityName(cityName, province)
    return CityUnit(
        unitCode = unitCode,
        unitName = CityUnitRules.unitName(district = countyName, city = city, province = province),
        cityCode = cityCode.orEmpty(),
        cityName = city,
        provinceCode = provinceCode.orEmpty(),
        provinceName = province,
        visitDays = visitDays,
        stayCount = stayCount,
        lastMs = lastMs,
    )
}
