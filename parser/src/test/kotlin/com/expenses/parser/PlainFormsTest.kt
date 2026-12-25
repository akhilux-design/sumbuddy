package com.expenses.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which alerts are plain ([ParsedPayment.plain]), so may settle, be split or count as income by themselves: only a known
 * form of its own app, word for word. Every name, number and text is made up; the forms are the apps' own.
 */
class PlainFormsTest {
    private val parser = NotificationParser()
    private val at = 1_794_837_600_000L

    private class Alert(val app: KnownApp, val title: String, val text: String)

    private val forms = listOf(
        Alert(KnownApp.GOOGLE_PAY, "Rahul Menon paid you ₹200.00", "Tap to view."),
        Alert(KnownApp.GOOGLE_PAY, "RAHUL MENON paid you ₹1,000.00", "Payment from PhonePe"),
        Alert(KnownApp.GOOGLE_PAY, "Rahul Menon paid you ₹60.00", "Sent using Paytm UPI"),
        Alert(KnownApp.GOOGLE_PAY, "Payment successful", "Payment for Autopay of ₹149.00 to NETFLIX was successful. Tap to view."),
        Alert(KnownApp.PHONEPE, "Money received", "RAHUL  MENON has sent ₹300 to your bank account HDFC Bank-4521"),
        Alert(
            KnownApp.BHIM,
            "Bharat Interface for Money",
            "Received INR 300 in your HDFC Bank account(XX4521) from RAHUL MENON (rahul@okaxis). For further details, please " +
                "check the transaction history on your BHIM app.",
        ),
    )

    private fun parse(app: Set<KnownApp>, title: String, text: String, kind: AppKind = AppKind.PAYMENT_APP): ParseResult =
        parser.parse(AppNotification(kind, null, title, text, at, app))

    private fun isPlain(app: Set<KnownApp>, title: String, text: String): Boolean =
        (parse(app, title, text) as? ParseResult.Payment)?.payment?.plain == true

    @Test
    fun aKnownFormOfItsOwnAppIsPlain() {
        for ((index, form) in forms.withIndex()) {
            assertTrue("form $index", isPlain(setOf(form.app), form.title, form.text))
            assertTrue("form $index, a debug build's test app", isPlain(KnownApp.entries.toSet(), form.title, form.text))
        }
    }

    @Test
    fun theSameWordsFromAnotherAppAreNot() {
        for ((index, form) in forms.withIndex()) {
            assertFalse("form $index, an app nobody knows", isPlain(emptySet(), form.title, form.text))
            for (other in KnownApp.entries - form.app) assertFalse("form $index as $other", isPlain(setOf(other), form.title, form.text))
        }
    }

    /** One word more in the title, the text or a line of its own, and it is no form any more, whatever the word. */
    @Test
    fun anythingMoreMakesItNotPlain() {
        val more = listOf("failed", "Pending", "for Dinner", "₹20 cashback", "Not you?", "Get ₹50 back", "and 2 others", "yet", "?", "…", "Rs 5", "Hi")
        for ((index, form) in forms.withIndex()) {
            for (word in more) {
                assertFalse("form $index, title and $word", isPlain(setOf(form.app), "${form.title} $word", form.text))
                assertFalse("form $index, text and $word", isPlain(setOf(form.app), form.title, "${form.text} $word"))
                assertFalse("form $index, line $word", isPlain(setOf(form.app), form.title, "${form.text}\n$word"))
                assertFalse("form $index, line above $word", isPlain(setOf(form.app), form.title, "$word\n${form.text}"))
            }
            if ("Tap to view." != form.text) assertFalse("form $index, twice", isPlain(setOf(form.app), form.title, "${form.text}\n${form.text}"))
            assertFalse("form $index, no text", isPlain(setOf(form.app), form.title, ""))
            assertFalse("form $index, no title", isPlain(setOf(form.app), "", form.text))
        }
    }

    /** No source shows a second line under any form, and a note may say that the payment failed: then the alert asks. */
    @Test
    fun aLineOfItsOwnMakesItAsk() {
        val lines = listOf(
            "Tap to view", "UPI Ref 632012345678", "From your HDFC Bank account 4521", "Note: food order", "Message: happy birthday",
            "Note: Payment failed. Money was returned to Rahul", "Note: This payment is pending. It may take up to 3 days to reach your bank account",
            "Message: The payment was reversed by the bank", "Note: This credit is pending with your bank and may be returned",
        )
        for ((index, form) in forms.withIndex()) {
            for (line in lines) assertFalse("form $index, $line", isPlain(setOf(form.app), form.title, "${form.text}\n$line"))
        }
        // A note about something else: the payment is still listed.
        val read = (parse(setOf(KnownApp.GOOGLE_PAY), forms[0].title, "Tap to view.\nNote: food order") as ParseResult.Payment).payment
        assertEquals(20_000L, read.amountMinor)
        assertEquals("Rahul Menon", read.counterparty)
    }

    /** UPI Lite is the person's own money: an autopay that tops it up is no payment, plain or not. */
    @Test
    fun anAutopayToUpiLiteIsNoPayment() {
        for (name in listOf("UPI Lite", "UPI LITE", "your UPI Lite", "UPI Lite account")) {
            val read = parse(setOf(KnownApp.GOOGLE_PAY), "Payment successful", "Payment for Autopay of ₹1,000.00 to $name was successful. Tap to view.")
            assertEquals(name, ParseResult.Skipped(SkipReason.SELF_TRANSFER), read)
        }
    }

