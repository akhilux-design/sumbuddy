package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Immutable
import com.expenses.app.data.model.Expense
import com.expenses.app.lend.LoanStatus
import com.expenses.app.lend.MatchReason
import com.expenses.app.notify.PaymentApp
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.screens.settle.OwedFor
import java.time.LocalDate

/** What Money received for a loan (design/spec/screens/03-getting-paid-back 77, 81 to 84, 87, 89, 90) shows. */
sealed interface RepaidMatchUiState {
    /** The money in and the loans are being read. */
    data object Loading : RepaidMatchUiState

    /** Nothing to mark (B 37): the money in is gone or is not rupee money in, no loan is open, or it is marked already. */
    data object NothingToMark : RepaidMatchUiState

    /** The money in was marked as a repayment: the caller opens Paid back (result) in this screen's place. */
    data object Marked : RepaidMatchUiState

    /** "Settling up in Flat 302" was chosen (B 35): the caller opens the group's Money received in this screen's place. */
    data object OpenGroup : RepaidMatchUiState

    /**
     * 1.0.0 (spec-E.md b11, E 111): "Rahul lent me this" was tapped. Nothing is written; the caller takes the notification
     * away and opens Borrowed from a friend for this money in, in this screen's place.
     *
     * @param personId the friend to start with ([com.expenses.app.lend.LendPerson.id]), or null for "A friend lent me
     * this".
     */
    data class OpenBorrow(val personId: Long?) : RepaidMatchUiState

    /**
     * The money in and the step the person is on.
     *
     * @param header the money in at the top.
     * @param step the question asked.
     * @param canStepBack true when Back returns to the question before (Who paid you back? opened from it), not out.
     * @param saving true while the repayment is written.
     * @param refusedSubmits how many times "Mark as repaid" was refused with no loan chosen; each one plays the reject
     * haptic.
     * @param canBorrow 1.0.0 (spec-E.md b3, E 111): true when this money in can be marked as borrowed
     * ([com.expenses.app.lend.LendMath.whyNotBorrow] gives null), so "Rahul lent me this" is offered; false for money
     * into a credit card or a wallet, or paid by card or wallet (a refund).
     */
    @Immutable
    data class Shown(
        val header: MoneyInHeader,
        val step: RepaidStep,
        val canStepBack: Boolean = false,
        val saving: Boolean = false,
        val refusedSubmits: Int = 0,
        val canBorrow: Boolean = true,
    ) : RepaidMatchUiState
}

/**
 * The money in at the top of Money received: "From SMS", "+₹2,000", "HDFC Bank ••4521 · just now"; for money read from a
 * notification "From a notification" and the app (1.0.0 W4 review, BW4-1).
 *
 * @param amountMinor what arrived, in paise.
 * @param accountName the account it arrived in (its name, else its bank), or null.
 * @param accountLast4 the account's last digits, or null.
 * @param minutesAgo how long ago it arrived, in whole minutes.
 * @param olderDay the day it arrived when that is more than a day ago (said in place of "N hours ago"), else null.
 * @param today the day today, for [olderDay]'s year.
 * @param currency 1.0.0: the money in's currency, the one of every loan this screen offers (spec-G.md R3).
 * @param app 1.0.0 part A (W4 review, BW4-1): the listed app whose notification the money was read from, or null for
 * an SMS. The reason rows then speak of the notification, not the SMS.
 */
@Immutable
data class MoneyInHeader(
    val amountMinor: Long,
    val accountName: String?,
    val accountLast4: String?,
    val minutesAgo: Long,
    val olderDay: LocalDate? = null,
    val today: LocalDate,
    val currency: String = Expense.INR,
    val app: PaymentApp? = null,
)

/** The question Money received asks. */
@Immutable
sealed interface RepaidStep {
    /**
     * "Was this Rahul paying you back?" (B 31 to B 34): one friend is suggested, with one of their loans.
     *
     * @param loan the loan suggested.
     * @param reason why the friend was suggested: "Same name" or "Same amount".
     * @param smsName the name (else the UPI ID) the message prints, for "The SMS says it came from Rahul Menon." (or
     * "The Google Pay notification says…", [MoneyInHeader.app]).
     * @param outcome what "Yes, mark as repaid" would do.
     */
    data class Question(val loan: LoanFace, val reason: MatchReason, val smsName: String, val outcome: RepaidOutcome) : RepaidStep

    /**
     * "What was this ₹1,200 from Rahul?" (B 35): a loan and a group balance could both be it.
     *
     * @param sameFriend the friend's short name when the loan suggested and the group balance are the same friend's,
     * else null ("What was this ₹1,200?", not drawn).
     * @param loanFriend the short name of the one friend a loan is suggested for, or null when several may be.
     * @param loanFriends how many friends a loan is suggested for.
     * @param loanOwedMinor what they still owe of what was lent, in all.
     * @param groupFriend the short name of the friend who owes the person in groups.
     * @param groupOwedMinor what they owe there.
     * @param owedFor where they owe it: a group, a direct split or several groups.
     * @param chosen the card chosen; the loan to start with.
     * @param samePersonId 1.0.0 (E 111): the friend [sameFriend] names, for "Rahul lent me this"; null when no one friend
     * is named ("A friend lent me this").
     */
    data class LoanOrGroup(
        val sameFriend: String?,
        val loanFriend: String?,
        val loanFriends: Int,
        val loanOwedMinor: Long,
        val groupFriend: String,
        val groupOwedMinor: Long,
        val owedFor: OwedFor,
        val chosen: RepaidSide,
        val samePersonId: Long? = null,
    ) : RepaidStep

