package com.expenses.app.preview.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.BalanceCard
import com.expenses.app.ui.components.BalanceCardIncome
import com.expenses.app.ui.components.BalanceCardTone
import com.expenses.app.ui.format.formatRupees
import com.expenses.app.ui.screens.income.IncomeSamples
import com.expenses.app.ui.theme.Space

/**
 * Preview "balance-card": the three tones of [BalanceCard] with the sample text of
 * `design/spec/components/Balance-Card.png`, top to bottom in the picture's left-to-right order:
 * Positive, Negative, Neutral. "balance-card-income": Home's card with the month's income under its caption (1.0.0 part I,
 * `design/spec/README.md` I 250), and with nothing counted yet (I 252).
 */
val balanceCardPreviews: List<PreviewEntry> = listOf(
    PreviewEntry(name = "balance-card") {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s16)) {
            listOf(BalanceCardTone.Positive, BalanceCardTone.Negative, BalanceCardTone.Neutral).forEach { tone ->
                BalanceCard(
                    label = "You are owed",
                    amount = formatRupees(amountMinor = 345_000),
                    caption = "from 4 friends",
                    tone = tone,
                )
            }
        }
    },
    PreviewEntry(name = "balance-card-income") {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s16)) {
            listOf(IncomeSamples.NOVEMBER_INCOME_MINOR, 0L).forEach { income ->
                BalanceCard(
                    label = "Spent in November",
                    amount = formatRupees(amountMinor = IncomeSamples.NOVEMBER_SPENT_MINOR),
                    caption = "your spending + your share of splits",
                    income = BalanceCardIncome(amountMinor = income),
                )
            }
        }
    },
)
