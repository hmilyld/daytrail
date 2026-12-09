package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DateLabels
import com.hmilyld.daytrail.core.DistanceFormat
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.core.distanceMeters
import java.util.Locale
import kotlin.math.ceil

/**
 * 把「当前位置 + 今天的数据」翻译成模板变量。
 *
 * 这一层刻意只吃基础类型与 [PushPlaceRef]，不吃 Room 实体：
 * 地点归属、时间格式化、距离单位的规则都在这里，
 * 换数据源（二期云端）不用改这段逻辑。
 *
 * 距离与分钟都**允许为空**：没有位置、没设「家」、距离太远时，
 * 文案里就少那一句，而不是给出一个编出来的数字。
 */
object PushMessageBuilder {
    fun context(
        point: GeoPoint?,
        fixTimeMs: Long?,
        places: List<PushPlaceRef>,
        homePlaceId: Long?,
        todayDistanceMeters: Double,
        todayMovingMillis: Long,
        nowMs: Long,
        mapUrl: String?,
        /**
         * 高德给的路网距离与耗时。
         *
         * 为空时（没配 Key、请求失败、或者本来就很近）退回直线距离 + 当天均速：
         * 直线永远偏短，但总比不发好，而且文案里的「约」已经说明了它是估算。
         */
        route: RouteEstimate? = null,
    ): PushContext {
        val place = point?.let { PushPlaces.nearest(it, places) }
        val home = PushPlaces.byId(places, homePlaceId)
        val straight =
            if (point != null && home != null) distanceMeters(point, home.point) else null
        val speed = EtaEstimator.averageSpeed(todayDistanceMeters, todayMovingMillis)
        // 有路网结果就以它为准：直线距离在城市里通常只有实际路程的一半到七成
        val distance = route?.distanceMeters ?: straight
        val eta =
            when {
                route != null -> ceil(route.durationSeconds / 60.0).toInt().coerceAtLeast(1)
                straight != null ->
                    if (speed != null) {
                        EtaEstimator.minutes(straight, speed)
                    } else {
                        EtaEstimator.minutes(straight)
                    }
                else -> null
            }
        return PushContext(
            placeLabel = place?.label?.takeIf { it.isNotBlank() },
            homeLabel = home?.label?.takeIf { it.isNotBlank() },
            distanceLabel = distance?.let(DistanceFormat::withUnit),
            etaMinutes = eta,
            // 「马上到」不报时刻，否则会出现「08:12 到」这种比现在还早的荒谬结果。
            arriveLabel =
                when {
                    route != null -> DateLabels.time(nowMs + route.durationSeconds * 1000L)
                    eta != null && eta > 0 -> DateLabels.time(nowMs + eta * 60_000L)
                    else -> null
                },
            nowLabel = DateLabels.time(nowMs),
            fixTimeLabel = fixTimeMs?.let(DateLabels::time),
            mapUrl = mapUrl,
            // JSON 里的经纬度要能直接当数字用，所以固定六位小数、固定点作分隔符
            latitudeLabel = point?.let { String.format(Locale.US, "%.6f", it.latitude) },
            longitudeLabel = point?.let { String.format(Locale.US, "%.6f", it.longitude) },
        )
    }
}
