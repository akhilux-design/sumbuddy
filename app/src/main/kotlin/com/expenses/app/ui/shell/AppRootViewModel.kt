package com.expenses.app.ui.shell

import android.app.Activity
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.data.settings.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What [AppRoot] needs to know.
 *
 * @param startAtOnboarding where the navigation starts: true for onboarding, false for Home, null while the settings
 * are still loading. Fixed after the first value, so finishing onboarding does not rebuild the navigation.
 * @param onboardingDone whether onboarding is finished now. Notification deep links are followed only when true.
 * @param openCurrency 1.0.0: the open currency's code, read with the same settings as [startAtOnboarding], so it is
 * known before the first screen is drawn ([com.expenses.app.ui.format.LocalOpenCurrency]).
 */
data class AppRootUiState(
    val startAtOnboarding: Boolean? = null,
    val onboardingDone: Boolean = false,
    val openCurrency: String = Expense.INR,
)

/**
 * Decides where the app starts, and hands out the person's own profile picture.
 *
 * @param selfPhoto the signed-in person's Google picture, or null ([com.expenses.app.groups.auth.ProfilePhotoStore]).
 * @param askForPicture asks Google for that picture when someone is signed in without one
 * ([com.expenses.app.groups.auth.AuthRepository.askForPicture]; 1.0.0, OW-8).
 */
class AppRootViewModel(
    settings: SettingsRepository,
    val selfPhoto: StateFlow<ImageBitmap?> = MutableStateFlow(null),
    private val askForPicture: suspend (Activity) -> Unit,
) : ViewModel() {
    /** The wait before the picture ask, then the ask itself; null while neither runs and none has run. */
    private var pictureAsk: Job? = null

    /** True once the wait was over and Google was asked: it is not asked again by this ViewModel. */
    private var pictureAsked = false

    /**
     * One of the app's tabs is showing over [activity] ([PictureAskOnATab]): a moment later, so Google's sheet does not
     * cover the screen as it arrives, asks Google for the person's picture if they are signed in without one. Once for
     * this ViewModel. [onScreensHidden] before the moment is up drops it; the next call starts the wait again.
     */
    fun onScreensShown(activity: Activity) {
        if (pictureAsk != null) return
        pictureAsk = viewModelScope.launch {
            delay(PICTURE_ASK_DELAY_MS)
            pictureAsked = true
            askForPicture(activity)
        }
    }

    /**
     * The tabs no longer show: the app was left, the screen locked, the activity is made anew, or a screen that is not
     * a tab opened. A wait still running is dropped with its activity, so Google's sheet never comes up over another
     * app or over a form someone is typing in. Once Google was asked this changes nothing: its own sheet covers the
     * screens too, and must not end the ask.
     */
    fun onScreensHidden() {
        if (pictureAsked) return
        pictureAsk?.cancel()
        pictureAsk = null
    }

    /** The current [AppRootUiState]. */
    val state: StateFlow<AppRootUiState> = settings.settings
        .map { it.onboardingDone to it.currentCurrency }
        .distinctUntilChanged()
        .runningFold(AppRootUiState()) { previous, (done, currency) ->
            AppRootUiState(startAtOnboarding = previous.startAtOnboarding ?: !done, onboardingDone = done, openCurrency = currency)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppRootUiState())

    private companion object {
        /** After the first screen's fade (250 ms) and its own first movements. */
        const val PICTURE_ASK_DELAY_MS = 1_500L
    }
}
