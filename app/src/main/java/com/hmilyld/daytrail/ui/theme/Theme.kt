package com.hmilyld.daytrail.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.view.WindowCompat
import com.hmilyld.daytrail.data.prefs.ThemeAccent

private val LightScheme =
    lightColorScheme(
        primary = TrailColors.Blue40,
        onPrimary = Color.White,
        primaryContainer = TrailColors.Blue90,
        onPrimaryContainer = TrailColors.Blue10,
        secondary = TrailColors.Green40,
        onSecondary = Color.White,
        secondaryContainer = TrailColors.Green90,
        onSecondaryContainer = TrailColors.Green10,
        tertiary = TrailColors.Amber40,
        onTertiary = Color.White,
        tertiaryContainer = TrailColors.Amber90,
        onTertiaryContainer = TrailColors.Amber10,
        error = TrailColors.Red40,
        onError = Color.White,
        errorContainer = TrailColors.Red90,
        onErrorContainer = TrailColors.Red10,
        background = TrailColors.SurfaceLight,
        onBackground = TrailColors.OnSurfaceLight,
        surface = TrailColors.SurfaceLight,
        onSurface = TrailColors.OnSurfaceLight,
        surfaceVariant = TrailColors.SurfaceContainerHighLight,
        onSurfaceVariant = TrailColors.OnSurfaceVariantLight,
        surfaceContainerLowest = TrailColors.SurfaceContainerLowestLight,
        surfaceContainerLow = TrailColors.SurfaceContainerLight,
        surfaceContainer = TrailColors.SurfaceContainerLight,
        surfaceContainerHigh = TrailColors.SurfaceContainerHighLight,
        surfaceContainerHighest = TrailColors.SurfaceContainerHighestLight,
        outline = TrailColors.OutlineLight,
        outlineVariant = TrailColors.OutlineVariantLight,
        inverseSurface = TrailColors.OnSurfaceLight,
        inverseOnSurface = TrailColors.SurfaceLight,
    )

private val DarkScheme =
    darkColorScheme(
        // 深色下主色用浅蓝：同一个 #1D4ED8 在深色背景上只有 3.x:1，
        // 既不能让蓝字可读，也让轨迹线糊在深色地图里。
        primary = TrailColors.Blue80,
        onPrimary = TrailColors.Blue10,
        primaryContainer = TrailColors.BlueContainerDark,
        onPrimaryContainer = TrailColors.Blue90,
        secondary = TrailColors.Green60,
        onSecondary = TrailColors.Green10,
        // 深色下「成功」状态用低饱和绿底，不能直接用 Green10（太暗发黑）
        secondaryContainer = TrailColors.GreenContainerDark,
        onSecondaryContainer = TrailColors.Green90,
        tertiary = TrailColors.Amber40,
        onTertiary = Color.Black,
        tertiaryContainer = TrailColors.Amber10,
        onTertiaryContainer = TrailColors.Amber90,
        // 深色下 error 用浅红：深红在 #12151A 上只有 3.79:1
        error = TrailColors.Red80,
        onError = TrailColors.RedOnDark,
        errorContainer = TrailColors.RedContainerDark,
        onErrorContainer = TrailColors.RedOnContainerDark,
        background = TrailColors.SurfaceDark,
        onBackground = TrailColors.OnSurfaceDark,
        surface = TrailColors.SurfaceDark,
        onSurface = TrailColors.OnSurfaceDark,
        surfaceVariant = TrailColors.SurfaceContainerHighDark,
        onSurfaceVariant = TrailColors.OnSurfaceVariantDark,
        surfaceContainerLowest = TrailColors.SurfaceContainerLowestDark,
        surfaceContainerLow = TrailColors.SurfaceContainerDark,
        surfaceContainer = TrailColors.SurfaceContainerDark,
        surfaceContainerHigh = TrailColors.SurfaceContainerHighDark,
        surfaceContainerHighest = TrailColors.SurfaceContainerHighestDark,
        outline = TrailColors.OutlineDark,
        outlineVariant = TrailColors.OutlineVariantDark,
        inverseSurface = TrailColors.OnSurfaceDark,
        inverseOnSurface = TrailColors.SurfaceDark,
    )

/** 主题色种子（强调色与中性底色的共同色相来源）。 */
internal fun ThemeAccent.seedColor(): Color =
    when (this) {
        ThemeAccent.BLUE -> TrailColors.Blue40
        // TEAL / ROSE 取深一档：浅色选中托盘是 primary 16% 混合，原色值在其上不足
        // 4.5:1（TEAL 4.29、ROSE 4.52 贴线）；深一档后白字、正文与选中托盘都过 AA。
        ThemeAccent.TEAL -> Color(0xFF115E59)
        ThemeAccent.PURPLE -> Color(0xFF6D28D9)
        ThemeAccent.ROSE -> Color(0xFFAD1457)
        ThemeAccent.SLATE -> Color(0xFF475569)
    }

/**
 * 强调色族的四个角色；只有 primary 系列随主题色变，语义色保持固定。
 */
