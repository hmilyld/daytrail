package com.hmilyld.daytrail.ui.components.map

import com.hmilyld.daytrail.core.GeoPoint

/**
 * 采样点增量绘制的前缀判断（纯函数，可单测）。
 *
 * 录制中每分钟多一个点。如果每次整层重建，一天几百个点就是每分钟几百次
 * `addMarker`；而「已画的是新列表的前缀」这个条件成立时，只需要补新增的那几个。
 *
 * 为什么单独抽出来：地图层在 x86_64 模拟器上完全不可用（高德只提供 ARM 原生库），
 * 留在 `TrackOverlay` 里就只能靠真机肉眼验收。判断逻辑本身与地图无关。
 *
 * @param drawn 已经画出来的点，按绘制顺序
 * @param next 这次要画的完整点集
 */
internal fun canAppendDots(
    drawn: List<GeoPoint>,
    next: List<GeoPoint>,
): Boolean {
    if (drawn.size > next.size) return false
    if (drawn.isEmpty()) return true
    // 逐点比较而不是比对象：`segments` 每次都是新构造的 List，
    // 引用相等在这里没有意义，必须看内容。
    for (index in drawn.indices) {
        if (drawn[index] != next[index]) return false
    }
    return true
}
