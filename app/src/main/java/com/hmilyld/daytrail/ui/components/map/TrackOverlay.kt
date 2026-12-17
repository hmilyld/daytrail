package com.hmilyld.daytrail.ui.components.map

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.model.BitmapDescriptor
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.LatLngBounds
import com.amap.api.maps.model.Marker
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.Polyline
import com.amap.api.maps.model.PolylineOptions
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.core.distanceMeters
import com.hmilyld.daytrail.domain.StayMarkers
import com.hmilyld.daytrail.domain.TrackSimplifier

/**
 * 轨迹覆盖层。
 *
 * 负责把一天的轨迹画到地图上：
 * - 折线按断点分段（断点两侧不连直线）
 * - 起点赤陶、终点苔墨、停留赭石，都是圆点而不是水滴图钉
 * - 起终点落在停留标记上时不再重复绘制（同一天同一地点只留一个点）
 * - 可选画出每个采样点，让「每隔几分钟一个点」这件事一眼可见
 * - 自动缩放到轨迹范围
 *
 * 高德地图是 View 体系，覆盖物只能通过 `AMap.addPolyline` / `addMarker` 添加，
 * 这里用一个 Composable 管理这些覆盖物的生命周期。
 *
 * **覆盖物按用途分成四组独立维护**（折线 / 起终点 / 停留 / 采样点）：
 * 录制中每分钟都会来一个新点，如果整层重建，一次要 remove + add 几百个标记。
 * 分组之后只有真正变化的那组会动，折线在分段数不变时就地 `setPoints`。
 */
@Composable
fun TrackOverlay(
    amap: AMap?,
    /**
     * 已按「数据缺失」切好的段。
     *
     * 分段必须由 ViewModel 用 `TrackDisplay` 计算（精度筛 → 毛刺修复 → 切段），
     * 不能在地图层用「距离 > 2km」简单判断——省电档采样间隔是分钟级，
     * 正常驾驶时相邻点相距 2–5 公里很常见，按距离切会把完整行程切成十几截。
     */
    segments: List<List<GeoPoint>>,
    /** 停留点。只放足够长的停留，避免满屏图钉。已按地点聚合，画在地点锚点上。 */
    stays: List<GeoPoint>,
    /**
     * 有标记的停留各自的质心。
     *
     * 判断「起点/终点是不是已经在某个停留里」必须看它而不是 [stays]：合并过的地点
     * 半径有几百米，锚点可能离当次停留的质心很远，只看锚点会让起终点重新冒出来。
     */
    stayCentroids: List<GeoPoint> = emptyList(),
    polylineColor: Int,
    /**
     * 是否自动缩放镜头以看全轨迹。
     *
     * 录制中必须传 false：轨迹每分钟更新一次，每次自动缩放会把用户
     * 拖动的地图反复拽回。录制结束后再缩一次。
     */
    autoFit: Boolean = true,
    /** 自动缩放的去重键。换天或点数变化时才重新缩放。 */
    fitKey: Any? = null,
    /** 是否画出每个采样点。单日详情打开，今日页关闭（录制中会频繁重建）。 */
    sampleDots: Boolean = false,
    /**
     * 是否在画之前再抽稀一次。
     *
     * 手动微调的折线必须传 false：用户刚拖出来的顶点如果还在一条直线上，
     * Douglas-Peucker 会把它当共线点删掉，保存后「点没了」。
     */
    simplify: Boolean = true,
) {
    val currentAmap by rememberUpdatedState(amap)
    val density = LocalDensity.current

    val startColor = MaterialTheme.colorScheme.secondary.toArgb()
    val endColor = MaterialTheme.colorScheme.primary.toArgb()
    val stayColor = MaterialTheme.colorScheme.tertiary.toArgb()
    val sampleColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()

    val startIcon =
        remember(startColor, density) { MapIcons.dot(startColor, dpToPx(13.dp, density)) }
    val endIcon = remember(endColor, density) { MapIcons.dot(endColor, dpToPx(13.dp, density)) }
    val stayIcon = remember(stayColor, density) { MapIcons.dot(stayColor, dpToPx(11.dp, density)) }
    val sampleIcon =
        remember(sampleColor, density) {
            MapIcons.dot(sampleColor, dpToPx(4.dp, density))
        }

    // 覆盖物持有者：四组覆盖物各自清理，避免残留
    val overlay = remember { OverlayHandle() }

    DisposableEffect(overlay) {
        onDispose { overlay.clear() }
    }

    // 已经缩放过的键。避免轨迹更新时反复抢镜头。
    var fittedKey by remember { mutableStateOf<Any?>(null) }

    val allPoints = remember(segments) { segments.flatten() }
    val startPoint = allPoints.firstOrNull()
    val endPoint = allPoints.lastOrNull()

    // ---- 折线：分段数不变时就地换点集 ----
    LaunchedEffect(currentAmap, segments, simplify, polylineColor) {
        val map = currentAmap ?: return@LaunchedEffect
        overlay.syncPolylines(
            map = map,
            segments = segments.map { if (simplify) TrackSimplifier.simplify(it) else it },
            color = polylineColor,
        )
    }

    // ---- 起终点：只有两个标记，随最新点移动 ----
    // `stays` / `stayCentroids` 参与判定「这个端点是不是已经在停留标记下面」，
    // 它们是结构相等的 List，内容没变就不会重启这个 effect。
    LaunchedEffect(
        currentAmap,
        startPoint,
        endPoint,
        stays,
        stayCentroids,
        startIcon,
        endIcon,
    ) {
        val map = currentAmap ?: return@LaunchedEffect
        overlay.syncEndpoints(
            map = map,
            start = startPoint,
            end = endPoint,
            covered = { point -> coveredByStay(point, stays, stayCentroids) },
            startIcon = startIcon,
            endIcon = endIcon,
        )
    }

    // ---- 停留标记：停留没变就不重建（结构相等比较） ----
    LaunchedEffect(currentAmap, stays, stayIcon) {
        val map = currentAmap ?: return@LaunchedEffect
        overlay.syncStays(map = map, stays = stays, icon = stayIcon)
    }

    // ---- 采样点：新点追加而不是整层重建 ----
    LaunchedEffect(currentAmap, allPoints, sampleDots, sampleIcon) {
        val map = currentAmap ?: return@LaunchedEffect
        val drawable =
            when {
                !sampleDots -> emptyList()
                // 点太多就跳过：给一整天的 400+ 个点逐个建 Marker 会明显卡顿。
                allPoints.size > MAX_SAMPLE_DOTS -> emptyList()
                else -> allPoints
            }
        overlay.syncDots(map = map, points = drawable, icon = sampleIcon)
    }

    // 缩放到轨迹范围。单独一个 effect：`fitKey` 必须出现在 key 里，
    // 否则它变了 effect 不会重启——回放开始/结束那次「缩放到全览」根本不会发生，
    // 起步的缩放会停在用户之前拖到的地方（放大时回放抖动会被成倍放大）。
    //
    // 只在一个「键」第一次出现时缩一次：录制中 autoFit=false 完全不缩，
    // 单日详情按日期键缩一次，之后用户拖动地图不会被拽回。
    LaunchedEffect(currentAmap, autoFit, fitKey, segments) {
        val map = currentAmap ?: return@LaunchedEffect
        if (!autoFit || fittedKey == fitKey) return@LaunchedEffect
        if (allPoints.isEmpty()) return@LaunchedEffect
        fitBounds(map, allPoints)
        fittedKey = fitKey
    }
}

