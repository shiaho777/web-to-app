package com.webtoapp.ui.screens

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.MultiWebAppearance
import com.webtoapp.ui.design.*

@Composable
private fun Choice(title: String, value: String, vararg options: Pair<String, String>, change: (String) -> Unit) {
    val labels = options.map { it.second }
    val selected = options.indexOfFirst { it.first == value }.coerceAtLeast(0)
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    WtaAdaptiveChoices(labels, selected, true) { change(options[it].first) }
}

@Composable
private fun Measure(title: String, value: Int, range: IntRange, unit: String = "dp", change: (Int) -> Unit) {
    WtaFineSlider(title, value, range, display = "$value $unit", onChange = change)
}

@Composable
private fun Options(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap),
        content = content
    )
}

@Composable
internal fun MultiWebTabBehavior(top: Boolean, style: MultiWebAppearance, update: (MultiWebAppearance) -> Unit) {
    val enabled = style.canSwipe(top)
    WtaSettingCard {
        WtaToggleRow(Strings.multiWebSwipe, enabled, { update(style.copy(swipeEnabled = it)) })
        AnimatedVisibility(enabled, enter = WtaExpandIn, exit = WtaShrinkOut) {
            Column {
                Options {
                    Choice(Strings.multiWebArea, style.swipeArea, "PAGE" to Strings.multiWebFull,
                        "BAR" to Strings.multiWebBar, "EDGE" to Strings.multiWebEdge) {
                        update(style.copy(swipeArea = it))
                    }
                    AnimatedVisibility(style.swipeArea != "BAR", enter = WtaExpandIn, exit = WtaShrinkOut) {
                        WtaLabeledChoices(Strings.multiWebPriority, listOf(Strings.multiWebWebScroll, Strings.multiWebSwitch),
                            if (style.preferSiteSwitch) 1 else 0) { update(style.copy(preferSiteSwitch = it == 1)) }
                    }
                }
                WtaToggleRow(Strings.multiWebLoop, style.loopTabs, { update(style.copy(loopTabs = it)) })
            }
        }
        Options {
            Choice(Strings.multiWebAnimation, style.animation(top), "SLIDE" to Strings.multiWebSlide,
                "FADE" to Strings.lrcAnimFade, "NONE" to Strings.lrcAnimNone) { update(style.copy(tabAnimation = it)) }
            Choice(Strings.multiWebAgain, style.reselectAction, "NONE" to Strings.multiWebNothing,
                "RELOAD" to Strings.refresh, "TOP" to Strings.homeScrollTop, "HOME" to Strings.multiWebHome) {
                update(style.copy(reselectAction = it))
            }
        }
        WtaToggleRow(Strings.multiWebHide, style.hideTabsOnScroll, { update(style.copy(hideTabsOnScroll = it)) })
    }
}

@Composable
internal fun MultiWebTabAppearance(
    top: Boolean, style: MultiWebAppearance, icons: Boolean,
    onIcons: (Boolean) -> Unit, update: (MultiWebAppearance) -> Unit
) {
    WtaSettingCard {
        Options {
            Choice(Strings.multiWebTabContent, style.contentMode(icons), "BOTH" to Strings.multiWebBoth,
                "ICONS" to Strings.icon, "TEXT" to Strings.multiWebText) {
                onIcons(it != "TEXT")
                update(style.copy(tabContent = it))
            }
            Choice(Strings.multiWebTabWidth, style.tabWidth, "AUTO" to Strings.tagAuto,
                "EQUAL" to Strings.multiWebEqual, "SCROLL" to Strings.multiWebScroll) { update(style.copy(tabWidth = it)) }
            Choice(Strings.multiWebIndicator, style.indicator(top), "LINE" to Strings.multiWebLine,
                "DOT" to Strings.multiWebDot, "FILL" to Strings.multiWebPill) { update(style.copy(tabIndicator = it)) }
            Choice(Strings.multiWebBarColor, style.backgroundMode(top), "PAGE" to Strings.multiWebPage,
                "THEME" to Strings.tagTheme, "CUSTOM" to Strings.customOption) {
                update(style.copy(tabBackground = it, followPageColor = it == "PAGE"))
            }
        }
        AnimatedVisibility(style.backgroundMode(top) == "CUSTOM", enter = WtaExpandIn, exit = WtaShrinkOut) {
            Column { MultiWebBackgroundFields(style, update) }
        }
    }
}

