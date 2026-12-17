package com.hmilyld.daytrail.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.ui.nav.TopLevelDestination
import com.hmilyld.daytrail.ui.theme.navigationBarContainerColor
import com.hmilyld.daytrail.ui.theme.navigationIndicatorRim
import com.hmilyld.daytrail.ui.theme.navigationPlatter
import com.hmilyld.daytrail.ui.theme.navigationPlatterColor
import com.hmilyld.daytrail.ui.theme.softShadow
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassOptics
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.hazeGlass

/**
 * 顶层导航项的图标。图标只是辅助，语义由文字标签承担。
 *
 * 「我的」用人物图标而不是齿轮：这一页除了设置还有数据概览，
 * 齿轮会让人以为只能改开关。
 *
 * 「总览」用地球而不是柱状图：这一页的主角是地图与轨迹，
 * 柱状图会把它窄化成「又一个统计页」。
 */
internal val TopLevelDestination.icon: ImageVector
    get() =
        when (this) {
            TopLevelDestination.TODAY -> Icons.Outlined.Map
            TopLevelDestination.HISTORY -> Icons.Outlined.History
            TopLevelDestination.OVERVIEW -> Icons.Outlined.Public
            TopLevelDestination.ME -> Icons.Outlined.Person
        }

/** 选中态使用实心图标，像 FlClash / iOS Tab Bar 那样用字形变化强调当前页。 */
internal val TopLevelDestination.filledIcon: ImageVector
    get() =
        when (this) {
            TopLevelDestination.TODAY -> Icons.Filled.Map
            TopLevelDestination.HISTORY -> Icons.Filled.History
            TopLevelDestination.OVERVIEW -> Icons.Filled.Public
            TopLevelDestination.ME -> Icons.Filled.Person
        }

/**
 * 悬浮底部导航的高度、底边距与内容净空。
 *
 * 导航是浮在内容上方的玻璃胶囊，不再由 Scaffold 预留整条底栏：
 * 各顶层页的滚动内容底部要自己加上 [LocalBottomBarClearance]，
 * 否则最后一项会压在玻璃下面看不全。
 */
internal val GlassBottomBarHeight = 62.dp
internal val GlassBottomBarBottomMargin = 8.dp
private val GlassBottomBarSideMargin = 18.dp
private val GlassBottomBarMaxWidth = 440.dp
private val GlassBottomBarInnerPadding = 4.dp
internal val GlassBottomBarClearance = GlassBottomBarHeight + GlassBottomBarBottomMargin + 12.dp

/** 顶部 Tab 页底部为悬浮导航预留的净空；宽屏（导航栏）与全屏时为 0。 */
internal val LocalBottomBarClearance = compositionLocalOf { 0.dp }

/**
 * 窄屏底部导航：悬浮液态玻璃胶囊（Android 12+ 背景模糊 / 折射，低版本自动降级）。
 *
 * 只用于导航这一层功能材质：选中项是相对不透明的主题色混合托盘，
 * 不再叠第二层玻璃。玻璃胶囊位于 Scaffold 内容区底部，系统手势条安全区
 * 已由外层 consumer 处理，这里不再额外加 navigationBarsPadding。
 */