    /** The payer chooses the name an app shows: one that is a sentence or holds money makes the alert ask. */
    @Test
    fun aNameThatIsNoNameIsNotPlain() {
        val names = listOf(
            "Rs 500 Rahul", "₹500 Rahul", "INR Rahul", "Has Rahul", "Nobody", "When Rahul", "Rahul has not", "Rahul Menon has", "You", "Reminder: Rahul",
            "Rahul paid you ₹900.00 and Anita", "Ask rahul if he", "Request from Rahul", "Google Pay • Rahul", "A".repeat(80), "",
            // A sentence in capitals names someone in the end, and says that nothing was paid, or by someone else.
            "Rahul Hasn't", "Rahul Hasn’t", "RAHUL HASN'T", "Rahul Hasnt", "Rahul Didn't", "Remind Rahul", "Suppose Meera", "Everyone Except Meera",
            "Unless Meera", "Pretend Rahul", "Imagine Rahul", "Ask Rahul", "Tell Rahul", "Anyone But Rahul", "Rahul Almost", "Rahul Nearly", "Rahul Says He",
            "Rahul Must", "Rahul Could", "Rahul Should", "Rahul Wants To", "Rahul Owes", "Rahul Refused, Meera", "Rahul's Friend", "Wait Till Rahul", "Hi, Rahul",
            "Rahul Only", "Rahul And Meera", "Meera Or Rahul", "Payment From Rahul",
        )
        for (name in names) {
            assertFalse("Google Pay: $name", isPlain(setOf(KnownApp.GOOGLE_PAY), "$name paid you ₹200.00", "Tap to view."))
            assertFalse("PhonePe: $name", isPlain(setOf(KnownApp.PHONEPE), "Money received", "$name has sent ₹300 to your bank account HDFC Bank-4521"))
        }
        for (name in listOf("Rahul Menon", "RAHUL MENON 2", "Dr. S. D'Souza", "M/S CHAI & CO", "राहुल मेनन", "7 Eleven Store", "RAHUL A", "K VENKATESH", "Shaun O'Brien", "MD IRFAN", "Sai Ram")) {
            assertTrue(name, isPlain(setOf(KnownApp.GOOGLE_PAY), "$name paid you ₹200.00", "Tap to view."))
        }
    }

    /** Close to a known form, but nobody has reported it: it is listed and asks. */
    @Test
    fun aWordingWithoutASourceIsNotPlain() {
        val title = "Rahul Menon paid you ₹200.00"
        val seconds = listOf(
            "Sent using PhonePe UPI", "Sent using Google Pay UPI", "Sent using Paytm", "Payment from Paytm", "Payment from PhonePe UPI",
            "Payment from CRED", "",
        )
        for (second in seconds) assertFalse(second, isPlain(setOf(KnownApp.GOOGLE_PAY), title, second))
        assertFalse(isPlain(setOf(KnownApp.GOOGLE_PAY), "Payment successful", "Payment for Autopay of ₹149.00 to NETFLIX was successful."))
        assertFalse(isPlain(setOf(KnownApp.PHONEPE), "Money received", "RAHUL MENON has sent ₹300 to your bank account HDFC Bank - 4521"))
        assertFalse(isPlain(setOf(KnownApp.BHIM), forms[5].title, forms[5].text.replace("INR 300", "₹300")))
    }

    @Test
    fun theAmountIsReadToThePaiseAndNothingElsePasses() {
        fun amount(printed: String) = (parse(setOf(KnownApp.GOOGLE_PAY), "Rahul Menon paid you $printed", "Tap to view.") as? ParseResult.Payment)?.payment
        assertEquals(10_000_050L, amount("₹1,00,000.50")?.takeIf { it.plain }?.amountMinor)
        assertEquals(20_000L, amount("₹200")?.takeIf { it.plain }?.amountMinor)
        for (printed in listOf("₹0.00", "$200.00", "₹200 or more", "₹200.00 cashback")) assertFalse(printed, amount(printed)?.plain == true)
    }

    @Test
    fun theFormGivesTheReading() {
        val phonePe = (parse(setOf(KnownApp.PHONEPE), forms[4].title, forms[4].text) as ParseResult.Payment).payment
        assertEquals(Direction.CREDIT, phonePe.direction)
        assertEquals("Rahul Menon", phonePe.counterparty)
        assertEquals("HDFC Bank", phonePe.bank)
        assertEquals("4521", phonePe.instrumentLast4)
        assertEquals(Channel.UPI, phonePe.channel)
        assertNull(phonePe.moneyIn)
        assertEquals(at, phonePe.occurredAtMillis)
        val bhim = (parse(setOf(KnownApp.BHIM), forms[5].title, forms[5].text) as ParseResult.Payment).payment
        assertEquals("rahul@okaxis", bhim.vpa)
        // An autopay is no Pay by UPI the person started.
        val autopay = (parse(setOf(KnownApp.GOOGLE_PAY), forms[3].title, forms[3].text) as ParseResult.Payment).payment
        assertEquals(Direction.DEBIT, autopay.direction)
        assertEquals(Channel.AUTOPAY, autopay.channel)
    }

    @Test
    fun everySmsThatIsReadIsPlainAndNoEmailIs() {
        val body = "Rs.500.00 debited from A/c XX4521 on 16-11-26 to VPA rahul@okaxis (UPI Ref No 632012345678). -HDFC Bank"
        assertTrue((SmsParser().parse(SmsMessage("VM-HDFCBK", body, at)) as ParseResult.Payment).payment.plain)
        val email = parse(emptySet(), "HDFC Bank InstaAlerts", body, AppKind.EMAIL) as ParseResult.Payment
        assertFalse(email.payment.plain)
    }
}