internal data class AccentRoles(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
)

/**
 * 从主题色种子派生强调色族。
 *
 * BLUE 沿用原有实测对比度色值；其余种子按固定明度推导，保证浅色 primary 上白字、
 * 深色 primary 上深字与 container 内的对比度都超过 4.5:1（派生规则见注释与预览）。
 */
internal fun ThemeAccent.roles(dark: Boolean): AccentRoles {
    if (this == ThemeAccent.BLUE) {
        return if (dark) {
            AccentRoles(
                primary = TrailColors.Blue80,
                onPrimary = TrailColors.Blue10,
                primaryContainer = TrailColors.BlueContainerDark,
                onPrimaryContainer = TrailColors.Blue90,
            )
        } else {
            AccentRoles(
                primary = TrailColors.Blue40,
                onPrimary = Color.White,
                primaryContainer = TrailColors.Blue90,
                onPrimaryContainer = TrailColors.Blue10,
            )
        }
    }
    val seed = seedColor()
    return if (dark) {
        AccentRoles(
            primary = lerp(seed, Color.White, 0.68f),
            onPrimary = lerp(seed, Color.Black, 0.78f),
            primaryContainer = lerp(seed, Color.Black, 0.62f),
            onPrimaryContainer = lerp(seed, Color.White, 0.78f),
        )
    } else {
        AccentRoles(
            primary = seed,
            onPrimary = Color.White,
            primaryContainer = lerp(seed, Color.White, 0.84f),
            onPrimaryContainer = lerp(seed, Color.Black, 0.55f),
        )
    }
}

/** 主题设置里的色块预览：显示当前明暗模式下的 primary。 */
internal fun ThemeAccent.swatchColor(dark: Boolean): Color = roles(dark).primary

/**
 * 中性表面随主题色轻微带色（借鉴 FlClash 的 seeded scheme）：
 * 只混入很少的种子色，浅色仍是近白纸色/浅灰页，深色仍是深灰，仅带出整体色调；
 * 文字与 semantic 色保持中性/固定，避免整页染色后对比度漂移。
 * 页面底比卡片多混一点，让空白区先带出主题色，卡片仍保持干净的明度台阶。
 */
private fun ThemeAccent.surfaceColor(
    base: Color,
    dark: Boolean,
    page: Boolean = false,
): Color =
    lerp(
        base,
        seedColor(),
        if (dark) {
            if (page) 0.075f else 0.055f
        } else {
            if (page) 0.040f else 0.026f
        },
    )

internal fun ThemeAccent.colorSchemeFor(dark: Boolean): ColorScheme {
    val base = if (dark) DarkScheme else LightScheme
    val roles = roles(dark)
    return base.copy(
        primary = roles.primary,
        onPrimary = roles.onPrimary,
        primaryContainer = roles.primaryContainer,
        onPrimaryContainer = roles.onPrimaryContainer,
        background = surfaceColor(base.background, dark, page = true),
        surface = surfaceColor(base.surface, dark, page = true),
        surfaceVariant = surfaceColor(base.surfaceVariant, dark),
        surfaceContainerLowest = surfaceColor(base.surfaceContainerLowest, dark),
        surfaceContainerLow = surfaceColor(base.surfaceContainerLow, dark),
        surfaceContainer = surfaceColor(base.surfaceContainer, dark),
        surfaceContainerHigh = surfaceColor(base.surfaceContainerHigh, dark),
        surfaceContainerHighest = surfaceColor(base.surfaceContainerHighest, dark),
        outline = lerp(base.outline, seedColor(), if (dark) 0.08f else 0.05f),
    )
}

/**
 * 应用主题。故意不启用动态取色：轨迹线颜色必须稳定，
 * 不能随用户壁纸变化，否则地图上的路径会失去一致性。
 * 主题色不仅换 primary 系列，也按小比例混入中性表面（background / surface /
 * surfaceContainer* / outline），整页底色会随主题色协同带色；记录绿 / 提醒琥珀 /
 * 错误红等语义色保持固定。
 *
 * 同时同步状态栏 / 导航栏图标颜色：深色主题下必须是浅色图标，
 * 否则状态栏会变成「浅底浅字」看不清。
 */
@Composable
fun DayTrailTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accent: ThemeAccent = ThemeAccent.BLUE,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = accent.colorSchemeFor(darkTheme),
        typography = DayTrailTypography,
        shapes = DayTrailShapes,
        content = content,
    )
}

@Preview(name = "Light", showBackground = true)
@Composable
private fun ThemeLightPreview() {
    DayTrailTheme(darkTheme = false) {
        Surface { Text(text = "行迹", style = MaterialTheme.typography.titleLarge) }
    }
}

@Preview(name = "Dark", showBackground = true)
@Composable
private fun ThemeDarkPreview() {
    DayTrailTheme(darkTheme = true) {
        Surface { Text(text = "行迹", style = MaterialTheme.typography.titleLarge) }
    }
}
