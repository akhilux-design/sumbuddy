package com.expenses.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.cardbill.BillPaidNotice
import com.expenses.app.cardbill.CardBillSummary
import com.expenses.app.data.income.IncomeAsk
import com.expenses.app.data.income.IncomeAskEntry
import com.expenses.app.data.income.IncomeBefore
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.payee
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.data.repository.listedOnce
import com.expenses.app.data.settings.AppSettings
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.data.settings.TrackingMode
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.groups.data.FamilyInfo
import com.expenses.app.groups.data.FamilyMonth
import com.expenses.app.groups.data.FamilyRepository
import com.expenses.app.groups.data.FamilyState
import com.expenses.app.groups.data.GroupKind
import com.expenses.app.groups.data.GroupsRepository
import com.expenses.app.groups.data.SplitLabel
import com.expenses.app.lend.BorrowedOpen
import com.expenses.app.lend.LendLabel
import com.expenses.app.lend.LendMath
import com.expenses.app.lend.LendSummary
import com.expenses.app.lend.PayBackFaces
import com.expenses.app.notify.PaymentApps
import com.expenses.app.quickadd.TileAnswer
import com.expenses.app.ui.components.SelfAvatarColor
import com.expenses.app.ui.format.payeeWording
import com.expenses.app.ui.screens.activity.toActivityItem
import com.expenses.app.ui.screens.currency.SwitchedBar
import com.expenses.app.ui.screens.currency.SwitchedByLink
import com.expenses.app.ui.screens.you.turnSmsTrackingOn
import com.expenses.app.ui.time.UNDO_BAR_MILLIS
import com.expenses.app.ui.time.minuteTicks
import com.expenses.app.ui.time.months
import com.expenses.parser.Direction
import java.time.Clock
import java.time.Duration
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
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Holds the Home tab: the greeting with the person's name and today's date, this month's spending, the oldest
 * payment that waits for Add, Split or Ignore, and the latest expenses. On the Family side without a family it is the
 * person's own Family expenses on this phone, at their full amount, with the Set up Family card; with a family it is
 * the family month (docs/family.md 1.5): its total, By person, Top categories and Latest, and the card while an invite
 * is out or the person is alone.
 *
 * Splitting shows only while someone is signed in: "Owed to you" and "You owe" over the person's groups and direct
 * splits (left out when they split with nobody, and in manual mode, as 02 draws), "Last time you split Swiggy with Flat 302." under a payment whose
 * merchant has a remembered split, and the offline banner while the phone has no connection (splits wait for it; the
 * person's own expenses do not). Latest rows of split payments read "Travel · your share of ₹558" with the group.
 *
 * The content follows how the person tracks: manual mode (SMS access was not given) shows the tip that offers
 * automatic tracking until "Not now" hides it for the rest of the session; with SMS tracking and nothing found or
 * added yet, the fresh start empty state is shown.
 *
 * @param expenses the expenses.
 * @param settings the person's settings: name and tracking mode, the open currency, and Home's question list (1.0.0 part
 * I, `income_asks`).
 * @param clock gives today, the month and the time zone.
 * @param groups the group data: totals, remembered splits and what each split payment is part of.
 * @param authState who is signed in (`AuthRepository.state`).
 * @param online true while the phone can reach the internet (`NetworkStatus.online`).
 * @param family the family on this phone: with one, the Family side shows the family month (docs/family.md 1.5);
 * without, the person's own Family expenses with the Set up Family card.
 * @param homeView the side of the Me or Family toggle, app-scoped (`AppContainer.homeView`) so Join Family, Set up
 * Family and the joined notification can open Home on the Family side.
 * @param cardBills the CARD BILLS rows on each day (`CardBillReader.observeHomeBills`), shown on the Me side between
 * the split totals and Latest (docs/card-bills.md 2.4); empty in manual mode.
 * @param paidNotices the "Bill marked as paid" messages on each day (`CardBillReader.observePaidNotices`, D30), shown on
 * the Me side under the greeting; empty in manual mode.
 * @param undoTimeout how long "Payment ignored" offers Undo, in milliseconds, read at each Ignore; null for no time
 * limit (TalkBack on: `undoBarMillis`).
 * @param sleep waits that long; tests replace it.
 * @param whatsNew the notes to announce on this open, claimed so they are announced once ([whatsNewToAnnounce]), or
 * null for none. Asked once, when the ViewModel is made.
 * @param lendLabels what lending says about each payment (`LendRepository.observePaymentLabels`): a lent payment in
 * LATEST reads "Lent to Priya · UPI" (design/spec/screens/02-everyday 246).
 * @param lendSummary both sides of lending in a currency, the open one (`LendRepository.observeLendSummary`; before 1.0.0 the
 * lent side alone): the LENT AND BORROWED card on the Me side while something is still to come back or still to give
 * back (design/spec/screens/02-everyday 248, 250; 1.0.0 part E3, spec-E.md b12, E 146, E 147), signed in or not, never
 * on the Family side. The two amounts are shown apart, never netted.
 * @param paymentNotifications what the note's second row says about payment notifications, read again at each of
 * its checks (Home shown again, [onResumed]: Android's access may have changed meanwhile): off, or on with how many
 * apps are read (part A, [PaymentNotificationsNote.of]).
 * @param borrowedOpen 1.0.0 part E2 (S12): the borrowed loans open in a currency (`LendRepository.observeBorrowedOpen`):
 * the payment card's friend button reads "Lent or paid back" for a payment that can be paying back, with the hint
 * line when one lender is suggested (spec-E.md b6, b7, E 112). Nothing is ever marked by itself
 * (questions.md BW3-6).
 * @param switchedByLink 1.0.0 part G5 (spec-G.md b5; G 199): the switched bar the links set (`AppContainer.switchedByLink`).
 * Home shows it in its top slot while its currency is the one shown; it goes when Home is left after showing it.
 *
 * **In another currency than rupees** (1.0.0 part G5; spec-G.md b7, b11, part G2; design/spec/README.md
 * G 194 to G 203; owner G1, option C): Home is the Me side (Family is rupees only, R5) with no toggle; the spent card
 * says "your spending in US dollars" ("added by hand in …" in manual mode, "nothing yet in …" with nothing listed and
 * no payment card, which then shows "Spending in US dollars" in Fresh start's place, G 194); GROUPS and its tiles, CARD
 * BILLS, the bill-paid bars, the note and the tip are left out; the payment card has no Split. In any currency a line
 * under the spent card says how many payments wait in other currencies and where to switch (G 197, G 198), words only;
 * in manual mode only while payment notifications are on, as the payment card.
 *
 * Ignore on the payment card puts "Payment ignored" / "₹450 at Swiggy" with Undo in the card's place (v0.3.3 70; flow
 * lane 10). With more payments waiting the next one takes the card's place under the bar (71). The bar goes when its
 * time is up, when another payment is ignored (it then names that one: Undo brings back only the last one ignored, as
 * on Review payments) and when Home is left ([onHomeLeft]). Undo puts the payment back to waiting, so it is the card
 * again; as on Review payments its SMS text is not kept for an Undo (docs/architecture.md). The card leaves at the tap
 * and comes back at Undo's tap without waiting for the database, so Home never shows the bar and the card together,
 * nor neither of them, in between.
 *
 * **Income** (1.0.0 part I; spec-I.md b3, b11; design/spec/README.md I 250 to I 265). On the Me side the
 * spent card says the month's income in the open currency under what was spent ("+₹85,000", "₹0" for none); the two are
 * apart and one never changes the other. The Family side has none: income is the person's own.
 *
 * **Home's question** "Is this income?" (I 261) takes the payment card's place on the Me side, in rupees, about the newest
 * money in on the question list (`SettingsRepository.incomeAsks`). Payments first: it waits behind a payment card, behind
 * "Payment ignored" and behind its own bars, and in manual mode it shows only while payment notifications are on, as the
 * payment card. Each money in is checked again before it shows ([ExpenseRepository.incomeAskStands], and no older than 30
 * days) and whenever its row changes or Home comes back in front, and one that fails is dropped from the list for good; not
 * while a bar shows, whose Undo may make it stand again, nor while Home is not in front: what is counted on the Count as
 * income sheet or on the money in's page can be undone too (W11 review, BW11-1). "Income" opens the Count as income sheet,
 * whose count comes back here ([onIncomeCounted]) as "Counted as income" with Undo (I 262). "Not income"
 * ([ExpenseRepository.answerNotIncome])
 * shows "Kept as money in" with Undo (I 263). A bar goes as "Payment ignored" does; at most one bar is there, the last.
 * Undo puts everything back and the question returns, in one step with its bar. Counted or linked on its own page, the
 * question goes with no bar here. The bars do not come back after Android stopped the app; an unanswered question does.
 *
 * On the first open after an update, "Updated to 0.3.3" with See shows above the spent card (v0.3.3 81; flow lane 09,
 * "Suggestion 5"), on either side of the toggle. See opens the sheet of notes over Home (82), with the bar under it;
 * closing the sheet ends both. The bar is shown once: it goes when Home is left without See, and it never comes back
 * for that version, as the notes are claimed when it first shows.
 *
 * After onboarding, fresh installs and updates alike, the note about the banks' SMS for small payments shows as a
 * banner right above the spent card, under the What's new bar, on either side of the toggle (spec.md
 * b9; design/spec/README.md D 70 to D 81) until its "Got it", which is kept in the settings. Its words follow the date
 * (India, before or from 1 Jan 2027) and the tracking mode; in manual mode the tip that offers automatic tracking waits
 * until "Got it". The banner opens the note as a sheet; its first row offers the Quick add tile and turns into a tick
 * once the tile is in Quick Settings.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val expenses: ExpenseRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
    groups: GroupsRepository,
    authState: Flow<AuthState>,
    online: Flow<Boolean>,
    family: FamilyRepository,
    private val homeView: MutableStateFlow<HomeView> = MutableStateFlow(HomeView.Me),
    cardBills: (today: Flow<LocalDate>) -> Flow<List<CardBillSummary>> = { flowOf(emptyList()) },
    paidNotices: (today: Flow<LocalDate>) -> Flow<List<BillPaidNotice>> = { flowOf(emptyList()) },
    private val undoTimeout: () -> Long? = { UNDO_BAR_MILLIS },
    private val sleep: suspend (Long) -> Unit = { delay(it) },
    whatsNew: suspend () -> WhatsNew? = { null },
    lendLabels: Flow<Map<Long, LendLabel>> = flowOf(emptyMap()),
    private val lendSummary: (currency: String) -> Flow<LendSummary> = { flowOf(LendSummary.Empty) },
    paymentNotifications: (checks: Flow<Unit>) -> Flow<PaymentNotificationsNote> = { flowOf(PaymentNotificationsNote.Off) },
    private val borrowedOpen: (currency: String) -> Flow<BorrowedOpen> = { flowOf(BorrowedOpen()) },
    private val switchedByLink: SwitchedByLink = SwitchedByLink(),
) : ViewModel() {
    private val local = MutableStateFlow(LocalState())

    /** Counts the times Home was shown again ([onResumed]), when payment notifications' state is read again. */
    private val shownAgain = MutableStateFlow(0)

    /**
     * Ignore, "Not income" and each Undo write one after the other, so a quick Undo always follows what it takes back. A
     * question is checked and dropped in the same turn, so never one that Undo has just put back.
     */
    private val writes = Mutex()

    /** Ends "Payment ignored", or an income bar, when its time is up; null while no bar is timed. */
    private var undoTimer: Job? = null

    /** The last Ignore, until the card that took its card's place has been there for a moment ([ignore]). */
    private var justIgnored: Job? = null

    /**
     * What the answer behind an income bar changed, for its Undo: by money in, until Undo took it. Read and written only
     * inside [writes].
     */
    private val answers = mutableMapOf<Long, IncomeBefore>()

    /** Counts the income bars, so a bar's time never ends the one after it. */
    private var incomeBars = 0

    /** Counts the moment Home stays in front before its switched bar is seen ([onResumed]); null while none runs. */
    private var switchedTimer: Job? = null

    /** True once Home stayed in front [SWITCHED_BAR_SEEN_MILLIS]: leaving it then ends the switched bar ([onHomeLeft]). */
    @Volatile private var switchedSeen: Boolean = false

    /** "Now", every minute, so the month, today's date and "5 min ago" stay right while Home stays open. */
    private val now = minuteTicks(clock).shareIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 1)

    /** The open currency (1.0.0, plan-1.0.md 1.3): rupees until part G lets it change. */
    private val open = settings.openCurrency

    /**
     * 1.0.0 part G (W8 review, BW8-5): the open currency's code, read for as long as this ViewModel lives, so it is the
     * one open now when Home comes back, while [state] may still hold what was read before Home left; null until read.
     * Home's route draws no state read for another currency ([HomeUiState.readForAnotherCurrency]).
     */
    val openCurrencyNow: StateFlow<String?> = open.map { it.code }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * What Home reads in the open currency, all of it in the same one, read again when the month or the currency changes.
     * Read apart, each part followed the open currency on its own: for a moment after a switch the payment card, LATEST or
     * LENT AND BORROWED of one currency was drawn under the other's total, which [openCurrencyNow] cannot tell. Nothing of
     * a currency just opened shows before all of it is read.
     */
    private val inCurrency: Flow<InCurrency> = combine(now.months(clock), open) { month, currency -> month to currency }
        .distinctUntilChanged()
        .flatMapLatest { (month, currency) ->
            combine(
                monthIn(month, currency),
                expenses.observeWaiting(currency),
                latestIn(currency),
                combine(borrowedOpen(currency.code), lendSummary(currency.code).distinctUntilChanged(), ::Pair),
                waitingElsewhere(currency),
            ) { data, waiting, latest, (borrowed, lend), elsewhere -> InCurrency(data, waiting, latest, borrowed, lend, elsewhere) }
        }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 1)

    /** [month] with its spending and its income in [currency]. */
    private fun monthIn(month: YearMonth, currency: OpenCurrency): Flow<MonthData> = combine(
        expenses.observeMonthTotal(month, currency),
        expenses.observeMonth(month, currency),
        expenses.observeMonthIncome(month, currency),
    ) { spent, added, income -> MonthData(month, spent, added, income, currency.code, currency.added) }

    /**
     * Home's LATEST: the newest added expenses and the newest payments set aside (lent, paying back, moved;
     * design/spec/screens/02-everyday 246) in [currency], newest first, then the limit. Each payment once, as it is now,
     * while it moves between the two reads (questions.md CL-9).
     */
    private fun latestIn(currency: OpenCurrency): Flow<List<ExpenseWithAccount>> =
        listedOnce(expenses.observeLatest(LATEST_LIMIT, currency), expenses.observeLatestSetAside(LATEST_LIMIT, currency)).map { listed ->
            listed.all.sortedWith(compareByDescending<ExpenseWithAccount> { it.expense.occurredAt }.thenByDescending { it.expense.id })
                .take(LATEST_LIMIT)
        }

    /**
     * 1.0.0 part G5 (spec-G.md b11): the payments that wait in other currencies than [currency], for the line under the
     * spent card. Read in every currency (as the "Payment detected" notifications read them) and counted by home currency.
     */
    private fun waitingElsewhere(currency: OpenCurrency): Flow<WaitingElsewhere?> = expenses.observeWaiting(null)
        .map { all -> WaitingElsewhere.of(currency, all.map { it.expense.currency }) }
        .distinctUntilChanged()

    private val timed = combine(now, inCurrency) { instant, data -> instant to data }

    /** What each split payment is part of, by group expense id. */
    private val splitLabels = groups.observeSplitLabels()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 1)

    /** Home's CARD BILLS rows, read again as the day turns. */
    private val bills: Flow<List<CardBillSummary>> = cardBills(now.map { it.atZone(clock.zone).toLocalDate() }.distinctUntilChanged())

    /** Home's "Bill marked as paid" messages, read again as the day turns. */
    private val notices: Flow<List<BillPaidNotice>> = paidNotices(now.map { it.atZone(clock.zone).toLocalDate() }.distinctUntilChanged())

    /** The card bills and the bills just marked as paid, together. */
    private val cardsAndNotices = combine(bills, notices, ::Pair)

    /**
     * 1.0.0 part I (spec-I.md b3): the money in Home may ask about, newest arrival first, each checked again: when the
     * list or one of the rows changes (Room tells of any change to a payment or its account, so also of an income typed
     * beside it), when Home comes back in front, and when an income bar goes. One that fails leaves the list only while
     * nothing can still be undone ([LocalState.mayDropQuestions]).
     */
    private val questions: Flow<List<AskedMoney>> = combine(
        settings.incomeAsks,
        open.map { it.added }.distinctUntilChanged(),
        local.map { it.mayDropQuestions }.distinctUntilChanged(),
        shownAgain,
    ) { asks, added, _, _ -> asks to added }
        .flatMapLatest { (asks, added) ->
            if (asks.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(asks.map { expenses.observe(it.expenseId) }) { rows -> asks.zip(rows) }
                    .mapLatest { asked -> stillAsked(asked, added) }
            }
        }

    /** What Home reads whatever currency is open. */
    private val lists = combine(questions, lendLabels, splitLabels, cardsAndNotices, switchedByLink.current) {
            asked, lend, labels, (cards, paid), switched ->
        Lists(labels, cards, paid, lend, switched, asked)
    }

    /**
     * The name of the group the oldest waiting payment's merchant was split with last time ("Do this every time"), or no
     * name when there is no such rule or its group is gone. A direct split reads as the friend's name. It is read after the
     * waiting payments, so it says for which currency's.
     */
    private val lastSplit: Flow<LastSplit> = inCurrency
        .map { it.month.currency to it.waiting.firstOrNull()?.expense?.counterparty }
        .distinctUntilChanged()
        .flatMapLatest { (currency, counterparty) -> groups.splitRuleFor(counterparty).map { currency to it?.groupId } }
        .distinctUntilChanged()
        .flatMapLatest { (currency, groupId) ->
            (groupId?.let { id -> groups.observeGroup(id).map { it?.name } } ?: flowOf(null)).map { LastSplit(currency, it) }
        }

    /** What splitting adds to Home; nothing while signed out. */
    private val splits: Flow<SplitData> = authState
        .map { it is AuthState.SignedIn }
        .distinctUntilChanged()
        .flatMapLatest { signedIn ->
            if (!signedIn) {
                flowOf(SplitData())
            } else {
                combine(groups.observeTotals(), splitLabels, lastSplit, online) { totals, labels, lastGroup, isOnline ->
                    // In a named group, or a direct split: groupCount counts only named groups, and a direct split shows
                    // through its balance or its expenses.
                    val splitsWithSomeone = totals.groupCount > 0 || totals.owedToMeMinor != 0L || totals.iOweMinor != 0L ||
                        labels.values.any { it.groupKind == GroupKind.DIRECT }
                    SplitData(
                        totals = if (splitsWithSomeone) SplitTotals(totals.owedToMeMinor, totals.iOweMinor) else null,
                        lastSplit = lastGroup.takeUnless { it.with.isNullOrBlank() },
                        offline = !isOnline,
                    )
                }
            }
        }

    /** The family on this phone and its month, read again when the month changes; both null without a family. */
    private val familyData: Flow<FamilyData> = now.months(clock).flatMapLatest { month ->
        combine(family.observeFamily(), family.observeMonth(month)) { info, familyMonth -> FamilyData(info, familyMonth) }
    }

    /** The toggle side, what only this screen decides, the family and the note's second row. */
    private val side = combine(
        homeView,
        local,
        familyData,
        paymentNotifications(shownAgain.map {}).distinctUntilChanged(),
    ) { view, local, familyData, notifications ->
        Side(view, local, familyData, notifications)
    }

    /** What the tab shows; null until the first read from the database and the settings. */
    val state: StateFlow<HomeUiState?> = combine(
        settings.settings,
        timed,
        lists,
        side,
        splits,
    ) { appSettings, (instant, read), shown, side, split ->
        endUndoneBar(side.local.ignored, read)
        endUndoneIncomeBar(side.local.incomeBar, shown.asked)
        uiState(appSettings, instant, read, shown, side, split)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    init {
        viewModelScope.launch {
            val notes = whatsNew() ?: return@launch
            local.update { it.copy(whatsNew = WhatsNewBar(notes)) }
        }
    }

    /**
     * Handles the events that change data or what the tab shows: the Me or Family toggle, Ignore and its Undo, "Not
     * now" on the tip, Undo on "Bill marked as paid", What's new's See and close, and the answers to "Is this income?" with
     * their Undo. "Income" only notes what the sheet was opened for; the caller opens it. Navigation (Add, Split, rows, the
     * spent card, the split tiles) is handled by the caller.
     */
    fun onEvent(event: HomeEvent) {
        when (event) {
            is HomeEvent.ViewChanged -> homeView.value = event.view
            is HomeEvent.IgnoreDetectedPayment -> ignore(event.paymentId)
            is HomeEvent.UndoIgnore -> undoIgnore(event.paymentId)
            is HomeEvent.CountIncome -> local.update { it.copy(counting = state.value?.question?.takeIf { asked -> asked.id == event.expenseId }) }
            is HomeEvent.NotIncome -> notIncome(event.expenseId)
            is HomeEvent.UndoIncome -> undoIncome(event.expenseId)
            HomeEvent.DismissTrackingTip -> local.update { it.copy(tipDismissed = true) }
            is HomeEvent.UndoBillPaid -> viewModelScope.launch { expenses.undoBillMatch(event.paymentIds) }
            HomeEvent.SeeWhatsNew -> local.update { it.copy(whatsNew = it.whatsNew?.copy(sheetOpen = true)) }
            HomeEvent.CloseWhatsNew -> local.update { it.copy(whatsNew = null) }
            HomeEvent.OpenNote -> local.update { it.copy(noteSheet = NoteSheet.Note) }
            HomeEvent.CloseNote, HomeEvent.TryPaymentNotifications -> local.update { it.copy(noteSheet = null) }
            HomeEvent.NoteGotIt -> {
                // Gone at once; the settings keep it gone from the next start on.
                local.update { it.copy(noteGotIt = true, noteSheet = null) }
                viewModelScope.launch { settings.dismissSmsCutNote() }
            }
            // Only Android 12 and older come here, which have no add-tile dialog: the steps to add it by hand (B 37).
            HomeEvent.NoteAddTile -> local.update { state -> if (state.noteSheet == null) state else state.copy(noteSheet = NoteSheet.TileSteps) }
            else -> Unit
        }
    }

    /**
     * "Add an expense in two taps" on the note, on Android 13 and later: returns true when the caller should ask Android
     * to add the tile now (`QuickAdd.requestTile`) and give its answer to [onTileAnswer]. False while an ask is already
     * out (a second tap, which Android would refuse as "in progress") or while the note is not open.
     */
    fun startTileRequest(): Boolean {
        var start = false
        local.update { state ->
            start = state.noteSheet == NoteSheet.Note && !state.askingForTile
            if (start) state.copy(askingForTile = true) else state
        }
        return start
    }

    /**
     * Android's answer to the add-tile dialog asked from the note (spec b7): added or already added keeps the tile as
     * added, so the row turns into its tick (D 72); anything else changes nothing on the note.
     */
    fun onTileAnswer(answer: TileAnswer) {
        local.update { it.copy(askingForTile = false) }
        if (answer == TileAnswer.Added) viewModelScope.launch { settings.setQuickTileAdded(true) }
    }

    /**
     * Home left the screen (another tab or screen opened, or the phone was locked): "Payment ignored" goes, also when
     * it has no time limit. The payment stays ignored. An income bar goes too, and its answer stays. "Updated to 0.3.3"
     * goes too, unless its sheet is open (the scrim keeps the tabs out of reach, so only the phone itself left): then
     * both stay until the sheet is closed.
     */
    fun onHomeLeft() {
        undoTimer?.cancel()
        local.update {
            it.copy(
                ignored = null, incomeBar = null, counting = null, inFront = false,
                whatsNew = it.whatsNew?.takeIf { bar -> bar.sheetOpen },
            )
        }
        // 1.0.0 part G5 (spec-G.md b5, G 199): the switched bar goes once Home was left after showing it. Not when Home
        // was in front only for the moment a link took to open its screen over it: the person comes back to it.
        switchedTimer?.cancel()
        if (switchedSeen) state.value?.switched?.let(switchedByLink::end)
        switchedSeen = false
    }

    /**
     * Ignore on the payment card: the bar names the payment at once and the card leaves, then the payment is ignored. A
     * bar already shown for another payment is replaced, and that payment stays ignored; so is an income bar.
     *
     * The next card comes at once, and in the same place when the bar was there already. So Ignore does nothing until it has
     * been there for a moment: the second tap of a double tap was meant for the card before, and the bar offers Undo for
     * the last one only.
     */
    private fun ignore(paymentId: Long) {
        if (justIgnored?.isActive == true) return
        justIgnored = viewModelScope.launch { delay(IGNORE_AFTER_MILLIS) }
        val payment = state.value?.content?.detectedPayment?.takeIf { it.id == paymentId }
        local.update {
            it.copy(
                // Without the card's details there is nothing to name; the payment is still ignored.
                ignored = payment?.let { shown -> IgnoredBar(shown.toIgnored()) },
                ignoring = it.ignoring + paymentId,
                incomeBar = null,
            )
        }
        undoTimer?.cancel()
        undoTimer = if (payment == null) null else undoTimeout()?.let { millis -> endBarAfter(millis, paymentId) }
        viewModelScope.launch {
            val ignored = writes.withLock { expenses.ignoreWaiting(listOf(paymentId)) }
            local.update {
                val written = it.copy(ignoring = it.ignoring - paymentId)
                // Added or ignored elsewhere meanwhile: nothing was ignored here, so there is nothing to undo.
                if (ignored.isEmpty() && it.ignored?.payment?.paymentId == paymentId) written.copy(ignored = null) else written
            }
        }
    }

    /** Ends the bar of [paymentId] after [millis], unless Undo was tapped or another payment was ignored. */
    private fun endBarAfter(millis: Long, paymentId: Long): Job = viewModelScope.launch {
        sleep(millis)
        local.update { state ->
            val bar = state.ignored
            if (bar != null && bar.payment.paymentId == paymentId && !bar.undoing) state.copy(ignored = null) else state
        }
    }

    /**
     * Undo on "Payment ignored": the payment waits again, so it is the card again. The bar stays (Undo does nothing
     * more) until the waiting list has the payment back, so the two swap in one step.
     */
    private fun undoIgnore(paymentId: Long) {
        val bar = local.value.ignored
        if (bar == null || bar.payment.paymentId != paymentId || bar.undoing) return
        undoTimer?.cancel()
        local.update { it.copy(ignored = it.ignored?.takeIf { shown -> shown.payment.paymentId == paymentId }?.copy(undoing = true)) }
        viewModelScope.launch {
            val back = writes.withLock { expenses.backToWaiting(listOf(paymentId)) }
            local.update {
                val shown = it.ignored?.takeIf { now -> now.payment.paymentId == paymentId && now.undoing } ?: return@update it
                // Added or deleted elsewhere meanwhile: it does not come back, and the bar goes.
                it.copy(ignored = if (back.isEmpty()) null else shown.copy(undoWritten = true))
            }
        }
    }

    /**
     * Once Undo's write ended and the waiting list has the payment again, the bar is done: [uiState] already shows the
     * card instead, so this only forgets the bar before the payment can leave the list again.
     */
    private fun endUndoneBar(bar: IgnoredBar?, read: InCurrency) {
        if (bar == null || !bar.isUndone(read)) return
        local.update { if (it.ignored == bar) it.copy(ignored = null) else it }
    }

    /**
     * The questions among [asked] that still stand (spec-I.md b3), in its order: the row is there and
     * [ExpenseRepository.incomeAskStands] says so. One that does not is taken off the question list for good, if it may be
     * now ([LocalState.mayDropQuestions]).
     */
    private suspend fun stillAsked(
        asked: List<Pair<IncomeAskEntry, ExpenseWithAccount?>>,
        added: Set<String>,
    ): List<AskedMoney> = writes.withLock {
        asked.mapNotNull { (ask, row) ->
            val stands = row != null && expenses.incomeAskStands(ask.expenseId, added)
            if (!stands && local.value.mayDropQuestions) settings.removeIncomeAsk(ask.expenseId)
            row?.takeIf { stands }?.let { AskedMoney(it, ask.arrivedAt) }
        }
    }

    /**
     * "Not income" on Home's question (I 263): the bar takes the card's place at once, then the payer's rule is written and
     * the question leaves the list. A question that does not stand any more (its money in was counted, linked or deleted
     * meanwhile) changes nothing, and the bar goes.
     */
    private fun notIncome(expenseId: Long) {
        val question = state.value?.question?.takeIf { it.id == expenseId } ?: return
        val bar = showIncomeBar(HomeIncomeBar.Kept(expenseId, question.payer))
        local.update { it.copy(answered = it.answered + (expenseId to question.payer)) }
        viewModelScope.launch {
            val written = writes.withLock {
                val askedAt = settings.incomeAsks.first().firstOrNull { it.expenseId == expenseId }?.arrivedAt
                val stands = expenses.incomeAskStands(expenseId, open.first().added)
                val before = if (stands) expenses.answerNotIncome(expenseId) else null
                settings.removeIncomeAsk(expenseId)
                if (before != null) answers[expenseId] = before.copy(askedAt = askedAt)
                before != null
            }
            if (!written) {
                local.update { state ->
                    // Nothing was said about the payer, so what else they sent may still be asked about.
                    state.copy(answered = state.answered + (expenseId to null), incomeBar = state.incomeBar?.takeIf { it.serial != bar })
                }
            }
        }
    }

    /**
     * The Count as income sheet opened from Home's question counted the money in (`INCOME_COUNTED_KEY`): "Counted as
     * income" with Undo (I 262). [token] is what it changed ([IncomeBefore.encode]); anything else is ignored. The caller
     * gives it before it calls [onResumed], so no question is dropped before the bar with its Undo is there.
     */
    fun onIncomeCounted(token: String) {
        val before = IncomeBefore.decode(token) ?: return
        val asked = local.value.counting?.takeIf { it.id == before.expenseId }
        // Known at once from the question; read again when Android stopped the app while the sheet was open.
        if (asked != null) {
            showIncomeBar(HomeIncomeBar.Counted(asked.id, asked.payer, asked.amountMinor))
        } else {
            local.update { it.copy(barComing = true) }
        }
        viewModelScope.launch {
            writes.withLock { answers[before.expenseId] = before }
            if (asked == null) {
                val row = expenses.get(before.expenseId)
                if (row != null) {
                    showIncomeBar(HomeIncomeBar.Counted(row.id, row.payee, row.amountMinor, row.currency))
                } else {
                    local.update { it.copy(barComing = false) }
                }
            }
        }
    }

    /** Shows [bar] in the question's place, instead of any bar there, timed as "Payment ignored" is; returns its serial. */
    private fun showIncomeBar(bar: HomeIncomeBar): Int {
        val serial = ++incomeBars
        undoTimer?.cancel()
        local.update { it.copy(ignored = null, counting = null, incomeBar = IncomeBarShown(bar, serial), barComing = false) }
        undoTimer = undoTimeout()?.let { millis ->
            viewModelScope.launch {
                sleep(millis)
                local.update { state ->
                    val shown = state.incomeBar
                    if (shown != null && shown.serial == serial && !shown.undoing) state.copy(incomeBar = null) else state
                }
            }
        }
        return serial
    }

    /**
     * Undo on an income bar: what the answer changed is as it was ([ExpenseRepository.undoIncome]) and the question goes
     * back on the list with the time it arrived. The bar stays (Undo does nothing more) until the question is back, so the
     * two swap in one step; with nothing to ask again it just goes.
     */
    private fun undoIncome(expenseId: Long) {
        val bar = local.value.incomeBar
        if (bar == null || bar.bar.expenseId != expenseId || bar.undoing) return
        undoTimer?.cancel()
        local.update { state -> state.copy(incomeBar = state.incomeBar?.takeIf { it.serial == bar.serial }?.copy(undoing = true)) }
        viewModelScope.launch {
            val asksAgain = writes.withLock {
                val before = answers.remove(expenseId) ?: return@withLock false
                expenses.undoIncome(before)
                val askedAt = before.askedAt ?: return@withLock false
                settings.addIncomeAsk(expenseId, askedAt)
                expenses.incomeAskStands(expenseId, open.first().added)
            }
            local.update { state ->
                val shown = state.incomeBar
                state.copy(
                    answered = state.answered - expenseId,
                    incomeBar = if (shown?.serial == bar.serial) shown.copy(undoWritten = true).takeIf { asksAgain } else shown,
                )
            }
        }
    }

    /** Once Undo's write ended and the question is back, the income bar is done, as [endUndoneBar]. */
    private fun endUndoneIncomeBar(bar: IncomeBarShown?, asked: List<AskedMoney>) {
        if (bar == null || !bar.backOnList(asked)) return
        local.update { if (it.incomeBar == bar) it.copy(incomeBar = null) else it }
    }

    /**
     * Home is in front again (1.0.0 part A, S8): payment notifications' state is read again, as Android's access or the
     * apps on this phone may have changed while the person was away. 1.0.0 part I: Home's questions are checked again too
     * (something may have been counted, linked or deleted meanwhile), and a Count as income sheet opened over Home is
     * closed: what it counted is given to [onIncomeCounted] first. 1.0.0 part G5: after [SWITCHED_BAR_SEEN_MILLIS] in
     * front, the switched bar Home shows counts as seen, and goes when Home is left ([onHomeLeft]).
     */
    fun onResumed() {
        shownAgain.update { it + 1 }
        local.update { it.copy(counting = null, inFront = true) }
        switchedTimer?.cancel()
        switchedSeen = false
        switchedTimer = viewModelScope.launch {
            sleep(SWITCHED_BAR_SEEN_MILLIS)
            switchedSeen = true
        }
    }

    /**
     * Home is not in front any more: the Count as income sheet is over it, another screen opened, or the phone was left.
     * Home's questions stay on their list until it is ([onResumed]).
     */
    fun onPaused() {
        local.update { it.copy(inFront = false) }
    }

    /** Turns automatic tracking on from the tip when SMS access is already allowed. */
    fun onSmsAccessGranted() {
        viewModelScope.launch { settings.turnSmsTrackingOn(clock) }
    }

    private fun uiState(
        appSettings: AppSettings,
        now: Instant,
        read: InCurrency,
        lists: Lists,
        side: Side,
        split: SplitData,
    ): HomeUiState {
        val thisMonth = read.month
        val user = HomeUser(
            firstName = appSettings.userName?.substringBefore(' ')?.takeIf { it.isNotBlank() },
            avatarColor = SelfAvatarColor,
        )
        val today = now.atZone(clock.zone).toLocalDate()
        val info = side.family.info
        val note = noteOf(appSettings, now, side, thisMonth.currency)
        // 1.0.0 part G5: in another currency Home is the Me side (Family is rupees only, R5) and leaves out what is
        // rupees only (spec-G.md b7).
        val rupees = thisMonth.currency == Expense.INR
        val view = if (rupees) side.view else HomeView.Me
        if (view == HomeView.Family && info != null) {
            return familyMonthState(user, today, thisMonth.month, info, side.family.month, split.offline)
                .copy(whatsNew = side.local.whatsNew, note = note, switched = lists.switched?.takeIf { it.shown == Expense.INR })
        }
        val local = side.local
        // The payment just ignored is off the card from the tap, before the database says so, and stays off until
        // Undo's write ended and the waiting list has it again: then the card replaces the bar in one step.
        val bar = local.ignored?.takeUnless { it.isUndone(read) }
        val hidden = if (bar != null && !bar.undoWritten) local.ignoring + bar.payment.paymentId else local.ignoring
        val detected = read.waiting.filterNot { it.expense.id in hidden }
        val latest = read.latest
        val family = view == HomeView.Family
        val familyMonth = thisMonth.added.filter { it.expense.isFamily }
        val shownLatest = if (family) familyMonth.take(LATEST_LIMIT) else latest
        val latestItems = shownLatest.map { it.toActivityItem(lists.splitLabels, lists.lendLabels, openCurrency = thisMonth.currency) }
        val manual = appSettings.trackingMode == TrackingMode.MANUAL
        // 1.0.0 part A (A 17): in manual mode payments read from notifications wait here too while that feature is on.
        val cardShown = !manual || appSettings.paymentNotificationsOn
        // The waiting list is oldest first, as on Review payments; the oldest waits longest, so it is shown.
        val card = detected.firstOrNull()?.takeIf { cardShown }
            ?.toDetectedPayment(
                now, detected.size - 1, split.lastSplit?.takeIf { it.currency == thisMonth.currency }?.with, read.borrowed, thisMonth.addedCurrencies,
            )
        // Manual mode has a payment card only while payment notifications are on (A 17); else nothing to ignore.
        val ignored = bar?.payment?.takeIf { cardShown }
        // 1.0.0 part I (spec-I.md b3): on the Me side in rupees, behind a payment card and any bar (payments first).
        val asksHere = rupees && !family && cardShown
        val incomeBar = local.incomeBar?.takeIf { asksHere && !it.backOnList(lists.asked) }?.bar
        val question = if (asksHere && card == null && ignored == null && incomeBar == null) {
            // While the sheet opened from the question is up, the question stays as it was behind it.
            local.counting ?: questionOf(lists.asked, local.answered, now)
        } else {
            null
        }
        val content = when {
            // 1.0.0 part G5 (G 194): another currency with nothing listed and no payment card, in either mode.
            !rupees && card == null && latest.isEmpty() -> HomeContent.StartFresh
            // 02 draws no split tiles, also for someone who splits (its Latest has a Flat 302 share).
            manual -> HomeContent.Manual(
                // Two yellow cards never show together: the tip waits until the note's "Got it" (spec b9, D 74). It is
                // about bank SMS in rupees: none in another currency (spec-G.md b7, G 201). It waits behind Home's question
                // too (1.0.0 part I, I 265).
                showTrackingTip = rupees && !local.tipDismissed && note == null && question == null,
                latest = latestItems,
                detected = card,
            )
            !family && detected.isEmpty() && latest.isEmpty() && lists.cardBills.isEmpty() -> HomeContent.StartFresh
            else -> HomeContent.Tracking(
                detected = card,
                // Groups are in rupees (spec-G.md decision 7): no GROUPS and no tiles in another currency (G 196, G 200).
                splitTotals = split.totals.takeIf { rupees },
                latest = latestItems,
            )
        }
        return HomeUiState(
            user = user,
            today = today,
            view = view,
            month = thisMonth.month,
            spentMinor = if (family) familyMonth.sumOf { it.expense.familySpend() } else thisMonth.spentMinor,
            offline = split.offline,
            content = content,
            // No family on this phone: the person's own Family expenses, and the card that sets one up (51).
            familyCard = if (family) FamilyCard.SetUp else null,
            familyCaption = if (family) FamilyCaption.Local else null,
            // Card bills are the person's own, on the Me side only (D16 hides them in manual mode, in the reader), and in
            // rupees only (spec-G.md decision 7).
            cardBills = if (family || !rupees) emptyList() else lists.cardBills,
            billPaidNotices = if (family || !rupees) emptyList() else lists.paidNotices,
            ignored = ignored,
            whatsNew = local.whatsNew,
            // Loans are the person's own: on the Me side only, while something is still to come back (C 50) or, 1.0.0
            // part E3, still to give back (spec-E.md b12, E 146, E 147).
            lent = if (family) null else LentEntry.of(read.lend, thisMonth.currency),
            note = note,
            // Family is rupees only (spec-G.md decision 7).
            currency = if (family) Expense.INR else thisMonth.currency,
            // 1.0.0 part G5 (b11): with the payment card's gate in manual mode.
            waitingElsewhere = read.waitingElsewhere?.takeIf { cardShown },
            switched = lists.switched?.takeIf { it.shown == (if (family) Expense.INR else thisMonth.currency) },
            // 1.0.0 part I (spec-I.md b8, b11): the person's own income, never on the Family side.
            incomeMinor = if (family) null else thisMonth.incomeMinor,
            question = question,
            incomeBar = incomeBar,
        )
    }

    /**
     * Home's question about the newest of [asked] that [answered] says nothing about, neither the money in nor its payer
     * (what else they sent leaves the list once it is checked again), with how many wait after it, or null for none. One
     * that arrived more than 30 days before [now] is not asked any more ([IncomeAsk.KEEP]; the list drops it at the next
     * start of the app), nor one whose payer lost its name.
     */
    private fun questionOf(asked: List<AskedMoney>, answered: Map<Long, String?>, now: Instant): IncomeQuestion? {
        val oldest = now.minus(IncomeAsk.KEEP)
        val waiting = asked.filter { (row, arrivedAt) ->
            val payer = row.expense.payee
            row.expense.id !in answered && payer != null && payer !in answered.values && !arrivedAt.isBefore(oldest)
        }
        val newest = waiting.firstOrNull()?.row ?: return null
        val money = newest.expense
        return IncomeQuestion(
            id = money.id,
            payer = money.payee.orEmpty(),
            amountMinor = money.amountMinor,
            accountLast4 = newest.account?.last4,
            arrivedAt = (money.smsReceivedAt ?: money.occurredAt).atZone(clock.zone).toLocalDateTime(),
            app = PaymentApps.of(money.notificationApp),
            moreAfter = waiting.size - 1,
        )
    }

    /**
     * The note about the banks' SMS for small payments (spec b9), or null: shown once onboarding is done, until "Got
     * it". Its words follow [now] (India) and the tracking mode; its rows follow the Quick add tile and payment
     * notifications. It is about rupee payments, so Home in another [currency] does not show it (plan-1.0.md 2.1,
     * "Another currency"); back in rupees it is there again until "Got it".
     */
    private fun noteOf(appSettings: AppSettings, now: Instant, side: Side, currency: String): SmsCutNote? {
        if (!appSettings.onboardingDone || appSettings.smsCutNoteDismissed || side.local.noteGotIt) return null
        if (currency != Expense.INR) return null
        return SmsCutNote(
            date = noteDateAt(now),
            manual = appSettings.trackingMode == TrackingMode.MANUAL,
            tileAdded = appSettings.quickTileAdded,
            notifications = side.notifications,
            sheet = side.local.noteSheet,
        )
    }

    /**
     * The Family side with a family (06-family/02 to 07): the family month's total and count, the card while an invite
     * is out or the person is alone, and By person, Top categories and Latest. While the month loads for the first time
     * no card shows: who is in is not known yet.
     */
    private fun familyMonthState(
        user: HomeUser,
        today: LocalDate,
        month: YearMonth,
        info: FamilyInfo,
        familyMonth: FamilyMonth?,
        offline: Boolean,
    ): HomeUiState {
        val count = familyMonth?.count ?: 0
        val partner = info.partner
        val content = HomeContent.FamilyMonth(
            load = info.load,
            people = familyMonth?.people.orEmpty(),
            topCategories = familyMonth?.topCategories.orEmpty(),
            latest = familyMonth?.latest.orEmpty(),
        )
        return HomeUiState(
            user = user,
            today = today,
            view = HomeView.Family,
            month = month,
            spentMinor = familyMonth?.totalMinor ?: 0,
            offline = offline,
            content = content,
            familyCard = when {
                content.loading -> null
                info.state == FamilyState.WAITING -> FamilyCard.Waiting
                info.state == FamilyState.ALONE -> FamilyCard.Invite(info.name)
                else -> null
            },
            familyCaption = if (partner != null) {
                FamilyCaption.Together(info.me.shortName, partner.shortName, count)
            } else {
                FamilyCaption.Alone(count)
            },
        )
    }

    /**
     * What a Family expense adds to the family's month: the whole amount of an Indian rupee debit; nothing for a card
     * bill payment, which is not spending (its row still shows, with "Not counted").
     */
    private fun Expense.familySpend(): Long =
        if (direction == Direction.DEBIT && currency == Expense.INR && category.countsAsSpending) amountMinor else 0

    private fun ExpenseWithAccount.toDetectedPayment(
        now: Instant,
        othersWaiting: Int,
        lastSplitWith: String?,
        borrowed: BorrowedOpen,
        added: Set<String>,
    ): DetectedPayment {
        // A card bill payment is never split: no Split button, and no "split with … last time" line either. 1.0.0 part
        // G5: nor one in another currency than rupees (splits are in rupees, spec-G.md b7, G 195).
        val splittable = expense.category.countsAsSpending && expense.currency == Expense.INR
        // 1.0.0 part E2 (spec-E.md b6, b7, E 112): a payment that can be paying back money borrowed; its hint takes the
        // place of "Last time you split …" when both apply.
        val payBack = PayBackFaces.of(expense, borrowed, now.atZone(clock.zone).toLocalDate())
        return DetectedPayment(
            id = expense.id,
            merchant = expense.payee,
            payeeWording = expense.payeeWording(),
            amountMinor = expense.amountMinor,
            accountLast4 = account?.last4,
            seenAt = seenAt(expense, now),
            lastSplitWith = lastSplitWith.takeIf { splittable && payBack?.hint == null },
            othersWaiting = othersWaiting,
            splittable = splittable,
            // 1.0.0 part G5 (questions.md CL-2, CL-7): with the added currencies, as PayBackFaces reads them.
            lendable = LendMath.canLend(expense, added),
            currency = expense.currency,
            app = PaymentApps.of(expense.notificationApp),
            payBack = payBack,
        )
    }

    private fun seenAt(expense: Expense, now: Instant): SeenAt {
        val seen = expense.smsReceivedAt ?: expense.occurredAt
        val ago = Duration.between(seen, now)
        val seenDay = seen.atZone(clock.zone).toLocalDate()
        return when {
            ago < Duration.ofMinutes(1) -> SeenAt.Now
            ago < Duration.ofHours(1) -> SeenAt.MinutesAgo(ago.toMinutes().toInt())
            seenDay == now.atZone(clock.zone).toLocalDate() -> SeenAt.HoursAgo(ago.toHours().toInt())
            else -> SeenAt.OnDate(seenDay)
        }
    }

    /**
     * What Home reads in one currency ([MonthData.currency]).
     *
     * @param month the current month's figures.
     * @param waiting the payments that wait in it, oldest first.
     * @param latest LATEST.
     * @param borrowed 1.0.0 part E2 (S12): the borrowed loans open in it, for the payment card's "Lent or paid back" and its
     * hint (spec-E.md b6, b7).
     * @param lend both sides of lending in it.
     * @param waitingElsewhere what waits in the other currencies.
     */
    private data class InCurrency(
        val month: MonthData,
        val waiting: List<ExpenseWithAccount>,
        val latest: List<ExpenseWithAccount>,
        val borrowed: BorrowedOpen,
        val lend: LendSummary,
        val waitingElsewhere: WaitingElsewhere?,
    ) {
        /** Whether a payment in [currency] is listed in what this read ([OpenCurrency.lists]). */
        fun lists(currency: String): Boolean = OpenCurrency(month.currency, month.addedCurrencies).lists(currency)
    }

    /** The current month, its counted spending, its added expenses, newest first, and its income. */
    private data class MonthData(
        val month: YearMonth,
        val spentMinor: Long,
        val added: List<ExpenseWithAccount>,
        val incomeMinor: Long,
        val currency: String = Expense.INR,
        val addedCurrencies: Set<String> = setOf(Expense.INR),
    )

    /**
     * What each split payment is part of, the card bills, the bills Card bill payments just closed, what lending says about
     * each payment, the switched bar and the money in Home may ask about (newest arrival first).
     */
    private data class Lists(
        val splitLabels: Map<String, SplitLabel>,
        val cardBills: List<CardBillSummary> = emptyList(),
        val paidNotices: List<BillPaidNotice> = emptyList(),
        val lendLabels: Map<Long, LendLabel> = emptyMap(),
        val switched: SwitchedBar? = null,
        val asked: List<AskedMoney> = emptyList(),
    )

    /** Money in Home may ask about, with the time its question list keeps for it. */
    private data class AskedMoney(val row: ExpenseWithAccount, val arrivedAt: Instant)

    /**
     * What splitting adds to Home.
     *
     * @param totals the split tiles, or null to leave them out.
     * @param lastSplit the group the waiting payment's merchant was split with last time, or null.
     * @param offline true while signed in with no connection: the offline banner shows.
     */
    private data class SplitData(val totals: SplitTotals? = null, val lastSplit: LastSplit? = null, val offline: Boolean = false)

    /** The group or friend ([with]) the oldest payment waiting in [currency] was split with last time, or null for none. */
    private data class LastSplit(val currency: String, val with: String?)

    /**
     * What only this screen decides.
     *
     * @param tipDismissed whether the tip was put away this session.
     * @param ignored "Payment ignored" with Undo, or null for none.
     * @param ignoring the payments ignored here whose write has not ended yet, kept off the card meanwhile.
     * @param whatsNew "Updated to 0.3.3" and its sheet, or null for none.
     * @param noteSheet what the note's banner opened over Home, or null for nothing.
     * @param noteGotIt "Got it" was tapped on the note: it is gone before the settings say so.
     * @param askingForTile Android's add-tile dialog, asked from the note, has not answered yet.
     * @param incomeBar what was just answered to Home's question, with Undo, or null for none.
     * @param answered the money in "Not income" was said about here with its payer, never asked about again unless Undo
     * brings it back; a null payer for one that could not be answered any more.
     * @param counting the question whose "Income" opened the Count as income sheet, kept behind it; null for none.
     * @param inFront Home is the screen in front, with nothing over it ([onResumed] to [onPaused]).
     * @param barComing the sheet counted money in this Home did not ask about (Android stopped the app under the sheet):
     * its bar shows once the payment is read.
     */
    private data class LocalState(
        val tipDismissed: Boolean = false,
        val ignored: IgnoredBar? = null,
        val ignoring: Set<Long> = emptySet(),
        val whatsNew: WhatsNewBar? = null,
        val noteSheet: NoteSheet? = null,
        val noteGotIt: Boolean = false,
        val askingForTile: Boolean = false,
        val incomeBar: IncomeBarShown? = null,
        val answered: Map<Long, String?> = emptyMap(),
        val counting: IncomeQuestion? = null,
        val inFront: Boolean = false,
        val barComing: Boolean = false,
    ) {
        /**
         * A question that no longer stands may leave the list for good (spec-I.md b3). Not while an income bar shows, is on
         * its way or can still come (the sheet is open, or the money in's page, with its own Undo): a payer rule just written
         * makes that payer's other questions fail, and Undo must find them on the list (W11 review, BW11-1).
         */
        val mayDropQuestions: Boolean get() = inFront && incomeBar == null && !barComing && counting == null
    }

    /**
     * An income bar.
     *
     * @param bar what it says.
     * @param serial which one it is, counted up.
     * @param undoing Undo was tapped: the bar stays, doing nothing more, until the question is back.
     * @param undoWritten Undo's write ended with the question on the list again.
     */
    private data class IncomeBarShown(
        val bar: HomeIncomeBar,
        val serial: Int,
        val undoing: Boolean = false,
        val undoWritten: Boolean = false,
    ) {
        /** Undo is done: the question is back, so it shows instead of the bar. */
        fun backOnList(asked: List<AskedMoney>): Boolean = undoWritten && asked.any { it.row.expense.id == bar.expenseId }
    }

    /**
     * "Payment ignored" for [payment].
     *
     * @param undoing Undo was tapped: the bar stays, doing nothing more, until the payment is back on the card.
     * @param undoWritten Undo's write ended with the payment waiting again.
     */
    private data class IgnoredBar(val payment: IgnoredPayment, val undoing: Boolean = false, val undoWritten: Boolean = false) {
        /**
         * Undo is done: the waiting list has the payment again, so the card shows instead of the bar. The payment of
         * another currency than the one Home shows now (the Family link opened rupees under the bar) waits in its own: its
         * card does not come here, so the bar just goes (W14, CL-15).
         */
        fun isUndone(read: InCurrency): Boolean =
            undoWritten && (read.waiting.any { it.expense.id == payment.paymentId } || !read.lists(payment.currency))
    }

    private fun DetectedPayment.toIgnored() =
        IgnoredPayment(paymentId = id, merchant = merchant, payeeWording = payeeWording, amountMinor = amountMinor, currency = currency)

    /** The family on this phone ([info]) and its month this month; both null without a family. */
    private data class FamilyData(val info: FamilyInfo?, val month: FamilyMonth?)

    /** The toggle side, what only this screen decides, the family and payment notifications. */
    private data class Side(
        val view: HomeView,
        val local: LocalState,
        val family: FamilyData,
        val notifications: PaymentNotificationsNote = PaymentNotificationsNote.Off,
    )

    private companion object {
        /** How many of the newest expenses Home lists. */
        const val LATEST_LIMIT = 5

        /** How long the reads stay active after the screen stops watching, so a rotation does not restart them. */
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** How long a payment card is there before Ignore takes it: longer than a double tap, as Save on Needs review. */
        const val IGNORE_AFTER_MILLIS = 800L

        /**
         * How long Home stays in front before its switched bar counts as seen: a link opens its screen over Home within
         * a moment, so Home left then does not end the bar the person has not seen yet.
         */
        const val SWITCHED_BAR_SEEN_MILLIS = 1_500L
    }
}
