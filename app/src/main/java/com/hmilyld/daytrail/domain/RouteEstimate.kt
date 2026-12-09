package com.hmilyld.daytrail.domain

/**
 * 一段路线的估算：路网距离与预计耗时。
 *
 * 由高德「驾车路径规划」返回，**不是**两点直线距离——直线算出来的里程
 * 永远偏短（城市里通常只有实际的一半到七成），拿它当「还有多远」会骗人。
 */
data class RouteEstimate(
    val distanceMeters: Double,
    val durationSeconds: Long,
)
