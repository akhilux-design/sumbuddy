package com.expenses.app.ui.screens.payment

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryGuesser
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.PaidWith
import com.expenses.app.ui.components.AppChip
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SegmentedToggle
import com.expenses.app.ui.components.SegmentedToggleSide
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.format.Grouping
import com.expenses.app.ui.format.ReadAmountsIn
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.motion.RevealValue
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/*
 * The Income side of Add expense (1.0.0 part I, S22; build/keep/v1.0.0/spec-I.md b5; design/spec/v1.0.0 I 266 to I 273):
 * its rules and the parts only it draws. The form itself is AddExpenseScreen and AddExpenseViewModel.
 */

/** The ways money can come in that Add income offers in rupees, in the design's order: Cash, UPI, Bank. */
private val CameInAsRupees: List<PaidWith> = listOf(PaidWith.CASH, PaidWith.UPI, PaidWith.BANK_TRANSFER)

/** The ways outside rupees: Cash and Bank (UPI is rupees only, I 271). */
private val CameInAsAbroad: List<PaidWith> = listOf(PaidWith.CASH, PaidWith.BANK_TRANSFER)

/** The CAME IN AS chips of an income in [currency]. */
internal fun cameInAsWays(currency: String): List<PaidWith> = if (currency == Expense.INR) CameInAsRupees else CameInAsAbroad

/** The words of a CAME IN AS chip. */
@get:StringRes
private val PaidWith.cameInAsLabel: Int
    get() = when (this) {
        PaidWith.UPI -> R.string.income_add_upi
        PaidWith.BANK_TRANSFER -> R.string.income_add_bank
        else -> R.string.income_add_cash
    }

/**
 * The income category the words of "Where did it come from?" name (spec-I.md b5), when the person has no payer rule for
 * it. Whole words only, ignoring case and punctuation, as [CategoryGuesser] reads a payee: "Mom" and "Mom's gift" are
 * Pocket money, "Mumbai" is not. The first list that matches wins; [Category.OTHER_INCOME] when none does.
 */
internal object IncomeWords {
    private val Words: List<Pair<Category, Regex>> = listOf(
        Category.SALARY to listOf("salary", "payroll", "stipend"),
        Category.POCKET_MONEY to listOf("mom", "mum", "mummy", "mother", "dad", "papa", "father", "pocket money"),
        Category.GIFT to listOf("gift", "birthday", "shagun"),
        Category.INTEREST to listOf("interest"),
    ).map { (category, words) -> category to Regex("\\b(?:" + words.joinToString("|") + ")\\b") }

    /** The category [text] names. */
    fun guess(text: String): Category {
        val key = CategoryGuesser.merchantKey(text)
        return Words.firstOrNull { (_, words) -> words.containsMatchIn(key) }?.first ?: Category.OTHER_INCOME
    }
}

/**
 * An income that is counted already and looks like the one being typed (spec-I.md b5, I 270): the same amount in the same
 * currency within 3 days. It is only told, and never stops "Add income": two equal incomes can both be real.
 *
 * @param amountMinor its amount in minor units of [currency].
 * @param currency its currency.
 * @param payer who it came from, or null.
 * @param day the day it came in.
 */
@Immutable
data class AlreadyIncome(val amountMinor: Long, val currency: String, val payer: String?, val day: LocalDate) {
    /**
     * True while this is still about the income typed: [amount] in [inCurrency] on [on]. The form changes at once and the
     * next look a moment later, so the line of an amount or a day that is gone never stays.
     */
    fun isAbout(amount: Long?, inCurrency: String, on: LocalDate): Boolean =
        amountMinor == amount && currency == inCurrency && abs(ChronoUnit.DAYS.between(day, on)) <= NEAR_DAYS

    private companion object {
        /** As `ExpenseRepository.countedIncomeNear` looks. */
        const val NEAR_DAYS = 3L
    }
}

/**
 * The Expense | Income switch, first in the form (I 266): the Segmented Toggle over the form's width. Screen readers hear
 * a group "Expense or income" with two radio buttons.
 *
 * @param income true while Income is chosen.
 * @param onIncome called with the other side when it is tapped.
 */