/**
 * 端点是否已经落在某个停留标记下面。
 *
 * 同时比锚点（[stays]）与质心（[stayCentroids]）：合并过的大地点锚点可能离当次
 * 停留几百米，只比锚点会让「在家开始、回家结束」的一天叠三个点。
 */
private fun coveredByStay(
    point: GeoPoint,
    stays: List<GeoPoint>,
    stayCentroids: List<GeoPoint>,
): Boolean =
    (stays + stayCentroids).any {
        distanceMeters(point, it) <= StayMarkers.ENDPOINT_MERGE_METERS
    }

/**
 * 覆盖物持有者。
 *
 * 四组覆盖物分开管理，是为了让「只有折线变了」的时候不去动标记，
 * 反过来也一样。任何一组重建前都先移除自己那一组，绝不 `map.clear()`——
 * 地图是全局单例（见 `MapViewCache`），清整张图会把别的图层一起清掉。
 */
private class OverlayHandle {
    private var boundMap: AMap? = null

    private val polylines = mutableListOf<Polyline>()
    private var polylineColor: Int = 0

    private val endpoints = mutableListOf<Marker>()
    private val stayMarkers = mutableListOf<Marker>()
    private val dots = mutableListOf<Marker>()

    /** 已经画出来的采样点，用于「新点只追加」的前缀比较。 */
    private val dotPoints = mutableListOf<GeoPoint>()

    /**
     * 换地图实例时把覆盖物全部丢掉重来。
     *
     * 正常情况下不会发生（`MapViewCache` 是单例），但覆盖物属于具体那一个
     * `AMap`，绑错了会画在已经销毁的地图上。
     */
    private fun bind(map: AMap) {
        if (boundMap === map) return
        clear()
        boundMap = map
    }

    fun clear() {
        polylines.removeEach { it.remove() }
        endpoints.removeEach { it.remove() }
        stayMarkers.removeEach { it.remove() }
        dots.removeEach { it.remove() }
        dotPoints.clear()
        polylineColor = 0
        boundMap = null
    }

