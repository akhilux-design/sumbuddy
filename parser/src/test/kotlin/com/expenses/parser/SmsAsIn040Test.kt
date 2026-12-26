package com.expenses.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.OffsetDateTime

/**
 * No change of the reader may lose an SMS that 0.4.0 read. src/test/resources/sms-0.4.0.json holds 561 made-up messages in the
 * styles of the banks, cards, wallets and billers of India, each with what the reader of 0.4.0 gave for it ("in040", every
 * field it read), found by running that version's own classes. Today's reader must give the same, field by field.
 *
 * A message that reads otherwise is named in [ALLOWED] with the reason and today's reading. To allow one more, add it there;
 * never change "in040". Failures name messages by id, never by their text.
 */
class SmsAsIn040Test {
    private val parser = SmsParser()

    private class Sms(val id: String, val message: SmsMessage, val in040: Map<String, String>)

    private val messages: List<Sms> = run {
        val url = javaClass.classLoader.getResource("sms-0.4.0.json") ?: error("sms-0.4.0.json is not on the test classpath")
        (Json.parseToJsonElement(File(url.toURI()).readText()) as JsonArray).jsonArray.map { it.jsonObject }.map { sms ->
            val at = OffsetDateTime.parse(sms.text("receivedAt")).toInstant().toEpochMilli()
            Sms(
                sms.text("id"), SmsMessage(sms.text("sender"), sms.text("body"), at),
                (sms.getValue("in040") as JsonObject).mapValues { it.value.jsonPrimitive.content },
            )
        }
    }

    private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content

    /** Today's reading with the fields 0.4.0 had, the ones that are not null. */
    private fun fields(result: ParseResult): Map<String, String> = when (result) {
        is ParseResult.Payment -> with(result.payment) {
            mapOf(
                "type" to "Payment", "direction" to direction, "amountMinor" to amountMinor, "currency" to currency, "counterparty" to counterparty,
                "vpa" to vpa, "bank" to bank, "instrumentType" to instrumentType, "instrumentLast4" to instrumentLast4, "channel" to channel,
                "referenceId" to referenceId, "balanceMinor" to balanceMinor, "occurredAtMillis" to occurredAtMillis, "confidence" to confidence,
                "paysCardLast4" to paysCardLast4,
            )
        }
        is ParseResult.CardBill -> with(result.bill) {
            mapOf(
                "type" to "CardBill", "bank" to bank, "cardLast4" to cardLast4, "totalDueMinor" to totalDueMinor, "minimumDueMinor" to minimumDueMinor,
                "dueDateMillis" to dueDateMillis,
            )
        }
        is ParseResult.Skipped -> mapOf("type" to "Skipped", "reason" to result.reason)
        is ParseResult.Unreadable -> mapOf("type" to "Unreadable", "hint" to result.hint)
    }.filterValues { it != null }.mapValues { it.value.toString() }

    @Test
    fun everyMessageReadsAsIn040ButForTheNamedOnes() {
        assertTrue("messages: ${messages.size}", messages.size >= 400)
        assertEquals("ids", messages.size, messages.map { it.id }.toSet().size)
        val wrong = messages.mapNotNull { sms ->
            val now = fields(parser.parse(sms.message))
            val changed = (now.keys + sms.in040.keys).filter { now[it] != sms.in040[it] }.associateWith { now[it] }
            val allowed = ALLOWED[sms.id]?.now
            when {
                changed.isEmpty() -> "${sms.id}: reads as in 0.4.0, so it needs no entry".takeIf { allowed != null }
                allowed == null -> "${sms.id}: 0.4.0 gave ${changed.keys.associateWith { sms.in040[it] }}, now $changed"
                allowed != changed.filterValues { it != null } -> "${sms.id}: $allowed was allowed, now $changed"
                "type" !in changed && changed.values.any { it == null } -> "${sms.id}: lost ${changed.filterValues { it == null }.keys}"
                else -> null
            }
        }
        assertTrue("${wrong.size} of ${messages.size}:\n" + wrong.joinToString("\n"), wrong.isEmpty())
        assertTrue("Named but not in the file", messages.map { it.id }.containsAll(ALLOWED.keys))
    }

    /** What 0.4.0 lost is no worse either: a payment it read is skipped today only when it was never one. */
    @Test
    fun aPaymentOf040IsSkippedTodayOnlyWhenItWasAnOffer() {
        val lost = messages.filter { it.in040["type"] == "Payment" && parser.parse(it.message) !is ParseResult.Payment }.map { it.id }
        assertEquals(ALLOWED.filterValues { it.why == Why.OFFER_READ_AS_A_PAYMENT || it.why == Why.CODE_READ_AS_A_PAYMENT }.keys, lost.toSet())
    }

