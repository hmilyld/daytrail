package com.hmilyld.daytrail.data.repo

import com.hmilyld.daytrail.data.db.entity.LabelSource
import com.hmilyld.daytrail.data.db.entity.PlaceRole

/**
 * 角色对应的默认名字。
 *
 * 文案在 `strings.xml`，由容器注入——同 `PlaceExportTexts` 的做法：
 * 数据层要写库里的 label，但不该在 Kotlin 里写界面中文。
 */
data class PlaceRoleLabels(
    val home: String,
    val work: String,
) {
    /** 角色 → 名字。NONE 没有名字。 */
    fun of(role: String): String? =
        when (role) {
            PlaceRole.HOME -> home
            PlaceRole.WORK -> work
            else -> null
        }

    /**
     * 标角色时要不要顺手改名。
     *
     * 用户给「大世界(地铁站)」标成家，时间轴上继续显示那个地铁站名毫无意义，
     * 所以自动名 / 未命名 / 复用名都覆盖成「家」。
     * **只有用户自己起过的名字不动**——他管家里叫「香樟公寓」，就该一直叫这个。
     */
    fun shouldRelabel(labelSource: String): Boolean = labelSource != LabelSource.MANUAL
}