    /**
     * 折线。
     *
     * 分段数没变就只 `setPoints`：录制中每分钟一次更新，重建意味着
     * 每段都 remove + add 一遍（还有一次 GPU 缓冲重建）。
     */
    fun syncPolylines(
        map: AMap,
        segments: List<List<GeoPoint>>,
        color: Int,
    ) {
        bind(map)
        // addPolyline 不接受少于两个点，先滤掉，保证下标与已有折线一一对应。
        val drawable = segments.filter { it.size >= 2 }
        val reusable = polylines.size == drawable.size && polylineColor == color
        if (reusable) {
            drawable.forEachIndexed { index, segment ->
                runCatching { polylines[index].setPoints(segment.map { it.toLatLng() }) }
            }
            return
        }

        polylines.removeEach { it.remove() }
        polylineColor = color
        drawable.forEach { segment ->
            polylines +=
                map.addPolyline(
                    PolylineOptions()
                        .addAll(segment.map { it.toLatLng() })
                        .color(color)
                        .width(12f)
                        .setUseTexture(false),
                )
        }
    }

    /** 起点与终点。落在停留上就不再画，否则同一天会叠三个点。 */
    fun syncEndpoints(
        map: AMap,
        start: GeoPoint?,
        end: GeoPoint?,
        covered: (GeoPoint) -> Boolean,
        startIcon: BitmapDescriptor,
        endIcon: BitmapDescriptor,
    ) {
        bind(map)
        endpoints.removeEach { it.remove() }

        if (start != null && !covered(start)) {
            endpoints +=
                map.addMarker(
                    MarkerOptions()
                        .position(start.toLatLng())
                        .icon(startIcon)
                        .anchor(0.5f, 0.5f)
                        .zIndex(POINT_Z_INDEX),
                )
        }
        if (end != null && !covered(end)) {
            endpoints +=
                map.addMarker(
                    MarkerOptions()
                        .position(end.toLatLng())
                        .icon(endIcon)
                        .anchor(0.5f, 0.5f)
                        .zIndex(POINT_Z_INDEX),
                )
        }
    }

    /** 停留标记。只有停留本身变化时才重建。 */
    fun syncStays(
        map: AMap,
        stays: List<GeoPoint>,
        icon: BitmapDescriptor,
    ) {
        bind(map)
        stayMarkers.removeEach { it.remove() }
        stays.forEach { stay ->
            stayMarkers +=
                map.addMarker(
                    MarkerOptions()
                        .position(stay.toLatLng())
                        .icon(icon)
                        .anchor(0.5f, 0.5f)
                        .zIndex(POINT_Z_INDEX),
                )
        }
    }

    /**
     * 采样点。
     *
     * 录制中每分钟多一个点，整层重建就是每分钟几百次 `addMarker`。
     * 这里比较前缀：已画的是新列表的前缀时只补新增的那几个。
     */
    fun syncDots(
        map: AMap,
        points: List<GeoPoint>,
        icon: BitmapDescriptor,
    ) {
        bind(map)
        val prefixSame = canAppendDots(drawn = dotPoints, next = points)
        if (!prefixSame) {
            dots.removeEach { it.remove() }
            dotPoints.clear()
        }
        for (index in dotPoints.size until points.size) {
            val point = points[index]
            dots +=
                map.addMarker(
                    MarkerOptions()
                        .position(point.toLatLng())
                        .icon(icon)
                        .anchor(0.5f, 0.5f)
                        .zIndex(SAMPLE_DOT_Z_INDEX),
                )
            dotPoints += point
        }
    }

    /** 逐个移除并清空。覆盖物可能已经被地图自己回收，`remove()` 失败不算错。 */
    private inline fun <T> MutableList<T>.removeEach(action: (T) -> Unit) {
        forEach { runCatching { action(it) } }
        clear()
    }
}

private fun dpToPx(
    dp: Dp,
    density: Density,
): Int = with(density) { dp.roundToPx() }

private fun GeoPoint.toLatLng(): LatLng = LatLng(latitude, longitude)

/** 采样点数量上限。超过就不再画点，只画线。 */
private const val MAX_SAMPLE_DOTS = 300

/** 采样点的层级，压在起点/终点/停留之下。 */
private const val SAMPLE_DOT_Z_INDEX = 1f

/** 起点/终点/停留的层级。 */
private const val POINT_Z_INDEX = 10f

/** 把镜头缩放到能看全整条轨迹。单个点或极近的点用固定缩放级别。 */
internal fun fitBounds(
    map: AMap,
    points: List<GeoPoint>,
) {
    if (points.isEmpty()) return

    if (points.size == 1) {
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(points.first().toLatLng(), 15f))
        return
    }

    val builder = LatLngBounds.Builder()
    points.forEach { builder.include(it.toLatLng()) }

    runCatching {
        map.moveCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 80))
    }.onFailure {
        // 所有点几乎重合时 newLatLngBounds 会失败，退化为固定缩放
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(points.first().toLatLng(), 15f))
    }
}
