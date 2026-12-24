package com.expenses.app.ui.screens.settle

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.groups.data.GroupDetail
import com.expenses.app.groups.data.GroupKind
import com.expenses.app.groups.data.GroupsRepository
import com.expenses.app.groups.match.CreditMatch
import com.expenses.app.groups.match.CreditMatching
import com.expenses.app.groups.match.OwingFriend
import com.expenses.app.groups.match.SettlementMatcher
import com.expenses.app.groups.match.observeGroupDetails
import com.expenses.app.notify.PaymentApp
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.format.shortName
import com.expenses.parser.Direction
import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the friend's balance on Money received is for. */
sealed interface OwedFor {
    /** One named group: "owes you for Flat 302". */
    data class Group(val name: String) : OwedFor

    /** A direct split: "owes you". */
    data object Direct : OwedFor

    /** Several groups: "owes you for 2 groups". */
    data class Several(val count: Int) : OwedFor
}

/** What Money received (design 03-getting-paid-back/02-payment-match) shows. */
sealed interface PaymentMatchUiState {
    /** The payment and the groups are being read. */
    data object Loading : PaymentMatchUiState

    /** The payment is gone, is not money in, is used by a loan already, or no longer matches what a friend owes. */
    data object Gone : PaymentMatchUiState

    /**
     * "Yes, clear it" was done: the caller opens All square for [memberId] in [groupId] (the largest transfer).
     *
     * @param amountMinor what arrived, in paise.
     * @param app 1.0.0 (W4 review, BW4-3): the package of the listed app the money was read from, for All square's
     * words; null for an SMS.
     */
    data class Cleared(val groupId: String, val memberId: String, val amountMinor: Long, val app: String? = null) : PaymentMatchUiState

    /**
     * Money in that may be a friend paying back.
     *
     * @param amountMinor what arrived, in paise.
     * @param accountName the account it arrived in (its name, else its bank), or null.
     * @param accountLast4 the account's last digits, or null.
     * @param minutesAgo how long ago it arrived, in whole minutes.
     * @param friendName the friend it may be.
     * @param owedFor what they owe for.
     * @param owedMinor what they owe, in paise (the same as [amountMinor]).
     * @param friendAvatar the friend's colour, the same on every screen (`MemberBalance.avatar`).
     * @param app 1.0.0 part A (W4 review, BW4-1): the listed app whose notification the money was read from, or null for
     * an SMS: the Tag reads "From a notification" and the line names the app.
     * @param payerName the name (else the UPI ID) the message printed when it names the friend clearly
     * ([CreditMatch.Clear]: asked because a loan is open with them, or because it came by email): the reason row is
     * "Same name" with it. Null when the name was unclear ([CreditMatch.Ask]): "Same amount", as drawn.
     */
    @Immutable
    data class Shown(
        val amountMinor: Long,
        val accountName: String?,
        val accountLast4: String?,
        val minutesAgo: Long,
        val friendName: String,
        val owedFor: OwedFor,
        val owedMinor: Long,
        val friendAvatar: AvatarColor,
        val app: PaymentApp? = null,
        val payerName: String? = null,
    ) : PaymentMatchUiState {
        /** The friend's initial for the avatar. */
        val friendInitial: String get() = initialOf(friendName)
    }
}

/** Everything the person can do on Money received. */
sealed interface PaymentMatchEvent {
    /** Back. */
    data object Back : PaymentMatchEvent

    /** "Yes, clear it". */
    data object Yes : PaymentMatchEvent

    /** "No, something else": leaves; no balance changes. */
    data object No : PaymentMatchEvent
}

/**
 * Money received for the money-in payment [creditId]: "Was this Rahul paying you back?". The friend is found again
 * the way the settlement matcher found them ([CreditMatching]). "Yes, clear it" records one settlement per group they
 * owe in (matched from the SMS, so confirmed at once) and opens All square. 1.0.0 part I
 * (build/keep/v1.0.0/spec-I.md b10): the money in then stops being income if it was counted, and leaves Home's question
 * list ([forgetIncomeAsk], `SettingsRepository.removeIncomeAsk` in the app).
 *
 * @param usedByLoan whether a loan uses the money in already: a friend paid a loan back with it, or the person borrowed
 * it (`LendRepository.observeUsesMoneyIn` in the app; W14 review, BW14a-2). Then there is nothing to ask, and nothing is
 * settled: the friend did not settle up with it. After "Not borrowed" or "Not a repayment" the question stands again.
 */
