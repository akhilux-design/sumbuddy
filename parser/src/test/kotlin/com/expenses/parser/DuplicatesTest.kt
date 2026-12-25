package com.expenses.parser

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicatesTest {
    private val parser = SmsParser()
    private val minute = 60_000L

    private fun read(sender: String, body: String, atMinute: Long): ReadPayment {
        val sms = SmsMessage(sender, body, 1_763_300_000_000L + atMinute * minute)
        val result = parser.parse(sms)
        check(result is ParseResult.Payment) { "not a payment: $body -> $result" }
        return ReadPayment(sms, result.payment)
    }

    private val appCopy = read("VM-GPAYIN", "Paid Rs.450.00 to Swiggy via UPI. UPI Ref 632011112222.", 0)
    private val bankCopy = read(
        "VM-HDFCBK",
        "Rs.450.00 debited from A/c XX4521 on 16-11-26 to VPA swiggy@icici (UPI Ref No 632011112222). -HDFC Bank",
        1,
    )

    @Test fun appCopyIsDroppedForTheBankOne() =
        assertEquals(listOf(bankCopy), Duplicates.keepBankCopies(listOf(appCopy, bankCopy)))

    @Test fun orderDoesNotMatter() =
        assertEquals(listOf(bankCopy), Duplicates.keepBankCopies(listOf(bankCopy, appCopy)))

    @Test fun twoBankPaymentsOfTheSameAmountAreBothKept() {
        val first = read("VM-HDFCBK", "Rs.20.00 debited from A/c XX4521 on 16-11-26 to VPA chai@ybl (UPI Ref No 632000000001). -HDFC Bank", 0)
        val second = read("VM-HDFCBK", "Rs.20.00 debited from A/c XX4521 on 16-11-26 to VPA chai@ybl (UPI Ref No 632000000002). -HDFC Bank", 3)
        assertEquals(listOf(first, second), Duplicates.keepBankCopies(listOf(first, second)))
    }

    @Test fun theSameBankReferenceTwiceIsOnePayment() {
        val first = read("VM-HDFCBK", "Rs.20.00 debited from A/c XX4521 on 16-11-26 to VPA chai@ybl (UPI Ref No 632000000001). -HDFC Bank", 0)
        val again = read("JD-HDFCBK-S", "Rs.20.00 debited from A/c XX4521 on 16-11-26 to VPA chai@ybl (UPI Ref No 632000000001). -HDFC Bank", 1)
        assertEquals(listOf(first), Duplicates.keepBankCopies(listOf(first, again)))
    }

    @Test fun differentAmountsAreNotCopies() {
        val other = read("VM-GPAYIN", "Paid Rs.451.00 to Swiggy via UPI. UPI Ref 632099998888.", 0)
        assertEquals(listOf(other, bankCopy), Duplicates.keepBankCopies(listOf(other, bankCopy)))
    }

    @Test fun farApartInTimeAreNotCopies() {
        val later = read("VM-GPAYIN", "Paid Rs.450.00 to Swiggy via UPI.", 120)
        assertEquals(listOf(bankCopy, later), Duplicates.keepBankCopies(listOf(bankCopy, later)))
    }

    @Test fun appCopyWithNoBankSmsIsKept() =
        assertEquals(listOf(appCopy), Duplicates.keepBankCopies(listOf(appCopy)))

    // ---- 1.0.0: payment notifications (spec.md b4). Made-up notifications only. ----

    private val notifications = NotificationParser()

    private fun notified(packageName: String, kind: AppKind, title: String, text: String, atMinute: Long): ReadPayment {
        val at = 1_763_300_000_000L + atMinute * minute
        val result = notifications.parse(AppNotification(kind, null, title, text, at))
        check(result is ParseResult.Payment) { "not a payment: $title -> $result" }
        return ReadPayment(Reporter.App(packageName), at, result.payment)
    }

    private val gpay = "com.google.android.apps.nbu.paisa.user"
    private val gmail = "com.google.android.gm"

    @Test fun twoTeasFromOneAppWithoutAReferenceAreBothKept() {
        val first = notified(gpay, AppKind.PAYMENT_APP, "Paid ₹20 to Chai Point", "", 0)
        val second = notified(gpay, AppKind.PAYMENT_APP, "Paid ₹20 to Chai Point", "", 3)
        assertEquals(listOf(first, second), Duplicates.keepBankCopies(listOf(first, second)))
    }

    @Test fun oneAppPrintingTheSameReferenceTwiceIsOnePayment() {
        val first = notified(gpay, AppKind.PAYMENT_APP, "Paid ₹20 to Chai Point", "UPI Ref 632011114444", 0)
        val again = notified(gpay, AppKind.PAYMENT_APP, "Paid ₹20 to Chai Point", "UPI Ref 632011114444", 3)
        assertEquals(listOf(first), Duplicates.keepBankCopies(listOf(first, again)))
    }

    @Test fun gmailThenGooglePayWithinTheWindowKeepsTheFirst() {
        val email = notified(gmail, AppKind.EMAIL, "HDFC Bank InstaAlerts", "Rs.450.00 has been debited from account **4521 to VPA swiggy@icici on 16-11-26.", 0)
        val app = notified(gpay, AppKind.PAYMENT_APP, "Paid ₹450.00 to Swiggy", "", 2)
        assertEquals(listOf(email), Duplicates.keepBankCopies(listOf(email, app)))
        assertEquals(Keep.FIRST, Duplicates.compare(email, app))
    }

    @Test fun twoAppsFarApartAreTwoPayments() {
        val email = notified(gmail, AppKind.EMAIL, "HDFC Bank InstaAlerts", "Rs.450.00 has been debited from account **4521 on 16-11-26.", 0)
        val app = notified(gpay, AppKind.PAYMENT_APP, "Paid ₹450.00 to Swiggy", "", 40)
        assertEquals(listOf(email, app), Duplicates.keepBankCopies(listOf(email, app)))
    }

    @Test fun theBankSmsWinsOverANotificationInEitherOrder() {
        val app = notified(gpay, AppKind.PAYMENT_APP, "Paid ₹450.00 to Swiggy", "", 0)
        assertEquals(listOf(bankCopy), Duplicates.keepBankCopies(listOf(app, bankCopy)))
        assertEquals(Keep.SECOND, Duplicates.compare(app, bankCopy))
        val later = notified(gpay, AppKind.PAYMENT_APP, "Paid ₹450.00 to Swiggy", "", 5)
        assertEquals(listOf(bankCopy), Duplicates.keepBankCopies(listOf(bankCopy, later)))
        assertEquals(Keep.FIRST, Duplicates.compare(bankCopy, later))
    }

    @Test fun aNotificationAndAUpiAppsSmsKeepTheFirst() {
        val app = notified(gpay, AppKind.PAYMENT_APP, "Paid ₹450.00 to Swiggy", "", 2)
        assertEquals(listOf(appCopy), Duplicates.keepBankCopies(listOf(appCopy, app)))
        val early = notified(gpay, AppKind.PAYMENT_APP, "Paid ₹450.00 to Swiggy", "", -2)
        assertEquals(listOf(early), Duplicates.keepBankCopies(listOf(early, appCopy)))
    }

    @Test fun anotherCurrencyIsAnotherPayment() {
        val dollars = read("VM-HDFCBK", "USD 20.00 spent on HDFC Bank Card XX4521 at CORNER CAFE on 16-11-26.", 0)
        val rupees = notified(gpay, AppKind.PAYMENT_APP, "Paid ₹20.00 to Corner Cafe", "", 1)
        assertEquals(listOf(dollars, rupees), Duplicates.keepBankCopies(listOf(dollars, rupees)))
        val app = notified(gpay, AppKind.PAYMENT_APP, "Paid $20.00 to Corner Cafe", "", 2)
        assertEquals(Keep.BOTH, Duplicates.compare(rupees, app))
        assertEquals(Keep.FIRST, Duplicates.compare(dollars, app))
    }

    @Test fun smsAgainstSmsGivesTheAnswersOfBefore() {
        val first = read("VM-HDFCBK", "Rs.20.00 debited from A/c XX4521 on 16-11-26 to VPA chai@ybl (UPI Ref No 632000000001). -HDFC Bank", 0)
        val second = read("VM-HDFCBK", "Rs.20.00 debited from A/c XX4521 on 16-11-26 to VPA chai@ybl (UPI Ref No 632000000002). -HDFC Bank", 3)
        assertEquals(Keep.BOTH, Duplicates.compare(first, second))
        assertEquals(Keep.FIRST, Duplicates.compare(bankCopy, appCopy))
        assertEquals(Keep.SECOND, Duplicates.compare(appCopy, bankCopy))
        val otherApp = read("VM-BHIMPY", "Paid Rs.450.00 to Swiggy via UPI.", 2)
        assertEquals(Keep.FIRST, Duplicates.compare(appCopy, otherApp))
    }

    @Test fun theReporterOfAnSmsComesFromItsSender() {
        assertEquals(Reporter.BankSms, bankCopy.reporter)
        assertEquals(Reporter.OtherSms, appCopy.reporter)
        assertEquals(Reporter.BankSms, Reporter.ofSms("JD-HDFCBK-S"))
        assertEquals(Reporter.OtherSms, Reporter.ofSms("VM-SWIGGY"))
        assertEquals("VM-HDFCBK", bankCopy.sms.sender)
        assertEquals(bankCopy.sms.receivedAtMillis, bankCopy.atMillis)
    }

    /** Only two UPI references of about that day tell two payments apart; an id of the app's or the shop's own says nothing. */
    @Test fun twoUpiReferencesAreTwoPayments() {
        val at = Instant.parse("2026-11-16T09:00:00Z").toEpochMilli()
        assertTrue(Duplicates.areTwoUpiPayments("632011112222", "632099990001", at))
        // Around midnight the two may begin with different days.
        assertTrue(Duplicates.areTwoUpiPayments("631911112222", "632011112222", at))
        for ((a, b) in listOf(
            "632011112222" to "632011112222", "632011112222" to null, null to null, "632011112222" to "778812349901",
            "632011112222" to "T2511161305123456789012", "632011112222" to "SW778812349", "778812349901" to "778812349902", "632011112222" to "610011112222",
        )) {
            assertFalse("$a, $b", Duplicates.areTwoUpiPayments(a, b, at) || Duplicates.areTwoUpiPayments(b, a, at))
        }
        val newYear = Instant.parse("2026-12-31T20:00:00Z").toEpochMilli()
        assertTrue(Duplicates.areTwoUpiPayments("636511112222", "700111112222", newYear))
    }
}
