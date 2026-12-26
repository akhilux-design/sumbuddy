package com.expenses.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.OffsetDateTime

/**
 * What a money in says it is ([ParsedPayment.moneyIn]), HDFC's "NEFT Cr-" payer and the channel of bank transfers in
 * (1.0.0). Cases by id are the samples of src/test/resources; every other
 * message is made up in the banks' and apps' formats, never a real person's. Failures name cases by id, never by text.
 */
class MoneyInKindTest {
    private val sms = SmsParser()
    private val notifications = NotificationParser()

    // ---- salary ----

    @Test
    fun onlyAMessageThatSaysSalaryIsSalary() {
        assertEquals(MoneyInKind.SALARY, sample("cu-sbi-neft-salary-01").moneyIn)
        assertEquals(MoneyInKind.SALARY, sample("core-neft-credit-salary").moneyIn)
        // HDFC's and ICICI's salaries print only NEFT and the employer: a tap counts them, then "Every time".
        assertNull(sample("cu-hdfc-neft-salary-01").moneyIn)
        assertNull(sample("cu-icici-neft-salary-01").moneyIn)
    }

    @Test
    fun anHrTeamsSalaryMessageIsSalaryWithNoBank() {
        val payment = sample("cu-payroll-salary-unknown-bank-01")
        assertEquals(MoneyInKind.SALARY, payment.moneyIn)
        assertNull(payment.bank)
        assertEquals(Confidence.LOW, payment.confidence)
    }

    /** The salary in one sentence and its amount in the next, with or without "Rs." and a space. */
    @Test
    fun aSalaryWhoseAmountStandsInTheNextSentenceIsSalary() {
        val bodies = listOf(
            "Your salary has been credited! Amount: Rs 50,000. Avl Bal: Rs 60,000. -HDFC Bank",
            "Salary for Nov 2026 credited. INR 85,000 - ACME CORP",
            "Dear Customer, salary credited. Rs. 50,000 in your a/c. Avl Bal Rs. 61,200. -HDFC Bank",
            "Rs. 87,000 credited to your account towards salary for Nov",
        )
        for ((index, body) in bodies.withIndex()) assertEquals("salary $index", MoneyInKind.SALARY, read("VM-HDFCBK", body).moneyIn)
        val adverts = listOf(
            "Your salary is credited! Rs 10,000 FD at 7.5% p.a. on the app",
            "Salary credited! Rs. 999 - pay for a card that gives more",
            "Your salary has been credited! Grow it: Rs 5,000 SIP from today",
        )
        for ((index, body) in adverts.withIndex()) {
            assertTrue("advert $index", (sms.parse(SmsMessage("VM-HDFCBK", body, 0L)) as? ParseResult.Payment)?.payment?.moneyIn != MoneyInKind.SALARY)
        }
    }

    @Test
    fun slryAndPayrollAreSalaryWordsToo() {
        val slry = "INR 48,000.00 credited to A/c XX3307 on 30-11-26. Info: NEFT-UTIBN26334123456-SLRY NOV26 HARBOR LABS. " +
            "Avl Bal INR 61,214.80 -IndusInd Bank"
        assertEquals(MoneyInKind.SALARY, read("VM-INDUSB", slry).moneyIn)
        assertEquals(MoneyInKind.SALARY, sample("rk-bank-credit-mentions-points-01").moneyIn)
    }

    @Test
    fun aSalaryAccountIsNotASalary() {
        val friend = "Rs 2,000.00 credited to your Salary A/c XX4521 on 03-12-26 by UPI from RAHUL MENON. -Axis Bank"
        assertNull(read("VM-AXISBK", friend).moneyIn)
        val salary = "Salary for Nov of Rs 48,000.00 credited to your Salary Account XX4521 on 30-11-26. -Axis Bank"
        assertEquals(MoneyInKind.SALARY, read("VM-AXISBK", salary).moneyIn)
    }

    /** W9 review (BW9-4): a salary account by any of its names is the account's kind, never the payment's. */
    @Test
    fun aSalaryAccountByAnyNameIsNotASalary() {
        val bodies = listOf(
            "Rs 2,000.00 credited to your Salary Savings A/c XX4521 on 03-12-26 by UPI from RAHUL MENON. -Axis Bank",
            "Rs 2,000.00 credited to your Salary Acc XX4521 on 03-12-26 by UPI from RAHUL MENON. -Axis Bank",
            "Rs 2,000.00 credited to your Salary-A/c XX4521 on 03-12-26 by UPI from RAHUL MENON. -Axis Bank",
            "Rs 2,000.00 credited to your SALARY SB A/C XX4521 on 03-12-26 by UPI from RAHUL MENON. -Axis Bank",
        )
        for ((index, body) in bodies.withIndex()) assertNull("account name $index", read("VM-AXISBK", body).moneyIn)
        val own = "Rs 5,000.00 credited to A/c XX4521 on 03-12-26 by IMPS from ANITA RAO Salary Savings XX7788. -HDFC Bank"
        assertNull(read("VM-HDFCBK", own).moneyIn)
        // A salary paid into one still says so.
        val salary = "Salary for Nov of Rs 48,000.00 credited to your Salary Savings A/c XX4521 on 30-11-26. -Axis Bank"
        assertEquals(MoneyInKind.SALARY, read("VM-AXISBK", salary).moneyIn)
    }

