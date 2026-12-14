package com.hmilyld.daytrail.domain

import kotlin.math.cos
import kotlin.math.max

/** 一段时间内所有采样点的外接框。 */
data class GeoBounds(
    val minLatitude: Double,
    val maxLatitude: Double,
    val minLongitude: Double,
    val maxLongitude: Double,
)

/**
 * 网格参数。
 *
 * [lonStep] 与 [latStep] 不相等：同样的地面距离，纬度越高对应的经度越多。
 * 不做这个补偿，高纬度地区的格子会被压成扁片，热区看起来像被横向拉伸。
 */
data class DensityPlan(
    val cellMeters: Double,
    val latStep: Double,
    val lonStep: Double,
)

/** 一个聚合后的格子。[latitude] / [longitude] 是格子中心附近的一个代表坐标。 */
data class DensityCell(
    val row: Int,
    val col: Int,
    val latitude: Double,
    val longitude: Double,
    val count: Int,
)

/** 数据库聚合出来的原始行：格子行列号与点数。 */
data class GridCellCount(
    val row: Int,
    val col: Int,
    val count: Int,
)

data class DensityGrid(
    val cells: List<DensityCell>,
    val maxCount: Int,
    val plan: DensityPlan,
)

/** 地图上要铺的范围与它的格子。 */
data class DensityView(
    val grid: DensityGrid,
    val bounds: GeoBounds,
)

/**
 * 「一生」视图的密度点云。
 *
 * 为什么不是每个点画一个半透明圆：同一条路会被采样几十次，叠透明度只能表达
 * 「待了多久」，表达不出「来过几次」。按格子聚合并用计数着色，
 * 才能回答「哪些地方我去得最多」。
 *
 * 格子**随外接框自适应**：网页版固定 140 米，因为那边总在小范围里看；
 * 这里会缩到全国甚至全世界，140 米的格子会密到糊成一片。
 * 目标是让最长的边大约 [TARGET_COLUMNS] 格，这样位图不会超过这个尺寸，
 * 画到地图上也还能看清单个城市。
 *
 * 聚合本身在 SQL 里做（见 `TrackPointDao.densityCells`），
 * 这里只负责几何：步长、格子中心、最大值。
 */
object LifetimeDensity {
    const val MIN_CELL_METERS = 140.0
    const val MAX_CELL_METERS = 5_000.0
    const val TARGET_COLUMNS = 400

    /** 一度纬度的米数。经度方向要乘 `cos(纬度)`。 */
    private const val METERS_PER_DEGREE = 111_320.0

    fun plan(bounds: GeoBounds): DensityPlan {
        val meanLatitude = (bounds.minLatitude + bounds.maxLatitude) / 2.0
        val latitudeSpan = (bounds.maxLatitude - bounds.minLatitude).coerceAtLeast(0.0)
        val longitudeSpan = (bounds.maxLongitude - bounds.minLongitude).coerceAtLeast(0.0)

        val heightMeters = latitudeSpan * METERS_PER_DEGREE
        val widthMeters = longitudeSpan * metersPerDegreeLongitude(meanLatitude)
        val longest = maxOf(widthMeters, heightMeters, 1.0)
        val cellMeters = (longest / TARGET_COLUMNS).coerceIn(MIN_CELL_METERS, MAX_CELL_METERS)

        return DensityPlan(
            cellMeters = cellMeters,
            latStep = cellMeters / METERS_PER_DEGREE,
            lonStep = cellMeters / metersPerDegreeLongitude(meanLatitude),
        )
    }

    fun grid(
        counts: List<GridCellCount>,
        plan: DensityPlan,
    ): DensityGrid =
        DensityGrid(
            cells =
                counts.map { cell ->
                    DensityCell(
                        row = cell.row,
                        col = cell.col,
                        latitude = cell.row * plan.latStep,
                        longitude = cell.col * plan.lonStep,
                        count = cell.count,
                    )
                },
            maxCount = counts.maxOfOrNull { it.count } ?: 0,
            plan = plan,
        )

    /** 聚合结果折成可直接交给地图层的东西；没有点时返回 null。 */
    fun view(
        counts: List<GridCellCount>,
        plan: DensityPlan,
    ): DensityView? {
        val bounds = boundsOf(counts, plan) ?: return null
        return DensityView(grid = grid(counts, plan), bounds = bounds)
    }

    /**
     * 一个格子在地图上占的经纬度范围，用来给覆盖层定边界。
     *
     * 行号 / 列号是**格子中心**：SQL 用 `ROUND(latitude / latStep)` 聚合，
     * 落进同一格的点在中心两侧各半格内。所以外接框也要各让出半格。
     * 少让这半格，整片点云会整体偏移半个格子——140 米格子时约 70 米，
     * 放大到街道级别就能看出与底图错位。
     */
    fun boundsOf(
        counts: List<GridCellCount>,
        plan: DensityPlan,
    ): GeoBounds? {
        if (counts.isEmpty()) return null
        return GeoBounds(
            minLatitude = (counts.minOf { it.row } - HALF_CELL) * plan.latStep,
            maxLatitude = (counts.maxOf { it.row } + HALF_CELL) * plan.latStep,
            minLongitude = (counts.minOf { it.col } - HALF_CELL) * plan.lonStep,
            maxLongitude = (counts.maxOf { it.col } + HALF_CELL) * plan.lonStep,
        )
    }

    private fun metersPerDegreeLongitude(latitude: Double): Double =
        METERS_PER_DEGREE * max(cos(Math.toRadians(latitude)), 0.05)

    /** 格子占中心两侧各半格，见 [boundsOf]。 */
    private const val HALF_CELL = 0.5
}
