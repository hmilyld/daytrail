package com.hmilyld.daytrail.ui.components.map

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.GroundOverlay
import com.amap.api.maps.model.GroundOverlayOptions
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.LatLngBounds
import com.hmilyld.daytrail.domain.DensityView
import com.hmilyld.daytrail.domain.GeoBounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * 一生视图的密度点云。
 *
 * 为什么是一张**位图覆盖层**而不是几万个 marker：十万级采样点聚成格子后
 * 仍有几千到几万个，`addMarker` 到这个量级必然卡死，`Polyline` 也不行。
 * 位图只有一张，交给 `GroundOverlay` 拉伸到外接框上。
 *
 * 两个必须照做的细节：
 * - **位图的颜色是烘焙进去的**，所以 [Color] 进 `LaunchedEffect` 的 key。
 *   深色主题下如果沿用浅色位图，点云会变成一整块刺眼的浅色斑。
 * - **缩放要重新铺一次**：格子大小由外接框决定，范围一变就得重新聚合，
 *   这部分在 ViewModel 里完成（`DensityView` 变了，这里自然重建）。
 *
 * 位图在 IO 线程算，主线程只负责挂上去。`GroundOverlay` 不可点击，
 * 不会截断拖动与缩放手势。
 */
@Composable
fun DensityOverlay(
    amap: AMap?,
    view: DensityView?,
    fitKey: Any? = null,
) {
    val color = MaterialTheme.colorScheme.primary
    val paddingPx = with(LocalDensity.current) { 24.dp.roundToPx() }
    var overlay by remember { mutableStateOf<GroundOverlay?>(null) }

    // 镜头只在**范围变化**时落一次。
    // 录制中 `track_day` 每分钟重算一次，点位数据会跟着变；如果这里跟着重建，
    // 用户刚拖到的位置每分钟都会被拽回去一次。
    LaunchedEffect(amap, fitKey) {
        val target = view ?: return@LaunchedEffect
        if (amap == null) return@LaunchedEffect
        runCatching {
            amap.moveCamera(
                CameraUpdateFactory.newLatLngBounds(target.bounds.toLatLngBounds(), paddingPx),
            )
        }.onFailure { Log.d(TAG, "镜头落点失败：${it.message}") }
    }

    LaunchedEffect(amap, view, color) {
        overlay?.remove()
        overlay = null
        if (amap == null || view == null) {
            Log.d(TAG, "跳过：amap=${amap != null} view=${view != null}")
            return@LaunchedEffect
        }

        val bitmap = withContext(Dispatchers.Default) { DensityBitmap.render(view, color) }
        val result =
            runCatching {
                amap.addGroundOverlay(
                    GroundOverlayOptions()
                        .image(BitmapDescriptorFactory.fromBitmap(bitmap))
                        .positionFromBounds(view.bounds.toLatLngBounds())
                        .zIndex(OVERLAY_Z_INDEX),
                )
            }
        overlay = result.getOrNull()
        if (overlay == null) {
            Log.d(TAG, "覆盖层添加失败：${result.exceptionOrNull()?.message}")
        } else {
            Log.d(
                TAG,
                "覆盖层已添加：cells=${view.grid.cells.size} max=${view.grid.maxCount} " +
                    "bounds=${view.bounds} bitmap=${bitmap.width}x${bitmap.height}",
            )
        }
    }

    DisposableEffect(amap) {
        onDispose {
            overlay?.remove()
            overlay = null
        }
    }
}

/** 覆盖层压在其他覆盖物之上，但它自己不接收点击。 */
private const val OVERLAY_Z_INDEX = 1f

private const val TAG = "DensityOverlay"

private fun GeoBounds.toLatLngBounds(): LatLngBounds =
    LatLngBounds(
        LatLng(minLatitude, minLongitude),
        LatLng(maxLatitude, maxLongitude),
    )

/**
 * 把格子画成一张位图。
 *
 * 一个格子一个像素，按点数给不透明度。**高度方向要翻转**：
 * 位图的行号向下增长，而纬度向上增长；不翻的话整片轨迹会南北颠倒。
 *
 * 格子超过 [MAX_PIXELS] 时先按整数倍合并再画（换算成更粗的格子），
 * 这样「全世界」范围也不会生成一张几十兆的位图。
 */
internal object DensityBitmap {
    private const val MAX_PIXELS = 1024

    fun render(
        view: DensityView,
        color: Color,
    ): Bitmap {
        val cells = view.grid.cells
        val rowMin = cells.minOf { it.row }
        val rowMax = cells.maxOf { it.row }
        val colMin = cells.minOf { it.col }
        val colSpan = cells.maxOf { it.col } - colMin + 1
        val rowSpan = rowMax - rowMin + 1

        val scale = maxOf(1, ceil(maxOf(colSpan, rowSpan).toFloat() / MAX_PIXELS).toInt())
        val width = (colSpan + scale - 1) / scale
        val height = (rowSpan + scale - 1) / scale
        val sums = IntArray(width * height)
        cells.forEach { cell ->
            val x = (cell.col - colMin) / scale
            val y = (rowMax - cell.row) / scale
            sums[y * width + x] += cell.count
        }

        val base = color.toArgb()
        val maxSum = sums.max().coerceAtLeast(1)
        val rgb = base and 0x00FFFFFF
        val pixels =
            IntArray(sums.size) { index ->
                val count = sums[index]
                if (count <= 0) {
                    0
                } else {
                    val ratio = sqrt(count.toFloat() / maxSum)
                    val alpha = ((MIN_ALPHA + (1f - MIN_ALPHA) * ratio) * 255f).toInt()
                    (alpha shl 24) or rgb
                }
            }

        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    /** 最少也要有一点可见度，否则「只来过一次」的地方等于没画。 */
    private const val MIN_ALPHA = 0.12f
}
