package com.hmilyld.daytrail.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.hmilyld.daytrail.R
import com.hmilyld.daytrail.data.prefs.NavStyle
import com.hmilyld.daytrail.data.prefs.TabAnimation
import com.hmilyld.daytrail.data.prefs.ThemeAccent
import com.hmilyld.daytrail.data.prefs.ThemeMode
import com.hmilyld.daytrail.ui.theme.TrailSpacing
import com.hmilyld.daytrail.ui.theme.roles
import com.hmilyld.daytrail.ui.theme.swatchColor

/** 主题色的色块选择器：五个强调色种子，选中态带勾与主题色外环。 */
@Composable
internal fun ThemeAccentSelector(
    selected: ThemeAccent,
    onSelect: (ThemeAccent) -> Unit,
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = TrailSpacing.sm, vertical = TrailSpacing.md)
                .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(TrailSpacing.xs),
    ) {
        ThemeAccent.entries.forEach { accent ->
            val isSelected = accent == selected
            val label = stringResource(accent.labelRes())
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = TrailSpacing.minTouchTarget)
                        .clip(MaterialTheme.shapes.small)
                        .selectable(
                            selected = isSelected,
                            onClick = { onSelect(accent) },
                            role = Role.RadioButton,
                        ).padding(vertical = TrailSpacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(TrailSpacing.tight),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color =
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    },
                                shape = CircleShape,
                            ).padding(4.dp)
                            .clip(CircleShape)
                            .background(accent.swatchColor(dark)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = accent.roles(dark).onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                        if (isSelected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
            }
        }
    }
}

/** 页面切换动效选择：滑动 / 淡入。 */
@Composable
internal fun TabAnimationSelector(
    selected: TabAnimation,
    onSelect: (TabAnimation) -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(TrailSpacing.lg)
                .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(TrailSpacing.sm),
    ) {
        TabAnimation.entries.forEach { animation ->
            val isSelected = animation == selected
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = TrailSpacing.minTouchTarget)
                        .clip(shape)
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                            } else {
                                Color.Transparent
                            },
                        ).border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color =
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            shape = shape,
                        ).selectable(
                            selected = isSelected,
                            onClick = { onSelect(animation) },
                            role = Role.RadioButton,
                        ).padding(horizontal = TrailSpacing.md, vertical = TrailSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(animation.labelRes()),
                    style = MaterialTheme.typography.titleSmall,
                    color =
                        if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    modifier = Modifier.weight(1f),
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/** 导航样式选择：两张带小预览的选项卡，参考 FlClash 的主题预览选择。 */
@Composable
internal fun NavStyleSelector(
    selected: NavStyle,
    onSelect: (NavStyle) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(TrailSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(TrailSpacing.md),
    ) {
        NavStyle.entries.forEach { style ->
            val isSelected = style == selected
            val shape = MaterialTheme.shapes.medium
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                            } else {
                                Color.Transparent
                            },
                        ).border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color =
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            shape = shape,
                        ).selectable(
                            selected = isSelected,
                            onClick = { onSelect(style) },
                            role = Role.RadioButton,
                        ).padding(TrailSpacing.md),
                verticalArrangement = Arrangement.spacedBy(TrailSpacing.sm),
            ) {
                NavStylePreview(style)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(style.labelRes()),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(style.descRes()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavStylePreview(style: NavStyle) {
    val navShape = MaterialTheme.shapes.extraLarge
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (style == NavStyle.GLASS) {
            Row(
                modifier =
                    Modifier
                        .padding(bottom = 5.dp)
                        .width(168.dp)
                        .height(30.dp)
                        .clip(navShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, navShape)
                        .padding(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                previewNavItems(selectedIndex = 1, itemShape = navShape)
            }
        } else {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                previewNavItems(selectedIndex = 1, itemShape = MaterialTheme.shapes.small)
            }
        }
    }
}

@Composable
private fun RowScope.previewNavItems(
    selectedIndex: Int,
    itemShape: Shape,
) {
    repeat(4) { index ->
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(itemShape)
                    .background(
                        if (index == selectedIndex) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        } else {
                            Color.Transparent
                        },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (index == selectedIndex) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ),
            )
        }
    }
}

internal fun ThemeMode.labelRes(): Int =
    when (this) {
        ThemeMode.SYSTEM -> R.string.settings_theme_system
        ThemeMode.LIGHT -> R.string.settings_theme_light
        ThemeMode.DARK -> R.string.settings_theme_dark
    }

internal fun ThemeAccent.labelRes(): Int =
    when (this) {
        ThemeAccent.BLUE -> R.string.theme_accent_blue
        ThemeAccent.TEAL -> R.string.theme_accent_teal
        ThemeAccent.PURPLE -> R.string.theme_accent_purple
        ThemeAccent.ROSE -> R.string.theme_accent_rose
        ThemeAccent.SLATE -> R.string.theme_accent_slate
    }

internal fun NavStyle.labelRes(): Int =
    when (this) {
        NavStyle.GLASS -> R.string.nav_style_glass
        NavStyle.STANDARD -> R.string.nav_style_standard
    }

internal fun NavStyle.descRes(): Int =
    when (this) {
        NavStyle.GLASS -> R.string.nav_style_glass_desc
        NavStyle.STANDARD -> R.string.nav_style_standard_desc
    }

internal fun TabAnimation.labelRes(): Int =
    when (this) {
        TabAnimation.SLIDE -> R.string.tab_animation_slide
        TabAnimation.FADE -> R.string.tab_animation_fade
    }
