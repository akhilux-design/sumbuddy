package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.cardbill.CardBillDetail
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.category.IncomeRules
import com.expenses.app.data.income.IncomeBefore
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.payee
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.groups.data.GroupExpenseWithShares
import com.expenses.app.groups.data.GroupText
import com.expenses.app.groups.data.GroupsRepository
import com.expenses.app.groups.data.SplitLabel
import com.expenses.app.groups.data.SplitRule
import com.expenses.app.lend.BorrowRefusal
import com.expenses.app.lend.CreditRepayment
import com.expenses.app.lend.DebitRepayment
import com.expenses.app.lend.IncomeRefusal
import com.expenses.app.lend.LendMath
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDetail
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PayBackFace
import com.expenses.app.lend.PayBackFaces
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.screens.currency.CurrencyCatalog
import com.expenses.app.ui.screens.currency.KeepApartAsk
import com.expenses.app.ui.state.keepForm
import com.expenses.app.ui.time.UNDO_BAR_MILLIS
import com.expenses.parser.Direction
import com.expenses.parser.MoneyInKind
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Expense detail for [expenseId]: shows the expense, lets the person change its category, "Paid to", note and scope
 * (and the amount of an expense typed in by hand), and delete it from its month. In edit mode every change, the
 * category included, is kept in the form until Save changes; Cancel and Back drop them all. Deleting marks it IGNORED, so the
 * same SMS is never offered again and the month total drops at once.
 *
 * A split payment (design 02-everyday/47; docs/server.md 9.4) shows its group and the person's share in place of Just
 * me or Family, and has no "Split this expense". Its category and "Paid to" (what it was for) are the group
 * expense's, so changing them edits the group expense, which then updates this row; the note stays the person's own.
 * Its amount and scope cannot be changed here. Delete asks "Delete Swiggy from Flat 302?" and deletes the group
 * expense for everyone first, then the person's own payment as usual (a friend's expense, mirrored here, simply goes).
 *
 * @param expenseId the expense shown.
 * @param expenses where the expense is read and changed.
 * @param groups the split this expense is part of, its rule, and the group expense edits and deletes go through.
 * @param clock for today's date and the time zone.
 * @param savedState where an unsaved edit is kept while Android stops the app in the background.
 * @param billPaidBy the card bill a Card bill payment pays (`CardBillReader.observeBillPaidBy`, D27), or null.
 * @param customCategories the person's own categories (`CustomCategoryRepository.observeAll`).
 * @param undoTimeout how long "5 payments moved" offers Undo, in milliseconds, read at each move; null for no time
 * limit (TalkBack on: `undoBarMillis`).
 * @param sleep waits that long; tests replace it.
 * @param loans money lent to friends (0.4.0): the loan of a lent payment (A 14) and "Not lent" (A 15), and for money in
 * "Mark as repaid" (B 41), what it paid back and "Not a repayment" (B 42, B 43); null leaves lending out.
 *
 * Lent to a friend (design/spec/screens/02-everyday 08, 62, 263, 266): an added or ignored payment of the person's own
 * that can be lent offers "Lent to a friend" (the caller opens Lent to a friend). A lent payment shows its loan in
 * place of its category and who it counts for, cannot be edited, and offers "Not lent", which asks first and then puts
 * the payment back as it was before (waiting, added or ignored), removing the loan and its repayments.
 *
 * Money in paid back (design/spec/screens/02-everyday 269 to 272): listed money in, in rupees or a currency the person
 * added, that is no repayment yet offers "Mark as repaid" while a lent loan is open in its currency (the caller opens
 * Money received for a loan; plan-1.0.md 2.4; W8 review, BW8-3). Money in that is a
 * repayment shows "Rahul paid you back" after who it counts for, and offers "Not a repayment", which asks first and
 * then makes it plain money in again (every part of it goes; the loans follow).
 *
 * Money in borrowed (1.0.0, build/keep/v1.0.0/spec-E.md b3, b4, E 100, E 101, E 109, E 110): money in that can be marked
 * as borrowed ([LendRepository.borrowRefusalFor] gives no reason) offers "Borrowed from a friend" (the caller opens
 * Borrowed from a friend). Money in marked as borrowed shows "Borrowed from Sneha" after who it counts for, is never
 * offered "Mark as repaid", and offers "Not borrowed", which asks first and then deletes the loan; the money in stays.
 *
 * Paying back money borrowed (1.0.0 part E2, S12; spec-E.md b6, b9, E 121, E 122): an added or ignored payment that can
 * be paying back offers "Lent or paid back" in place of "Lent to a friend" (the caller opens Lent or paid back). A
 * payment marked as paying back shows what it paid in place of its category and who it counts for, cannot be edited,
 * and offers "Not a repayment", which asks first and then puts it back as it was ([LendRepository.unmarkDebit]).
 *
 * Change the others too (v0.3.3 76 to 78; flow lane 05, suggestion 3): when the person changes the category of a
 * payment (on Choose category, or with Save changes) and older payments of their own to the same payee are in another
 * category, "Change the others too?" asks whether to move them as well ([SamePayeeOffer]). Only the person's own added
 * debits count ([ExpenseRepository.olderToSamePayee]); for Card bill a split stays where it is, as a card bill is never
 * split. "Move all" moves them at once, a split through its group expense, and shows "5 payments moved" at the top
 * with Undo, which puts each one back in its own old category. The bar goes when its time is up, when Edit is tapped
 * and when the screen is left ([onLeft]). "Only this one" changes nothing else. No question when nothing else would
 * move, for money in, a friend's expense mirrored here or a payment with no payee.
 *
 * A kept photo (1.0.0 part F4, S15; spec-F.md b10, F 176): while the expense names one and [keptPhoto] finds its file,
 * the page shows it, and Delete says it goes too; the photo card opens the photo (the caller). The file is looked up
 * again only when the name changes.
 *
 * @param keptPhoto the kept photo of a file name, or null when its file is gone (`PhotoFiles.kept`, off the main thread).
 *
 * Other currencies (1.0.0 part G, S18; spec-G.md b9, b10; G 220 to G 225, G 227, H 245): the added currencies come from
 * [currencies]. A payment in a currency not added says it is not counted and offers "Add US dollars", which asks "Keep US
 * dollars apart?" first and then adds and opens it ([addCurrency]); until then it cannot be lent. A rupee payment that
 * can be moved ([ExpenseRepository.canMove]) offers "Moved to US dollars" while another currency is added (with more,
 * "Moved to another currency" opens "Moved to which currency?"); a moved one says so and offers "Not moved".
 *
 * @param currencies the added currencies, rupees among them; by default what lending reads, or rupees alone.
 * @param addCurrency adds a currency and opens it (`CurrencyRepository.add`); false when it could not.
 * @param fromPhoneIn how many payments in a currency were read from the phone (`CurrencyRepository.observeUse`), for
 * "Keep US dollars apart?" (G 192).
 *
 * Income (1.0.0 part I, S21; build/keep/v1.0.0/spec-I.md b1, b4; I 283, I 288 to I 294): plain money in that can be
 * counted ([ExpenseRepository.incomeRefusal] gives no reason) shows the "Count as income" card, which opens the Count
 * as income sheet (the caller); the sheet's answer comes back as [ExpenseDetailEvent.IncomeCounted] and shows "Counted
 * as income" with Undo. Money in the one rule counts ([ExpenseRepository.observeIsIncome], in its own currency while
 * that is added) is shown as income: why it counts ([IncomeReason]), "Not income" (asks first; with its switch on, the
 * payer is never counted or asked about by itself again), "Delete income" (today's Delete: it becomes IGNORED and keeps
 * its category, so "Count it again" counts it again), and an Edit that offers the five income categories only. An
 * income is never offered "Mark as repaid" or "Borrowed from a friend": counted comes first, "Not income" is the way
 * back. Money in with an income category that the rule does not count (linked, deleted, its currency not added) keeps
 * the page of its state. The bars go as "5 payments moved" does.
 *
 * @param hintOf what the bank's words say stored money in is, read again in memory from its kept SMS
 * (`MoneyInHints.of`, off the main thread); never stored or logged.
 * @param payerOf the payer that SMS names, read again the same way (`MoneyInHints.payer`): the payer rules are looked up
 * and kept under that name too, so they hold for the payer's later money when the person changed "From" (W10 review,
 * BW10-7).
 * @param askAgain puts money in back on Home's question list with the time it arrived (`SettingsRepository.addIncomeAsk`):
 * Undo of a count that took it off the list.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseDetailViewModel(
    private val expenseId: Long,
    private val expenses: ExpenseRepository,
    private val groups: GroupsRepository,
    private val clock: Clock,
    savedState: SavedStateHandle,
    billPaidBy: (expenseId: Long) -> Flow<CardBillDetail?> = { flowOf(null) },
    private val customCategories: Flow<List<CustomCategory>> = flowOf(emptyList()),
    private val undoTimeout: () -> Long? = { UNDO_BAR_MILLIS },
    private val sleep: suspend (Long) -> Unit = { delay(it) },
    private val loans: LendRepository? = null,
    private val keptPhoto: suspend (String) -> File? = { null },
    currencies: Flow<Set<String>>? = null,
    private val addCurrency: suspend (String) -> Boolean = { false },
    private val fromPhoneIn: suspend (String) -> Int = { 0 },
    private val hintOf: suspend (Expense) -> MoneyInKind? = { null },
    private val payerOf: suspend (Expense) -> String? = { null },
    private val askAgain: suspend (expenseId: Long, arrivedAt: Instant) -> Unit = { _, _ -> },
) : ViewModel() {
    /** What the screen adds to the stored expense. */
    private data class Local(
        val edit: ExpenseEdit? = null,
        val confirmingDelete: Boolean = false,
        val removed: Boolean = false,
        val offer: Offer? = null,
        val moved: Moved? = null,
        val confirmingNotLent: Boolean = false,
        val confirmingNotRepayment: Boolean = false,
        val confirmingNotBorrowed: Boolean = false,
        val confirmingNotGaveBack: Boolean = false,
        val choosingMoveTo: Boolean = false,
        val addingCurrency: KeepApartAsk? = null,
        val incomeBar: IncomeBarShown? = null,
        val notIncomeStop: Boolean? = null,
    )

    /**
     * 1.0.0 part I: "Counted as income" ([counted]) or "Not counted as income" as shown: what the action changed, for
     * Undo. [serial] tells two bars apart.
     */
    private data class IncomeBarShown(val before: IncomeBefore, val counted: Boolean, val serial: Int)

    /** 1.0.0 part I: what the income rules say about this row, read together. */
    private data class IncomeFacts(val counts: Boolean, val reason: IncomeReason?, val refusal: IncomeRefusal?)

    /**
     * "Change the others too?" as asked: the payee, the category they would move to, the one this payment was moved
     * from, and the category each older payment is in now.
     */
    private data class Offer(
        val payee: String,
        val target: CategoryChoice,
        val from: CategoryChoice,
        val others: Map<Long, CategoryChoice>,
    )

    /** "5 payments moved": where they went and each one's old category, for Undo. [serial] tells two bars apart. */
    private data class Moved(val target: CategoryChoice, val undo: Map<Long, CategoryChoice>, val serial: Int)

    /** The split of a linked row as stored now, and its merchant's rule. */
    private data class Linked(val label: SplitLabel, val rule: SplitRule?)

    private val local = MutableStateFlow(Local(edit = restoreEdit(savedState)))

    /** Moves and their Undo write one after the other, so a quick Undo always follows the move it takes back. */
    private val writes = Mutex()

    /** Ends "5 payments moved" when its time is up; null while no bar is timed. */
    private var undoTimer: Job? = null

    /** Counts the bars shown, so a timer only ends its own. */
    private var bars = 0

    /** 1.0.0 part I: ends the income bar when its time is up; null while none is timed. */
    private var incomeTimer: Job? = null

    init {
        savedState.keepForm(viewModelScope, local) { current ->
            val edit = current.edit
            set(EDITING_KEY, edit != null)
            if (edit != null) {
                set(AMOUNT_KEY, edit.amountText)
                set(PAYEE_KEY, edit.payee)
                set(NOTE_KEY, edit.note)
                set(SCOPE_KEY, edit.scope.name)
                set(CATEGORY_KEY, edit.choice.encode())
            }
        }
    }

    private val row = expenses.observe(expenseId)

    /** The split of this row, while it is linked to a group expense that is on this phone. */
    private val linked: Flow<Linked?> = row
        .map { it?.expense?.let { e -> Triple(e.groupExpenseId, e.counterparty, e.source) } }
        .distinctUntilChanged()
        .flatMapLatest { key ->
            val groupExpenseId = key?.first ?: return@flatMapLatest flowOf(null)
            // A friend's expense mirrored here is never one of the person's own merchants.
            val rule = if (key.third == ExpenseSource.GROUP) flowOf(null) else groups.splitRuleFor(key.second)
            combine(groups.observeSplitLabel(groupExpenseId), rule) { label, kept -> label?.let { Linked(it, kept) } }
        }

    /** The loan of this payment while it is lent; null otherwise. */
    private val loan: Flow<LoanDetail?> = loans?.observeLoanOfPayment(expenseId) ?: flowOf(null)

    /** What this money in paid back, while it is a repayment (B 42); null otherwise. */
    private val repaid: Flow<CreditRepayment?> = loans?.observeCreditRepayment(expenseId) ?: flowOf(null)

    /**
     * Whether this row can be marked as paying back a lent loan, for "Mark as repaid" on money in (B 41; 1.0.0, spec-E.md
     * b11: lent only): money in listed in rupees or a currency the person added ([LendMath.isRepayableCredit]) while a lent
     * loan is open in its own currency (spec-G.md R3). Before the W8 review it was rupees only (BW8-3).
     */
    private val repayable: Flow<Boolean> = loans?.let { lending ->
        val openInItsCurrency = row.map { it?.expense?.currency ?: Expense.INR }.distinctUntilChanged()
            .flatMapLatest { currency -> lending.observeOpenLoans(LoanDirection.LENT, currency).map { it.isNotEmpty() } }
        combine(row, lending.observeAddedCurrencies(), openInItsCurrency) { row, added, open ->
            open && row?.expense?.let { LendMath.isRepayableCredit(it, added) } == true
        }.distinctUntilChanged()
    } ?: flowOf(false)

    /** 1.0.0 part G (S18): the added currencies, rupees among them. */
    private val added: Flow<Set<String>> = (currencies ?: loans?.observeAddedCurrencies() ?: flowOf(setOf(Expense.INR)))
        .map { it + Expense.INR }
        .distinctUntilChanged()

    /**
     * Why this money in cannot be marked as borrowed (1.0.0, spec-E.md b3), read again whenever it, its loan, its
     * repayments or (W9 review, BW9-7) the added currencies change, so money in of a currency just added can be marked;
     * [BorrowRefusal.NOT_MONEY_IN] for anything but money in, and without lending.
     */
    private val borrowRefusal: Flow<BorrowRefusal?> = loans?.let { lending ->
        combine(row, loan, repaid, added) { row, loan, repaid, added -> Pair(Triple(row?.expense, loan?.loan?.id, repaid != null), added) }
            .distinctUntilChanged()
            .mapLatest { (read, _) ->
                if (read.first?.direction == Direction.CREDIT) lending.borrowRefusalFor(expenseId) else BorrowRefusal.NOT_MONEY_IN
            }
    } ?: flowOf(BorrowRefusal.NOT_MONEY_IN)

    /** 1.0.0 part E2 (E 121): what this payment paid back, while it is marked as paying back money borrowed. */
    private val gaveBack: Flow<DebitRepayment?> = loans?.observeDebitRepayment(expenseId) ?: flowOf(null)

    /**
     * 1.0.0 part E2 (spec-E.md b6): whether this payment can be paying back money borrowed, with the loans open in its own
     * currency; null when it cannot, and without lending.
     */
    private val payBack: Flow<PayBackFace?> = loans?.let { lending ->
        val borrowed = row.map { it?.expense?.currency ?: Expense.INR }.distinctUntilChanged()
            .flatMapLatest { lending.observeBorrowedOpen(it) }
        combine(row, borrowed) { row, open -> row?.expense?.let { PayBackFaces.of(it, open, LocalDate.now(clock)) } }
            .distinctUntilChanged()
    } ?: flowOf(null)

    /** What lending says about this row, read together. */
    private data class Lending(
        val loan: LoanDetail?,
        val repaid: CreditRepayment?,
        val repayable: Boolean,
        val borrowRefusal: BorrowRefusal? = BorrowRefusal.NOT_MONEY_IN,
        val gaveBack: DebitRepayment? = null,
        val payBack: PayBackFace? = null,
    )

    /** 1.0.0: the borrowing reads (money in borrowed, and from S12 a payment paying back), read together. */
    private val borrowing = combine(borrowRefusal, gaveBack, payBack, ::Triple)

    /** The bill this payment pays (while it is a Card bill payment that pays one) and what lending says, read together. */
    private val extras = combine(billPaidBy(expenseId), loan, repaid, repayable, borrowing) {
            bill, loan, repaid, open, (refusal, gave, face) ->
        bill to Lending(loan, repaid, open, refusal, gave, face)
    }

    /** 1.0.0 part F4: the photo kept with this expense while its file is there; read again when the name changes. */
    private val photo: Flow<File?> = row.map { it?.expense?.photoFile }
        .distinctUntilChanged()
        .mapLatest { name -> name?.let { keptPhoto(it) } }

    /** The person's own categories, the kept photo and the added currencies, read together. */
    private val customAndPhoto = combine(customCategories, photo, added, ::Triple)

    /**
     * 1.0.0 part I (spec-I.md b1, "the same rule decides the look"): whether the one rule counts this money in as income,
     * in its own currency.
     */
    private val countsAsIncome: Flow<Boolean> = row.map { it?.expense?.currency }.distinctUntilChanged()
        .flatMapLatest { currency -> currency?.let { expenses.observeIsIncome(expenseId, it) } ?: flowOf(false) }

    /** 1.0.0 part I: why it counts, worked out again whenever the counted row changes; null while it does not count. */
    private val incomeReason: Flow<IncomeReason?> = combine(row, countsAsIncome) { row, counts -> row?.expense?.takeIf { counts } }
        .distinctUntilChanged()
        .mapLatest { income -> income?.let { reasonOf(it) } }

    /**
     * 1.0.0 part I (spec-I.md b4): why this money in cannot be counted as income, read again whenever it, its account,
     * its loan, its repayments or the added currencies change; [IncomeRefusal.NOT_MONEY_IN] for anything but money in.
     */
    private val incomeRefusal: Flow<IncomeRefusal?> = combine(row, loan, repaid, added) { row, loan, repaid, added ->
        Pair(Triple(row?.expense, row?.account?.type, loan?.loan?.id), repaid != null) to added
    }
        .distinctUntilChanged()
        .mapLatest { (read, added) ->
            if (read.first.first?.direction == Direction.CREDIT) expenses.incomeRefusal(expenseId, added) else IncomeRefusal.NOT_MONEY_IN
        }

    /** 1.0.0 part I: the income reads, together. */
    private val incomeFacts = combine(countsAsIncome, incomeReason, incomeRefusal, ::IncomeFacts)

    /** The screen's state. */
    val state: StateFlow<ExpenseDetailUiState> = combine(
        row,
        linked,
        local,
        extras,
        combine(customAndPhoto, incomeFacts, ::Pair),
    ) { row, linked, local, (bill, lending), (customs, facts) ->
        val (custom, photo, added) = customs
        val loan = lending.loan
        val expense = row?.expense
        // 1.0.0 part I (b1): the income look only for a row the one rule counts, read with the row as it is now.
        // Its currency may not be added (salary in dollars, dollars removed since): then it is income once it is.
        val isIncomeOnceAdded = expense != null && facts.counts && expense.direction == Direction.CREDIT &&
            expense.status == ExpenseStatus.ADDED && expense.category.isIncome
        val isIncome = isIncomeOnceAdded && expense.currency in added
        val canStop = expense != null && canStopPayer(expense)
        // 1.0.0 (spec-E.md b11): a loan of money in is a borrowed one; only a lent loan is shown as lent.
        val borrowed = loan?.takeIf { it.loan.direction == LoanDirection.BORROWED && expense?.direction == Direction.CREDIT }
        // 1.0.0 part E2 (E 121): only a payment still marked as paying back shows what it paid.
        val gaveBack = lending.gaveBack?.takeIf {
            expense != null && expense.status == ExpenseStatus.GAVE_BACK && expense.direction == Direction.DEBIT
        }
        // 1.0.0 part G (S18; questions.md CL-2, CL-7): in rupees or a currency the person added (spec-G.md R7).
        val lendable = loans != null && expense != null && LendMath.canLend(expense, added) &&
            (expense.status == ExpenseStatus.ADDED || expense.status == ExpenseStatus.IGNORED)
        // 1.0.0 part G (S18, b9): the other currencies a rupee payment of the person's own can be moved to.
        val moveTo = if (expense != null && ExpenseRepository.canMove(expense)) {
            CurrencyCatalog.sheetOrder(added).filter { it != Expense.INR }
        } else {
            emptyList()
        }
        // 1.0.0 part G (S18, b10, G 221): a payment in a currency not added; money in too (W9 review, BW9-7: in place of
        // "Borrowed from a friend", spec-G.md b10, plan-1.0.md 2.4).
        val notAdded = expense?.currency?.takeIf { it != Expense.INR && it !in added }
        // G 221b says "or to mark it as borrowed" only where that is offered then: not for a refund to a card (G 221c),
        // nor for an income, which is never offered it (I 290).
        val borrowableOnceAdded = notAdded != null && loans != null && !isIncomeOnceAdded &&
            LendMath.whyNotBorrow(expense, row.account?.type, lending.repaid != null, loan != null, added + notAdded) == null
        when {
            local.removed -> ExpenseDetailUiState.Removed
            expense == null -> ExpenseDetailUiState.Gone
            else -> ExpenseDetailUiState.Shown(
                details = ExpenseDetails(
                    source = expense.source,
                    status = expense.status,
                    direction = expense.direction,
                    merchant = expense.payee,
                    amountMinor = expense.amountMinor,
                    currency = expense.currency,
                    category = expense.category,
                    scope = expense.scope,
                    note = expense.note,
                    time = PaymentTime.of(expense.occurredAt, clock),
                    account = PaymentAccount.from(row.account),
                    paidWith = expense.paidWith,
                    originalMessage = expense.originalMessage,
                    month = YearMonth.from(expense.occurredAt.atZone(clock.zone)),
                    linked = expense.groupExpenseId != null,
                    inFamilyMonth = expense.familyExpenseId != null,
                    custom = row.customCategory,
                    app = PaymentApps.of(expense.notificationApp),
                    readAt = expense.smsReceivedAt?.takeIf { expense.notificationApp != null }
                        ?.atZone(clock.zone)?.toLocalDateTime(),
                    movedTo = expense.movedTo?.takeIf { expense.status == ExpenseStatus.MOVED },
                ),
                edit = local.edit,
                confirmingDelete = local.confirmingDelete,
                split = linked?.let { splitOf(it) },
                cardBill = cardBillOf(expense, bill),
                customCategories = custom,
                samePayee = local.offer?.shown(custom),
                moved = local.moved?.let { MovedOthers(it.undo.size, it.target, it.target.ownIn(custom)) },
                lendable = lendable,
                lent = loan?.takeIf { expense.status == ExpenseStatus.LENT && it.loan.direction == LoanDirection.LENT }?.let(::lentInfo),
                confirmingNotLent = local.confirmingNotLent && expense.status == ExpenseStatus.LENT,
                paidBack = lending.repaid?.takeIf { expense.direction == Direction.CREDIT }?.let(::paidBackInfo),
                // Money in marked as borrowed (1.0.0, spec-E.md b11) has a loan of its own and is never offered it.
                // 1.0.0 part I (I 290): an income is offered neither "Mark as repaid" nor "Borrowed from a friend".
                canMarkRepaid = loans != null && lending.repayable && lending.repaid == null && lending.loan == null && !isIncome,
                confirmingNotRepayment = local.confirmingNotRepayment && lending.repaid != null,
                borrowable = loans != null && lending.borrowRefusal == null && !isIncome,
                borrowed = borrowed?.let(::borrowedInfo),
                confirmingNotBorrowed = local.confirmingNotBorrowed && borrowed != null,
                // 1.0.0 part E2 (spec-E.md b6): the friend button reads "Lent or paid back".
                payBackable = lendable && lending.payBack != null,
                gaveBack = gaveBack?.let { gaveBackInfo(it, expense) },
                confirmingNotGaveBack = local.confirmingNotGaveBack && gaveBack != null,
                // Only while the row still names it: a photo removed or swept is not shown a moment longer.
                photo = photo?.takeIf { expense.photoFile != null },
                notAddedCurrency = notAdded,
                borrowableOnceAdded = borrowableOnceAdded,
                moveTo = moveTo,
                choosingMoveTo = local.choosingMoveTo && moveTo.size > 1,
                addingCurrency = local.addingCurrency?.takeIf { it.code == notAdded },
                income = if (isIncome) IncomeInfo(facts.reason ?: IncomeReason.COUNTED, canStop) else null,
                countable = facts.refusal == null && !isIncome,
                // Each bar only on the page it belongs to: "Counted" on the income, "Not counted" on plain money in.
                incomeBar = local.incomeBar?.takeIf { it.counted == isIncome }?.let { IncomeBar(it.counted, it.before.wroteRule) },
                notIncome = local.notIncomeStop?.takeIf { isIncome }?.let { NotIncomeAsk(canStop, stop = it && canStop) },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ExpenseDetailUiState.Loading)

    /** The loan as Expense detail says it (A 14, A 15). */
    private fun lentInfo(detail: LoanDetail): LentInfo = LentInfo(
        loanId = detail.loan.id,
        friend = detail.shortName,
        status = detail.view.status,
        amountMinor = detail.loan.amountMinor,
        outMinor = detail.view.outMinor,
        before = detail.loan.priorStatus ?: ExpenseStatus.DETECTED,
        repayments = detail.repayments.size,
        currency = detail.loan.currency,
    )

    /**
     * The borrowed loan of this money in, as Expense detail says it (E 109, E 110): repayments typed in by hand are counted
     * apart from the payments that gave it back, which "Not borrowed" puts back as they were.
     */
    private fun borrowedInfo(detail: LoanDetail): BorrowedInfo {
        val payments = detail.repayments.mapNotNull { it.repayment.creditExpenseId }.toSet()
        return BorrowedInfo(
            loanId = detail.loan.id,
            friend = detail.shortName,
            status = detail.view.status,
            amountMinor = detail.loan.amountMinor,
            outMinor = detail.view.outMinor,
            repayments = detail.repayments.count { it.repayment.creditExpenseId == null },
            payments = payments.size,
            currency = detail.loan.currency,
        )
    }

    /**
     * What a payment marked as paying back paid, as Expense detail says it (1.0.0, E 121, E 122): the rest over everything
     * owed is either the lent loan made from it or, with none, left out of every total.
     */
    private fun gaveBackInfo(paid: DebitRepayment, expense: Expense): GaveBackInfo {
        val first = paid.parts.first().view.loan
        val extra = paid.extraLoan
        return GaveBackInfo(
            friend = paid.shortName,
            personId = paid.person.id,
            placedMinor = paid.placedMinor,
            loans = paid.parts.size,
            loanId = first.id,
            loanMinor = first.amountMinor,
            borrowedOn = first.lentOn,
            leftOutMinor = if (extra == null) (expense.amountMinor - paid.placedMinor).coerceAtLeast(0) else 0,
            extra = extra?.let { GaveBackExtra(it.loan.id, it.loan.amountMinor, it.outMinor, it.status) },
            before = paid.priorStatus,
            currency = expense.currency,
        )
    }

    /** What money in paid back, as Expense detail says it (B 42, B 46). */
    private fun paidBackInfo(repaid: CreditRepayment): PaidBackInfo {
        val first = repaid.parts.first().view.loan
        return PaidBackInfo(
            friend = repaid.shortName,
            personId = repaid.person.id,
            placedMinor = repaid.placedMinor,
            loans = repaid.parts.size,
            loanId = first.id,
            loanMinor = first.amountMinor,
            lentOn = first.lentOn,
            currency = first.currency,
        )
    }

    /** The bill a Card bill payment pays, or that it pays none; null for any other payment. */
    private fun cardBillOf(expense: Expense, bill: CardBillDetail?): PaysCardBill? {
        if (expense.direction != Direction.DEBIT || expense.category != Category.CARD_BILL) return null
        bill ?: return PaysCardBill.NotMatched
        return PaysCardBill.Bill(
            billId = bill.bill.id,
            cardName = bill.cardName,
            totalMinor = bill.bill.totalDueMinor,
            dueDate = bill.bill.dueDate,
            paid = bill.paidOn != null,
        )
    }

    /** The question as the screen shows it, with the person's own categories it names. */
    private fun Offer.shown(custom: List<CustomCategory>): SamePayeeOffer {
        val now = others.values.toSet().singleOrNull()
        return SamePayeeOffer(
            payee = payee,
            count = others.size,
            target = target,
            targetCustom = target.ownIn(custom),
            now = now,
            nowCustom = now?.ownIn(custom),
            still = now == from,
        )
    }

    /** The person's own category this choice is, or null for a built-in one (or one that is gone). */
    private fun CategoryChoice.ownIn(custom: List<CustomCategory>): CustomCategory? =
        customId?.let { id -> custom.firstOrNull { it.id == id } }

    /**
     * Handles what the person did. ChangeCategory, Split, OpenSplitRule, Review and Back are handled by the caller and
     * ignored here.
     */
    fun onEvent(event: ExpenseDetailEvent) {
        when (event) {
            ExpenseDetailEvent.Edit -> startEdit()
            ExpenseDetailEvent.CancelEdit -> local.update { it.copy(edit = null) }
            is ExpenseDetailEvent.AmountChanged -> updateEdit { it.copy(amountText = event.text, amountError = false) }
            is ExpenseDetailEvent.PayeeChanged -> updateEdit { it.copy(payee = event.text) }
            is ExpenseDetailEvent.NoteChanged -> updateEdit { it.copy(note = event.text) }
            is ExpenseDetailEvent.ScopeChosen -> updateEdit { it.copy(scope = event.scope) }
            is ExpenseDetailEvent.CategoryChosen -> {
                val choice = CategoryChoice(event.category, event.customId)
                if (local.value.edit != null) {
                    updateEdit { it.copy(category = choice.category, customCategoryId = choice.customId) }
                } else {
                    viewModelScope.launch {
                        val before = expenses.get(expenseId)?.categoryChoice
                        CategoryWriter(expenses, groups).store(expenseId, choice)
                        before?.let { askAboutOthers(it) }
                    }
                }
            }
            is ExpenseDetailEvent.CategoryChanged -> viewModelScope.launch { askAboutOthers(event.from) }
            ExpenseDetailEvent.MoveOthers -> moveOthers()
            ExpenseDetailEvent.OnlyThisOne -> local.update { it.copy(offer = null) }
            ExpenseDetailEvent.UndoMove -> undoMove()
            ExpenseDetailEvent.SaveEdit -> saveEdit()
            ExpenseDetailEvent.Delete -> local.update { it.copy(confirmingDelete = true) }
            ExpenseDetailEvent.DismissDelete -> local.update { it.copy(confirmingDelete = false) }
            ExpenseDetailEvent.ConfirmDelete -> delete()
            ExpenseDetailEvent.CountAgain -> countAgain()
            ExpenseDetailEvent.NotLent -> local.update { it.copy(confirmingNotLent = true) }
            ExpenseDetailEvent.DismissNotLent -> local.update { it.copy(confirmingNotLent = false) }
            ExpenseDetailEvent.ConfirmNotLent -> notLent()
            ExpenseDetailEvent.NotRepayment -> local.update { it.copy(confirmingNotRepayment = true) }
            ExpenseDetailEvent.DismissNotRepayment -> local.update { it.copy(confirmingNotRepayment = false) }
            ExpenseDetailEvent.ConfirmNotRepayment -> notRepayment()
            ExpenseDetailEvent.NotBorrowed -> local.update { it.copy(confirmingNotBorrowed = true) }
            ExpenseDetailEvent.DismissNotBorrowed -> local.update { it.copy(confirmingNotBorrowed = false) }
            ExpenseDetailEvent.ConfirmNotBorrowed -> notBorrowed()
            ExpenseDetailEvent.NotGaveBack -> local.update { it.copy(confirmingNotGaveBack = true) }
            ExpenseDetailEvent.DismissNotGaveBack -> local.update { it.copy(confirmingNotGaveBack = false) }
            ExpenseDetailEvent.ConfirmNotGaveBack -> notGaveBack()
            ExpenseDetailEvent.MoveTo -> moveTo()
            is ExpenseDetailEvent.MovedToChosen -> markMoved(event.code)
            ExpenseDetailEvent.DismissMoveTo -> local.update { it.copy(choosingMoveTo = false) }
            ExpenseDetailEvent.NotMoved -> viewModelScope.launch { expenses.unmarkMoved(expenseId) }
            ExpenseDetailEvent.AddCurrency -> askAddCurrency()
            ExpenseDetailEvent.ConfirmAddCurrency -> confirmAddCurrency()
            ExpenseDetailEvent.DismissAddCurrency -> local.update { it.copy(addingCurrency = null) }
            is ExpenseDetailEvent.IncomeCounted -> incomeCounted(event.token)
            ExpenseDetailEvent.UndoIncome -> undoIncome()
            ExpenseDetailEvent.NotIncome -> askNotIncome()
            is ExpenseDetailEvent.NotIncomeStop -> local.update { if (it.notIncomeStop == null) it else it.copy(notIncomeStop = event.on) }
            ExpenseDetailEvent.ConfirmNotIncome -> notIncome()
            ExpenseDetailEvent.DismissNotIncome -> local.update { it.copy(notIncomeStop = null) }
            ExpenseDetailEvent.ChangeCategory, ExpenseDetailEvent.Split, ExpenseDetailEvent.OpenSplitRule,
            ExpenseDetailEvent.Review, ExpenseDetailEvent.Back, is ExpenseDetailEvent.OpenCardBill,
            ExpenseDetailEvent.Lend, is ExpenseDetailEvent.OpenLoan, ExpenseDetailEvent.MarkRepaid,
            is ExpenseDetailEvent.OpenPerson, ExpenseDetailEvent.Borrow, ExpenseDetailEvent.PayBack,
            ExpenseDetailEvent.OpenPhoto, ExpenseDetailEvent.CountAsIncome,
            -> Unit
        }
    }

    private fun splitOf(linked: Linked): ExpenseSplit {
        val label = linked.label
        return ExpenseSplit(
            groupName = label.groupName,
            method = label.method,
            myShareMinor = label.myShareMinor,
            splitsItself = linked.rule?.let { it.auto && it.groupId == label.groupId } == true,
            paidByName = label.paidByName.takeIf { !label.paidByMe },
        )
    }

    private fun updateEdit(change: (ExpenseEdit) -> ExpenseEdit) {
        local.update { current -> current.edit?.let { current.copy(edit = change(it)) } ?: current }
    }

    /**
     * The screen left (another screen opened over it, or the app went to the background): "5 payments moved" goes,
     * also when it has no time limit. The payments stay moved.
     */
    fun onLeft() {
        undoTimer?.cancel()
        incomeTimer?.cancel()
        local.update { it.copy(moved = null, incomeBar = null) }
    }

    /**
     * Why [income] counts (1.0.0 part I, spec-I.md b4 "Why it counted"), first match wins: typed by hand; its kept SMS,
     * read again in memory, says salary; the person's payer rule names an income category for its payer; else counted.
     */
    private suspend fun reasonOf(income: Expense): IncomeReason = when {
        income.source == ExpenseSource.MANUAL -> IncomeReason.TYPED
        hintOf(income) == MoneyInKind.SALARY -> IncomeReason.SALARY_WORDS
        expenses.incomeRuleOf(income, readPayer = payerOf(income))?.isIncome == true -> IncomeReason.PAYER_RULE
        else -> IncomeReason.COUNTED
    }

    /**
     * Whether "Not income?" offers "Don't count money from <payer> by itself" for [income] (spec-I.md b4): read, not
     * typed; not from an email (an email never counts by itself); and with a payer name or a UPI ID a rule can be kept
     * under.
     */
    private fun canStopPayer(income: Expense): Boolean = income.source != ExpenseSource.MANUAL &&
        !PaymentApps.readFromEmail(income) && IncomeRules.incomeKeys(income.counterparty, income.counterpartyVpa).isNotEmpty()

    /** The Count as income sheet counted this money in (I 288): "Counted as income" with Undo. */
    private fun incomeCounted(token: String) {
        val before = IncomeBefore.decode(token)?.takeIf { it.expenseId == expenseId } ?: return
        showIncomeBar(before, counted = true)
    }

    /** Shows the income bar, in place of any other bar, and times it as "5 payments moved" is timed. */
    private fun showIncomeBar(before: IncomeBefore, counted: Boolean) {
        val bar = IncomeBarShown(before, counted, ++bars)
        undoTimer?.cancel()
        incomeTimer?.cancel()
        local.update { it.copy(moved = null, incomeBar = bar) }
        incomeTimer = undoTimeout()?.let { millis ->
            viewModelScope.launch {
                sleep(millis)
                local.update { if (it.incomeBar?.serial == bar.serial) it.copy(incomeBar = null) else it }
            }
        }
    }

    /**
     * Undo on an income bar: the bar goes, and the money in and the payer rules the action wrote are as they were
     * ([ExpenseRepository.undoIncome]); a count that took the money in off Home's question list puts it back.
     */
    private fun undoIncome() {
        val bar = local.value.incomeBar ?: return
        incomeTimer?.cancel()
        local.update { it.copy(incomeBar = null) }
        viewModelScope.launch {
            writes.withLock {
                expenses.undoIncome(bar.before)
                val askedAt = bar.before.askedAt
                if (bar.counted && askedAt != null) askAgain(expenseId, askedAt)
            }
        }
    }

    /** "Not income" on an income's page: "Not income?" is asked, its switch off (I 292). */
    private fun askNotIncome() {
        if ((state.value as? ExpenseDetailUiState.Shown)?.income == null) return
        local.update { it.copy(notIncomeStop = false) }
    }

    /**
     * "Not income" in the question (I 292): the money in is plain money in again, and with the switch on its payer is
     * never counted or asked about by itself again ([ExpenseRepository.notIncome]). "Not counted as income" then shows
     * with Undo.
     */
    private fun notIncome() {
        val ask = (state.value as? ExpenseDetailUiState.Shown)?.notIncome
        local.update { it.copy(notIncomeStop = null) }
        ask ?: return
        viewModelScope.launch {
            val stop = ask.canStop && ask.stop
            val readPayer = if (stop) expenses.get(expenseId)?.let { payerOf(it) } else null
            val before = writes.withLock { expenses.notIncome(expenseId, dontCountByItself = stop, readPayer = readPayer) }
            before?.let { showIncomeBar(it, counted = false) }
        }
    }

    /**
     * Asks "Change the others too?" when this payment's category changed from [from] and older payments of the
     * person's own to the same payee are in another category than its new one (v0.3.3 76, 78). Asks nothing for money
     * in, a friend's expense mirrored here or a payment with no payee, nor when nothing else would move (flow: "No
     * question"). A Card bill payment is never split, so for Card bill a split is left where it is.
     */
    private suspend fun askAboutOthers(from: CategoryChoice) {
        val expense = expenses.get(expenseId) ?: return
        if (expense.direction != Direction.DEBIT || expense.source == ExpenseSource.GROUP) return
        val payee = expense.payee ?: return
        val known = customCategories.first().mapTo(HashSet()) { it.id }
        val target = expense.categoryChoice.shownAs(known)
        val before = from.shownAs(known)
        if (target == before) return
        val others = expenses.olderToSamePayee(expense)
            .filter { target.category.countsAsSpending || it.groupExpenseId == null }
            .associate { it.id to it.categoryChoice.shownAs(known) }
            .filterValues { it != target }
        if (others.isEmpty()) return
        local.update { it.copy(offer = Offer(payee, target, before, others)) }
    }

    /** This choice as the screens show it: one of the person's own categories that is gone is its fallback, Other. */
    private fun CategoryChoice.shownAs(known: Set<Long>): CategoryChoice =
        if (customId != null && customId !in known) CategoryChoice(Category.OTHER) else this

    /** "Move all 5 to Medical": the bar shows at once, then the payments move. */
    private fun moveOthers() {
        val offer = local.value.offer ?: return
        val moved = Moved(offer.target, offer.others, ++bars)
        local.update { it.copy(offer = null, moved = moved) }
        undoTimer?.cancel()
        undoTimer = undoTimeout()?.let { millis -> endBarAfter(millis, moved.serial) }
        viewModelScope.launch {
            writes.withLock { CategoryWriter(expenses, groups).storeAll(offer.others.mapValues { offer.target }) }
        }
    }

    /** Ends the bar [serial] after [millis], unless Undo was tapped or the bar went otherwise. */
    private fun endBarAfter(millis: Long, serial: Int): Job = viewModelScope.launch {
        sleep(millis)
        local.update { if (it.moved?.serial == serial) it.copy(moved = null) else it }
    }

    /** Undo on "5 payments moved": the bar goes, and each payment goes back to its own old category. */
    private fun undoMove() {
        val moved = local.value.moved ?: return
        undoTimer?.cancel()
        local.update { it.copy(moved = null) }
        viewModelScope.launch { writes.withLock { CategoryWriter(expenses, groups).storeAll(moved.undo) } }
    }

    private fun startEdit() {
        val details = (state.value as? ExpenseDetailUiState.Shown)?.details ?: return
        undoTimer?.cancel()
        incomeTimer?.cancel()
        local.update {
            it.copy(
                moved = null,
                incomeBar = null,
                edit = ExpenseEdit(
                    // A split's amount is the group's: it is not changed here. Plain digits; the screen draws an
                    // income's with its mark and grouped, "₹2,000" (I 293).
                    amountText = if (details.source != ExpenseSource.MANUAL || details.linked) {
                        null
                    } else {
                        amountFieldText(details.amountMinor, details.currency)
                    },
                    amountError = false,
                    payee = details.merchant.orEmpty(),
                    note = details.note.orEmpty(),
                    scope = details.scope,
                    category = details.category,
                    saving = false,
                    customCategoryId = details.custom?.id,
                ),
            )
        }
    }

    private fun saveEdit() {
        val edit = local.value.edit ?: return
        if (edit.saving) return
        // In the payment's own currency (1.0.0, spec-G.md b2): its decimals and its cap.
        val currency = (state.value as? ExpenseDetailUiState.Shown)?.details?.currency ?: Expense.INR
        val typedAmount = edit.amountText?.let { parseAmountMinor(it, currency) }
        if (edit.amountText != null && typedAmount == null) {
            updateEdit { it.copy(amountError = true, refusedSubmits = it.refusedSubmits + 1) }
            return
        }
        updateEdit { it.copy(saving = true) }
        viewModelScope.launch {
            val expense = expenses.get(expenseId)
            val stored = expense?.groupExpenseId?.let { storedSplit(it) }
            when {
                expense == null -> Unit
                stored != null -> saveSplitEdit(expense, stored, edit)
                else -> {
                    val amount = typedAmount ?: expense.amountMinor
                    // A share equal to the whole amount means the expense is not split, so it follows the new amount.
                    val share = if (expense.myShareMinor == expense.amountMinor) amount else expense.myShareMinor
                    // 1.0.0 part I (spec-I.md b4): an income keeps to the income categories, and nothing else takes one;
                    // a choice that does not fit leaves the category as it is. The repository keeps an income Just me.
                    val isIncome = expense.direction == Direction.CREDIT && expense.category.isIncome
                    val choice = if (edit.category.isIncome == isIncome) edit.choice else expense.categoryChoice
                    expenses.updateEdited(
                        expense.withChoice(choice).copy(
                            amountMinor = amount,
                            myShareMinor = share,
                            counterparty = edit.payee.trim().ifEmpty { null },
                            note = edit.note.trim().ifEmpty { null },
                            // Family is rupees only (W9 review, BW9-2): a payment in another currency stays Just me.
                            scope = if (expense.currency == Expense.INR) edit.scope else ExpenseScope.ME,
                        ),
                    )
                }
            }
            local.update { it.copy(edit = null) }
            // A new category: ask about the payee's older payments, as after Choose category.
            expense?.let { askAboutOthers(it.categoryChoice) }
        }
    }

    /**
     * Saves an edit of a split row: the category and what it was for go to the group expense (and come back to this
     * row from it); the note, and for a payment of the person's own the "Paid to" they typed, stay on this row, and so
     * does a category of their own (the group expense says its fallback, Other).
     */
    private suspend fun saveSplitEdit(expense: Expense, stored: GroupExpenseWithShares, edit: ExpenseEdit) {
        val group = stored.expense
        val payee = edit.payee.trim()
        val payeeChanged = payee != expense.payee.orEmpty()
        // A UPI ID or a phone number typed as the payee never goes to the group: the description stays as it was.
        val description = if (payeeChanged && payee.isNotEmpty()) GroupText.descriptionFor(payee, group.description) else group.description
        if (description != group.description || edit.category != group.category) {
            try {
                groups.updateGroupExpense(group.id, draftOf(stored).copy(description = description, category = edit.category))
            } catch (_: IllegalArgumentException) {
                // Deleted meanwhile: only this row's own fields are saved.
            }
        }
        // The group expense put its fields on this row; read it again before adding the person's own.
        val now = expenses.get(expenseId) ?: return
        val own = now.copy(
            note = edit.note.trim().ifEmpty { null },
            counterparty = if (payeeChanged && now.source == ExpenseSource.SMS) payee.ifEmpty { null } else now.counterparty,
            // The person's own category sits on the group's Other; any built-in one is the group's, as it came back.
            customCategoryId = edit.customCategoryId.takeIf { now.category == edit.category },
        )
        if (own != now) expenses.update(own)
    }

    /** The group expense [groupExpenseId] with its shares, or null when it is not on this phone. */
    private suspend fun storedSplit(groupExpenseId: String): GroupExpenseWithShares? = groups.storedSplit(groupExpenseId)

    /** The edit that was open when Android stopped the app, or null. */
    private fun restoreEdit(savedState: SavedStateHandle): ExpenseEdit? {
        if (savedState.get<Boolean>(EDITING_KEY) != true) return null
        val scope = savedState.get<String>(SCOPE_KEY)?.let(ExpenseScope::valueOf) ?: return null
        val choice = CategoryChoice.decode(savedState.get<String>(CATEGORY_KEY)) ?: return null
        return ExpenseEdit(
            amountText = savedState[AMOUNT_KEY],
            amountError = false,
            payee = savedState[PAYEE_KEY] ?: "",
            note = savedState[NOTE_KEY] ?: "",
            scope = scope,
            category = choice.category,
            saving = false,
            customCategoryId = choice.customId,
        )
    }

    private fun delete() {
        local.update { it.copy(confirmingDelete = false) }
        viewModelScope.launch {
            // A split goes for everyone first: deleting only this row would leave friends owing for it, and a
            // friend's expense mirrored here would come back with the next sync (docs/server.md 9.4).
            val groupExpenseId = expenses.get(expenseId)?.groupExpenseId
            if (groupExpenseId != null && groups.observeSplitLabel(groupExpenseId).first() != null) {
                groups.deleteGroupExpense(groupExpenseId)
            }
            // The person's own payment then stops counting; a mirror is already gone with its group expense.
            if (expenses.get(expenseId) != null) expenses.ignore(expenseId)
            local.update { it.copy(removed = true) }
        }
    }

    /**
     * The "Moved to US dollars" row (G 224): with one other currency the payment is moved to it at once; with more,
     * "Moved to which currency?" opens (G 227).
     */
    private fun moveTo() {
        val moveTo = (state.value as? ExpenseDetailUiState.Shown)?.moveTo.orEmpty()
        when {
            moveTo.size == 1 -> markMoved(moveTo.single())
            moveTo.size > 1 -> local.update { it.copy(choosingMoveTo = true) }
        }
    }

    /** Marks the payment moved to [code] (G 225), only to a currency it is offered; the sheet closes. */
    private fun markMoved(code: String) {
        val offered = (state.value as? ExpenseDetailUiState.Shown)?.moveTo.orEmpty()
        local.update { it.copy(choosingMoveTo = false) }
        if (code !in offered) return
        viewModelScope.launch { expenses.markMoved(expenseId, code) }
    }

    /** "Add US dollars" (G 221): "Keep US dollars apart?" first, with the payments read from the phone that move (G 192). */
    private fun askAddCurrency() {
        val code = (state.value as? ExpenseDetailUiState.Shown)?.notAddedCurrency ?: return
        viewModelScope.launch {
            val moving = fromPhoneIn(code)
            local.update { it.copy(addingCurrency = KeepApartAsk(code, moving)) }
        }
    }

    /** "Add US dollars" in the question: the currency is added and opened (b4 step 3); the page shows it counted there. */
    private fun confirmAddCurrency() {
        val ask = local.value.addingCurrency ?: return
        local.update { it.copy(addingCurrency = null) }
        viewModelScope.launch { addCurrency(ask.code) }
    }

    /** "Not lent" in the question (A 15): the loan and its repayments go; the payment is as it was before. */
    private fun notLent() {
        val loanId = (state.value as? ExpenseDetailUiState.Shown)?.lent?.loanId
        local.update { it.copy(confirmingNotLent = false) }
        if (loanId == null || loans == null) return
        viewModelScope.launch { loans.deleteLoan(loanId) }
    }

    /**
     * "Not borrowed" in the question (1.0.0, E 110): the borrowed loan and its repayments go, each payment that gave it
     * back is put back as it was ([LendRepository.deleteLoan]); the money in stays plain money in.
     */
    private fun notBorrowed() {
        val loanId = (state.value as? ExpenseDetailUiState.Shown)?.borrowed?.loanId
        local.update { it.copy(confirmingNotBorrowed = false) }
        if (loanId == null || loans == null) return
        viewModelScope.launch { loans.deleteLoan(loanId) }
    }

    /**
     * 1.0.0 part E2 (E 122): "Not a repayment" in the question on a payment paying back money borrowed: every part of it
     * goes, with the lent loan made from its rest, and it is as it was before (spec-E.md b9).
     */
    private fun notGaveBack() {
        local.update { it.copy(confirmingNotGaveBack = false) }
        val lending = loans ?: return
        viewModelScope.launch { lending.unmarkDebit(expenseId) }
    }

    /** "Not a repayment" in the question (B 43): every repayment made from this money in goes; the loans follow. */
    private fun notRepayment() {
        local.update { it.copy(confirmingNotRepayment = false) }
        val lending = loans ?: return
        viewModelScope.launch { lending.unmarkCredit(expenseId) }
    }

    private fun countAgain() {
        viewModelScope.launch {
            val expense = expenses.get(expenseId) ?: return@launch
            expenses.add(
                id = expenseId,
                category = expense.category,
                scope = expense.scope,
                note = expense.note,
                customCategoryId = expense.customCategoryId,
            )
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val EDITING_KEY = "editing"
        const val AMOUNT_KEY = "amount"
        const val PAYEE_KEY = "payee"
        const val NOTE_KEY = "note"
        const val SCOPE_KEY = "scope"
        const val CATEGORY_KEY = "category"
    }
}
