package com.hmilyld.daytrail.ui.components.map

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.domain.DensityView
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import com.hmilyld.daytrail.ui.theme.glassRimBorder
import com.hmilyld.daytrail.ui.theme.softShadow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 总览里的地图缩略卡。
 *
 * **这里故意不挂 `AmapView`**：地图实例是全局单例（4.16），缩略卡和全屏地图页
 * 同时挂载会互相把 View 从容器里摘走。缩略卡直接把密度位图画出来，
 * 点击才进真正的全屏地图页——顺带让 x86 模拟器上也能看到点云。
 *
 * 位图与全屏页共用 `DensityBitmap.render`，不二次渲染：范围不变时同一个
 * `DensityView` 只会算一次。
 *
 * [summary] 是读屏摘要（范围、里程、天数）。点云本身不可读，只给「看全部轨迹」
 * 这类动作名等于把内容全部丢掉。
 */
@Composable
fun DensityPreview(
    view: DensityView?,
    onClick: () -> Unit,
    summary: String,
    modifier: Modifier = Modifier,
    label: String,
) {
    val color = MaterialTheme.colorScheme.primary
    val bitmap by
        produceState<ImageBitmap?>(initialValue = null, view, color) {
            value =
                withContext(Dispatchers.Default) {
                    view?.let { density -> DensityBitmap.render(density, color).asImageBitmap() }
                }
        }
    // 点云本身对读屏只是一张图，必须换成文字：范围、里程、天数写在 summary 里。
    val description =
        if (view == null) {
            stringResource(R.string.overview_map_empty)
        } else {
            summary
        }

    Box(
        modifier =
            modifier
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) {
                    contentDescription = description
                    role = Role.Button
                },
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = stringResource(R.string.overview_map_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (image != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.90f),
                border = glassRimBorder(),
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(TrailSpacing.sm)
                        .softShadow(CircleShape, elevation = 3.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier =
                        Modifier.padding(
                            horizontal = TrailSpacing.sm,
                            vertical = TrailSpacing.xs,
                        ),
                )
            }
        }
    }
}
