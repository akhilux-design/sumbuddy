package com.expenses.app.data.category

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The built-in categories a payment can have, of 0.3.3 (docs/product.md "Categories", v0.3.3 20-choose-category). The
 * five income categories of 1.0.0 come after them and are never a payment's: `CategoryIncomeTest`.
 */
class CategoryTest {
    @Test fun theNewOnesSitJustBeforeOtherAndTheQuickChipsStay() {
        assertEquals(
            listOf("FOOD", "GROCERIES", "TRAVEL", "RENT_AND_BILLS", "SHOPPING", "FUN", "MEDICAL", "CARD_BILL", "OTHER"),
            Category.spending.map { it.name },
        )
        assertEquals(listOf(Category.FOOD, Category.GROCERIES, Category.TRAVEL), Category.spending.take(3))
    }

    @Test fun onlyCardBillIsNotSpendingAndAGroupNeverHasIt() {
        assertFalse(Category.CARD_BILL.countsAsSpending)
        assertTrue(Category.spending.filter { it != Category.CARD_BILL }.all { it.countsAsSpending })
        assertEquals(Category.OTHER, Category.CARD_BILL.forGroups)
        assertEquals(Category.MEDICAL, Category.MEDICAL.forGroups)
    }
}
