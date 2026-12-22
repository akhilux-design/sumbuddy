package com.expenses.app.ui.screens.paynotif

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.expenses.app.di.appViewModel
import com.expenses.app.notify.NotificationAccess
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.nav.PayNotif
import com.expenses.app.ui.nav.PayNotifIntro
import com.expenses.app.ui.nav.isCurrent
import com.expenses.app.ui.nav.leave
import com.expenses.app.ui.screens.onboarding.CollectEffects
import com.expenses.app.ui.screens.onboarding.Guarded
import com.expenses.app.ui.screens.onboarding.NotificationAccessRestrictedHelp
import com.expenses.app.ui.screens.onboarding.isRestrictedByAndroid

/**
 * Registers Payment notifications (1.0.0, part A; build/keep/v1.0.0/spec.md b6): the intro ([PayNotifIntro], A 02) and
 * the settings screen ([PayNotif], A 05), both push screens. Where a tap on You's row goes is [payNotifRoute].
 *
 * - The intro's "Allow notification access" opens Android's page ([NotificationAccess.open]). Back with access, the
 *   feature turns on and the settings screen replaces the intro; back without access on an install Android locks
 *   (Android 13 and later), "One more step for notification access" (C 55) shows in its place; otherwise nothing
 *   changes. "Not now" goes back.
 * - The settings screen reads the apps on this phone and Android's access each time it is shown; without access the
 *   intro with A 09's line replaces it.
 */
fun NavGraphBuilder.payNotifDestinations(navController: NavController) {
    composable<PayNotifIntro> { entry ->
        val context = LocalContext.current
        val appContext = context.applicationContext
        val viewModel = appViewModel { app ->
            PayNotifIntroViewModel(
                settings = app.settings,
                clock = app.clock,
                hasAccess = { NotificationAccess.hasAccess(appContext) },
                restricted = { appContext.isRestrictedByAndroid(Guarded.NOTIFICATION_ACCESS) },
                rebind = { NotificationAccess.rebind(appContext) },
                savedState = createSavedStateHandle(),
            )
        }
        val state by viewModel.state.collectAsStateWithLifecycle()
        var help by rememberSaveable { mutableStateOf(false) }

        LifecycleResumeEffect(viewModel) {
            viewModel.onResumed()
            onPauseOrDispose {}
        }
        CollectEffects(viewModel.effect) { effect ->
            when (effect) {
                PayNotifIntroEffect.AccessOn -> if (navController.isCurrent(entry)) {
                    navController.navigate(PayNotif) { popUpTo<PayNotifIntro> { inclusive = true } }
                }
                PayNotifIntroEffect.Restricted -> help = true
            }
        }
        BackHandler(enabled = help) { help = false }

        if (help) {
            NotificationAccessRestrictedHelp(
                hasAccess = { NotificationAccess.hasAccess(appContext) },
                openAccessPage = { NotificationAccess.open(context) },
                onAccessOn = viewModel::onAccessOnFromHelp,
                onNotNow = { navController.leave(entry) },
                onBack = { help = false },
            )
        } else {
            state?.let { shown ->
                PayNotifIntroScreen(
                    state = shown,
                    onEvent = { event ->
                        when (event) {
                            PayNotifIntroEvent.Allow -> {
                                viewModel.onAllow()
                                NotificationAccess.open(context)
                            }
                            PayNotifIntroEvent.NotNow -> navController.leave(entry)
                        }
                    },
                )
            }
        }
    }

    composable<PayNotif> { entry ->
        val context = LocalContext.current
        val appContext = context.applicationContext
        val viewModel = appViewModel { app ->
            PayNotifViewModel(
                settings = app.settings,
                counts = app.readNotifications.observeCounts(),
                clock = app.clock,
                foundApps = { PaymentApps.found(appContext.packageManager) },
                hasAccess = { NotificationAccess.hasAccess(appContext) },
                rebind = { NotificationAccess.rebind(appContext) },
            )
        }
        val state by viewModel.state.collectAsStateWithLifecycle()

        LifecycleResumeEffect(viewModel) {
            viewModel.onResumed()
            onPauseOrDispose {}
        }
        CollectEffects(viewModel.effect) { effect ->
            when (effect) {
                PayNotifEffect.AccessGone -> if (navController.isCurrent(entry)) {
                    navController.navigate(PayNotifIntro) { popUpTo<PayNotif> { inclusive = true } }
                }
            }
        }

        state?.let { shown ->
            PayNotifScreen(
                state = shown,
                onEvent = { event ->
                    when (event) {
                        PayNotifEvent.OpenAndroid -> NotificationAccess.open(context)
                        PayNotifEvent.Back -> navController.leave(entry)
                        else -> viewModel.onEvent(event)
                    }
                },
            )
        }
    }
}
