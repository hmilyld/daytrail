package com.hmilyld.daytrail.data.db.entity

/**
 * 地点在生活里的固定角色。
 *
 * 用 `object` + `const String` 而不是枚举：`place.label_source` 已经是这种写法，
 * 一串字符串进 SQL 更直接，导出 JSON 也是人看得懂的 `HOME` / `WORK`。
 *
 * **同一个角色只会有一个地点**：写 role 时会把其它同角色的行清回 [NONE]
 * （见 `PlaceDao.clearRole`）。所以「家」是一个确定的地点，不是一组。
 */
object PlaceRole {
    /** 没有角色。绝大多数地点都是这个。 */
    const val NONE = "NONE"

    /** 家。推送的距离与预计到达都算到这里，二期的「离开公司」提醒也会用到 [WORK]。 */
    const val HOME = "HOME"

    /** 公司。 */
    const val WORK = "WORK"

    /** 用户可以选的三个值，顺序即界面上的顺序。 */
    val assignable: List<String> = listOf(NONE, HOME, WORK)

    /** 是否是一个真有意义的地点（不是 NONE）。 */
    fun isAssigned(role: String): Boolean = role != NONE
}