    /** A friend's note says "salary" too, and SALARY is counted unasked: money in by UPI never is one, nor by a word in a note. */
    @Test
    fun aSalaryInAFriendsNoteIsNotOne() {
        val bodies = listOf(
            "INR 2,000.00 credited to A/c no. XX4521 on 16-11-26 at 10:00:00 IST. Info - UPI/P2A/632012340001/RAHUL MENON/maid salary",
            "Dear Customer, your A/c XX4521 is credited by Rs.2,000.00 on 16-11-26 from RAHUL MENON. UPI Ref 632012340001. Remarks: salary of cook",
            "Rs.2,000.00 credited to HDFC Bank A/c XX4521 on 16-11-26 from RAHUL MENON (UPI 632012340001). Note: driver salary half",
            "INR 2,000.00 credited to A/c no. XX4521 on 16-11-26. Info - IMPS/P2A/632012340001/RAHUL MENON/maid salary",
            "Rs.2,000.00 credited to A/c XX4521 on 16-11-26 from RAHUL MENON. Remarks: driver salary half",
        )
        for ((index, body) in bodies.withIndex()) assertNull("message $index", read("VM-HDFCBK", body).moneyIn)
        val byNeft = "Rs 85,000.00 credited to A/c XX4521 on 30-11-26 by NEFT from ACME TECHNOLOGIES PVT LTD. Remarks: SALARY NOV. -HDFC Bank"
        assertEquals(MoneyInKind.SALARY, read("VM-HDFCBK", byNeft).moneyIn)
        // IMPS is how friends pay too: the bank prints their note as it prints an employer's, so such a salary is asked about once.
        val byImps = "Rs 85,000.00 credited to A/c XX4521 on 30-11-26. Info: IMPS-632012340001-ACME TECHNOLOGIES-SALARY NOV. -HDFC Bank"
        assertNull(read("VM-HDFCBK", byImps).moneyIn)
    }

    /** SALARY is counted unasked, so the word alone is not enough: it must say what the money is. Banks print it around any money in. */
    @Test
    fun theWordSalaryAroundOtherMoneyIsNoSalary() {
        val byImps = listOf(
            "Rs 1,200.00 credited to HDFC Bank A/c XX4521 on 16-11-26 by IMPS from RAHUL MENON. Salary offers: flat 10% off on Myntra till 30 Nov.",
            "Rs 1,200.00 credited to HDFC Bank Salary Family A/c XX4521 on 16-11-26 by IMPS from RAHUL MENON.",
            "Dear Customer, Your State Bank Salary Package Account XX4521 is credited with INR 5,007.00 on 16/11/26 through IMPS from RAHUL MENON. -SBI",
            "Rs.5,042.00 credited to your Kotak Salary Plus Account X4521 by cash deposit on 16-11-26.",
            "INR 5,056.00 credited to A/c no. XX4521 on 16-11-26. Info - IMPS/RAHUL MENON. Get your salary in Axis Bank and enjoy zero balance. - Axis Bank",
            "Your A/C XXXXXXX4521 is credited by INR 5,063.00 on 16/11/26 09:00 for CASH DEPOSIT. Move your salary to IDFC FIRST Bank and earn more. New Bal :INR 9,000.00",
            "Rs 5,140.00 credited to HDFC Bank A/c XX4521 (Salary) on 16-11-26 by IMPS from RAHUL MENON.",
            "Update! INR 1,200.00 deposited in HDFC Bank A/c XX4521 on 16-NOV-26 for IMPS-632012340001-RAHUL MENON-HDFC-XXXX1234-MAID SALARY. Avl bal INR 5,000.00.",
            "Dear Customer, your ICICI Bank Account XX452 has been credited with INR 1,200.00 on 16-Nov-26. Info: IMPS-632012340001-MAID SALARY-RAHUL MENON. Available balance is INR 7,000.00",
        )
        val byNeft = byImps.map { it.replace("IMPS", "NEFT").replace("cash deposit", "NEFT").replace("CASH DEPOSIT", "NEFT") }
        val others = listOf(
            "Rs 1,200.00 credited by NEFT from RAHUL MENON to HDFC Bank Salary Family A/c XX4521 on 16-11-26.",
            "Rs 1,200.00 credited to HDFC Bank A/c XX4521 on 16-11-26 by NEFT from RAHUL MENON. Remarks: salary of cook",
            "Rs 1,200.00 credited to HDFC Bank A/c XX4521 on 16-11-26 by NEFT from RAHUL MENON. Your salary is credited early with HDFC Bank.",
            "Rs 1,200.00 credited to HDFC Bank A/c XX4521 on 16-11-26 by cash deposit. For salary accounts, see the app.",
            "Rs 1,200.00 credited to HDFC Bank A/c XX4521 on 16-11-26 for Cheque no 001234. Is your salary with us?",
            "Rs 1,200.00 credited to A/c XX4521 on 16-11-26 by NEFT from SALARY CAFE. -HDFC Bank",
        )
        for ((index, body) in (byImps + byNeft + others).withIndex()) assertNull("message $index", read("VM-HDFCBK", body).moneyIn)
    }

