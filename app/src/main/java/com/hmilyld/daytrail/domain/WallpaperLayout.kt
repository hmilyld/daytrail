package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DayKey
import com.hmilyld.daytrail.core.GeoPoint
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min

/**
 * 壁纸的投影。
 *
 * 只用等距圆柱投影 + 纬度收缩：尺幅通常是一个城市到一个国家，
 * 在这种范围下它和墨卡托的差别小到看不出来，却能省掉一套投影预计算。
 *
 * [cosLatitude] 是为了**等比例**：同样的地面距离，高纬度对应的经度更多，
 * 不做补偿画出来的轨迹会被横向拉长。
 */
data class WallpaperProjection(
    val widthPx: Int,
    val heightPx: Int,
    val scale: Double,
    val offsetX: Double,
    val offsetY: Double,
    val cosLatitude: Double,
) {
    fun x(longitude: Double): Float = (offsetX + longitude * cosLatitude * scale).toFloat()

    fun y(latitude: Double): Float = (offsetY - latitude * scale).toFloat()
}

/** 壁纸绘制所需的全部数据。 */
data class WallpaperData(
    val segments: List<List<GeoPoint>>,
    val totalMeters: Double,
    val activeDays: Int,
    val firstDay: DayKey?,
    val lastDay: DayKey?,
)

object WallpaperFit {
    /** 四周留白，避免轨迹贴着屏幕边缘被裁掉。 */
    const val PADDING_FRACTION = 0.12

    /**
     * 把一段轨迹塞进给定画布。
     *
     * 返回 null 表示没有可画的点。单个点也会返回一个有效投影——
     * 那天只采到一个点时，壁纸应该是一个居中的点，而不是空图。
     */
    fun fit(
        points: List<GeoPoint>,
        widthPx: Int,
        heightPx: Int,
        paddingFraction: Double = PADDING_FRACTION,
    ): WallpaperProjection? {
        if (points.isEmpty() || widthPx <= 0 || heightPx <= 0) return null

        val cosLatitude =
            cos(Math.toRadians(points.sumOf { it.latitude } / points.size))
                .coerceAtLeast(0.05)
        val xs = points.map { it.longitude * cosLatitude }
        val ys = points.map { -it.latitude }
        val minX = xs.min()
        val maxX = xs.max()
        val minY = ys.min()
        val maxY = ys.max()

        val availableWidth = widthPx * (1.0 - 2.0 * paddingFraction)
        val availableHeight = heightPx * (1.0 - 2.0 * paddingFraction)
        val spanX = maxX - minX
        val spanY = maxY - minY

        val scale =
            when {
                spanX <= 0.0 && spanY <= 0.0 -> availableHeight
                spanX <= 0.0 -> availableHeight / spanY
                spanY <= 0.0 -> availableWidth / spanX
                else -> min(availableWidth / spanX, availableHeight / spanY)
            }

        return WallpaperProjection(
            widthPx = widthPx,
            heightPx = heightPx,
            scale = scale,
            offsetX = widthPx / 2.0 - (minX + maxX) / 2.0 * scale,
            offsetY = heightPx / 2.0 - (minY + maxY) / 2.0 * scale,
            cosLatitude = cosLatitude,
        )
    }
}

/**
 * 壁纸的点数上限。
 *
 * 「全部」范围可能有几十万个点，全画进一条 `Path` 会让生成卡上好几秒。
 * 按固定步长抽稀而不是按距离：步长抽稀不会改变形状，只是让线条略微抖一点，
 * 在壁纸这种缩得很小的画面上看不出来。
 */
object WallpaperSketch {
    const val DEFAULT_MAX_POINTS = 20_000

    fun thin(
        segments: List<List<GeoPoint>>,
        maxPoints: Int = DEFAULT_MAX_POINTS,
    ): List<List<GeoPoint>> {
        val total = segments.sumOf { it.size }
        if (total <= maxPoints || maxPoints <= 0) return segments
        if (total <= 0) return emptyList()

        val stride =
            ceil((total - 1).toDouble() / (maxPoints - 1).coerceAtLeast(1))
                .toInt()
                .coerceAtLeast(2)
        return segments.mapNotNull { segment ->
            when {
                segment.isEmpty() -> null
                segment.size <= 2 -> segment
                else -> {
                    val kept =
                        segment.filterIndexed { index, _ ->
                            index % stride == 0 || index == segment.lastIndex
                        }
                    kept.takeIf { it.size >= 2 }
                }
            }
        }
    }
}
