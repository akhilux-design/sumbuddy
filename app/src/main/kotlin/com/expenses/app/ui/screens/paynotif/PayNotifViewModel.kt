package com.expenses.app.ui.screens.paynotif

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.ReadOutcome
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.notify.PaymentApp
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.screens.home.NoteDate
import com.expenses.app.ui.screens.home.noteDateAt
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How long a screen's state keeps being read after it stops being shown (a rotation). */
private const val STOP_TIMEOUT_MILLIS = 5_000L

/** What the intro tells its route to do. */
sealed interface PayNotifIntroEffect {
    /** Back from Android's page with access: the feature is on; the settings screen replaces the intro (A 05). */
    data object AccessOn : PayNotifIntroEffect

    /** Back without access on an install Android locks: "One more step for notification access" (C 55). */
    data object Restricted : PayNotifIntroEffect
}

/**
 * Holds the intro of Payment notifications (A 02, A 20, A 21, A 09; build/keep/v1.0.0/spec.md b6). "Allow notification
 * access" opens Android's page; coming back is checked each time the screen is shown again ([onResumed]), and only
 * after that button was tapped: with access the feature turns on (from now) and the listener is asked to connect; with
 * none on an install Android locks (Android 13 and later), the restricted settings help; otherwise nothing changes.
 *
 * @param settings the feature's switch.
 * @param clock "now": the words of the body (India's date) and the moment the feature is turned on.
 * @param hasAccess whether Android's notification access is given now.
 * @param restricted whether Android locks notification access for this install (a downloaded file, Android 13+).
 * @param rebind asks Android to connect the listener.
 * @param savedState keeps "Android's page was opened" while Android stops the app in the background.
 */
class PayNotifIntroViewModel(
    private val settings: SettingsRepository,
    private val clock: Clock,
    private val hasAccess: () -> Boolean,
    private val restricted: () -> Boolean,
    private val rebind: () -> Unit,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val shown = MutableStateFlow(0)
    private val effects = Channel<PayNotifIntroEffect>(Channel.BUFFERED)

    /** One-shot moves for the route. */
    val effect: Flow<PayNotifIntroEffect> = effects.receiveAsFlow()

    /** What the intro shows; null until the settings were read. */
    val state: StateFlow<PayNotifIntroUiState?> = combine(settings.settings, shown) { appSettings, _ ->
        PayNotifIntroUiState(
            sinceJanuary = noteDateAt(clock.instant()) == NoteDate.SinceJanuary,
            accessOff = appSettings.paymentNotificationsOn && !hasAccess(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** "Allow notification access" was tapped; the route opens Android's page. */
    fun onAllow() {
        savedState[ASKED_KEY] = true
    }

    /** The intro is shown again, perhaps back from Android's page. */
    fun onResumed() {
        shown.update { it + 1 }
        if (savedState.get<Boolean>(ASKED_KEY) != true) return
        savedState[ASKED_KEY] = false
        when {
            hasAccess() -> turnOn()
            restricted() -> effects.trySend(PayNotifIntroEffect.Restricted)
            else -> Unit
        }
    }

    /** The restricted settings help saw access come on. */
    fun onAccessOnFromHelp() = turnOn()

    private fun turnOn() {
        viewModelScope.launch {
            settings.setPaymentNotificationsOn(true, clock.instant())
            rebind()
            effects.send(PayNotifIntroEffect.AccessOn)
        }
    }

    private companion object {
        const val ASKED_KEY = "paynotif_asked_android"
    }
}

/** What the settings screen tells its route to do. */
sealed interface PayNotifEffect {
    /** Android's access was taken away: the intro with its warning line replaces the settings screen (A 09). */
    data object AccessGone : PayNotifEffect
}

/**
 * Holds the settings screen of Payment notifications (A 05 to A 08, A 10; spec.md b6): the main switch, the listed apps
 * on this phone with their switches, what was found so far and the email tip. The apps on this phone and Android's
 * access are read again each time the screen is shown ([onResumed]): an app installed meanwhile shows, switched on.
 *
 * @param settings the feature's switch, its day and the apps switched off.
 * @param counts how many payment notifications were read, by outcome.
 * @param clock today, and "now" when the feature is turned on.
 * @param foundApps the listed apps on this phone, in the order of spec.md b1.
 * @param hasAccess whether Android's notification access is given now.
 * @param rebind asks Android to connect the listener.
 */
class PayNotifViewModel(
    private val settings: SettingsRepository,
    counts: Flow<Map<ReadOutcome, Int>>,
    private val clock: Clock,
    private val foundApps: () -> List<PaymentApp>,
    private val hasAccess: () -> Boolean,
    private val rebind: () -> Unit,
) : ViewModel() {
    private val found = MutableStateFlow(foundApps())
    private val effects = Channel<PayNotifEffect>(Channel.BUFFERED)

    /** One-shot moves for the route. */
    val effect: Flow<PayNotifEffect> = effects.receiveAsFlow()

    /** What the screen shows; null until the settings were read. */
    val state: StateFlow<PayNotifUiState?> = combine(settings.settings, counts, found) { appSettings, byOutcome, apps ->
        val onPhone = apps.toSet()
        PayNotifUiState(
            on = appSettings.paymentNotificationsOn,
            since = appSettings.paymentNotificationsSince?.atZone(clock.zone)?.toLocalDate(),
            today = LocalDate.now(clock),
            apps = apps.map { PayNotifApp(it, on = it.packageName !in appSettings.paymentNotificationsAppsOff) },
            notFound = PaymentApps.ALL.filterNot { it in onPhone },
            counts = PayNotifCounts.of(byOutcome),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** The screen is shown again: the apps on this phone are read again, and without access the intro takes over. */
    fun onResumed() {
        found.value = foundApps()
        if (!hasAccess()) effects.trySend(PayNotifEffect.AccessGone)
    }

    /** Handles the switches. Back and Android's page are the route's. */
    fun onEvent(event: PayNotifEvent) {
        when (event) {
            is PayNotifEvent.SetOn -> viewModelScope.launch {
                // On reads from now; off stops reading at once (the listener disconnects itself) and keeps the access.
                settings.setPaymentNotificationsOn(event.on, clock.instant())
                if (event.on) rebind()
            }
            is PayNotifEvent.SetAppOn -> viewModelScope.launch {
                // Back on reads from now: nothing it posted while off (spec.md edge case 11).
                settings.setPaymentNotificationAppOff(event.packageName, off = !event.on, now = clock.instant())
            }
            PayNotifEvent.OpenAndroid, PayNotifEvent.Back -> Unit
        }
    }
}
