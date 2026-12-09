package com.hmilyld.daytrail.ui.components.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.amap.api.maps.AMap
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.Polyline
import com.amap.api.maps.model.PolylineOptions
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.domain.TrackSimplifier

/** 行程地图上的一天：折线分段 + 颜色。 */
data class TripMapDay(
    val dateKey: String,
    val segments: List<List<GeoPoint>>,
    val colorArgb: Int,
)

/**
 * 多日行程折线。
 *
 * 只负责画线和缩放到整段行程；停留、起终点标记留给单日详情。
 * 覆盖物归自己清理，绝不调用 `map.clear()`——地图实例是全局复用的。
 */
@Composable
fun TripMapOverlay(
    amap: AMap?,
    days: List<TripMapDay>,
) {
    val currentAmap by rememberUpdatedState(amap)
    val overlay = remember { TripOverlayHandle() }

    DisposableEffect(overlay) {
        onDispose { overlay.clear() }
    }

    LaunchedEffect(currentAmap, days) {
        val map = currentAmap ?: return@LaunchedEffect
        overlay.clear()
        val allPoints = mutableListOf<GeoPoint>()

        days.forEach { day ->
            day.segments.forEach { segment ->
                if (segment.size < 2) return@forEach
                val drawn = TrackSimplifier.simplify(segment)
                val line: Polyline =
                    map.addPolyline(
                        PolylineOptions()
                            .addAll(drawn.map { LatLng(it.latitude, it.longitude) })
                            .color(day.colorArgb)
                            .width(12f)
                            .setUseTexture(false),
                    )
                overlay.polylines += line
                allPoints += drawn
            }
        }

        if (allPoints.isNotEmpty()) {
            fitBounds(map, allPoints)
        }
    }
}

private class TripOverlayHandle {
    val polylines = mutableListOf<Polyline>()

    fun clear() {
        polylines.forEach { runCatching { it.remove() } }
        polylines.clear()
    }
}