    /** A salary into an account of any of those names, and in the banks' other words, is still counted by itself. */
    @Test
    fun whatIsSaidToBeASalaryIsOne() {
        val bodies = listOf(
            "Salary for Nov of Rs 48,000.00 credited to your Salary Family Account XX4521 on 30-11-26. -Axis Bank",
            "Rs 48,000.00 credited to HDFC Bank Salary Family A/c XX4521 on 30-11-26. Info: SALARY NOV 2026",
            "Update! INR 48,000.00 deposited in HDFC Bank A/c XX4521 on 30-NOV-26 for NEFT Cr-CITI0000004-ACME TECHNOLOGIES PVT. LTD.-SALARY NOV-CITIN26334456789. Avl bal INR 55,000.00.",
            "INR 48,000.00 credited to your A/c XX452 towards your salary. Avl bal INR 55,000.00",
            "UPDATE: INR 48,000.00 deposited in HDFC Bank A/c XX4521 on 30-NOV-26 for SALARY CREDIT-ACME CORP. Avl bal INR 55,000.00",
            "Dear Customer, Your A/C XXXXX7788 has a credit by Salary of Rs 48,000.00 on 30/11/26. Avl Bal Rs 55,000.00.-SBI",
            "Dear Customer, INR 48,000.00 credited to your A/c No XX7788 on 30/11/2026 through NEFT with UTR HDFCN26334987654 by ACME CORP, INFO: BATCHID:0001 SALARY NOV-SBI",
        )
        for ((index, body) in bodies.withIndex()) assertEquals("message $index", MoneyInKind.SALARY, read("VM-HDFCBK", body).moneyIn)
    }

    /**
     * The narrations in which banks print a salary and nothing else: Home asks about none of these, as they name no payer and no NEFT, so
     * one that is not counted is missing from the month's income.
     */
    @Test
    fun aSalaryInABanksOwnNarrationIsOne() {
        val bodies = listOf(
            "ICICI Bank Account XX901 credited:Rs. 72,000.00 on 15-Nov-26. Info INF*000012345678*SALARY NOV 2026. Available Balance is Rs. 81,200.00.",
            "ICICI Bank Account XX901 credited:Rs. 72,000.00 on 15-Nov-26. Info INF*000012345678*SALARY. Available Balance is Rs. 81,200.00.",
            "Update! INR 72,000.00 deposited in HDFC Bank A/c XX4521 on 31-OCT-26 for OCT SALARY.Avl bal INR 81,000.00.",
            "Update! INR 72,000.00 deposited in HDFC Bank A/c XX4521 on 31-OCT-26 for SALARY.Avl bal INR 81,000.00.",
            "Your A/C XXXXXXX4521 is credited by INR 72,000.00 on 31/10/26 18:20 for OCT 2026 SALARY. New Bal :INR 81,000.00.",
            "Ac XXXXXXXX00004521 Credited with Rs.72000.00 ,31-10-2026 18:20:12 thru SALARY OCT 2026. Aval Bal 81000.00 CR -PNB",
            "Rs.72000 Credited to A/c ...4521 thru TRF/SALARY OCT 26/ACME. Total Bal:Rs.81000CR. Avlbl Amt:Rs.81000 - Bank of Baroda",
            "A/c *4521 Credited for Rs:72000.00 on 31-10-2026 18:20:20 by Salary Avl Bal Rs:81000.00. -Union Bank of India",
            "Your Account x004521x has been CREDITED for Rs.72000.00 on 31/10/2026 by SALARY.Balance is Rs.81000.00 -Karnataka Bank",
            "Rs 72000.00 credited to your A/c XX4521 on 31OCT2026 18:20:20. SALARY OCT. BAL-Rs.81000.00 -Federal Bank",
            "Dear Customer, Your A/c X4521 is credited with Rs.72000.00 on 31-10-26. Info: BY SALARY. Final balance is Rs.81000.00 -South Indian Bank",
        )
        for ((index, body) in bodies.withIndex()) assertEquals("message $index", MoneyInKind.SALARY, read("VM-HDFCBK", body).moneyIn)
    }

