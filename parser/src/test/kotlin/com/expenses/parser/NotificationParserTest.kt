package com.expenses.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * Runs every case of three files of src/test/resources through [NotificationParser], with the expectations of the SMS
 * samples (parser/README.md, "Test samples"), and the rules that need code:
 *
 * - alerts-known.json: the wordings other open-source projects report from phones and emails, the plain forms first
 *   ([PlainForms]).
 * - alerts-other.json and notifications.json: made-up wordings in the apps' styles, payments and what is none.
 *
 * Every name, number and reference is made up. A payment is not plain unless its case says so. Failures name cases by id
 * only, never by their text.
 */
class NotificationParserTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val parser = NotificationParser(zone)
    private val nov16 = OffsetDateTime.parse("2026-11-16T10:15:00+05:30").toInstant().toEpochMilli()

    private data class Case(val id: String, val notification: AppNotification, val expect: JsonObject)

    @Test
    fun notificationsMatchTheirExpectations() {
        val errors = mutableListOf<String>()
        val cases = loadCases(errors)
        if (errors.isNotEmpty()) fail("Malformed cases (${errors.size} problems):\n" + errors.joinToString("\n"))
        assertTrue("No cases found", cases.size >= 400)

        val failures = mutableListOf<String>()
        for (case in cases) {
            val result = runCatching { parser.parse(case.notification) }
            val problems = result.fold({ compare(case.expect, it) }, { listOf("threw ${it::class.simpleName}") })
            problems.forEach { failures += "  ${case.id}: $it" }
        }
        if (failures.isNotEmpty()) fail("${failures.size} mismatches of ${cases.size} cases\n" + failures.joinToString("\n"))
    }

    @Test
    fun aNotificationPaymentAlwaysHasItsTime() {
        val result = parse(AppKind.PAYMENT_APP, "Paid ₹40 to Chai Point", "")
        assertEquals(nov16, (result as ParseResult.Payment).payment.occurredAtMillis)
    }

    @Test
    fun aPrintedDateOfAnotherDayIsKeptAndTheSameDayGivesThePostTime() {
        val sameDay = parse(AppKind.BANK_APP, "Debit alert", "₹300 debited from a/c XX1102 on 16-11-26.", bankHint = Banks.KOTAK)
        assertEquals(nov16, (sameDay as ParseResult.Payment).payment.occurredAtMillis)
        val dayBefore = parse(AppKind.BANK_APP, "Debit alert", "₹300 debited from a/c XX1102 on 15-11-26.", bankHint = Banks.KOTAK)
        val printed = OffsetDateTime.parse("2026-11-15T00:00:00+05:30").toInstant().toEpochMilli()
        assertEquals(printed, (dayBefore as ParseResult.Payment).payment.occurredAtMillis)
    }

    @Test
    fun aPaymentAppAloneIsNeverABankAndGetsUpiWhenNothingElseIsPrinted() {
        val payment = (parse(AppKind.PAYMENT_APP, "Paid ₹60 to Rahul Menon", "Paid with PhonePe") as ParseResult.Payment).payment
        assertEquals(null, payment.bank)
        assertEquals(Channel.UPI, payment.channel)
        assertEquals(Confidence.HIGH, payment.confidence)
    }

    @Test
    fun withoutAPayeeOrABankWithDigitsTheConfidenceIsLow() {
        val payment = (parse(AppKind.PAYMENT_APP, "Payment successful", "₹75 paid.") as ParseResult.Payment).payment
        assertEquals(null, payment.counterparty)
        assertEquals(Confidence.LOW, payment.confidence)
    }

    @Test
    fun anEmailIsReadOnlyWhenABankSentIt() {
        val fromAPerson = parse(AppKind.EMAIL, "Anita Rao", "Rs.500.00 has been debited from account **4521 on 16-11-26.")
        assertEquals(ParseResult.Skipped(SkipReason.NOT_FINANCIAL), fromAPerson)
        val fromABank = parse(AppKind.EMAIL, "Axis Bank Alerts", "Rs.500.00 has been debited from account **4521 on 16-11-26.")
        assertTrue(fromABank is ParseResult.Payment)
        // What the text names says nothing: a shop's receipt and a friend's words name a bank too (W14 review, BW14-25).
        val receipt = parse(AppKind.EMAIL, "MakeMyTrip", "You have paid INR 4,500 using HDFC Bank Credit Card.")
        assertEquals(ParseResult.Skipped(SkipReason.NOT_FINANCIAL), receipt)
    }

    @Test
    fun theSameTextInAPaymentAppIsNotAnEmailAndNeedsNoBank() {
        val result = parse(AppKind.PAYMENT_APP, "Paytm", "Rs.500.00 has been debited from account **4521 on 16-11-26.")
        assertTrue(result is ParseResult.Payment)
    }

    @Test
    fun theBillerRuleOfSmsIsNotUsed() {
        // From an SMS sender that is not a bank this is a biller's receipt; in a payment app it is the payment.
        val sms = SmsParser(zone).parse(SmsMessage("VM-GPAYIN", "Payment of Rs 500 to Swiggy successful", nov16))
        assertEquals(ParseResult.Skipped(SkipReason.BILLER_RECEIPT), sms)
        val notification = parse(AppKind.PAYMENT_APP, "Google Pay", "Payment of ₹500 to Swiggy successful")
        assertEquals(Direction.DEBIT, (notification as ParseResult.Payment).payment.direction)
    }

    @Test
    fun aFooterParagraphDoesNotDecideTheSkipButTheAlertDoes() {
        val alert = "Dear Customer,\n\nRs.250.00 has been debited from account **4521 to VPA chai@ybl on 16-11-26."
        val footer = "\n\nIn case of failed transactions, the amount will be reversed. Offers and T&C on our website."
        assertTrue(parse(AppKind.EMAIL, "HDFC Bank", alert + footer) is ParseResult.Payment)
        val failedAlert = "Dear Customer,\n\nYour payment of Rs.250.00 to chai@ybl has failed.$footer"
        assertEquals(ParseResult.Skipped(SkipReason.FAILED), parse(AppKind.EMAIL, "HDFC Bank", failedAlert))
    }

    @Test
    fun paidYouIsMoneyInAndPaidIsMoneyOut() {
        val moneyIn = parse(AppKind.PAYMENT_APP, "Rahul Menon paid you ₹120.00", "")
        assertEquals(Direction.CREDIT, (moneyIn as ParseResult.Payment).payment.direction)
        val moneyOut = parse(AppKind.PAYMENT_APP, "You paid ₹120.00 to Rahul Menon", "")
        assertEquals(Direction.DEBIT, (moneyOut as ParseResult.Payment).payment.direction)
        assertEquals("Rahul Menon", moneyOut.payment.counterparty)
    }

    @Test
    fun aShopThatReceivedYourPaymentIsNotMoneyIn() {
        val result = parse(AppKind.PAYMENT_APP, "Swiggy received your payment", "Paid ₹220 to Swiggy.")
        assertEquals(Direction.DEBIT, (result as ParseResult.Payment).payment.direction)
    }

    @Test
    fun anAmountInAnotherCurrencyIsReadNotUnreadable() {
        val result = parse(AppKind.PAYMENT_APP, "Paid $4.50 to Blue Bottle Coffee", "")
        val payment = (result as ParseResult.Payment).payment
        assertEquals("USD", payment.currency)
        assertEquals(450L, payment.amountMinor)
    }

    @Test
    fun pointsMoneyInFromAPaymentAppIsSkippedButFromABankAppItIsMoney() {
        val text = "Rs 100 credited as NeuCoins to your account."
        assertEquals(ParseResult.Skipped(SkipReason.REWARD_POINTS), parse(AppKind.PAYMENT_APP, "Rewards", text))
        assertTrue(parse(AppKind.BANK_APP, "Rewards", text, bankHint = Banks.HDFC) is ParseResult.Payment)
    }

    @Test
    fun theTextIsNeverInTheNotificationsOwnDescription() {
        val notification = AppNotification(AppKind.PAYMENT_APP, null, "Rahul Menon paid you ₹200.00", "Tap to view.", nov16)
        val described = notification.toString()
        assertFalse(described.contains("Rahul"))
        assertFalse(described.contains("Tap"))
    }

    @Test
    fun aLongTextIsReadUpToItsLimit() {
        val filler = " Thank you for banking with us.".repeat(200)
        assertTrue(filler.length > NotificationParser.TEXT_LIMIT)
        val read = parse(AppKind.BANK_APP, "HDFC Bank", "Rs.450.00 debited from A/c XX4521 to VPA swiggy@icici on 16-11-26.$filler", "HDFC Bank")
        assertEquals(45_000L, (read as ParseResult.Payment).payment.amountMinor)
        val late = parse(AppKind.BANK_APP, "HDFC Bank", "$filler Rs.450.00 debited from A/c XX4521.", "HDFC Bank")
        assertEquals(ParseResult.Skipped(SkipReason.NOT_FINANCIAL), late)
        // The cut is at a space: "Rs 4,500.00" is never read as "Rs 4,5".
        val edge = "a".repeat(NotificationParser.TEXT_LIMIT - 8) + " debited Rs 4,500.00"
        assertEquals(ParseResult.Skipped(SkipReason.NOT_FINANCIAL), parse(AppKind.BANK_APP, "HDFC Bank", edge, "HDFC Bank"))
    }

    @Test
    fun longAndOddTextsReturnQuickly() {
        val inputs = listOf(
            "paid you x5000" to "Rahul paid you ".repeat(5_000),
            "payment x5000" to "payment of Rs 1 ".repeat(5_000) + "successful",
            "blank lines x20000" to "Rs 450 debited" + "\n\n".repeat(10_000),
            "received x5000" to "received ".repeat(5_000),
            "vpa names x5000" to "to VPA a@ok " + "NAME ".repeat(5_000) + "on",
            "info x5000" to "Info: " + "SHOP ".repeat(5_000),
            "won x5000" to "won cashback of ".repeat(5_000) + "Rs 25 credited",
            "digits x5000" to "9".repeat(5_000) + " USD",
        )
        val slow = mutableListOf<String>()
        for ((label, text) in inputs) {
            for (kind in AppKind.entries) {
                val notification = AppNotification(kind, null, "HDFC Bank", text, nov16)
                runCatching { parser.parse(notification) }
                val start = System.nanoTime()
                val outcome = runCatching { parser.parse(notification) }
                val ms = (System.nanoTime() - start) / 1_000_000
                if (outcome.isFailure) slow += "$label ($kind) threw ${outcome.exceptionOrNull()!!::class.simpleName}"
                else if (ms >= 1_000) slow += "$label ($kind) took $ms ms"
            }
        }
        assertTrue("Slow or failing inputs: $slow", slow.isEmpty())
    }

    private fun parse(kind: AppKind, title: String, text: String, bankHint: String? = null): ParseResult =
        parser.parse(AppNotification(kind, bankHint, title, text, nov16))

    // ---- loading and comparison (the format of the SMS samples, with the notification's own fields) ----

    private fun loadCases(errors: MutableList<String>): List<Case> {
        val seen = HashSet<String>()
        return listOf("notifications.json", "alerts-known.json", "alerts-other.json").flatMap { loadFile(it, seen, errors) }
    }

    private fun loadFile(file: String, seen: MutableSet<String>, errors: MutableList<String>): List<Case> {
        val url = javaClass.classLoader.getResource(file) ?: error("$file is not on the test classpath")
        val root = Json.parseToJsonElement(File(url.toURI()).readText()) as? JsonArray ?: error("top level must be an array")
        return root.mapIndexedNotNull { index, element ->
            val obj = element as? JsonObject ?: run { errors += "[$index] must be an object"; return@mapIndexedNotNull null }
            val unknown = obj.keys - CASE_KEYS
            if (unknown.isNotEmpty()) errors += "[$index] unknown keys $unknown"
            val id = obj.string("id") ?: run { errors += "[$index] missing id"; return@mapIndexedNotNull null }
            if (!seen.add(id)) errors += "$id: duplicate id"
            val kind = obj.string("kind")?.let { name -> AppKind.entries.firstOrNull { it.name == name } }
                ?: run { errors += "$id: kind must be one of ${AppKind.entries}"; return@mapIndexedNotNull null }
            val postedAt = obj.string("postedAt")?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }
                ?: run { errors += "$id: postedAt must be an ISO date-time with offset"; return@mapIndexedNotNull null }
            val title = obj.string("title") ?: run { errors += "$id: missing title"; return@mapIndexedNotNull null }
            val text = obj.string("text") ?: run { errors += "$id: missing text"; return@mapIndexedNotNull null }
            val expect = obj["expect"] as? JsonObject ?: run { errors += "$id: missing expect"; return@mapIndexedNotNull null }
            val allowed = when (expect.string("type")) {
                "payment" -> PAYMENT_KEYS
                "skipped" -> setOf("reason")
                "unreadable" -> emptySet()
                else -> { errors += "$id: unknown expect.type"; emptySet() }
            }
            val unknownExpect = expect.keys - allowed - "type"
            if (unknownExpect.isNotEmpty()) errors += "$id: unknown expect keys $unknownExpect"
            val knownAs = obj.string("app")?.let { name -> setOf(KnownApp.valueOf(name)) }.orEmpty()
            Case(id, AppNotification(kind, obj.string("bankHint"), title, text, postedAt.toInstant().toEpochMilli(), knownAs), expect)
        }
    }

    private fun compare(expect: JsonObject, result: ParseResult): List<String> {
        val type = expect.string("type")
        val actualType = when (result) {
            is ParseResult.Payment -> "payment"
            is ParseResult.CardBill -> "cardBill"
            is ParseResult.Skipped -> "skipped"
            is ParseResult.Unreadable -> "unreadable"
        }
        if (type != actualType) return listOf("type: expected $type, actual ${describe(result)}")
        val actual: Map<String, Any?> = when (result) {
            is ParseResult.Payment -> paymentFields(result.payment)
            is ParseResult.Skipped -> mapOf("reason" to result.reason.name)
            else -> emptyMap()
        }
        val wrong = expect.filterKeys { it != "type" }.mapNotNull { (key, expected) ->
            val value = actual[key]
            if (matches(key, expected, value)) null else "$key: expected $expected, actual ${value ?: "null"}"
        }
        return if (actual["plain"] == true && "plain" !in expect) wrong + "plain: expected false" else wrong
    }

    private fun matches(key: String, expected: JsonElement, actual: Any?): Boolean {
        if (expected is JsonNull) return actual == null
        if (actual == null) return false
        val primitive = expected as? JsonPrimitive ?: return false
        return when (key) {
            "counterparty", "bank" -> loose(primitive.content) == loose(actual.toString())
            "occurredAt" -> runCatching { OffsetDateTime.parse(primitive.content).toInstant().toEpochMilli() }.getOrNull() == actual
            "amountMinor", "balanceMinor" -> primitive.longOrNull == actual
            else -> primitive.content == actual.toString()
        }
    }

    private fun paymentFields(p: ParsedPayment): Map<String, Any?> = mapOf(
        "direction" to p.direction.name,
        "amountMinor" to p.amountMinor,
        "currency" to p.currency,
        "counterparty" to p.counterparty,
        "vpa" to p.vpa,
        "bank" to p.bank,
        "instrumentType" to p.instrumentType.name,
        "instrumentLast4" to p.instrumentLast4,
        "channel" to p.channel.name,
        "referenceId" to p.referenceId,
        "balanceMinor" to p.balanceMinor,
        "occurredAt" to p.occurredAtMillis,
        "confidence" to p.confidence.name,
        "paysCardLast4" to p.paysCardLast4,
        "paysCardBill" to p.paysCardBill,
        "moneyIn" to p.moneyIn?.name,
        "plain" to p.plain,
    )

    private fun describe(result: ParseResult): String = when (result) {
        is ParseResult.Payment -> "payment(${result.payment.direction} ${result.payment.amountMinor} ${result.payment.currency})"
        is ParseResult.CardBill -> "cardBill"
        is ParseResult.Skipped -> "skipped(${result.reason})"
        is ParseResult.Unreadable -> "unreadable(${result.hint})"
    }

    private fun loose(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private companion object {
        val CASE_KEYS = setOf("id", "kind", "bankHint", "app", "title", "text", "postedAt", "expect")
        val PAYMENT_KEYS = setOf(
            "direction", "amountMinor", "currency", "counterparty", "vpa", "bank", "instrumentType",
            "instrumentLast4", "channel", "referenceId", "balanceMinor", "occurredAt", "confidence", "paysCardLast4", "paysCardBill",
            "moneyIn", "plain",
        )
    }
}
