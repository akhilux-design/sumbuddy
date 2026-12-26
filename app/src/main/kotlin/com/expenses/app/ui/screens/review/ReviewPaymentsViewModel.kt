package com.expenses.app.ui.screens.review

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.CategoryTotal
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.payee
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.data.settings.ReviewSession
import com.expenses.app.data.settings.ReviewSessionDecision
import com.expenses.app.data.settings.ReviewSessionStore
import com.expenses.app.lend.BorrowedOpen
import com.expenses.app.lend.LendMath
import com.expenses.app.lend.PayBackFaces
import com.expenses.app.lend.LendRepository
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.screens.currency.keptInItsCurrency
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentTime
import com.expenses.app.ui.screens.payment.countedScope
import com.expenses.app.ui.state.keepForm
import com.expenses.parser.Direction
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Holds Review payments: the debits read from SMS that wait for a decision, oldest first, decided one at a time
 * (swipe or buttons) or all at once (Add all), with Undo of the last decision.
 *
 * A decided payment leaves the stack at once, before the database write ends, so the next card shows without a
 * flicker. Writes run one after the other, so a quick Undo always follows the decision it takes back.
 *
 * The decisions belong to a run kept in [session] (payment ids only, never SMS text) until All sorted's Done: a
 * screen opened again, also after Android stopped the app, carries on with the run, so "3 of 14", Undo and All sorted
 * count every payment of it. When the run is read back, each payment must still be as it was decided; one decided
 * elsewhere meanwhile drops out of the run (one that waits again is simply a card again).
 *
 * All sorted left another way than Done or Back (a notification or a link opens on a fresh stack, the app is swiped
 * away) leaves a finished run on disk. It is kept marked as sorted: the screen coming back to it (after Android stopped
 * the app) still offers Undo, but the next review that finds a payment not of the run waiting starts a new run.
 *
 * "Split it instead" puts the payment in the run's splits. Once it is split (Split it, then Split. Sorted.) it counts
 * as added, with the person's share in the total; while it still waits it is still a card. Undo here never takes a
 * split back (Undo on Split. Sorted. does), so Undo takes back the last Add or Ignore before it.
 *
 * A payment ignored here loses its SMS text at once; Undo brings it back to waiting without the text (see
 * docs/architecture.md).
 *
 * "Lent" (design/spec/screens/02-everyday 34) puts the payment in the run's lent payments and the caller opens Lent to
 * a friend. Once it is lent (Mark as lent) it is a decision of the run: the stack moves past it, All sorted counts it
 * as "Lent 1" (A 19), and Undo takes it back without asking ([LendRepository.deleteLoanOfPayment]), so it waits again.
 * While it still waits (Lent to a friend was left, or its Undo was tapped there) it is still a card. A lent decision
 * whose payment waits again (taken back elsewhere) leaves the run's decisions.
 *
 * 1.0.0 part E2 (S12; spec-E.md b6 to b9, E 113, E 123): a payment that can be paying back money
 * borrowed keeps the word "Lent", is named "Lent or paid back" to screen readers and shows its hint under the payee;
 * "Lent" then opens Lent or paid back ([ReviewPaymentsEvent.PayBack]), and the payment joins the run's lent payments the
 * same way. Once it is marked as paying back it is a decision of the run ("Paid back 1"), and Undo takes it back
 * without asking ([LendRepository.unmarkDebit]), so it waits again. Nothing is marked by itself (questions.md BW3-6).
 *
 * 1.0.0 part G (W9 review, BW9-1; spec-G.md b7): a run is of one currency, the one open when it was made, as the stack
 * is. When another currency is opened (on You, by a link) while the screen is kept, or the screen opens again in
 * another currency, the run ends: "N of M", Undo and All sorted count only this currency's payments, and Undo never
 * brings back a card of another currency. The payments decided stay as decided. The run ends as the other currency's
 * payments come, and the screen changes once all it shows is read in that currency: never a card, a Tag, a total or a
 * run of two currencies together. A card added or ignored in between (it flies out as any other), or Add all confirmed,
 * is written as tapped and is no decision of the new run ([decideLate]).
 *
 * "Edit details" opens the Edit payment sheet (v0.3.3 design 09) on a draft of the payee, category, scope, note and
 * "Do this every time". Save writes it in the same queue as the decisions, so an Add right after Save adds the edited
 * payment; it never decides the payment, and Undo never takes an edit back. The sheet closes by itself when its
 * payment stops waiting (added or ignored from its notification meanwhile).
 *
 * @param expenses the expenses.
 * @param clock gives today, the current month and the time zone.
 * @param session where the run is kept.
 * @param writeScope where the writes run: the app's scope, so leaving the screen never cuts a decision, an Undo or the
 * end of the run short.
 * @param savedState where an open Edit payment sheet is kept while Android stops the app in the background.
 * @param customCategories the person's own categories, for the card's category chip.
 * @param loans money lent to friends: Undo of a lent decision takes its loan back; 1.0.0, the borrowed loans open in
 * the open currency give each card its paying-back face, and Undo of a paid-back decision puts its payment back. Null
 * leaves "Lent" out of the footer.
 * @param openCurrency 1.0.0: the open currency (`SettingsRepository.openCurrency`; rupees until part G): the stack and
 * the month's total are in it.
 * @param initialCurrency 1.0.0: the open currency's code as already known when the screen opens
 * ([com.expenses.app.ui.format.LocalOpenCurrency]), so the loading frame has its Tag from the first frame ([currency]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReviewPaymentsViewModel(
    private val expenses: ExpenseRepository,
    private val clock: Clock,
    private val session: ReviewSessionStore,
    private val writeScope: CoroutineScope,
    savedState: SavedStateHandle = SavedStateHandle(),
    customCategories: Flow<List<CustomCategory>> = flowOf(emptyList()),
    private val loans: LendRepository? = null,
    openCurrency: Flow<OpenCurrency> = flowOf(OpenCurrency.Rupees),
    initialCurrency: String = Expense.INR,
) : ViewModel() {
    /** The open currency, read once per change. */
    private val open = openCurrency.distinctUntilChanged()

    /**
     * The open currency's code, for the Tag of the frames drawn before the stack is read (loading) and when nothing waits
     * (plan-1.0.md 2.7, G 215); [initialCurrency] until the settings say, so the bar never grows once they do. It is read
     * for as long as this ViewModel lives, so it is the one open now when the screen comes back.
     */
    val currency: StateFlow<String> = open.map { it.code }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialCurrency)

    private val local = MutableStateFlow(LocalState(edit = savedState.editDraft()))
    private val nextToken = AtomicLong()
    private val month: YearMonth = YearMonth.now(clock)

    /** The ids the database listed as waiting last time. */
    @Volatile private var lastWaitingIds: Set<Long> = emptySet()

    /**
     * Whether the run reached All sorted and the person has not decided, undone or split anything since; written with
     * the run. A payment that comes in while All sorted shows is a card on the screen, but does not open the run again.
     */
    @Volatile private var lastSorted = false

    /**
     * The payments that wait in the open currency, with it. The first list of another currency ends the run of the one
     * before ([followOpen]). Each new list ends the stay of the payments Undo brought back that it lists, and settles the
     * run's splits before the screen sees it, so a payment just split never shows as a card in between.
     */
    private val waiting: Flow<Waiting> = open.flatMapLatest { currency -> expenses.observeWaiting(currency).map { Waiting(currency, it) } }
        .onEach { (currency, list) ->
            followOpen(currency.code)
            val ids = list.mapTo(HashSet()) { it.expense.id }
            lastWaitingIds = ids
            local.update { it.pruneListed(ids).closeEditUnless(ids).lentWaitingAgain(ids) }
            settleSplits(ids)
            settleLent(ids)
        }

    /**
     * What is counted beside the stack in the open currency, with it: the month's total for All sorted and, 1.0.0 part E2
     * (S12), the borrowed loans for each card's paying-back face. A payment listed under rupees in a currency not added
     * cannot pay back (spec-E.md b13), so the open currency's loans are enough.
     */
    private val figures: Flow<Figures> = open.flatMapLatest { currency ->
        combine(
            expenses.observeMonthTotal(month, currency),
            loans?.observeBorrowedOpen(currency.code) ?: flowOf(BorrowedOpen()),
        ) { monthTotal, borrowed -> Figures(currency, monthTotal, borrowed) }
    }

    /**
     * The screen's state. The payments, the figures and the run each follow the open currency at their own moment: until
     * all three are in the same one, the last state, whole in the currency before, stays. Not once the screen was left,
     * though: opened again in another currency it is loading, never the run of the currency before, nor "nothing waiting",
     * which closes the screen ([keptInItsCurrency]; W14, CL-14).
     */
    val state: StateFlow<ReviewPaymentsUiState> = combine(waiting, figures, local, customCategories) { waiting, figures, _, custom ->
        // The run as it is now: what a new list settled in it ([waiting]) may still be on its way here, and the count would
        // leave out a payment just split ("2 of 2", then "3 of 3").
        val local = local.value
        if (waiting.currency != figures.currency || local.isOfAnotherCurrencyThan(waiting.currency.code)) {
            null
        } else {
            uiState(waiting, figures, local, custom)
        }
    }.filterNotNull()
        .stateIn(
            viewModelScope,
            keptInItsCurrency(open, STOP_TIMEOUT_MILLIS, closes = { state.value == ReviewPaymentsUiState.NothingWaiting }) {
                state.value.readIn
            },
            ReviewPaymentsUiState.Loading,
        )

    /** The payments on the stack now, oldest first, as last read, and the run they are of; see [onStack]. */
    @Volatile private var shown: Shown = Shown(run = 0, payments = emptyList())

    /** The payments last drawn of the run before [shown]'s; see [ofEndedRun]. */
    @Volatile private var shownBefore: Set<Long> = emptySet()

    init {
        writeScope.launch { session.exclusive { restore() } }
        savedState.keepForm(viewModelScope, local.map { it.edit }.distinctUntilChanged()) { draft ->
            set(EDIT_ID_KEY, draft?.id)
            set(EDIT_PAYEE_KEY, draft?.payee)
            set(EDIT_CATEGORY_KEY, draft?.let { CategoryChoice(it.category, it.customCategoryId).encode() })
            set(EDIT_SCOPE_KEY, draft?.scope?.name)
            set(EDIT_NOTE_KEY, draft?.note)
            set(EDIT_ALWAYS_KEY, draft?.alwaysThisCategory)
        }
    }

    /** Handles what the person did. Navigation (category, Split, Back, Done) is also handled by the caller. */
    fun onEvent(event: ReviewPaymentsEvent) {
        when (event) {
            // "Lent" is never a swipe or an Add or Ignore: it becomes a decision once the payment is lent (or, 1.0.0,
            // marked as paying back).
            is ReviewPaymentsEvent.Decide -> if (event.decision != ReviewDecision.Lent && event.decision != ReviewDecision.PaidBack) {
                val tapped = onStack().filter { it.expense.id == event.paymentId }
                if (tapped.isEmpty() && event.paymentId in ofEndedRun()) {
                    decideLate(event.decision, setOf(event.paymentId))
                } else {
                    decide(event.decision, tapped)
                }
            }
            ReviewPaymentsEvent.Undo -> undo()
            ReviewPaymentsEvent.OpenAddAll -> local.update { if (it.run == shown.run) it.copy(sheetOpen = true) else it }
            ReviewPaymentsEvent.CancelAddAll -> local.update { it.copy(sheetOpen = false) }
            // Only what the open sheet summed up, never the payments of a currency opened meanwhile: once those are drawn
            // the sheet is gone, and nothing is added.
            ReviewPaymentsEvent.ConfirmAddAll -> if (local.value.sheetOpen) {
                local.update { it.copy(sheetOpen = false) }
                decide(ReviewDecision.Add, onStack())
            } else if (shown.sheetOpen && shown.run != local.value.run) {
                decideLate(ReviewDecision.Add, ofEndedRun())
            }
            is ReviewPaymentsEvent.Split -> split(event.paymentId)
            is ReviewPaymentsEvent.Lend -> lend(event.paymentId)
            // 1.0.0 part E2 (S12): the caller opens Lent or paid back; the payment settles as lent or paid back.
            is ReviewPaymentsEvent.PayBack -> lend(event.paymentId)
            ReviewPaymentsEvent.Done -> end()
            is ReviewPaymentsEvent.OpenEdit -> openEdit(event.paymentId)
            is ReviewPaymentsEvent.EditPayee -> changeDraft { copy(payee = event.text) }
            is ReviewPaymentsEvent.EditCategory -> {
                val choice = CategoryChoice(event.category, event.customId)
                changeDraft { copy(category = choice.category, customCategoryId = choice.customId) }
            }
            is ReviewPaymentsEvent.EditScope -> changeDraft { copy(scope = event.scope) }
            is ReviewPaymentsEvent.EditNote -> changeDraft { copy(note = event.text) }
            is ReviewPaymentsEvent.EditAlways -> changeDraft { copy(alwaysThisCategory = event.on) }
            ReviewPaymentsEvent.SaveEdit -> saveEdit()
            ReviewPaymentsEvent.CancelEdit -> local.update { if (it.edit?.saving == true) it else it.copy(edit = null) }
            is ReviewPaymentsEvent.ChangeCategory,
            ReviewPaymentsEvent.EditMoreCategories,
            ReviewPaymentsEvent.Back,
            -> Unit
        }
    }

    /**
     * The payments on the stack drawn now; Add all takes these. None once their run ended (another currency's payments
     * came and are not drawn yet): a card tapped in that moment is not a decision of the new run, which would count it and
     * whose Undo would bring it back under the other currency ([ofEndedRun]).
     */
    private fun onStack(): List<ExpenseWithAccount> = shown.takeIf { it.run == local.value.run }?.payments.orEmpty()

    /**
     * The payments last drawn of the run another currency ended: the screen still shows its card until the new one's is
     * read, and for the frame it takes to draw that.
     */
    private fun ofEndedRun(): Set<Long> = if (shown.run == local.value.run) shownBefore else shown.ids

    /** Whether [paymentId] is one of [onStack]. */
    private fun isOnStack(paymentId: Long): Boolean = onStack().any { it.expense.id == paymentId }

    /** "Edit details": a draft of the payment's details as they are now. "Do this every time" starts off. */
    private fun openEdit(paymentId: Long) {
        val row = onStack().firstOrNull { it.expense.id == paymentId } ?: return
        val state = local.value
        if (!state.restored || state.ended || state.edit != null) return
        val draft = EditDraft(
            id = paymentId,
            payee = null,
            category = row.expense.category,
            scope = row.expense.scope,
            note = row.expense.note.orEmpty(),
            alwaysThisCategory = false,
            customCategoryId = row.customCategory?.id,
        )
        local.update { it.copy(edit = draft) }
    }

    /** Changes the open draft; nothing while it is being saved. */
    private fun changeDraft(change: EditDraft.() -> EditDraft) {
        local.update { state ->
            val draft = state.edit
            if (draft == null || draft.saving) state else state.copy(edit = draft.change())
        }
    }

    /**
     * Save on the sheet: written after the run's earlier writes, so it lands before a decision taken after it. The
     * sheet stays (Save off) until the write ends, then closes; a payment decided elsewhere meanwhile is left alone.
     */
    private fun saveEdit() {
        val state = local.value
        val draft = state.edit ?: return
        if (draft.saving || !state.restored || state.ended) return
        local.update { it.copy(edit = draft.copy(saving = true)) }
        write(counted = false) {
            try {
                expenses.editWaiting(
                    id = draft.id,
                    payee = draft.payee,
                    category = draft.category,
                    // The sheet offers no Count it in for a card bill payment: it is kept Just me, and so is its rule.
                    scope = countedScope(draft.category, draft.scope),
                    note = draft.note,
                    alwaysThisCategory = draft.alwaysThisCategory,
                    customCategoryId = draft.customCategoryId,
                )
            } finally {
                local.update { if (it.edit?.id == draft.id) it.copy(edit = null) else it }
            }
        }
    }

    private fun decide(decision: ReviewDecision, payments: List<ExpenseWithAccount>) {
        val state = local.value
        if (!state.restored || state.ended) return
        val hidden = state.hiddenIds
        val items = payments.filter { it.expense.id !in hidden }.map { DecidedPayment(it.withoutText()) }
        if (items.isEmpty()) return
        reopen()
        val token = nextToken.getAndIncrement()
        val ids = items.mapTo(HashSet()) { it.id }
        local.update {
            it.copy(
                decisions = it.decisions + Decision(token, decision, items),
                // Decided here after all: no longer a split of this run.
                splitIds = it.splitIds - ids,
                everDecided = true,
                pendingWrites = it.pendingWrites + 1,
                edit = it.edit?.takeIf { draft -> draft.id !in ids },
            )
        }
        write { writeDecision(token, decision, items) }
    }

    /**
     * Add or Ignore on a card of a run that just ended ([ofEndedRun]), or its Add all: the screen shows it done, so it is
     * written, as it would have been a moment before. It is no decision of the new run: not counted there, and Undo never
     * takes it back. One that no longer waits is left as it is.
     */
    private fun decideLate(decision: ReviewDecision, ids: Set<Long>) {
        if (local.value.ended) return
        write(counted = false) {
            if (decision == ReviewDecision.Add) expenses.addWaiting(ids) else expenses.ignoreWaiting(ids)
        }
    }

    private suspend fun writeDecision(token: Long, decision: ReviewDecision, items: List<DecidedPayment>) {
        val ids = items.map { it.id }
        val done = when (decision) {
            ReviewDecision.Add -> expenses.addWaiting(ids)
            ReviewDecision.Ignore -> expenses.ignoreWaiting(ids)
            // Never written here: the payment was lent on Lent to a friend, or (1.0.0) marked on Lent or paid back.
            ReviewDecision.Lent, ReviewDecision.PaidBack -> ids
        }.toSet()
        // A payment added, ignored or deleted elsewhere meanwhile is not this review's decision.
        if (done.size != items.size) {
            val gone = ids.filterNot { it in done }.toSet()
            local.update { state ->
                state.copy(
                    decisions = state.decisions.mapNotNull { d ->
                        if (d.token != token) d else d.copy(items = d.items.filter { it.id in done }).takeIf { it.items.isNotEmpty() }
                    },
                    comingBack = state.comingBack - gone,
                )
            }
        }
        save()
    }

    private fun undo() {
        val state = local.value
        if (state.ended) return
        val last = state.decisions.lastOrNull() ?: return
        // What the write finds is for this run only: a run ended meanwhile (another currency opened) is not given it.
        val run = state.run
        reopen()
        // The payments show again at once, before the write ends, so the screen never looks empty in between.
        local.update {
            it.copy(
                decisions = it.decisions.dropLast(1),
                // A lent (or paid-back) one is drawn as waiting again at once, so its card offers "Lent" again.
                comingBack = it.comingBack + last.items.associate { item ->
                    item.id to if (last.decision.setsAside()) item.payment.waitingAgain() else item.payment
                },
                backWritten = it.backWritten - last.items.map { item -> item.id }.toSet(),
                pendingWrites = it.pendingWrites + 1,
            )
        }
        if (last.decision == ReviewDecision.Lent) {
            write { undoLent(last.items.map { it.id }, run) }
            return
        }
        if (last.decision == ReviewDecision.PaidBack) {
            write { undoPaidBack(last.items.map { it.id }, run) }
            return
        }
        write {
            val ids = last.items.map { it.id }
            // A payment split since (from Expense detail) is not put back to waiting: that would leave its group
            // expense behind. It stays in the run as a split, which Undo never takes back.
            val split = ids.mapNotNull { id -> expenses.observe(id).first()?.takeIf { it.isSplit() } }
                .associate { it.expense.id to DecidedPayment(it.withoutText()) }
            val back = expenses.backToWaiting(ids - split.keys).toSet()
            val failed = ids.filterNot(back::contains).toSet()
            // From now on the next waiting list that names them ends their stay in comingBack. The list may already
            // have come while the write ran, so it is checked here too.
            local.update {
                if (it.run != run) {
                    it
                } else {
                    it.copy(
                        comingBack = it.comingBack - failed,
                        backWritten = it.backWritten + back,
                        splitIds = it.splitIds + (split.keys - it.splitIds.toSet()),
                        splitDone = it.splitDone + split,
                    ).pruneListed(lastWaitingIds)
                }
            }
            save()
        }
    }

    /**
     * Undo of a lent decision: each loan goes and its payment waits again (spec b3 5, no question). One whose loan is
     * already gone (Not lent elsewhere) is not brought back by this screen. Called while holding the run.
     */
    private suspend fun undoLent(ids: List<Long>, run: Int) {
        val back = ids.filterTo(HashSet()) { id -> loans?.deleteLoanOfPayment(id) == true }
        val failed = ids.filterNot(back::contains).toSet()
        local.update {
            if (it.run != run) it else it.copy(comingBack = it.comingBack - failed, backWritten = it.backWritten + back).pruneListed(lastWaitingIds)
        }
        save()
    }

    /**
     * 1.0.0 part E2 (S12, E 123): Undo of a paid-back decision, as "Not a repayment" without asking (spec-E.md b8 7, b9):
     * every part of each payment goes, with the lent loan made from its rest, and it waits again. One already taken back
     * elsewhere is not brought back by this screen. Called while holding the run.
     */
    private suspend fun undoPaidBack(ids: List<Long>, run: Int) {
        val back = ids.filterTo(HashSet()) { id -> loans?.unmarkDebit(id) == true }
        val failed = ids.filterNot(back::contains).toSet()
        local.update {
            if (it.run != run) it else it.copy(comingBack = it.comingBack - failed, backWritten = it.backWritten + back).pruneListed(lastWaitingIds)
        }
        save()
    }

    /** "Lent": the payment becomes one of the run's lent payments, a decision once it is lent. */
    private fun lend(paymentId: Long) {
        val state = local.value
        if (!state.restored || state.ended || paymentId in state.lentIds || !isOnStack(paymentId)) return
        reopen()
        local.update { it.copy(lentIds = it.lentIds + paymentId) }
        write(counted = false) { save() }
    }

    /**
     * Settles the run's lent payments when the waiting list [waitingIds] changes: one that waits is still a card; one
     * that is lent now (or, 1.0.0, marked as paying back money borrowed) becomes a decision of the run (the last one),
     * which Undo takes back; any other was decided elsewhere and leaves the run.
     */
    private suspend fun settleLent(waitingIds: Set<Long>) {
        val state = local.value
        if (!state.restored || state.lentIds.isEmpty()) return
        val lent = mutableListOf<Pair<ReviewDecision, DecidedPayment>>()
        val gone = HashSet<Long>()
        for (id in state.lentIds) {
            if (id in waitingIds) continue
            val row = expenses.observe(id).first()
            when {
                row == null -> gone += id
                row.expense.status == ExpenseStatus.DETECTED -> Unit
                row.stillAsDecided(ReviewDecision.Lent) -> lent += ReviewDecision.Lent to DecidedPayment(row.withoutText())
                row.stillAsDecided(ReviewDecision.PaidBack) -> lent += ReviewDecision.PaidBack to DecidedPayment(row.withoutText())
                else -> gone += id
            }
        }
        if (lent.isEmpty() && gone.isEmpty()) return
        val settled = gone + lent.map { it.second.id }
        reopen()
        local.update { now ->
            now.copy(
                lentIds = now.lentIds - settled,
                decisions = now.decisions + lent.filter { it.second.id in now.lentIds }.map { (decision, payment) ->
                    Decision(nextToken.getAndIncrement(), decision, listOf(payment))
                },
                everDecided = now.everDecided || lent.isNotEmpty(),
            )
        }
        writeScope.launch { session.exclusive { save() } }
    }

    /** "Split it instead": the payment becomes one of the run's splits, counted as added once it is split. */
    private fun split(paymentId: Long) {
        val state = local.value
        if (!state.restored || state.ended || paymentId in state.splitIds || !isOnStack(paymentId)) return
        reopen()
        local.update { it.copy(splitIds = it.splitIds + paymentId) }
        write(counted = false) { save() }
    }

    /** Done on All sorted: the run ends. Nothing of it is kept. */
    private fun end() {
        local.update { it.copy(ended = true, sheetOpen = false, edit = null) }
        write(counted = false) { session.clear() }
    }

    /**
     * Runs [block] in [writeScope], after the run's earlier writes, while it holds the run. A [counted] write was
     * added to [LocalState.pendingWrites] by the caller and is taken off it when it ends.
     */
    private fun write(counted: Boolean = true, block: suspend () -> Unit) {
        writeScope.launch {
            try {
                session.exclusive { block() }
            } finally {
                if (counted) local.update { it.copy(pendingWrites = it.pendingWrites - 1) }
            }
        }
    }

    /** Writes what this screen holds of the run to [session]; called while holding it. */
    private suspend fun save() {
        val state = local.value
        when {
            !state.restored -> Unit
            state.ended -> session.clear()
            else -> session.update { state.toSession(sorted = lastSorted) }
        }
    }

    /**
     * The payments listed are in [code] now (W9 review, BW9-1): a run of another currency ends here, as Done would end it but with
     * nothing to sum up. Its decisions stay in the database as made; the screen starts a run of [code] with nothing
     * decided, no Undo and no card of the other currency coming back. Before the run is read back nothing is done:
     * [restore] reads the open currency itself.
     */
    private fun followOpen(code: String) {
        if (!local.value.isOfAnotherCurrencyThan(code)) return
        lastSorted = false
        local.update { if (it.isOfAnotherCurrencyThan(code)) it.newRun(code) else it }
        writeScope.launch { session.exclusive { save() } }
    }

    /**
     * Reads the run back. A run that was sorted ends instead when a payment not of the run waits now (one of its
     * splits waiting again is still of it): this is a new review. Otherwise each decision keeps only the payments still
     * as it left them (an added one is added and not split, an ignored one is ignored); a payment split since becomes
     * one of the run's splits. Called while holding the run.
     */
    private suspend fun restore() {
        val run = session.session.first()
        val opened = open.first()
        val ofRun = run.splitIds.toSet() + run.lentIds
        // W9 review (BW9-1): a run made in another currency than the one open now ends (one kept before it, in rupees).
        if ((run.currency ?: Expense.INR) != opened.code ||
            (run.sorted && expenses.observeWaiting(opened).first().any { it.expense.id !in ofRun })
        ) {
            session.clear()
            local.update { it.copy(restored = true, currency = opened.code) }
            followOpen(open.first().code)
            return
        }
        lastSorted = run.sorted
        val decisions = mutableListOf<Decision>()
        val splitIds = run.splitIds.toMutableList()
        for (stored in run.decisions) {
            val decision = when {
                stored.lent -> ReviewDecision.Lent
                stored.paidBack -> ReviewDecision.PaidBack
                stored.added -> ReviewDecision.Add
                else -> ReviewDecision.Ignore
            }
            val items = stored.ids.mapNotNull { id ->
                val row = expenses.observe(id).first() ?: return@mapNotNull null
                when {
                    row.isSplit() -> {
                        if (id !in splitIds) splitIds += id
                        null
                    }
                    row.stillAsDecided(decision) -> DecidedPayment(row.withoutText())
                    else -> null
                }
            }
            if (items.isNotEmpty()) decisions += Decision(nextToken.getAndIncrement(), decision, items)
        }
        // Settled before the screen sees the run, so no split shows as missing in between.
        val (split, gone) = settle(splitIds, lastWaitingIds, known = emptyMap())
        local.update {
            val ids = (splitIds - gone) + (it.splitIds - splitIds.toSet())
            it.copy(
                restored = true,
                currency = opened.code,
                decisions = decisions + it.decisions,
                splitIds = ids,
                splitDone = split.filterKeys { id -> id in ids },
                everDecided = it.everDecided || decisions.isNotEmpty(),
                lentIds = (run.lentIds + it.lentIds).distinct(),
            )
        }
        save()
        // Lent while the screen was away (or before Android stopped the app): a decision now.
        settleLent(lastWaitingIds)
        // Another currency opened while the run was read back ends it now.
        followOpen(open.first().code)
    }

    /** Settles the run's splits against the database when the waiting list [waitingIds] changes; see [settle]. */
    private suspend fun settleSplits(waitingIds: Set<Long>) {
        val state = local.value
        if (!state.restored || state.splitIds.isEmpty()) return
        val (split, gone) = settle(state.splitIds, waitingIds, state.splitDone)
        val checked = state.splitIds.toSet()
        local.update { now ->
            val splitIds = now.splitIds - gone
            // Splits added meanwhile (an Undo that found a payment split) keep what they were given.
            val splitDone = now.splitDone.filterKeys { it !in checked } + split
            now.copy(splitIds = splitIds, splitDone = splitDone.filterKeys { it in splitIds })
        }
        if (gone.isNotEmpty()) writeScope.launch { session.exclusive { save() } }
    }

    /**
     * Where each of the run's splits [splitIds] stands: a payment that waits (in [waitingIds], or still DETECTED) is a
     * card; one that is split counts as added, with the share it has now ([known] holds those already read); any
     * other was decided elsewhere and leaves the run.
     *
     * @return the splits made, and the ids that leave the run.
     */
    private suspend fun settle(
        splitIds: List<Long>,
        waitingIds: Set<Long>,
        known: Map<Long, DecidedPayment>,
    ): Pair<Map<Long, DecidedPayment>, Set<Long>> {
        val split = HashMap<Long, DecidedPayment>()
        val gone = HashSet<Long>()
        for (id in splitIds) {
            if (id in waitingIds) continue
            known[id]?.let {
                split[id] = it
                continue
            }
            val row = expenses.observe(id).first()
            when {
                row == null -> gone += id
                row.expense.status == ExpenseStatus.DETECTED -> Unit
                row.isSplit() -> split[id] = DecidedPayment(row.withoutText())
                else -> gone += id
            }
        }
        return split to gone
    }

    private fun uiState(listed: Waiting, figures: Figures, local: LocalState, custom: List<CustomCategory>): ReviewPaymentsUiState {
        if (!local.restored) return ReviewPaymentsUiState.Loading
        val (opened, waiting) = listed
        val (_, monthTotal, borrowed) = figures
        val currency = opened.code
        val addedCurrencies = opened.added
        val hidden = local.hiddenIds
        val waitingIds = waiting.mapTo(HashSet()) { it.expense.id }
        val back = local.comingBack.values.filter { it.expense.id !in waitingIds }
        val visible = (waiting + back)
            .filter { it.expense.id !in hidden }
            .sortedWith(compareBy({ it.expense.occurredAt }, { it.expense.id }))
        if (shown.run != local.run) shownBefore = shown.ids
        shown = Shown(local.run, visible, local.sheetOpen)
        val added = local.decisions.filter { it.decision == ReviewDecision.Add }.flatMap { it.items } + local.splitDone.values
        val lentCount = local.decisions.filter { it.decision == ReviewDecision.Lent }.sumOf { it.items.size }
        val paidBackCount = local.decisions.filter { it.decision == ReviewDecision.PaidBack }.sumOf { it.items.size }
        val decided = local.decisions.sumOf { it.items.size } + local.splitDone.size
        val nothingStands = local.decisions.isEmpty() && local.splitDone.isEmpty()
        val top = visible.firstOrNull()
        val editing = local.edit?.let { draft ->
            visible.firstOrNull { it.expense.id == draft.id }?.let { draft.toEdit(it.toCard(borrowed, addedCurrencies), custom) }
        }
        val screen = when {
            top != null -> ReviewPaymentsUiState.Reviewing(
                card = top.toCard(borrowed, addedCurrencies),
                cardsBehind = (visible.size - 1).coerceAtMost(MAX_CARDS_BEHIND),
                position = decided + 1,
                total = decided + visible.size,
                canUndo = local.decisions.isNotEmpty(),
                addAll = if (local.sheetOpen) addAllSummary(visible, currency) else null,
                edit = editing,
                currency = currency,
            )
            // Nothing decided here stands (none yet, or each was taken back, or handled elsewhere at the same moment)
            // and nothing waits. While a write runs, the stack may still change: wait for it.
            nothingStands && local.everDecided && local.pendingWrites > 0 -> ReviewPaymentsUiState.Loading
            nothingStands -> ReviewPaymentsUiState.NothingWaiting
            else -> {
                // A card bill payment is added but not spent: it stays out of the amount, as it does of "so far".
                val (counted, cardBills) = added.partition { it.countsAsSpending }
                val decidedPayments = local.decisions.flatMap { it.items } + local.splitDone.values
                ReviewPaymentsUiState.Sorted(
                    addedCount = added.size,
                    addedMinor = counted.sumOf { it.spentMinor(currency) },
                    ignoredCount = decided - added.size - lentCount - paidBackCount,
                    month = month,
                    addedAllInMonth = counted.all { YearMonth.from(it.occurredAt.atZone(clock.zone)) == month },
                    monthTotalMinor = monthTotal,
                    canUndo = local.decisions.isNotEmpty(),
                    notCountedCount = cardBills.size,
                    lentCount = lentCount,
                    currency = currency,
                    // 1.0.0 W4 review (BW4-4): All sorted names the source only when every payment had it.
                    notificationCount = decidedPayments.count { it.payment.expense.notificationApp != null },
                    paidBackCount = paidBackCount,
                )
            }
        }
        if (screen is ReviewPaymentsUiState.Sorted) noteSorted()
        return screen
    }

    /**
     * The screen reached All sorted: the run is finished, and written so at once, so a run left there another way than
     * Done is known for finished when it is read back (see [restore]).
     */
    private fun noteSorted() {
        if (lastSorted) return
        lastSorted = true
        writeScope.launch { session.exclusive { save() } }
    }

    /**
     * The person acted on the stack (a decision, an Undo, "Split it instead"): the run is open again until All sorted
     * shows once more. Called before the change, so its write never marks the run finished by mistake.
     */
    private fun reopen() {
        lastSorted = false
    }

    /**
     * The Add all sheet for [payments], every card on the stack. Only the ones in the [open] currency are summed and
     * listed by category, as All sorted and the month count them ([DecidedPayment.spentMinor]): with rupees open, a
     * payment in a currency not added yet waits on the stack too, and is added, listed but never counted (spec-G.md b1).
     */
    private fun addAllSummary(payments: List<ExpenseWithAccount>, open: String): AddAllSummary {
        val (counted, other) = payments.partition { it.expense.currency == open }
        // The person's own categories are each a line of their own, after the built-in ones (a gone one is Other).
        val (own, builtIn) = counted.partition { it.customCategory != null }
        val byCategory = builtIn.groupBy { it.expense.category }
        val byOwn = own.groupBy { it.customCategory!! }.entries.sortedBy { it.key.id }
        return AddAllSummary(
            count = payments.size,
            totalMinor = counted.sumOf { it.expense.amountMinor },
            byCategory = Category.spending.mapNotNull { category ->
                byCategory[category]?.let { list ->
                    CategoryTotal(category, list.size, list.sumOf { it.expense.amountMinor })
                }
            } + byOwn.map { (custom, list) ->
                CategoryTotal(Category.OTHER, list.size, list.sumOf { it.expense.amountMinor }, custom)
            },
            otherCurrencyCount = other.size,
        )
    }

    private fun ExpenseWithAccount.toCard(borrowed: BorrowedOpen, added: Set<String>): ReviewCard = ReviewCard(
        id = expense.id,
        amountMinor = expense.amountMinor,
        payee = expense.payee,
        time = PaymentTime.of(expense.occurredAt, clock),
        account = PaymentAccount.from(account),
        paidWith = expense.paidWith,
        category = expense.category,
        scope = expense.scope,
        note = expense.note?.takeIf { it.isNotBlank() },
        custom = customCategory,
        // 1.0.0 part G5 (questions.md CL-2, CL-7): with the added currencies, as PayBackFaces reads them.
        lendable = loans != null && LendMath.canLend(expense, added),
        currency = expense.currency,
        app = PaymentApps.of(expense.notificationApp),
        // 1.0.0 part E2 (spec-E.md b6, b7, E 113).
        payBack = loans?.let { PayBackFaces.of(expense, borrowed, LocalDate.now(clock)) },
    )

    /**
     * The sheet for this draft, over [card]. A payee not typed yet is the payment's own. A category of the person's own
     * that is gone is its fallback, Other.
     */
    private fun EditDraft.toEdit(card: ReviewCard, custom: List<CustomCategory>): ReviewEdit = ReviewEdit(
        card = card,
        payee = payee ?: card.payee.orEmpty(),
        category = category,
        scope = scope,
        note = note,
        alwaysThisCategory = alwaysThisCategory,
        saving = saving,
        custom = customCategoryId?.let { id -> custom.firstOrNull { it.id == id } },
    )

    /** This payment as it is once its loan is taken back: waiting. */
    private fun ExpenseWithAccount.waitingAgain(): ExpenseWithAccount = copy(expense = expense.copy(status = ExpenseStatus.DETECTED))

    /** The payment as this screen keeps it: without the SMS text (an ignored payment's text is gone for good). */
    private fun ExpenseWithAccount.withoutText(): ExpenseWithAccount = copy(expense = expense.copy(originalMessage = null))

    /** A payment of the person's split in a group: added, linked to a group expense, counting their share. */
    private fun ExpenseWithAccount.isSplit(): Boolean =
        expense.status == ExpenseStatus.ADDED && expense.groupExpenseId != null

    /** Whether this payment read from SMS is still as [decision] left it. */
    private fun ExpenseWithAccount.stillAsDecided(decision: ReviewDecision): Boolean =
        expense.source == ExpenseSource.SMS &&
            expense.direction == Direction.DEBIT &&
            expense.status == when (decision) {
                ReviewDecision.Add -> ExpenseStatus.ADDED
                ReviewDecision.Ignore -> ExpenseStatus.IGNORED
                ReviewDecision.Lent -> ExpenseStatus.LENT
                ReviewDecision.PaidBack -> ExpenseStatus.GAVE_BACK
            }

    /** 1.0.0 (S12): a decision that sets the payment aside (lent, or paying back money borrowed): Undo makes it wait again. */
    private fun ReviewDecision.setsAside(): Boolean = this == ReviewDecision.Lent || this == ReviewDecision.PaidBack

    /** The [payments] that wait with [currency] open, oldest first. */
    private data class Waiting(val currency: OpenCurrency, val payments: List<ExpenseWithAccount>)

    /** What the month counts as spent in [currency], and the borrowed loans open in it. */
    private data class Figures(val currency: OpenCurrency, val monthTotal: Long, val borrowed: BorrowedOpen)

    /** The payments a state drew, the run ([LocalState.run]) it drew, and whether its Add all sheet was open. */
    private class Shown(val run: Int, val payments: List<ExpenseWithAccount>, val sheetOpen: Boolean = false) {
        val ids: Set<Long> get() = payments.mapTo(HashSet()) { it.expense.id }
    }

    /** One payment decided in this run, as it was on the stack: enough to undo it and to sum up what was added. */
    private data class DecidedPayment(val payment: ExpenseWithAccount) {
        val id: Long get() = payment.expense.id
        val occurredAt: Instant get() = payment.expense.occurredAt

        /** False for a card bill payment: it is listed, never spent ([Category.countsAsSpending]). */
        val countsAsSpending: Boolean get() = payment.expense.category.countsAsSpending

        /** What it adds to the person's spending: their share of a payment in [open], as the month's total counts it. */
        fun spentMinor(open: String): Long = if (payment.expense.currency == open) payment.expense.myShareMinor else 0
    }

    /** One decision: a swipe or button (one payment), Add all (every payment then waiting), or one payment lent. */
    private data class Decision(val token: Long, val decision: ReviewDecision, val items: List<DecidedPayment>)

    /**
     * The open Edit payment sheet's choices, for the payment [id].
     *
     * @param payee the "Paid to" typed, or null while it is untouched (the payment keeps its own, also when the SMS
     * gave only a UPI ID).
     */
    private data class EditDraft(
        val id: Long,
        val payee: String?,
        val category: Category,
        val scope: ExpenseScope,
        val note: String,
        val alwaysThisCategory: Boolean,
        val saving: Boolean = false,
        val customCategoryId: Long? = null,
    )

    /** The draft kept in [SavedStateHandle] by [init], or null when no sheet was open. */
    private fun SavedStateHandle.editDraft(): EditDraft? {
        val id = get<Long>(EDIT_ID_KEY) ?: return null
        val choice = CategoryChoice.decode(get<String>(EDIT_CATEGORY_KEY)) ?: return null
        val scope = ExpenseScope.entries.firstOrNull { it.name == get<String>(EDIT_SCOPE_KEY) } ?: return null
        return EditDraft(
            id = id,
            payee = get<String>(EDIT_PAYEE_KEY),
            category = choice.category,
            customCategoryId = choice.customId,
            scope = scope,
            note = get<String>(EDIT_NOTE_KEY).orEmpty(),
            alwaysThisCategory = get<Boolean>(EDIT_ALWAYS_KEY) ?: false,
        )
    }

    /**
     * What only this screen holds.
     *
     * @param restored whether the run kept on disk has been read back; until then the screen shows Loading.
     * @param ended whether Done ended the run.
     * @param decisions the Add and Ignore decisions of the run, the last one last.
     * @param splitIds the payments of the run whose "Split it instead" was tapped, in that order.
     * @param splitDone those of [splitIds] that are split now, counted as added.
     * @param sheetOpen whether the Add all sheet is open.
     * @param everDecided whether anything was decided in the run, so a stack emptied by Undo is not taken as nothing
     * waiting.
     * @param comingBack payments put back to waiting by Undo, shown until the database lists them again. They hold no
     * SMS text: the stack's rows are shown, never their original message.
     * @param backWritten the ids of [comingBack] whose Undo write has ended: the first waiting list that names one of
     * them drops it from [comingBack], so a payment later decided elsewhere does not come back as a stale card.
     * @param pendingWrites decisions and undos whose database write has not ended yet.
     * @param edit the open Edit payment sheet, or null.
     * @param lentIds the payments of the run whose "Lent" was tapped and that are not lent yet, in that order.
     * @param run counts the runs this screen held (W9 review, BW9-1): one more each time another currency ends one.
     * @param currency the currency of the run (W9 review, BW9-1); null until the run kept on disk is read back
     * ([restore]), which decides it. Another currency's payments end the run afterwards ([followOpen]).
     */
    private data class LocalState(
        val restored: Boolean = false,
        val ended: Boolean = false,
        val decisions: List<Decision> = emptyList(),
        val splitIds: List<Long> = emptyList(),
        val splitDone: Map<Long, DecidedPayment> = emptyMap(),
        val sheetOpen: Boolean = false,
        val everDecided: Boolean = false,
        val comingBack: Map<Long, ExpenseWithAccount> = emptyMap(),
        val backWritten: Set<Long> = emptySet(),
        val pendingWrites: Int = 0,
        val edit: EditDraft? = null,
        val lentIds: List<Long> = emptyList(),
        val run: Int = 0,
        val currency: String? = null,
    ) {
        /**
         * A new run in currency [code] (W9 review, BW9-1): nothing decided, split, lent or coming back, no sheet open;
         * whether the run was read back, Done and the writes still running stay. [run] tells it from the one before, so a
         * write of that one that ends later does not give this one what it found.
         */
        fun newRun(code: String): LocalState =
            LocalState(restored = restored, ended = ended, pendingWrites = pendingWrites, run = run + 1, currency = code)

        /** Whether the run was read back and is of another currency than [code]. */
        fun isOfAnotherCurrencyThan(code: String): Boolean = currency != null && currency != code

        val hiddenIds: Set<Long>
            get() = decisions.flatMapTo(HashSet()) { d -> d.items.map { it.id } }.apply { addAll(splitDone.keys) }

        /** Without the payments of [comingBack] that the database lists as waiting again, [waitingIds]. */
        fun pruneListed(waitingIds: Set<Long>): LocalState {
            val listed = backWritten.filterTo(HashSet()) { it in waitingIds }
            return if (listed.isEmpty()) this else copy(comingBack = comingBack - listed, backWritten = backWritten - listed)
        }

        /**
         * Without the open sheet when its payment is no longer waiting: not in [waitingIds] (the database's list) nor
         * coming back by Undo. It was added, ignored or deleted elsewhere.
         */
        fun closeEditUnless(waitingIds: Set<Long>): LocalState {
            val id = edit?.id ?: return this
            return if (id in waitingIds || id in comingBack) this else copy(edit = null)
        }

        /**
         * Without the lent (and, 1.0.0, paid-back) decisions whose payment the database lists as waiting again,
         * [waitingIds]: its loan was taken back elsewhere (Undo on Lent, Not lent; Undo on Paid back, Not a repayment),
         * so it is a card again, still one of the run's lent payments.
         * A payment this screen's own Undo brings back is no longer in a decision.
         */
        fun lentWaitingAgain(waitingIds: Set<Long>): LocalState {
            val again = decisions.filter { it.decision == ReviewDecision.Lent || it.decision == ReviewDecision.PaidBack }
                .flatMap { it.items }
                .map { it.id }
                .filter { it in waitingIds }
            if (again.isEmpty()) return this
            return copy(
                decisions = decisions.mapNotNull { d ->
                    if (d.decision != ReviewDecision.Lent && d.decision != ReviewDecision.PaidBack) {
                        d
                    } else {
                        d.copy(items = d.items.filter { it.id !in again }).takeIf { it.items.isNotEmpty() }
                    }
                },
                lentIds = lentIds + again.filter { it !in lentIds },
            )
        }

        /**
         * The run as [ReviewSessionStore] keeps it: ids only, whether All sorted was showing ([sorted]) and the currency it
         * is in.
         */
        fun toSession(sorted: Boolean): ReviewSession = ReviewSession(
            decisions = decisions.map { d ->
                ReviewSessionDecision(
                    added = d.decision == ReviewDecision.Add,
                    ids = d.items.map { it.id },
                    lent = d.decision == ReviewDecision.Lent,
                    paidBack = d.decision == ReviewDecision.PaidBack,
                )
            },
            splitIds = splitIds,
            sorted = sorted,
            lentIds = lentIds,
            // A run with nothing in it is the empty run whatever is open: no currency to keep.
            currency = currency.takeIf { decisions.isNotEmpty() || splitIds.isNotEmpty() || lentIds.isNotEmpty() || sorted },
        )
    }

    private companion object {
        /** The design draws at most two plain cards behind the top one. */
        const val MAX_CARDS_BEHIND = 2

        /** How long the reads stay active after the screen stops watching, so a rotation does not restart them. */
        const val STOP_TIMEOUT_MILLIS = 5_000L

        const val EDIT_ID_KEY = "edit_id"
        const val EDIT_PAYEE_KEY = "edit_payee"
        const val EDIT_CATEGORY_KEY = "edit_category"
        const val EDIT_SCOPE_KEY = "edit_scope"
        const val EDIT_NOTE_KEY = "edit_note"
        const val EDIT_ALWAYS_KEY = "edit_always"
    }
}