    /** The word in the same places as something else: someone else's salary, a name that starts like a month, an offer, a friend's UPI or IMPS. */
    @Test
    fun theWordInANarrationIsNoSalaryWhenItNamesSomethingElse() {
        val bodies = listOf(
            "ICICI Bank Account XX901 credited:Rs. 2,000.00 on 15-Nov-26. Info INF*000012345678*MAID SALARY. Available Balance is Rs. 81,200.00.",
            "ICICI Bank Account XX901 credited:Rs. 2,000.00 on 15-Nov-26. Info IMPS*000012345678*SALARY NOV. Available Balance is Rs. 81,200.00.",
            "Update! INR 2,000.00 deposited in HDFC Bank A/c XX4521 on 31-OCT-26 for MAYA SALARY.Avl bal INR 81,000.00.",
            "Update! INR 2,000.00 deposited in HDFC Bank A/c XX4521 on 31-OCT-26 for COOK OCT SALARY.Avl bal INR 81,000.00.",
            "Ac XXXXXXXX00004521 Credited with Rs.2000.00 ,31-10-2026 18:20:12 thru UPI/632012340001/SALARY OCT. Aval Bal 81000.00 CR -PNB",
            "Ac XXXXXXXX00004521 Credited with Rs.2000.00 ,31-10-2026 18:20:12 thru SALARY A/C XX8812. Aval Bal 81000.00 CR -PNB",
            "Rs 2000.00 credited to your A/c XX4521 on 31-10-26 for SALARY BALANCE OF MAID. BAL-Rs.81000.00 -Federal Bank",
            "Rs 2000.00 credited to your A/c XX4521 on 31-10-26 by NEFT from RAHUL MENON MAID SALARY Avl Bal Rs:81000.00",
            "Rs 2000.00 credited to your A/c XX4521 on 31-10-26 by NEFT from RAHUL MENON.\nSalary\nOffers for you in the app",
            "Rs 2000.00 credited to your A/c XX4521 on 31-10-26 by NEFT from RAHUL MENON. Oct salary offers are here.",
        )
        for ((index, body) in bodies.withIndex()) assertNull("message $index", read("VM-HDFCBK", body).moneyIn)
    }

    /** W14 review (BW14a-7): SALARY is counted as income unasked, so a salary the person paid to someone is never one. */
    @Test
    fun aSalaryCreditedToABeneficiaryIsNotThePersonsSalary() {
        val bodies = listOf(
            "NEFT of Rs.15,000.00 for SALARY NOV to RAMESH K has been credited to the beneficiary account on 10-11-26. Ref 632011112222",
            "Salary payment of Rs 15,000.00 to RAMESH K from A/c XX9012 successfully credited to beneficiary A/c XX1234",
            "Rs 15,000.00 for SALARY NOV credited to the beneficiary's bank account on 10-11-26. -HDFC Bank",
            "NEFT of Rs.15,000.00 for SALARY NOV credited to RAMESH K A/c XX8812 on 10-11-26.",
            "IMPS of Rs.15,000.00 for SALARY NOV has been credited to payee account XX8812.",
        )
        for ((index, body) in bodies.withIndex()) assertNull("message $index", read("VM-HDFCBK", body).moneyIn)
    }

    /** The person's own account, however the bank names it, still counts: a bank's name is nobody's. */
    @Test
    fun aSalaryCreditedToTheirOwnAccountIsTheirs() {
        val bodies = listOf(
            "Rs 85,000.00 credited to your A/c XX4521 on 30-11-26. Info: SALARY NOV",
            "Rs 85,000.00 credited to HDFC Bank A/c XX4521 by NEFT. Info: SALARY NOV",
            "Rs 85,000.00 credited to SB A/c XX4521 on 30-11-26. Info: SALARY NOV",
            "Rs 85,000.00 credited to A/c XX4521 on 30-11-26. Info: SALARY NOV",
        )
        for ((index, body) in bodies.withIndex()) assertEquals("message $index", MoneyInKind.SALARY, read("VM-HDFCBK", body).moneyIn)
    }

    /** W14 review (BW14a-7): nor is an advert for salary accounts; a salary with an offer after it still is one. */
    @Test
    fun anAdvertForSalaryAccountsIsNotASalary() {
        val adverts = listOf(
            "Move your salary to HDFC Bank and get Rs 5,000 credited to your A/c. T&C apply.",
            "Get your salary credited to HDFC Bank and win Rs 5,000 credited to your A/c.",
            "Salary with us? Rs 5,000 credited as a joining bonus. Apply now. T&C apply. -HDFC Bank",
        )
        for ((index, body) in adverts.withIndex()) assertNull("advert $index", read("VM-HDFCBK", body).moneyIn)
        val salary = "Rs 50,000.00 credited to your A/c XX1234 on 30-11-26. Info: SALARY NOV 2026. See the offers in the HDFC Bank app. T&C apply."
        assertEquals(MoneyInKind.SALARY, read("VM-HDFCBK", salary).moneyIn)
    }

    /**
     * W14 review (BW14-3): an advert may open with the salary and then print an amount of its own, to spend. The amount that is
     * counted as income must be the salary's.
     */
    @Test
    fun anAdvertsAmountAfterTheSalaryIsNotASalary() {
        val adverts = listOf(
            "Your salary is credited! Make it grow: open an FD of Rs 10,000 at 7.1% p.a. -HDFC Bank",
            "Salary credited to your HDFC Bank account? Pay Rs 999 for a year of free lounge access",
            "Salary credited! Invest Rs 5,000 today in a SIP from your A/c XX4521",
            "Your salary is credited. Now book a holiday from Rs 9,999 with HDFC Bank",
        )
        for ((index, body) in adverts.withIndex()) assertNull("advert $index", read("VM-HDFCBK", body).moneyIn)
        val salaries = listOf(
            "Your salary has been credited. INR 85,000.00 in A/c XX4521 on 30-11-26. -HDFC Bank",
            "Your salary is here! Rs 85,000 credited. Invest Rs 5,000 in SIP today. -HDFC Bank",
            "INR 85,000.00 credited to your A/c XX4521 towards SALARY NOV 2026. Avl bal INR 90,000",
            "Pay for Nov: salary of Rs 85,000.00 credited to A/c XX4521",
        )
        for ((index, body) in salaries.withIndex()) assertEquals("salary $index", MoneyInKind.SALARY, read("VM-HDFCBK", body).moneyIn)
    }

