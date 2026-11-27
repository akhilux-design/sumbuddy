package com.expenses.app.ui.screens.payment

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * App follow-up 3: the quick category chips and "More" stay on one line. The chosen chip and More always show; the
 * other quick chips step aside from the end while the line is too wide. Widths in dp from v0.3.3 102 and 96 (4 apart,
 * in the 328 of a 360 phone).
 */
class QuickChipLineTest {
    @Test fun cardBillChosenOnA360PhoneLeavesOutGroceries() {
        // Card bill 89, Food 66, Groceries 99, More 67: 333 with the gaps, 5 too many.
        assertEquals(listOf(0, 1, 3), quickChipsOnOneLine(listOf(89, 66, 99, 67), kept = setOf(0, 3), gap = 4, maxWidth = 328))
    }

    @Test fun everyChipStaysWhenTheyFit() {
        // Food, Groceries, Travel, More (96): 318.
        assertEquals(listOf(0, 1, 2, 3), quickChipsOnOneLine(listOf(66, 99, 74, 67), kept = setOf(0, 3), gap = 4, maxWidth = 328))
    }

    @Test fun theChosenChipStaysWhereverItIs() {
        // Travel chosen (third) at a large font: Groceries steps aside, not Travel.
        assertEquals(listOf(0, 2, 3), quickChipsOnOneLine(listOf(90, 130, 110, 90), kept = setOf(2, 3), gap = 4, maxWidth = 328))
    }

    @Test fun moreThanOneChipStepsAsideWhenNeeded() {
        // A long name of the person's own, chosen: only it and More are left.
        assertEquals(listOf(0, 3), quickChipsOnOneLine(listOf(200, 66, 99, 67), kept = setOf(0, 3), gap = 4, maxWidth = 328))
    }

    @Test fun keptChipsAloneTooWideAreAllThatIsLeft() {
        // They then wrap onto a second line in the layout.
        assertEquals(listOf(0, 2), quickChipsOnOneLine(listOf(300, 50, 67), kept = setOf(0, 2), gap = 4, maxWidth = 328))
    }
}
