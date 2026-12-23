package com.expenses.app.ui.screens.income

import androidx.compose.runtime.Immutable
import com.expenses.app.data.category.Category
import java.time.LocalDate

/**
 * What the Count as income sheet shows (1.0.0 part I, build/keep/v1.0.0/spec-I.md b4; design/spec/v1.0.0 I 284 to
 * I 287, I 295).
 */
sealed interface CountAsIncomeUiState {
    /** The money in is being read: nothing is drawn yet. */
    data object Loading : CountAsIncomeUiState

    /**
     * The sheet closes and nothing is written: the money in cannot be counted (gone, deleted, linked to a loan, a
     * refund, income already), found when the sheet opened or when "Count as income" was tapped.
     */
    data object Closed : CountAsIncomeUiState

    /**
     * Counted: the sheet closes and the screen under it shows "Counted as income" with Undo.
     *
     * @param token what counting changed, as text (`IncomeBefore.encode`), for that Undo.
     */
    data class Counted(val token: String) : CountAsIncomeUiState

    /**
     * The sheet.
     *
     * @param amountMinor the money in, in minor units of [currency].
     * @param currency its currency.
     * @param payer who it came from (the name, else the UPI ID), or null when the message named nobody.
     * @param day the day it came in.
     * @param today today, for "Today" and "Yesterday".
     * @param category the chosen income category, or null while nothing is chosen.
     * @param showsEveryTime the row "Every time from <payer>" shows: the money in has a payer name or a UPI ID and was
     * not read from an email.
     * @param everyTime the switch: on for Salary and Pocket money, off for the others, until the person touches it.
     * @param lines the warning lines that apply, in the order drawn, above the line that is always there.
     * @param error "Choose what kind of income it is." shows: "Count as income" was tapped with nothing chosen.
     * @param refused how many times that happened; each one plays the reject haptic and is read out.
     * @param counting true while the count is written.
     */
    @Immutable
    data class Shown(
        val amountMinor: Long,
        val currency: String,
        val payer: String?,
        val day: LocalDate,
        val today: LocalDate,
        val category: Category? = null,
        val showsEveryTime: Boolean = false,
        val everyTime: Boolean = false,
        val lines: List<IncomeSheetLine> = emptyList(),
        val error: Boolean = false,
        val refused: Int = 0,
        val counting: Boolean = false,
    ) : CountAsIncomeUiState
}

/** A warning line of the Count as income sheet, shown only when it applies (spec-I.md b4). */
sealed interface IncomeSheetLine {
    /**
     * "You added ₹85,000 of income by hand on 1 Nov. Count both?" (I 286): an income of the same amount was typed within
     * 3 days of this money in.
     *
     * @param amountMinor the typed income, in minor units of [currency].
     * @param currency its currency.
     * @param day the day it is dated.
     */
    data class TypedAlready(val amountMinor: Long, val currency: String, val day: LocalDate) : IncomeSheetLine

    /** "This looks like a refund." (I 287): its kept SMS says refund, reversal or cashback. */
    data object Refund : IncomeSheetLine

    /**
     * "This looks like money from your own account. Moving money is not income.": the payer's name holds the person's
     * first name.
     */
    data object OwnAccount : IncomeSheetLine

    /** "Read from an email, so it counts only when you choose." (I 295). */
    data object Email : IncomeSheetLine
}

/** Everything the person can do on the Count as income sheet. */
sealed interface CountAsIncomeEvent {
    /** A category chip was tapped. */
    data class CategoryChosen(val category: Category) : CountAsIncomeEvent

    /** The "Every time from <payer>" switch was turned [on] or off. */
    data class EveryTimeChanged(val on: Boolean) : CountAsIncomeEvent

    /** "Count as income". */
    data object Count : CountAsIncomeEvent

    /** "Cancel", Back, a tap on the scrim or a drag down: nothing is written. Handled by the caller. */
    data object Cancel : CountAsIncomeEvent
}

/** The pure rules of the Count as income sheet (spec-I.md b4), kept apart so each is tested alone. */
object CountAsIncomeRules {
    /**
     * Whether "Every time" starts on for [category]: Salary and Pocket money come again from the same payer; a gift,
     * interest and other income do not, and nothing chosen is off.
     */
    fun everyTimeFor(category: Category?): Boolean = category == Category.SALARY || category == Category.POCKET_MONEY

    /**
     * Whether [payer] looks like the person's own account: the name holds their first name ([firstName], from their
     * profile) as a whole word, whatever the case ("ARJUN SHARMA" for Arjun; never "Arjunan Stores"). False without a
     * payer or a first name of at least two letters.
     */
    fun looksLikeOwnAccount(payer: String?, firstName: String?): Boolean {
        val first = firstName?.trim()?.lowercase()?.takeIf { it.length >= 2 } ?: return false
        val words = payer?.lowercase()?.split(NOT_A_LETTER)?.filter { it.isNotEmpty() } ?: return false
        return first in words
    }

    private val NOT_A_LETTER = Regex("[^\\p{L}]+")
}
