package com.expenses.app.ui.screens.currency

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.Tag
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.components.assertWhole
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A row of the Currency sheet and of Add a currency (W14 review, BW14-14): Remove, or the Tag ADDED, sits at the end as drawn,
 * and goes under the texts where an amount or a word of them would break beside it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so what fits is known
class CurrencyRowLargerTextTest {
    @get:Rule
    val compose = createComposeRule()

    private val line = "IDR\u00A012,450,000 in November" // as formatMoney writes it, with a no-break space

    /** @param width the sheet's row on a phone 32 wider. */
    private fun sheetRow(width: Dp, fontScale: Float, subtitle: String = line, tick: Boolean = false) {
        RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent {
            AppTheme(dark = false) {
                Box(Modifier.width(width).testTag("box")) {
                    CurrencyRow("IDR", "Indonesian rupiah", subtitle, CurrencyRowLook.Sheet, trailingMayGoUnder = !tick) {
                        if (tick) {
                            Box(Modifier.size(24.dp).testTag("tick"))
                        } else {
                            AppButton("Remove", onClick = {}, style = ButtonStyle.Ghost, size = ButtonSize.Medium)
                        }
                    }
                }
            }
        }
    }

    private fun part(text: String): SemanticsNode = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()

    private fun at(text: String) = part(text).boundsInRoot

    private fun assertRemoveUnder() {
        listOf("Indonesian rupiah", line, "Remove").forEach { part(it).assertWhole() }
        assertTrue("under the texts", at("Remove").top > at(line).bottom)
        assertEquals("where they start", at(line).left, at("Remove").left, 1.5f)
    }

    @Test fun asDrawn() {
        sheetRow(328.dp, 1f, subtitle = "$1,240 in November")
        assertTrue("at the end", at("Remove").left > at("$1,240 in November").right)
        val row = compose.onNodeWithTag("box").fetchSemanticsNode().boundsInRoot
        assertEquals("in the middle", row.center.y, at("Remove").center.y, with(compose.density) { 4.dp.toPx() })
        listOf("Indonesian rupiah", "$1,240 in November", "Remove").forEach { part(it).assertWhole() }
    }

    @Test fun aLongAmountOnANarrowPhone() {
        sheetRow(288.dp, 1f)
        listOf("Indonesian rupiah", line, "Remove").forEach { part(it).assertWhole() }
    }

    @Test fun aLongAmountAt150() {
        sheetRow(328.dp, 1.5f)
        assertRemoveUnder()
    }

    @Test fun aLongAmountAt200() {
        sheetRow(328.dp, 2f)
        assertRemoveUnder()
    }

    /** The tick is small, and says which one is open: it stays at the end. */
    @Test fun theTickStaysAtTheEnd() {
        sheetRow(328.dp, 2f, tick = true)
        val tick = compose.onNodeWithTag("tick").fetchSemanticsNode().boundsInRoot
        val row = compose.onNodeWithTag("box").fetchSemanticsNode().boundsInRoot
        assertEquals(with(compose.density) { row.right - 12.dp.toPx() }, tick.right, 1f)
    }

    /** Add a currency's row: the Tag ADDED goes under its texts the same way. */
    @Test fun theTagGoesUnderToo() {
        RuntimeEnvironment.setFontScale(2f)
        compose.setContent {
            AppTheme(dark = false) {
                Box(Modifier.width(288.dp)) {
                    CurrencyRow("IDR", "Indonesian rupiah", "IDR", CurrencyRowLook.Card) { Tag("Added", tone = TagTone.Neutral) }
                }
            }
        }
        listOf("Indonesian rupiah", "ADDED").forEach { part(it).assertWhole() }
        assertTrue(at("ADDED").top > at("Indonesian rupiah").bottom)
    }
}
