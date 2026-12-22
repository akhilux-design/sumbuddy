package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.groups.data.GroupDetail
import com.expenses.app.groups.match.CreditMatch
import com.expenses.app.groups.match.CreditMatching
import com.expenses.app.groups.match.OwingFriend
import com.expenses.app.lend.CreditFacts
import com.expenses.app.lend.CreditRepayment
import com.expenses.app.lend.LendMath
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LentPersonRow
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.OpenLoan
import com.expenses.app.lend.RepaidSuggestion
import com.expenses.app.lend.lendAvatarColors
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.components.AvatarColors
import com.expenses.app.ui.format.shortName
import com.expenses.app.ui.screens.settle.owedFor
import com.expenses.app.ui.state.keepForm
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Money received for a loan (design/spec/screens/03-getting-paid-back 77, 81 to 84, 87, 89, 90; spec b5, b6) for the
 * money in [creditId]: which loan it pays back, asked, never assumed (decision 11).
 *
 * It opens on the question that fits:
 * - nothing to mark (B 37) when the money in is gone, is not money in that is listed in rupees or a currency the person
 *   added, is a repayment already, or no loan is open in its currency;
 * - "What was this ₹1,200 from Rahul?" (B 35) when a friend may be paying back a loan and a group balance matches the
 *   same money (rupees only: groups are in rupees, spec-G.md decision 7) (the group's settlement matcher stepped aside, spec b7). "Paying back a loan" with Continue marks the
 *   loan suggested (or asks which, when several friends may be), "Settling up in Flat 302" opens the group's Money
 *   received ([RepaidMatchUiState.OpenGroup]);
 * - "Was this Rahul paying you back?" (B 31 to B 34) when one friend is suggested ([LendMath.suggest]), with the loan
 *   suggested for them and what "Yes, mark as repaid" would do to it;
 * - "Who paid you back?" (B 36) otherwise, and after "Another loan or person" (with the suggested loan chosen; Back
 *   returns to the question). "Mark as repaid" with no loan chosen says "Choose a loan." (B 38).
 *
 * Marking places the money as [LendRepository.repayFromCredit] does (the chosen loan, then the friend's other open
 * loans, oldest first) and ends in [RepaidMatchUiState.Marked]. "No, something else" changes nothing.
 *
 * Whether "Who paid you back?" is open over the question, the loan chosen there and the side chosen on B 35 are kept in
 * [savedState] while Android stops the app.
 *
 * @param expenses where the money in is read.
 * @param loans the open loans, the people and the marking.
 * @param clock for how long ago the money arrived.
 * @param savedState where the step and the choices are kept.
 * @param groupDetails the person's groups with their balances (`GroupsRepository.observeGroupDetails`; none signed out),
 * for B 35.
 * @param groupColors the avatar colours of the person's groups, so a group friend has the colour they have there.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RepaidMatchViewModel(
    private val creditId: Long,
    expenses: ExpenseRepository,
    private val loans: LendRepository,
    private val clock: Clock,
    savedState: SavedStateHandle = SavedStateHandle(),
    groupDetails: Flow<List<GroupDetail>> = flowOf(emptyList()),
    groupColors: Flow<AvatarColors> = flowOf(AvatarColors.None),
) : ViewModel() {
    /** What the screen adds to the data. */
    private data class Local(
        val choosing: Boolean = false,
        val side: RepaidSide = RepaidSide.LOAN,
        val chosenLoanId: Long? = null,
        val showError: Boolean = false,
        val refusedSubmits: Int = 0,
        val saving: Boolean = false,
        val done: RepaidMatchUiState? = null,
    )

    /**
     * Everything lent, read together; [borrowed] is true when the money in is a borrowed loan's (1.0.0, spec-E.md b11):
     * never asked "paying you back?". [added] are the currencies the person added (rupees among them).
     */
    private data class Lend(
        val open: List<OpenLoan>,
        val people: Map<Long, LentPersonRow>,
        val repaid: CreditRepayment?,
        val colors: Map<Long, AvatarColor>,
        val borrowed: Boolean = false,
        val added: Set<String> = setOf(Expense.INR),
    )

    private val local = MutableStateFlow(
        Local(
            choosing = savedState[CHOOSING_KEY] ?: false,
            side = savedState.get<String>(SIDE_KEY)?.let { name -> RepaidSide.entries.firstOrNull { it.name == name } } ?: RepaidSide.LOAN,
            chosenLoanId = savedState[CHOSEN_KEY],
        ),
    )

    init {
        savedState.keepForm(viewModelScope, local) { now ->
            this[CHOOSING_KEY] = now.choosing
            this[SIDE_KEY] = now.side.name
            this[CHOSEN_KEY] = now.chosenLoanId
        }
    }

    /** The last page shown, kept while the repayment is written (the money is then marked, which would end it). */
    private var lastShown: RepaidMatchUiState.Shown? = null

    private val colors = combine(loans.observePeopleByFirstLent(), groupColors) { people, groups -> lendAvatarColors(people, groups) }

    /** Lent loans in the money in's own currency only (1.0.0, spec-G.md R3; spec-E.md b11: never a borrowed one). */
    private val lend: Flow<Lend> = expenses.observe(creditId).map { it?.expense?.currency ?: Expense.INR }.distinctUntilChanged()
        .flatMapLatest { currency ->
            combine(
                loans.observeOpenLoans(LoanDirection.LENT, currency),
                loans.observePeople(LoanDirection.LENT, currency),
                loans.observeCreditRepayment(creditId),
                colors,
                combine(
                    loans.observeLoanOfPayment(creditId).map { it?.loan?.direction == LoanDirection.BORROWED }.distinctUntilChanged(),
                    // W8 review (BW8-3): money in of an added currency is asked about too, against its own loans.
                    loans.observeAddedCurrencies(),
                    ::Pair,
                ),
            ) { open, people, repaid, avatars, (borrowed, added) ->
                Lend(open, people.associateBy { it.person.id }, repaid, avatars, borrowed, added)
            }
        }

    /** The screen's state. */
    val state: StateFlow<RepaidMatchUiState> = combine(expenses.observe(creditId), lend, groupDetails, local) { row, lend, details, local ->
        when {
            local.done != null -> local.done
            local.saving -> lastShown ?: RepaidMatchUiState.Loading
            else -> shownOf(row, lend, details, local).also { if (it is RepaidMatchUiState.Shown) lastShown = it }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RepaidMatchUiState.Loading)

    /** Handles what the person did. Back and No are handled by the caller. */
    fun onEvent(event: RepaidMatchEvent) {
        val shown = lastShown
        when (event) {
            RepaidMatchEvent.Back, RepaidMatchEvent.No -> Unit
            RepaidMatchEvent.StepBack -> local.update { it.copy(choosing = false, showError = false) }
            RepaidMatchEvent.Yes -> (shown?.step as? RepaidStep.Question)?.let { mark(it.loan.loanId) }
            RepaidMatchEvent.AnotherLoan -> (shown?.step as? RepaidStep.Question)?.let { question ->
                local.update { it.copy(choosing = true, chosenLoanId = question.loan.loanId, showError = false) }
            }
            is RepaidMatchEvent.SidePicked -> local.update { it.copy(side = event.side) }
            RepaidMatchEvent.Continue -> continueWith(shown)
            is RepaidMatchEvent.LoanPicked -> local.update { it.copy(chosenLoanId = event.loanId, showError = false) }
            RepaidMatchEvent.MarkChosen -> markChosen(shown)
            RepaidMatchEvent.FriendLent -> friendLent(shown)
        }
    }

    /**
     * "Rahul lent me this" (1.0.0, spec-E.md E 111) on the question (B 31 to B 34) or on "What was this ₹1,200 from
     * Rahul?" (B 35): nothing is written; Borrowed from a friend opens with the friend named, or nobody. Only for money
     * in that can be marked as borrowed ([RepaidMatchUiState.Shown.canBorrow]): otherwise it is not offered, and the
     * lending question stays.
     */
    private fun friendLent(shown: RepaidMatchUiState.Shown?) {
        if (local.value.saving || local.value.done != null || shown == null || shown.canStepBack || !shown.canBorrow) return
        val personId = when (val step = shown.step) {
            is RepaidStep.Question -> step.loan.personId
            is RepaidStep.LoanOrGroup -> step.samePersonId
            is RepaidStep.Choose -> return
        }
        local.update { it.copy(done = RepaidMatchUiState.OpenBorrow(personId)) }
    }

    /** "Continue" on B 35: the group's Money received, the loan suggested, or Who paid you back? for several friends. */
    private fun continueWith(shown: RepaidMatchUiState.Shown?) {
        val step = shown?.step as? RepaidStep.LoanOrGroup ?: return
        val suggested = suggestedLoanId
        when {
            step.chosen == RepaidSide.GROUP -> local.update { it.copy(done = RepaidMatchUiState.OpenGroup) }
            suggested != null -> mark(suggested)
            else -> local.update { it.copy(choosing = true, chosenLoanId = null, showError = false) }
        }
    }

    /** "Mark as repaid" on B 36: the loan chosen, or "Choose a loan.". */
    private fun markChosen(shown: RepaidMatchUiState.Shown?) {
        val step = shown?.step as? RepaidStep.Choose ?: return
        val chosen = step.chosenLoanId
        if (chosen == null) {
            local.update { it.copy(showError = true, refusedSubmits = it.refusedSubmits + 1) }
        } else {
            mark(chosen)
        }
    }

    /** Marks the money in as paying back [loanId]; when nothing could be marked any more, the page shows it. */
    private fun mark(loanId: Long) {
        if (local.value.saving || local.value.done != null) return
        local.update { it.copy(saving = true) }
        viewModelScope.launch {
            val placed = loans.repayFromCredit(creditId, loanId)
            local.update { if (placed != null) it.copy(done = RepaidMatchUiState.Marked) else it.copy(saving = false) }
        }
    }

    /** The loan suggested by the last page built, for Continue on B 35. */
    private var suggestedLoanId: Long? = null

    private fun shownOf(row: ExpenseWithAccount?, lend: Lend, details: List<GroupDetail>, local: Local): RepaidMatchUiState {
        val credit = row?.expense
        if (credit == null || !LendMath.isRepayableCredit(credit, lend.added) || lend.repaid != null || lend.borrowed ||
            lend.open.isEmpty()
        ) {
            suggestedLoanId = null
            return RepaidMatchUiState.NothingToMark
        }
        val suggestion = LendMath.suggest(CreditFacts(credit.amountMinor, credit.counterparty, credit.counterpartyVpa, credit.paidWith), lend.open)
        val one = suggestion as? RepaidSuggestion.One
        suggestedLoanId = one?.loanId
        // Groups are in rupees (spec-G.md decision 7): a group balance is never what money in of another currency settles.
        val group = if (suggestion == RepaidSuggestion.None || credit.currency != Expense.INR) {
            null
        } else {
            groupFriend(credit, row.account, details)
        }
        val base: RepaidStep = when {
            group != null -> loanOrGroup(credit, suggestion, group, details, lend, local)
            one != null -> question(credit, one, lend)
            else -> choose(suggestion, lend, local)
        }
        val choosing = local.choosing && base !is RepaidStep.Choose
        // spec-E.md b3: the borrow action only where it can be done; a refund into a card or wallet cannot.
        val refusal = LendMath.whyNotBorrow(
            credit, row.account?.type, isRepayment = lend.repaid != null, isBorrowed = lend.borrowed, added = lend.added,
        )
        return RepaidMatchUiState.Shown(
            header = headerOf(row),
            step = if (choosing) choose(suggestion, lend, local) else base,
            canStepBack = choosing,
            saving = local.saving,
            refusedSubmits = local.refusedSubmits,
            canBorrow = refusal == null,
        )
    }

    /** "Was this Rahul paying you back?" with the loan suggested and what marking it would do (B 31 to B 34). */
    private fun question(credit: Expense, one: RepaidSuggestion.One, lend: Lend): RepaidStep.Question {
        val chosen = lend.open.first { it.loan.id == one.loanId }
        val friend = lend.people[one.personId]?.shortName ?: shortName(chosen.person.name)
        val allocation = LendMath.allocate(credit.amountMinor, one.loanId, lend.open)
        val dayOf = lend.open.associate { it.loan.id to it.loan.lentOn }
        val outcome = when {
            allocation.leftoverMinor > 0 -> RepaidOutcome.LeftOver(
                friend = friend,
                owedMinor = lend.open.filter { it.person.id == one.personId }.sumOf { it.outMinor },
                leftoverMinor = allocation.leftoverMinor,
            )
            allocation.parts.size > 1 -> RepaidOutcome.Spread(allocation.parts.map { PartFace(it.amountMinor, dayOf.getValue(it.loanId)) })
            allocation.placedMinor >= chosen.outMinor -> RepaidOutcome.InFull
            else -> RepaidOutcome.StillOut(chosen.outMinor - allocation.placedMinor)
        }
        return RepaidStep.Question(
            loan = LoanFace(
                loanId = chosen.loan.id,
                friend = friend,
                initial = initialOf(chosen.person.name),
                avatarColor = lend.colors[chosen.person.id] ?: AvatarColor.Green,
                amountMinor = chosen.loan.amountMinor,
                lentOn = chosen.loan.lentOn,
                outMinor = chosen.outMinor,
                personId = chosen.person.id,
            ),
            reason = one.reason,
            smsName = credit.counterparty?.trim()?.takeIf(String::isNotEmpty)
                ?: credit.counterpartyVpa?.trim()?.takeIf(String::isNotEmpty)
                ?: chosen.person.name,
            outcome = outcome,
        )
    }

    /** "What was this ₹1,200 from Rahul?": a loan or the group balance of [group] (B 35). */
    private fun loanOrGroup(
        credit: Expense,
        suggestion: RepaidSuggestion,
        group: OwingFriend,
        details: List<GroupDetail>,
        lend: Lend,
        local: Local,
    ): RepaidStep.LoanOrGroup {
        val people = suggestedPeople(suggestion)
        val one = suggestion as? RepaidSuggestion.One
        val loanFriend = one?.let { lend.people[it.personId]?.shortName }
        val loanPerson = one?.let { lend.people[it.personId]?.person }
        val groupName = shortName(group.name, details.flatMap { d -> d.members.map { it.member.name } }.distinct())
        val same = loanPerson != null && loanFriend != null &&
            (loanPerson.personKey == group.key || firstName(loanFriend).equals(firstName(groupName), ignoreCase = true))
        return RepaidStep.LoanOrGroup(
            sameFriend = loanFriend.takeIf { same },
            loanFriend = loanFriend,
            loanFriends = people.size,
            loanOwedMinor = lend.open.filter { it.person.id in people }.sumOf { it.outMinor },
            groupFriend = groupName,
            groupOwedMinor = credit.amountMinor,
            owedFor = owedFor(group),
            chosen = local.side,
            samePersonId = loanPerson?.id.takeIf { same },
        )
    }

    /**
     * "Who paid you back?" (B 36): every open loan, the suggested one first, then the suggested friends' other loans,
     * then the rest; each by friend, then oldest first.
     */
    private fun choose(suggestion: RepaidSuggestion, lend: Lend, local: Local): RepaidStep.Choose {
        val first = (suggestion as? RepaidSuggestion.One)?.loanId
        val people = suggestedPeople(suggestion)
        fun nameOf(loan: OpenLoan) = lend.people[loan.person.id]?.shortName ?: shortName(loan.person.name)
        val ordered = lend.open.sortedWith(
            compareBy<OpenLoan>(
                { if (it.loan.id == first) 0 else if (it.person.id in people) 1 else 2 },
                { nameOf(it).lowercase() },
                { it.loan.lentOn },
                { it.loan.id },
            ),
        )
        return RepaidStep.Choose(
            loans = ordered.map { LoanOption(it.loan.id, nameOf(it), it.loan.amountMinor, it.loan.lentOn, it.loan.note, it.outMinor) },
            chosenLoanId = local.chosenLoanId?.takeIf { id -> ordered.any { it.loan.id == id } },
            showError = local.showError,
        )
    }

    /** The friend a group balance says this money may be from, as the group's Money received finds them; else null. */
    private fun groupFriend(credit: Expense, account: Account?, details: List<GroupDetail>): OwingFriend? {
        if (account?.tracked == false) return null
        val friends = CreditMatching.owingFriends(details)
        return when (val match = CreditMatching.match(credit.amountMinor, credit.counterparty, credit.counterpartyVpa, friends)) {
            CreditMatch.None -> null
            is CreditMatch.Ask -> match.friend
            is CreditMatch.Clear -> match.friend
        }
    }

    private fun headerOf(row: ExpenseWithAccount): MoneyInHeader {
        val account = row.account
        val receivedAt = row.expense.smsReceivedAt ?: row.expense.occurredAt
        val minutes = Duration.between(receivedAt, clock.instant()).toMinutes().coerceAtLeast(0)
        val today = LocalDate.now(clock)
        return MoneyInHeader(
            amountMinor = row.expense.amountMinor,
            accountName = account?.displayName?.takeIf(String::isNotBlank) ?: account?.bank ?: account?.upiId,
            accountLast4 = account?.last4,
            minutesAgo = minutes,
            olderDay = receivedAt.atZone(clock.zone).toLocalDate().takeIf { minutes >= MINUTES_PER_DAY },
            today = today,
            currency = row.expense.currency,
            app = PaymentApps.of(row.expense.notificationApp),
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val MINUTES_PER_DAY = 24L * 60L

        const val CHOOSING_KEY = "repaid_choosing"
        const val SIDE_KEY = "repaid_side"
        const val CHOSEN_KEY = "repaid_chosen_loan"

        /** The friends [suggestion] names. */
        fun suggestedPeople(suggestion: RepaidSuggestion): Set<Long> = when (suggestion) {
            RepaidSuggestion.None -> emptySet()
            is RepaidSuggestion.One -> setOf(suggestion.personId)
            is RepaidSuggestion.Several -> suggestion.personIds.toSet()
        }

        fun firstName(name: String): String = name.trim().substringBefore(' ')
    }
}
