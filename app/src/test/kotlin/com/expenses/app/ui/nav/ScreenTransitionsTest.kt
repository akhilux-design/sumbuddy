package com.expenses.app.ui.nav

import com.expenses.app.ui.nav.ScreenKind.Modal
import com.expenses.app.ui.nav.ScreenKind.Push
import com.expenses.app.ui.nav.ScreenKind.Result
import com.expenses.app.ui.nav.ScreenKind.Tab
import java.io.File
import kotlin.reflect.KClass
import org.junit.Assert.assertEquals
import org.junit.Test

/** Every route has the kind of `docs/motion.md` 2.1, and each pair of kinds gives the move of the design's patterns. */
class ScreenTransitionsTest {
    private val expectedKinds: Map<KClass<*>, ScreenKind> = mapOf(
        Welcome::class to Push,
        SignIn::class to Modal,
        SignInName::class to Push,
        YourName::class to Push,
        PrivacyPromise::class to Push,
        SmsPermission::class to Push,
        SmsRestricted::class to Push,
        NotificationPermission::class to Push,
        HowFarBack::class to Push,
        Scanning::class to Push,
        NothingFound::class to Push,
        ConfirmAccounts::class to Push,
        Home::class to Tab,
        Groups::class to Tab,
        // 1.0.0 part J (S26): the plus in the bar.
        AddTab::class to Tab,
        Activity::class to Tab,
        You::class to Tab,
        AddToExpenses::class to Push,
        ChooseCategory::class to Modal,
        ExpenseAdded::class to Result,
        ExpenseDetail::class to Push,
        AddExpense::class to Modal,
        ReviewPayments::class to Push,
        NeedsReview::class to Push,
        MonthView::class to Push,
        AccountsAndCards::class to Push,
        WhatWeHaveRead::class to Push,
        TrackingStartDate::class to Push,
        TurnOnSmsTracking::class to Push,
        TurnOnSmsRestricted::class to Push,
        GroupPage::class to Push,
        GroupSettings::class to Push,
        NewGroup::class to Modal,
        AddFriend::class to Modal,
        JoinGroup::class to Push,
        SplitPayment::class to Push,
        SplitTyped::class to Push,
        ChoosePeople::class to Push,
        SplitAdded::class to Result,
        RecurringSplitOffer::class to Push,
        SettleUp::class to Push,
        MarkAsPaid::class to Push,
        PaymentMatch::class to Push,
        BalanceCleared::class to Result,
        RemindOnWhatsApp::class to Push,
        CardBillView::class to Push,
        ImportSplitwise::class to Modal,
        GroupImported::class to Result,
        YouAccount::class to Push,
        SetUpFamily::class to Push,
        FamilySettings::class to Push,
        FamilyMonthView::class to Push,
        Categories::class to Push,
        NewCategory::class to Push,
        EditCategory::class to Push,
        Statistics::class to Push,
        StatisticsCategory::class to Push,
        AppUpdate::class to Push,
        LendPayment::class to Modal,
        LoanAdded::class to Result,
        Lent::class to Push,
        LoanPage::class to Push,
        RepaidMatch::class to Push,
        LoanRepaid::class to Result,
        LentPerson::class to Push,
        AddLoan::class to Modal,
        EditLoan::class to Modal,
        // 1.0.0 part E1 (S11).
        BorrowPayment::class to Modal,
        // 1.0.0 part A (S6): Payment notifications.
        PayNotifIntro::class to Push,
        PayNotif::class to Push,
        // 1.0.0 part E2 (W4 lane 2).
        PayBack::class to Modal,
        PaidBack::class to Result,
        // 1.0.0 part G1 prepared (W4 lane 2): Add a currency.
        AddCurrency::class to Push,
        // 1.0.0 part F prepared (W5 lane 2): the photo viewer.
        ExpensePhoto::class to Push,
    )

    @Test fun everyRouteMapsToItsKind() {
        expectedKinds.forEach { (route, kind) -> assertEquals(route.java.simpleName, kind, screenKindOf(route)) }
    }

