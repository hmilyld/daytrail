package com.hmilyld.daytrail.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.data.backup.AutoBackupTrigger
import com.hmilyld.daytrail.data.prefs.NavStyle
import com.hmilyld.daytrail.domain.OverviewRangeCodec
import com.hmilyld.daytrail.ui.nav.Destination
import com.hmilyld.daytrail.ui.nav.TopLevelDestination
import com.hmilyld.daytrail.ui.screens.city.CityDetailScreen
import com.hmilyld.daytrail.ui.screens.city.CityListScreen
import com.hmilyld.daytrail.ui.screens.daydetail.DayDetailScreen
import com.hmilyld.daytrail.ui.screens.diagnostics.DiagnosticsScreen
import com.hmilyld.daytrail.ui.screens.history.HistoryScreen
import com.hmilyld.daytrail.ui.screens.map.TrackMapScreen
import com.hmilyld.daytrail.ui.screens.onboarding.OnboardingScreen
import com.hmilyld.daytrail.ui.screens.overview.OverviewScreen
import com.hmilyld.daytrail.ui.screens.permission.PermissionScreen
import com.hmilyld.daytrail.ui.screens.places.PlaceDetailScreen
import com.hmilyld.daytrail.ui.screens.places.PlacePickerScreen
import com.hmilyld.daytrail.ui.screens.places.PlacesScreen
import com.hmilyld.daytrail.ui.screens.push.PushSettingsScreen
import com.hmilyld.daytrail.ui.screens.settings.AutoBackupScreen
import com.hmilyld.daytrail.ui.screens.settings.SettingsScreen
import com.hmilyld.daytrail.ui.screens.today.TodayScreen
import com.hmilyld.daytrail.ui.screens.trip.TripDetailScreen
import com.hmilyld.daytrail.ui.screens.trip.TripsScreen
import com.hmilyld.daytrail.ui.update.UpdateDialogs
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.flow.first

/**
 * 应用根组件。
 *
 * 布局策略：
 * - 顶层四页共用同一个导航容器（窄屏底部栏 / 宽屏导航栏）
 * - 详情页（单日、行程）全屏展示，隐藏导航区域
 * - 引导页全屏，无导航
 *
 * insets 由各屏自己的 Scaffold 处理；这里不叠加 safeDrawingPadding，
 * 避免与子级 Scaffold 的 innerPadding 重复计算。
 */
@Composable
fun DayTrailApp(
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    val onboardingCompleted by
        container.settingsStore.onboardingCompleted.collectAsStateWithLifecycle(initialValue = null)
    val privacyAccepted by
        container.settingsStore.privacyAccepted.collectAsStateWithLifecycle(initialValue = null)

    // 隐私同意是记录「行踪轨迹」（敏感个人信息）的前置条件，必须与引导完成
    // 一起满足才算就绪。升级到引入同意机制的版本时，老用户的
    // privacyAccepted 为空 → 会重新走一遍引导页（合规要求：重新取得同意）。
    val ready = onboardingCompleted == true && privacyAccepted == true

    when {
        onboardingCompleted == null || privacyAccepted == null ->
            Box(modifier = modifier.fillMaxSize())
        ready -> MainShell(container = container, modifier = modifier)
        else ->
            OnboardingScreen(
                onFinished = { /* SettingsStore 内部已切换为 true，会触发重组 */ },
                modifier = modifier,
            )
    }

    // 更新检查与弹窗只在进入主界面之后启用：
    // 否则首次安装时，同意页会被更新弹窗遮住。
    if (ready) {
        LaunchedEffect(Unit) { container.updateCoordinator.autoCheck() }
        UpdateDialogs(container.updateCoordinator)

        // 自动备份的「打开应用补跑」。
        //
        // WorkManager 会被 Doze 与 OEM 省电策略推迟，这一条让用户回到应用时
        // 能立刻补上；两者共用同一个 runner，到期判断只有一份。
        LaunchedEffect(Unit) {
            val config = container.settingsStore.autoBackupConfig.first()
            // 作业被系统清掉时自愈；KEEP 不会推迟已经排好的时间。
            container.autoBackupScheduler.heal(config)
            if (config.ready) {
                container.autoBackupRunner.run(AutoBackupTrigger.APP_OPEN)
            }
        }
    }
}

