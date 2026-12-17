package com.hmilyld.daytrail.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 固定品牌色，来自「路石」软陶图标：燕麦纸、苔墨、赤陶、赭石。
 *
 * 地图类应用需要稳定的轨迹线颜色，因此关闭动态取色，
 * 所有颜色只从这里取，不在页面里写死十六进制值。
 *
 * **浅色与深色必须用不同档位**：同一个色值在两种背景上不可能同时满足
 * WCAG AA（4.5:1）。每个色相都按「浅色用深一点、深色用浅一点」拆开。
 *
 * 括号里的比值是用 WCAG 相对亮度公式实测的，修改颜色时请重新计算并更新注释。
 */
internal object TrailColors {
    // ---- 默认主题「苔石」主色：苔墨（主按钮、选中态、轨迹线）----

    /** 浅色主题 primary。在燕麦纸 #F3EADC 上 7.84:1，暖白字在其上 9.05:1。 */
    val Moss40 = Color(0xFF264E40)

    /** 深色主题 primary。与松墨夜 #141A17 上 9.94:1，深墨字在其上 9.41:1。 */
    val Moss80 = Color(0xFFA6CBB5)

    val Moss90 = Color(0xFFD4EBDD)
    val Moss10 = Color(0xFF0B2219)

    /** 浅色下的主色容器，配 [OnMossContainerLight] 10.39:1。 */
    val MossContainerLight = Color(0xFFD8E6DB)
    val OnMossContainerLight = Color(0xFF123528)

    /** 深色下的主色容器，配 [Moss90] 7.80:1。 */
    val MossContainerDark = Color(0xFF234B3D)

    /** 浅色主色上的文字与图标。不用纯白，避免在暖底上显得发冷。 */
    val MossOnLight = Color(0xFFFFFBF2)

    // ---- 强调色：记录中 / 当前位置 / 今天（赤陶）----

    /** 浅色 secondary。在燕麦纸 #F3EADC 上 4.51:1，暖白字在其上 5.14:1。 */
    val Clay40 = Color(0xFFB4482B)

    /** 深色 secondary。与松墨夜 #141A17 上 10.38:1。 */
    val Clay80 = Color(0xFFFFB59D)

    val Clay90 = Color(0xFFFFDACC)
    val Clay10 = Color(0xFF4F1608)
    val ClayOnLight = Color(0xFFFFF9F1)

    /** 浅色下的赤陶容器，配 [OnClayContainerLight] 11.04:1。 */
    val ClayContainerLight = Color(0xFFF6DCCF)
    val OnClayContainerLight = Color(0xFF4A1B0F)

    /** 深色下的赤陶容器，配 [Clay90] 9.36:1。 */
    val ClayContainerDark = Color(0xFF5A2619)

    // ---- 提醒色：数据缺失 / 暂停（赭石）----

    /** 浅色 tertiary。在燕麦纸 #F3EADC 上 4.72:1，暖白字在其上 5.37:1。 */
    val Ochre40 = Color(0xFF8C5E1B)

    /** 深色 tertiary。与松墨夜 #141A17 上 9.76:1。 */
    val Ochre80 = Color(0xFFE9B96A)

    val OchreOnLight = Color(0xFFFFF9EE)
    val OchreContainerLight = Color(0xFFF6E4C1)
    val OnOchreContainerLight = Color(0xFF33230A)
    val OchreOnDark = Color(0xFF402C0D)
    val OchreContainerDark = Color(0xFF433216)
    val OnOchreContainerDark = Color(0xFFFBE3BC)

    // ---- 错误色：砖红（始终配合图标或文案）----

    /** 浅色 error。在燕麦纸 #F3EADC 上 6.27:1，暖白字在其上 7.16:1。 */
    val Brick40 = Color(0xFF9A2F26)

    /** 深色 error。与松墨夜 #141A17 上 10.38:1。 */
    val Brick80 = Color(0xFFFFB4A8)

    val BrickOnLight = Color(0xFFFFF9F4)
    val BrickContainerLight = Color(0xFFF9DAD4)
    val OnBrickContainerLight = Color(0xFF3F0C08)
    val BrickOnDark = Color(0xFF5A130E)
    val BrickContainerDark = Color(0xFF7A231B)
    val OnBrickContainerDark = Color(0xFFFFDAD4)

    /**
     * 热力方块上的字色。
     *
     * 不随主题变化：色块本身就是背景，主题的 onSurface 在深色下是浅字、
     * 浅色下是深字，直接套上去总有一种主题会看不清。
     */
    val OnHeatDark = Color(0xFF0B1F18)
    val OnHeatLight = Color(0xFFFFFDF8)

    // ---- 中性色（浅色）：燕麦纸 ----

    val SurfaceLight = Color(0xFFF3EADC)

    /** 卡片的暖白纸色：不用纯白，避免与燕麦纸底并排时卡片刺眼。 */
    val SurfaceContainerLowestLight = Color(0xFFFFFDF8)
    val SurfaceContainerLowLight = Color(0xFFFBF6EC)
    val SurfaceContainerLight = Color(0xFFF7F0E3)
    val SurfaceContainerHighLight = Color(0xFFEEE3D0)
    val SurfaceContainerHighestLight = Color(0xFFE7D9C2)
    val OnSurfaceLight = Color(0xFF1E2A24)
    val OnSurfaceVariantLight = Color(0xFF5B635B)
    val OutlineLight = Color(0xFFDCCDB7)

    /** 分隔线统一用 onSurface 14%，深浅底上对比一致（不透明或带色都会偏重）。 */
    val OutlineVariantLight = Color(0x241E2A24)

    // ---- 中性色（深色）：松墨夜 ----

    val SurfaceDark = Color(0xFF141A17)
    val SurfaceContainerLowestDark = Color(0xFF0F1411)
    val SurfaceContainerLowDark = Color(0xFF1A221E)
    val SurfaceContainerDark = Color(0xFF1E2822)
    val SurfaceContainerHighDark = Color(0xFF26322B)
    val SurfaceContainerHighestDark = Color(0xFF2F3D35)
    val OnSurfaceDark = Color(0xFFECE6D8)
    val OnSurfaceVariantDark = Color(0xFFB4B6A8)
    val OutlineDark = Color(0xFF3A453D)
    val OutlineVariantDark = Color(0x24ECE6D8)
}