    /** A new route in Routes.kt must be added to the table above, so someone decides how it moves. */
    @Test fun theTableCoversEveryRoute() {
        // Two graphs, a result handed back, and a sheet in its own window that moves by itself (1.0.0 part I: the screen
        // under it does not move).
        val notScreens = setOf("OnboardingGraph", "MainGraph", "AddedFriend", "CountAsIncome")
        val declared = Regex("""@Serializable\s+data (?:object|class) (\w+)""")
            .findAll(File("src/main/kotlin/com/expenses/app/ui/nav/Routes.kt").readText())
            .map { it.groupValues[1] }
            .filterNot { it in notScreens }
            .toSortedSet()
        assertEquals(declared, expectedKinds.keys.map { it.java.simpleName }.toSortedSet())
    }

    @Test fun anUnlistedRouteIsAPush() {
        assertEquals(Push, screenKindOf(String::class))
    }

    @Test fun tabToTabMovesInsideTheTabs() {
        assertEquals(Move.Tab, move(Tab, Tab, pop = false))
        assertEquals(Move.Tab, move(Tab, Tab, pop = true))
        assertEquals(Move.None, move(Tab, Tab, pop = false, reducedMotion = true))
    }

    @Test fun forwardMoves() {
        assertEquals(Move.Forward, move(Tab, Push, pop = false))
        assertEquals(Move.Forward, move(Push, Push, pop = false))
        assertEquals(Move.Forward, move(Modal, Push, pop = false)) // Sign in > Your name
        assertEquals(Move.Forward, move(Result, Push, pop = false))
        assertEquals(Move.ModalRise, move(Tab, Modal, pop = false))
        assertEquals(Move.ModalRise, move(Push, Modal, pop = false))
        assertEquals(Move.ModalRise, move(Result, Modal, pop = false))
        assertEquals(Move.Forward, move(Modal, Modal, pop = false)) // New group > Add friend, Import
        assertEquals(Move.Arrive, move(Modal, Result, pop = false)) // Add expense > Expense added
        assertEquals(Move.Arrive, move(Push, Result, pop = false))
        assertEquals(Move.Arrive, move(Tab, Result, pop = false))
        assertEquals(Move.Arrive, move(Result, Tab, pop = false)) // Group imported > Done > Groups
        assertEquals(Move.Arrive, move(Push, Tab, pop = false)) // finishing onboarding > Home
        assertEquals(Move.Arrive, move(Modal, Tab, pop = false))
    }

    @Test fun popMoves() {
        assertEquals(Move.Back, move(Push, Tab, pop = true))
        assertEquals(Move.Back, move(Push, Push, pop = true))
        assertEquals(Move.Back, move(Push, Modal, pop = true)) // Your name > back to Sign in
        assertEquals(Move.Back, move(Tab, Push, pop = true))
        assertEquals(Move.Back, move(Modal, Modal, pop = true)) // Add friend > back to New group
        assertEquals(Move.ModalDrop, move(Modal, Tab, pop = true))
        assertEquals(Move.ModalDrop, move(Modal, Push, pop = true))
        assertEquals(Move.ModalDrop, move(Modal, Result, pop = true))
        ScreenKind.entries.forEach { to -> assertEquals("$to", Move.FadeThrough, move(Result, to, pop = true)) }
    }

    @Test fun backSwipesSettleOnlyWhereTheyShowAPreview() {
        assertEquals(setOf(Move.Back, Move.FadeThrough, Move.ModalDrop), Move.entries.filter { it.previewsBack }.toSet())
        assertEquals(true, move(Push, Tab, pop = true).previewsBack)
        assertEquals(true, move(Result, Push, pop = true).previewsBack)
        assertEquals(true, move(Modal, Tab, pop = true).previewsBack)
        assertEquals(false, move(Tab, Tab, pop = true).previewsBack) // Groups > back to Home: no preview
        assertEquals(false, move(Push, Tab, pop = true, reducedMotion = true).previewsBack)
    }

    @Test fun reducedMotionNeverMoves() {
        ScreenKind.entries.forEach { from ->
            ScreenKind.entries.forEach { to ->
                listOf(false, true).forEach { pop ->
                    assertEquals("$from > $to pop=$pop", Move.None, move(from, to, pop, reducedMotion = true))
                }
            }
        }
    }
}
