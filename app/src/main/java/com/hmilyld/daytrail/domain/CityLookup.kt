package com.hmilyld.daytrail.domain

import com.hmilyld.daytrail.core.GeoPoint
import com.hmilyld.daytrail.core.distanceMeters

/** 一个城市中心点。 */
data class City(
    val name: String,
    val point: GeoPoint,
)

/**
 * 离线城市识别。
 *
 * 只用于行程标题：取 50 km 内最近的城市中心点，不做行政区边界。
 * 没有命中就返回 null，界面回退到地点名或日期范围。
 *
 * 数据是 50 多个常用城市中心点，不联网、不占 assets。
 * 这也是设计文档里 M0–M2 的占位方案；完整行政区边界是后续独立工作。
 */
object CityLookup {
    /** 超过这个距离就不认为属于该城市，避免把跨城行程硬套到边界外的小城。 */
    private const val MAX_DISTANCE_METERS = 50_000.0

    fun nearest(point: GeoPoint): String? =
        CITIES
            .asSequence()
            .map { city -> city to distanceMeters(point, city.point) }
            .filter { (_, distance) -> distance <= MAX_DISTANCE_METERS }
            .minByOrNull { (_, distance) -> distance }
            ?.first
            ?.name

    // 城市中心点，按常住/旅游常见度排列。坐标只用于「最近城市」判断，
    // 不参与里程或地图绘制。
    private val CITIES =
        listOf(
            City("北京", GeoPoint(39.9042, 116.4074)),
            City("上海", GeoPoint(31.2304, 121.4737)),
            City("广州", GeoPoint(23.1291, 113.2644)),
            City("深圳", GeoPoint(22.5431, 114.0579)),
            City("杭州", GeoPoint(30.2741, 120.1551)),
            City("南京", GeoPoint(32.0603, 118.7969)),
            City("苏州", GeoPoint(31.2989, 120.5853)),
            City("无锡", GeoPoint(31.4912, 120.3119)),
            City("常州", GeoPoint(31.8107, 119.9741)),
            City("宁波", GeoPoint(29.8683, 121.5440)),
            City("温州", GeoPoint(27.9938, 120.6994)),
            City("合肥", GeoPoint(31.8206, 117.2272)),
            City("福州", GeoPoint(26.0745, 119.2965)),
            City("厦门", GeoPoint(24.4798, 118.0894)),
            City("泉州", GeoPoint(24.8741, 118.6757)),
            City("南昌", GeoPoint(28.6820, 115.8579)),
            City("济南", GeoPoint(36.6512, 117.1201)),
            City("青岛", GeoPoint(36.0671, 120.3826)),
            City("烟台", GeoPoint(37.4638, 121.4479)),
            City("郑州", GeoPoint(34.7466, 113.6254)),
            City("洛阳", GeoPoint(34.6197, 112.4540)),
            City("武汉", GeoPoint(30.5928, 114.3055)),
            City("长沙", GeoPoint(28.2282, 112.9388)),
            City("成都", GeoPoint(30.5728, 104.0668)),
            City("重庆", GeoPoint(29.5630, 106.5516)),
            City("贵阳", GeoPoint(26.6470, 106.6302)),
            City("昆明", GeoPoint(25.0389, 102.7183)),
            City("南宁", GeoPoint(22.8170, 108.3665)),
            City("海口", GeoPoint(20.0440, 110.1999)),
            City("三亚", GeoPoint(18.2528, 109.5119)),
            City("西安", GeoPoint(34.3416, 108.9398)),
            City("兰州", GeoPoint(36.0611, 103.8343)),
            City("西宁", GeoPoint(36.6171, 101.7782)),
            City("银川", GeoPoint(38.4872, 106.2309)),
            City("乌鲁木齐", GeoPoint(43.8256, 87.6168)),
            City("拉萨", GeoPoint(29.6520, 91.1721)),
            City("呼和浩特", GeoPoint(40.8426, 111.7492)),
            City("太原", GeoPoint(37.8706, 112.5489)),
            City("石家庄", GeoPoint(38.0428, 114.5149)),
            City("沈阳", GeoPoint(41.8057, 123.4315)),
            City("大连", GeoPoint(38.9140, 121.6147)),
            City("长春", GeoPoint(43.8171, 125.3235)),
            City("哈尔滨", GeoPoint(45.8038, 126.5350)),
            City("天津", GeoPoint(39.0842, 117.2009)),
            City("佛山", GeoPoint(23.0215, 113.1214)),
            City("东莞", GeoPoint(23.0207, 113.7518)),
            City("珠海", GeoPoint(22.2707, 113.5767)),
            City("中山", GeoPoint(22.5176, 113.3928)),
            City("惠州", GeoPoint(23.1115, 114.4152)),
            City("桂林", GeoPoint(25.2736, 110.2900)),
            City("丽江", GeoPoint(26.8721, 100.2299)),
            City("徐州", GeoPoint(34.2044, 117.2858)),
        )
}
