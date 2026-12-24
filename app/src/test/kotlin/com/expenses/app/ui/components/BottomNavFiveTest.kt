package com.expenses.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.expenses.app.preview.screens.FontScale
import com.expenses.app.ui.theme.AppColors
import com.expenses.app.ui.theme.AppHaptics
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.DarkColors
import com.expenses.app.ui.theme.Haptic
import com.expenses.app.ui.theme.LightColors
import com.expenses.app.ui.theme.LocalAppHaptics
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The bar with five items and the plus in its middle (1.0.0 part J, build/keep/v1.0.0/spec-J.md R1 to R13; design
 * J 300 to J 303): their order and names, one look for the whole bar, the plus at rest, pressed and under the pill.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w420dp-h800dp-xhdpi")
class BottomNavFiveTest {
    @get:Rule
    val compose = createComposeRule()

    private val played = mutableListOf<Haptic>()
    private val selected = mutableListOf<MainTab>()
    private var active by mutableStateOf(MainTab.Home)
    private var width by mutableStateOf(360)
    private var scale by mutableStateOf<Float?>(null)
    private var motion by mutableStateOf<BottomNavMotion?>(null)

    private fun show(dark: Boolean = false) {
        val haptics = object : AppHaptics {
            override fun play(haptic: Haptic) {
                played += haptic
            }
        }
        compose.setContent {
            AppTheme(dark = dark, reducedMotion = motion == null) {
                CompositionLocalProvider(LocalAppHaptics provides haptics) {
                    FontScale(scale) {
                        Box(Modifier.requiredWidth(width.dp).testTag("bar")) {
                            val still = motion
                            if (still == null) {
                                BottomNav(active = active, onSelect = { selected += it })
                            } else {
                                BottomNav(active = active, onSelect = { selected += it }, motion = still, start = false)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun look(tab: MainTab, width: Int, scale: Float?) {
        active = tab
        this.width = width
        this.scale = scale
        compose.waitForIdle()
    }

    private val tabs = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    /** The items' bounds from the bar's left edge, in dp, in the order a screen reader meets them. */
    private fun items(): List<Rect> {
        val bar = compose.onNodeWithTag("bar").fetchSemanticsNode().boundsInRoot
        val dp = compose.density.density
        return compose.onAllNodes(tabs).fetchSemanticsNodes().map {
            val r = it.boundsInRoot.translate(-bar.left, -bar.top)
            Rect(r.left / dp, r.top / dp, r.right / dp, r.bottom / dp)
        }
    }

    private fun names(): List<String> = compose.onAllNodes(tabs).fetchSemanticsNodes()
        .map { it.config[SemanticsProperties.ContentDescription].single() }

    private fun selectedNames(): List<String> = compose.onAllNodes(tabs).fetchSemanticsNodes()
        .filter { it.config.getOrNull(SemanticsProperties.Selected) == true }
        .map { it.config[SemanticsProperties.ContentDescription].single() }

    private fun pixels(): PixelMap = compose.onNodeWithTag("bar").captureToImage().toPixelMap()

    /** The colour [x], [y] dp from the bar's top left. */
    private fun PixelMap.at(x: Float, y: Float): Color {
        val dp = compose.density.density
        return this[(x * dp).toInt().coerceIn(0, width - 1), (y * dp).toInt().coerceIn(0, height - 1)]
    }

    private fun near(a: Color, b: Color): Boolean =
        abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) < 0.06f

    private fun assertColor(what: String, expected: Color, actual: Color) =
        assertTrue("$what: expected $expected, was $actual", near(expected, actual))

    @Test fun fiveTabsInOrderEachWithItsNameAndTheOpenOneSelected() {
        show()
        for (scale in listOf(null, 1.3f)) {
            MainTab.entries.forEach { tab ->
                look(tab, 360, scale)
                assertEquals(listOf("Home", "Groups", "Add", "Activity", "You"), names())
                assertEquals(listOf(tab.name), selectedNames())
            }
        }
    }

    /** R4, R8 and the measure of spec-J 6.3: the widest pill, Activity, may be 113 wide at 360. */
    @Test fun at360AndTheUsualTextSizeEveryNameShowsAndNothingTouches() {
        show()
        val pills = MainTab.entries.map { tab ->
            look(tab, 360, null)
            val items = items()
            items.zipWithNext { a, b -> assertTrue("$tab: ${a.right} then ${b.left}", b.left - a.right >= 1f) }
            items.forEachIndexed { i, r ->
                assertEquals("height", 53f, r.height, 0.5f)
                if (i != tab.ordinal) assertEquals("$tab: a closed item", 48f, r.width, 0.5f)
            }
            items[tab.ordinal].width
        }
        // The design's widths: Home 96, Groups 106, Add 84, Activity 109, You 81.
        listOf(96f, 106f, 84f, 109f, 81f).forEachIndexed { i, drawn ->
            assertEquals("${MainTab.entries[i]}'s pill: $pills", drawn, pills[i], 2f)
        }
        assertTrue("Activity's pill: $pills", pills.max() <= 113f)
    }

    /** R7, R8: one name does not fit, so no tab shows one: five items 48 wide, the dock as high as ever. */
    @Test fun whereOneNameDoesNotFitEveryTabShowsItsIconAlone() {
        show()
        for ((width, scale) in listOf(320 to null, 355 to null, 360 to 1.15f, 360 to 1.3f, 360 to 2f)) {
            MainTab.entries.forEach { tab ->
                look(tab, width, scale)
                items().forEach {
                    assertEquals("$tab at $width, $scale: width", 48f, it.width, 0.5f)
                    assertEquals("$tab at $width, $scale: height", 53f, it.height, 0.5f)
                }
                // The pill is a 48 circle round the icon: beside it, where a name would start, is the dock.
                val open = items()[tab.ordinal]
                val beside = if (tab == MainTab.You) open.left - 3f else open.right + 3f
                assertColor("$tab at $width, $scale: beside the pill", LightColors.bgSurfaceRaised, pixels().at(beside, open.center.y))
            }
        }
    }

    /**
     * W12 review, BW12-3: five items need 291 with the space the dock has beside it. In a narrower window (a cover screen, a
     * third of a split screen) that space gives way, never an item: each stays 48 wide, whole, inside the dock's border.
     */
    @Test fun inANarrowWindowEveryItemStaysWhole() {
        show()
        for (scale in listOf(null, 2f)) for (width in listOf(291, 290, 280, 260, 250, 244)) {
            MainTab.entries.forEach { tab ->
                look(tab, width, scale)
                val items = items()
                val at = "$tab at $width, $scale: $items"
                assertEquals(at, 5, items.size)
                items.forEach { assertEquals(at, 48f, it.width, 0.6f) }
                items.zipWithNext { a, b -> assertTrue(at, b.left - a.right >= -0.01f) }
                assertTrue(at, items.first().left >= 1.4f && items.last().right <= width - 1.4f)
                assertEquals("as far from both edges: $at", items.first().left, width - items.last().right, 1.1f)
            }
        }
    }

    /** From 291 on the bar is what it always was: its dock 16 from both edges, with the rim of 1.5. */
    @Test fun from291OnTheDockIsAsFarFromTheEdgesAsDrawn() {
        show()
        for (width in listOf(291, 320, 360, 411)) {
            look(MainTab.Home, width, null)
            val shown = pixels()
            val y = items().first().center.y
            val page = shown.at(1f, y)
            for (fromEdge in listOf<(Float) -> Float>({ it }, { width - it })) {
                assertColor("$width: beside the dock is the page", page, shown.at(fromEdge(14.5f), y))
                assertColor("$width: the dock's rim", LightColors.borderSubtle, shown.at(fromEdge(16.75f), y))
                assertColor("$width: the dock", LightColors.bgSurfaceRaised, shown.at(fromEdge(19f), y))
            }
        }
    }

    @Test fun onAWidePhoneTheNamesStayAtTheLargestTextAndTheDockGrows() {
        show()
        val heights = MainTab.entries.map { tab ->
            look(tab, 411, 2f)
            val items = items()
            assertTrue("$tab's pill has its name: ${items[tab.ordinal].width}", items[tab.ordinal].width > 90f)
            items.zipWithNext { a, b -> assertTrue("$tab: ${a.right} then ${b.left}", b.left - a.right >= 1f) }
            items.first().height
        }
        assertEquals("the same height on every tab", 1, heights.toSet().size)
        assertTrue("the dock grows with the text: $heights", heights.first() > 60f)
    }

    /** R2, R3: a 40 circle in `color/bg/inverse` with the plus in `color/text/inverse`, in a 48 slot, the same on every other tab. */
    @Test fun atRestThePlusIsADarkCircleInItsSlot() = atRest(dark = false, LightColors)

    @Test fun atRestThePlusIsAWhiteCircleInTheDarkTheme() = atRest(dark = true, DarkColors)

    private fun atRest(dark: Boolean, colors: AppColors) {
        show(dark)
        for (tab in MainTab.entries - MainTab.Add) {
            look(tab, 360, null)
            val slot = items()[MainTab.Add.ordinal]
            assertEquals(48f, slot.width, 0.5f)
            val c = slot.center
            val shown = pixels()
            assertColor("the plus's centre", colors.textInverse, shown.at(c.x, c.y))
            // The plus is 14 long: at 11 from the centre is the circle, at 19 still, at 22 the dock.
            for (r in listOf(11f, 19f)) {
                listOf(c.x - r to c.y, c.x + r to c.y, c.x to c.y - r, c.x to c.y + r)
                    .forEach { (x, y) -> assertColor("$tab: the circle at $r", colors.bgInverse, shown.at(x, y)) }
            }
            for (x in listOf(c.x - 22f, c.x + 22f)) assertColor("$tab: the dock beside it", colors.bgSurfaceRaised, shown.at(x, c.y))
        }
    }

    /** R5, R6: under the open pill nothing of the circle shows, in both looks. */
    @Test fun theOpenPillCoversTheCircle() {
        show()
        for ((width, scale) in listOf(360 to null, 360 to 1.3f, 411 to 2f)) {
            look(MainTab.Add, width, scale)
            val open = items()[MainTab.Add.ordinal]
            val shown = pixels()
            val dp = compose.density.density
            // Left of the plus and the name nothing is drawn on the pill, so any dark pixel there would be the circle.
            for (px in (open.left * dp).toInt()..((open.left + 15f) * dp).toInt()) {
                for (py in (open.top * dp).toInt()..(open.bottom * dp).toInt()) {
                    val p = shown[px, py]
                    assertTrue("a dark pixel at $px, $py at $width, $scale: $p", p.green > 0.25f)
                }
            }
        }
    }

    /** R12: pressed, the plus shows a ring of `state/pressed` round its circle and a tint on it. */
    @Test fun pressedThePlusShowsARing() {
        show()
        look(MainTab.Home, 360, null)
        val c = items()[MainTab.Add.ordinal].center
        compose.onNodeWithContentDescription("Add").performTouchInput { down(center) }
        compose.waitForIdle()
        val shown = pixels()
        val ring = shown.at(c.x + 22f, c.y)
        val dock = LightColors.bgSurfaceRaised
        assertTrue("a ring round the circle: $ring", dock.green - ring.green > 0.05f)
        val face = shown.at(c.x + 15f, c.y)
        assertTrue("a tint on the circle: $face", face.green - LightColors.bgInverse.green > 0.05f)
        // The ring is a circle: nothing in the slot's corner.
        assertColor("the slot's corner", dock, shown.at(c.x + 22f, c.y + 22f))
        compose.onNodeWithContentDescription("Add").performTouchInput { up() }
        compose.waitForIdle()
        assertColor("released", dock, pixels().at(c.x + 22f, c.y))
    }

    /**
     * 2.7: no tint fade. With the pill half over the plus, and half over Groups, what lies on the pill is on-brand and the
     * rest keeps its colour, cut at the pill's edge.
     */
    @Test fun aPassingPillCutsTheIconsAtItsEdge() {
        motion = BottomNavMotion.at(MainTab.Home)
        show()
        compose.waitForIdle()
        for (step in 1..19) {
            val s = step / 20f
            compose.runOnUiThread {
                runBlocking { motion!!.holdBetween(MainTab.Home, MainTab.Add, s) }
            }
            compose.waitForIdle()
            val shown = pixels()
            val plus = items()[MainTab.Add.ordinal]
            val dp = compose.density.density
            // The plus's centre row, 12 to 36 from the slot's left; it rides from the dock's middle to the face's.
            val y = plus.center.y - 2.5f * s
            val row = (((plus.left + 18f) * dp).toInt()..((plus.left + 29f) * dp).toInt()).map { it to shown[it, (y * dp).toInt()] }
            row.forEach { (x, p) ->
                val onPill = near(p, LightColors.textOnBrand)
                val onCircle = near(p, LightColors.textInverse)
                val edge = row.zipWithNext().any { (a, b) -> !near(a.second, b.second) && x in a.first - 1..b.first + 1 }
                assertTrue("the plus at $s has a colour of neither: $p at $x", onPill || onCircle || edge)
            }
            // Once on the circle again, never back on the pill: one cut.
            assertTrue("one cut at $s", row.zipWithNext().count { (a, b) -> near(a.second, LightColors.textInverse) && near(b.second, LightColors.textOnBrand) } == 0)
        }
        assertEquals("the names are not drawn half faded in this test", MainTab.Home, active)
    }

    /** R9, R13: a tap on another tab ticks, the plus too; a tap on the open one does not, the plus too. */
    @Test fun aTapOnTheOpenTabPlaysNothing() {
        show()
        compose.onNodeWithContentDescription("Add").performClick()
        assertEquals(listOf(Haptic.Selection), played)
        look(MainTab.Add, 360, null)
        compose.onNodeWithContentDescription("Add").performClick()
        assertEquals(listOf(Haptic.Selection), played)
        assertEquals(listOf(MainTab.Add, MainTab.Add), selected)
    }
}