    /** Why a message may read otherwise than in 0.4.0. */
    private enum class Why {
        /** An advert or an offer that 0.4.0 listed as a payment: the money never moved, or had its own SMS. */
        OFFER_READ_AS_A_PAYMENT,

        /** A one-time code that 0.4.0 listed as a payment: it did not know "One Time PIN". */
        CODE_READ_AS_A_PAYMENT,

        /** The same payment with its own amount, where 0.4.0 read one of an offer or of a shop's name. */
        RIGHT_AMOUNT,

        /** SBI's "debited by 48.0" is a payment, whatever is offered or due after it. */
        PAYMENT_BEFORE_AN_OFFER,

        /** Skipped then and now, under a truer reason. */
        SKIPPED_FOR_ANOTHER_REASON,

        /** Income needs to know who paid: HDFC's "NEFT Cr-" names the payer. */
        PAYER_NAMED,

        /** Other currencies: a card payment abroad in words 0.4.0 did not know. */
        ANOTHER_CURRENCY,

        /** SBI Card's autopay SMS, which 0.4.0 took for a mandate being set up. */
        PAID_UNDER_A_MANDATE,
    }

    private class Allowed(val why: Why, vararg fields: Pair<String, String>) {
        /** Today's value of each field that changed. */
        val now: Map<String, String> = fields.toMap()
    }