    @Test
    fun aWordCountsOnlyWhole() {
        val cafe = "Rs 1,500.00 credited to A/c XX4521 on 02-12-26 by UPI from INTERESTING TIMES CAFE. -Axis Bank"
        assertNull(read("VM-AXISBK", cafe).moneyIn)
        val shop = "Rs 900.00 credited to A/c XX4521 on 02-12-26 by UPI from SALARYMAN STORES. -Axis Bank"
        assertNull(read("VM-AXISBK", shop).moneyIn)
        val glued = "Rs 52,000.00 credited to A/c XX4521 on 30-11-26 by NEFT from NIMBUS LABS SALARY_NOV26. -Axis Bank"
        assertEquals(MoneyInKind.SALARY, read("VM-AXISBK", glued).moneyIn)
    }

    // ---- what is never income by itself ----

    @Test
    fun interestPaidIsInterest() {
        assertEquals(MoneyInKind.INTEREST, sample("cu-hdfc-interest-01").moneyIn)
        val sbi = "Dear Customer, Interest of Rs 412.00 credited to your SB A/c XX7788 on 30/11/26. -SBI"
        assertEquals(MoneyInKind.INTEREST, read("VM-SBIINB", sbi).moneyIn)
    }

    @Test
    fun refundsAreRefunds() {
        for (id in listOf("cu-indusind-refund-01", "cu-icici-card-refund-01", "rv-falsepos-near-refund-failed-01", "fx-charged-then-refunded")) {
            assertEquals(id, MoneyInKind.REFUND, sample(id).moneyIn)
        }
    }

    @Test
    fun reversalsAreReversals() {
        for (id in listOf("cu-federal-upi-reversal-credit-01", "cc-sbicard-reversal-01", "rv-accuracy-reversed-to-account")) {
            assertEquals(id, MoneyInKind.REVERSAL, sample(id).moneyIn)
        }
    }

    @Test
    fun cashbackIsCashback() {
        for (id in listOf("cu-sbicard-cashback-01", "cu-paytm-wallet-cashback-01", "rk-bank-cashback-credited-07")) {
            assertEquals(id, MoneyInKind.CASHBACK, sample(id).moneyIn)
        }
        val spaced = "Cash back of Rs 50.00 credited to your A/c XX4521 on 02-12-26 for your card spends. -HDFC Bank"
        assertEquals(MoneyInKind.CASHBACK, read("VM-HDFCBK", spaced).moneyIn)
    }

    @Test
    fun aLoanPaidOutIsLoan() {
        assertEquals(MoneyInKind.LOAN, sample("np-pay-bob-loan-disbursed-07").moneyIn)
        val app = "Your loan of Rs 15,000.00 has been credited to your A/c XX4521 on 04-12-26 by IMPS. -QuickRupee"
        assertEquals(MoneyInKind.LOAN, read("VM-QKRUPE", app).moneyIn)
    }

    @Test
    fun disbursedAndASalaryAdvanceWinOverSalary() {
        val disbursed = "Dear Customer, your SALARY advance of Rs 20,000.00 has been disbursed to A/c XX7788 on 05-12-26. -SBI"
        assertEquals(MoneyInKind.LOAN, read("VM-SBIINB", disbursed).moneyIn)
        val advance = "Rs 20,000.00 credited to A/c XX7788 on 05-12-26 by NEFT from EARLYPAY FINANCE, INFO: SALARY ADVANCE-SBI"
        assertEquals(MoneyInKind.LOAN, read("VM-SBIINB", advance).moneyIn)
    }

    /** W9 review (BW9-5): a salary advance in any of the banks' word orders is a loan, never income. */
    @Test
    fun aSalaryAdvanceInAnyWordOrderIsLoan() {
        val bodies = listOf(
            "INR 15,000.00 credited to your A/c XX1234 on 01-Dec-26 towards Advance Salary. -SBI",
            "INR 15,000.00 credited to your A/c XX1234 on 01-Dec-26. Info: NEFT-SALARY ADV DEC-ACME LTD. -SBI",
            "INR 15,000.00 credited to your A/c XX1234 on 01-Dec-26 towards Salary Adv. -SBI",
            "INR 15,000.00 credited to your A/c XX1234 on 01-Dec-26. Info: SALARY-ADVANCE ACME LTD. -SBI",
        )
        for ((index, body) in bodies.withIndex()) assertEquals("advance $index", MoneyInKind.LOAN, read("VM-SBIINB", body).moneyIn)
        // A payslip's "salary advice" is still salary.
        val advice = "INR 48,000.00 credited to your A/c XX1234 on 30-Nov-26. Info: NEFT-SALARY ADVICE NOV-ACME LTD. -SBI"
        assertEquals(MoneyInKind.SALARY, read("VM-SBIINB", advice).moneyIn)
    }

