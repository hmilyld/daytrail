package com.hmilyld.daytrail.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import com.hmilyld.daytrail.AppContainer
import com.hmilyld.daytrail.data.backup.AutoBackupTrigger
import com.hmilyld.daytrail.data.prefs.NavStyle
import com.hmilyld.daytrail.data.prefs.TabAnimation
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
    val tabAnimation by
        container.settingsStore.tabAnimation.collectAsStateWithLifecycle(
            initialValue = TabAnimation.SLIDE,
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
                        NavHost(
                            backStack = backStack,
                            container = container,
                            tabAnimation = tabAnimation,
                            motionEnabled = false,
                        )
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
                        NavHost(
                            backStack = backStack,
                            container = container,
                            tabAnimation = tabAnimation,
                        )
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
                            NavHost(
                                backStack = backStack,
                                container = container,
                                tabAnimation = tabAnimation,
                            )
                        }
                    }
                    if (showNavigationArea) {
                        GlassBottomBar(
                            current = currentTopLevel,
                            onSelect = { target ->
                                backStack.navigateTopLevel(target.destination)
                            },
                            hazeState = hazeState,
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
    tabAnimation: TabAnimation = TabAnimation.SLIDE,
    motionEnabled: Boolean = true,
) {
    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        // 页面切换借鉴 FlClash：
        // - 顶层 Tab：横滑 300ms easeOut（或淡入淡出），旧页与新页各占一侧，不做半透明叠字；
        // - 详情页：新页从右滑入，被覆盖页只左移 30% 当背景，返回反向；
        // - 宽屏与全屏仍保持无动效。
        // 地图已改为 TextureMapView（见 4.9），不会像 SurfaceView 那样脱离 View 层级留下残影。
        transitionSpec = {
            if (!motionEnabled) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                forwardContentTransform(
                    fromTab = initialState.topLevelTab(),
                    toTab = targetState.topLevelTab(),
                    tabAnimation = tabAnimation,
                )
            }
        },
        popTransitionSpec = {
            if (!motionEnabled) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                popContentTransform(
                    fromTab = initialState.topLevelTab(),
                    toTab = targetState.topLevelTab(),
                    tabAnimation = tabAnimation,
                )
            }
        },
        predictivePopTransitionSpec = {
            // 手势回退预览在本应用关闭（enableOnBackInvokedCallback=false），保持无动效。
            EnterTransition.None togetherWith ExitTransition.None
        },
        entryProvider =
            entryProvider {
                entry<Destination.Today> {
                    TodayScreen(
                        container = container,
                        onOpenDay = { dateKey -> backStack.add(Destination.DayDetail(dateKey)) },
                        onOpenPushSettings = { backStack.add(Destination.PushSettings) },
                        onOpenAutoBackup = { backStack.add(Destination.AutoBackup) },
                    )
                }
                entry<Destination.History> {
                    HistoryScreen(
                        container = container,
                        onOpenDay = { dateKey -> backStack.add(Destination.DayDetail(dateKey)) },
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
                        onOpenDay = { dateKey -> backStack.add(Destination.DayDetail(dateKey)) },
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
                        onOpenDay = { dateKey -> backStack.add(Destination.DayDetail(dateKey)) },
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
                        onOpenDay = { dateKey -> backStack.add(Destination.DayDetail(dateKey)) },
                    )
                }
            },
    )
}

/** FlClash 的 Tab 横滑：300ms easeOut，两页同速平移，不做半透明叠字。 */
private val TabSlideEasing = CubicBezierEasing(0f, 0f, 0.58f, 1f)
private const val TAB_SLIDE_MS = 300
private const val TAB_FADE_MS = 220
private const val DETAIL_SLIDE_MS = 300
private val DetailSlideEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

private fun Scene<NavKey>.topLevelTab(): TopLevelDestination? {
    val key = entries.lastOrNull()?.contentKey as? Destination ?: return null
    return TopLevelDestination.entries.firstOrNull { it.destination == key }
}

private fun fadeContentTransform(durationMs: Int): ContentTransform =
    ContentTransform(
        targetContentEnter = fadeIn(tween(durationMs)),
        initialContentExit = fadeOut(tween(durationMs)),
        targetContentZIndex = 0f,
        sizeTransform = SizeTransform(clip = false),
    )

private fun tabContentTransform(
    from: TopLevelDestination,
    to: TopLevelDestination,
    animation: TabAnimation,
): ContentTransform {
    if (animation == TabAnimation.FADE) return fadeContentTransform(TAB_FADE_MS)
    val direction = if (to.ordinal > from.ordinal) 1 else -1
    return ContentTransform(
        targetContentEnter =
            slideInHorizontally(
                animationSpec = tween(TAB_SLIDE_MS, easing = TabSlideEasing),
            ) { fullWidth -> direction * fullWidth },
        initialContentExit =
            slideOutHorizontally(
                animationSpec = tween(TAB_SLIDE_MS, easing = TabSlideEasing),
            ) { fullWidth -> -direction * fullWidth },
        targetContentZIndex = 0f,
        sizeTransform = SizeTransform(clip = false),
    )
}

private fun forwardContentTransform(
    fromTab: TopLevelDestination?,
    toTab: TopLevelDestination?,
    tabAnimation: TabAnimation,
): ContentTransform =
    when {
        fromTab != null && toTab != null && fromTab != toTab ->
            tabContentTransform(fromTab, toTab, tabAnimation)
        // 顶层页 → 详情页，或详情页 → 更深一层详情页（参考 FlClash 的 iOS 卡片推入）。
        fromTab != null && toTab == null -> detailPushTransform()
        fromTab == null && toTab == null -> detailPushTransform()
        else -> fadeContentTransform(TAB_FADE_MS)
    }

private fun popContentTransform(
    fromTab: TopLevelDestination?,
    toTab: TopLevelDestination?,
    tabAnimation: TabAnimation,
): ContentTransform =
    when {
        fromTab != null && toTab != null && fromTab != toTab ->
            tabContentTransform(fromTab, toTab, tabAnimation)
        fromTab == null && toTab != null -> detailPopTransform()
        fromTab == null && toTab == null -> detailPopTransform()
        else -> fadeContentTransform(TAB_FADE_MS)
    }

private fun detailPushTransform(): ContentTransform =
    ContentTransform(
        targetContentEnter =
            slideInHorizontally(
                animationSpec = tween(DETAIL_SLIDE_MS, easing = DetailSlideEasing),
            ) { fullWidth -> fullWidth },
        initialContentExit =
            slideOutHorizontally(
                animationSpec = tween(DETAIL_SLIDE_MS, easing = DetailSlideEasing),
            ) { fullWidth -> -fullWidth * 3 / 10 },
        // 新页在上层，被覆盖页只左移 30% 作为背景。
        targetContentZIndex = 1f,
        sizeTransform = SizeTransform(clip = false),
    )

private fun detailPopTransform(): ContentTransform =
    ContentTransform(
        targetContentEnter =
            slideInHorizontally(
                animationSpec = tween(DETAIL_SLIDE_MS, easing = DetailSlideEasing),
            ) { fullWidth -> -fullWidth * 3 / 10 },
        initialContentExit =
            slideOutHorizontally(
                animationSpec = tween(DETAIL_SLIDE_MS, easing = DetailSlideEasing),
            ) { fullWidth -> fullWidth },
        targetContentZIndex = -1f,
        sizeTransform = SizeTransform(clip = false),
    )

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