    private companion object {
        val OFFER = Allowed(Why.OFFER_READ_AS_A_PAYMENT, "type" to "Skipped", "reason" to "PROMOTION")
        val OFFER_THEN_TOO = Allowed(Why.SKIPPED_FOR_ANOTHER_REASON, "reason" to "PROMOTION")

        val ALLOWED: Map<String, Allowed> = mapOf(
            // "Convert your Rs.12,000 spent at CROMA ... into EMIs": the purchase had its own SMS.
            "hdfc-emi-offer-1" to OFFER, "hdfc-emi-offer-2" to OFFER, "hdfc-emi-offer-3" to OFFER, "hdfc-emi-offer-4" to OFFER,
            "hdfc-emi-offer-5" to OFFER, "hdfc-emi-offer-6" to OFFER, "icici-emi-offer-2" to OFFER, "icici-emi-offer-3" to OFFER,
            "axis-emi-offer" to OFFER,
            // "Rs. 500 off on Rs. 2,500 spent", "5% cashback on every Rs.150 spent": nothing was spent.
            "hdfc-promo-2" to OFFER, "hdfc-promo-3" to OFFER, "icici-promo-2" to OFFER, "rate-3" to OFFER, "rate-4" to OFFER,
            "hdfc-emi-offer-7" to OFFER_THEN_TOO, "icici-emi-offer-4" to OFFER_THEN_TOO, "idfc-emi-offer" to OFFER_THEN_TOO,
            "sbicard-emi" to OFFER_THEN_TOO,
            "icici-otp-2" to Allowed(Why.SKIPPED_FOR_ANOTHER_REASON, "reason" to "OTP"),
            "spk-1" to Allowed(Why.SKIPPED_FOR_ANOTHER_REASON, "reason" to "OTP"),
            "code-1" to Allowed(Why.CODE_READ_AS_A_PAYMENT, "type" to "Skipped", "reason" to "OTP"),
            // "Debited by 320.0 ... trf from USD 5 STORE", "Earn 1 reward point per Rs 100 spent" beside "debited by 48.0" or "USD 45.00".
            "bare-shop-5" to Allowed(Why.RIGHT_AMOUNT, "amountMinor" to "32000", "currency" to "INR"),
            "bare-offer-1" to Allowed(Why.RIGHT_AMOUNT, "amountMinor" to "4800"),
            "bare-offer-3" to Allowed(Why.RIGHT_AMOUNT, "amountMinor" to "4800", "currency" to "INR"),
            // The same without decimals or with "for" and "with", as other banks print it: "debited for 850.00 ... for every Rs 100 spent".
            "bare-whole-by" to Allowed(Why.RIGHT_AMOUNT, "amountMinor" to "85000"),
            "bare-for" to Allowed(Why.RIGHT_AMOUNT, "amountMinor" to "85000"),
            "bare-with" to Allowed(Why.RIGHT_AMOUNT, "amountMinor" to "85000"),
            "bare-whole-credit" to Allowed(Why.RIGHT_AMOUNT, "amountMinor" to "6116300"),
            "bare-whole-sign-later" to Allowed(Why.RIGHT_AMOUNT, "amountMinor" to "85000"),
            "fx-rate-1" to Allowed(Why.RIGHT_AMOUNT, "amountMinor" to "4500", "currency" to "USD"),
            "fx-rate-2" to Allowed(Why.RIGHT_AMOUNT, "amountMinor" to "1200", "currency" to "USD"),
            // "Get a voucher worth Rs 500" after "USD 45.00 spent".
            "worth-voucher" to Allowed(Why.RIGHT_AMOUNT, "amountMinor" to "4500", "currency" to "USD"),
            "worth-points" to Allowed(Why.RIGHT_AMOUNT, "amountMinor" to "4500", "currency" to "USD"),
            "worth-gift-card" to Allowed(Why.RIGHT_AMOUNT, "amountMinor" to "4500", "currency" to "USD"),
            "bare-emi-next" to Allowed(
                Why.PAYMENT_BEFORE_AN_OFFER, "type" to "Payment", "direction" to "DEBIT", "amountMinor" to "85000", "currency" to "INR",
                "instrumentType" to "BANK_ACCOUNT", "instrumentLast4" to "7922", "channel" to "UNKNOWN", "occurredAtMillis" to "1796581800000",
                "confidence" to "HIGH",
            ),
            "bare-offer-2" to Allowed(
                Why.PAYMENT_BEFORE_AN_OFFER, "type" to "Payment", "direction" to "DEBIT", "amountMinor" to "4800", "currency" to "INR",
                "counterparty" to "Swiggy", "bank" to "State Bank of India", "instrumentType" to "BANK_ACCOUNT", "instrumentLast4" to "4521",
                "channel" to "UPI", "referenceId" to "632112345678", "occurredAtMillis" to "1794767400000", "confidence" to "HIGH",
            ),
            "hdfc-neft-credit-1" to Allowed(Why.PAYER_NAMED, "counterparty" to "Acme Technologies Pvt Ltd"),
            "hdfc-neft-credit-2" to Allowed(Why.PAYER_NAMED, "counterparty" to "Harbor Labs"),
            "fx-4" to Allowed(
                Why.ANOTHER_CURRENCY, "type" to "Payment", "direction" to "DEBIT", "amountMinor" to "4500", "currency" to "EUR",
                "counterparty" to "Spotify Ab", "bank" to "Axis Bank", "instrumentType" to "CREDIT_CARD", "instrumentLast4" to "5566",
                "channel" to "CARD", "occurredAtMillis" to "1794767400000", "confidence" to "HIGH",
            ),
            "fx-6" to Allowed(
                Why.ANOTHER_CURRENCY, "type" to "Payment", "direction" to "DEBIT", "amountMinor" to "999", "currency" to "USD",
                "counterparty" to "Apple.com", "bank" to "Kotak Mahindra Bank", "instrumentType" to "CREDIT_CARD", "instrumentLast4" to "4433",
                "channel" to "CARD", "occurredAtMillis" to "1794767400000", "confidence" to "HIGH",
            ),
            "sbicard-emandate" to Allowed(
                Why.PAID_UNDER_A_MANDATE, "type" to "Payment", "direction" to "DEBIT", "amountMinor" to "64900", "currency" to "INR",
                "counterparty" to "Netflix", "bank" to "SBI Card", "instrumentType" to "CREDIT_CARD", "instrumentLast4" to "7788",
                "channel" to "AUTOPAY", "confidence" to "HIGH",
            ),
            "sbicard-emandate-2" to Allowed(
                Why.PAID_UNDER_A_MANDATE, "type" to "Payment", "direction" to "DEBIT", "amountMinor" to "64900", "currency" to "INR",
                "counterparty" to "Netflix", "bank" to "SBI Card", "instrumentType" to "CREDIT_CARD", "instrumentLast4" to "7788",
                "channel" to "AUTOPAY", "confidence" to "HIGH",
            ),
            "mandate-refund-house" to mandate("Refund House"), "mandate-gel-street" to mandate("21 Gel St"),
            "mandate-credited-first" to mandate("Deposited Goods Co"),
        )

        fun mandate(shop: String) = Allowed(
            Why.PAID_UNDER_A_MANDATE, "type" to "Payment", "direction" to "DEBIT", "amountMinor" to "13099", "currency" to "INR",
            "counterparty" to shop, "bank" to "SBI Card", "instrumentType" to "CREDIT_CARD", "instrumentLast4" to "1727",
            "channel" to "AUTOPAY", "occurredAtMillis" to "1794767400000", "confidence" to "HIGH",
        )
    }
}