@Composable
internal fun MultiWebCardAppearance(style: MultiWebAppearance, update: (MultiWebAppearance) -> Unit) {
    WtaSettingCard {
        Options {
            Measure(Strings.fwCornerRadius, style.cardRadius, 0..36) { update(style.copy(cardRadius = it)) }
            Measure(Strings.multiWebGap, style.cardSpacing, 0..24) { update(style.copy(cardSpacing = it)) }
            Measure(Strings.multiWebHeight, style.coverPercent, 0..100, "%") { update(style.copy(coverPercent = it)) }
            if (style.coverPercent > 0) {
                Choice(Strings.multiWebScale, style.coverScale, "CROP" to Strings.multiWebCrop,
                    "FIT" to Strings.multiWebFit, "FILL" to Strings.multiWebStretch) { update(style.copy(coverScale = it)) }
            }
            Choice(Strings.multiWebTitlePosition, style.cardTitle, "TOP" to Strings.lrcPosTop,
                "CENTER" to Strings.lrcPosCenter, "BOTTOM" to Strings.lrcPosBottom) { update(style.copy(cardTitle = it)) }
            Measure(Strings.multiWebShadow, style.cardShadow, 0..12) { update(style.copy(cardShadow = it)) }
            Measure(Strings.floatingWindowOpacity, style.cardOpacity, 30..100, "%") { update(style.copy(cardOpacity = it)) }
        }
        WtaToggleRow(Strings.multiWebBorder, style.cardBorder, { update(style.copy(cardBorder = it)) })
    }
}

@Composable
internal fun MultiWebDrawerOptions(style: MultiWebAppearance, update: (MultiWebAppearance) -> Unit) {
    WtaSettingCard {
        Options {
            WtaLabeledChoices(Strings.multiWebDrawerSide, listOf(Strings.multiWebStartEdge, Strings.multiWebEndEdge),
                if (style.drawerEnd) 1 else 0) { update(style.copy(drawerEnd = it == 1)) }
            var customWidth by rememberSaveable { mutableIntStateOf(style.drawerWidth.takeIf { it != 0 } ?: 300) }
            WtaLabeledChoices(Strings.multiWebDrawerWidth, listOf(Strings.tagAuto, Strings.customOption),
                if (style.drawerWidth == 0) 0 else 1) {
                if (style.drawerWidth != 0) customWidth = style.drawerWidth
                update(style.copy(drawerWidth = if (it == 0) 0 else customWidth))
            }
            AnimatedVisibility(style.drawerWidth != 0, enter = WtaExpandIn, exit = WtaShrinkOut) {
                Measure(Strings.multiWebDrawerWidth, style.drawerWidth.takeIf { it != 0 } ?: customWidth, 200..420) {
                    customWidth = it
                    update(style.copy(drawerWidth = it))
                }
            }
            Choice(Strings.multiWebDrawerGesture, style.drawerGesture, "OFF" to Strings.multiWebOff,
                "EDGE" to Strings.multiWebEdge, "FULL" to Strings.multiWebFull) { update(style.copy(drawerGesture = it)) }
        }
        WtaToggleRow(Strings.multiWebSearchSites, style.drawerSearch, { update(style.copy(drawerSearch = it)) })
        WtaToggleRow(Strings.multiWebSavedSites, style.drawerFavorites, { update(style.copy(drawerFavorites = it)) })
    }
}
