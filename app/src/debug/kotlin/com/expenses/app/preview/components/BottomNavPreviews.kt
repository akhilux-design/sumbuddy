package com.expenses.app.preview.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.preview.screens.FontScale
import com.expenses.app.ui.components.BottomNav
import com.expenses.app.ui.components.BottomNavMotion
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.theme.Space

/**
 * Width of the Bottom Nav in the design picture. It is applied as a required width, so on a 360dp phone the bars
 * reach past the preview's 16dp padding to both screen edges, as in the picture.
 */
private val BottomNavDesignWidth = 360.dp

/** The narrowest phone of the design's table (spec-J.md 2.6): icons alone. */
private val BottomNavNarrowWidth = 320.dp

/**
 * Previews "bottom-nav": the five variants of `Bottom Nav (J)` in the order of the design picture: Home, Groups, Add,
 * Activity and You as the active tab. Then the same bar where a name does not fit (320 wide; larger text), and the
 * strip "Slide · Home to Add": at rest, half way (the pill's edge cuts the plus and the Groups icon), open.
 */
val bottomNavPreviews: List<PreviewEntry> = listOf(
    PreviewEntry(name = "bottom-nav") { Bars() },
    PreviewEntry(name = "bottom-nav-320-wide") { Bars(width = BottomNavNarrowWidth) },
    PreviewEntry(name = "bottom-nav-text-115") { Bars(scale = 1.15f) },
    PreviewEntry(name = "bottom-nav-text-130") { Bars(scale = 1.3f) },
    PreviewEntry(name = "bottom-nav-text-200") { Bars(scale = 2f) },
    PreviewEntry(name = "bottom-nav-slide-home-to-add") {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s16)) {
            Slide(MainTab.Home, 0f)
            Slide(MainTab.Add, HALF_WAY)
            Slide(MainTab.Add, 1f)
        }
    },
)

/** How far the pill is where it first covers half of the plus's circle (spec-J.md 2.7). */
private const val HALF_WAY = 0.65f

@Composable
private fun Bars(width: Dp = BottomNavDesignWidth, scale: Float? = null) {
    FontScale(scale) {
        Column(modifier = Modifier.requiredWidth(width), verticalArrangement = Arrangement.spacedBy(Space.s16)) {
            MainTab.entries.forEach { tab -> BottomNav(active = tab, onSelect = {}) }
        }
    }
}

/** The bar with the pill [done] of the way from Home to the plus, held there. */
@Composable
private fun Slide(active: MainTab, done: Float) {
    val motion = remember { BottomNavMotion.at(MainTab.Home) }
    LaunchedEffect(motion) { motion.holdBetween(MainTab.Home, MainTab.Add, done) }
    BottomNav(active = active, onSelect = {}, modifier = Modifier.requiredWidth(BottomNavDesignWidth), motion = motion, start = false)
}
