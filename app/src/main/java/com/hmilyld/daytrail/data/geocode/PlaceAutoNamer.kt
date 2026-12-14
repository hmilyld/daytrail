package com.hmilyld.daytrail.data.geocode

import android.util.Log
import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.data.db.dao.PlaceDao
import com.hmilyld.daytrail.data.db.entity.LabelSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 新建地点时的「顺手取个名字」，以及顺带补上行政区归属。
 *
 * 两件事共用**同一次**请求：`lookupFull` 同时解析名字与 `adcode`，
 * 不会为了县名再发一次，配额与联网时机都没有增加。
 *
 * 为什么是 fire-and-forget：`recomputeDay` 每 60 秒跑一次，录制期间会被频繁调用；
 * 在它里面等一次网络（最长 8 秒超时）会拖慢整条记录链路。失败静默——
 * 地点仍是「未命名 / 无归属」，功能一点不受影响。
 *
 * 只写**还没有名字**（`renameIfUnnamed`）与**还没有归属**（`setRegionIfEmpty`）的行，
 * 所以用户起的名字、以及已经补过一次的归属都不会被覆盖。
 */
class PlaceAutoNamer(
    private val client: ReverseGeocodeClient,
    private val placeDao: PlaceDao,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    val enabled: Boolean get() = client.configured

    /** 给一个新地点补名字与归属。立即返回，不阻塞调用方。 */
    fun enrich(
        placeId: Long,
        point: GeoPoint,
    ) {
        if (!enabled) return
        scope.launch {
            runCatching {
                val full = client.lookupFull(point).getOrNull() ?: return@launch
                full.name?.let { name ->
                    placeDao.renameIfUnnamed(placeId, name, LabelSource.AUTO)
                }
                full.region?.let { region -> writeRegion(placeId, region) }
            }.onFailure { Log.d(TAG, "地点 $placeId 自动命名失败：${it.message}") }
        }
    }

    /**
     * 给需要的地点补名字与归属，返回结构化结果：成功几个、其余为什么没成功。
     *
     * 处理范围是 `needsBackfill()`（未命名**或**没有归属），
     * 不是只有未命名的：v8 之前的地点都有名字但没有县，只查未命名会让
     * 老用户的县列表永远是空的。
     *
     * 逐个查而不是并发：地点通常只有个位数，串行更容易观察，也不会触发配额。
     */
    suspend fun backfill(): NamingResult {
        if (!enabled) {
            return NamingResult(attempted = 0, named = 0, failures = listOf(NamingFailure.NO_KEY))
        }
        val places = placeDao.needsBackfill()
        val failures = mutableListOf<NamingFailure>()
        var filled = 0
        for (place in places) {
            val result = client.lookupFull(GeoPoint(place.latitude, place.longitude))
            val full = result.getOrNull()
            if (full == null) {
                failures +=
                    (result.exceptionOrNull() as? ReverseGeocodeException)?.failure
                        ?: NamingFailure.NO_NAME
                continue
            }
            if (!full.name.isNullOrBlank()) {
                placeDao.renameIfUnnamed(place.id, full.name, LabelSource.AUTO)
            }
            val region = full.region
            if (region != null && !region.isEmpty) {
                writeRegion(place.id, region)
            }
            if (!full.name.isNullOrBlank() || (region != null && !region.isEmpty)) {
                filled++
            } else {
                failures += NamingFailure.NO_NAME
            }
        }
        return NamingResult(attempted = places.size, named = filled, failures = failures)
    }

    private suspend fun writeRegion(
        placeId: Long,
        region: GeoRegion,
    ) {
        placeDao.setRegionIfEmpty(
            id = placeId,
            provinceCode = region.provinceCode,
            provinceName = region.provinceName,
            cityCode = region.cityCode,
            cityName = region.cityName,
            countyCode = region.countyCode,
            countyName = region.countyName,
        )
    }

    private companion object {
        const val TAG = "PlaceAutoNamer"
    }
}