@Composable
internal fun ExpenseOrIncomeSwitch(income: Boolean, onIncome: (Boolean) -> Unit) {
    val group = stringResource(R.string.income_add_switch_group)
    SegmentedToggle(
        left = stringResource(R.string.income_add_switch_expense),
        right = stringResource(R.string.income_add_switch_income),
        selected = if (income) SegmentedToggleSide.Right else SegmentedToggleSide.Left,
        onSelectedChange = { onIncome(it == SegmentedToggleSide.Right) },
        modifier = Modifier.semantics { contentDescription = group },
        fullWidth = true,
        role = Role.RadioButton,
    )
}

/**
 * Under the amount (I 270): "₹85,000 from Bluepeak Software Pvt Ltd on 1 Nov is already in your income.", with the alert
 * line icon in `color/text/warning`, as the Count as income sheet's lines. It opens down when [already] is there and is
 * read out once, politely; nothing is drawn, and nothing is read, while it is null.
 *
 * @param already the income counted already, or null.
 * @param today today, for the day's words.
 */
@Composable
internal fun AlreadyIncomeLine(already: AlreadyIncome?, today: LocalDate) {
    RevealValue(already) { income ->
        val amount = formatMoney(income.amountMinor, income.currency)
        val day = shortDate(income.day, today)
        val payer = income.payer?.takeIf(String::isNotBlank)
        // Read by its currency's name, which can be another than the open one (W11 review, BW11-11). The income's own, not
        // the chip's: the line still shows it while it closes.
        ReadAmountsIn(income.currency) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(Space.s8),
            ) {
                LineIcon(icon = AppIcon.Alert, size = Space.s20, tint = AppTheme.colors.textWarning)
                AppText(
                    text = if (payer != null) {
                        stringResource(R.string.income_add_already, amount, payer, day)
                    } else {
                        stringResource(R.string.income_add_already_no_payer, amount, day)
                    },
                    style = AppTheme.type.bodyM,
                    color = AppTheme.colors.textWarning,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** CAME IN AS and its chips (I 267, I 271): Cash, UPI and Bank, without UPI outside rupees. */
@Composable
internal fun CameInAsPicker(selected: PaidWith, currency: String, onSelect: (PaidWith) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s12)) {
        SectionLabel(text = stringResource(R.string.income_add_came_in_as))
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Space.s8),
            verticalArrangement = Arrangement.spacedBy(Space.s12),
        ) {
            cameInAsWays(currency).forEach { way ->
                AppChip(label = stringResource(way.cameInAsLabel), selected = way == selected, onClick = { onSelect(way) })
            }
        }
    }
}

/**
 * Draws an amount as Add income's frames do (I 268, I 270, I 271): the currency's mark before it and the digits grouped as
 * they are typed, "85000" as "₹85,000". Only the picture: the value stays the digits typed, so deleting one never leaves a
 * comma that reads as a decimal point. An amount that holds a comma already is drawn as it was typed. An income's Edit
 * (I 293), an amount a photo filled (F 168) and the loan forms (C 73, E 140, E 144) are drawn with it too.
 *
 * @param currency whose mark and grouping are drawn.
 */
internal class GroupedAmountTransformation(currency: String) : VisualTransformation {
    private val info = CurrencyInfo.of(currency)

    override fun filter(text: AnnotatedString): TransformedText {
        val typed = text.text
        val whole = typed.indexOf('.').let { if (it < 0) typed.length else it }
        // places[i] is where the cursor before character i is drawn; the last one is the end of the amount.
        val places = IntArray(typed.length + 1)
        val shown = StringBuilder(info.mark)
        typed.forEachIndexed { i, char ->
            places[i] = shown.length
            if (',' !in typed && i in 1 until whole && startsGroup(whole - i)) shown.append(',')
            shown.append(char)
        }
        places[typed.length] = shown.length
        return TransformedText(
            AnnotatedString(shown.toString()),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int = places[offset.coerceIn(0, typed.length)]
                override fun transformedToOriginal(offset: Int): Int = places.indexOfLast { it <= offset }.coerceAtLeast(0)
            },
        )
    }

    /** True when a comma goes before the digit that has [left] digits from it to the point. */
    private fun startsGroup(left: Int): Boolean = when (info.grouping) {
        Grouping.THREES -> left % 3 == 0
        Grouping.INDIAN -> left == 3 || (left > 3 && (left - 3) % 2 == 0)
    }

    override fun equals(other: Any?): Boolean = other is GroupedAmountTransformation && other.info.code == info.code

    override fun hashCode(): Int = info.code.hashCode()
}
