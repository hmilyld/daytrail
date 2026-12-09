package com.hmilyld.daytrail.ui.components

import com.hmilyld.daytrail.core.DateLabels
import com.hmilyld.daytrail.domain.TripSummary
import java.time.LocalDate

/**
 * 行程的显示文案。
 *
 * 分隔符由调用方通过 `stringResource` 传入，避免在 Kotlin 里写中文/全角标点。
 */
object TripFormat {
    /** `10月1日 – 10月5日`；同一天只显示一个日期。 */
    fun dateRange(
        trip: TripSummary,
        separator: String,
    ): String {
        val start = LocalDate.parse(trip.startDay.value)
        val end = LocalDate.parse(trip.endDay.value)
        return if (start == end) {
            DateLabels.short(start)
        } else {
            "${DateLabels.short(start)}$separator${DateLabels.short(end)}"
        }
    }

    /** `上海 → 杭州 → 宁波`；没有城市时用调用方给的「N 天行程」。 */
    fun title(
        trip: TripSummary,
        untitled: String,
        separator: String,
    ): String = if (trip.route.isEmpty()) untitled else trip.route.joinToString(separator)
}
