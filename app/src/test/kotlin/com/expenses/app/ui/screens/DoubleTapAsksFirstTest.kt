package com.expenses.app.ui.screens

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.ui.components.LocalSelfPhoto
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.cardbill.CardBillEvent
import com.expenses.app.ui.screens.cardbill.CardBillSamples
import com.expenses.app.ui.screens.cardbill.CardBillScreen
import com.expenses.app.ui.screens.currency.AddCurrencyEvent
import com.expenses.app.ui.screens.currency.AddCurrencyList
import com.expenses.app.ui.screens.currency.AddCurrencyRow
import com.expenses.app.ui.screens.currency.AddCurrencyScreen
import com.expenses.app.ui.screens.currency.AddCurrencyUiState
import com.expenses.app.ui.screens.currency.KeepApartAsk
import com.expenses.app.ui.screens.grouppage.DeleteRow
import com.expenses.app.ui.screens.grouppage.FriendSheet
import com.expenses.app.ui.screens.grouppage.GroupPageSamples
import com.expenses.app.ui.screens.grouppage.GroupSettingsEvent
import com.expenses.app.ui.screens.grouppage.GroupSettingsScreen
import com.expenses.app.ui.screens.grouppage.PersonKind
import com.expenses.app.ui.screens.grouppage.PersonRow
import com.expenses.app.ui.screens.grouppage.SettingsConfirm
import com.expenses.app.ui.screens.home.HomeEvent
import com.expenses.app.ui.screens.home.HomeSamples
import com.expenses.app.ui.screens.home.HomeScreen
import com.expenses.app.ui.screens.lend.LendSamples
import com.expenses.app.ui.screens.lend.LoanEvent
import com.expenses.app.ui.screens.lend.LoanQuestion
import com.expenses.app.ui.screens.lend.LoanScreen
import com.expenses.app.ui.screens.lend.LoanSheet
import com.expenses.app.ui.screens.lend.LoanUiState
import com.expenses.app.ui.screens.onboarding.AllowNotificationsScreen
import com.expenses.app.ui.screens.onboarding.HowFarBackEvent
import com.expenses.app.ui.screens.onboarding.HowFarBackScreen
import com.expenses.app.ui.screens.onboarding.OnboardingSamples
import com.expenses.app.ui.screens.onboarding.PrivacyPromiseScreen
import com.expenses.app.ui.screens.onboarding.YourNameEvent
import com.expenses.app.ui.screens.onboarding.YourNameScreen
import com.expenses.app.ui.screens.payment.AddToExpensesEvent
import com.expenses.app.ui.screens.payment.AddToExpensesScreen
import com.expenses.app.ui.screens.payment.AddToExpensesUiState
import com.expenses.app.ui.screens.payment.ExpenseDetailEvent
import com.expenses.app.ui.screens.payment.ExpenseDetailScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailUiState
import com.expenses.app.ui.screens.payment.PaymentSamples
import com.expenses.app.ui.screens.you.YouAccountDialog
import com.expenses.app.ui.screens.you.YouAccountEvent
import com.expenses.app.ui.screens.you.YouAccountScreen
import com.expenses.app.ui.screens.you.YouAccountUiState
import com.expenses.app.ui.shell.MainScaffold
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A double tap on what opens a question, a sheet or a page only opens it: the button that answers it comes up under the
 * finger, and does nothing for its first half second. Before, the second tap deleted the group, marked the loan as repaid
 * or sent the reminders, and nobody had read the question. Made-up names and sums only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so the buttons are where they are on a phone
open class DoubleTapAsksFirstTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<Any>()

    /** A taller phone than 360 x 800. */
    protected open val tall = false

    /** The bar at the bottom in dp: 24 for gestures, 48 for the three buttons. The status bar is 24. */
    protected open val navigationBar = 24

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { AppTheme(dark = false) { content() } }
        compose.waitForIdle()
        giveBars()
        compose.mainClock.autoAdvance = false
    }

    /** Every window drawn now, a dialog's too, hears of the phone's bars. */
    private fun giveBars() {
        val density = compose.density.density
        val views = compose.onAllNodes(isRoot()).fetchSemanticsNodes().mapNotNull { (it.root as? ViewRootForTest)?.view }
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (24 * density).toInt(), 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (navigationBar * density).toInt()))
                .build()
            views.forEach { ViewCompat.dispatchApplyWindowInsets(it, insets) }
        }
        compose.waitForIdle()
    }

    private fun pass(millis: Long) = compose.mainClock.advanceTimeBy(millis)

    /** The button or row [text] of the window or sheet on top. */
    private fun node(text: String): SemanticsNode =
        compose.onAllNodes((hasText(text) or hasContentDescription(text, substring = true)) and hasClickAction()).fetchSemanticsNodes().last()

    /** A tap in the window on top, as a finger does. */
    private fun tap(spot: Offset) {
        val roots = compose.onAllNodes(isRoot())
        roots[roots.fetchSemanticsNodes().lastIndex].performTouchInput { click(spot) }
    }

    private fun scrollToTheEnd() = repeat(4) {
        compose.onAllNodes(hasScrollAction())[0].performTouchInput { swipeUp() }
        pass(1_500)
    }

    /**
     * Two taps on [first], at [across] of its width and [down] of its height, only do [opens], however quick; a moment later [then], which comes up
     * near there, does [answers]. [reset] puts the page back.
     */
    private fun onlyOpens(
        first: String,
        opens: Any,
        then: String,
        answers: Any,
        reset: () -> Unit,
        across: Float = 0.5f,
        down: Float = 0.5f,
        atTheEnd: Boolean = false,
    ) {
        fun openedBy(second: (Offset) -> Unit): List<Any> {
            compose.runOnIdle { reset() }
            compose.waitForIdle()
            pass(SETTLE)
            if (atTheEnd) scrollToTheEnd()
            giveBars()
            pass(SETTLE)
            events.clear()
            val spot = node(first).boundsInRoot.let { Offset(it.left + it.width * across, it.top + it.height * down) }
            tap(spot)
            pass(FRAME)
            giveBars()
            second(spot)
            pass(SETTLE)
            return events.filter { it !in OnlyCloses }
        }
        val twice = GAPS.associateWith { gap ->
            openedBy { spot ->
                pass(gap - FRAME)
                tap(spot)
            }
        }
        assertEquals("$first twice, by the gap in ms", GAPS.associateWith { listOf(opens) }, twice)
        val answered = openedBy {
            pass(SETTLE)
            tap(node(then).boundsInRoot.center)
        }
        assertEquals("$first, then $then", listOf(opens, answers), answered)
    }

    // The loan page.

    private fun loan(loan: LoanUiState.Shown, first: String, opens: LoanEvent, then: String, answers: LoanEvent, down: Float = 0.5f) {
        var state by mutableStateOf(loan)
        show {
            LoanScreen(
                state = state,
                onEvent = {
                    events += it
                    when (it) {
                        LoanEvent.MarkRepaid -> state = state.copy(asking = LoanQuestion.MarkRepaid)
                        is LoanEvent.RemoveRepayment -> state = state.copy(asking = LoanQuestion.RemoveRepayment(it.repaymentId, 100_000, fromSms = false))
                        LoanEvent.AddRepayment -> state = state.copy(sheet = LoanSheet.AddRepayment(amountText = "3000", date = state.today))
                        else -> Unit
                    }
                },
            )
        }
        onlyOpens(first, opens, then, answers, { state = loan }, down = down)
    }

    @Test fun markAsRepaidOnMoneyLent() =
        loan(LendSamples.loanRahulPart, "Mark as repaid", LoanEvent.MarkRepaid, "Mark as repaid", LoanEvent.ConfirmMarkRepaid)

    @Test fun markAsRepaidOnMoneyBorrowed() =
        loan(LendSamples.loanSneha, "Mark as repaid", LoanEvent.MarkRepaid, "Mark as repaid", LoanEvent.ConfirmMarkRepaid)

    /** The amount is filled in, and "Add repayment" passes under the finger as the sheet rises. */
    @Test fun addARepaymentOnMoneyLent() =
        loan(LendSamples.loanRahulPart, "Add a repayment", LoanEvent.AddRepayment, "Add repayment", LoanEvent.SaveRepayment, down = 0.1f)

    @Test fun addARepaymentOnMoneyBorrowed() =
        loan(LendSamples.loanSneha, "Add a repayment", LoanEvent.AddRepayment, "Add repayment", LoanEvent.SaveRepayment)

    /** "Remove" beside the repayment that stands where the question's own "Remove" opens. */
    @Test fun removeARepayment() {
        val repayment = LendSamples.loanKiran.repayments.first()
        val repaid = LendSamples.loanKiran.copy(repayments = List(if (tall) 3 else 2) { repayment.copy(repaymentId = 100L + it) })
        loan(repaid, "Remove", LoanEvent.RemoveRepayment(repaid.repayments.last().repaymentId), "Remove", LoanEvent.ConfirmRemove, down = 0.3f)
    }

    // Group settings.

    private fun friend(id: String, name: String) = PersonRow(id, name, PersonKind.FriendLinkSent, isOwner = false)

    /** Everyone is square, so the group can be left and deleted. */
    private val trip = GroupPageSamples.settings.copy(
        people = listOf(
            PersonRow("arjun", "Arjun Mehta", PersonKind.You, isOwner = true),
            PersonRow("rahul", "Rahul Menon", PersonKind.OnApp, isOwner = false),
            friend("priya", "Priya Nair"),
            friend("kiran", "Kiran Rao"),
            friend("sneha", "Sneha Iyer"),
            friend("vikram", "Vikram Shah"),
            friend("meera", "Meera Das"),
            friend("anil", "Anil Gupta"),
            friend("tara", "Tara Bose"),
        ),
        canLeave = true,
        delete = DeleteRow.Owner(canDelete = true),
    )

    private fun groupSettings(people: Int, check: (reset: () -> Unit) -> Unit) {
        val group = trip.copy(people = trip.people.take(people))
        var state by mutableStateOf(group)
        show {
            GroupSettingsScreen(
                state = state,
                onEvent = { event ->
                    events += event
                    when (event) {
                        GroupSettingsEvent.Leave -> state = state.copy(confirm = SettingsConfirm.Leave)
                        GroupSettingsEvent.Delete -> state = state.copy(confirm = SettingsConfirm.Delete)
                        is GroupSettingsEvent.PersonTapped ->
                            state = state.copy(sheet = FriendSheet(event.memberId, trip.people.first { it.memberId == event.memberId }.name))
                        else -> Unit
                    }
                },
            )
        }
        check { state = group }
    }

    @Test fun deleteGroupInAGroupOfThree() = groupSettings(people = 3) { reset ->
        onlyOpens("Delete group", GroupSettingsEvent.Delete, "Delete group", GroupSettingsEvent.Confirm, reset, down = if (tall) 0.7f else 0.3f)
    }

    @Test fun leaveGroupInAGroupOfFour() = groupSettings(people = 4) { reset ->
        onlyOpens("Leave group", GroupSettingsEvent.Leave, "Leave group", GroupSettingsEvent.Confirm, reset, down = if (tall) 0.7f else 0.3f)
    }

    @Test fun leaveGroupAtTheEndOfALargeGroup() = groupSettings(people = 6) { reset ->
        onlyOpens("Leave group", GroupSettingsEvent.Leave, "Leave group", GroupSettingsEvent.Confirm, reset, atTheEnd = true)
    }

    /** A friend's row low on the page: "Turn off link", which asks nothing, rises to it. */
    @Test fun aFriendLowOnThePage() = groupSettings(people = 9) { reset ->
        for (friend in if (tall) listOf("Anil Gupta" to "anil") else listOf("Vikram Shah" to "vikram", "Meera Das" to "meera")) {
            onlyOpens(friend.first, GroupSettingsEvent.PersonTapped(friend.second), "Turn off link", GroupSettingsEvent.TurnOffLink, reset)
        }
    }

    // The first start.

    @Test fun continueOnYourName() {
        var next by mutableStateOf(false)
        show {
            if (next) {
                PrivacyPromiseScreen(onAllow = { events += "allow" }, onTypeByHand = { events += "by hand" })
            } else {
                YourNameScreen(
                    state = OnboardingSamples.yourName,
                    onEvent = {
                        events += it
                        if (it == YourNameEvent.Continue) next = true
                    },
                    onBack = {},
                )
            }
        }
        onlyOpens("Continue", YourNameEvent.Continue, "Not now, I'll type them in", "by hand", { next = false })
        onlyOpens("Continue", YourNameEvent.Continue, "Allow SMS access", "allow", { next = false })
    }

    @Test fun notNowOnAllowNotifications() {
        var next by mutableStateOf(false)
        show {
            if (next) {
                HowFarBackScreen(state = OnboardingSamples.howFarBack, onEvent = { events += it }, onBack = {})
            } else {
                AllowNotificationsScreen(
                    onAllow = {},
                    onNotNow = {
                        events += "not now"
                        next = true
                    },
                )
            }
        }
        onlyOpens("Not now", "not now", "Continue", HowFarBackEvent.Continue, { next = false })
    }

    // The account.

    @Test fun deleteAccountAndData() {
        val account = YouAccountUiState(name = "Arjun Mehta", phone = "+91 90000 00001", upiId = "arjun@example")
        var state by mutableStateOf(account)
        show {
            CompositionLocalProvider(LocalSelfPhoto provides ImageBitmap(48, 48)) {
                YouAccountScreen(
                    state = state,
                    onEvent = {
                        events += it
                        if (it == YouAccountEvent.Delete) state = state.copy(dialog = YouAccountDialog.DELETE)
                    },
                )
            }
        }
        onlyOpens("Delete account and data", YouAccountEvent.Delete, "Delete everything", YouAccountEvent.ConfirmDelete, { state = account }, down = 0.7f)
    }

    // Add a currency.

    @Test fun aCurrencyLowOnThePage() {
        val rows = listOf(
            "USD" to "US dollar", "EUR" to "Euro", "GBP" to "British pound", "AED" to "UAE dirham", "SGD" to "Singapore dollar",
            "THB" to "Thai baht", "JPY" to "Japanese yen", "AUD" to "Australian dollar", "CAD" to "Canadian dollar", "CHF" to "Swiss franc",
        ).map { (code, name) -> AddCurrencyRow(code = code, name = name, added = false) }
        val list = AddCurrencyUiState(query = "", list = AddCurrencyList.Browse(suggested = rows.take(1), all = rows.drop(1)))
        var state by mutableStateOf(list)
        show {
            AddCurrencyScreen(
                state = state,
                onEvent = {
                    events += it
                    if (it is AddCurrencyEvent.Choose) state = state.copy(asking = KeepApartAsk(it.code, 2))
                },
                onBack = {},
            )
        }
        val low = if (tall) rows[6] else rows[5]
        val add = "Add " + if (tall) "Japanese yen" else "Thai baht"
        onlyOpens(low.name, AddCurrencyEvent.Choose(low.code), add, AddCurrencyEvent.ConfirmAdd, { state = list }, down = 0.3f)
    }

    // A card bill.

    /** The bill's row a little above the bottom bar: "Remind everyone" of its page sends at once. */
    @Test fun aCardBillOnHome() {
        val home = HomeSamples.default.copy(cardBills = HomeSamples.cardBills.cardBills)
        val scrolled = if (tall) 0 else 80
        var open by mutableStateOf(false)
        show {
            if (open) {
                CardBillScreen(state = CardBillSamples.default.copy(canMarkPaid = true), onEvent = { events += it })
            } else {
                MainScaffold(active = MainTab.Home, onSelect = {}) { padding ->
                    HomeScreen(
                        state = home,
                        listState = remember { LazyListState(0, (scrolled * compose.density.density).toInt()) },
                        contentPadding = padding,
                        onEvent = {
                            events += it
                            if (it is HomeEvent.OpenCardBill) open = true
                        },
                    )
                }
            }
        }
        onlyOpens(
            first = "HDFC Millennia bill",
            opens = HomeEvent.OpenCardBill(1),
            then = "Remind everyone",
            answers = CardBillEvent.RemindEveryone,
            reset = { open = false },
            down = if (tall) 0.8f else 0.5f,
        )
    }

    /** "Mark as paid" in the question, and "Remind everyone" under it once the question is gone. */
    @Test fun markAsPaidInTheCardBillsQuestion() {
        val asked = CardBillSamples.default.copy(canMarkPaid = true, confirmingMarkPaid = true)
        var state by mutableStateOf(asked)
        show {
            CardBillScreen(
                state = state,
                onEvent = {
                    events += it
                    if (it == CardBillEvent.ConfirmMarkPaid) state = CardBillSamples.paidByYou.copy(body = CardBillSamples.default.body)
                },
            )
        }
        onlyOpens("Mark as paid", CardBillEvent.ConfirmMarkPaid, "Remind everyone", CardBillEvent.RemindEveryone, { state = asked })
    }

    // Add to expenses.

    private fun addOrIgnore(waiting: ExpenseDetailUiState.Shown, form: AddToExpensesUiState.Form, add: String, across: Float = 0.5f) {
        var open by mutableStateOf(false)
        show {
            if (open) {
                AddToExpensesScreen(state = form, onEvent = { events += it })
            } else {
                ExpenseDetailScreen(
                    state = waiting,
                    onEvent = {
                        events += it
                        if (it == ExpenseDetailEvent.Review) open = true
                    },
                )
            }
        }
        onlyOpens("Add or ignore it", ExpenseDetailEvent.Review, add, AddToExpensesEvent.Add, { open = false }, across)
    }

    private val waitingCardBill = (PaymentSamples.expenseDetailCardBill as ExpenseDetailUiState.Shown).let {
        it.copy(details = it.details.copy(status = ExpenseStatus.DETECTED))
    }

    /** A card bill payment's form has "Add" alone, where "Add or ignore it" was. */
    @Test fun addOrIgnoreACardBillPayment() = addOrIgnore(waitingCardBill, PaymentSamples.addToExpensesCardBill as AddToExpensesUiState.Form, "Add")

    /** Any other payment's form has "Split it instead" and "Lent to a friend" there. */
    @Test fun addOrIgnoreAPayment() =
        addOrIgnore(waitingCardBill, PaymentSamples.addToExpenses as AddToExpensesUiState.Form, "Add to November", across = 0.25f)

    private companion object {
        /** From one tap of a double tap to the other. */
        val GAPS = listOf(100L, 200L, 350L)
        const val SETTLE = 1_000L
        const val FRAME = 17L

        /** A second tap that only closes what the first one opened does no harm. */
        val OnlyCloses = setOf(
            GroupSettingsEvent.CloseConfirm, GroupSettingsEvent.CloseSheet, YouAccountEvent.DismissDialog, LoanEvent.DismissQuestion,
            LoanEvent.CloseSheet, LoanEvent.PickRepaymentDate, AddCurrencyEvent.CancelAdd,
        )
    }
}

/** The same on a wider and taller phone. */
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class DoubleTapAsksFirstOnATallPhoneTest : DoubleTapAsksFirstTest() {
    override val tall = true
}

/** The same with the three buttons at the bottom. */
class DoubleTapAsksFirstWithThreeButtonsTest : DoubleTapAsksFirstTest() {
    override val navigationBar = 48
}
