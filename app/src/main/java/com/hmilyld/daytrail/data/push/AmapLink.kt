package com.hmilyld.daytrail.data.push

import com.hmilyld.daytrail.core.GeoPoint
import java.net.URLEncoder
import java.util.Locale

/**
 * 高德地图链接（URI API，不需要 Key）。
 *
 * 为什么不用 `androidamap://`：链接是发给别人手机的，
 * 对方未必装了高德；`https://uri.amap.com` 装了会自动唤起，没装就落到网页。
 *
 * 坐标必须是 **GCJ-02**：库内统一按 GCJ-02 存（见 AGENTS 4.14），
 * 高德的坐标参数默认就是 GCJ-02，不需要也不允许再转 WGS-84。
 */
object AmapLink {
    private const val BASE = "https://uri.amap.com/marker"

    fun marker(
        point: GeoPoint,
        name: String?,
    ): String {
        val position = String.format(Locale.US, "%.6f,%.6f", point.longitude, point.latitude)
        val query =
            buildString {
                append("position=").append(position)
                append("&coordinate=gaode")
                append("&callnative=1")
                append("&src=daytrail")
                if (!name.isNullOrBlank()) {
                    append("&name=").append(URLEncoder.encode(name, "UTF-8"))
                }
            }
        return "$BASE?$query"
    }
}
