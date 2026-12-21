package com.expenses.app.ui.format

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What kind of payee a name or UPI ID is (1.0.0, build/keep/v1.0.0/spec-E.md R4): the shop words Payee wording has
 * always used, and the company words lending adds so a firm is never taken for a friend.
 */
class PayeeKindsTest {
    @Test fun aShopIsKnownByItsMerchantOrItsWords() {
        assertTrue(PayeeKinds.nameIsShop("SWIGGY"))
        assertTrue(PayeeKinds.nameIsShop("Sharma General Store"))
        assertTrue(PayeeKinds.nameIsShop("CAFÉ DE FLORE"))
        assertFalse(PayeeKinds.nameIsShop("Ramesh Kumar"))
        // A company word is not a shop word: Payee wording keeps "to Cashfree Payments".
        assertFalse(PayeeKinds.nameIsShop("Cashfree Payments"))
    }

    @Test fun lendingAlsoSetsAsideCompanies() {
        for (name in listOf("CASHFREE PAYMENTS", "Orbit Logistics", "Acme Technologies", "Zeta Capital", "HDFC BANK")) {
            assertTrue(name, PayeeKinds.nameIsShopOrCompany(name))
        }
        assertTrue(PayeeKinds.nameIsShopOrCompany("Sharma General Store"))
        assertFalse(PayeeKinds.nameIsShopOrCompany("Sneha Rao"))
        assertFalse(PayeeKinds.nameIsShopOrCompany("Paytm Sharma"))
    }

    @Test fun aShopsUpiIdAndLongDigits() {
        assertTrue(PayeeKinds.upiIdIsShop("paytmqr281005050101@paytm"))
        assertTrue(PayeeKinds.upiIdIsShop("merchant@okbizaxis"))
        assertFalse(PayeeKinds.upiIdIsShop("sneha.rao@okaxis"))
        assertTrue(PayeeKinds.hasLongDigits("9876543210@ybl"))
        assertFalse(PayeeKinds.hasLongDigits("rahul12@okhdfc"))
    }
}