    @Test
    fun aSalaryWordBesideAWordOfAnotherKindIsNeverSalary() {
        val refund = "Rs 200.00 credited to A/c XX4521 on 05-12-26 by NEFT from HARBOR LABS, INFO: REFUND OF TAX CUT FROM SALARY -SBI"
        assertEquals(MoneyInKind.REFUND, read("VM-SBIINB", refund).moneyIn)
        val interest = "Rs 318.00 credited to A/c XX4521 on 01-12-26. Info: Interest on SALARY SAVINGS A/c. -Axis Bank"
        assertEquals(MoneyInKind.INTEREST, read("VM-AXISBK", interest).moneyIn)
    }

    // ---- debits ----

    @Test
    fun aDebitNeverHasAKindWhateverItSays() {
        val staff = "Rs 18,000.00 debited from A/c XX4521 on 01-12-26 to SUNITA DEVI. Info: SALARY NOV. -HDFC Bank"
        val payment = read("VM-HDFCBK", staff)
        assertEquals(Direction.DEBIT, payment.direction)
        assertNull(payment.moneyIn)
    }

    @Test
    fun noDebitOfTheSamplesHasAKind() {
        val debits = sampleMessages().values.mapNotNull { (sms.parse(it) as? ParseResult.Payment)?.payment } +
            sampleNotifications().mapNotNull { (notifications.parse(it) as? ParseResult.Payment)?.payment }
        val withKind = debits.filter { it.direction == Direction.DEBIT && it.moneyIn != null }
        assertTrue("debits with a kind: ${withKind.size}", withKind.isEmpty())
        // The samples hold debits that say refund ("Refunds are credited within 5 days") and loan ("Home Loan A/c").
        assertTrue(debits.count { it.direction == Direction.DEBIT } > 100)
    }

    // ---- a kept SMS read again (S21: the sheet's line and why an income counted) ----

    @Test
    fun readingAKeptMessageAgainGivesTheSameKind() {
        val kept = sampleMessages().getValue("cu-sbi-neft-salary-01")
        assertEquals(MoneyInKind.SALARY, sms.readIgnoringSkips(kept)?.moneyIn)
        assertEquals(MoneyInKind.REFUND, sms.readIgnoringSkips(sampleMessages().getValue("cu-indusind-refund-01"))?.moneyIn)
    }

    // ---- notifications ----

    @Test
    fun aBankAppsSalaryNotificationIsSalary() {
        val payment = notification(
            AppKind.BANK_APP,
            "Money received",
            "₹85,000.00 credited to your a/c XX4521 by NEFT from ACME TECHNOLOGIES. Info: SALARY NOV 2026",
            Banks.HDFC,
        )
        assertEquals(MoneyInKind.SALARY, payment.moneyIn)
        assertEquals(Channel.NEFT, payment.channel)
        assertEquals("Acme Technologies", payment.counterparty)
    }

    /** W10 review (BW10-15): the employer is the payer, never "Salary Nov 2026", which is another payer every month. */
    @Test
    fun aSalaryNotificationNamesTheEmployerNeverTheMonth() {
        fun payer(kind: AppKind, text: String) = notification(kind, "HDFC Bank InstaAlerts", text, Banks.HDFC).also {
            assertEquals(MoneyInKind.SALARY, it.moneyIn)
        }.counterparty

        // SBI's words read from its app, and HDFC's from an email.
        assertEquals(
            "Bluepeak Software Pvt Ltd",
            payer(
                AppKind.BANK_APP,
                "INR 62,450.00 credited to your A/c No XX7788 on 31/10/2026 through NEFT with UTR HDFCN26304987654 by " +
                    "BLUEPEAK SOFTWARE PVT LTD, INFO: SALARY OCT 2026-SBI",
            ),
        )
        assertEquals(
            "Bluepeak Software",
            payer(AppKind.EMAIL, "Rs.85,000.00 has been credited to your account **4521 by NEFT from BLUEPEAK SOFTWARE. Info: SALARY NOV 2026."),
        )
        // No employer printed: no payer, rather than the month.
        assertNull(payer(AppKind.BANK_APP, "₹85,000.00 credited to your a/c XX4521 by NEFT. Info: SALARY NOV 2026"))
        // The employer after the salary words, in one Info.
        assertEquals("Nimbus Labs", payer(AppKind.BANK_APP, "₹85,000.00 credited to your a/c XX4521 by NEFT. Info: SALARY NOV 2026 FROM NIMBUS LABS"))
    }

    /** An Info that is not about salary still names who the money is from, and who a payment is to. */
    @Test
    fun anInfoLineStillNamesAPayerOrAShop() {
        val moneyIn = notification(
            AppKind.EMAIL, "Alert from ICICI Bank", "Rs.12,000.00 has been credited to your account XX521 by NEFT. Info: ORBIT LOGISTICS.", null,
        )
        assertEquals("Orbit Logistics", moneyIn.counterparty)
        val shop = notification(AppKind.BANK_APP, "ICICI Bank", "INR 180.00 spent on your card XX2217 at 9:12. Info: SWIGGY.", Banks.ICICI)
        assertEquals(Direction.DEBIT, shop.direction)
        assertEquals("Swiggy", shop.counterparty)
    }

