package com.hmilyld.daytrail.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.hmilyld.daytrail.data.prefs.ThemeAccent
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主题色的对比度与整页着色回归。
 *
 * 浅色 primary 会直接作为文字/图标色（导航选中态、按钮文字、链接、轨迹线），
 * 深色 primary 也一样，因此所有主题色在各自底色、容器与导航选中托盘上都必须
 * 满足 WCAG AA 正文 4.5:1；同时中性表面必须随主题色带色，不能退回「只换按钮色」。
 */
class ThemeContrastTest {
    private fun contrast(
        a: Color,
        b: Color,
    ): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        val lighter = maxOf(la, lb)
        val darker = minOf(la, lb)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun assertAa(
        label: String,
        foreground: Color,
        background: Color,
    ) {
        val ratio = contrast(foreground, background)
        assertTrue("$label contrast $ratio < 4.5", ratio >= 4.5)
    }

    @Test
    fun `accent roles meet AA on every theme color`() {
        ThemeAccent.entries.forEach { accent ->
            listOf(false, true).forEach { dark ->
                val mode = if (dark) "dark" else "light"
                val roles = accent.roles(dark)
                assertAa("$accent/$mode onPrimary on primary", roles.onPrimary, roles.primary)
                assertAa(
                    "$accent/$mode onPrimaryContainer on primaryContainer",
                    roles.onPrimaryContainer,
                    roles.primaryContainer,
                )
            }
        }
    }

    @Test
    fun `scheme text and selected navigation platter meet AA`() {
        ThemeAccent.entries.forEach { accent ->
            listOf(false, true).forEach { dark ->
                val mode = if (dark) "dark" else "light"
                val scheme = accent.colorSchemeFor(dark)
                assertAa("$accent/$mode primary on background", scheme.primary, scheme.background)
                assertAa("$accent/$mode primary on surface", scheme.primary, scheme.surface)
                assertAa(
                    "$accent/$mode onSurface on background",
                    scheme.onSurface,
                    scheme.background,
                )
                assertAa(
                    "$accent/$mode onSurfaceVariant on background",
                    scheme.onSurfaceVariant,
                    scheme.background,
                )
                assertAa(
                    "$accent/$mode onSurfaceVariant on card",
                    scheme.onSurfaceVariant,
                    scheme.surfaceContainerLow,
                )
                val platter =
                    lerp(
                        scheme.surfaceContainerLow,
                        scheme.primary,
                        if (dark) 0.24f else 0.16f,
                    ).copy(alpha = 1f)
                assertAa("$accent/$mode primary on nav platter", scheme.primary, platter)
            }
        }
    }

    @Test
    fun `neutral surfaces are tinted by the accent seed`() {
        ThemeAccent.entries.forEach { accent ->
            listOf(false, true).forEach { dark ->
                val plain = ThemeAccent.BLUE.colorSchemeFor(dark)
                val scheme = accent.colorSchemeFor(dark)
                val base =
                    if (accent == ThemeAccent.BLUE) {
                        // BLUE 以自己为基准，与 SLATE 比较确认不是同一套中性色。
                        ThemeAccent.SLATE.colorSchemeFor(dark)
                    } else {
                        plain
                    }
                assertNotEquals(
                    "$accent/${if (dark) "dark" else "light"} background should differ",
                    base.background,
                    scheme.background,
                )
                assertNotEquals(
                    "$accent/${if (dark) "dark" else "light"} card should differ",
                    base.surfaceContainerLow,
                    scheme.surfaceContainerLow,
                )
            }
        }
    }
}
