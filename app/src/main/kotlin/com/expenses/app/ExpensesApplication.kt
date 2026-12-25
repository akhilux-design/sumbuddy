package com.expenses.app

import android.app.Application
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.settings.TrackingMode
import com.expenses.app.di.AppContainer
import com.expenses.app.notify.NotificationAccess
import com.expenses.app.quickadd.QuickAdd
import com.expenses.app.sms.IncomingSmsWorker
import com.expenses.app.sms.PaymentNotifications
import com.expenses.app.ui.screens.currency.CurrencySwitch
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The app's [Application]. It makes the [AppContainer] that every screen and worker gets its dependencies from,
 * starts push and, while someone is signed in, the 12-hour group sync and the push token's registration,
 * removes a payment's notification once the payment stops waiting, wherever it was added or ignored, catches up
 * on SMS that arrived while nothing read them: when the app starts with SMS tracking on, and each time tracking
 * begins (onboarding done, or tracking turned on again), plans the card bill reminders (docs/card-bills.md 2.7) and
 * the daily update check (v0.3.3, App update), publishes the launcher shortcut "Add expense" (Quick add, spec b7),
 * asks Android to connect the payment notifications listener again while that feature is on (1.0.0 part A, spec b2),
 * sweeps photo files left behind (1.0.0 part F4, spec-F.md b9, b10), and keeps Home on its Me side while another currency
 * than rupees is open (1.0.0 part G, spec-G.md b5).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExpensesApplication : Application() {
    /** The app's dependencies; made in [onCreate], before any activity, receiver or worker runs. */
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Push only when this build has a Firebase project (docs/server.md 9.6); otherwise nothing of Firebase runs.
        container.push.init(this)
        container.appScope.launch {
            if (container.auth.isSignedIn()) {
                container.sync.schedulePeriodic()
                // On each start, as Firebase advises: push may be new in this build, the last PUT may have failed, or
                // the server may have dropped this phone's row. Nothing is sent while this token was accepted recently.
                container.push.register()
            }
        }
        container.appScope.launch {
            // After an update whose parser skips more messages (store loyalty points), drop the stored rows it now
            // skips that the person never acted on; and once after the update to 1.0.0 (part I, spec-I.md SI16) count
            // the salaries read before it as income. Off the main thread; a failure leaves it for the next start.
            try {
                container.parserRulesCleanup.runIfNeeded()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Nothing is logged: the rows hold SMS text.
            }
        }
        container.appScope.launch {
            // 1.0.0 part I (build/keep/v1.0.0/spec-I.md b3, c1): Home's question list keeps a question 30 days; older
            // ones go at every start. Only ids and times are kept there. A failure leaves it for the next start.
            try {
                container.settings.pruneIncomeAsks(container.clock.instant())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Nothing is logged.
            }
        }
        container.appScope.launch {
            container.expenses.observeDetected()
                .map { waiting -> waiting.mapTo(HashSet()) { it.expense.id } }
                .distinctUntilChanged()
                .collect { PaymentNotifications.cancelHandled(this@ExpensesApplication, it) }
        }
        container.appScope.launch {
            // Card bill reminders are planned at every start (an update, a missed run) and again whenever what they
            // read changes: the reminders switch, the tracking mode, a card switched on or off, a bill stored,
            // replaced, reminded, marked paid or deleted, and a Card bill payment stored, changed into or out of the
            // category, added when a notification told of it, or its match undone (it may close a bill, docs/card-bills.md
            // D27). The card's own credits come from SMS reads, which plan them too. Nothing before onboarding is done.
            container.settings.settings
                .map { it.onboardingDone }
                .distinctUntilChanged()
                .flatMapLatest { done ->
                    if (!done) {
                        emptyFlow()
                    } else {
                        combine(
                            container.settings.settings.map { it.remindersOn to it.trackingMode }.distinctUntilChanged(),
                            container.accounts.observeAll().map { all -> all.filter { it.tracked }.map { it.id }.toSet() }.distinctUntilChanged(),
                            container.cardBills.observeAll().distinctUntilChanged(),
                            container.expenses.observeCardBillPayments(Instant.EPOCH, Instant.ofEpochMilli(Long.MAX_VALUE))
                                .map { rows -> rows.map { it.expense.copy(note = null, originalMessage = null, status = ExpenseStatus.ADDED) } }
                                .distinctUntilChanged(),
                        ) { _, _, _, _ -> }
                    }
                }
                .collectLatest { container.cardBillReminders.syncQuietly() }
        }
        container.appScope.launch {
            // The in-app update (v0.3.3): once onboarding is done (nothing is asked of GitHub before the person has
            // seen the app), forget a release that is now installed and plan the daily check while "Check for
            // updates" is on. Nothing is asked of GitHub here; the check runs from WorkManager.
            container.settings.settings
                .map { it.onboardingDone }
                .distinctUntilChanged()
                .filter { it }
                .collect {
                    try {
                        container.appUpdates.onAppStart()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // A broken update store must not stop the app; the next start tries again. Nothing is logged.
                    }
                }
        }
        container.appScope.launch {
            // Quick add's launcher shortcut, published on every start so it carries this build's package and the
            // phone's language. Before onboarding is done it opens the app where it was. Android may refuse it for a
            // while (rate limits in the background): the one published before stays.
            try {
                QuickAdd.publishShortcut(this@ExpensesApplication)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // No launcher shortcut this time; the next start tries again.
            }
        }
        container.appScope.launch {
            // 1.0.0 part A (S8, build/keep/v1.0.0/spec.md b2): Android can leave the payment notifications listener
            // unbound after an update, so every start asks it to connect again while the feature is on and access is
            // given. Nothing of any notification is read here.
            NotificationAccess.rebindAtStart(
                on = container.settings.settings.first().paymentNotificationsOn,
                hasAccess = { NotificationAccess.hasAccess(this@ExpensesApplication) },
                rebind = { NotificationAccess.rebind(this@ExpensesApplication) },
            )
        }
        container.appScope.launch {
            // 1.0.0 part F4 (S15, build/keep/v1.0.0/spec-F.md b9, b10): old photo cache files at every start, and once a
            // day kept photos no expense names. Off the main thread; a failure leaves it for the next start.
            try {
                container.keptPhotoSweep.run()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Nothing is logged: photos and their names stay on the phone and out of logs.
            }
        }
        container.appScope.launch {
            container.settings.settings
                .map { it.onboardingDone && it.trackingMode == TrackingMode.SMS }
                .distinctUntilChanged()
                .filter { it }
                .collect { IncomingSmsWorker.catchUp(this@ExpensesApplication) }
        }
        container.appScope.launch {
            // 1.0.0 part G (S16, build/keep/v1.0.0/spec-G.md b5, R5): Family is rupees only, so Home is on its Me side
            // while another currency is open, and stays there back in rupees.
            CurrencySwitch.keepHomeOnMeOutsideRupees(container.settings.openCurrency, container.homeView)
        }
        container.appScope.launch {
            // 1.0.0 part G5 (S17, spec-G.md b5, G 199): the switched bar goes on any other switch.
            CurrencySwitch.endSwitchedBarOnAnotherSwitch(container.settings.openCurrency, container.switchedByLink)
        }
    }
}
