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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.view.WindowCompat
import com.hmilyld.daytrail.data.prefs.ThemeAccent

/**
 * 默认主题「苔石」的完整浅色方案，取自路石软陶图标：
 * 燕麦纸底、暖白卡片、苔墨结构、赤陶强调、赭石提醒、砖红错误。
 */
private val LightScheme =
    lightColorScheme(
        primary = TrailColors.Moss40,
        onPrimary = TrailColors.MossOnLight,
        primaryContainer = TrailColors.MossContainerLight,
        onPrimaryContainer = TrailColors.OnMossContainerLight,
        secondary = TrailColors.Clay40,
        onSecondary = TrailColors.ClayOnLight,
        secondaryContainer = TrailColors.ClayContainerLight,
        onSecondaryContainer = TrailColors.OnClayContainerLight,
        tertiary = TrailColors.Ochre40,
        onTertiary = TrailColors.OchreOnLight,
        tertiaryContainer = TrailColors.OchreContainerLight,
        onTertiaryContainer = TrailColors.OnOchreContainerLight,
        error = TrailColors.Brick40,
        onError = TrailColors.BrickOnLight,
        errorContainer = TrailColors.BrickContainerLight,
        onErrorContainer = TrailColors.OnBrickContainerLight,
        background = TrailColors.SurfaceLight,
        onBackground = TrailColors.OnSurfaceLight,
        surface = TrailColors.SurfaceLight,
        onSurface = TrailColors.OnSurfaceLight,
        surfaceVariant = TrailColors.SurfaceContainerHighLight,
        onSurfaceVariant = TrailColors.OnSurfaceVariantLight,
        surfaceContainerLowest = TrailColors.SurfaceContainerLowestLight,
        surfaceContainerLow = TrailColors.SurfaceContainerLowLight,
        surfaceContainer = TrailColors.SurfaceContainerLight,
        surfaceContainerHigh = TrailColors.SurfaceContainerHighLight,
        surfaceContainerHighest = TrailColors.SurfaceContainerHighestLight,
        outline = TrailColors.OutlineLight,
        outlineVariant = TrailColors.OutlineVariantLight,
        inverseSurface = TrailColors.OnSurfaceLight,
        inverseOnSurface = TrailColors.SurfaceLight,
    )

/**
 * 默认主题「苔石」的深色方案：松墨夜底、深苔卡片、浅苔主色、杏色赤陶。
 */
private val DarkScheme =
    darkColorScheme(
        primary = TrailColors.Moss80,
        onPrimary = TrailColors.Moss10,
        primaryContainer = TrailColors.MossContainerDark,
        onPrimaryContainer = TrailColors.Moss90,
        secondary = TrailColors.Clay80,
        onSecondary = TrailColors.Clay10,
        secondaryContainer = TrailColors.ClayContainerDark,
        onSecondaryContainer = TrailColors.Clay90,
        tertiary = TrailColors.Ochre80,
        onTertiary = TrailColors.OchreOnDark,
        tertiaryContainer = TrailColors.OchreContainerDark,
        onTertiaryContainer = TrailColors.OnOchreContainerDark,
        error = TrailColors.Brick80,
        onError = TrailColors.BrickOnDark,
        errorContainer = TrailColors.BrickContainerDark,
        onErrorContainer = TrailColors.OnBrickContainerDark,
        background = TrailColors.SurfaceDark,
        onBackground = TrailColors.OnSurfaceDark,
        surface = TrailColors.SurfaceDark,
        onSurface = TrailColors.OnSurfaceDark,
        surfaceVariant = TrailColors.SurfaceContainerHighDark,
        onSurfaceVariant = TrailColors.OnSurfaceVariantDark,
        surfaceContainerLowest = TrailColors.SurfaceContainerLowestDark,
        surfaceContainerLow = TrailColors.SurfaceContainerLowDark,
        surfaceContainer = TrailColors.SurfaceContainerDark,
        surfaceContainerHigh = TrailColors.SurfaceContainerHighDark,
        surfaceContainerHighest = TrailColors.SurfaceContainerHighestDark,
        outline = TrailColors.OutlineDark,
        outlineVariant = TrailColors.OutlineVariantDark,
        inverseSurface = TrailColors.OnSurfaceDark,
        inverseOnSurface = TrailColors.SurfaceDark,
    )

/**
 * 主题色种子。
 *
 * 苔石是默认主题，使用上面两套完整手工方案；其余四个种子只派生强调色族，
 * 并以小比例染进同一套暖纸中性表面，因此纸感与语义色不会跟着换主题漂移。
 */
