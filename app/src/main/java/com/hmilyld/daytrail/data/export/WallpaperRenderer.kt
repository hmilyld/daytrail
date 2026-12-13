package com.hmilyld.daytrail.data.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.hmilyld.daytrail.domain.WallpaperData
import com.hmilyld.daytrail.domain.WallpaperFit
import kotlin.math.max
import kotlin.math.min

/**
 * 壁纸的配色。
 *
 * 这里**刻意不复用应用的 `colorScheme`**：壁纸是一张要挂到桌面上的图，
 * 不是界面的一层。它会脱离应用主题被单独查看、分享、打印，
 * 所以浅深两套是固定的品牌色值，深色下不跟着系统深浅走。
 */
enum class WallpaperStyle {
    /** 深色底 + 浅蓝轨迹。 */
    DEEP,

    /** 浅色底 + 品牌蓝轨迹。 */
    PAPER,
}

/**
 * 把轨迹画成一张壁纸。
 *
 * 不用地图截图（`getMapScreenShot`）：那要看底图瓦片、依赖 ARM 原生库，
 * 模拟器上完全不可用，还会把高德 logo 带进分享图。
 * 纯色底 + 轨迹本来就是「隐藏底图」那种更耐看的形式，也不需要联网。
 */
object WallpaperRenderer {
    /** 深色：与应用的深色背景同源，轨迹用浅蓝保证在暗底上清楚。 */
    private const val DEEP_BACKGROUND = 0xFF12151A.toInt()
    private const val DEEP_LINE = 0xFFA8C3FF.toInt()
    private const val DEEP_TEXT = 0xFFE7EAEF.toInt()

    /** 浅色：应用底色 + 品牌蓝。 */
    private const val PAPER_BACKGROUND = 0xFFF5F7FA.toInt()
    private const val PAPER_LINE = 0xFF1D4ED8.toInt()
    private const val PAPER_TEXT = 0xFF15171C.toInt()

    fun render(
        data: WallpaperData,
        style: WallpaperStyle,
        widthPx: Int,
        heightPx: Int,
        title: String,
        subtitle: String,
    ): Bitmap? {
        if (widthPx <= 0 || heightPx <= 0) return null
        val points = data.segments.flatten()
        if (points.isEmpty()) return null

        val projection = WallpaperFit.fit(points, widthPx, heightPx) ?: return null
        val background = if (style == WallpaperStyle.DEEP) DEEP_BACKGROUND else PAPER_BACKGROUND
        val lineColor = if (style == WallpaperStyle.DEEP) DEEP_LINE else PAPER_LINE
        val textColor = if (style == WallpaperStyle.DEEP) DEEP_TEXT else PAPER_TEXT

        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(background)

        val strokePx = max(2f, min(widthPx, heightPx) * 0.0018f)
        val linePaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = lineColor
                this.style = Paint.Style.STROKE
                strokeWidth = strokePx
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                alpha = 235
            }
        val dotPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = lineColor
                this.style = Paint.Style.FILL
                alpha = 235
            }

        data.segments.forEach { segment ->
            when {
                segment.size >= 2 -> {
                    val path = Path()
                    segment.forEachIndexed { index, point ->
                        val x = projection.x(point.longitude)
                        val y = projection.y(point.latitude)
                        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    canvas.drawPath(path, linePaint)
                }

                segment.size == 1 -> {
                    val point = segment.first()
                    canvas.drawCircle(
                        projection.x(point.longitude),
                        projection.y(point.latitude),
                        strokePx * 1.6f,
                        dotPaint,
                    )
                }
            }
        }

        val margin = widthPx * 0.09f
        val titlePaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = heightPx * 0.026f
            }
        val subtitlePaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = heightPx * 0.016f
                alpha = 180
            }
        val baseline = heightPx - margin
        canvas.drawText(subtitle, margin, baseline, subtitlePaint)
        canvas.drawText(
            title,
            margin,
            baseline - subtitlePaint.textSize * 1.6f,
            titlePaint,
        )

        return bitmap
    }
}
