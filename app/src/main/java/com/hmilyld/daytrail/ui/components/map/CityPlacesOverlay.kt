package com.hmilyld.daytrail.ui.components.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.LatLngBounds
import com.amap.api.maps.model.Marker
import com.amap.api.maps.model.MarkerOptions
import com.hmilyld.daytrail.domain.CityPlace

/**
 * 城市详情里的地点标记。
 *
 * 只画**地点**，不画轨迹折线：这一页回答「这个市我去过哪些地方」，
 * 一条几十公里的折线在这里既放不下也读不出信息。点云属于总览的比例尺，
 * 不在这里重复。
 *
 * 两条硬约束（4.16 / 4.49）：
 * - 地图是全局单例，**只移除自己的 marker**，绝不 `map.clear()`；
 * - 镜头只在城市或地点集合变化时落一次，不做自动跟随。
 */
@Composable
fun CityPlacesOverlay(
    amap: AMap?,
    places: List<CityPlace>,
    fitKey: Any?,
) {
    val paddingPx = with(LocalDensity.current) { 32.dp.roundToPx() }
    var markers by remember { mutableStateOf<List<Marker>>(emptyList()) }

    LaunchedEffect(amap, places) {
        markers.forEach { marker -> marker.remove() }
        markers = emptyList()
        val map = amap ?: return@LaunchedEffect
        markers =
            places.mapNotNull { place ->
                runCatching {
                    map.addMarker(
                        MarkerOptions()
                            .position(LatLng(place.latitude, place.longitude))
                            .title(place.label.orEmpty())
                            .icon(
                                BitmapDescriptorFactory.defaultMarker(
                                    BitmapDescriptorFactory.HUE_AZURE,
                                ),
                            ),
                    )
                }.getOrNull()
            }
    }

    LaunchedEffect(amap, fitKey, places) {
        val map = amap ?: return@LaunchedEffect
        if (places.isEmpty()) return@LaunchedEffect
        val bounds =
            LatLngBounds(
                LatLng(places.minOf { it.latitude }, places.minOf { it.longitude }),
                LatLng(places.maxOf { it.latitude }, places.maxOf { it.longitude }),
            )
        runCatching { map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, paddingPx)) }
    }

    DisposableEffect(amap) {
        onDispose {
            markers.forEach { marker -> marker.remove() }
            markers = emptyList()
        }
    }
}