    /** W11 review (BW11-9): a payer printed in capitals keeps the "LLP" of its name, as I 261 to I 264 and I 283 draw it. */
    @Test
    fun aCompanyPrintedInCapitalsKeepsItsLlp() {
        val body = "Rs 12000.00 credited to A/c XX4521 by IMPS from LUMEN DESIGN STUDIO LLP on 16-11-26. IMPS Ref 632009051207"
        assertEquals("Lumen Design Studio LLP", read("VM-HDFCBK-S", body).counterparty)
        assertEquals("Lumen LLP Traders", Parties.clean("LUMEN LLP TRADERS"))
        // Only that whole word, and only in a name printed all in capitals.
        assertEquals("Bluepeak Software Pvt Ltd", Parties.clean("BLUEPEAK SOFTWARE PVT LTD"))
        assertEquals("Llpa Stores", Parties.clean("LLPA STORES"))
        assertEquals("Lumen Design Llp", Parties.clean("Lumen Design Llp"))
    }

    @Test
    fun onlyTheAlertOfANotificationSaysWhatTheMoneyInIs() {
        val text = "Dear Customer,\n\nRs.62,000.00 has been credited to your account **4521 by NEFT. Info: SALARY NOV 2026.\n\n" +
            "Need funds? Get a personal loan at 10.5% p.a. and earn higher interest on deposits. T&C apply."
        val payment = notification(AppKind.EMAIL, "HDFC Bank InstaAlerts", text, null)
        assertEquals(Direction.CREDIT, payment.direction)
        assertEquals(MoneyInKind.SALARY, payment.moneyIn)
    }

    @Test
    fun aPaymentAppsRefundIsARefundAndItsSalaryPaidOutHasNoKind() {
        val refund = notification(AppKind.PAYMENT_APP, "Refund received", "₹349 refunded to your bank account by Zomato.", null)
        assertEquals(MoneyInKind.REFUND, refund.moneyIn)
        val paid = notification(AppKind.PAYMENT_APP, "Paid ₹12,000 to Sunita Devi", "Salary for November", null)
        assertEquals(Direction.DEBIT, paid.direction)
        assertNull(paid.moneyIn)
    }

    // ---- the payer of HDFC's "NEFT Cr-" ----

    @Test
    fun hdfcsNeftCrNarrationGivesThePayer() {
        assertEquals("Acme Technologies Pvt Ltd", sample("cu-hdfc-neft-salary-01").counterparty)
        // The same shape with no name of the person paid: payer, then the reference.
        assertEquals("Zenith Labs Private Limited", sample("rv-accuracy-limited-company-then-balance").counterparty)
    }

    @Test
    fun anRtgsCrNarrationGivesThePayerAndItsChannel() {
        val body = "Update! INR 3,50,000.00 deposited in HDFC Bank A/c XX4521 on 15-DEC-26 for RTGS Cr-ICIC0000104-HARBOR LABS " +
            "PRIVATE LIMITED-ANITA RAO-ICICR52026121500123456.Avl bal INR 4,10,000.00. Cheque deposits in A/C are subject to clearing"
        val payment = read("VM-HDFCBK-S", body)
        assertEquals("Harbor Labs Private Limited", payment.counterparty)
        assertEquals(Channel.RTGS, payment.channel)
    }

    /**
     * W9 review (BW9-6): a payer whose name has a hyphen ("CO-OPERATIVE", "AB-CD") is read whole: the narration is read
     * from the right, the reference last and the name of the person paid before it. With no name of the person paid
     * and a hyphen that may end the payer ("... CO-OPERATIVE ..."), nothing is read rather than half a name.
     */
    @Test
    fun aPayerWithAHyphenIsReadWhole() {
        val society = "Update! INR 12,500.00 deposited in HDFC Bank A/c XX4521 on 15-DEC-26 for NEFT Cr-SRCB0000001-GREENFIELD " +
            "CO-OPERATIVE HOUSING SOCIETY-ANITA RAO-SRCBN52026121500123456.Avl bal INR 40,000.00. Cheque deposits in A/C are subject to clearing"
        assertEquals("Greenfield Co-Operative Housing Society", read("VM-HDFCBK", society).counterparty)
        val traders = "Update! INR 8,000.00 deposited in HDFC Bank A/c XX4521 on 15-DEC-26 for NEFT Cr-ICIC0000104-AB-CD TRADERS-" +
            "ANITA RAO-ICICN52026121500654321.Avl bal INR 48,000.00. Cheque deposits in A/C are subject to clearing"
        assertEquals("Ab-Cd Traders", read("VM-HDFCBK", traders).counterparty)
        val noName = "Update! INR 8,000.00 deposited in HDFC Bank A/c XX4521 on 15-DEC-26 for NEFT Cr-ICIC0000104-AB-CD TRADERS-" +
            "ICICN52026121500654321.Avl bal INR 48,000.00. Cheque deposits in A/C are subject to clearing"
        assertEquals("Ab-Cd Traders", read("VM-HDFCBK", noName).counterparty)
        val unsure = "Update! INR 12,500.00 deposited in HDFC Bank A/c XX4521 on 15-DEC-26 for NEFT Cr-SRCB0000001-GREENFIELD " +
            "CO-OPERATIVE HOUSING SOCIETY-SRCBN52026121500123456.Avl bal INR 40,000.00. Cheque deposits in A/C are subject to clearing"
        val payer = read("VM-HDFCBK", unsure).counterparty
        assertTrue("a cut name: $payer", payer == null || payer == "Greenfield Co-Operative Housing Society")
    }

