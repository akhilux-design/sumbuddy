package com.expenses.app.preview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.preview.screens.FontScale
import com.expenses.app.preview.screens.LARGEST_FONT_SCALE
import com.expenses.app.ui.components.IncomeLine
import com.expenses.app.ui.components.IncomeLineLook
import com.expenses.app.ui.screens.income.IncomeSamples
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/**
 * The Income line (1.0.0 part I, build/keep/v1.0.0/spec-I.md b11, b12; S21) in each state its two looks have, to
 * compare with the design: "income-line" (Home's, design/spec/v1.0.0 I 250: "+₹85,000", manual mode's "+₹2,000", "₹0"
 * at a start fresh, "+$1,200.00", "$0", "+IDR 3,500,000" and a long rupee amount, 288 wide as on the spent card),
 * "income-line-month" (Month view's, I 279, on the Month Card's fill, 296 wide) and "income-line-largest-text" (I 259:
 * at 200% a line whose two texts do not fit stacks; Android grows large text less, so "+₹85,000" still fits). Home (S23) and Month view (S24) draw the line inside their cards.
 */
val incomeLinePreviews: List<PreviewEntry> = listOf(
    PreviewEntry(name = "income-line") { HomeLines() },
    PreviewEntry(name = "income-line-month") {
        OnCard(width = 328, fill = AppTheme.colors.bgSurface) {
            IncomeLine(amountMinor = IncomeSamples.NOVEMBER_INCOME_AFTER_MOM_MINOR, look = IncomeLineLook.Month)
            IncomeLine(amountMinor = 0, look = IncomeLineLook.Month)
            IncomeLine(amountMinor = IncomeSamples.DOLLAR_INCOME_MINOR, currency = "USD", look = IncomeLineLook.Month)
        }
    },
    PreviewEntry(name = "income-line-largest-text") {
        FontScale(LARGEST_FONT_SCALE) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s12)) {
                HomeLines()
            }
        }
    },
)

/** Home's line in its states, on the spent card's green face and inner width (288). */
@Composable
private fun HomeLines() {
    OnCard(width = 320, fill = AppTheme.colors.brandPrimary) {
        IncomeLine(amountMinor = IncomeSamples.NOVEMBER_INCOME_MINOR)
        IncomeLine(amountMinor = IncomeSamples.MANUAL_INCOME_MINOR)
        IncomeLine(amountMinor = 0)
        IncomeLine(amountMinor = IncomeSamples.DOLLAR_INCOME_MINOR, currency = "USD")
        IncomeLine(amountMinor = 0, currency = "USD")
        IncomeLine(amountMinor = 350_000_000, currency = "IDR")
        IncomeLine(amountMinor = 2_000_000_000)
    }
}

/**
 * [content] in a card [width] wide with 16 inside, filled with [fill]: the spent card's green face, which Home's line
 * sits on, or the Month Card's `color/bg/surface`, which Month view's sits on.
 */
@Composable
private fun OnCard(width: Int, fill: Color, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .width(width.dp)
            .background(fill, RoundedCornerShape(Radius.xl))
            .padding(Space.s16)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Space.s12),
    ) { content() }
}