    /**
     * "Who paid you back?" (B 36, B 38): one card per open loan.
     *
     * @param loans the open loans: the suggested one first, then its friend's others, then by friend and oldest first.
     * @param chosenLoanId the loan chosen, or null.
     * @param showError true after "Mark as repaid" with no loan chosen: "Choose a loan.".
     */
    data class Choose(val loans: List<LoanOption>, val chosenLoanId: Long?, val showError: Boolean = false) : RepaidStep
}

/** The two cards of B 35. */
enum class RepaidSide {
    /** "Paying back a loan". */
    LOAN,

    /** "Settling up in Flat 302". */
    GROUP,
}

/**
 * The loan suggested on B 31: "Rahul" / "₹5,000 lent on 12 Nov" / "+₹5,000" (what is still out on it).
 *
 * @param loanId the loan.
 * @param friend the friend's short name.
 * @param initial the letter in the avatar.
 * @param avatarColor the avatar's colour.
 * @param amountMinor the loan.
 * @param lentOn the day it was lent.
 * @param outMinor what is still out on it.
 * @param personId 1.0.0 (E 111): the friend ([com.expenses.app.lend.LendPerson.id]), for "Rahul lent me this".
 */
@Immutable
data class LoanFace(
    val loanId: Long,
    val friend: String,
    val initial: String,
    val avatarColor: AvatarColor,
    val amountMinor: Long,
    val lentOn: LocalDate,
    val outMinor: Long,
    val personId: Long,
)

/**
 * One card of "Who paid you back?" (B 36): "Rahul · ₹5,000" / "12 Nov · Bike repair · ₹5,000 still out".
 *
 * @param loanId the loan.
 * @param friend the friend's short name.
 * @param amountMinor the loan.
 * @param lentOn the day it was lent.
 * @param note the loan's note, or null.
 * @param outMinor what is still out on it.
 */
@Immutable
data class LoanOption(
    val loanId: Long,
    val friend: String,
    val amountMinor: Long,
    val lentOn: LocalDate,
    val note: String?,
    val outMinor: Long,
)

/** A part of money placed on a loan: "₹1,000 goes to the loan of 14 Nov". */
@Immutable
data class PartFace(val amountMinor: Long, val lentOn: LocalDate)

/** What "Yes, mark as repaid" would do to the loan suggested (B 31 to B 34): its pill and the line under it. */
@Immutable
sealed interface RepaidOutcome {
    /** What the loan becomes. */
    val status: LoanStatus

    /** Part of the loan comes back: "₹3,000 of this loan will still be out." (B 31). */
    data class StillOut(val outAfterMinor: Long) : RepaidOutcome {
        override val status: LoanStatus get() = LoanStatus.PART_REPAID
    }

    /** Exactly what is out comes back: "This repays the loan in full." (B 32). */
    data object InFull : RepaidOutcome {
        override val status: LoanStatus get() = LoanStatus.REPAID
    }

    /** More than the loan: "₹5,000 repays the loan of 12 Nov. ₹1,000 goes to the loan of 14 Nov." (B 33). */
    data class Spread(val parts: List<PartFace>) : RepaidOutcome {
        override val status: LoanStatus get() = LoanStatus.REPAID
    }

    /** More than the friend owes: "Rahul owed ₹6,500. The other ₹500 stays as money in." (B 34). */
    data class LeftOver(val friend: String, val owedMinor: Long, val leftoverMinor: Long) : RepaidOutcome {
        override val status: LoanStatus get() = LoanStatus.REPAID
    }
}

/** Everything the person can do on Money received for a loan. */
sealed interface RepaidMatchEvent {
    /** The back arrow or the system Back. Handled by the caller ([StepBack] when the state says it can). */
    data object Back : RepaidMatchEvent

    /** Back on "Who paid you back?" opened from the question before: that question again. */
    data object StepBack : RepaidMatchEvent

    /** "Yes, mark as repaid" (B 31 to B 34). */
    data object Yes : RepaidMatchEvent

    /** "No, something else": leaves and changes nothing. Handled by the caller. */
    data object No : RepaidMatchEvent

    /** "Another loan or person": Who paid you back? with the suggested loan chosen. */
    data object AnotherLoan : RepaidMatchEvent

    /** A card of B 35 was tapped. */
    data class SidePicked(val side: RepaidSide) : RepaidMatchEvent

    /** "Continue" on B 35. */
    data object Continue : RepaidMatchEvent

    /** A loan's card was tapped (B 36). */
    data class LoanPicked(val loanId: Long) : RepaidMatchEvent

    /** "Mark as repaid" on B 36. */
    data object MarkChosen : RepaidMatchEvent

    /** 1.0.0 (E 111): "Rahul lent me this" (or "A friend lent me this"), on B 31 to B 35. */
    data object FriendLent : RepaidMatchEvent
}
