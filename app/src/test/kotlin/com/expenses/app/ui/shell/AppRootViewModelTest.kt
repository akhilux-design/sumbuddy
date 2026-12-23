package com.expenses.app.ui.shell

import android.app.Activity
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/**
 * When the app asks Google for the picture of someone signed in without one (1.0.0; owner, 23 Dec 2026,
 * build/keep/v1.0.0/questions.md OW-8): a moment (1.5 s) after its screens show, once, over the screen that is showing
 * then, and not at all when the screens were left before the moment was up.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AppRootViewModelTest {
    private val folder: File = Files.createTempDirectory("app-root").toFile()
    private val viewModels = ClearedViewModels()

    @After fun tearDown() {
        Dispatchers.resetMain()
        folder.deleteRecursively()
    }

    private fun activity(): Activity = Robolectric.buildActivity(Activity::class.java).get()

    /** The ViewModel on the test's own clock, with [ask] where the app has `AuthRepository.askForPicture`. */
    private fun TestScope.viewModel(ask: suspend (Activity) -> Unit): AppRootViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") })
        return viewModels.keep { AppRootViewModel(settings, askForPicture = ask) }
    }

    @Test fun thePictureIsAskedOnceAMomentAfterTheScreensShow() = runTest {
        val asked = mutableListOf<Activity>()
        val screen = activity()
        val viewModel = viewModel { asked += it }

        viewModel.onScreensShown(screen)
        viewModel.onScreensShown(screen)
        advanceTimeBy(1_499)
        runCurrent()
        assertTrue("not as the first screen arrives", asked.isEmpty())
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(screen), asked)

        // Every later resume says the screens show again: Google is not asked a second time.
        viewModel.onScreensHidden()
        viewModel.onScreensShown(screen)
        advanceUntilIdle()
        assertEquals(1, asked.size)
        viewModels.clearInTest()
    }

    @Test fun leavingBeforeTheMomentIsUpDropsTheAskAndComingBackStartsTheWaitAgain() = runTest {
        val asked = mutableListOf<Activity>()
        val first = activity()
        val second = activity()
        val viewModel = viewModel { asked += it }

        // Home was pressed, the screen locked, or a screen that is not a tab opened, within the 1.5 s.
        viewModel.onScreensShown(first)
        advanceTimeBy(1_000)
        viewModel.onScreensHidden()
        advanceTimeBy(5_000)
        runCurrent()
        assertTrue("nothing is asked over a screen that was left: $asked", asked.isEmpty())

        // Back, in an activity made anew (a rotation): the whole wait again, then over the one that shows now.
        viewModel.onScreensShown(second)
        advanceTimeBy(1_499)
        runCurrent()
        assertTrue("the wait starts again: $asked", asked.isEmpty())
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(second), asked)
        viewModels.clearInTest()
    }

    @Test fun googlesOwnSheetCoveringTheScreensDoesNotEndTheAsk() = runTest {
        val answer = CompletableDeferred<Unit>()
        var asks = 0
        var answered = false
        val screen = activity()
        val viewModel = viewModel {
            asks++
            answer.await()
            answered = true
        }

        viewModel.onScreensShown(screen)
        advanceTimeBy(1_500)
        runCurrent()
        assertEquals(1, asks)
        // Google's sheet pauses the activity under it, and closing it resumes it.
        viewModel.onScreensHidden()
        runCurrent()
        answer.complete(Unit)
        runCurrent()
        assertTrue("the ask went on to its answer", answered)
        viewModel.onScreensShown(screen)
        advanceUntilIdle()
        assertEquals(1, asks)
        viewModels.clearInTest()
    }
}
