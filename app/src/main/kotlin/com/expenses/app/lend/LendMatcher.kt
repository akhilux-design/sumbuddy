package com.expenses.app.lend

import android.content.Context
import com.expenses.app.data.model.Expense
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.groups.match.SettlementMatcher
import com.expenses.app.ingest.IngestResult
import com.expenses.app.ingest.NewPaymentsHook
import com.expenses.parser.Direction
import java.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Money in that may be a friend paying back a loan (spec b7; design/spec/screens/02-everyday 251): asks, never marks.
 * The last of the hooks after new SMS (`AppContainer.newPaymentsHooks`), so it sees only money in the settlement
 * matcher did not take; when a loan and a group balance could both be it, the matcher steps aside
 * ([LendRepository.mayMatch]) and the screen this notification opens asks which (B 35).
 *
 * For each new credit it posts "Was this Rahul paying you back?" (one friend, by name or amount) or "Was this a friend
 * paying you back?" (several) when all of these hold: money in, in rupees or a currency the person added, into an
 * account the person did not switch off, whose SMS is at most a day old ([SettlementMatcher.CREDIT_WINDOW]), while a
 * loan is open in its currency ([LendMath.suggest]; 1.0.0, spec-G.md R3 and edge case 13: a $50 money in asks about a
 * dollar loan; W8 review, BW8-3). It
 * works signed out. Money in an email reported first was asked about then, so it is not asked about again when the
 * bank's SMS or an app's alert takes it over ([IngestResult.takenOver]). It never writes a repayment and claims no payment. History scans do not run hooks, so older money
 * in is marked from its Expense detail. Nothing of the SMS is shown, kept or logged.
 *
 * @param notify posts the notification of a credit ([LendNotifications.post] in the app).
 */
class LendMatcher(
    private val expenses: ExpenseRepository,
    private val loans: LendRepository,
    private val clock: Clock,
    private val notify: (creditId: Long, notice: RepaidNotice) -> Unit,
) : NewPaymentsHook {
    /** The app's matcher: it posts through [LendNotifications]. */
    constructor(context: Context, expenses: ExpenseRepository, loans: LendRepository, clock: Clock) :
        this(expenses, loans, clock, { creditId, notice -> LendNotifications.post(context, creditId, notice) })

    override suspend fun onNewPayments(result: IngestResult): Set<Long> {
        for (credit in result.credits) {
            try {
                ask(credit)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The row went meanwhile, or the database failed: nothing is asked, and nothing is logged.
            }
        }
        return emptySet()
    }

    /** Posts the question about [credit] when it may be a friend paying back. */
    private suspend fun ask(credit: Expense) {
        // Rupees or an added currency: [LendRepository.suggestionFor] refuses any other, and matches in its currency.
        if (credit.direction != Direction.CREDIT) return
        val stored = expenses.observe(credit.id).first() ?: return
        if (stored.account?.tracked == false) return
        val at = credit.smsReceivedAt ?: credit.occurredAt
        if (at.isBefore(clock.instant().minus(SettlementMatcher.CREDIT_WINDOW))) return
        val notice = when (val suggestion = loans.suggestionFor(credit.id)) {
            RepaidSuggestion.None -> return
            is RepaidSuggestion.Several -> RepaidNotice.Several(stored.expense.amountMinor, credit.currency)
            is RepaidSuggestion.One -> {
                // The lent figure only, in the money in's currency (1.0.0, spec-E.md R6): never what is borrowed from them.
                val friend = loans.observePeople(LoanDirection.LENT, credit.currency).first()
                    .firstOrNull { it.person.id == suggestion.personId } ?: return
                when (suggestion.reason) {
                    MatchReason.SAME_NAME -> RepaidNotice.SameName(stored.expense.amountMinor, friend.shortName, friend.outMinor, credit.currency)
                    MatchReason.SAME_AMOUNT -> RepaidNotice.SameAmount(stored.expense.amountMinor, friend.shortName, credit.currency)
                }
            }
        }
        notify(credit.id, notice)
    }
}
