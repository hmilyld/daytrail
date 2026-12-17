package com.hmilyld.daytrail.ui.theme

import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.glass.ContinuousRoundedCornerShape

/**
 * 圆角统一在这里定义，页面里不写 RoundedCornerShape(12.dp) 这类字面量。
 *
 * 靠拢 HyperOS 4 的柔和大圆角：整体比 Material 3 默认再大一档，
 * extraSmall 用于日历格等小方块，small 用于胶囊/输入，medium 用于次级块，
 * large 是内容卡与大弹层的默认值，extraLarge 留给底部导航与主操作胶囊。
 */
internal val DayTrailShapes =
    Shapes(
        extraSmall = ContinuousRoundedCornerShape(12.dp),
        small = ContinuousRoundedCornerShape(16.dp),
        medium = ContinuousRoundedCornerShape(24.dp),
        large = ContinuousRoundedCornerShape(32.dp),
        extraLarge = ContinuousRoundedCornerShape(40.dp),
    )

/** 底部弹层只圆上沿：与内容卡的 32dp 大圆角同一档，底边和屏幕齐平。 */
internal val DayTrailSheetShape =
    ContinuousRoundedCornerShape(
        topStart = 32.dp,
        topEnd = 32.dp,
        bottomEnd = 0.dp,
        bottomStart = 0.dp,
    )
