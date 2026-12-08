package com.hmilyld.daytrail.ui.screens.places

import androidx.annotation.StringRes
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.db.entity.PlaceRole

/**
 * 角色 → 显示名。
 *
 * 中文只在 `strings.xml`：这个映射被地点列表的徽标和详情页的分段按钮共用，
 * 放在一处避免两处文案漂移（也避免在 Kotlin 里写「家」「公司」）。
 */
@StringRes
internal fun placeRoleLabelRes(role: String): Int =
    when (role) {
        PlaceRole.HOME -> R.string.place_role_home
        PlaceRole.WORK -> R.string.place_role_work
        else -> R.string.place_role_none
    }
