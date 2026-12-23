package com.expenses.app.ui.screens.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.SteppedLists
import com.expenses.app.data.repository.listedPayment
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.ui.screens.activity.ActivityItem
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Home's LATEST while a payment moves between its two reads (questions.md CL-9): the newest ADDED payments and the
 * newest set aside come from two queries that answer on their own. Lent or put back, with either list answering first:
 * the payment is never listed twice (its row's key twice in Home's list would throw) and its row reads as it is now.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeListedOnceTest {
    private val env = GroupsTestEnv()
    private val lists = SteppedLists(env.db.expenseDao())
    private val folder: File = Files.createTempDirectory("home-listed-once").toFile()
    private val viewModels = ClearedViewModels()

    /** Every state Home showed, in order. */
    private val seen = MutableStateFlow(emptyList<HomeUiState>())

    private fun priya(status: ExpenseStatus) = listedPayment(PRIYA, status, "Priya Nair", 250_000, nov(16, 9, 12))

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
        folder.deleteRecursively()
    }

    private fun TestScope.home() {
        val settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") })
        val vm = viewModels.keep {
            HomeViewModel(
                lists.repository(env.db, env.clock), settings, env.clock, env.groups,
                MutableStateFlow(AuthState.SignedIn(ME_USER, "Arjun")), MutableStateFlow(true), env.family,
            )
        }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect { state -> if (state != null) seen.update { it + state } } }
    }

    private fun HomeUiState.latest(): List<ActivityItem> = (content as? HomeContent.Tracking)?.latest.orEmpty()

    /**
     * Home once LATEST shows the newest answer ([SteppedLists.answered]), read from [seen]: the next answer then comes only
     * after this one is in it, so none is missed however late the collector runs.
     */
    private suspend fun drawn(): HomeUiState =
        seen.mapNotNull { states -> states.lastOrNull()?.takeIf { state -> state.latest().any { it.amountPaise == lists.answered } } }.first()

    /** Newest first; the two of 1 November by their ids. */
    private val withPriya = listOf(
        ActivityItemId.Expense(PRIYA),
        ActivityItemId.Expense(SteppedLists.SET_ASIDE_TICK_ID),
        ActivityItemId.Expense(SteppedLists.ADDED_TICK_ID),
    )

    private fun assertLent(state: HomeUiState) {
        assertEquals(withPriya, state.latest().map { it.id })
        assertTrue("${state.latest().first().detail}", state.latest().first().detail is ActivityItemDetail.Lent)
    }

    private fun assertAdded(state: HomeUiState) {
        assertEquals(withPriya, state.latest().map { it.id })
        assertTrue("${state.latest().first().detail}", state.latest().first().detail is ActivityItemDetail.Personal)
    }

    @Test fun aPaymentLentOrPutBackIsOnceInLatestAsItIsNowWhicheverListAnswersFirst() = runTest {
        home()
        lists.addedAnswers(priya(ExpenseStatus.ADDED))
        assertAdded(drawn())

        // Lent, and the set-aside list answers first: the added list still has the payment as it was.
        lists.setAsideAnswers(priya(ExpenseStatus.LENT))
        assertLent(drawn())
        lists.addedAnswers()
        assertLent(drawn())

        // "Not lent", and the added list answers first: the set-aside list still has it as lent.
        lists.addedAnswers(priya(ExpenseStatus.ADDED))
        assertAdded(drawn())
        lists.setAsideAnswers()
        assertAdded(drawn())

        // Lent again, and the list it left answers first: in neither for that moment.
        lists.addedAnswers()
        assertEquals(withPriya.drop(1), drawn().latest().map { it.id })
        lists.setAsideAnswers(priya(ExpenseStatus.LENT))
        assertLent(drawn())

        // "Not lent", and the list it left answers first.
        lists.setAsideAnswers()
        assertEquals(withPriya.drop(1), drawn().latest().map { it.id })
        lists.addedAnswers(priya(ExpenseStatus.ADDED))
        assertAdded(drawn())

        assertTrue(seen.value.size >= 9)
        seen.value.forEach { state -> assertEquals("a payment is listed twice", state.latest().map { it.id }.distinct(), state.latest().map { it.id }) }
    }

    private companion object {
        const val PRIYA = 2L
    }
}