class PaymentMatchViewModel(
    private val creditId: Long,
    private val groups: GroupsRepository,
    private val expenses: ExpenseRepository,
    private val clock: Clock,
    private val forgetIncomeAsk: suspend (Long) -> Unit = {},
    usedByLoan: Flow<Boolean> = flowOf(false),
) : ViewModel() {
    private val cleared = MutableStateFlow<PaymentMatchUiState.Cleared?>(null)

    /** True while "Yes, clear it" writes: the balance closes first, and the screen keeps showing it until done. */
    private val clearing = MutableStateFlow(false)
    private var lastShown: PaymentMatchUiState.Shown? = null
    private var current: Pair<Expense, OwingFriend>? = null

    /** The screen's state. */
    val state: StateFlow<PaymentMatchUiState> =
        combine(expenses.observe(creditId), groups.observeGroupDetails(), usedByLoan, cleared, clearing) { row, details, used, done, writing ->
            when {
                done != null -> done
                writing -> lastShown ?: PaymentMatchUiState.Loading
                else -> shownOf(row.takeUnless { used }, details).also { if (it is PaymentMatchUiState.Shown) lastShown = it }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), PaymentMatchUiState.Loading)

    /** Handles what the person did. The caller leaves the page on Back and No. */
    fun onEvent(event: PaymentMatchEvent) {
        when (event) {
            PaymentMatchEvent.Yes -> clear()
            // Kept for the bank's SMS of money an email reported first: it does not settle what the person said no to
            // (W14 review, BW14a-13). The page is left meanwhile, so the write is not stopped with it.
            PaymentMatchEvent.No -> viewModelScope.launch { withContext(NonCancellable) { expenses.answerNotPaidBack(creditId) } }
            PaymentMatchEvent.Back -> Unit
        }
    }

    private fun shownOf(row: ExpenseWithAccount?, details: List<GroupDetail>): PaymentMatchUiState {
        val credit = row?.expense
        // Money into an account the person switched off is not the app's business: an older "Was this ... ?" opens nothing.
        if (credit == null || credit.direction != Direction.CREDIT || credit.currency != Expense.INR || row.account?.tracked == false) {
            current = null
            return PaymentMatchUiState.Gone
        }
        val friends = CreditMatching.owingFriends(details)
        val match = CreditMatching.match(credit.amountMinor, credit.counterparty, credit.counterpartyVpa, friends)
        val friend = when (match) {
            CreditMatch.None -> null
            is CreditMatch.Ask -> match.friend
            is CreditMatch.Clear -> match.friend
        }
        if (friend == null) {
            current = null
            return PaymentMatchUiState.Gone
        }
        // The colour of the friend's place in the group they owe most in: the same as on its Group page and on Groups.
        val avatar = details.firstOrNull { it.group.id == friend.largest.groupId }
            ?.members?.firstOrNull { it.member.id == friend.largest.memberId }?.avatar
        if (avatar == null) {
            current = null
            return PaymentMatchUiState.Gone
        }
        current = credit to friend
        val account = row.account
        val receivedAt = credit.smsReceivedAt ?: credit.occurredAt
        return PaymentMatchUiState.Shown(
            amountMinor = credit.amountMinor,
            accountName = account?.displayName?.takeIf(String::isNotBlank) ?: account?.bank ?: account?.upiId,
            accountLast4 = account?.last4,
            minutesAgo = Duration.between(receivedAt, clock.instant()).toMinutes().coerceAtLeast(0),
            friendName = shortName(friend.name, details.flatMap { d -> d.members.map { it.member.name } }.distinct()),
            owedFor = owedFor(friend),
            owedMinor = friend.totalMinor,
            friendAvatar = avatar,
            app = PaymentApps.of(credit.notificationApp),
            payerName = if (match is CreditMatch.Clear) payerNameOf(credit, friend) else null,
        )
    }

    /** The name the message printed, else its UPI ID, else (named by the UPI ID the friend has) the friend's name. */
    private fun payerNameOf(credit: Expense, friend: OwingFriend): String =
        credit.counterparty?.trim()?.takeIf(String::isNotEmpty)
            ?: credit.counterpartyVpa?.trim()?.takeIf(String::isNotEmpty)
            ?: friend.name

    private fun clear() {
        if (clearing.value || cleared.value != null) return
        val (credit, friend) = current ?: return
        clearing.value = true
        viewModelScope.launch {
            try {
                // A loan took it a moment ago: the page says so, and nothing is settled.
                if (expenses.isMoneyInOfALoan(creditId)) return@launch
                // 1.0.0 part I (spec-I.md b10): money in that clears a balance is never income, and is not asked about.
                val settled = SettlementMatcher.settleCredit(groups, friend, credit, clock.zone, expenses, forgetIncomeAsk)
                val largest = settled.maxByOrNull { it.amountMinor }
                if (largest != null) {
                    cleared.value = PaymentMatchUiState.Cleared(
                        largest.groupId,
                        largest.memberId,
                        credit.amountMinor,
                        app = PaymentApps.of(credit.notificationApp)?.packageName,
                    )
                }
            } finally {
                clearing.value = false
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/** What [friend] owes the person for: one named group, a direct split, or several groups. */
internal fun owedFor(friend: OwingFriend): OwedFor {
    val single = friend.transfers.singleOrNull() ?: return OwedFor.Several(friend.transfers.size)
    return if (single.groupKind == GroupKind.GROUP) OwedFor.Group(single.groupName) else OwedFor.Direct
}
