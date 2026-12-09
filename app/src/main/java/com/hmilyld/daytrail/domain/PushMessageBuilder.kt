package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.DateLabels
import com.hmilyld.daytrail.core.DistanceFormat
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.core.distanceMeters
import java.util.Locale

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
    ): PushContext {
        val place = point?.let { PushPlaces.nearest(it, places) }
        val home = PushPlaces.byId(places, homePlaceId)
        val distance =
            if (point != null &&
                home != null
            ) {
                distanceMeters(point, home.point)
            } else {
                null
            }
        val speed = EtaEstimator.averageSpeed(todayDistanceMeters, todayMovingMillis)
        val eta =
            distance?.let { meters ->
                if (speed != null) {
                    EtaEstimator.minutes(meters, speed)
                } else {
                    EtaEstimator.minutes(meters)
                }
            }
        return PushContext(
            placeLabel = place?.label?.takeIf { it.isNotBlank() },
            homeLabel = home?.label?.takeIf { it.isNotBlank() },
            distanceLabel = distance?.let(DistanceFormat::withUnit),
            etaMinutes = eta,
            // 「马上到」不报时刻，否则会出现「08:12 到」这种比现在还早的荒谬结果。
            arriveLabel =
                eta
                    ?.takeIf { it > 0 }
                    ?.let { minutes -> DateLabels.time(nowMs + minutes * 60_000L) },
            nowLabel = DateLabels.time(nowMs),
            fixTimeLabel = fixTimeMs?.let(DateLabels::time),
            mapUrl = mapUrl,
            // JSON 里的经纬度要能直接当数字用，所以固定六位小数、固定点作分隔符
            latitudeLabel = point?.let { String.format(Locale.US, "%.6f", it.latitude) },
            longitudeLabel = point?.let { String.format(Locale.US, "%.6f", it.longitude) },
        )
    }
}
