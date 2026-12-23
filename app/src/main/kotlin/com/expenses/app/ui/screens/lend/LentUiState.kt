package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Immutable
import com.expenses.app.data.model.Expense
import com.expenses.app.lend.LoanDirection
import com.expenses.app.ui.components.AvatarColor
import java.time.LocalDate

/** Which people the Lent screen lists (C 54 to C 56). It opens on [Open]. */
enum class LentFilter {
    /** People who still owe something, most first. */
    Open,

    /** People who paid everything back, latest repaid first. */
    Repaid,

    /** Everyone: open people first, then repaid. */
    All,
}

/**
 * What the Lent screen (design/spec/screens/03-getting-paid-back 33, 35 to 37, 39 to 41) shows; 1.0.0 part E3 (S13a), the
 * section "Lent and borrowed" with its two sides (build/keep/v1.0.0/spec-E.md E 128 to E 132): the Lent side is 0.4.0's
 * screen word for word, the Borrowed side its mirror.
 */
@Immutable
sealed interface LentUiState {
    /** 1.0.0: the currency what is shown was read in (an ISO 4217 code), or null while loading. */
    val readIn: String? get() = null

    /** The loans are being read (C 59): a placeholder card, two tiles and three rows. */
    data object Loading : LentUiState

    /**
     * Nothing was ever lent (C 58) or, 1.0.0, borrowed (E 132) in the open currency: the empty card with "Add a loan";
     * no totals, chips or caption.
     *
     * @param side the side shown.
     * @param currency the open currency nothing was found in (an ISO 4217 code).
     */
    data class Empty(val side: LoanDirection = LoanDirection.LENT, val currency: String = Expense.INR) : LentUiState {
        override val readIn: String get() = currency
    }

    /**
     * The totals, the chips and the people of [filter].
     *
     * @param stillOutMinor what is still to come back from everyone ("STILL TO COME BACK"); 0 turns the card grey with
     * "everyone has paid you back" (C 57). Borrowed: what is still to give back ("STILL TO GIVE BACK", E 129, E 131).
     * @param openPeople how many people still owe something ("from 2 people"); Borrowed, how many are still to be given
     * something back ("to 2 people").
     * @param onlyOpenName the short name of the one person who still owes, so the card says "from Rahul"; null when it
     * is not exactly one. Borrowed: "to Sneha".
     * @param lentInAllMinor every loan ever made, repaid ones too ("LENT IN ALL"; Borrowed, "BORROWED", owner BW6-7).
     * @param gotBackMinor every repayment ("GOT BACK"; Borrowed, "GAVE BACK").
     * @param filter the chosen chip.
     * @param open the people of [filter] who still owe, most first; empty on Repaid. Borrowed: the people still to be
     * given something back.
     * @param repaid the people of [filter] who paid everything back, latest repaid first; empty on Open. Borrowed: the
     * people given everything back.
     * @param today today, for the years of the days the rows name.
     * @param currency 1.0.0: the open currency every amount here is in (an ISO 4217 code).
     * @param side 1.0.0 part E3: the side shown, which words the card, the tiles, the labels and the rows.
     */
    @Immutable
    data class Shown(
        val stillOutMinor: Long,
        val openPeople: Int,
        val onlyOpenName: String?,
        val lentInAllMinor: Long,
        val gotBackMinor: Long,
        val filter: LentFilter,
        val open: List<LentRow>,
        val repaid: List<LentRow>,
        val today: LocalDate,
        val currency: String = Expense.INR,
        val side: LoanDirection = LoanDirection.LENT,
    ) : LentUiState {
        override val readIn: String get() = currency

        /** True when the chosen chip lists nobody: Open says "Nothing still out", Repaid "Nobody has repaid yet". */
        val nobody: Boolean get() = open.isEmpty() && repaid.isEmpty()
    }
}

/**
 * One person on the Lent screen: a Balance Row with what they still owe (Owes you, "+₹4,500") or ₹0 (Settled), and
 * in words how many loans and what came back ("2 loans · ₹2,000 back", "1 loan · not repaid", "1 loan · repaid on 1
 * Nov").
 *
 * @param personId who, for their page.
 * @param name their short name.
 * @param initial the letter in the avatar.
 * @param avatarColor the avatar's colour (spec b9).
 * @param loanCount how many loans they have.
 * @param backMinor what they paid back in all.
 * @param outMinor what they still owe; 0 once everything is back.
 * @param repaidOn the day of their last repayment once [outMinor] is 0, else null.
 */
@Immutable
data class LentRow(
    val personId: Long,
    val name: String,
    val initial: String,
    val avatarColor: AvatarColor,
    val loanCount: Int,
    val backMinor: Long,
    val outMinor: Long,
    val repaidOn: LocalDate?,
)

/** Everything the person can do on the Lent screen. */
sealed interface LentEvent {
    /** The back button. Handled by the caller. */
    data object Back : LentEvent

    /** A chip: list the people of [filter]. */
    data class Filter(val filter: LentFilter) : LentEvent

    /** A person's row: open their page. Handled by the caller. */
    data class OpenPerson(val personId: Long) : LentEvent

    /**
     * "Add" in the top bar or "Add a loan" on the empty card: open Add a loan (C 73) with the side shown chosen (1.0.0,
     * E 142). Handled by the caller.
     */
    data object AddLoan : LentEvent

    /** 1.0.0 part E3 (E 128, E 129): the Lent | Borrowed toggle: show [side], in place. */
    data class Side(val side: LoanDirection) : LentEvent
}