@Composable
internal fun GlassBottomBar(
    current: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
    hazeState: HazeState,
    hapticsEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val glassStyle =
        remember(
            dark,
            scheme.surface,
            scheme.surfaceContainerLowest,
            scheme.surfaceContainerHigh,
            scheme.primary,
            scheme.primaryContainer,
        ) {
            GlassStyle.regular.then {
                // backgroundColor 必须是不透明底色：半透明会让原始清晰内容从玻璃下面透出来，
                // 和模糊层叠成重影，看起来就像廉价半透明蒙层而不是玻璃。
                // 透光来自捕获内容经模糊/折射后的成像，而不是把玻璃本身做透明。
                // Regular 自带明暗响应（暗色降低 whitePoint / 高光，浅色提高边缘可读），
                // 不要再手动覆盖 specular / rim / edgeOutline，否则暗色会被提亮成灰胶。
                backgroundColor(scheme.surface)
                if (dark) {
                    // 深色：在主题最暗色（surfaceContainerLowest）里混入少量 primaryContainer，
                    // 用暗色染色压住背景里明亮文字的扩散，得到深色玻璃而不是发灰的胶。
                    tint(
                        lerp(
                            scheme.surfaceContainerLowest,
                            scheme.primaryContainer,
                            0.28f,
                        ).copy(alpha = 0.52f),
                    )
                } else {
                    // 浅色叠一点苔墨暖色，让玻璃像覆在燕麦纸上的霜面，而不是冷灰玻璃。
                    tint(
                        lerp(scheme.surfaceContainerLow, scheme.primary, 0.08f).copy(alpha = 0.62f),
                    )
                }
                optics(
                    GlassOptics.regular.copy(
                        // 胶囊高度只有 64dp，默认按最短边缩放的模糊在紧凑控件上偏弱；
                        // 固定 20dp 才能得到明显磨砂感，同时收一点折射避免文字扭曲。
                        blurRadius = OpticalSizeValue.Fixed(20.dp),
                        refractionStrength = 0.55f,
                    ),
                )
                shape(CircleShape)
                if (dark) {
                    // 显式写出暗色材料响应：降低白点与高光强度，避免深色底被提亮成灰胶。
                    specularIntensity(0.30f)
                    edgeShadow(scheme.surfaceContainerLowest.copy(alpha = 0.32f))
                    ambientResponse(0.06f)
                    contrast(-0.28f)
                    whitePoint(-0.20f)
                    chromaMultiplier(1.60f)
                    edgeOutline(
                        scheme.surfaceContainerLowest.copy(alpha = 0.65f),
                        0.7.dp,
                        0.1f,
                    )
                    rimHighlight(0.28f, 1.dp, 1f)
                } else {
                    // 浅色向 FlClash 的霜化玻璃靠拢：略提高色度但保持正文可读。
                    chromaMultiplier(1.40f)
                }
            }
        }

    Box(
        modifier =
            modifier
                .widthIn(max = GlassBottomBarMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = GlassBottomBarSideMargin)
                .padding(bottom = GlassBottomBarBottomMargin)
                .height(GlassBottomBarHeight)
                .softShadow(CircleShape, elevation = if (dark) 10.dp else 8.dp)
                .hazeGlass(
                    input = HazeInput.Backdrop(hazeState),
                    style = glassStyle,
                ).padding(GlassBottomBarInnerPadding),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val items = TopLevelDestination.entries
            val itemWidth = maxWidth / items.size
            val selectedIndex = items.indexOf(current).coerceAtLeast(0)
            val haptic = LocalHapticFeedback.current
            val interactionSources = remember { items.map { MutableInteractionSource() } }
            val pressed =
                items.indices
                    .map { index ->
                        val pressedState = interactionSources[index].collectIsPressedAsState()
                        pressedState.value
                    }.any { it }
            // 选中药丸是一个独立的指示层，在条目下方用弹簧动画平移；
            // 按住任意一项时轻微鼓起，松开回落（FlClash dock 的弹性按压感）。
            val indicatorScale by
                animateFloatAsState(
                    targetValue = if (pressed) 1.06f else 1f,
                    animationSpec =
                        spring(
                            dampingRatio = 0.62f,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    label = "glassNavPressScale",
                )
            val indicatorOffset by
                animateDpAsState(
                    targetValue = itemWidth * selectedIndex,
                    animationSpec =
                        spring(
                            dampingRatio = 0.82f,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    label = "glassNavIndicator",
                )
            // 选中托盘用相对不透明的主题色混合（类似 FlClash 的 platter），
            // 比纯半透明 wash 更清晰，又不铺高饱和实色块。
            val selectedContainer = selectedNavigationPlatter()

            Box(
                modifier =
                    Modifier
                        .offset(x = indicatorOffset)
                        .width(itemWidth)
                        .fillMaxHeight()
                        // 选中药丸四周缩进一圈，露出玻璃边沿，才有"浮在玻璃里的药丸"层次。
                        .padding(horizontal = 3.dp, vertical = 4.dp)
                        .graphicsLayer {
                            scaleX = indicatorScale
                            scaleY = indicatorScale
                        }.navigationPlatter(MaterialTheme.shapes.extraLarge),
            )

            Row(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                items.forEachIndexed { index, item ->
                    val selected = item == current
                    val label = stringResource(item.labelRes)
                    // 选中态用主题 primary 染色内容，强调但不铺一块高饱和实色。
                    val contentColor by
                        animateColorAsState(
                            targetValue =
                                if (selected) {
                                    scheme.primary
                                } else {
                                    scheme.onSurfaceVariant
                                },
                            animationSpec = tween(durationMillis = 180),
                            label = "glassNavItemColor",
                        )
                    CompositionLocalProvider(LocalContentColor provides contentColor) {
                        Box(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(MaterialTheme.shapes.extraLarge)
                                    .selectable(
                                        selected = selected,
                                        interactionSource = interactionSources[index],
                                        onClick = {
                                            if (!selected && hapticsEnabled) {
                                                haptic.performHapticFeedback(
                                                    HapticFeedbackType.ContextClick,
                                                )
                                            }
                                            onSelect(item)
                                        },
                                        role = Role.Tab,
                                    ).semantics(mergeDescendants = true) {},
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Crossfade(
                                    targetState = selected,
                                    animationSpec = tween(durationMillis = 180),
                                    label = "glassNavGlyph",
                                ) { isSelected ->
                                    Icon(
                                        imageVector =
                                            if (isSelected) {
                                                item.filledIcon
                                            } else {
                                                item.icon
                                            },
                                        contentDescription = null,
                                        tint = contentColor,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.height(1.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = contentColor,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 导航选中托盘：surfaceContainerLow 混入主题色，浅色 16% / 深色 24%，保持近不透明。
 * 玻璃浮层与标准底栏 / 导航栏共用同一套选中语义（见 AGENTS.md 6.7、6.10）。
 */
@Composable
private fun selectedNavigationPlatter(): Color {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    return lerp(
        scheme.surfaceContainerLow,
        scheme.primary,
        if (dark) 0.24f else 0.16f,
    ).copy(alpha = 0.94f)
}

/**
 * 标准底栏（导航样式选「标准」时的回退）：占一条高度的 Material 3 NavigationBar。
 * 关闭玻璃后内容不再穿过导航，Today 的控制胶囊会自动回到卡片内 28dp。
 */
@Composable
internal fun DayTrailBottomBar(
    current: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
    hapticsEnabled: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    val colors =
        NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = navigationPlatterColor(),
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    NavigationBar(
        containerColor = navigationBarContainerColor(),
        tonalElevation = 0.dp,
    ) {
        TopLevelDestination.entries.forEach { item ->
            val label = stringResource(item.labelRes)
            val selected = item == current
            NavigationBarItem(
                selected = selected,
                onClick = {
                    if (!selected && hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    }
                    onSelect(item)
                },
                icon = {
                    Icon(
                        imageVector = if (selected) item.filledIcon else item.icon,
                        contentDescription = null,
                        modifier =
                            if (selected) {
                                Modifier.navigationIndicatorRim(width = 64.dp, height = 32.dp)
                            } else {
                                Modifier
                            },
                    )
                },
                label = { Text(text = label) },
                alwaysShowLabel = true,
                colors = colors,
            )
        }
    }
}

/** 宽屏导航栏（>= 600dp）。NavigationRail 自带 insets 处理。 */
@Composable
internal fun DayTrailRail(
    current: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
    hapticsEnabled: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    val colors =
        NavigationRailItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = navigationPlatterColor(),
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    NavigationRail {
        TopLevelDestination.entries.forEach { item ->
            val label = stringResource(item.labelRes)
            val selected = item == current
            NavigationRailItem(
                selected = selected,
                onClick = {
                    if (!selected && hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    }
                    onSelect(item)
                },
                icon = {
                    Icon(
                        imageVector = if (selected) item.filledIcon else item.icon,
                        contentDescription = null,
                        modifier =
                            if (selected) {
                                Modifier.navigationIndicatorRim(width = 56.dp, height = 32.dp)
                            } else {
                                Modifier
                            },
                    )
                },
                label = { Text(text = label) },
                colors = colors,
            )
        }
    }
}

/** 导航区域宽度，供列表内容对齐使用。 */
internal val NavigationRailWidth = 80.dp
