package com.expenses.app.ui.screens.home

import com.expenses.app.notify.PaymentApp
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.screens.income.IncomeSamples
import com.expenses.app.ui.screens.lend.LendSamples
import java.time.LocalDateTime

/**
 * Home's question "Is this income?" and its bars as design/spec/v1.0.0 I 261 to I 265 draw them (1.0.0 part I, S23;
 * build/keep/v1.0.0/spec-I.md b3), for previews and tests: Monday 16 Nov 2026, Arjun, E 146 (nothing waits) with Lumen's
 * ₹12,000 by IMPS at 9:05.
 */
object HomeIncomeSamples {
    /** The HDFC Bank app, whose notification told of Lumen's money in manual mode (I 265). */
    private val hdfcApp: PaymentApp = PaymentApps.of("com.snapwork.hdfc")!!

    /** Lumen's ₹12,000, read from the bank's SMS today at 9:05. */
    val lumen = IncomeQuestion(
        id = IncomeSamples.lumen.id,
        payer = IncomeSamples.lumen.payer,
        amountMinor = IncomeSamples.lumen.amountMinor,
        accountLast4 = IncomeSamples.lumen.account?.last4,
        arrivedAt = IncomeSamples.lumen.at,
    )

    /** The second money in of I 264: ₹4,500 by NEFT on 15 Nov. */
    val orbit = IncomeQuestion(
        id = 810,
        payer = "Orbit Logistics Pvt Ltd",
        amountMinor = 450_000,
        accountLast4 = "4521",
        arrivedAt = LocalDateTime.of(2026, 11, 15, 11, 20),
    )

    /** I 261 "Home asks, Is this income?": E 146 with the question in the payment card's place. */
    val asks: HomeUiState = LendSamples.homeE146.copy(question = lumen)

    /** I 262 "Home, counted from the question": "Counted as income" with Undo; the card's Income is ₹12,000 more. */
    val counted: HomeUiState = asks.copy(
        question = null,
        incomeBar = HomeIncomeBar.Counted(lumen.id, lumen.payer, lumen.amountMinor),
        incomeMinor = IncomeSamples.NOVEMBER_INCOME_MINOR + lumen.amountMinor,
    )

    /** I 263 "Home, Not income from the question": "Kept as money in" with Undo; the card's Income stays. */
    val kept: HomeUiState = asks.copy(question = null, incomeBar = HomeIncomeBar.Kept(lumen.id, lumen.payer))

    /** I 264 "Home, two waiting to be asked": Lumen's first, the newest, with "1 more after this". */
    val asksTwo: HomeUiState = asks.copy(question = lumen.copy(moreAfter = 1))

    /**
     * I 265 "Home, manual mode asks": the question from the HDFC Bank app's notification, "HDFC Bank · 9:05"; no tip while
     * it shows.
     */
    val manualAsks: HomeUiState = HomeSamples.manualMode.let { home ->
        home.copy(
            content = (home.content as HomeContent.Manual).copy(showTrackingTip = false),
            question = lumen.copy(app = hdfcApp),
        )
    }

    /** Not drawn: the money in of an earlier day shows its date, and more than one more waits. */
    val asksAboutYesterday: HomeUiState = asks.copy(question = orbit.copy(moreAfter = 2))
}
