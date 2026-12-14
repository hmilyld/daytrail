package com.hmilyld.daytrail.ui.nav

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * 导航目的地。全部为 @Serializable，Navigation 3 依赖它做状态保存与恢复。
 *
 * 顶层四页（今日 / 历史 / 总览 / 我的）用 [TopLevelDestination] 描述，
 * 详情页用独立的 NavKey。
 */
sealed interface Destination : NavKey {
    /** 今日：地图 + 实时统计 */
    @Serializable
    data object Today : Destination

    /** 历史：月历热力 + 日列表 */
    @Serializable
    data object History : Destination

    /**
     * 总览：全部时间的点云地图、年轮、趋势、常去地点与到访的县。
     *
     * 由原来的「统计」页扩展而来：统计只回答「这段时间走了多少」，
     * 总览还要回答「这些年走过哪里」。
     */
    @Serializable
    data object Overview : Destination

    /** 我的：设置 */
    @Serializable
    data object Settings : Destination

    /** 单日详情 */
    @Serializable
    data class DayDetail(
        val dateKey: String,
    ) : Destination

    /** 地点管理。从设置进入。 */
    @Serializable
    data object Places : Destination

    /** 地点详情：在地图上标出位置，可改名/删除。 */
    @Serializable
    data class PlaceDetail(
        val placeId: Long,
    ) : Destination

    /** 地图选点新增地点。 */
    @Serializable
    data object PlacePicker : Destination

    /** 诊断日志。 */
    @Serializable
    data object Diagnostics : Destination

    /** 消息推送：接收方、家、快捷消息、最近发送。 */
    @Serializable
    data object PushSettings : Destination

    /** 自动备份：频率、保留份数、目标文件夹。 */
    @Serializable
    data object AutoBackup : Destination

    /** 全部行程。从历史页进入。 */
    @Serializable
    data object Trips : Destination

    /** 去过的城市。从总览进入。 */
    @Serializable
    data object Cities : Destination

    /** 某个地级市的详情，单位是地市全域。 */
    @Serializable
    data class CityDetail(
        val cityCode: String,
        val cityName: String,
    ) : Destination

    /** 全屏地图：按某个时间范围看密度点云。范围用 [com.hmilyld.daytrail.domain.OverviewRangeCodec] 编码。 */
    @Serializable
    data class TrackMap(
        val range: String,
    ) : Destination

    /** 行程详情；用起始日作为派生行程的稳定标识。 */
    @Serializable
    data class TripDetail(
        val startDay: String,
    ) : Destination

    /** 首启引导 */
    @Serializable
    data object Onboarding : Destination

    /** 权限自检。随时可进入，用于排查记录异常。 */
    @Serializable
    data object Permissions : Destination
}

/**
 * 顶层导航项：决定底部导航栏 / 导航栏的条目。
 *
 * 只放四页。Material 3 对底部导航的建议上限是 5 项，而 360dp 宽度下
 * 6 个中文标签已经开始换行，因此「地点」不再占一级入口：
 * 它的展示面收进总览的「常去地点」块，配置面在「我的」里仍有一行入口。
 * 名字变更的理由见 AGENTS.md 4.49 的补充说明。
 */
enum class TopLevelDestination(
    val destination: Destination,
    val labelRes: Int,
) {
    TODAY(Destination.Today, com.hmilyld.daytrail.R.string.nav_today),
    HISTORY(Destination.History, com.hmilyld.daytrail.R.string.nav_history),
    OVERVIEW(Destination.Overview, com.hmilyld.daytrail.R.string.overview_title),
    ME(Destination.Settings, com.hmilyld.daytrail.R.string.nav_me),
}