    @Test
    fun aBankAppsNotificationWithTheNarrationGivesThePayer() {
        val text = "INR 85,000.00 deposited in A/c XX4521 on 30-NOV-26 for NEFT Cr-CITI0000004-ACME TECHNOLOGIES PVT LTD-ANITA RAO-" +
            "CITIN26334456789."
        val payment = notification(AppKind.BANK_APP, "Money received", text, Banks.HDFC)
        assertEquals("Acme Technologies Pvt Ltd", payment.counterparty)
    }

    @Test
    fun theNarrationsPayerIsReadForMoneyInOnly() {
        val body = "Rs 25,000.00 debited from A/c XX4521 on 15-12-26 to ANITA RAO. Info: NEFT Cr-SBIN0001234-ACME TECHNOLOGIES " +
            "PVT LTD-N349261234567. -HDFC Bank"
        val payment = read("VM-HDFCBK", body)
        assertEquals(Direction.DEBIT, payment.direction)
        assertEquals("Anita Rao", payment.counterparty)
    }

    // ---- the channel of bank transfers in (Home's question needs it) ----

    @Test
    fun neftImpsAndRtgsCreditsReadTheirChannel() {
        val expected = mapOf(
            "cu-sbi-neft-salary-01" to Channel.NEFT,
            "cu-hdfc-neft-salary-01" to Channel.NEFT,
            "cu-icici-neft-salary-01" to Channel.NEFT,
            "rv-accuracy-limited-company-then-balance" to Channel.NEFT,
            "cu-sbi-imps-credit-name-01" to Channel.IMPS,
            "fe-idbi-one-rupee-credit" to Channel.IMPS,
            "fe-yes-rtgs-crore-amount-long-name" to Channel.RTGS,
        )
        for ((id, channel) in expected) {
            val payment = sample(id)
            assertEquals(id, Direction.CREDIT, payment.direction)
            assertEquals(id, channel, payment.channel)
        }
        val imps = notification(AppKind.BANK_APP, "Money received", "₹15,000.00 credited to your a/c XX1102 by IMPS from NIMBUS LABS.", Banks.KOTAK)
        assertEquals(Channel.IMPS, imps.channel)
    }

    // ---- helpers ----

    private fun read(sender: String, body: String): ParsedPayment {
        val result = sms.parse(SmsMessage(sender, body, DEC_16))
        assertTrue("not a payment: $result", result is ParseResult.Payment)
        return (result as ParseResult.Payment).payment
    }

    private fun notification(kind: AppKind, title: String, text: String, bankHint: String?): ParsedPayment {
        val result = notifications.parse(AppNotification(kind, bankHint, title, text, DEC_16))
        assertTrue("not a payment: $result", result is ParseResult.Payment)
        return (result as ParseResult.Payment).payment
    }

    private fun sample(id: String): ParsedPayment {
        val result = sms.parse(sampleMessages().getValue(id))
        assertTrue("$id is not a payment", result is ParseResult.Payment)
        return (result as ParseResult.Payment).payment
    }

    private fun resource(name: String): File =
        File((javaClass.classLoader.getResource(name) ?: error("$name is not on the test classpath")).toURI())

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun millis(text: String?): Long = OffsetDateTime.parse(text).toInstant().toEpochMilli()

    /** Every SMS sample by id (format: parser/README.md, "Test samples"). */
    private fun sampleMessages(): Map<String, SmsMessage> =
        resource("samples").listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }.flatMap { file ->
            (Json.parseToJsonElement(file.readText()) as JsonArray).map { element ->
                val case = element as JsonObject
                case.string("id")!! to SmsMessage(case.string("sender")!!, case.string("body")!!, millis(case.string("receivedAt")))
            }
        }.toMap()

    /** Every notification sample of notifications.json. */
    private fun sampleNotifications(): List<AppNotification> =
        (Json.parseToJsonElement(resource("notifications.json").readText()) as JsonArray).map { element ->
            val case = element as JsonObject
            AppNotification(
                AppKind.valueOf(case.string("kind")!!),
                case.string("bankHint"),
                case.string("title")!!,
                case.string("text")!!,
                millis(case.string("postedAt")),
            )
        }

    private companion object {
        val DEC_16 = OffsetDateTime.parse("2026-12-16T10:15:00+05:30").toInstant().toEpochMilli()
    }
}
