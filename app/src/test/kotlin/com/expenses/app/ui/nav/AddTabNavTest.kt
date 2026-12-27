package com.expenses.app.ui.nav

import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.work.Configuration
import androidx.work.impl.WorkManagerImpl
import com.expenses.app.ExpensesApplication
import com.expenses.app.data.income.IncomeFixtures.moneyIn
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.settings.TrackingMode
import com.expenses.app.di.AppContainer
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.screens.home.HomeView
import com.expenses.app.ui.screens.payment.AddExpenseEvent
import com.expenses.app.ui.screens.payment.AddExpenseUiState
import com.expenses.app.ui.screens.payment.AddExpenseViewModel
import com.expenses.app.ui.screens.split.isTypedForm
import com.expenses.app.ui.screens.split.leaveSplit
import com.expenses.app.ui.shell.FollowTabs
import com.expenses.app.ui.shell.LocalTabMemory
import com.expenses.app.ui.shell.TabMemory
import com.expenses.app.ui.theme.AppTheme
import com.expenses.parser.Direction
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.reflect.KClass
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The Add tab in the app's own navigation (1.0.0 part J, S26; spec-J.md R5, R9, R20, R26 to R41 and the
 * edge cases of 3.3): the real [AppNavHost] with every screen, on the app's own container and database, tapped as a person
 * taps it. Where Back, Done and Undo lead; what is kept while the person is away, also when Android stops the app; and that
 * what was added is never there a second time. What the form keeps by itself is in `AddTabDraftTest`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp")
class AddTabNavTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: AppContainer get() = (RuntimeEnvironment.getApplication() as ExpensesApplication).container
    private lateinit var nav: NavHostController
    private val restore by lazy { StateRestorationTester(compose) }

    /** The ViewModels' home: a new one stands for a new process, which has none of the old ones. */
    private var process by mutableStateOf<ViewModelStoreOwner>(Process())

    /** Counts the starts that brought no page back: each has a back stack of its own. */
    private var freshStarts by mutableStateOf(0)

    private class Process : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    /** The phone's clock, some days on. */
    private class MovingClock(private val zone: ZoneId) : Clock() {
        var ahead: Duration = Duration.ZERO
        override fun getZone(): ZoneId = zone
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = Instant.now() + ahead
    }

    private lateinit var clock: MovingClock

    @Before fun onboarded() {
        // The Groups tab watches the sync's work; a real app starts WorkManager from its manifest. Taken away again after.
        WorkManagerImpl.setDelegate(WorkManagerImpl(RuntimeEnvironment.getApplication(), Configuration.Builder().build()))
        clock = MovingClock(app.clock.zone)
        AppContainer::class.java.getDeclaredField("clock").apply { isAccessible = true }.set(app, clock)
        runBlocking {
            app.settings.setTrackingMode(TrackingMode.MANUAL)
            app.settings.completeOnboarding()
        }
    }

    @After fun noWorkManager() = WorkManagerImpl.setDelegate(null)

    /** @param moving true with the animations on, as for most people. */
    private fun show(moving: Boolean = false) {
        restore.setContent {
            CompositionLocalProvider(LocalViewModelStoreOwner provides process) {
                AppTheme(dark = true, reducedMotion = !moving) {
                    val scope = rememberCoroutineScope()
                    val memory = remember { TabMemory(scope = scope) }
                    val open by remember { app.settings.openCurrency.map { it.code } }.collectAsState(null)
                    CompositionLocalProvider(LocalTabMemory provides memory, LocalOpenCurrency provides (open ?: Expense.INR)) {
                        nav = key(freshStarts) { rememberNavController() }
                        if (open != null) {
                            AppNavHost(nav, startAtOnboarding = false)
                            FollowTabs(nav, memory)
                        }
                    }
                }
            }
        }
        compose.runOnIdle { app.onForeground() }
        waitFor("Home") { on(Home::class) }
    }

    // ---- what a person does ----

    private fun tab(name: String) = compose.onNode(hasContentDescription(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

    private fun tap(tab: MainTab) {
        tab(tab.name).performClick()
        waitFor("the ${tab.name} tab") { on(tab.route::class) }
        if (tab == MainTab.Add) waitForForm()
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun type(amount: String, whatFor: String? = null) {
        amount().performTextInput(amount)
        if (whatFor != null) compose.onNode(hasSetTextAction() and hasText("Dinner, auto, chemist")).performTextInput(whatFor)
        waitFor("what was typed") { form().amountText == amount && (whatFor == null || form().whatFor == whatFor) }
    }

    /** The amount, which names its currency when it is not the rupee ("Amount in US dollars"). */
    private fun amount() = compose.onNode(hasSetTextAction() and hasContentDescription("Amount", substring = true))

    private fun button(label: String) = compose.onNode(hasText(label) and hasClickAction())

    /** Activity's "+ Add", which reads "Add expense or income". */
    private fun plusAdd(): SemanticsNodeInteraction {
        val plusAdd = hasContentDescription("Add expense or income") and hasClickAction()
        waitFor("+ Add") { compose.onAllNodes(plusAdd).fetchSemanticsNodes().size == 1 }
        return compose.onNode(plusAdd)
    }

    private fun add() = button("Add to $month").performClick()

    /** Adds [amount] rupees and waits for Expense added. */
    private fun added(amount: String, whatFor: String = "Lunch") {
        type(amount, whatFor)
        add()
        waitFor("Expense added") { on(ExpenseAdded::class) && shows("Done") }
    }

    /** Expense added's Undo, tapped by a person who saw the page. */
    private fun undo() {
        compose.mainClock.advanceTimeBy(900)
        button("Undo").performClick()
    }

    // ---- what they see ----

    private val month: String get() = YearMonth.now(clock).month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

    private fun on(route: KClass<*>): Boolean {
        @Suppress("UNCHECKED_CAST")
        return nav.currentDestination?.hasRoute(route as KClass<Any>) == true
    }

    private fun assertOn(tab: MainTab) {
        waitFor("the ${tab.name} tab") { on(tab.route::class) }
        tab(tab.name).assertIsSelected()
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(what: String, done: () -> Boolean) {
        try {
            compose.waitUntil(10_000) {
                // The database and the settings answer on Main's queue, which only runs when it is let.
                shadowOf(Looper.getMainLooper()).idle()
                compose.waitForIdle()
                done()
            }
        } catch (e: Throwable) {
            throw AssertionError("no $what; on ${nav.currentDestination?.route}\n" + compose.onRoot().printToString(), e)
        }
        compose.waitForIdle()
    }

    private fun viewModel(entry: NavBackStackEntry = nav.getBackStackEntry<AddTab>()) =
        compose.runOnUiThread { ViewModelProvider(entry)[AddExpenseViewModel::class.java] }

    private fun form(): AddExpenseUiState = viewModel().state.value

    private fun request() = AddRequest.decode(nav.homeEntry()!!.savedStateHandle[ADD_REQUEST_KEY])!!

    /** The Add tab made its form ready for this opening. */
    private fun waitForForm() = waitFor("the form") { form().opened == request().number }

    private fun assertEmptyForm() {
        assertEquals("", form().amountText)
        assertEquals("", form().whatFor)
        amount().assertIsFocused()
    }

    private fun rows(): List<Expense> = runBlocking {
        val today = LocalDate.now(clock)
        app.expenses.observeAddedBetween(today.minusDays(100), today.plusDays(1)).first().map { it.expense }
    }

    /** Android stopped the app in the background and the person opens it again. */
    private fun stopAndOpen() = openedAgain().clear()

    /**
     * The same, as it is on a phone: nothing tells the old process's ViewModels that they are gone. They are returned, to be
     * cleared once the test has seen what the new process does by itself.
     */
    private fun openedAgain(): OldProcess {
        val old = process
        compose.runOnIdle { process = Process() }
        restore.emulateSavedInstanceStateRestore()
        waitFor("a screen") { nav.currentDestination != null }
        return OldProcess { compose.runOnIdle { old.viewModelStore.clear() } }
    }

    private fun interface OldProcess {
        fun clear()
    }

    /** Android stopped the app, and the person opens it from its icon with nothing to go back to: Home shows. */
    private fun openedAfresh(): OldProcess {
        val old = process
        compose.runOnIdle {
            process = Process()
            freshStarts++
        }
        waitFor("Home") { on(Home::class) }
        return OldProcess { compose.runOnIdle { old.viewModelStore.clear() } }
    }

    /** What the start of the app's process does with photo files. */
    private fun startSweeps() = runBlocking { app.keptPhotoSweep.run() }

    /** The app is left and opened again, [days] later. */
    private fun leaveAndOpen(days: Long = 0) = compose.runOnIdle {
        app.onBackground()
        clock.ahead += Duration.ofDays(days)
        app.onForeground()
    }

    private fun openCurrency(code: String) = runBlocking {
        app.settings.setCurrencies(setOf(Expense.INR, code))
        app.settings.setCurrentCurrency(code)
    }

    // ---- The plus and Back (R5, R9, R27, R28, R33) ----

    @Test fun thePlusOpensTheFormFromEachTabAndBackGoesThere() {
        show()
        for (from in listOf(MainTab.Home, MainTab.Groups, MainTab.Activity, MainTab.You)) {
            if (from != MainTab.Home) tap(from)
            tap(MainTab.Add)
            tab("Add").assertIsSelected()
            assertTrue(shows("Add expense"))
            amount().assertIsFocused()
            assertEquals(from, request().from)
            back()
            assertOn(from)
        }
    }

    @Test fun aTapOnTheOpenPlusIsNotAnOpening() {
        show()
        tap(MainTab.You)
        tap(MainTab.Add)
        val before = nav.currentBackStackEntry!!.id
        tab("Add").performClick()
        compose.waitForIdle()
        assertEquals(before, nav.currentBackStackEntry!!.id)
        assertEquals(AddRequest(number = 1, from = MainTab.You), request())
        back()
        assertOn(MainTab.You)
    }

    @Test fun twoTapsAtOnceMakeOneTab() {
        show()
        compose.runOnUiThread {
            nav.openAdd(MainTab.Home)
            nav.openAdd(MainTab.Home)
        }
        waitForForm()
        assertEquals(1, request().number)
        assertTrue(nav.previousBackStackEntry!!.destination.hasRoute<Home>())
    }

    @Test fun otherTabsGoBackToHome() {
        show()
        tap(MainTab.Add)
        type("450")
        tap(MainTab.Activity)
        back()
        assertOn(MainTab.Home)
    }

    // ---- The draft (R26, R29, R30, R32) ----

    @Test fun aDraftIsThereAfterAnotherTabWithTheKeyboardDown() {
        show()
        tap(MainTab.Add)
        type("450", "Lunch")
        tap(MainTab.You)
        tap(MainTab.Add)
        assertEquals("450", form().amountText)
        assertTrue(shows("Lunch"))
        amount().assertIsNotFocused()
        back()
        assertOn(MainTab.You)
        // And after Back, from yet another tab.
        tap(MainTab.Activity)
        tap(MainTab.Add)
        assertEquals("450", form().amountText)
        back()
        assertOn(MainTab.Activity)
    }

    @Test fun aDraftAndTheWayBackSurviveAStopOfTheApp() {
        show()
        tap(MainTab.Activity)
        tap(MainTab.Add)
        type("450", "Lunch")
        stopAndOpen()
        assertOn(MainTab.Add)
        waitForForm()
        assertEquals("450", form().amountText)
        amount().assertIsNotFocused()
        back()
        assertOn(MainTab.Activity)
    }

    /** Stopped while the draft sat under another tab (edge case 6), Home tapped in between. */
    @Test fun aDraftUnderAnotherTabSurvivesAStopToo() {
        show()
        tap(MainTab.Groups)
        tap(MainTab.Add)
        type("450", "Lunch")
        tap(MainTab.Home)
        stopAndOpen()
        assertOn(MainTab.Home)
        assertEquals("the last opening is known", AddRequest(number = 1, from = MainTab.Groups), request())
        tap(MainTab.Add)
        assertEquals("450", form().amountText)
        assertEquals("Lunch", form().whatFor)
        assertEquals(AddRequest(number = 2, from = MainTab.Home), request())
        back()
        assertOn(MainTab.Home)
    }

    @Test fun aFormWithOnlyItsSwitchMovedIsFreshOnTheNextOpeningOnly() {
        show()
        tap(MainTab.Add)
        button("Income").performClick()
        waitFor("Income") { form().income }

        leaveAndOpen()
        compose.waitForIdle()
        assertTrue("back in the app the same day", form().income)

        tap(MainTab.Groups)
        tap(MainTab.Add)
        assertFalse(form().income)
        assertTrue(shows("Add expense"))
    }

    /** A link and "Meera joined Home" save an empty form where nothing asks it first: it is fresh all the same. */
    @Test fun anEmptyFormALinkSavedIsFresh() {
        show()
        for (link in listOf(AppLink.Update(), AppLink.Family)) {
            runBlocking { app.settings.setCurrentCurrency(Expense.INR) }
            tap(MainTab.Add)
            val left = form().formNumber
            compose.runOnUiThread { nav.openLink(link) }
            compose.waitForIdle()
            if (!on(Home::class)) back()
            openCurrency("USD")
            tap(MainTab.Activity)
            compose.runOnIdle { nav.openAdd(MainTab.Activity, income = true) }
            waitForForm()
            assertEquals("$link", "USD", form().currency)
            assertTrue(form().income)
            assertEquals(LocalDate.now(clock), form().date)
            assertNotEquals(left, form().formNumber)
            tap(MainTab.Home)
        }
    }

    @Test fun aDraftALinkSavedIsKept() {
        show()
        tap(MainTab.You)
        tap(MainTab.Add)
        type("450", "Lunch")
        compose.runOnUiThread { nav.openLink(AppLink.Update()) }
        compose.waitForIdle()
        back()
        assertOn(MainTab.Home)
        tap(MainTab.Add)
        assertEquals("450", form().amountText)
    }

    /**
     * What the draft leans on in the navigation library (spec-J.md 6.1): a tab left by a tap, by a link or by the Family
     * link comes back with its own ViewModel, which lives on meanwhile.
     */
    @Test fun aTabThatIsLeftComesBackWithItsLivingViewModel() {
        show()
        tap(MainTab.Add)
        type("450")
        val viewModel = viewModel()
        val id = nav.currentBackStackEntry!!.id
        val ways = listOf<() -> Unit>(
            { nav.openTab(MainTab.You) },
            { nav.openLink(AppLink.Update()) },
            { nav.openLink(AppLink.Family) },
        )
        for (leave in ways) {
            compose.runOnUiThread { leave() }
            compose.waitForIdle()
            assertFalse(on(AddTab::class))
            assertTrue("it lives while its tab is saved", viewModel.viewModelScope.isActive)
            compose.runOnUiThread { nav.openAdd(MainTab.Home) }
            waitForForm()
            assertEquals(id, nav.currentBackStackEntry!!.id)
            assertSame(viewModel, viewModel())
        }
    }

    // ---- The day (R31) ----

    /** On a later day the draft under another tab ends as the app comes to the front, though nobody opens it. */
    @Test fun aDraftOfYesterdayEndsUnderAnotherTab() {
        show()
        tap(MainTab.Add)
        type("450", "Lunch")
        val viewModel = viewModel()
        tap(MainTab.You)
        leaveAndOpen()
        compose.waitForIdle()
        assertEquals("the same day it stays", "450", current(viewModel).amountText)

        leaveAndOpen(days = 1)
        waitFor("the draft's end") { current(viewModel).amountText.isEmpty() }
        assertOn(MainTab.You)
        tap(MainTab.Add)
        assertEmptyForm()
        assertEquals(LocalDate.now(clock), form().today)
    }

    @Test fun aDraftOfYesterdayIsEmptyAfterAStop() {
        show()
        tap(MainTab.Add)
        type("450", "Lunch")
        tap(MainTab.You)
        clock.ahead = Duration.ofDays(1)
        stopAndOpen()
        assertOn(MainTab.You)
        tap(MainTab.Add)
        assertEmptyForm()
    }

    /** A draft that ended is never drawn, not for a frame, while the form finds out: only the bar is there. */
    @Test fun aDraftOfYesterdayIsNotSeenAsTheTabOpens() {
        show()
        tap(MainTab.Add)
        type("450", "Lunch")
        tap(MainTab.You)
        clock.ahead = Duration.ofDays(1)
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { nav.openAdd(MainTab.You) }
        var frames = 0
        while (form().opened != request().number || !shows("Add expense")) {
            compose.mainClock.advanceTimeByFrame()
            assertFalse("yesterday's Lunch shows in frame $frames", shows("Lunch"))
            assertTrue("no form after $frames frames", frames++ < 2_000)
        }
        compose.mainClock.autoAdvance = true
        assertEmptyForm()
    }

    /** The photo files go by the test's clock too; the container made them before the test began. */
    private fun photosOnThisClock() {
        for (of in listOf(app.photoFiles, app.keptPhotoSweep)) {
            of.javaClass.getDeclaredField("clock").apply { isAccessible = true }.set(of, clock)
        }
    }

    /** A photo some form left in the cache now. */
    private fun leftPhoto(): File = app.photoFiles.cacheFile("0b6f9d3e-1a2b-4c5d-8e9f-0123456789ab.jpg")!!.apply {
        parentFile!!.mkdirs()
        writeBytes(byteArrayOf(1, 2, 3))
    }

    /**
     * W12 review, BW12-11 (BS19-1, BS26-13): a photo of a form that Android stopped lies in the cache, and the app lives on
     * past midnight on another tab. It goes as the app is opened on the later day; the privacy policy says so.
     */
    @Test fun aPhotoLeftInTheCacheGoesAsTheAppIsOpenedOnALaterDay() {
        photosOnThisClock()
        show()
        tap(MainTab.You)
        val left = leftPhoto()
        leaveAndOpen()
        compose.waitForIdle()
        assertTrue("the same day it stays", left.exists())
        leaveAndOpen(days = 1)
        waitFor("the photo's end") { !left.exists() }
        assertOn(MainTab.You)
    }

    /** The return from the form's own camera or picker on a later day takes nothing away; the next return does. */
    @Test fun theReturnFromThePickerSweepsNothing() {
        photosOnThisClock()
        show()
        val left = leftPhoto()
        tap(MainTab.Add)
        type("450", "Lunch")
        viewModel().onEventOnMain(AddExpenseEvent.ChoosePhoto)
        waitFor("the picker") { form().launch == null && app.photoForms.anyNeedsItsPhoto }
        leaveAndOpen(days = 1)
        Thread.sleep(300)
        compose.waitForIdle()
        assertTrue("nothing is swept now", left.exists())
        assertEquals("450", form().amountText)
        viewModel().onEventOnMain(AddExpenseEvent.PhotoPicked(null))
        leaveAndOpen()
        waitFor("the photo's end") { !left.exists() }
        waitFor("the draft's end") { form().amountText.isEmpty() }
    }

    /** Turning the phone starts the activity again, but the app never left the front (edge cases 19 and 26). */
    @Test fun turningThePhoneAfterMidnightIsNoReturn() {
        show()
        tap(MainTab.Add)
        type("450", "Lunch")
        compose.runOnIdle {
            clock.ahead = Duration.ofDays(1)
            app.onForeground()
        }
        compose.waitForIdle()
        assertEquals("450", form().amountText)
    }

    /** The state of a form whose screen is not shown: nobody reads its flow, so it is read once here. */
    private fun current(viewModel: AddExpenseViewModel): AddExpenseUiState = runBlocking { viewModel.state.first() }

    // ---- Family (R20) ----

    @Test fun familyIsChosenOnlyFromHomesFamilySide() {
        show()
        compose.runOnIdle { app.homeView.value = HomeView.Family }
        tap(MainTab.Add)
        assertEquals(ExpenseScope.FAMILY, form().scope)
        assertTrue("the switch shows all the same (R19)", shows("Income"))

        // Home's side stays Family app-wide; from the other tabs it cannot be seen.
        for (from in listOf(MainTab.Activity, MainTab.Groups, MainTab.You)) {
            tap(from)
            tap(MainTab.Add)
            assertEquals("from ${from.name}", ExpenseScope.ME, form().scope)
        }
        tap(MainTab.Home)
        compose.runOnIdle { nav.openLink(AppLink.AddExpense) }
        waitForForm()
        assertEquals("Quick add", ExpenseScope.ME, form().scope)

        // A fresh form made on a later day by itself is not Family either, unless its own opening was.
        tap(MainTab.Home)
        compose.runOnIdle { app.homeView.value = HomeView.Me }
        tap(MainTab.Add)
        assertEquals(ExpenseScope.ME, form().scope)
    }

    // ---- Saving (R34, R34a, R35) ----

    @Test fun doneGoesToTheTabThePersonCameFrom() {
        show()
        for (from in listOf(MainTab.You, MainTab.Activity, MainTab.Home)) {
            tap(from)
            val left = nav.currentBackStackEntry!!.id
            tap(MainTab.Add)
            added("450")
            button("Done").performClick()
            assertOn(from)
            assertEquals("the tab as it was left, not a new one", left, nav.currentBackStackEntry!!.id)

            tap(MainTab.Home)
            assertFalse("Expense added is gone for good", shows("Done"))
            tap(MainTab.Add)
            assertEmptyForm()
        }
        assertEquals(3, rows().size)
    }

    @Test fun backOnExpenseAddedDoesWhatDoneDoes() {
        show()
        for (from in listOf(MainTab.You, MainTab.Home)) {
            tap(from)
            tap(MainTab.Add)
            added("450")
            back()
            assertOn(from)
        }
        assertEquals(2, rows().size)
    }

    @Test fun undoTakesTheRowAwayAndGoesToTheTab() {
        show()
        tap(MainTab.Groups)
        tap(MainTab.Add)
        added("450")
        assertEquals(1, rows().size)
        undo()
        assertOn(MainTab.Groups)
        assertEquals(0, rows().size)
        tap(MainTab.Add)
        assertEmptyForm()
    }

    /** R34a: Expense added's Undo is where the bar was, so a tap meant for a tab right after Add takes nothing back. */
    @Test fun aTapMeantForATabIsNoUndo() {
        show()
        tap(MainTab.Add)
        added("450")
        button("Undo").performClick()
        // An Undo would have taken the row away by now, off this thread.
        repeat(10) {
            compose.waitForIdle()
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(30)
        }
        assertEquals("the row stays", 1, rows().size)
        assertTrue(on(ExpenseAdded::class))
        undo()
        assertOn(MainTab.Home)
        assertEquals(0, rows().size)
    }

    /** Edge case 27. */
    @Test fun theRowOnExpenseAddedOpensOverTheTab() {
        show()
        for (from in listOf(MainTab.Activity, MainTab.Home)) {
            tap(from)
            tap(MainTab.Add)
            added("450", "Lunch")
            compose.onNode(hasText("Lunch") and hasClickAction()).performClick()
            waitFor("the expense's page") { on(ExpenseDetail::class) }
            back()
            assertOn(from)
        }
    }

    /** Expense added comes back after a stop, and still leads to the tab. */
    @Test fun expenseAddedLeadsBackAfterAStop() {
        show()
        tap(MainTab.You)
        tap(MainTab.Add)
        added("450")
        stopAndOpen()
        waitFor("Expense added") { on(ExpenseAdded::class) && shows("Done") }
        button("Done").performClick()
        assertOn(MainTab.You)
        tap(MainTab.Add)
        assertEmptyForm()
        assertEquals(1, rows().size)
    }

    /** Edge case 28: Add, and another tab before the row is written. */
    @Test fun leftBeforeTheSaveEndedOneRowAndAnEmptyForm() {
        show()
        for (link in listOf(false, true)) {
            val before = rows().size
            tap(MainTab.Add)
            type("450", "Lunch")
            val viewModel = viewModel()
            compose.runOnUiThread {
                viewModel.onEvent(AddExpenseEvent.Add)
                if (link) nav.openLink(AppLink.Update()) else nav.openTab(MainTab.You)
            }
            waitFor("the row") { rows().size == before + 1 }
            assertFalse("Expense added is not shown", on(ExpenseAdded::class))
            if (link) back()
            tap(MainTab.Add)
            assertEmptyForm()
            assertFalse(on(ExpenseAdded::class))
            assertEquals(before + 1, rows().size)
            tap(MainTab.Home)
        }
    }

    /** The same, with the app stopped once the row was written: what Android kept of the form is from before. */
    @Test fun leftBeforeTheSaveEndedAndStoppedNothingIsAddedTwice() {
        show()
        tap(MainTab.Add)
        type("450", "Lunch")
        val viewModel = viewModel()
        compose.runOnUiThread {
            viewModel.onEvent(AddExpenseEvent.Add)
            nav.openTab(MainTab.You)
        }
        waitFor("the row") { rows().size == 1 }
        stopAndOpen()
        tap(MainTab.Add)
        assertEmptyForm()
        assertEquals(1, rows().size)
    }

    /** W12 review, BW12-7: the same, and the row was corrected, moved to another day or deleted before the stop. */
    @Test fun leftBeforeTheSaveEndedAndTheRowChangedNothingIsAddedTwice() {
        val changes = listOf<suspend (Expense) -> Unit>(
            { app.expenses.update(it.copy(amountMinor = 54_000)) },
            { app.expenses.update(it.copy(occurredAt = it.occurredAt - Duration.ofDays(1))) },
            { app.expenses.delete(it.id) },
        )
        for ((i, change) in changes.withIndex()) {
            if (i == 0) show() else tap(MainTab.Home)
            val before = rows().map { it.id }
            tap(MainTab.Add)
            type("450", "Lunch")
            val viewModel = viewModel()
            compose.runOnUiThread {
                viewModel.onEvent(AddExpenseEvent.Add)
                nav.openTab(MainTab.You)
            }
            waitFor("the row") { rows().size == before.size + 1 }
            val row = rows().single { it.id !in before }
            val typedAt = row.occurredAt.toEpochMilli()
            waitFor("the note") { runBlocking { app.settings.rowOfAddedForm(typedAt) } == row.id }
            runBlocking { change(row) }
            stopAndOpen()
            tap(MainTab.Add)
            assertEmptyForm()
        }
    }

    // ---- The split (R23, R36) ----

    @Test fun doneAfterASplitGoesToTheTabAndUndoToTheForm() {
        show()
        tap(MainTab.Activity)
        tap(MainTab.Add)
        type("450", "Lunch")
        // The split's pages need a server; what matters is what is under Split. Sorted., which is the tab's form.
        compose.runOnUiThread { nav.navigate(SplitAdded("split")) }
        compose.waitForIdle()
        assertTrue("Undo removes the typed row with the split, so it is not added twice", nav.previousBackStackEntry!!.isTypedForm())
        compose.runOnUiThread { nav.leaveSplit(nav.currentBackStackEntry!!, undo = true, paymentId = null) }
        assertOn(MainTab.Add)
        waitForForm()
        assertEquals("the typed expense is in its form again", "450", form().amountText)
        amount().assertIsNotFocused()

        compose.runOnUiThread { nav.navigate(SplitAdded("split")) }
        compose.waitForIdle()
        compose.runOnUiThread { nav.leaveSplit(nav.currentBackStackEntry!!, undo = false, paymentId = null) }
        assertOn(MainTab.Activity)
        tap(MainTab.Home)
        assertFalse(on(SplitAdded::class))
        tap(MainTab.Add)
        assertEmptyForm()
    }

    /** The photo picker gives a photo, which comes into the form as its photo. */
    private fun choosePhoto(of: () -> AddExpenseViewModel): File {
        val before = of().state.value.photoName
        val uri = Uri.parse("content://photos/bill")
        shadowOf(RuntimeEnvironment.getApplication().contentResolver).registerInputStreamSupplier(uri) { byteArrayOf(1, 2, 3).inputStream() }
        of().onEventOnMain(AddExpenseEvent.PhotoPicked(uri.toString()))
        waitFor("the photo") { of().state.value.photoName != before }
        return app.photoFiles.cacheFile(of().state.value.photoName!!)!!.also { assertTrue(it.exists()) }
    }

    /** A photo comes into the form, and the typed split goes on over it to Split. Sorted., which stands on its form. */
    private fun splitWithAPhoto(of: () -> AddExpenseViewModel): File {
        val photo = choosePhoto(of)
        if (!of().state.value.splitThis) of().onEventOnMain(AddExpenseEvent.SplitThisChanged(true))
        waitFor("the split's button") { shows("Next: choose split") }
        button("Next: choose split").performClick()
        // Signed out, Split it asks for sign-in first; what matters is the form under Split. Sorted.
        waitFor("Sign in") { on(SignIn::class) }
        val inTheTab = runCatching { nav.getBackStackEntry<AddTab>() }.isSuccess
        compose.runOnUiThread {
            nav.navigate(SplitAdded("split")) { if (inTheTab) popUpTo<AddTab>() else popUpTo<AddExpense>() }
        }
        waitFor("Split. Sorted.") { on(SplitAdded::class) && nav.previousBackStackEntry!!.isTypedForm() }
        return photo
    }

    /**
     * W14 review, BW14-34: a photo used for a split goes with its form (PRIVACY.md), also when Android stopped the app on
     * Split. Sorted., where the form under it has no ViewModel that knows the photo.
     */
    @Test fun aSplitsPhotoGoesWithItsFormAfterAStopToo() {
        show()
        val ways = listOf<Pair<String, () -> Unit>>(
            "Done" to { compose.runOnUiThread { nav.leaveSplit(nav.currentBackStackEntry!!, undo = false, paymentId = null) } },
            "another tab" to { compose.runOnUiThread { nav.openTab(MainTab.You) } },
            "a link" to { open(AppLink.Family) },
        )
        for ((name, way) in ways) {
            tap(MainTab.Add)
            type("450", "Lunch")
            val photo = splitWithAPhoto { viewModel() }
            val old = openedAgain()
            waitFor("Split. Sorted.") { on(SplitAdded::class) }
            assertTrue("$name: still there for Undo", photo.exists())
            way()
            waitFor("$name: the photo's end") { !photo.exists() }
            assertFalse(on(SplitAdded::class))
            old.clear()
            tap(MainTab.Home)
        }
    }

    /** The same over a page of its own: a group's Add expense. */
    @Test fun aSplitsPhotoGoesWithItsPageAfterAStopToo() {
        show()
        compose.runOnUiThread { nav.navigate(AddExpense(groupId = "a0000000-0000-4000-8000-000000000001")) }
        waitFor("the page") { on(AddExpense::class) && shows("Split this") }
        amount().performTextInput("450")
        val photo = splitWithAPhoto { viewModel(nav.getBackStackEntry<AddExpense>()) }
        val old = openedAgain()
        waitFor("Split. Sorted.") { on(SplitAdded::class) }
        compose.runOnUiThread { nav.leaveSplit(nav.currentBackStackEntry!!, undo = false, paymentId = null) }
        waitFor("the photo's end") { !photo.exists() }
        old.clear()
    }

    /**
     * Android stopped the app on Split. Sorted. and nobody comes back to it: the split was added, so its photo goes at the
     * next start, the same day too (PRIVACY.md, "Photos").
     */
    @Test fun aSplitsPhotoGoesAtTheNextStartOfTheSameDay() {
        show()
        tap(MainTab.Add)
        type("450", "Lunch")
        val photo = splitWithAPhoto { viewModel() }
        val old = openedAfresh()
        startSweeps()
        assertFalse("the photo of a split that was added", photo.exists())
        old.clear()
    }

    /**
     * Two photos chosen one after the other in one form, the second before the first could be read: neither is left in the cache
     * once the split was added and Android stopped the app on Split. Sorted., whether the page comes back or not.
     */
    @Test fun neitherOfTwoPhotosOfOneFormStaysBehindItsSplit() {
        show()
        val ways = listOf<Pair<String, () -> OldProcess>>(
            "Done" to {
                openedAgain().also {
                    waitFor("Split. Sorted.") { on(SplitAdded::class) }
                    compose.runOnUiThread { nav.leaveSplit(nav.currentBackStackEntry!!, undo = false, paymentId = null) }
                }
            },
            "opened afresh" to { openedAfresh() },
        )
        for ((name, way) in ways) {
            tap(MainTab.Add)
            type("450", "Lunch")
            val first = choosePhoto { viewModel() }
            val second = splitWithAPhoto { viewModel() }
            assertTrue(first != second)
            val old = way()
            startSweeps()
            waitFor("$name: the second photo's end") { !second.exists() }
            waitFor("$name: the first photo's end") { !first.exists() }
            old.clear()
            tap(MainTab.Home)
        }
    }

    /** The page comes back with its Undo, which shows the form with its photo; so does the form, after another stop. */
    @Test fun aSplitsPhotoStaysWhileItsPageComesBackWithUndo() {
        show()
        tap(MainTab.Add)
        type("450", "Lunch")
        val photo = splitWithAPhoto { viewModel() }
        val old = openedAgain()
        waitFor("Split. Sorted.") { on(SplitAdded::class) }
        startSweeps()
        assertTrue("Undo needs it", photo.exists())

        compose.runOnUiThread { nav.leaveSplit(nav.currentBackStackEntry!!, undo = true, paymentId = null) }
        assertOn(MainTab.Add)
        waitForForm()
        assertEquals(photo.name, form().photoName)
        val undone = openedAgain()
        assertOn(MainTab.Add)
        waitForForm()
        startSweeps()
        assertTrue("the form is not finished", photo.exists())
        assertEquals(photo.name, form().photoName)

        // Not finished, so it may wait for a later day; then it goes.
        clock.ahead += Duration.ofDays(1)
        photosOnThisClock()
        startSweeps()
        assertFalse(photo.exists())
        old.clear()
        undone.clear()
    }

    /** Undo shows the form again, with its photo. */
    @Test fun undoOfASplitKeepsItsPhoto() {
        show()
        tap(MainTab.Add)
        type("450", "Lunch")
        val photo = splitWithAPhoto { viewModel() }
        val old = openedAgain()
        waitFor("Split. Sorted.") { on(SplitAdded::class) }
        compose.runOnUiThread { nav.leaveSplit(nav.currentBackStackEntry!!, undo = true, paymentId = null) }
        assertOn(MainTab.Add)
        waitForForm()
        Thread.sleep(300)
        compose.waitForIdle()
        assertEquals("450", form().amountText)
        assertEquals(photo.name, form().photoName)
        assertTrue(photo.exists())
        old.clear()
    }

    // ---- Nothing finished comes back, and Back goes to the tab (W12 review, BW12-1, BW12-2) ----

    /** A payment the phone detected, as its notification offers it. */
    private fun detected(): Long = runBlocking {
        app.expenses.insert(
            Expense(
                amountMinor = 25_000, currency = Expense.INR, direction = Direction.DEBIT, counterparty = "Swiggy",
                category = Category.FOOD, occurredAt = clock.instant(), source = ExpenseSource.SMS, status = ExpenseStatus.DETECTED,
            ),
        )
    }

    private fun open(link: AppLink) {
        compose.runOnUiThread { nav.openLink(link) }
        compose.waitForIdle()
    }

    /** The Add expense tile or shortcut; the form is ready. */
    private fun quickAdd() {
        open(AppLink.AddExpense)
        waitFor("the Add tab") { on(AddTab::class) }
        waitForForm()
        tab("Add").assertIsSelected()
    }

    /** BW12-1, finding 1 (1): a cold start, a detected payment added, the app left on Expense added, then the tile. */
    @Test fun backFromQuickAddNeverShowsAFinishedExpenseAdded() {
        for (stopped in listOf(false, true)) {
            if (stopped) stopAndOpen() else show()
            open(AppLink.Payment(detected()))
            waitFor("Add to expenses") { on(AddToExpenses::class) && shows("Add to $month") }
            compose.mainClock.advanceTimeBy(600) // the form was seen: its buttons work after half a second
            add()
            waitFor("Expense added") { on(ExpenseAdded::class) && shows("Done") }
            leaveAndOpen()
            if (stopped) stopAndOpen()
            quickAdd()
            assertEmptyForm()
            back()
            assertOn(MainTab.Home)
            assertFalse(shows("Undo"))
            // Nor by a tap on the open Home, nor from another tab.
            tap(MainTab.Home)
            tap(MainTab.You)
            tap(MainTab.Home)
        }
        assertEquals("both stay added", 2, rows().size)
    }

    /** Findings 1 (3) and 6: a page of Home was closed by a link; Back from the plus shows the Home it was tapped on. */
    @Test fun backToHomeNeverShowsAPageALinkClosed() {
        val id = runBlocking { app.expenses.addManual(10_000, "Tea", Category.FOOD, clock.instant()) }
        show()
        for (visitYou in listOf(false, true)) {
            if (visitYou) {
                // Home reached through the bar: the page a link closed comes back with it, once, as in any tab.
                tap(MainTab.You)
                compose.runOnUiThread { nav.openTab(MainTab.Home) }
                compose.waitForIdle()
                back()
                assertOn(MainTab.Home)
            }
            for (page in listOf(ExpenseDetail(id), MonthView.of(YearMonth.now(clock)))) {
                compose.runOnUiThread { nav.navigate(page) }
                compose.waitForIdle()
                open(AppLink.Update())
                back()
                assertOn(MainTab.Home)
                tap(MainTab.Add)
                type("450", "Lunch")
                back()
                assertOn(MainTab.Home)
                // The draft is kept all the same, also past another tab.
                tap(MainTab.You)
                tap(MainTab.Add)
                assertEquals("450", form().amountText)
                back()
                assertOn(MainTab.You)
                tap(MainTab.Add)
                add()
                waitFor("Expense added") { on(ExpenseAdded::class) && shows("Done") }
                button("Done").performClick()
                assertOn(MainTab.You)
                back()
                assertOn(MainTab.Home)
            }
        }
    }

    /** Finding 1: straight from a page of Home to the tile, then Back: Home, "whatever was open before". */
    @Test fun backFromQuickAddOverAPageOfHomeIsHome() {
        show()
        compose.runOnUiThread { nav.navigate(MonthView.of(YearMonth.now(clock))) }
        compose.waitForIdle()
        quickAdd()
        back()
        assertOn(MainTab.Home)
    }

    /** Finding 1 (2): an income added on Your month, left on Expense added. The month is kept with its tab, the page is not. */
    @Test fun expenseAddedOverYourMonthIsDropped() {
        show()
        for (from in listOf(MainTab.Home, MainTab.Activity)) {
            tap(from)
            compose.runOnUiThread { nav.navigate(MonthView.of(YearMonth.now(clock))) }
            compose.waitForIdle()
            compose.runOnUiThread { nav.navigate(AddExpense(income = true, day = LocalDate.now(clock).toEpochDay())) }
            waitFor("the page") { on(AddExpense::class) && shows("Add income") }
            amount().performTextInput("2000")
            button("Add income").performClick()
            waitFor("Expense added") { on(ExpenseAdded::class) && shows("Done") }
            quickAdd()
            back()
            assertOn(MainTab.Home)
            // The unfinished page under it comes back with its tab, as any page a link closed.
            compose.runOnUiThread { nav.openTab(from) }
            compose.waitForIdle()
            assertTrue("$from: on ${nav.currentDestination?.route}", on(MonthView::class))
            back()
            tap(MainTab.Home)
        }
    }

    /** Findings 2 and 8: Split. Sorted. over the Add tab's form, left without Done. */
    @Test fun aFinishedSplitIsNeverSeenAgain() {
        show()
        // What closes the page, and what asks for the form next.
        val ways = listOf<Pair<String, () -> Unit>>(
            "the tile" to { quickAdd() },
            "a link, then the plus" to {
                open(AppLink.Update())
                back()
                tap(MainTab.Add)
            },
            "the family link, then the plus" to {
                open(AppLink.Family)
                tap(MainTab.Add)
            },
            "a stop, then the tile" to {
                stopAndOpen()
                quickAdd()
            },
            "a link, a stop, a day, then the plus" to {
                open(AppLink.Update())
                clock.ahead += Duration.ofDays(1)
                stopAndOpen()
                back()
                tap(MainTab.Add)
            },
            "a day, then the tile" to {
                leaveAndOpen(days = 1)
                quickAdd()
            },
        )
        for ((name, way) in ways) {
            tap(MainTab.Activity)
            tap(MainTab.Add)
            type("450", "Lunch")
            compose.runOnUiThread { nav.navigate(SplitAdded("split")) }
            compose.waitForIdle()
            way()
            assertTrue("$name: on ${nav.currentDestination?.route}", on(AddTab::class))
            assertEmptyForm()
            assertEquals(name, MainTab.Home, request().from)
            back()
            assertOn(MainTab.Home)
        }
    }

    /** The same over a page: a group's form is dropped with the split typed in it, and the group stays with its tab. */
    @Test fun aFinishedSplitOfAPageTakesItsFormAlong() {
        show()
        val group = "a0000000-0000-4000-8000-000000000001"
        tap(MainTab.Groups)
        compose.runOnUiThread { nav.navigate(AddExpense(groupId = group)) }
        waitFor("the page") { on(AddExpense::class) && shows("Split this") }
        compose.runOnUiThread { nav.navigate(SplitAdded("split")) }
        compose.waitForIdle()
        quickAdd()
        tap(MainTab.Groups)
        assertOn(MainTab.Groups)
    }

    /** Every page that says something is done goes, over whatever page it lies on; what is under it stays. */
    @Test fun noFinishedPageIsSavedWithItsTab() {
        show()
        val pages = listOf(ExpenseAdded(1), LoanAdded(1), LoanRepaid(1), PaidBack(1), BalanceCleared("g", "m", 100))
        for (page in pages) for (link in listOf(AppLink.Update(), AppLink.Family, AppLink.AddExpense)) {
            tap(MainTab.You)
            compose.runOnUiThread {
                nav.navigate(AccountsAndCards)
                nav.navigate(page)
                nav.openLink(link)
                nav.openTab(MainTab.You)
            }
            compose.waitForIdle()
            assertTrue("$page, $link: on ${nav.currentDestination?.route}", on(AccountsAndCards::class))
            back()
            tap(MainTab.Home)
        }
    }

    /** Edge case 32: a split left half done is not finished. The same day the plus and quick add show it, over its form. */
    @Test fun aSplitLeftHalfDoneComesBackTheSameDayOnly() {
        show()
        for (later in listOf(false, true)) for (link in listOf(false, true)) {
            tap(MainTab.You)
            tap(MainTab.Add)
            type("450", "Lunch")
            compose.onNode(hasText("Split this") and hasClickAction()).performScrollTo().performClick()
            waitFor("the split's button") { shows("Next: choose split") }
            button("Next: choose split").performClick()
            // Signed out, Split it asks for sign-in first, over itself.
            waitFor("Sign in") { on(SignIn::class) }
            if (link) {
                open(AppLink.Update())
                back()
            }
            if (later) leaveAndOpen(days = 1)
            compose.runOnUiThread { nav.openLink(AppLink.AddExpense) }
            if (later) {
                waitForForm()
                assertTrue("on ${nav.currentDestination?.route}", on(AddTab::class))
                assertEmptyForm()
                back()
                assertOn(MainTab.Home)
            } else {
                compose.waitForIdle()
                assertTrue("on ${nav.currentDestination?.route}", on(SignIn::class))
                back()
                waitFor("the form") { on(AddTab::class) }
                waitForForm()
                assertEquals("450", form().amountText)
                viewModel().onEventOnMain(AddExpenseEvent.SplitThisChanged(false))
                add()
                waitFor("Expense added") { on(ExpenseAdded::class) && shows("Done") }
                button("Done").performClick()
                assertOn(MainTab.Home)
            }
        }
    }

    private fun AddExpenseViewModel.onEventOnMain(event: AddExpenseEvent) {
        compose.runOnUiThread { onEvent(event) }
        compose.waitForIdle()
    }

    // ---- While one tab still lies over the next (W12 review, BW12-4, BW12-5) ----

    /** Lets [millis] of the animations pass, with what the app does meanwhile. */
    private fun pass(millis: Long) {
        repeat((millis / 16).toInt()) {
            compose.mainClock.advanceTimeByFrame()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /** Touches the screen at [at] now, in the middle of an animation. */
    private fun touch(at: Offset) = compose.onRoot().performTouchInput { click(at) }

    private fun middleOf(node: SemanticsNodeInteraction): Offset = node.fetchSemanticsNode().boundsInRoot.center

    /** Finding 4: Home shows after about 180 ms; the form lies over it, unseen, for 350. */
    @Test fun aTapOnHomeNeverAddsTheDraftThatWasLeft() {
        show(moving = true)
        for (byBack in listOf(true, false)) for (after in listOf(32L, 176L, 208L, 256L, 320L)) {
            tap(MainTab.Add)
            if (form().amountText.isEmpty()) type("450", "Lunch")
            val addButton = middleOf(button("Add to $month"))
            val switch = middleOf(button("Income"))
            compose.mainClock.autoAdvance = false
            if (byBack) compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() } else touch(middleOf(tab("Home")))
            pass(after)
            assertTrue(on(Home::class))
            touch(switch)
            touch(addButton)
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            shadowOf(Looper.getMainLooper()).idle()
            assertOn(MainTab.Home)
            assertEquals("back: $byBack, after $after", 0, rows().size)
            tap(MainTab.Add)
            assertEquals("450", form().amountText)
            assertEquals("Lunch", form().whatFor)
            assertFalse(form().income)
            back()
        }
    }

    /** The same by a screen reader, which needs no touch: the form that was left does nothing. */
    @Test fun aFormThatWasLeftDoesNothing() {
        show(moving = true)
        tap(MainTab.Add)
        type("450", "Lunch")
        val add = button("Add to $month").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        pass(48)
        compose.runOnUiThread { add() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        assertOn(MainTab.Home)
        assertEquals(0, rows().size)
    }

    /** Finding 5: Home, and the plus again at once. The bar of the Add tab takes the tap, but Home is what shows. */
    @Test fun thePlusRightAfterHomeCameFromHome() {
        show(moving = true)
        for (after in listOf(32L, 160L, 256L, 336L)) {
            tap(MainTab.Add)
            val plus = middleOf(tab("Add"))
            compose.mainClock.autoAdvance = false
            touch(middleOf(tab("Home")))
            pass(after)
            assertTrue(on(Home::class))
            touch(plus)
            pass(48)
            compose.mainClock.autoAdvance = true
            assertOn(MainTab.Add)
            waitForForm()
            assertEquals("after $after", MainTab.Home, request().from)
            added("450")
            button("Done").performClick()
            assertOn(MainTab.Home)
        }
    }

    /** The same from another tab, with Home on its Family side: the form counts in Family (R20), and Back goes Home. */
    @Test fun thePlusRightAfterYouAndHomeCountsInFamily() {
        show(moving = true)
        compose.runOnIdle { app.homeView.value = HomeView.Family }
        for (after in listOf(32L, 256L)) {
            tap(MainTab.You)
            val plus = middleOf(tab("Add"))
            compose.mainClock.autoAdvance = false
            touch(middleOf(tab("Home")))
            pass(after)
            touch(plus)
            pass(48)
            compose.mainClock.autoAdvance = true
            assertOn(MainTab.Add)
            waitForForm()
            assertEquals("after $after", AddRequest(request().number, from = MainTab.Home, family = true), request())
            assertEquals(ExpenseScope.FAMILY, form().scope)
            back()
            assertOn(MainTab.Home)
        }
    }

    /** Add is never the tab to go back to: asked so, the tab before it stays. */
    @Test fun addIsNeverTheTabItWasOpenedFrom() {
        show()
        tap(MainTab.You)
        tap(MainTab.Add)
        compose.runOnUiThread {
            nav.openLink(AppLink.Update())
            nav.openAdd(MainTab.Add)
        }
        waitForForm()
        assertEquals(AddRequest(number = 2, from = MainTab.You), request())
        back()
        assertOn(MainTab.You)
    }

    // ---- The ways in (R37 to R41) ----

    @Test fun homesAddOneByHandOpensTheTab() {
        show()
        // Before anything is added in another currency, Home asks for the first one by hand.
        openCurrency("USD")
        waitFor("Start fresh") { shows("Add one by hand") }
        button("Add one by hand").performClick()
        waitForForm()
        assertOn(MainTab.Add)
        assertEquals(AddRequest(number = 1, from = MainTab.Home), request())
        added("450")
        button("Done").performClick()
        assertOn(MainTab.Home)
    }

    @Test fun activitysAddOpensTheTabAndADraftStays() {
        show()
        tap(MainTab.Activity)
        plusAdd().performClick()
        waitForForm()
        type("450", "Lunch")
        back()
        assertOn(MainTab.Activity)
        plusAdd().performClick()
        waitForForm()
        assertEquals("450", form().amountText)
        assertEquals(MainTab.Activity, request().from)
    }

    @Test fun activitysAddIncomeOpensOnIncomeAlsoOnADraft() {
        show()
        // The filters are there once something was added.
        tap(MainTab.Add)
        added("100")
        button("Done").performClick()
        tap(MainTab.Add)
        type("450", "Lunch")
        tap(MainTab.Activity)
        waitFor("the filters") { shows("Income") }
        button("Income").performClick()
        waitFor("the empty Income filter") { shows("Add income") }
        button("Add income").performClick()
        waitForForm()
        assertTrue(form().income)
        assertEquals("450", form().amountText)
        assertEquals("Lunch", form().whatFor)
        button("Add income").performClick()
        waitFor("Expense added") { on(ExpenseAdded::class) && shows("Done") }
        button("Done").performClick()
        assertOn(MainTab.Activity)
        assertEquals(listOf(10_000L to Direction.DEBIT, 45_000L to Direction.CREDIT), rows().map { it.amountMinor to it.direction }.sortedBy { it.first })
    }

    @Test fun quickAddOpensTheTabOverHomeWithTheDraft() {
        show()
        tap(MainTab.You)
        compose.runOnUiThread { nav.openLink(AppLink.AddExpense) }
        waitForForm()
        amount().assertIsFocused()
        type("450")
        tap(MainTab.Groups)
        compose.runOnUiThread { nav.openLink(AppLink.AddExpense) }
        waitForForm()
        assertEquals("450", form().amountText)
        amount().assertIsNotFocused()
        // On top already: nothing happens, and what was typed stays.
        compose.runOnUiThread { nav.openLink(AppLink.AddExpense) }
        compose.waitForIdle()
        assertEquals("450", form().amountText)
        back()
        assertOn(MainTab.Home)
    }

    /** R38: Your month's "+ Add income" is a page over the month, and Done comes back to that month. */
    @Test fun addIncomeOnYourMonthComesBackToThatMonth() {
        show()
        tap(MainTab.Activity)
        val october = YearMonth.now(clock).minusMonths(1)
        for (leave in listOf<() -> Unit>({ button("Done").performClick() }, ::back, ::undo)) {
            compose.runOnUiThread { nav.navigate(MonthView.of(october)) }
            compose.waitForIdle()
            val month = nav.currentBackStackEntry!!.id
            compose.runOnUiThread { nav.navigate(AddExpense(income = true, day = october.atEndOfMonth().toEpochDay())) }
            waitFor("the page") { on(AddExpense::class) && shows("Add income") }
            compose.onNode(hasContentDescription("Back")).assertExists()
            assertTrue(compose.onAllNodesWithText("Home", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            amount().performTextInput("2000")
            button("Add income").performClick()
            waitFor("Expense added") { on(ExpenseAdded::class) && shows("Done") }
            leave()
            waitFor("the month") { on(MonthView::class) }
            assertEquals("the same page, where it was left", month, nav.currentBackStackEntry!!.id)
            back()
            assertOn(MainTab.Activity)
        }
        assertEquals("one was taken back", 2, rows().size)
        assertTrue(rows().all { YearMonth.from(it.occurredAt.atZone(clock.zone)) == october })
    }

    /** R39: a group's own form stays a page, and a plain add there ends on Home, as before. */
    @Test fun aGroupsFormIsAPageThatEndsOnHome() {
        show()
        tap(MainTab.Groups)
        compose.runOnUiThread { nav.navigate(AddExpense(groupId = "a0000000-0000-4000-8000-000000000001")) }
        waitFor("the page") { on(AddExpense::class) && shows("Split this") }
        compose.onNode(hasContentDescription("Back")).assertExists()
        amount().performTextInput("450")
        compose.onNode(hasText("Split this") and hasClickAction()).performScrollTo().performClick()
        waitFor("Add") { shows("Add to $month") }
        add()
        waitFor("Expense added") { on(ExpenseAdded::class) && shows("Done") }
        button("Done").performClick()
        assertOn(MainTab.Home)
        assertEquals(ExpenseSource.MANUAL, rows().single().source)
        assertNull(AddRequest.decode(nav.homeEntry()!!.savedStateHandle[ADD_REQUEST_KEY]))
    }

    // ---- Home's "Is this income?" (S23) meets the plus ----

    /**
     * Undo on "Counted as income" brings the payer's other question back too, and going to the Add tab and back right after
     * takes neither away. While Home is not in front nothing leaves its list, also with the bar gone.
     */
    @Test fun undoOfCountedAsIncomeKeepsTheOtherQuestionsPastTheAddTab() {
        val payer = "Lumen Design Studio LLP"
        runBlocking {
            app.settings.setTrackingMode(TrackingMode.SMS)
            for ((days, amount) in listOf(2L to 700_000L, 1L to 1_200_000L)) {
                val at = clock.instant() - Duration.ofDays(days)
                app.settings.addIncomeAsk(app.expenses.moneyIn(amount, at, payer), at)
            }
        }
        val asks = runBlocking { app.settings.incomeAsks.first() }.map { it.expenseId }.toSet()
        fun asked() = runBlocking { app.settings.incomeAsks.first() }.map { it.expenseId }.toSet()
        show()
        waitFor("the question") { shows("1 more after this") }

        button("Income").performClick()
        waitFor("the sheet") { shows("Count as income") }
        button("Count as income").performClick()
        waitFor("the bar") { shows("Counted as income") && shows("Undo") }
        assertEquals("the other question waits while Undo can be tapped", 1, asked().size)
        button("Undo").performClick()
        tap(MainTab.Add)
        type("450")
        back()
        assertOn(MainTab.Home)
        waitFor("both questions") { shows("1 more after this") }
        assertEquals(asks, asked())

        // Counted again, and the plus tapped while the bar shows: the answer stays, and on the Add tab nothing is dropped.
        button("Income").performClick()
        waitFor("the sheet") { shows("Count as income") }
        button("Count as income").performClick()
        waitFor("the bar") { shows("Counted as income") && shows("Undo") }
        tap(MainTab.Add)
        compose.waitForIdle()
        assertEquals("nothing leaves the list behind the Add tab", 1, asked().size)
        back()
        waitFor("the answer stands on Home") { asked().isEmpty() }
        assertFalse(shows("Undo"))
    }

    // ---- The request as text ----

    @Test fun aRequestIsReadBackAsItWasWritten() {
        val request = AddRequest(number = 12, from = MainTab.Activity, family = false, income = true)
        assertEquals(request, AddRequest.decode(request.encode()))
        assertEquals("12,Activity,false,true", request.encode())
        listOf(null, "", "1", "x,Home,false,false", "1,Nowhere,false,false").forEach { assertNull(AddRequest.decode(it)) }
    }
}