@Composable
private fun MainShell(
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    val backStack: NavBackStack<NavKey> = rememberNavBackStack(Destination.Today)

    // 地图全屏时把外壳一起收起来，否则「全屏」只是把地图拉高一点，
    // 底部还压着一条导航栏。
    val immersive by container.chrome.immersive.collectAsStateWithLifecycle()

    val currentDestination = backStack.lastOrNull()
    val currentTopLevel =
        TopLevelDestination.entries.firstOrNull { it.destination == currentDestination }
            ?: TopLevelDestination.TODAY
    val showNavigationArea =
        !immersive &&
            TopLevelDestination.entries.any {
                it.destination == currentDestination
            }
    val navStyle by
        container.settingsStore.navStyle.collectAsStateWithLifecycle(
            initialValue = NavStyle.GLASS,
        )
    val navHaptics by
        container.settingsStore.navHaptics.collectAsStateWithLifecycle(
            initialValue = true,
        )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wideLayout = maxWidth >= 600.dp

        // 分支只看宽度，不看导航区是否显示。
        // 早期写成 `wideLayout && showNavigationArea`，于是 >=600dp 上点全屏时
        // immersive 一变就换了分支，NavHost 被销毁重建：地图重新创建、
        // rememberSaveable 的展开状态丢失，全屏根本站不住。
        if (wideLayout) {
            // 宽屏分支没有 Scaffold，必须自己提供页面底色：
            // 否则深色模式下窗口背景（白色）会从卡片之间、标题后面透出来，
            // 标题与分段按钮在浅底上几乎看不见。手机分支由 Scaffold 负责。
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (showNavigationArea) {
                        DayTrailRail(
                            current = currentTopLevel,
                            onSelect = { target -> backStack.navigateTopLevel(target.destination) },
                            hapticsEnabled = navHaptics,
                        )
                    }
                    // 没有导航边栏时，左侧的挖孔要自己避开；有边栏时那一侧由它消费。
                    // 全屏时内容要铺满整个可视区域，inset 交给地图浮层自己处理。
                    var insetSides =
                        WindowInsetsSides.Top + WindowInsetsSides.End + WindowInsetsSides.Bottom
                    if (!showNavigationArea) {
                        insetSides += WindowInsetsSides.Start
                    }
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .then(
                                    if (immersive) {
                                        Modifier
                                    } else {
                                        Modifier.windowInsetsPadding(
                                            WindowInsets.safeDrawing.only(insetSides),
                                        )
                                    },
                                ),
                    ) {
                        NavHost(backStack = backStack, container = container)
                    }
                }
            }
        } else if (navStyle == NavStyle.STANDARD) {
            // 标准导航样式：保留一条实体底栏，不预留玻璃浮层，适合关闭玻璃 / 省电回退。
            Scaffold(
                bottomBar = {
                    if (showNavigationArea) {
                        DayTrailBottomBar(
                            current = currentTopLevel,
                            onSelect = { target ->
                                backStack.navigateTopLevel(target.destination)
                            },
                            hapticsEnabled = navHaptics,
                        )
                    }
                },
                contentWindowInsets =
                    if (immersive) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
            ) { innerPadding ->
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding),
                ) {
                    CompositionLocalProvider(LocalBottomBarClearance provides 0.dp) {
                        NavHost(backStack = backStack, container = container)
                    }
                }
            }
        } else {
            // 玻璃悬浮导航不占用 Scaffold 的 bottomBar（会预留整条高度，
            // 内容无法穿过玻璃胶囊）；改为覆盖在内容之上，内容自己预留底部净空。
            val hazeState = rememberHazeState()
            Scaffold(
                // 全屏时不给内容加安全区：地图要真正 edge-to-edge，
                // 浮层避让由各页自己用 immersiveSafePadding 处理。
                contentWindowInsets =
                    if (immersive) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
            ) { innerPadding ->
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding),
                ) {
                    CompositionLocalProvider(
                        LocalBottomBarClearance provides
                            if (showNavigationArea) GlassBottomBarClearance else 0.dp,
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .hazeSource(hazeState),
                        ) {
                            NavHost(backStack = backStack, container = container)
                        }
                    }
                    if (showNavigationArea) {
                        GlassBottomBar(
                            current = currentTopLevel,
                            onSelect = { target ->
                                backStack.navigateTopLevel(target.destination)
                            },
                            hazeState = hazeState,
                            hapticsEnabled = navHaptics,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavHost(
    backStack: NavBackStack<NavKey>,
    container: AppContainer,
) {
    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        // 页面切换必须即时完成，不做转场动画（见 AGENTS.md 4.9）。
        //
        // NavDisplay 的滑动 / 淡入会在这段时间里同时组合并绘制新旧两页：
        // - 旧页在动画期间一直留在屏幕上，用户看到的就是「上一页内容残留」；
        // - 目标页首次组合（地图 TextureView、Haze 模糊、列表查询）本身有开销，
        //   动画帧一卡，旧页停留得更久，表现为切换卡顿。
        // 导航的动效反馈交给底部胶囊的选中指示层（弹簧 + 触感），不移动页面内容。
        transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
        popTransitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
        predictivePopTransitionSpec = {
            // 手势回退预览在本应用关闭（enableOnBackInvokedCallback=false），保持无动效。
            EnterTransition.None togetherWith ExitTransition.None
        },
        // 导航条目表只在容器 / 返回栈变化时重建；MainShell 因选中项或主题重组时
        // 不重复构造 19 个 entry 与回调闭包，减少切页之外的重组开销。
        entryProvider =
            remember(container, backStack) {
                entryProvider {
                    entry<Destination.Today> {
                        TodayScreen(
                            container = container,
                            onOpenDay = { backStack.add(Destination.DayDetail(it)) },
                            onOpenPushSettings = { backStack.add(Destination.PushSettings) },
                            onOpenAutoBackup = { backStack.add(Destination.AutoBackup) },
                        )
                    }
                    entry<Destination.History> {
                        HistoryScreen(
                            container = container,
                            onOpenDay = { backStack.add(Destination.DayDetail(it)) },
                            onOpenTrip = { startDay ->
                                backStack.add(Destination.TripDetail(startDay))
                            },
                            onOpenTrips = { backStack.add(Destination.Trips) },
                        )
                    }
                    entry<Destination.Trips> {
                        TripsScreen(
                            container = container,
                            onBack = { backStack.removeLastOrNull() },
                            onOpenTrip = { startDay ->
                                backStack.add(Destination.TripDetail(startDay))
                            },
                        )
                    }
                    entry<Destination.Overview> {
                        OverviewScreen(
                            container = container,
                            onOpenPlace = { id -> backStack.add(Destination.PlaceDetail(id)) },
                            onOpenPlaces = { backStack.add(Destination.Places) },
                            onOpenCities = { backStack.add(Destination.Cities) },
                            onOpenMap = { range ->
                                backStack.add(
                                    Destination.TrackMap(OverviewRangeCodec.encode(range)),
                                )
                            },
                        )
                    }
                    entry<Destination.Cities> {
                        CityListScreen(
                            container = container,
                            onBack = { backStack.removeLastOrNull() },
                            onOpenCity = { code, name ->
                                backStack.add(Destination.CityDetail(code, name))
                            },
                            onOpenPlaces = { backStack.add(Destination.Places) },
                        )
                    }
                    entry<Destination.CityDetail> { key ->
                        CityDetailScreen(
                            container = container,
                            cityCode = key.cityCode,
                            cityName = key.cityName,
                            onBack = { backStack.removeLastOrNull() },
                            onOpenDay = { backStack.add(Destination.DayDetail(it)) },
                        )
                    }
                    entry<Destination.TrackMap> { key ->
                        TrackMapScreen(
                            container = container,
                            rangeText = key.range,
                            onBack = { backStack.removeLastOrNull() },
                        )
                    }
                    entry<Destination.Settings> {
                        SettingsScreen(
                            container = container,
                            onOpenPermissions = {
                                backStack.add(Destination.Permissions)
                            },
                            onOpenDiagnostics = {
                                backStack.add(Destination.Diagnostics)
                            },
                            onOpenPush = {
                                backStack.add(Destination.PushSettings)
                            },
                            onOpenAutoBackup = {
                                backStack.add(Destination.AutoBackup)
                            },
                            onOpenPlaces = {
                                backStack.add(Destination.Places)
                            },
                        )
                    }
                    entry<Destination.Diagnostics> {
                        DiagnosticsScreen(
                            container = container,
                            onBack = { backStack.removeLastOrNull() },
                        )
                    }
                    entry<Destination.PushSettings> {
                        PushSettingsScreen(
                            container = container,
                            onBack = { backStack.removeLastOrNull() },
                            onOpenPlaces = { backStack.add(Destination.Places) },
                        )
                    }
                    entry<Destination.AutoBackup> {
                        AutoBackupScreen(
                            container = container,
                            onBack = { backStack.removeLastOrNull() },
                        )
                    }
                    entry<Destination.Places> {
                        PlacesScreen(
                            container = container,
                            onOpenPlace = { id -> backStack.add(Destination.PlaceDetail(id)) },
                            onAddPlace = { backStack.add(Destination.PlacePicker) },
                            onBack = { backStack.removeLastOrNull() },
                        )
                    }
                    entry<Destination.PlaceDetail> { key ->
                        PlaceDetailScreen(
                            placeId = key.placeId,
                            container = container,
                            onBack = { backStack.removeLastOrNull() },
                            onOpenDay = { backStack.add(Destination.DayDetail(it)) },
                        )
                    }
                    entry<Destination.PlacePicker> {
                        PlacePickerScreen(
                            container = container,
                            onBack = { backStack.removeLastOrNull() },
                        )
                    }
                    entry<Destination.Permissions> {
                        PermissionScreen(onBack = { backStack.removeLastOrNull() })
                    }
                    entry<Destination.DayDetail> { key ->
                        DayDetailScreen(
                            dateKey = key.dateKey,
                            container = container,
                            onBack = { backStack.removeLastOrNull() },
                        )
                    }
                    entry<Destination.TripDetail> { key ->
                        TripDetailScreen(
                            startDay = key.startDay,
                            container = container,
                            onBack = { backStack.removeLastOrNull() },
                            onOpenDay = { backStack.add(Destination.DayDetail(it)) },
                        )
                    }
                }
            },
    )
}

/**
 * 切换顶层目的地：原地替换栈底，不堆叠返回栈。
 *
 * 不能写成 clear() + add()：Navigation 3 的 NavBackStack 在快照合并后
 * 可能只看到「空了又满」的结果，导致界面不重组。原地 set 是单次原子变更。
 */
private fun NavBackStack<NavKey>.navigateTopLevel(target: Destination) {
    if (lastOrNull() == target) return
    if (isEmpty()) {
        add(target)
        return
    }
    // 先把栈压到只剩一个元素，再原地替换，保证始终非空
    while (size > 1) {
        removeAt(lastIndex)
    }
    set(0, target)
}
