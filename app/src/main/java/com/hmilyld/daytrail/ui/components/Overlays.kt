package com.hmilyld.daytrail.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.ui.theme.DayTrailSheetShape
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import com.hmilyld.daytrail.ui.theme.dialogSurface
import com.hmilyld.daytrail.ui.theme.glassRimBorder
import com.hmilyld.daytrail.ui.theme.rimOutline
import com.hmilyld.daytrail.ui.theme.softShadow

/**
 * 统一的柔光对话框。
 *
 * 参数与 Material 3 的 `AlertDialog` 经典签名一致，但容器换成暖纸低层、
 * 去掉默认 tonalElevation，并叠上顶部亮边与柔影。页面里不要再直接写
 * `AlertDialog(...)`，否则弹层会回到没有纸感的默认样式。
 */
@Composable
fun DayTrailDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    val shape = MaterialTheme.shapes.extraLarge
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier.dialogSurface(shape),
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    )
}

/**
 * 统一的底部弹层：只圆上沿的 32dp 大圆角 + 暖纸容器 + 顶部亮边 + 自定义拖拽条。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayTrailBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = DayTrailSheetShape
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier.softShadow(shape, elevation = 10.dp).rimOutline(shape),
        sheetState = sheetState,
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        dragHandle = { DayTrailSheetDragHandle() },
        content = content,
    )
}

@Composable
private fun DayTrailSheetDragHandle() {
    Box(
        modifier =
            Modifier
                .padding(top = TrailSpacing.md, bottom = TrailSpacing.sm)
                .size(width = 36.dp, height = 4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)),
    )
}

/**
 * 统一的暖纸下拉菜单：圆角 24dp、暖纸底、顶部亮边与柔影。
 */
@Composable
fun DayTrailDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.softShadow(shape, elevation = 8.dp),
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = glassRimBorder(),
        content = content,
    )
}
