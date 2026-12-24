package com.expenses.app.ui.screens.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * What's new on Home (v0.3.3 81, 82; flow lane 09, "Suggestion 5"): the bar on the first open after an update, See
 * opening the sheet, closing it, and the bar going for good once Home is left.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeWhatsNewTest {
    private val env = GroupsTestEnv()
    private val folder: File = Files.createTempDirectory("home-whats-new").toFile()
    private val viewModels = ClearedViewModels()

    /** One thread, as a phone's Main is: the test's own, so a tap's change is on the page before the next line reads it. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        env.close()
        folder.deleteRecursively()
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun HomeViewModel.does(event: HomeEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private fun TestScope.settings() = SettingsRepository(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") },
    )

    private fun viewModel(settings: SettingsRepository, whatsNew: suspend () -> WhatsNew?): HomeViewModel = viewModels.keep {
        HomeViewModel(
            env.expenses, settings, env.clock, env.groups, MutableStateFlow(AuthState.SignedIn(ME_USER, "Arjun")),
            MutableStateFlow(true), env.family,
            whatsNew = whatsNew,
        )
    }

    private suspend fun HomeViewModel.shown(predicate: (HomeUiState) -> Boolean): HomeUiState =
        state.first { it != null && predicate(it) }!!

    @Test fun theFirstOpenAfterAnUpdateShowsTheBarAboveTheSpentCard() = runTest {
        val vm = viewModel(settings()) { WhatsNew033 }

        val shown = vm.shown { it.whatsNew != null }

        assertEquals(WhatsNewBar(WhatsNew033, sheetOpen = false), shown.whatsNew)
    }

    @Test fun seeOpensTheSheetOverTheBarAndClosingEndsBoth() = runTest {
        val vm = viewModel(settings()) { WhatsNew033 }
        vm.shown { it.whatsNew != null }

        vm.does(HomeEvent.SeeWhatsNew)
        assertTrue(vm.shown { it.whatsNew?.sheetOpen == true }.whatsNew?.sheetOpen == true)

        vm.does(HomeEvent.CloseWhatsNew)
        assertNull(vm.shown { it.whatsNew == null }.whatsNew)
    }

    @Test fun leavingHomeWithoutSeeEndsTheBar() = runTest {
        val vm = viewModel(settings()) { WhatsNew033 }
        vm.shown { it.whatsNew != null }

        vm.onHomeLeft()

        assertNull(vm.shown { it.whatsNew == null }.whatsNew)
    }

    @Test fun anOpenSheetStaysWhenThePhoneLeavesTheApp() = runTest {
        val vm = viewModel(settings()) { WhatsNew033 }
        vm.shown { it.whatsNew != null }
        vm.does(HomeEvent.SeeWhatsNew)

        vm.onHomeLeft()

        assertEquals(WhatsNewBar(WhatsNew033, sheetOpen = true), vm.shown { true }.whatsNew)
    }

    @Test fun nothingToAnnounceShowsNoBar() = runTest {
        val vm = viewModel(settings()) { null }

        val shown = vm.shown { true }
        vm.does(HomeEvent.SeeWhatsNew)

        assertNull(shown.whatsNew)
        assertNull(vm.shown { true }.whatsNew)
    }

    @Test fun theBarIsOnTheFamilySideToo() = runTest {
        val vm = viewModel(settings()) { WhatsNew033 }
        vm.shown { it.whatsNew != null }

        vm.does(HomeEvent.ViewChanged(HomeView.Family))

        assertEquals(WhatsNewBar(WhatsNew033), vm.shown { it.view == HomeView.Family }.whatsNew)
    }

    /** With the real claim: the bar shows once, and a second Home (the next start of the app) has none. */
    @Test fun theBarNeverComesBackForThatVersion() = runTest {
        val settings = settings()
        val announce: suspend () -> WhatsNew? = {
            whatsNewToAnnounce(WhatsNew033, installedVersionCode = 6, updated = { true }, claim = settings::claimWhatsNew)
        }
        val first = viewModel(settings, announce)
        first.shown { it.whatsNew != null }

        val asked = CompletableDeferred<WhatsNew?>()
        val second = viewModel(settings) { announce().also { asked.complete(it) } }

        assertNull(asked.await())
        assertNull(second.shown { true }.whatsNew)
        assertFalse(settings.claimWhatsNew(6))
    }
}
