package com.hmilyld.daytrail.ui.theme

import androidx.compose.ui.unit.dp

/**
 * 间距标尺。
 *
 * 只取 4 的倍数，页面里不再出现 `PaddingValues(18.dp)` 这类随手写的数值。
 * 同一层级的元素用同一个档位，避免「这一页 12、那一页 14」的漂移。
 */
object TrailSpacing {
    /**
     * 光学修正：2dp。
     *
     * 文本基线、徽标与分隔线附近需要比 [xs] 更细的一档。它**不是**页面级间距，
     * 不要用它代替 [sm] / [md]——「这里就是差 2dp」和「这里应该留 8dp」是两种判断。
     */
    val hairline = 2.dp

    /** 标签与数值之间。 */
    val xs = 4.dp

    /**
     * 紧凑内边距：6dp。
     *
     * 药丸（状态胶囊、标签）的内边距落在 [xs] 与 [sm] 之间，两档都不合适：
     * 用 4 会显得挤，用 8 会让药丸变胖。
     */
    val tight = 6.dp

    /** 行内元素、图标与文字之间。 */
    val sm = 8.dp

    /**
     * 挤档：10dp。
     *
     * 列表行的上下内边距、卡片之间的间隔落在 [sm] 与 [md] 之间。
     * 用 8 会让长列表显得密，用 12 又拉得太开。
     */
    val snug = 10.dp

    /** 卡片内部的行间距。 */
    val md = 12.dp

    /**
     * 松档：14dp。
     *
     * 卡片内边距的一档：比 [md] 松、比 [lg] 紧。用 12 显得紧、用 16 又太占高度，
     * 而卡片在手机上通常是满宽，内边距的 2dp 差别很明显。
     */
    val roomy = 14.dp

    /** 卡片内边距、页面左右边距。 */
    val lg = 16.dp

    /** 卡片之间、分节之间。 */
    val xl = 24.dp

    /** 大分区间距。 */
    val xxl = 32.dp

    /** 空状态、引导页这类「整块留白」的上下边距。 */
    val huge = 48.dp

    /**
     * 最小触达目标：48dp。
     *
     * 无障碍要求可点区域不小于 48dp。它和 [huge] 数值相同但含义不同：
     * 一个是留白，一个是可点区域的下限，不要互相替代。
     */
    val minTouchTarget = 48.dp

    /** 页面左右边距。 */
    val gutter = 16.dp

    /** 宽屏页面左右边距。 */
    val gutterWide = 24.dp

    /** 正文最大宽度。再宽会拉成一行，中文很难读。 */
    val contentMaxWidth = 840.dp

    /** 宽屏断点：600dp 以上改用导航栏 + 左右分栏。 */
    val wideBreakpoint = 600.dp
}