internal fun ThemeAccent.seedColor(): Color =
    when (this) {
        ThemeAccent.CAIRN -> TrailColors.Moss40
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
 * 苔石直接使用手工色值；其余种子按固定明度推导，保证浅色 primary 上白字、
 * 深色 primary 上深字与 container 内的对比度都超过 4.5:1（派生规则见注释与预览）。
 */
internal fun ThemeAccent.roles(dark: Boolean): AccentRoles {
    if (this == ThemeAccent.CAIRN) {
        return if (dark) {
            AccentRoles(
                primary = TrailColors.Moss80,
                onPrimary = TrailColors.Moss10,
                primaryContainer = TrailColors.MossContainerDark,
                onPrimaryContainer = TrailColors.Moss90,
            )
        } else {
            AccentRoles(
                primary = TrailColors.Moss40,
                onPrimary = TrailColors.MossOnLight,
                primaryContainer = TrailColors.MossContainerLight,
                onPrimaryContainer = TrailColors.OnMossContainerLight,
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

/** 浅色页面底的最低亮度：保住固定语义色（赤陶 / 赭石）在页面上的 AA 对比度。 */
private val LightPageMinLuminance = TrailColors.SurfaceLight.luminance() + 0.004f

/**
 * 浅色页面底先按主题色染色，再向暖白提亮到不低于基准亮度，只保留色相。
 * 种子色都比燕麦纸深，直接混色会把页面压暗，固定赤陶 / 赭石在页面底上会跌破 4.5:1。
 */
private fun ensureLightPageContrast(color: Color): Color {
    if (color.luminance() >= LightPageMinLuminance) return color
    var low = 0f
    var high = 1f
    repeat(16) {
        val mid = (low + high) / 2f
        if (lerp(color, Color.White, mid).luminance() >= LightPageMinLuminance) {
            high = mid
        } else {
            low = mid
        }
    }
    return lerp(color, Color.White, high)
}

/**
 * 中性表面随主题色轻微带色（借鉴 FlClash 的 seeded scheme）：
 * 只混入很少的种子色，页面底比卡片多混一点，让空白区先带出主题色，
 * 卡片仍保持干净的明度台阶。
 *
 * 苔石本身已经是完整的暖纸方案，不再叠种子色；其余四个主题都在暖纸底上染色，
 * 而不是退回旧的冷蓝灰底。
 */
private fun ThemeAccent.surfaceColor(
    base: Color,
    dark: Boolean,
    page: Boolean = false,
): Color {
    if (this == ThemeAccent.CAIRN) return base
    val tinted =
        lerp(
            base,
            seedColor(),
            if (dark) {
                if (page) 0.075f else 0.055f
            } else {
                if (page) 0.040f else 0.026f
            },
        )
    return if (dark || !page) tinted else ensureLightPageContrast(tinted)
}

internal fun ThemeAccent.colorSchemeFor(dark: Boolean): ColorScheme {
    val base = if (dark) DarkScheme else LightScheme
    val roles = roles(dark)
    val tinted = this != ThemeAccent.CAIRN
    // 反色场景（Snackbar 操作字等）在浅色方案里落在深色容器上，需要用浅色强调；
    // 深色方案则反过来。不能沿用 Material 3 默认的紫色 inversePrimary。
    val inversePrimary = if (dark) roles(dark = false).primary else roles(dark = true).primary
    return base.copy(
        primary = roles.primary,
        onPrimary = roles.onPrimary,
        primaryContainer = roles.primaryContainer,
        onPrimaryContainer = roles.onPrimaryContainer,
        // 组件若使用 tonalElevation，叠加色必须跟当前主题色一致，而不是固定苔墨
        surfaceTint = roles.primary,
        inversePrimary = inversePrimary,
        background = surfaceColor(base.background, dark, page = true),
        surface = surfaceColor(base.surface, dark, page = true),
        surfaceVariant = surfaceColor(base.surfaceVariant, dark),
        surfaceContainerLowest = surfaceColor(base.surfaceContainerLowest, dark),
        surfaceContainerLow = surfaceColor(base.surfaceContainerLow, dark),
        surfaceContainer = surfaceColor(base.surfaceContainer, dark),
        surfaceContainerHigh = surfaceColor(base.surfaceContainerHigh, dark),
        surfaceContainerHighest = surfaceColor(base.surfaceContainerHighest, dark),
        outline =
            if (tinted) {
                lerp(base.outline, seedColor(), if (dark) 0.08f else 0.05f)
            } else {
                base.outline
            },
    )
}

/**
 * 应用主题。故意不启用动态取色：轨迹线颜色必须稳定，
 * 不能随用户壁纸变化，否则地图上的路径会失去一致性。
 * 默认主题「苔石」使用手工暖纸方案；其余主题只替换强调色族并在暖纸底上轻微染色，
 * 记录赤陶 / 提醒赭石 / 错误砖红等语义色保持固定。
 *
 * 同时同步状态栏 / 导航栏图标颜色：深色主题下必须是浅色图标，
 * 否则状态栏会变成「浅底浅字」看不清。
 */
@Composable
fun DayTrailTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accent: ThemeAccent = ThemeAccent.CAIRN,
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
