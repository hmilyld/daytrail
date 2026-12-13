package com.hmilyld.daytrail.ui.screens.overview

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.export.WallpaperStyle
import com.hmilyld.daytrail.ui.components.trailSegmentedColors
import com.hmilyld.daytrail.ui.theme.TrailSpacing

/** 壁纸生成的状态。失败要把原因带回来，不能只说「失败」。 */
internal sealed interface WallpaperStatus {
    data object Idle : WallpaperStatus

    data object Working : WallpaperStatus

    data class Saved(
        val uri: Uri,
    ) : WallpaperStatus

    data class Failed(
        val reason: String,
    ) : WallpaperStatus
}

/**
 * 做成壁纸。
 *
 * 只有两个选项（深色 / 浅色）是有意的：能改的东西越多，越容易做出一张
 * 自己都不认识的图。轨迹配色固定为品牌色，底图不画、地名不写，
 * 这两条同时解决了隐私与「图上有别人的字」两种顾虑。
 */
@Composable
internal fun WallpaperSheet(
    style: WallpaperStyle,
    onStyleChange: (WallpaperStyle) -> Unit,
    status: WallpaperStatus,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val working = status is WallpaperStatus.Working

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text(text = stringResource(R.string.overview_wallpaper_title)) },
        text = {
            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(TrailSpacing.md),
            ) {
                Text(
                    text = stringResource(R.string.overview_wallpaper_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SingleChoiceSegmentedButtonRow {
                    WallpaperStyle.entries.forEachIndexed { index, entry ->
                        SegmentedButton(
                            selected = style == entry,
                            onClick = { onStyleChange(entry) },
                            shape =
                                SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = WallpaperStyle.entries.size,
                                ),
                            colors = trailSegmentedColors(),
                        ) {
                            Text(
                                text =
                                    stringResource(
                                        when (entry) {
                                            WallpaperStyle.DEEP ->
                                                R.string.overview_wallpaper_style_deep
                                            WallpaperStyle.PAPER ->
                                                R.string.overview_wallpaper_style_paper
                                        },
                                    ),
                            )
                        }
                    }
                }
                WallpaperStatusLine(status = status)
                if (status is WallpaperStatus.Saved) {
                    TextButton(onClick = onShare) {
                        Text(text = stringResource(R.string.overview_wallpaper_share))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = !working) {
                Text(text = stringResource(R.string.overview_wallpaper_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !working) {
                Text(text = stringResource(R.string.action_close))
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    )
}

@Composable
private fun WallpaperStatusLine(status: WallpaperStatus) {
    val text =
        when (status) {
            WallpaperStatus.Idle -> return
            WallpaperStatus.Working -> stringResource(R.string.overview_wallpaper_working)
            is WallpaperStatus.Saved -> stringResource(R.string.overview_wallpaper_saved)
            is WallpaperStatus.Failed ->
                stringResource(R.string.overview_wallpaper_failed, status.reason)
        }
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color =
            if (status is WallpaperStatus.Failed) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
    )
}

/** 分享已经保存到相册的那张图。用相册给的 `content://`，不额外引 FileProvider。 */
internal fun shareWallpaper(
    context: Context,
    uri: Uri,
) {
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    runCatching {
        context.startActivity(Intent.createChooser(send, null))
    }
}

/** 壁纸尺寸里的最小边下限，避免在小窗模式下生成一张缩略图。 */
internal const val MIN_WALLPAPER_SIDE_PX = 720
