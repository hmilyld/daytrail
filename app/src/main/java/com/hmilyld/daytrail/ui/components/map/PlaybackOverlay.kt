package com.hmilyld.daytrail.ui.components.map

import android.view.MotionEvent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.Marker
import com.amap.api.maps.model.MarkerOptions
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.domain.PlaybackFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.hypot

/**
 * 回放指针的覆盖层：只管理自己的那一个 Marker，绝不 `map.clear()`（地图是全局单例）。
 *
 * **跟随必须每帧做**：早期是 5Hz 跟一次相机，指针在两次之间往前漂一段、相机再把它
 * 拉回屏幕中心，地图看起来就是「前进—后退」地抖（实测快速路段一次能漂 10px）。
 * `moveCamera` 是瞬时设置，不会像 `animateCamera` 那样排队，所以每帧调用没问题；
 * 偏离中心不到 [MIN_FOLLOW_SHIFT_PX] 时跳过，慢速段和停留不必每帧重排底图。
 */
@Composable
fun PlaybackOverlay(
    amap: AMap?,
    /** 由界面层写的当前帧。按 State 读，不让每帧重组重建整层覆盖物。 */
    frame: State<PlaybackFrame?>,
    active: Boolean,
    follow: Boolean,
    onMapDragged: () -> Unit,
) {
    val density = LocalDensity.current
    val color = MaterialTheme.colorScheme.primary.toArgb()
    // 比采样点（4dp）和起终点（13dp）都大，一眼能认出「这是回放指针」。
    val icon = remember(color, density) { MapIcons.dot(color, dpToPx(20.dp, density)) }
    val currentFollow by rememberUpdatedState(follow)
    val currentOnDragged by rememberUpdatedState(onMapDragged)
    var marker by remember { mutableStateOf<Marker?>(null) }

    // 用户拖地图 = 关掉跟随。
    //
    // 不能用「抑制时间窗」判断：相机每帧都在程序化移动，时间窗会被每帧刷新，
    // 用户的拖动永远落在窗口里（0.4.0 之前就是这样，拖地图关不掉跟随）。
    // 触摸事件只有用户手势才会产生，程序化的 moveCamera 不会，所以按位移判定。
    val dragThresholdPx = remember(density) { dpToPx(DRAG_THRESHOLD, density) }
    DisposableEffect(amap, active, dragThresholdPx) {
        val map = amap
        if (map != null && active) {
            var downX = 0f
            var downY = 0f
            var dragged = false
            val listener =
                AMap.OnMapTouchListener { event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            downX = event.x
                            downY = event.y
                            dragged = false
                        }

                        MotionEvent.ACTION_MOVE -> {
                            if (!dragged) {
                                val dx = event.x - downX
                                val dy = event.y - downY
                                if (dx * dx + dy * dy >= dragThresholdPx * dragThresholdPx) {
                                    dragged = true
                                    currentOnDragged()
                                }
                            }
                        }

                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragged = false
                    }
                }
            runCatching { map.setOnMapTouchListener(listener) }
            onDispose { runCatching { map.setOnMapTouchListener(null) } }
        } else {
            onDispose {}
        }
    }

    // 用户重新打开跟随时，立刻把镜头拉回指针，不等下一个 tick。
    LaunchedEffect(amap, active, follow) {
        if (!active || !follow) return@LaunchedEffect
        val map = amap ?: return@LaunchedEffect
        val current = frame.value ?: return@LaunchedEffect
        followCamera(map, current.point)
    }

    LaunchedEffect(amap, active, icon) {
        val map = amap ?: return@LaunchedEffect
        if (!active) {
            marker?.remove()
            marker = null
            return@LaunchedEffect
        }

        while (isActive) {
            val current = frame.value
            if (current != null) {
                val position = LatLng(current.point.latitude, current.point.longitude)
                if (marker == null) {
                    marker =
                        map.addMarker(
                            MarkerOptions().position(position).icon(icon).anchor(0.5f, 0.5f),
                        )
                    // 第一帧：打开回放就自动把镜头切到指针位置。
                    followCamera(map, current.point)
                } else {
                    marker?.position = position
                    if (currentFollow && driftPx(map, current.point) >= MIN_FOLLOW_SHIFT_PX) {
                        followCamera(map, current.point)
                    }
                }
            }
            delay(FRAME_DELAY_MS)
        }
    }

    DisposableEffect(Unit) {
        onDispose { marker?.remove() }
    }
}

private fun followCamera(
    map: AMap,
    point: GeoPoint,
) {
    map.moveCamera(
        CameraUpdateFactory.newLatLng(LatLng(point.latitude, point.longitude)),
    )
}

/**
 * 指针离屏幕中心多少像素。
 *
 * 相机中心 `cameraPosition.target` 投影出来就是屏幕中心，两个屏幕坐标相减即可，
 * 不依赖 View 尺寸。投影还没准备好时按「需要跟随」处理，宁可多动一帧。
 */
private fun driftPx(
    map: AMap,
    point: GeoPoint,
): Float =
    runCatching {
        val pointScreen =
            map.projection.toScreenLocation(LatLng(point.latitude, point.longitude))
        val centerScreen = map.projection.toScreenLocation(map.cameraPosition.target)
        hypot(
            (pointScreen.x - centerScreen.x).toFloat(),
            (pointScreen.y - centerScreen.y).toFloat(),
        )
    }.getOrDefault(Float.MAX_VALUE)

private const val FRAME_DELAY_MS = 16L

/** 指针偏离屏幕中心超过这个像素才动相机。整数投影下 1f 就是 1~2px。 */
private const val MIN_FOLLOW_SHIFT_PX = 1f

/** 按下后移动超过这个距离才算「用户在拖地图」，避免轻点误关跟随。 */
private val DRAG_THRESHOLD = 8.dp

private fun dpToPx(
    dp: Dp,
    density: Density,
): Int = with(density) { dp.roundToPx() }
