package com.expenses.app.photo

import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The amount rules with one word changed at a time: a bill paid in two ways, a tag with something beside its price, and a slip with
 * one amount and a small number above it. The words are the ones such bills print, and some that no reader knows.
 */
class BillWordSweepTest {
    private val today = LocalDate.of(2026, 11, 16)

    private suspend fun amountOf(rows: List<String>, layout: SampleLayout): Long? =
        ReceiptRules.read(layout.lay(SampleBill("swept", null, rows.joinToString("\n"))), today, formCurrency = "INR").amountMinor

    private fun minor(amount: String): Long = BigDecimal(amount.replace(",", "")).movePointRight(2).longValueExact()

    private suspend fun failures(bills: List<Pair<String, List<String>>>, isFailure: (Long, Long?) -> Boolean): List<String> =
        LAYOUTS.flatMap { layout ->
            bills.mapNotNull { (right, rows) ->
                val read = amountOf(rows, layout)
                if (isFailure(minor(right), read)) "$layout ${rows.joinToString(" / ")}: $read, right is $right" else null
            }
        }

    private fun assertNone(failures: List<String>) =
        assertTrue("${failures.size} failures:\n" + failures.take(30).joinToString("\n"), failures.isEmpty())

    /** Two payments that come to the total, for each word of the total and each pair of ways to pay. */
    private fun paidTwice(first: List<String>, second: List<String>): List<Pair<String, List<String>>> =
        TOTALS.flatMap { total ->
            first.flatMap { one ->
                (second - one).flatMap { two ->
                    val paid = listOf("$total | 640.00", "$one | 500.00", "$two | 140.00")
                    listOf(listOf("ANNA FOODS") + paid, listOf("ANNA FOODS", "Meals | 400.00", "Juice | 240.00") + paid)
                }
            }
        }.map { "640.00" to it }

    @Test fun aBillPaidInTwoWaysNeverFillsOnePayment() = runTest {
        assertNone(failures(paidTwice(WAYS + UNREAD_WAYS, WAYS + UNREAD_WAYS)) { right, read -> read != null && read != right })
    }

    @Test fun aBillPaidInTwoWaysThatAreReadFillsItsTotal() = runTest {
        assertNone(failures(paidTwice(WAYS, WAYS)) { right, read -> read != right })
    }

    @Test fun whatATagCallsItsPriceIsThePrice() = runTest {
        val tags = PRICES.flatMap { price -> BESIDE_A_PRICE.flatMap { listOf(listOf("STEEL BOTTLE", "$price ₹1,499", it), listOf("$price: Rs. 1,499", it)) } }
        assertNone(failures(tags.map { "1,499" to it }) { right, read -> read != right })
    }

    /** But for a number that is the amount with one digit more or less, "Lane 3" beside "Fare 35": there it asks. */
    @Test fun aSlipWithOneAmountFillsItBesideASmallNumber() = runTest {
        val slips = SMALL_NUMBERS.flatMap { small ->
            listOf("Fare 354", "Amount 60", "Amount | 1000", "Fare | 68", "Amount Rs. 1499.00").flatMap { amount ->
                listOf(listOf("CITY SERVICES", small, amount), listOf("CITY SERVICES", amount, small))
                    .map { amount.substringAfterLast(' ') to it }
            }
        }
        assertNone(failures(slips) { right, read -> read != right })
    }

    private companion object {
        val LAYOUTS = listOf(SampleLayout.COLUMNS, SampleLayout.ONE_LINE)

        val TOTALS = listOf("Total", "Grand Total", "Net Amount", "Bill Amount", "Invoice Total", "Amount Payable")

        /** Ways to pay that are read. */
        val WAYS = listOf("Cash", "UPI", "Card", "Sodexo", "Cheque", "Bajaj Finserv", "NEFT 12/12/2026", "PLUXEE", "HDFC Card", "Google Pay", "Credit Card")

        /** Ways to pay misread, or that no list of words has. */
        val UNREAD_WAYS = listOf("Casb", "VPI", "Quikpay", "Cord", "Slicey", "Staff benefit")

        val PRICES = listOf("Price", "Special Price", "Our Price", "Selling Price", "Offer Price", "Sale Price", "Best Price")

        val BESIDE_A_PRICE = listOf(
            "EMI from ₹125/month", "2 Year Extended Warranty Rs. 49", "Lock Rs. 15", "Size M", "Unit price ₹18.00/100g", "MRP ₹1,999",
            "Inclusive of all taxes", "You save ₹200", "Color Blue", "Batch No 1234", "Code 445566", "Free delivery above ₹500",
            "Exchange offer", "Installation ₹99", "No cost EMI available", "Qty 1",
        )

        val SMALL_NUMBERS = listOf(
            "Seat 14", "Slot 12", "Stage 4", "Lane 3", "Level 2", "Coach 1145", "Route 335", "Token 455", "Counter 2", "Shift 1", "Nozzle 2",
        )
    }
}
